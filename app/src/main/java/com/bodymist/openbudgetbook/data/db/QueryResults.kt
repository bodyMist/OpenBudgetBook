package com.bodymist.openbudgetbook.data.db

import androidx.room.Embedded

/** A transaction joined with display names of its category and accounts. */
data class TransactionDetail(
    @Embedded val transaction: TransactionEntity,
    val categoryName: String?,
    val categoryIconKey: String?,
    val categoryColorHex: Long?,
    val accountName: String?,
    val toAccountName: String?,
)

/** Sum of transactions for one category (null = uncategorized). */
data class CategoryTotal(
    val categoryId: Long?,
    val categoryName: String?,
    val iconKey: String?,
    val colorHex: Long?,
    val total: Long,
    val count: Int,
)

/** Income / expense totals for a `yyyy-MM` month. Transfers are excluded. */
data class MonthlyTotal(
    val yearMonth: String,
    val income: Long,
    val expense: Long,
) {
    val net: Long get() = income - expense
}

/** Minimal projection for bucketing trend data in the device time zone. */
data class DatedAmount(val dateEpochMillis: Long, val type: TransactionType, val amount: Long)

/** Income / expense totals for an arbitrary period. */
data class PeriodTotal(
    val income: Long,
    val expense: Long,
) {
    val net: Long get() = income - expense
}

/**
 * Raw money movement aggregated per account. One account may appear in two rows
 * (once as a source, once as a transfer destination); consumers must sum them.
 */
data class AccountMovement(
    val accountId: Long,
    val incomeSum: Long,
    val expenseSum: Long,
    val transferOutSum: Long,
    val transferInSum: Long,
)
