package com.bodymist.openbudgetbook.ui.common

import com.bodymist.openbudgetbook.data.db.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CurrencyFormatterTest {

    @Test
    fun formats_won_with_grouping() {
        assertEquals("0원", CurrencyFormatter.format(0))
        assertEquals("999원", CurrencyFormatter.format(999))
        assertEquals("1,000원", CurrencyFormatter.format(1_000))
        assertEquals("12,500원", CurrencyFormatter.format(12_500))
        assertEquals("1,000,000원", CurrencyFormatter.format(1_000_000))
        assertEquals("-45,000원", CurrencyFormatter.format(-45_000))
    }

    @Test
    fun handles_extreme_values() {
        assertEquals("9,223,372,036,854,775,807원", CurrencyFormatter.format(Long.MAX_VALUE))
        assertEquals("-9,223,372,036,854,775,808원", CurrencyFormatter.format(Long.MIN_VALUE))
    }

    @Test
    fun signed_format() {
        assertEquals("+1,000,000원", CurrencyFormatter.formatSigned(1_000_000))
        assertEquals("-45,000원", CurrencyFormatter.formatSigned(-45_000))
        assertEquals("0원", CurrencyFormatter.formatSigned(0))
    }

    @Test
    fun format_for_transaction_type() {
        assertEquals("+1,000,000원", CurrencyFormatter.formatForType(1_000_000, TransactionType.INCOME))
        assertEquals("-45,000원", CurrencyFormatter.formatForType(45_000, TransactionType.EXPENSE))
        assertEquals("200,000원", CurrencyFormatter.formatForType(200_000, TransactionType.TRANSFER))
    }

    @Test
    fun compact_format() {
        assertEquals("9,999", CurrencyFormatter.formatCompact(9_999))
        assertEquals("1만", CurrencyFormatter.formatCompact(10_000))
        assertEquals("3.5만", CurrencyFormatter.formatCompact(35_000))
        assertEquals("1,234.5만", CurrencyFormatter.formatCompact(12_345_678))
        assertEquals("1.2억", CurrencyFormatter.formatCompact(123_456_789))
        assertEquals("-4.5만", CurrencyFormatter.formatCompact(-45_000))
    }

    @Test
    fun parses_user_input() {
        assertEquals(12_500L, CurrencyFormatter.parse("12,500원"))
        assertEquals(-45_000L, CurrencyFormatter.parse(" -45,000"))
        assertNull(CurrencyFormatter.parse(""))
        assertNull(CurrencyFormatter.parse("원"))
        assertNull(CurrencyFormatter.parse("99999999999999999999"))
    }
}
