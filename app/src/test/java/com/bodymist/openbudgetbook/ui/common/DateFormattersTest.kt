package com.bodymist.openbudgetbook.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class DateFormattersTest {
    private val seoul = ZoneId.of("Asia/Seoul")

    @Test
    fun korean_display_strings() {
        assertEquals("2026년 12월", DateFormatters.formatYearMonth("2026-12"))
        assertEquals("21일 (월)", DateFormatters.formatDayWithWeekday(LocalDate.of(2026, 12, 21)))
        assertEquals("2026년 12월 21일 (월)", DateFormatters.formatFullDate(LocalDate.of(2026, 12, 21)))
        assertEquals("오후 2:05", DateFormatters.formatTime(LocalDateTime.of(2026, 12, 21, 14, 5)))
        assertEquals("오전 12:00", DateFormatters.formatTime(LocalDateTime.of(2026, 12, 21, 0, 0)))
    }

    @Test
    fun year_month_computation() {
        val millis = LocalDateTime.of(2026, 12, 31, 23, 30).atZone(seoul).toInstant().toEpochMilli()
        assertEquals("2026-12", DateFormatters.yearMonthOf(millis, seoul))
        assertEquals("2027-01", DateFormatters.yearMonthOf(millis, ZoneId.of("UTC+10")))
        assertEquals("2026-11", DateFormatters.previousYearMonth("2026-12"))
        assertEquals("2027-01", DateFormatters.nextYearMonth("2026-12"))
        assertEquals(listOf("2026-11", "2026-12", "2027-01"), DateFormatters.yearMonthsBetween("2026-11", "2027-01"))
        assertEquals(12, DateFormatters.yearMonthsOfYear(2026).size)
    }

    @Test
    fun period_range_respects_month_start_day() {
        val range = DateFormatters.periodRange("2026-12", 25, seoul)
        val start = LocalDate.of(2026, 12, 25).atStartOfDay(seoul).toInstant().toEpochMilli()
        val end = LocalDate.of(2027, 1, 25).atStartOfDay(seoul).toInstant().toEpochMilli()
        assertEquals(DateRange(start, end), range)
        assertEquals("2026-11", DateFormatters.periodYearMonthOf(LocalDate.of(2026, 12, 24), 25))
        assertEquals("2026-12", DateFormatters.periodYearMonthOf(LocalDate.of(2026, 12, 25), 25))
    }
}
