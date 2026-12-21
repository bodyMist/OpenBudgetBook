package com.bodymist.openbudgetbook.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Money amounts are stored as [Long] in KRW (원). No fractional units.
 * Foreign keys are intentionally not declared; referential cleanup is done in
 * [com.bodymist.openbudgetbook.data.repository.BudgetRepository] so that imports and
 * seeding never fail on ordering.
 */

@Entity(tableName = "account_groups")
data class AccountGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountGroupType,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "accounts",
    indices = [Index("groupId")],
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val name: String,
    /** Opening balance. Negative for an existing card debt or loan. */
    val initialBalance: Long = 0,
    val isCreditCard: Boolean = false,
    /** Credit card statement closing day (1..31), null if not a card. */
    val billingDay: Int? = null,
    /** Credit card payment (결제) day (1..31), null if not a card. */
    val paymentDay: Int? = null,
    /** Account a card is paid from / linked to. */
    val linkedAccountId: Long? = null,
    val memo: String = "",
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
)

@Entity(tableName = "categories", indices = [Index("type")])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: CategoryType,
    /** Key understood by `ui.common.CategoryIconMapper`. */
    val iconKey: String,
    /** ARGB color, e.g. 0xFFE5534B. */
    val colorHex: Long,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
)

@Entity(
    tableName = "transactions",
    indices = [
        Index("yearMonth"),
        Index("dateEpochMillis"),
        Index("accountId"),
        Index("toAccountId"),
        Index("categoryId"),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TransactionType,
    /** Always positive; [type] determines the direction. */
    val amount: Long,
    val dateEpochMillis: Long,
    /** Calendar month of [dateEpochMillis] in the device zone, `yyyy-MM`. */
    val yearMonth: String,
    /** Null for transfers. */
    val categoryId: Long? = null,
    /** Source account (income target / expense source / transfer origin). */
    val accountId: Long,
    /** Transfer destination; only set when [type] is TRANSFER. */
    val toAccountId: Long? = null,
    val title: String = "",
    val memo: String = "",
    /** Card installment months (할부 개월), null or 1 for a lump-sum payment. */
    val installmentMonths: Int? = null,
    /** See [TransactionSource]. */
    val source: String = TransactionSource.MANUAL,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

@Entity(
    tableName = "budgets",
    indices = [Index(value = ["yearMonth", "categoryId"], unique = true)],
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val yearMonth: String,
    /** Null means the overall monthly budget. */
    val categoryId: Long? = null,
    val amount: Long,
)

@Entity(
    tableName = "pending_notifications",
    indices = [Index("status"), Index("receivedAt")],
)
data class PendingNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val rawTitle: String,
    val rawText: String,
    val parsedAmount: Long? = null,
    val parsedMerchant: String? = null,
    val parsedType: TransactionType = TransactionType.EXPENSE,
    val parsedCardHint: String? = null,
    val matchedAccountId: Long? = null,
    val matchedCategoryId: Long? = null,
    val receivedAt: Long,
    val status: NotificationStatus = NotificationStatus.PENDING,
)
