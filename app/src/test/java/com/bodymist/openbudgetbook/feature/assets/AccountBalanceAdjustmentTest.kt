package com.bodymist.openbudgetbook.feature.assets

import com.bodymist.openbudgetbook.data.db.AccountEntity
import com.bodymist.openbudgetbook.data.db.AccountGroupEntity
import com.bodymist.openbudgetbook.data.db.AccountGroupType
import com.bodymist.openbudgetbook.data.db.TransactionEntity
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.data.repository.AccountBalanceCalculator
import com.bodymist.openbudgetbook.data.repository.AccountBalance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountBalanceAdjustmentTest {

    private val cashGroup = AccountGroupEntity(id = 1, name = "현금", type = AccountGroupType.CASH, sortOrder = 0)
    private val bankGroup = AccountGroupEntity(id = 2, name = "은행", type = AccountGroupType.BANK, sortOrder = 1)
    private val cardGroup = AccountGroupEntity(id = 4, name = "신용카드", type = AccountGroupType.CREDIT_CARD, sortOrder = 3)
    private val loanGroup = AccountGroupEntity(id = 6, name = "대출", type = AccountGroupType.LOAN, sortOrder = 5)

    private var nextId = 1L
    private fun tx(type: TransactionType, amount: Long, account: Long, to: Long? = null) = TransactionEntity(
        id = nextId++,
        type = type,
        amount = amount,
        dateEpochMillis = nextId * 1000,
        yearMonth = "2026-12",
        accountId = account,
        toAccountId = to,
    )

    // ------------------------------------------------------------ 현재 잔액으로 보정

    @Test
    fun adjustedInitialBalance_keepsMovementsAndHitsDesiredBalance() {
        // Opened with 100,000, then +250,000 of movements -> currently 350,000; the bank says 342,000.
        val newInitial = AccountMath.adjustedInitialBalance(savedInitialBalance = 100_000, currentBalance = 350_000, desiredBalance = 342_000)
        assertEquals(92_000L, newInitial)
    }

    @Test
    fun adjustedInitialBalance_matchesCalculatorAfterSaving() {
        val bank = AccountEntity(id = 20, groupId = 2, name = "주거래 통장", initialBalance = 1_000_000)
        val txs = listOf(
            tx(TransactionType.INCOME, 3_000_000, 20),
            tx(TransactionType.EXPENSE, 45_000, 20),
            tx(TransactionType.TRANSFER, 500_000, 20, to = 30),
        )
        val current = AccountBalanceCalculator.balances(listOf(bank), txs).getValue(20)
        assertEquals(3_455_000L, current)

        val desired = 3_400_000L
        val adjusted = bank.copy(initialBalance = AccountMath.adjustedInitialBalance(bank.initialBalance, current, desired))
        assertEquals(desired, AccountBalanceCalculator.balances(listOf(adjusted), txs).getValue(20))
    }

    @Test
    fun adjustedInitialBalance_handlesCardDebtAndNoChange() {
        // Card: no opening debt, spent 120,000 -> -120,000; statement says -150,000 owed.
        assertEquals(-30_000L, AccountMath.adjustedInitialBalance(0, -120_000, -150_000))
        // Desired equals current: the opening balance stays as it was.
        assertEquals(5_000L, AccountMath.adjustedInitialBalance(5_000, 77_000, 77_000))
        // Brand-new account without movements: initial becomes the desired balance.
        assertEquals(12_345L, AccountMath.adjustedInitialBalance(0, 0, 12_345))
    }

    // ------------------------------------------------------------ grouping

    private fun balance(id: Long, group: AccountGroupEntity?, amount: Long, archived: Boolean = false, card: Boolean = false) =
        AccountBalance(
            account = AccountEntity(id = id, groupId = group?.id ?: 99, name = "acc$id", isArchived = archived, isCreditCard = card),
            group = group,
            balance = amount,
        )

    @Test
    fun sections_groupInDisplayOrderWithSubtotals() {
        val balances = listOf(
            balance(1, cashGroup, 50_000),
            balance(2, bankGroup, 1_000_000),
            balance(3, bankGroup, 200_000),
            balance(4, cardGroup, -300_000, card = true),
            balance(5, loanGroup, -5_000_000),
        )
        val sections = AccountMath.sections(balances, includeArchived = false)
        assertEquals(listOf("현금", "은행", "신용카드", "대출"), sections.map { it.title })
        assertEquals(listOf(50_000L, 1_200_000L, -300_000L, -5_000_000L), sections.map { it.subtotal })
        assertEquals(listOf(2L, 3L), sections[1].accounts.map { it.account.id })
    }

    @Test
    fun sections_hideArchivedUnlessRequested() {
        val balances = listOf(
            balance(1, cashGroup, 50_000),
            balance(2, bankGroup, 1_000_000, archived = true),
        )
        val hidden = AccountMath.sections(balances, includeArchived = false)
        assertEquals(listOf("현금"), hidden.map { it.title })

        val shown = AccountMath.sections(balances, includeArchived = true)
        assertEquals(listOf("현금", "은행"), shown.map { it.title })
    }

    @Test
    fun sections_putUngroupedAccountsLast() {
        val balances = listOf(balance(7, null, 1_000), balance(1, cashGroup, 2_000))
        val sections = AccountMath.sections(balances, includeArchived = false)
        assertEquals(listOf("현금", AccountMath.UNGROUPED_TITLE), sections.map { it.title })
        assertNull(sections.last().group)
    }

    @Test
    fun sections_emptyInputGivesNoSections() {
        assertTrue(AccountMath.sections(emptyList(), includeArchived = true).isEmpty())
    }

    // ------------------------------------------------------------ account-relative signs

    @Test
    fun signedAmountFor_followsMoneyDirection() {
        val income = tx(TransactionType.INCOME, 1_000, 20)
        val expense = tx(TransactionType.EXPENSE, 300, 20)
        val transfer = tx(TransactionType.TRANSFER, 500, 20, to = 30)
        assertEquals(1_000L, AccountMath.signedAmountFor(income, 20))
        assertEquals(-300L, AccountMath.signedAmountFor(expense, 20))
        assertEquals(-500L, AccountMath.signedAmountFor(transfer, 20))
        assertEquals(500L, AccountMath.signedAmountFor(transfer, 30))
        assertEquals(0L, AccountMath.signedAmountFor(income, 30))
    }

    @Test
    fun ledgerLines_walkBackFromCurrentBalance() {
        val bank = AccountEntity(id = 20, groupId = 2, name = "bank", initialBalance = 10_000)
        val oldest = tx(TransactionType.INCOME, 5_000, 20)
        val middle = tx(TransactionType.EXPENSE, 2_000, 20)
        val newest = tx(TransactionType.TRANSFER, 1_000, 30, to = 20)
        val all = listOf(oldest, middle, newest)
        val current = AccountBalanceCalculator.balances(listOf(bank), all).getValue(20)
        assertEquals(14_000L, current)

        val lines = AccountMath.ledgerLines(all.reversed(), accountId = 20, currentBalance = current)
        assertEquals(listOf(1_000L, -2_000L, 5_000L), lines.map { it.signedAmount })
        assertEquals(listOf(14_000L, 13_000L, 15_000L), lines.map { it.balanceAfter })
        // Undoing the oldest entry lands on the opening balance.
        assertEquals(bank.initialBalance, lines.last().balanceAfter - lines.last().signedAmount)
    }

    // ------------------------------------------------------------ small helpers

    @Test
    fun unpaidAmount_onlyForNegativeBalances() {
        assertEquals(120_000L, AccountMath.unpaidAmount(-120_000))
        assertEquals(0L, AccountMath.unpaidAmount(0))
        assertEquals(0L, AccountMath.unpaidAmount(5_000))
    }

    @Test
    fun defaultsToCreditCard_onlyForCardGroup() {
        assertTrue(AccountMath.defaultsToCreditCard(AccountGroupType.CREDIT_CARD))
        assertFalse(AccountMath.defaultsToCreditCard(AccountGroupType.DEBIT_CARD))
        assertFalse(AccountMath.defaultsToCreditCard(null))
    }
}
