package com.bodymist.openbudgetbook.data.repository

import androidx.room.withTransaction
import com.bodymist.openbudgetbook.data.db.AccountEntity
import com.bodymist.openbudgetbook.data.db.AccountGroupEntity
import com.bodymist.openbudgetbook.data.db.BudgetDatabase
import com.bodymist.openbudgetbook.data.db.BudgetEntity
import com.bodymist.openbudgetbook.data.db.CategoryEntity
import com.bodymist.openbudgetbook.data.db.CategoryTotal
import com.bodymist.openbudgetbook.data.db.CategoryType
import com.bodymist.openbudgetbook.data.db.MonthlyTotal
import com.bodymist.openbudgetbook.data.db.NotificationStatus
import com.bodymist.openbudgetbook.data.db.PendingNotificationEntity
import com.bodymist.openbudgetbook.data.db.PeriodTotal
import com.bodymist.openbudgetbook.data.db.TransactionDetail
import com.bodymist.openbudgetbook.data.db.TransactionEntity
import com.bodymist.openbudgetbook.data.db.TransactionSource
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

/** A budget line with the amount already spent in its month. */
data class BudgetProgress(
    val budget: BudgetEntity,
    val categoryName: String?,
    val spent: Long,
) {
    val remaining: Long get() = budget.amount - spent
    val ratio: Float get() = if (budget.amount <= 0) 0f else spent.toFloat() / budget.amount
}

/**
 * Single entry point for ledger data used by every feature screen.
 * All writes keep `yearMonth`, timestamps and referential cleanup consistent.
 */
