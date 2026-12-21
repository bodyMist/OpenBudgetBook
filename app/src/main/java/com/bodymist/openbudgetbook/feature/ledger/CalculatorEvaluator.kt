package com.bodymist.openbudgetbook.feature.ledger

import com.bodymist.openbudgetbook.data.repository.MAX_TRANSACTION_AMOUNT
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Outcome of evaluating a calculator expression. */
sealed interface CalcResult {
    /** Integer KRW value (rounded half-up). May be zero or negative; callers decide what is valid. */
    data class Value(val amount: Long) : CalcResult

    sealed interface Error : CalcResult
    data object Empty : Error
    data object DivisionByZero : Error
    data object Overflow : Error
    data object Invalid : Error
}

/**
 * Pure-Kotlin evaluator for the amount keypad.
 *
 * Supports `+ - × ÷` (also `* /`), standard precedence (× ÷ before + -), chaining of any length,
 * one optional leading minus and a trailing operator (ignored, as the user is mid-typing).
 * Intermediate results keep decimals so `10000 ÷ 3 × 3` is `10000`; the final value is rounded
 * half-up to whole won.
 */
object CalculatorEvaluator {
    const val PLUS = '+'
    const val MINUS = '-'
    const val TIMES = '×'
    const val DIVIDE = '÷'

    val operators: Set<Char> = setOf(PLUS, MINUS, TIMES, DIVIDE)

    /** Largest amount accepted; keeps sums well inside [Long] and formatted text readable. */
    const val MAX_AMOUNT: Long = MAX_TRANSACTION_AMOUNT

    private val context = MathContext.DECIMAL128
    private val maxValue = BigDecimal.valueOf(MAX_AMOUNT)

    fun evaluate(expression: String): CalcResult {
        val tokens = tokenize(expression) ?: return CalcResult.Invalid
        if (tokens.isEmpty()) return CalcResult.Empty

        // Shunting-free two-level evaluation: fold × ÷ into terms, then sum the terms.
        var sum = BigDecimal.ZERO
        var term: BigDecimal? = null
        var termSign = BigDecimal.ONE
        var pendingMul: Char? = null
        var expectNumber = true

        for (token in tokens) {
            when (token) {
                is Token.Number -> {
                    if (!expectNumber) return CalcResult.Invalid
                    term = when (pendingMul) {
                        null -> token.value
                        TIMES -> term!!.multiply(token.value, context)
                        else -> {
                            if (token.value.signum() == 0) return CalcResult.DivisionByZero
                            term!!.divide(token.value, context)
                        }
                    }
                    pendingMul = null
                    expectNumber = false
                }
                is Token.Op -> {
                    if (expectNumber) return CalcResult.Invalid
                    when (token.op) {
                        PLUS, MINUS -> {
                            sum = sum.add(term!!.multiply(termSign), context)
                            term = null
                            termSign = if (token.op == MINUS) BigDecimal.ONE.negate() else BigDecimal.ONE
                        }
                        else -> pendingMul = token.op
                    }
                    expectNumber = true
                }
            }
        }
        if (term != null) sum = sum.add(term.multiply(termSign), context)

        val rounded = sum.setScale(0, RoundingMode.HALF_UP)
        if (rounded.abs() > maxValue) return CalcResult.Overflow
        return CalcResult.Value(rounded.longValueExact())
    }

    /** True when [expression] contains at least one binary operator between numbers. */
    fun hasOperation(expression: String): Boolean =
        expression.drop(1).dropLastWhile { it in operators }.any { it in operators }

    /** `12000+3500` -> `12,000 + 3,500` for display. */
    fun formatExpression(expression: String): String = buildString {
        var number = StringBuilder()
        fun flush() {
            if (number.isNotEmpty()) {
                append(number.toString().toLongOrNull()?.let(CurrencyFormatter::formatNumber) ?: number)
                number = StringBuilder()
            }
        }
        expression.forEachIndexed { i, c ->
            if (c.isDigit()) {
                number.append(c)
            } else if (c in operators && i == 0 && c == MINUS) {
                append(c)
            } else if (c in operators) {
                flush()
                append(' ').append(c).append(' ')
            }
        }
        flush()
    }.trimEnd()

