package com.bodymist.openbudgetbook.data.repository

import androidx.room.Room
import androidx.lifecycle.viewModelScope
import com.bodymist.openbudgetbook.data.backup.BackupImportResult
import com.bodymist.openbudgetbook.data.backup.BudgetBackupManager
import com.bodymist.openbudgetbook.data.db.*
import com.bodymist.openbudgetbook.data.seed.DatabaseSeeder
import com.bodymist.openbudgetbook.feature.stats.StatsChartMath
import com.bodymist.openbudgetbook.feature.stats.StatsCategoryDetailRoute
import com.bodymist.openbudgetbook.feature.ledger.CalendarMonthGrid
import com.bodymist.openbudgetbook.feature.ledger.CalcKey
import com.bodymist.openbudgetbook.feature.ledger.EditorEvent
import com.bodymist.openbudgetbook.feature.ledger.TransactionEditorViewModel
import com.bodymist.openbudgetbook.feature.assets.AccountEditorEvent
import com.bodymist.openbudgetbook.feature.assets.AccountEditorViewModel
import com.bodymist.openbudgetbook.notification.KoreanPaymentNotificationParser
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.time.ZoneOffset
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class BudgetRepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), BudgetDatabase::class.java).build()
    private val repo = BudgetRepository(db, zoneProvider = { ZoneOffset.UTC })
    private val seeder = DatabaseSeeder(db)
    private val tx = TransactionEntity(type = TransactionType.EXPENSE, amount = 100, dateEpochMillis = 0,
        yearMonth = "", accountId = 1)

    @After fun close() = db.close()

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun editorsHandleNoAccountsAndStaleIdsWithoutCreatingNewRows() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            withTimeout(5000) {
                val editor = TransactionEditorViewModel(repo, null, null)
                val account = AccountEditorViewModel(repo, 77)
                try {
                    editor.onKey(CalcKey.Digit(1))
                    editor.save()
                    assertTrue(editor.events.first() is EditorEvent.Message)
                    assertEquals(AccountEditorEvent.Deleted, account.events.first())
                    account.setName("stale")
                    account.save()
                    assertEquals(0, db.accountDao().count())
                    assertTrue(db.transactionDao().getAll().isEmpty())
                } finally {
                    editor.viewModelScope.cancel()
                    account.viewModelScope.cancel()
                }
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun repeatedSaveOnAccountEditorInsertsOnlyOnce() = runBlocking {
        seeder.seedIfNeeded()
        Dispatchers.setMain(Dispatchers.Unconfined)
        val account = AccountEditorViewModel(repo, 0)
        try {
            withTimeout(5000) {
                account.uiState.first { it.loaded }
                account.setName("new")
                account.save()
                assertEquals(AccountEditorEvent.Saved, account.events.first())
                account.save()
                assertEquals(1, db.accountDao().getAll().count { it.name == "new" })
            }
        } finally {
            account.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test fun periodBoundaryMatchesCalendarLedgerStatsUncategorizedAndBudget() = runBlocking {
        seeder.seedIfNeeded()
        val reports = BudgetRepository(db, zoneProvider = { ZoneOffset.UTC }, monthStartDay = 25)
        val month = "2026-12"
        val range = reports.periodRange(month)
        val grid = CalendarMonthGrid.of(YearMonth.parse(month), monthStartDay = 25)
        val active = grid.cells.filter { it.inCurrentMonth }
        assertEquals("2026-12-25", active.first().date.toString())
        assertEquals("2027-01-24", active.last().date.toString())
        val category = repo.observeActiveCategories(CategoryType.EXPENSE).first().first()
        repo.saveTransaction(tx.copy(dateEpochMillis = range.startMillis - 1))
        repo.saveTransaction(tx.copy(dateEpochMillis = range.startMillis, categoryId = category.id))
        repo.saveTransaction(tx.copy(dateEpochMillis = range.endMillis - 1))
        repo.saveTransaction(tx.copy(dateEpochMillis = range.endMillis))
        repo.saveTransaction(tx.copy(dateEpochMillis = range.startMillis, type = TransactionType.INCOME))
        repo.saveTransaction(tx.copy(dateEpochMillis = range.startMillis, type = TransactionType.TRANSFER, toAccountId = 2))
        repo.setBudget(month, null, 1000)
        assertEquals(4, reports.observeTransactionsByYearMonth(month).first().size)
        assertEquals(200L, reports.observeBudgetProgress(month).first().single().spent)
        assertEquals(listOf(MonthlyTotal(month, 100, 200), MonthlyTotal("2027-01", 0, 100)),
            reports.observeMonthlyTotals(month, "2027-01").first())
        for (id in listOf(StatsCategoryDetailRoute.UNCATEGORIZED_ID, category.id)) {
            val route = StatsCategoryDetailRoute(id, "", month, "EXPENSE")
            val detail = reports.observeTransactionsByCategory(route.nullableCategoryId, month, route.transactionType).first().single()
            assertEquals(route.nullableCategoryId, detail.transaction.categoryId)
            assertEquals(TransactionType.EXPENSE, detail.transaction.type)
        }
    }

    private suspend fun rejected(write: suspend () -> Unit) {
        try {
            write()
            fail("Invalid write succeeded")
        } catch (_: IllegalArgumentException) { }
    }

    @Test fun concurrentStartupAndIntentionallyEmptyLists() = runBlocking {
        coroutineScope { repeat(3) { launch { seeder.seedIfNeeded() } } }
        assertEquals(4, db.accountDao().count())
        assertEquals(DatabaseSeeder.DEFAULT_GROUPS.size, db.accountGroupDao().count())
        db.categoryDao().getAll().forEach { repo.deleteCategory(it) }
        db.accountDao().getAll().forEach { repo.deleteAccount(it) }
        seeder.seedIfNeeded()
        assertTrue(repo.observeCategories().first().isEmpty())
        assertTrue(repo.observeActiveAccounts().first().isEmpty())
        assertTrue(repo.observeAccountGroups().first().isNotEmpty())
    }

    @Test fun staleReferencesAndInvalidTransfersCannotEnterBook() = runBlocking {
        seeder.seedIfNeeded()
        val income = repo.observeActiveCategories(CategoryType.INCOME).first().first()
        rejected { repo.saveTransaction(tx.copy(categoryId = income.id)) }
        rejected { repo.setBudget("1970-01", income.id, 500) }
        val transfer = tx.copy(type = TransactionType.TRANSFER)
        rejected { repo.saveTransaction(transfer) }
        rejected { repo.saveTransaction(transfer.copy(toAccountId = tx.accountId)) }
        rejected { repo.saveTransaction(transfer.copy(toAccountId = 55)) }
        rejected { repo.saveTransaction(tx.copy(id = 77)) }
        val bank = repo.getAccount(2)!!
        rejected { repo.saveAccount(bank.copy(groupId = 99)) }
        rejected { repo.saveAccount(bank.copy(linkedAccountId = bank.id)) }
        repo.saveTransaction(transfer.copy(toAccountId = bank.id))
        assertEquals(0L, repo.observeAssetSummary().first().netWorth)
        assertEquals(100L, repo.observeAccountBalances().first().single { it.account.id == bank.id }.balance)
        repo.deleteAccount(bank)
        rejected { repo.saveTransaction(tx.copy(accountId = bank.id)) }
        assertTrue(db.transactionDao().getAll().isEmpty())
        assertTrue(db.accountDao().getAll().none { it.linkedAccountId == bank.id })
    }

    @Test fun notificationApprovalAndDeletionShareReferenceChecks() = runBlocking {
        seeder.seedIfNeeded()
        val category = repo.observeActiveCategories(CategoryType.EXPENSE).first().first()
        val id = repo.addPendingNotification(PendingNotificationEntity(packageName = "bank", appName = "bank",
            rawTitle = "", rawText = "결제", matchedAccountId = 1, matchedCategoryId = category.id,
            parsedAmount = 300, receivedAt = 5))!!
        repo.deleteCategory(category)
        repo.deleteAccount(repo.getAccount(1)!!)
        assertNull(repo.getPendingNotification(id)!!.matchedCategoryId)
        assertNull(repo.getPendingNotification(id)!!.matchedAccountId)
        rejected { repo.approvePendingNotification(id, accountId = 1) }
        assertEquals(NotificationStatus.PENDING, repo.getPendingNotification(id)!!.status)
        val approved = repo.approvePendingNotification(id, accountId = 2)
        assertNull(repo.getTransaction(approved)!!.categoryId)
        assertEquals(NotificationStatus.APPROVED, repo.getPendingNotification(id)!!.status)
    }

    @Test fun overflowAndOutOfRangeInputsRejectedBeforeAggregation() = runBlocking {
        seeder.seedIfNeeded()
        for (amount in listOf(-1L, 0L, MAX_TRANSACTION_AMOUNT + 1, Long.MAX_VALUE)) {
            rejected { repo.saveTransaction(tx.copy(amount = amount)) }
        }
        val cash = repo.getAccount(1)!!
        rejected { repo.saveAccount(cash.copy(initialBalance = Long.MIN_VALUE)) }
        repo.saveAccount(cash.copy(initialBalance = Long.MAX_VALUE - tx.amount))
        val id = repo.saveTransaction(tx.copy(type = TransactionType.INCOME))
        repo.saveTransaction(repo.getTransaction(id)!!.copy(title = "edited"))
        rejected { repo.saveTransaction(tx) }
        assertEquals(Long.MAX_VALUE, repo.observeAssetSummary().first().totalAssets)
        assertNull(KoreanPaymentNotificationParser.parse("", "", "승인 1000000000000000원"))
        val axis = StatsChartMath.niceAxis(Long.MAX_VALUE)
        assertEquals(Long.MAX_VALUE, axis.max)
        assertTrue(axis.ticks.size in 2..6)
    }

    @Test fun invalidRestorePreservesBookAndValidRestoreReplacesIt() = runBlocking {
        seeder.seedIfNeeded()
        val manager = BudgetBackupManager(db)
        val bytes = ByteArrayOutputStream().also { manager.exportJson(it) }.toByteArray()
        val original = BudgetBackupManager.readJson(bytes.inputStream())
        repo.saveTransaction(tx)
        for (bad in listOf(
            original.copy(accounts = original.accounts.map { it.copy(initialBalance = Long.MAX_VALUE) }),
            original.copy(accountGroups = emptyList(), accounts = emptyList()),
            original.copy(transactions = listOf(tx.copy(id = 1, yearMonth = "1970-01", amount = Long.MAX_VALUE))),
        )) {
            val input = ByteArrayOutputStream().also { BudgetBackupManager.writeJson(bad, it) }.toByteArray()
            assertEquals(BackupImportResult.InvalidBackup, manager.importJson(input.inputStream()))
            assertEquals(1, db.transactionDao().getAll().size)
        }
        assertEquals(BackupImportResult.Success(0), manager.importJson(bytes.inputStream()))
        assertTrue(db.transactionDao().getAll().isEmpty())
        assertEquals(original.accounts, db.accountDao().getAll())
    }
}
