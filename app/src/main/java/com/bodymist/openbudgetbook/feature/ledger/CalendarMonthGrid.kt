package com.bodymist.openbudgetbook.feature.ledger

import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** One cell of a month calendar. Leading / trailing cells belong to the neighbouring months. */
data class CalendarCell(
    val date: LocalDate,
    val inCurrentMonth: Boolean,
)

/** Week rows (always 7 cells each) covering [month], 4 to 6 rows depending on the month. */
data class CalendarMonthGrid(
    val month: YearMonth,
    val firstDayOfWeek: DayOfWeek,
    val weeks: List<List<CalendarCell>>,
) {
    val cells: List<CalendarCell> get() = weeks.flatten()

    /** Days shown before the 1st (from the previous month). */
    val leadingDays: Int get() = cells.indexOfFirst { it.inCurrentMonth }

    /** Days shown after the last day (from the next month). */
    val trailingDays: Int get() = cells.size - cells.indexOfLast { it.inCurrentMonth } - 1

    /** Weekday headers in display order. */
    val weekdays: List<DayOfWeek> get() = List(7) { firstDayOfWeek.plus(it.toLong()) }

    companion object {
        /** Builds the grid; Korean calendars start on Sunday (일 ~ 토). */
        fun of(month: YearMonth, firstDayOfWeek: DayOfWeek = DayOfWeek.SUNDAY, monthStartDay: Int = 1): CalendarMonthGrid {
            val first = month.atDay(monthStartDay)
            val end = first.plusMonths(1)
            val leading = Math.floorMod(first.dayOfWeek.value - firstDayOfWeek.value, 7)
            val total = leading + month.lengthOfMonth()
            val rows = (total + 6) / 7
            val start = first.minusDays(leading.toLong())
            val cells = List(rows * 7) { i ->
                val date = start.plusDays(i.toLong())
                CalendarCell(date, date >= first && date < end)
            }
            return CalendarMonthGrid(month, firstDayOfWeek, cells.chunked(7))
        }

        /**
         * Short amount for a ~50dp calendar cell (Galaxy S25+ is 384dp wide / 7 columns):
         * `9,500`, `3.5만`, `128만`, `1,234만`, `1.2억`. Never more than 6 glyphs for amounts under 1,000억.
         */
        fun compactAmount(amount: Long): String {
            val sign = if (amount < 0) "-" else ""
            val abs = if (amount == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(amount)
            return sign + when {
                abs >= 100_000_000L -> CurrencyFormatter.formatCompact(abs)
                abs >= 1_000_000L -> CurrencyFormatter.formatNumber(abs / 10_000L) + "만"
                abs >= 10_000L -> CurrencyFormatter.formatCompact(abs)
                else -> CurrencyFormatter.formatNumber(abs)
            }
        }
    }
}
