package com.bodymist.openbudgetbook.data.repository

import com.bodymist.openbudgetbook.data.db.AccountEntity
import com.bodymist.openbudgetbook.data.db.AccountGroupEntity
import com.bodymist.openbudgetbook.data.db.AccountGroupType
import com.bodymist.openbudgetbook.data.db.AccountMovement
import com.bodymist.openbudgetbook.data.db.TransactionEntity
import com.bodymist.openbudgetbook.data.db.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountBalanceCalculatorTest {

    private val cashGroup = AccountGroupEntity(id = 1, name = "현금", type = AccountGroupType.CASH, sortOrder = 0)
    private val bankGroup = AccountGroupEntity(id = 2, name = "은행", type = AccountGroupType.BANK, sortOrder = 1)
    private val cardGroup = AccountGroupEntity(id = 3, name = "신용카드", type = AccountGroupType.CREDIT_CARD, sortOrder = 2)
    private val groups = listOf(cashGroup, bankGroup, cardGroup)

    private val cash = AccountEntity(id = 10, groupId = 1, name = "현금", initialBalance = 50_000)
    private val bank = AccountEntity(id = 20, groupId = 2, name = "주거래 통장", initialBalance = 1_000_000)
    private val card = AccountEntity(id = 30, groupId = 3, name = "신용카드", isCreditCard = true)
    private val accounts = listOf(cash, bank, card)

    private var nextId = 1L
    private fun tx(type: TransactionType, amount: Long, account: Long, to: Long? = null) = TransactionEntity(
        id = nextId++,
        type = type,
        amount = amount,
        dateEpochMillis = 0,
        yearMonth = "2026-12",
        accountId = account,
        toAccountId = to,
    )

    @Test
    fun income_increases_account() {
        val b = AccountBalanceCalculator.balances(accounts, listOf(tx(TransactionType.INCOME, 3_000_000, bank.id)))
        assertEquals(4_000_000L, b[bank.id])
        assertEquals(50_000L, b[cash.id])
    }

    @Test
    fun expense_decreases_account_and_credit_card_goes_negative() {
        val b = AccountBalanceCalculator.balances(
            accounts,
            listOf(
                tx(TransactionType.EXPENSE, 12_500, cash.id),
                tx(TransactionType.EXPENSE, 45_000, card.id),
            ),
        )
        assertEquals(37_500L, b[cash.id])
        assertEquals(-45_000L, b[card.id])
    }

    @Test
    fun transfer_moves_money_between_accounts() {
        val b = AccountBalanceCalculator.balances(
            accounts,
            listOf(tx(TransactionType.TRANSFER, 200_000, bank.id, cash.id)),
        )
        assertEquals(800_000L, b[bank.id])
        assertEquals(250_000L, b[cash.id])
        assertEquals(1_050_000L, b.values.sum()) // transfers never change net worth
    }

    @Test
    fun card_payment_transfer_clears_liability() {
        val b = AccountBalanceCalculator.balances(
            accounts,
            listOf(
                tx(TransactionType.EXPENSE, 300_000, card.id),
                tx(TransactionType.TRANSFER, 300_000, bank.id, card.id),
            ),
        )
        assertEquals(0L, b[card.id])
        assertEquals(700_000L, b[bank.id])
    }

    @Test
    fun deltas_follow_double_entry_rules() {
        assertEquals(mapOf(bank.id to 1_000L), AccountBalanceCalculator.deltas(tx(TransactionType.INCOME, 1_000, bank.id)))
        assertEquals(mapOf(bank.id to -1_000L), AccountBalanceCalculator.deltas(tx(TransactionType.EXPENSE, 1_000, bank.id)))
        assertEquals(
            mapOf(bank.id to -1_000L, cash.id to 1_000L),
            AccountBalanceCalculator.deltas(tx(TransactionType.TRANSFER, 1_000, bank.id, cash.id)),
        )
    }

    @Test
    fun transactions_on_unknown_accounts_are_ignored() {
        val b = AccountBalanceCalculator.balances(accounts, listOf(tx(TransactionType.INCOME, 999, 999L)))
        assertEquals(setOf(cash.id, bank.id, card.id), b.keys)
        assertEquals(1_050_000L, b.values.sum())
    }

    @Test
    fun summary_splits_assets_and_liabilities() {
        val txs = listOf(
            tx(TransactionType.INCOME, 3_000_000, bank.id),
            tx(TransactionType.EXPENSE, 450_000, card.id),
            tx(TransactionType.EXPENSE, 20_000, cash.id),
        )
        val balances = AccountBalanceCalculator.accountBalances(
            accounts,
            groups,
            AccountBalanceCalculator.balances(accounts, txs),
        )
        val summary = AccountBalanceCalculator.summarize(balances)
        assertEquals(4_030_000L, summary.totalAssets)
        assertEquals(450_000L, summary.totalLiabilities)
        assertEquals(3_580_000L, summary.netWorth)
        assertTrue(balances.first { it.account.id == card.id }.isLiabilityAccount)
    }

    @Test
    fun archived_accounts_are_excluded_from_summary_by_default() {
        val archived = AccountEntity(id = 40, groupId = 2, name = "옛 통장", initialBalance = 500_000, isArchived = true)
        val all = accounts + archived
        val balances = AccountBalanceCalculator.accountBalances(all, groups, AccountBalanceCalculator.balances(all, emptyList()))
        assertEquals(1_050_000L, AccountBalanceCalculator.summarize(balances).totalAssets)
        assertEquals(1_550_000L, AccountBalanceCalculator.summarize(balances, includeArchived = true).totalAssets)
    }

    @Test
    fun movements_path_matches_transaction_path() {
        val txs = listOf(
            tx(TransactionType.INCOME, 3_000_000, bank.id),
            tx(TransactionType.EXPENSE, 45_000, card.id),
            tx(TransactionType.TRANSFER, 100_000, bank.id, cash.id),
            tx(TransactionType.TRANSFER, 45_000, bank.id, card.id),
        )
        // Same data as TransactionDao.observeAccountMovements would aggregate (two rows per account possible).
        val movements = listOf(
            AccountMovement(bank.id, incomeSum = 3_000_000, expenseSum = 0, transferOutSum = 145_000, transferInSum = 0),
            AccountMovement(card.id, incomeSum = 0, expenseSum = 45_000, transferOutSum = 0, transferInSum = 0),
            AccountMovement(cash.id, 0, 0, 0, transferInSum = 100_000),
            AccountMovement(card.id, 0, 0, 0, transferInSum = 45_000),
        )
        assertEquals(
            AccountBalanceCalculator.balances(accounts, txs),
            AccountBalanceCalculator.balancesFromMovements(accounts, movements),
        )
    }

    @Test
    fun account_balances_are_ordered_by_group_then_account() {
        val shuffled = listOf(card, bank, cash)
        val ordered = AccountBalanceCalculator.accountBalances(shuffled, groups, emptyMap())
        assertEquals(listOf(cash.id, bank.id, card.id), ordered.map { it.account.id })
        assertEquals(50_000L, ordered.first().balance) // falls back to initial balance
    }
}
