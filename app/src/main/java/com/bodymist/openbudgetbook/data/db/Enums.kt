package com.bodymist.openbudgetbook.data.db

/** Kind of a ledger entry. Stored in Room by enum name. */
enum class TransactionType { INCOME, EXPENSE, TRANSFER }

/** Kind of a category. Transfers have no category. */
enum class CategoryType { INCOME, EXPENSE }

/** Kind of an account group (자산 그룹). */
enum class AccountGroupType {
    CASH,
    BANK,
    DEBIT_CARD,
    CREDIT_CARD,
    SAVINGS,
    LOAN,
    ;

    /** Groups whose accounts normally carry a negative (owed) balance. */
    val isLiabilityGroup: Boolean
        get() = this == CREDIT_CARD || this == LOAN
}

/** Lifecycle of a captured payment notification. */
enum class NotificationStatus { PENDING, APPROVED, IGNORED }

/** Well-known values for [TransactionEntity.source]. */
object TransactionSource {
    const val MANUAL = "MANUAL"
    const val NOTIFICATION = "NOTIFICATION"
    const val IMPORT = "IMPORT"
    const val RECURRING = "RECURRING"
}
