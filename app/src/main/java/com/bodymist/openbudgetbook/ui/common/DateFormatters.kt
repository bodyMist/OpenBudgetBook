package com.bodymist.openbudgetbook.ui.common

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Start (inclusive) and end (exclusive) epoch millis of a period. */
data class DateRange(val startMillis: Long, val endMillis: Long) {
    operator fun contains(epochMillis: Long): Boolean = epochMillis in startMillis until endMillis
}

/** Korean date helpers shared by all screens. `yearMonth` strings are always `yyyy-MM`. */
object DateFormatters {
    private val YEAR_MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM")

    // ----- yyyy-MM keys

    fun yearMonthOf(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        YearMonth.from(Instant.ofEpochMilli(epochMillis).atZone(zone)).format(YEAR_MONTH)

    fun yearMonthOf(date: LocalDate): String = YearMonth.from(date).format(YEAR_MONTH)

    fun parseYearMonth(yearMonth: String): YearMonth = YearMonth.parse(yearMonth, YEAR_MONTH)

    fun currentYearMonth(zone: ZoneId = ZoneId.systemDefault()): String = YearMonth.now(zone).format(YEAR_MONTH)

    fun shiftYearMonth(yearMonth: String, months: Long): String =
        parseYearMonth(yearMonth).plusMonths(months).format(YEAR_MONTH)

    fun previousYearMonth(yearMonth: String): String = shiftYearMonth(yearMonth, -1)

    fun nextYearMonth(yearMonth: String): String = shiftYearMonth(yearMonth, 1)

    /** Inclusive list of months, e.g. `2026-11..2027-01` -> `[2026-11, 2026-12, 2027-01]`. */
    fun yearMonthsBetween(fromYearMonth: String, toYearMonth: String): List<String> {
        val end = parseYearMonth(toYearMonth)
        val result = mutableListOf<String>()
        var cursor = parseYearMonth(fromYearMonth)
        while (!cursor.isAfter(end)) {
            result += cursor.format(YEAR_MONTH)
            cursor = cursor.plusMonths(1)
        }
        return result
    }

    /** The 12 months of [year]: `2026-01` .. `2026-12`. */
    fun yearMonthsOfYear(year: Int): List<String> = (1..12).map { YearMonth.of(year, it).format(YEAR_MONTH) }

    // ----- Accounting periods

    /** Calendar month range of [yearMonth]. */
    fun monthRange(yearMonth: String, zone: ZoneId = ZoneId.systemDefault()): DateRange =
        periodRange(yearMonth, 1, zone)

    /**
     * Accounting period labelled [yearMonth] when the month starts on [monthStartDay] (1..28).
     * E.g. start day 25 and `2026-12` -> 2026-12-25 00:00 until 2027-01-25 00:00.
     */
    fun periodRange(yearMonth: String, monthStartDay: Int, zone: ZoneId = ZoneId.systemDefault()): DateRange {
        val day = monthStartDay.coerceIn(1, 28)
        val start = parseYearMonth(yearMonth).atDay(day)
        val end = start.plusMonths(1)
        return DateRange(start.atStartOfDay(zone).toInstant().toEpochMilli(), end.atStartOfDay(zone).toInstant().toEpochMilli())
    }

    /** The accounting period label (`yyyy-MM`) that contains [date]. */
    fun periodYearMonthOf(date: LocalDate, monthStartDay: Int): String {
        val day = monthStartDay.coerceIn(1, 28)
        val ym = YearMonth.from(date)
        return (if (date.dayOfMonth >= day) ym else ym.minusMonths(1)).format(YEAR_MONTH)
    }

    fun dayRange(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): DateRange =
        DateRange(date.atStartOfDay(zone).toInstant().toEpochMilli(), date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())

    fun yearRange(year: Int, zone: ZoneId = ZoneId.systemDefault()): DateRange =
        DateRange(
            LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli(),
            LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli(),
        )

    // ----- Display strings

    /** `2026-12` -> `2026년 12월`. */
    fun formatYearMonth(yearMonth: String): String {
        val ym = parseYearMonth(yearMonth)
        return "${ym.year}년 ${ym.monthValue}월"
    }

    /** `2026-12` -> `12월`. */
    fun formatMonth(yearMonth: String): String = "${parseYearMonth(yearMonth).monthValue}월"

    /** `월`, `화`, ... `일`. */
    fun weekdayShort(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "월"
        DayOfWeek.TUESDAY -> "화"
        DayOfWeek.WEDNESDAY -> "수"
        DayOfWeek.THURSDAY -> "목"
        DayOfWeek.FRIDAY -> "금"
        DayOfWeek.SATURDAY -> "토"
        DayOfWeek.SUNDAY -> "일"
    }

    /** `2026-12-21` -> `21일 (월)`. */
    fun formatDayWithWeekday(date: LocalDate): String = "${date.dayOfMonth}일 (${weekdayShort(date.dayOfWeek)})"

    /** `2026-12-21` -> `12월 21일 (월)`. */
    fun formatMonthDay(date: LocalDate): String =
        "${date.monthValue}월 ${date.dayOfMonth}일 (${weekdayShort(date.dayOfWeek)})"

    /** `2026-12-21` -> `2026년 12월 21일 (월)`. */
    fun formatFullDate(date: LocalDate): String = "${date.year}년 " + formatMonthDay(date)

    /** `14:05` -> `오후 2:05`. */
    fun formatTime(dateTime: LocalDateTime): String {
        val hour = dateTime.hour
        val meridiem = if (hour < 12) "오전" else "오후"
        val h12 = when (val h = hour % 12) { 0 -> 12; else -> h }
        return "$meridiem $h12:" + dateTime.minute.toString().padStart(2, '0')
    }

    fun toLocalDate(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()

    fun toLocalDateTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDateTime =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDateTime()

    fun toEpochMillis(dateTime: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): Long =
        dateTime.atZone(zone).toInstant().toEpochMilli()
}
