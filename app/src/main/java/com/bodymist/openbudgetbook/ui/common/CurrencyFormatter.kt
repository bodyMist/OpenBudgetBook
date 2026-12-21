package com.bodymist.openbudgetbook.ui.common

import com.bodymist.openbudgetbook.data.db.TransactionType

/** Korean Won formatting. Pure Kotlin (no Locale dependence) so it is deterministic in tests. */
object CurrencyFormatter {
    const val UNIT = "원"

    /** `12500` -> `12,500` (sign kept for negatives). */
    fun formatNumber(amount: Long): String {
        val digits = amount.toString().removePrefix("-")
        val grouped = buildString(digits.length + digits.length / 3) {
            digits.forEachIndexed { i, c ->
                if (i > 0 && (digits.length - i) % 3 == 0) append(',')
                append(c)
            }
        }
        return if (amount < 0) "-$grouped" else grouped
    }

    /** `12500` -> `12,500원`, `-45000` -> `-45,000원`. */
    fun format(amount: Long): String = formatNumber(amount) + UNIT

    /** Always shows the sign for non-zero values: `+1,000,000원`, `-45,000원`, `0원`. */
    fun formatSigned(amount: Long): String = when {
        amount > 0 -> "+" + format(amount)
        else -> format(amount)
    }

    /** Signs a positive [amount] by its transaction direction; transfers stay unsigned. */
    fun formatForType(amount: Long, type: TransactionType): String {
        val magnitude = format(amount).removePrefix("-")
        return when (type) {
            TransactionType.INCOME -> "+$magnitude"
            TransactionType.EXPENSE -> "-$magnitude"
            TransactionType.TRANSFER -> magnitude
        }
    }

    /**
     * Short form for charts and calendar cells: `123,456,789` -> `1.2억`, `35,000` -> `3.5만`,
     * values under 10,000 are shown in full without the unit.
     */
    fun formatCompact(amount: Long): String {
        val sign = if (amount < 0) "-" else ""
        val abs = if (amount == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(amount)
        return when {
            abs >= 100_000_000L -> sign + oneDecimal(abs, 100_000_000L) + "억"
            abs >= 10_000L -> sign + oneDecimal(abs, 10_000L) + "만"
            else -> formatNumber(amount)
        }
    }

    /** Extracts digits from user input such as `"12,500원"`; returns null when empty or overflowing. */
    fun parse(input: String): Long? {
        val negative = input.trimStart().startsWith("-")
        val digits = input.filter(Char::isDigit)
        if (digits.isEmpty()) return null
        val value = digits.toLongOrNull() ?: return null
        return if (negative) -value else value
    }

    private fun oneDecimal(value: Long, unit: Long): String {
        val tenths = value / (unit / 10)
        val whole = tenths / 10
        val fraction = tenths % 10
        return if (fraction == 0L) formatNumber(whole) else "${formatNumber(whole)}.$fraction"
    }
}