    private sealed interface Token {
        data class Number(val value: BigDecimal) : Token
        data class Op(val op: Char) : Token
    }

    /** Returns null for characters that are not digits, operators, commas or spaces. */
    private fun tokenize(raw: String): List<Token>? {
        val tokens = mutableListOf<Token>()
        val digits = StringBuilder()
        var leadingMinus = false
        fun flush() {
            if (digits.isNotEmpty()) {
                var value = BigDecimal(digits.toString())
                if (leadingMinus) {
                    value = value.negate()
                    leadingMinus = false
                }
                tokens += Token.Number(value)
                digits.clear()
            }
        }
        for (c in raw) {
            when {
                c.isDigit() -> digits.append(c)
                c == ',' || c.isWhitespace() -> Unit
                else -> {
                    val op = when (c) {
                        '*', 'x', 'X' -> TIMES
                        '/' -> DIVIDE
                        '−' -> MINUS
                        in operators -> c
                        else -> return null
                    }
                    flush()
                    if (tokens.isEmpty() && op == MINUS && !leadingMinus) {
                        leadingMinus = true
                    } else {
                        tokens += Token.Op(op)
                    }
                }
            }
        }
        flush()
        // A trailing operator (or a lone "-") means the user is still typing: ignore it.
        while (tokens.lastOrNull() is Token.Op) tokens.removeAt(tokens.lastIndex)
        return tokens
    }
}

/** Keys of [CalculatorKeypad]. */
sealed interface CalcKey {
    data class Digit(val digit: Int) : CalcKey
    data object DoubleZero : CalcKey
    data class Operator(val op: Char) : CalcKey
    data object Backspace : CalcKey
    data object Clear : CalcKey
    data object Equals : CalcKey
}

/**
 * Keypad input reducer: turns key presses into a raw expression such as `12000+3500`.
 * Guards against leading zeros, doubled operators and numbers that would overflow.
 */
object CalculatorInput {
    /** Longest single number the keypad accepts (999조 9999억 …). */
    const val MAX_DIGITS = 15

    fun reduce(expression: String, key: CalcKey): String = when (key) {
        is CalcKey.Digit -> appendDigits(expression, key.digit.toString())
        CalcKey.DoubleZero -> appendDigits(expression, "00")
        is CalcKey.Operator -> appendOperator(expression, key.op)
        CalcKey.Backspace -> expression.dropLast(1)
        CalcKey.Clear -> ""
        CalcKey.Equals -> when (val result = CalculatorEvaluator.evaluate(expression)) {
            is CalcResult.Value -> if (result.amount == 0L) "" else result.amount.toString()
            CalcResult.Empty -> ""
            else -> expression
        }
    }

    /** Raw expression for an existing amount (0 or less -> empty). */
    fun fromAmount(amount: Long): String = if (amount > 0) amount.toString() else ""

    private fun currentNumber(expression: String): String =
        expression.takeLastWhile { it.isDigit() }

    private fun appendDigits(expression: String, digits: String): String {
        val current = currentNumber(expression)
        val prefix = expression.dropLast(current.length)
        // Strip leading zeros: "0" + "5" -> "5", "" + "00" -> "0".
        val next = (current + digits).trimStart('0').ifEmpty { "0" }
        if (next.length > MAX_DIGITS) return expression
        return prefix + next
    }

    private fun appendOperator(expression: String, op: Char): String {
        // Amounts are positive, so an operator cannot start the expression.
        if (expression.isEmpty()) return expression
        return if (expression.last() in CalculatorEvaluator.operators) expression.dropLast(1) + op else expression + op
    }
}