class BudgetRepository(
    private val database: BudgetDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zoneProvider: () -> ZoneId = ZoneId::systemDefault,
    val monthStartDay: Int = 1,
) {
    private val groupDao = database.accountGroupDao()
    private val accountDao = database.accountDao()
    private val categoryDao = database.categoryDao()
    private val transactionDao = database.transactionDao()
    private val budgetDao = database.budgetDao()
    private val notificationDao = database.pendingNotificationDao()

    // ---------------------------------------------------------------- Transactions

    fun currentPeriod(): String = DateFormatters.periodYearMonthOf(LocalDate.now(zoneProvider()), monthStartDay)

    fun periodRange(yearMonth: String) = DateFormatters.periodRange(yearMonth, monthStartDay, zoneProvider())

    fun observeTransactionsByYearMonth(yearMonth: String): Flow<List<TransactionDetail>> =
        periodRange(yearMonth).let { observeTransactionsInRange(it.startMillis, it.endMillis) }

    /** [startMillis] inclusive, [endMillis] exclusive. */
    fun observeTransactionsInRange(startMillis: Long, endMillis: Long): Flow<List<TransactionDetail>> =
        transactionDao.observeByDateRange(startMillis, endMillis)

    fun observeTransactionsByAccount(accountId: Long): Flow<List<TransactionDetail>> =
        transactionDao.observeByAccount(accountId)

    fun observeTransactionsByAccountInRange(accountId: Long, startMillis: Long, endMillis: Long) =
        transactionDao.observeByAccountAndDateRange(accountId, startMillis, endMillis)

    fun observeTransactionsByCategory(categoryId: Long?, yearMonth: String, type: TransactionType): Flow<List<TransactionDetail>> =
        periodRange(yearMonth).let { transactionDao.observeCategoryInRange(categoryId, type, it.startMillis, it.endMillis) }

    fun searchTransactions(query: String): Flow<List<TransactionDetail>> =
        transactionDao.search(query.trim().replace("%", "").replace("_", ""))

    fun observeTransaction(id: Long): Flow<TransactionEntity?> = transactionDao.observeById(id)

    suspend fun getTransaction(id: Long): TransactionEntity? = transactionDao.getById(id)

    fun observeCategoryTotals(yearMonth: String, type: TransactionType): Flow<List<CategoryTotal>> =
        periodRange(yearMonth).let { observeCategoryTotalsInRange(it.startMillis, it.endMillis, type) }

    fun observeCategoryTotalsInRange(startMillis: Long, endMillis: Long, type: TransactionType) =
        transactionDao.observeCategoryTotalsInRange(startMillis, endMillis, type)

    /**
     * Income / expense per month from [fromYearMonth] to [toYearMonth] inclusive.
     * Months without entries are filled with zeros so charts get a continuous axis.
     */
    fun observeMonthlyTotals(fromYearMonth: String, toYearMonth: String): Flow<List<MonthlyTotal>> {
        val months = DateFormatters.yearMonthsBetween(fromYearMonth, toYearMonth)
        val zone = zoneProvider()
        val start = DateFormatters.periodRange(fromYearMonth, monthStartDay, zone).startMillis
        val end = DateFormatters.periodRange(toYearMonth, monthStartDay, zone).endMillis
        return transactionDao.observeAmountsInRange(start, end).map { rows ->
            val totals = months.associateWith { MonthlyTotal(it, 0, 0) }.toMutableMap()
            for (row in rows) {
                val date = DateFormatters.toLocalDate(row.dateEpochMillis, zone)
                val key = DateFormatters.periodYearMonthOf(date, monthStartDay)
                val total = totals.getValue(key)
                totals[key] = when (row.type) {
                    TransactionType.INCOME -> total.copy(income = total.income + row.amount)
                    TransactionType.EXPENSE -> total.copy(expense = total.expense + row.amount)
                    TransactionType.TRANSFER -> continue
                }
            }
            totals.values.toList()
        }.flowOn(Dispatchers.Default)
    }

    fun observePeriodTotal(startMillis: Long, endMillis: Long): Flow<PeriodTotal> =
        transactionDao.observePeriodTotal(startMillis, endMillis)

    /** Inserts when `id == 0`, otherwise updates. Returns the row id. */
    suspend fun saveTransaction(transaction: TransactionEntity): Long = database.withTransaction {
        val normalized = normalize(transaction)
        require(accountDao.getById(normalized.accountId) != null) { "자산을 다시 선택해 주세요." }
        normalized.toAccountId?.let {
            require(accountDao.getById(it) != null) { "입금 자산을 다시 선택해 주세요." }
        }
        normalized.categoryId?.let {
            require(categoryDao.getById(it)?.type?.name == normalized.type.name) { "분류를 다시 선택해 주세요." }
        }
        checkCapacity(normalized.amount, transactionId = normalized.id)
        if (normalized.id == 0L) {
            transactionDao.insert(normalized)
        } else {
            require(transactionDao.getById(normalized.id) != null) { "내역을 찾을 수 없습니다." }
            transactionDao.update(normalized)
            normalized.id
        }
    }

    private suspend fun checkCapacity(amount: Long, transactionId: Long = 0, accountId: Long = 0) {
        val capacity = remainingCapacity(Long.MAX_VALUE, accountDao.openingMagnitude(accountId))
        remainingCapacity(remainingCapacity(capacity, transactionDao.totalAmount(transactionId)), amount)
    }

    suspend fun deleteTransaction(id: Long) = transactionDao.deleteById(id)

    private fun normalize(tx: TransactionEntity): TransactionEntity {
        require(tx.amount in 1..MAX_TRANSACTION_AMOUNT) { "금액은 1원 이상 15자리 이하여야 합니다." }
        if (tx.type == TransactionType.TRANSFER) {
            requireNotNull(tx.toAccountId) { "transfer needs toAccountId" }
            require(tx.toAccountId != tx.accountId) { "transfer accounts must differ" }
        }
        val now = clock()
        return tx.copy(
            yearMonth = DateFormatters.yearMonthOf(tx.dateEpochMillis, zoneProvider()),
            categoryId = if (tx.type == TransactionType.TRANSFER) null else tx.categoryId,
            toAccountId = if (tx.type == TransactionType.TRANSFER) tx.toAccountId else null,
            installmentMonths = tx.installmentMonths?.takeIf { it > 1 },
            createdAt = if (tx.id == 0L || tx.createdAt == 0L) now else tx.createdAt,
            updatedAt = now,
        )
    }

    // ---------------------------------------------------------------- Accounts & balances

    fun observeAccountGroups(): Flow<List<AccountGroupEntity>> = groupDao.observeAll()

    fun observeAccounts(): Flow<List<AccountEntity>> = accountDao.observeAll()

    fun observeActiveAccounts(): Flow<List<AccountEntity>> = accountDao.observeActive()

    fun observeAccount(id: Long): Flow<AccountEntity?> = accountDao.observeById(id)

    suspend fun getAccount(id: Long): AccountEntity? = accountDao.getById(id)

    /** Every account (archived included) with its double-entry balance, in display order. */
    fun observeAccountBalances(): Flow<List<AccountBalance>> = combine(
        accountDao.observeAll(),
        groupDao.observeAll(),
        transactionDao.observeAccountMovements(),
    ) { accounts, groups, movements ->
        val balances = AccountBalanceCalculator.balancesFromMovements(accounts, movements)
        AccountBalanceCalculator.accountBalances(accounts, groups, balances)
    }

    fun observeAssetSummary(includeArchived: Boolean = false): Flow<AssetSummary> =
        observeAccountBalances().map { AccountBalanceCalculator.summarize(it, includeArchived) }

    suspend fun saveAccountGroup(group: AccountGroupEntity): Long =
        if (group.id == 0L) groupDao.insert(group) else groupDao.update(group).let { group.id }

    /** Fails if the group still has accounts. */
    suspend fun deleteAccountGroup(group: AccountGroupEntity) = database.withTransaction {
        check(accountDao.countInGroup(group.id) == 0) { "group still has accounts" }
        groupDao.delete(group)
    }

    suspend fun saveAccount(account: AccountEntity): Long = database.withTransaction {
        require(account.name.isNotBlank()) { "account name is blank" }
        require(groupDao.getById(account.groupId) != null) { "계좌 그룹을 다시 선택해 주세요." }
        require(account.id == 0L || accountDao.getById(account.id) != null) { "계좌를 찾을 수 없습니다." }
        account.linkedAccountId?.let {
            require(it != account.id && accountDao.getById(it) != null) { "결제 계좌를 다시 선택해 주세요." }
        }
        checkCapacity(account.initialBalance, accountId = account.id)
        val normalized = if (account.isCreditCard) account else account.copy(billingDay = null, paymentDay = null)
        require(listOfNotNull(normalized.billingDay, normalized.paymentDay).all { it in 1..31 })
        if (normalized.id == 0L) accountDao.insert(normalized) else accountDao.update(normalized).let { normalized.id }
    }

    suspend fun setAccountArchived(id: Long, archived: Boolean) = accountDao.setArchived(id, archived)

    /** Deletes the account together with every transaction that touches it. */
    suspend fun deleteAccount(account: AccountEntity) = database.withTransaction {
        transactionDao.deleteByAccount(account.id)
        accountDao.clearLinksTo(account.id)
        notificationDao.clearAccount(account.id)
        accountDao.delete(account)
    }

    // ---------------------------------------------------------------- Categories

    fun observeCategories(): Flow<List<CategoryEntity>> = categoryDao.observeAll()

    fun observeActiveCategories(type: CategoryType): Flow<List<CategoryEntity>> =
        categoryDao.observeActiveByType(type)

    suspend fun getCategory(id: Long): CategoryEntity? = categoryDao.getById(id)

    suspend fun saveCategory(category: CategoryEntity): Long {
        require(category.name.isNotBlank()) { "category name is blank" }
        return if (category.id == 0L) categoryDao.insert(category) else categoryDao.update(category).let { category.id }
    }

    suspend fun setCategoryArchived(id: Long, archived: Boolean) = categoryDao.setArchived(id, archived)

    /** Deletes the category; its transactions become uncategorized and its budgets are removed. */
    suspend fun deleteCategory(category: CategoryEntity) = database.withTransaction {
        transactionDao.clearCategory(category.id)
        notificationDao.clearCategory(category.id)
        budgetDao.deleteByCategory(category.id)
        categoryDao.delete(category)
    }

    // ---------------------------------------------------------------- Budgets

    fun observeBudgets(yearMonth: String): Flow<List<BudgetEntity>> = budgetDao.observeByYearMonth(yearMonth)

    fun observeOverallBudget(yearMonth: String): Flow<BudgetEntity?> = budgetDao.observeOverall(yearMonth)

    /** Budgets of [yearMonth] with the expense spent against each (overall = all expenses). */
    fun observeBudgetProgress(yearMonth: String): Flow<List<BudgetProgress>> = combine(
        budgetDao.observeByYearMonth(yearMonth),
        observeCategoryTotals(yearMonth, TransactionType.EXPENSE),
        categoryDao.observeAll(),
    ) { budgets, totals, categories ->
        val spentByCategory = totals.associate { it.categoryId to it.total }
        val totalSpent = totals.sumOf { it.total }
        val names = categories.associate { it.id to it.name }
        budgets.map { b ->
            BudgetProgress(
                budget = b,
                categoryName = b.categoryId?.let(names::get),
                spent = if (b.categoryId == null) totalSpent else spentByCategory[b.categoryId] ?: 0L,
            )
        }
    }

    /** Creates or replaces the budget for ([yearMonth], [categoryId]); amount <= 0 removes it. */
    suspend fun setBudget(yearMonth: String, categoryId: Long?, amount: Long) = database.withTransaction {
        if (categoryId != null && amount > 0) {
            require(categoryDao.getById(categoryId)?.type == CategoryType.EXPENSE) { "지출 분류를 다시 선택해 주세요." }
        }
        val existing = budgetDao.find(yearMonth, categoryId)
        when {
            amount <= 0 -> existing?.let { budgetDao.delete(it) }
            existing != null -> budgetDao.upsert(existing.copy(amount = amount))
            else -> budgetDao.insert(BudgetEntity(yearMonth = yearMonth, categoryId = categoryId, amount = amount))
        }
        Unit
    }

    suspend fun deleteBudget(budget: BudgetEntity) = budgetDao.delete(budget)

    /** Copies every budget of [fromYearMonth] into [toYearMonth], replacing matching lines. */
    suspend fun copyBudgets(fromYearMonth: String, toYearMonth: String) = database.withTransaction {
        for (b in budgetDao.getByYearMonth(fromYearMonth)) {
            val existing = budgetDao.find(toYearMonth, b.categoryId)
            budgetDao.upsert(BudgetEntity(id = existing?.id ?: 0, yearMonth = toYearMonth, categoryId = b.categoryId, amount = b.amount))
        }
    }

    // ---------------------------------------------------------------- Pending notifications

    fun observePendingNotifications(status: NotificationStatus = NotificationStatus.PENDING) =
        notificationDao.observeByStatus(status)

    fun observePendingNotificationCount(): Flow<Int> = notificationDao.observePendingCount()

    suspend fun getPendingNotification(id: Long): PendingNotificationEntity? = notificationDao.getById(id)

    /** Returns the new id, or null when an identical notification arrived in the last [dedupeWindowMillis]. */
    suspend fun addPendingNotification(
        notification: PendingNotificationEntity,
        dedupeWindowMillis: Long = 60_000,
    ): Long? = database.withTransaction {
        val similar = notificationDao.countSimilarSince(
            notification.packageName,
            notification.rawText,
            notification.receivedAt - dedupeWindowMillis,
        )
        if (similar > 0) null else notificationDao.insert(notification)
    }

    suspend fun updatePendingNotification(notification: PendingNotificationEntity) = notificationDao.update(notification)

    suspend fun ignorePendingNotification(id: Long) = notificationDao.updateStatus(id, NotificationStatus.IGNORED)

    suspend fun deletePendingNotification(notification: PendingNotificationEntity) = notificationDao.delete(notification)

    suspend fun purgeResolvedNotifications(beforeMillis: Long): Int = notificationDao.deleteResolvedBefore(beforeMillis)

    /**
     * Atomically records the notification as a transaction and marks it APPROVED.
     * Unspecified values fall back to what the parser extracted.
     * @return the new transaction id.
     */
    suspend fun approvePendingNotification(
        notificationId: Long,
        accountId: Long? = null,
        categoryId: Long? = null,
        amount: Long? = null,
        type: TransactionType? = null,
        title: String? = null,
        memo: String = "",
        dateEpochMillis: Long? = null,
        toAccountId: Long? = null,
        installmentMonths: Int? = null,
    ): Long = database.withTransaction {
        val n = requireNotNull(notificationDao.getById(notificationId)) { "notification $notificationId not found" }
        check(n.status == NotificationStatus.PENDING) { "notification $notificationId is already ${n.status}" }
        val tx = TransactionEntity(
            type = type ?: n.parsedType,
            amount = requireNotNull(amount ?: n.parsedAmount) { "amount unknown" },
            dateEpochMillis = dateEpochMillis ?: n.receivedAt,
            yearMonth = "",
            categoryId = categoryId ?: n.matchedCategoryId,
            accountId = requireNotNull(accountId ?: n.matchedAccountId) { "account unknown" },
            toAccountId = toAccountId,
            title = title ?: n.parsedMerchant ?: n.rawTitle,
            memo = memo,
            installmentMonths = installmentMonths,
            source = TransactionSource.NOTIFICATION,
        )
        val id = saveTransaction(tx)
        notificationDao.updateStatus(n.id, NotificationStatus.APPROVED)
        id
    }
}
