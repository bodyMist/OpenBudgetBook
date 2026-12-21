package com.bodymist.openbudgetbook.feature.ledger

import com.bodymist.openbudgetbook.data.db.TransactionDetail
import com.bodymist.openbudgetbook.data.db.TransactionEntity
import com.bodymist.openbudgetbook.data.db.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class CalendarMonthGridTest {

    private fun grid(year: Int, month: Int) = CalendarMonthGrid.of(YearMonth.of(year, month))

    @Test
    fun `every week has seven cells starting on Sunday`() {
        for (m in 1..12) {
            val g = grid(2026, m)
            assertTrue(g.weeks.all { it.size == 7 })
            assertTrue(g.weeks.all { it.first().date.dayOfWeek == DayOfWeek.SUNDAY })
            assertEquals(g.month.lengthOfMonth(), g.cells.count { it.inCurrentMonth })
        }
    }

    @Test
    fun `weekday headers run 일 to 토`() {
        assertEquals(
            listOf(
                DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
            ),
            grid(2026, 12).weekdays,
        )
    }

    @Test
    fun `December 2026 starts on Tuesday with two leading and two trailing days`() {
        val g = grid(2026, 12)
        assertEquals(5, g.weeks.size)
        assertEquals(2, g.leadingDays)
        assertEquals(2, g.trailingDays)
        assertEquals(LocalDate.of(2026, 11, 29), g.cells.first().date)
        assertFalse(g.cells.first().inCurrentMonth)
        assertEquals(LocalDate.of(2026, 12, 1), g.cells[2].date)
        assertTrue(g.cells[2].inCurrentMonth)
        assertEquals(LocalDate.of(2027, 1, 2), g.cells.last().date)
        // 2026-12-21 is a Monday: 4th row, 2nd column.
        assertEquals(LocalDate.of(2026, 12, 21), g.weeks[3][1].date)
    }

    @Test
    fun `February 2026 fits exactly four rows`() {
        val g = grid(2026, 2)
        assertEquals(4, g.weeks.size)
        assertEquals(0, g.leadingDays)
        assertEquals(0, g.trailingDays)
        assertEquals(LocalDate.of(2026, 2, 1), g.cells.first().date)
        assertEquals(LocalDate.of(2026, 2, 28), g.cells.last().date)
    }

    @Test
    fun `May 2026 needs six rows`() {
        val g = grid(2026, 5)
        assertEquals(6, g.weeks.size)
        assertEquals(5, g.leadingDays)
        assertEquals(6, g.trailingDays)
        assertEquals(LocalDate.of(2026, 4, 26), g.cells.first().date)
        assertEquals(LocalDate.of(2026, 6, 6), g.cells.last().date)
    }

    @Test
    fun `leap year February has 29 days`() {
        val g = grid(2024, 2)
        assertEquals(29, g.cells.count { it.inCurrentMonth })
        assertEquals(4, g.leadingDays) // 2024-02-01 is a Thursday
        assertEquals(LocalDate.of(2024, 2, 29), g.cells.last { it.inCurrentMonth }.date)
        assertEquals(LocalDate.of(2024, 3, 1), g.cells[33].date)
        assertEquals(5, g.weeks.size)
    }

    @Test
    fun `century rules for leap years`() {
        assertEquals(28, grid(2100, 2).cells.count { it.inCurrentMonth })
        assertEquals(29, grid(2000, 2).cells.count { it.inCurrentMonth })
    }

    @Test
    fun `cells are consecutive days`() {
        val cells = grid(2027, 1).cells
        cells.zipWithNext().forEach { (a, b) -> assertEquals(a.date.plusDays(1), b.date) }
    }

    @Test
    fun `monday-first grids are supported`() {
        val g = CalendarMonthGrid.of(YearMonth.of(2026, 12), DayOfWeek.MONDAY)
        assertEquals(1, g.leadingDays)
        assertEquals(DayOfWeek.MONDAY, g.weekdays.first())
        assertEquals(LocalDate.of(2026, 11, 30), g.cells.first().date)
    }

    @Test
    fun `compact amounts stay short enough for a calendar cell`() {
        assertEquals("0", CalendarMonthGrid.compactAmount(0))
        assertEquals("9,500", CalendarMonthGrid.compactAmount(9_500))
        assertEquals("3.5만", CalendarMonthGrid.compactAmount(35_000))
        assertEquals("10만", CalendarMonthGrid.compactAmount(100_000))
        assertEquals("128만", CalendarMonthGrid.compactAmount(1_284_000))
        assertEquals("1,234만", CalendarMonthGrid.compactAmount(12_345_678))
        assertEquals("1.2억", CalendarMonthGrid.compactAmount(123_456_789))
        assertEquals("-3.5만", CalendarMonthGrid.compactAmount(-35_000))
        for (amount in listOf(9_999L, 99_999L, 999_999L, 9_999_999L, 99_999_999L, 99_999_999_999L)) {
            assertTrue(CalendarMonthGrid.compactAmount(amount).length <= 6)
        }
    }

    // ----- day grouping used by the 일일 / 달력 tabs

    private val zone = ZoneId.of("Asia/Seoul")

    private fun tx(id: Long, type: TransactionType, amount: Long, at: LocalDateTime) = TransactionDetail(
        transaction = TransactionEntity(
            id = id,
            type = type,
            amount = amount,
            dateEpochMillis = at.atZone(zone).toInstant().toEpochMilli(),
            yearMonth = "${at.year}-${at.monthValue.toString().padStart(2, '0')}",
            accountId = 1,
            toAccountId = if (type == TransactionType.TRANSFER) 2 else null,
        ),
        categoryName = null,
        categoryIconKey = null,
        categoryColorHex = null,
        accountName = "현금",
        toAccountName = null,
    )

    @Test
    fun `groupByDay sorts newest day first and sums income and expense without transfers`() {
        val items = listOf(
            tx(1, TransactionType.EXPENSE, 5_000, LocalDateTime.of(2026, 12, 20, 9, 0)),
            tx(2, TransactionType.INCOME, 100_000, LocalDateTime.of(2026, 12, 21, 8, 0)),
            tx(3, TransactionType.EXPENSE, 12_000, LocalDateTime.of(2026, 12, 21, 23, 59)),
            tx(4, TransactionType.TRANSFER, 50_000, LocalDateTime.of(2026, 12, 21, 12, 0)),
            tx(5, TransactionType.EXPENSE, 3_000, LocalDateTime.of(2026, 12, 20, 0, 0)),
        )
        val sections = LedgerAggregator.groupByDay(items, zone)
        assertEquals(listOf(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 20)), sections.map { it.date })
        assertEquals(DayTotal(income = 100_000, expense = 12_000), sections[0].total)
        assertEquals(listOf(3L, 4L, 2L), sections[0].items.map { it.transaction.id })
        assertEquals(DayTotal(income = 0, expense = 8_000), sections[1].total)

        val byDay = LedgerAggregator.totalsByDay(items, zone)
        assertEquals(-8_000L, byDay.getValue(LocalDate.of(2026, 12, 20)).net)
        assertEquals(DayTotal(100_000, 20_000), LedgerAggregator.totalOf(items))
    }
}
