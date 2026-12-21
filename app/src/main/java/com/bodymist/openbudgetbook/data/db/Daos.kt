package com.bodymist.openbudgetbook.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// Shared projection for TransactionDetail list queries.
private const val DETAIL_SELECT = """
    SELECT t.*,
           c.name AS categoryName, c.iconKey AS categoryIconKey, c.colorHex AS categoryColorHex,
           a.name AS accountName, ta.name AS toAccountName
    FROM transactions t
    LEFT JOIN categories c ON c.id = t.categoryId
    LEFT JOIN accounts a ON a.id = t.accountId
    LEFT JOIN accounts ta ON ta.id = t.toAccountId
"""
private const val ORDER = " ORDER BY t.dateEpochMillis DESC, t.id DESC"

@Dao
interface AccountGroupDao {
    @Query("SELECT * FROM account_groups ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<AccountGroupEntity>>

    @Query("SELECT * FROM account_groups ORDER BY sortOrder, id")
    suspend fun getAll(): List<AccountGroupEntity>

    @Query("SELECT * FROM account_groups WHERE id = :id")
    suspend fun getById(id: Long): AccountGroupEntity?

    @Query("SELECT COUNT(*) FROM account_groups")
    suspend fun count(): Int

    @Insert
    suspend fun insert(group: AccountGroupEntity): Long

    @Insert
    suspend fun insertAll(groups: List<AccountGroupEntity>): List<Long>

    @Upsert
    suspend fun upsert(group: AccountGroupEntity): Long

    @Update
    suspend fun update(group: AccountGroupEntity)

    @Delete
    suspend fun delete(group: AccountGroupEntity)
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE isArchived = 0 ORDER BY sortOrder, id")
    fun observeActive(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE groupId = :groupId ORDER BY sortOrder, id")
    fun observeByGroup(groupId: Long): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE id = :id")
    fun observeById(id: Long): Flow<AccountEntity?>

    @Query("SELECT * FROM accounts ORDER BY sortOrder, id")
    suspend fun getAll(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: Long): AccountEntity?

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    @Query("SELECT COALESCE(SUM(ABS(initialBalance)), 0) FROM accounts WHERE id != :exceptId")
    suspend fun openingMagnitude(exceptId: Long): Long

    @Query("SELECT COUNT(*) FROM accounts WHERE groupId = :groupId")
    suspend fun countInGroup(groupId: Long): Int

    @Insert
    suspend fun insert(account: AccountEntity): Long

    @Upsert
    suspend fun upsert(account: AccountEntity): Long

    @Update
    suspend fun update(account: AccountEntity)

    @Query("UPDATE accounts SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("UPDATE accounts SET linkedAccountId = NULL WHERE linkedAccountId = :accountId")
    suspend fun clearLinksTo(accountId: Long)

    @Delete
    suspend fun delete(account: AccountEntity)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY type, sortOrder, id")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE type = :type AND isArchived = 0 ORDER BY sortOrder, id")
    fun observeActiveByType(type: CategoryType): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY type, sortOrder, id")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: Long): CategoryEntity?

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM categories WHERE type = :type")
    suspend fun countByType(type: CategoryType): Int

    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Insert
    suspend fun insertAll(categories: List<CategoryEntity>): List<Long>

    @Upsert
    suspend fun upsert(category: CategoryEntity): Long

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("UPDATE categories SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Delete
    suspend fun delete(category: CategoryEntity)
}

@Dao
interface TransactionDao {
    @Query(DETAIL_SELECT + " WHERE t.yearMonth = :yearMonth" + ORDER)
    fun observeByYearMonth(yearMonth: String): Flow<List<TransactionDetail>>

    /** [startMillis] inclusive, [endMillis] exclusive. */
    @Query(DETAIL_SELECT + " WHERE t.dateEpochMillis >= :startMillis AND t.dateEpochMillis < :endMillis" + ORDER)
    fun observeByDateRange(startMillis: Long, endMillis: Long): Flow<List<TransactionDetail>>

    /** Every entry touching the account, including transfers into it. */
    @Query(DETAIL_SELECT + " WHERE t.accountId = :accountId OR t.toAccountId = :accountId" + ORDER)
    fun observeByAccount(accountId: Long): Flow<List<TransactionDetail>>

    @Query(
        DETAIL_SELECT +
            " WHERE (t.accountId = :accountId OR t.toAccountId = :accountId)" +
            " AND t.dateEpochMillis >= :startMillis AND t.dateEpochMillis < :endMillis" + ORDER,
    )
    fun observeByAccountAndDateRange(accountId: Long, startMillis: Long, endMillis: Long): Flow<List<TransactionDetail>>

    @Query(DETAIL_SELECT + " WHERE t.categoryId IS :categoryId AND t.type = :type" +
        " AND t.dateEpochMillis >= :startMillis AND t.dateEpochMillis < :endMillis" + ORDER)
    fun observeCategoryInRange(categoryId: Long?, type: TransactionType, startMillis: Long, endMillis: Long): Flow<List<TransactionDetail>>

    /** Case-insensitive (ASCII) LIKE search over title and memo. */
    @Query(
        DETAIL_SELECT +
            " WHERE t.title LIKE '%' || :query || '%' OR t.memo LIKE '%' || :query || '%'" + ORDER,
    )
    fun search(query: String): Flow<List<TransactionDetail>>

    @Query("SELECT * FROM transactions ORDER BY dateEpochMillis DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :id")
    fun observeById(id: Long): Flow<TransactionEntity?>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions ORDER BY dateEpochMillis, id")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE id != :exceptId")
    suspend fun totalAmount(exceptId: Long): Long

    // ----- Aggregates -----

    @Query(
        """
        SELECT t.categoryId AS categoryId, c.name AS categoryName, c.iconKey AS iconKey,
               c.colorHex AS colorHex, SUM(t.amount) AS total, COUNT(*) AS count
        FROM transactions t
        LEFT JOIN categories c ON c.id = t.categoryId
        WHERE t.yearMonth = :yearMonth AND t.type = :type
        GROUP BY t.categoryId
        ORDER BY total DESC
        """,
    )
    fun observeCategoryTotals(yearMonth: String, type: TransactionType): Flow<List<CategoryTotal>>

    @Query(
        """
        SELECT t.categoryId AS categoryId, c.name AS categoryName, c.iconKey AS iconKey,
               c.colorHex AS colorHex, SUM(t.amount) AS total, COUNT(*) AS count
        FROM transactions t
        LEFT JOIN categories c ON c.id = t.categoryId
        WHERE t.dateEpochMillis >= :startMillis AND t.dateEpochMillis < :endMillis AND t.type = :type
        GROUP BY t.categoryId
        ORDER BY total DESC
        """,
    )
    fun observeCategoryTotalsInRange(startMillis: Long, endMillis: Long, type: TransactionType): Flow<List<CategoryTotal>>

    @Query("SELECT dateEpochMillis, type, amount FROM transactions WHERE type != 'TRANSFER' " +
        "AND dateEpochMillis >= :startMillis AND dateEpochMillis < :endMillis")
    fun observeAmountsInRange(startMillis: Long, endMillis: Long): Flow<List<DatedAmount>>

    @Query(
        """
        SELECT COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount ELSE 0 END), 0) AS income,
               COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amount ELSE 0 END), 0) AS expense
        FROM transactions
        WHERE dateEpochMillis >= :startMillis AND dateEpochMillis < :endMillis
        """,
    )
    fun observePeriodTotal(startMillis: Long, endMillis: Long): Flow<PeriodTotal>

    @Query(
        """
        SELECT accountId AS accountId,
               COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount ELSE 0 END), 0) AS incomeSum,
               COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amount ELSE 0 END), 0) AS expenseSum,
               COALESCE(SUM(CASE WHEN type = 'TRANSFER' THEN amount ELSE 0 END), 0) AS transferOutSum,
               0 AS transferInSum
        FROM transactions
        GROUP BY accountId
        UNION ALL
        SELECT toAccountId AS accountId, 0 AS incomeSum, 0 AS expenseSum, 0 AS transferOutSum,
               COALESCE(SUM(amount), 0) AS transferInSum
        FROM transactions
        WHERE type = 'TRANSFER' AND toAccountId IS NOT NULL
        GROUP BY toAccountId
        """,
    )
    fun observeAccountMovements(): Flow<List<AccountMovement>>

    // ----- Writes -----

    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert
    suspend fun insertAll(transactions: List<TransactionEntity>): List<Long>

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Delete
    suspend fun delete(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transactions WHERE accountId = :accountId OR toAccountId = :accountId")
    suspend fun deleteByAccount(accountId: Long)

    @Query("UPDATE transactions SET categoryId = NULL WHERE categoryId = :categoryId")
    suspend fun clearCategory(categoryId: Long)
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets WHERE yearMonth = :yearMonth ORDER BY categoryId IS NOT NULL, categoryId")
    fun observeByYearMonth(yearMonth: String): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE yearMonth = :yearMonth AND categoryId IS NULL LIMIT 1")
    fun observeOverall(yearMonth: String): Flow<BudgetEntity?>

    @Query("SELECT * FROM budgets WHERE yearMonth = :yearMonth")
    suspend fun getByYearMonth(yearMonth: String): List<BudgetEntity>

    @Query(
        "SELECT * FROM budgets WHERE yearMonth = :yearMonth AND " +
            "((:categoryId IS NULL AND categoryId IS NULL) OR categoryId = :categoryId) LIMIT 1",
    )
    suspend fun find(yearMonth: String, categoryId: Long?): BudgetEntity?

    @Insert
    suspend fun insert(budget: BudgetEntity): Long

    @Insert
    suspend fun insertAll(budgets: List<BudgetEntity>): List<Long>

    @Upsert
    suspend fun upsert(budget: BudgetEntity): Long

    @Delete
    suspend fun delete(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId")
    suspend fun deleteByCategory(categoryId: Long)
}

@Dao
interface PendingNotificationDao {
    @Query("UPDATE pending_notifications SET matchedAccountId = NULL WHERE matchedAccountId = :id")
    suspend fun clearAccount(id: Long)

    @Query("UPDATE pending_notifications SET matchedCategoryId = NULL WHERE matchedCategoryId = :id")
    suspend fun clearCategory(id: Long)

    @Query("SELECT * FROM pending_notifications WHERE status = :status ORDER BY receivedAt DESC")
    fun observeByStatus(status: NotificationStatus): Flow<List<PendingNotificationEntity>>

    @Query("SELECT COUNT(*) FROM pending_notifications WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM pending_notifications WHERE id = :id")
    suspend fun getById(id: Long): PendingNotificationEntity?

    /** Duplicate guard for listeners that re-post the same notification. */
    @Query(
        "SELECT COUNT(*) FROM pending_notifications WHERE packageName = :packageName " +
            "AND rawText = :rawText AND receivedAt >= :sinceMillis",
    )
    suspend fun countSimilarSince(packageName: String, rawText: String, sinceMillis: Long): Int

    @Insert
    suspend fun insert(notification: PendingNotificationEntity): Long

    @Update
    suspend fun update(notification: PendingNotificationEntity)

    @Query("UPDATE pending_notifications SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: NotificationStatus)

    @Delete
    suspend fun delete(notification: PendingNotificationEntity)

    @Query("DELETE FROM pending_notifications WHERE status != 'PENDING' AND receivedAt < :beforeMillis")
    suspend fun deleteResolvedBefore(beforeMillis: Long): Int
}
