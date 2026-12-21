package com.bodymist.openbudgetbook.feature.ledger

import com.bodymist.openbudgetbook.data.db.TransactionDetail
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import java.time.LocalDate
import java.time.ZoneId

/** Income / expense of a day (transfers excluded). */
data class DayTotal(val income: Long = 0, val expense: Long = 0) {
    val net: Long get() = income - expense
    val isEmpty: Boolean get() = income == 0L && expense == 0L
}

/** Transactions of one local day, newest first. */
data class DaySection(
    val date: LocalDate,
    val total: DayTotal,
    val items: List<TransactionDetail>,
)

/** Grouping and totals shared by the daily, calendar and search views. */
object LedgerAggregator {
    fun totalOf(items: List<TransactionDetail>): DayTotal {
        var income = 0L
        var expense = 0L
        for (d in items) {
            when (d.transaction.type) {
                TransactionType.INCOME -> income += d.transaction.amount
                TransactionType.EXPENSE -> expense += d.transaction.amount
                TransactionType.TRANSFER -> Unit
            }
        }
        return DayTotal(income, expense)
    }

    /** Sections by local date, newest day first; inside a day the latest entry comes first. */
    fun groupByDay(items: List<TransactionDetail>, zone: ZoneId = ZoneId.systemDefault()): List<DaySection> =
        items
            .groupBy { DateFormatters.toLocalDate(it.transaction.dateEpochMillis, zone) }
            .toSortedMap(compareByDescending { it })
            .map { (date, list) ->
                val sorted = list.sortedWith(
                    compareByDescending<TransactionDetail> { it.transaction.dateEpochMillis }
                        .thenByDescending { it.transaction.id },
                )
                DaySection(date, totalOf(sorted), sorted)
            }

    fun totalsByDay(items: List<TransactionDetail>, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, DayTotal> =
        items
            .groupBy { DateFormatters.toLocalDate(it.transaction.dateEpochMillis, zone) }
            .mapValues { (_, list) -> totalOf(list) }
}
