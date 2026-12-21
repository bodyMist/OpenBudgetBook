package com.bodymist.openbudgetbook.feature.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorEvaluatorTest {

    private fun eval(expr: String) = CalculatorEvaluator.evaluate(expr)
    private fun value(expr: String) = (eval(expr) as CalcResult.Value).amount

    // ----- arithmetic

    @Test
    fun `single number`() {
        assertEquals(12_500L, value("12500"))
    }

    @Test
    fun `basic operations`() {
        assertEquals(15_500L, value("12000+3500"))
        assertEquals(8_500L, value("12000-3500"))
        assertEquals(36_000L, value("12000×3"))
        assertEquals(4_000L, value("12000÷3"))
    }

    @Test
    fun `ascii operator aliases and grouping commas are accepted`() {
        assertEquals(36_000L, value("12,000 * 3"))
        assertEquals(4_000L, value("12,000 / 3"))
        assertEquals(8_500L, value("12,000 − 3,500"))
    }

    // ----- precedence & chaining

    @Test
    fun `multiplication and division bind tighter than addition`() {
        assertEquals(7_000L, value("1000+2000×3"))
        assertEquals(9_000L, value("10000-2000÷2"))
        assertEquals(5_500L, value("1000×3+5000÷2"))
    }

    @Test
    fun `long chains evaluate left to right within a precedence level`() {
        assertEquals(6_000L, value("10000-3000-1000"))
        assertEquals(500L, value("12000÷6÷4"))
        assertEquals(17_500L, value("5000+5000+10000-2500"))
        assertEquals(120L, value("1×2×3×4×5"))
    }

    @Test
    fun `intermediate division keeps precision`() {
        assertEquals(10_000L, value("10000÷3×3"))
        assertEquals(1L, value("1÷3+1÷3+1÷3"))
    }

    @Test
    fun `trailing operator is ignored while typing`() {
        assertEquals(12_000L, value("12000+"))
        assertEquals(12_000L, value("12000×"))
    }

    @Test
    fun `leading minus makes a negative first operand`() {
        assertEquals(5_000L, value("-5000+10000"))
        assertEquals(-5_000L, value("5000-10000"))
    }

    // ----- errors and guards

    @Test
    fun `division by zero is an error`() {
        assertEquals(CalcResult.DivisionByZero, eval("1000÷0"))
        assertEquals(CalcResult.DivisionByZero, eval("1000÷00+5"))
    }

    @Test
    fun `empty input`() {
        assertEquals(CalcResult.Empty, eval(""))
        assertEquals(CalcResult.Empty, eval("+"))
        assertEquals(CalcResult.Empty, eval("-"))
    }

    @Test
    fun `malformed input is invalid`() {
        assertEquals(CalcResult.Invalid, eval("12++3"))
        assertEquals(CalcResult.Invalid, eval("×3"))
        assertEquals(CalcResult.Invalid, eval("12a"))
        assertEquals(CalcResult.Invalid, eval("1.5"))
    }

    @Test
    fun `overflow is reported instead of wrapping`() {
        assertEquals(CalcResult.Overflow, eval("999999999999999×10"))
        assertEquals(CalcResult.Overflow, eval("99999999999999999999"))
        assertEquals(CalcResult.Overflow, eval("${Long.MAX_VALUE}+1"))
        assertEquals(CalculatorEvaluator.MAX_AMOUNT, value("999999999999999"))
    }

    @Test
    fun `huge intermediate values that come back into range are fine`() {
        assertEquals(1_000L, value("999999999999999×1000÷999999999999999"))
    }

    // ----- KRW rounding

    @Test
    fun `results round half up to whole won`() {
        assertEquals(3_333L, value("10000÷3"))
        assertEquals(6_667L, value("20000÷3"))
        assertEquals(1L, value("1÷2"))
        assertEquals(0L, value("1÷3"))
        assertEquals(-1L, value("0-1÷2"))
    }

    // ----- display helpers

    @Test
    fun `formatExpression groups digits and spaces operators`() {
        assertEquals("12,000 + 3,500", CalculatorEvaluator.formatExpression("12000+3500"))
        assertEquals("1,000,000 ×", CalculatorEvaluator.formatExpression("1000000×"))
        assertEquals("-500", CalculatorEvaluator.formatExpression("-500"))
        assertEquals("", CalculatorEvaluator.formatExpression(""))
    }

    @Test
    fun `hasOperation ignores leading sign and trailing operator`() {
        assertTrue(CalculatorEvaluator.hasOperation("12+3"))
        assertFalse(CalculatorEvaluator.hasOperation("12+"))
        assertFalse(CalculatorEvaluator.hasOperation("-12"))
        assertFalse(CalculatorEvaluator.hasOperation(""))
    }

    // ----- keypad reducer

    private fun type(vararg keys: CalcKey): String = keys.fold("") { acc, k -> CalculatorInput.reduce(acc, k) }
    private fun d(n: Int) = CalcKey.Digit(n)
    private fun op(c: Char) = CalcKey.Operator(c)

    @Test
    fun `keypad builds expressions`() {
        assertEquals("1200+35", type(d(1), d(2), CalcKey.DoubleZero, op('+'), d(3), d(5)))
    }

    @Test
    fun `keypad strips leading zeros`() {
        assertEquals("0", type(CalcKey.DoubleZero))
        assertEquals("5", type(d(0), d(5)))
        assertEquals("12+5", type(d(1), d(2), op('+'), d(0), d(5)))
        assertEquals("12+0", type(d(1), d(2), op('+'), CalcKey.DoubleZero))
    }

    @Test
    fun `keypad replaces a repeated operator and refuses a leading one`() {
        assertEquals("12×", type(d(1), d(2), op('+'), op('×')))
        assertEquals("", type(op('+')))
        assertEquals("", type(op('-')))
    }

    @Test
    fun `keypad backspace clear and equals`() {
        assertEquals("12+", type(d(1), d(2), op('+'), d(3), CalcKey.Backspace))
        assertEquals("", type(d(1), d(2), CalcKey.Clear))
        assertEquals("15500", type(d(1), d(2), d(0), d(0), d(0), op('+'), d(3), d(5), d(0), d(0), CalcKey.Equals))
        assertEquals("", type(d(5), op('-'), d(5), CalcKey.Equals))
    }

    @Test
    fun `equals keeps the expression when it cannot be evaluated`() {
        assertEquals("5÷0", type(d(5), op('÷'), d(0), CalcKey.Equals))
    }

    @Test
    fun `keypad caps the length of a single number`() {
        val keys = Array(CalculatorInput.MAX_DIGITS + 3) { d(9) }
        assertEquals("9".repeat(CalculatorInput.MAX_DIGITS), type(*keys))
    }

    @Test
    fun `fromAmount seeds the editor`() {
        assertEquals("45000", CalculatorInput.fromAmount(45_000))
        assertEquals("", CalculatorInput.fromAmount(0))
    }
}
