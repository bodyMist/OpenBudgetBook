@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@file:UseSerializers(GroupSerializer::class, AccountSerializer::class, CategorySerializer::class,
    TransactionSerializer::class, BudgetSerializer::class)

package com.bodymist.openbudgetbook.data.backup

import com.bodymist.openbudgetbook.data.db.AccountGroupType
import com.bodymist.openbudgetbook.data.db.AccountEntity
import com.bodymist.openbudgetbook.data.db.AccountGroupEntity
import com.bodymist.openbudgetbook.data.db.BudgetEntity
import com.bodymist.openbudgetbook.data.db.CategoryEntity
import com.bodymist.openbudgetbook.data.db.CategoryType
import com.bodymist.openbudgetbook.data.db.TransactionEntity
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.data.repository.MAX_TRANSACTION_AMOUNT
import com.bodymist.openbudgetbook.data.repository.remainingCapacity
import kotlinx.serialization.Serializable
import kotlinx.serialization.KSerializer
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.UseSerializers
import java.time.YearMonth

// Version 1 records explicitly enumerate persisted fields. Room-only changes do not alter the wire format.
internal abstract class RecordSerializer<T, R>(
    private val serializer: KSerializer<R>,
    private val toRecord: (T) -> R,
    private val fromRecord: (R) -> T,
) : KSerializer<T> {
    override val descriptor = serializer.descriptor
    override fun serialize(encoder: Encoder, value: T) = serializer.serialize(encoder, toRecord(value))
    override fun deserialize(decoder: Decoder): T = fromRecord(serializer.deserialize(decoder))
}

@Serializable
internal data class AccountGroupRecord(
    val id: Long,
    val name: String,
    val type: AccountGroupType,
    val sortOrder: Int,
)

internal object GroupSerializer : RecordSerializer<AccountGroupEntity, AccountGroupRecord>(
    AccountGroupRecord.serializer(),
    { AccountGroupRecord(it.id, it.name, it.type, it.sortOrder) },
    { AccountGroupEntity(it.id, it.name, it.type, it.sortOrder) },
)

@Serializable
internal data class AccountRecord(
    val id: Long,
    val groupId: Long,
    val name: String,
    val initialBalance: Long,
    val isCreditCard: Boolean,
    val billingDay: Int?,
    val paymentDay: Int?,
    val linkedAccountId: Long?,
    val memo: String,
    val sortOrder: Int,
    val isArchived: Boolean,
)

internal object AccountSerializer : RecordSerializer<AccountEntity, AccountRecord>(
    AccountRecord.serializer(),
    { AccountRecord(
        it.id, it.groupId, it.name, it.initialBalance, it.isCreditCard,
        it.billingDay, it.paymentDay, it.linkedAccountId, it.memo, it.sortOrder,
        it.isArchived,
    ) },
    { AccountEntity(
        it.id, it.groupId, it.name, it.initialBalance, it.isCreditCard,
        it.billingDay, it.paymentDay, it.linkedAccountId, it.memo, it.sortOrder,
        it.isArchived,
    ) },
)

@Serializable
internal data class CategoryRecord(
    val id: Long,
    val name: String,
    val type: CategoryType,
    val iconKey: String,
    val colorHex: Long,
    val sortOrder: Int,
    val isArchived: Boolean,
)

internal object CategorySerializer : RecordSerializer<CategoryEntity, CategoryRecord>(
    CategoryRecord.serializer(),
    { CategoryRecord(it.id, it.name, it.type, it.iconKey, it.colorHex, it.sortOrder, it.isArchived) },
    { CategoryEntity(it.id, it.name, it.type, it.iconKey, it.colorHex, it.sortOrder, it.isArchived) },
)

@Serializable
internal data class TransactionRecord(
    val id: Long,
    val type: TransactionType,
    val amount: Long,
    val dateEpochMillis: Long,
    val yearMonth: String,
    val categoryId: Long?,
    val accountId: Long,
    val toAccountId: Long?,
    val title: String,
    val memo: String,
    val installmentMonths: Int?,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long,
)

internal object TransactionSerializer : RecordSerializer<TransactionEntity, TransactionRecord>(
    TransactionRecord.serializer(),
    { TransactionRecord(
        it.id, it.type, it.amount, it.dateEpochMillis, it.yearMonth,
        it.categoryId, it.accountId, it.toAccountId, it.title, it.memo,
        it.installmentMonths, it.source, it.createdAt, it.updatedAt,
    ) },
    { TransactionEntity(
        it.id, it.type, it.amount, it.dateEpochMillis, it.yearMonth,
        it.categoryId, it.accountId, it.toAccountId, it.title, it.memo,
        it.installmentMonths, it.source, it.createdAt, it.updatedAt,
    ) },
)

@Serializable
internal data class BudgetRecord(
    val id: Long,
    val yearMonth: String,
    val categoryId: Long?,
    val amount: Long,
)

internal object BudgetSerializer : RecordSerializer<BudgetEntity, BudgetRecord>(
    BudgetRecord.serializer(),
    { BudgetRecord(it.id, it.yearMonth, it.categoryId, it.amount) },
    { BudgetEntity(it.id, it.yearMonth, it.categoryId, it.amount) },
)

@Serializable
data class BudgetBackupSnapshot(
    val schemaVersion: Int = 1,
    val exportedAt: Long,
    val accountGroups: List<AccountGroupEntity>,
    val accounts: List<AccountEntity>,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val budgets: List<BudgetEntity>,
) {
    internal fun validate() {
        require(schemaVersion == 1 && exportedAt >= 0)
        val groups = accountGroups.uniqueIds { it.id }
        require(groups.isNotEmpty())
        var capacity = Long.MAX_VALUE
        val accountIds = accounts.uniqueIds { it.id }
        categories.uniqueIds { it.id }
        transactions.uniqueIds { it.id }
        budgets.uniqueIds { it.id }
        val types = categories.associate { it.id to it.type }
        require(accountGroups.all { it.name.isNotBlank() } && categories.all { it.name.isNotBlank() })
        accounts.forEach {
            capacity = remainingCapacity(capacity, it.initialBalance)
            require(it.name.isNotBlank() && it.groupId in groups)
            require(it.linkedAccountId == null || (it.linkedAccountId in accountIds && it.linkedAccountId != it.id))
            require(listOfNotNull(it.billingDay, it.paymentDay).all { day -> day in 1..31 })
        }
        transactions.forEach {
            YearMonth.parse(it.yearMonth)
            require(it.amount in 1..MAX_TRANSACTION_AMOUNT && it.accountId in accountIds && (it.installmentMonths ?: 1) >= 1)
            capacity = remainingCapacity(capacity, it.amount)
            if (it.type == TransactionType.TRANSFER) {
                require(it.categoryId == null && it.toAccountId in accountIds && it.toAccountId != it.accountId)
            } else {
                require(it.toAccountId == null)
                require(it.categoryId == null || types[it.categoryId]?.name == it.type.name)
            }
        }
        require(budgets.distinctBy { it.yearMonth to it.categoryId }.size == budgets.size)
        budgets.forEach {
            YearMonth.parse(it.yearMonth)
            require(it.amount > 0 && (it.categoryId == null || types[it.categoryId] == CategoryType.EXPENSE))
        }
    }

    private fun <T> List<T>.uniqueIds(id: (T) -> Long): Set<Long> =
        mapTo(mutableSetOf(), id).also { ids -> require(ids.size == size && ids.all { it in 1 until Long.MAX_VALUE }) }
}

sealed interface BackupImportResult {
    data class Success(val transactionCount: Int) : BackupImportResult
    data object InvalidBackup : BackupImportResult
}
