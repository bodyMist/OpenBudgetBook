package com.bodymist.openbudgetbook.data.repository

import com.bodymist.openbudgetbook.data.db.AccountEntity
import com.bodymist.openbudgetbook.data.db.AccountGroupEntity
import com.bodymist.openbudgetbook.data.db.AccountMovement
import com.bodymist.openbudgetbook.data.db.TransactionEntity
import com.bodymist.openbudgetbook.data.db.TransactionType

/** An account with its current balance and group. */
data class AccountBalance(
    val account: AccountEntity,
    val group: AccountGroupEntity?,
    val balance: Long,
) {
    /** True for credit cards and loans (balances there are normally negative). */
    val isLiabilityAccount: Boolean
        get() = account.isCreditCard || group?.type?.isLiabilityGroup == true
}

/** 자산 / 부채 / 순자산. All values are non-negative except [netWorth]. */
data class AssetSummary(
    val totalAssets: Long,
    val totalLiabilities: Long,
) {
    val netWorth: Long get() = totalAssets - totalLiabilities

    companion object {
        val EMPTY = AssetSummary(0, 0)
    }
}

/**
 * Pure double-entry balance rules:
 * - INCOME on A: A += amount
 * - EXPENSE on A: A -= amount (a negative credit card balance is the unpaid card debt)
 * - TRANSFER A -> B: A -= amount, B += amount (e.g. paying a card from the bank)
 *
 * Summary: every positive balance counts as an asset, every negative balance as a
 * liability, so netWorth = totalAssets - totalLiabilities = sum of balances.
 */
object AccountBalanceCalculator {

    /** Balance changes caused by a single transaction, keyed by account id. */
    fun deltas(transaction: TransactionEntity): Map<Long, Long> {
        val amount = transaction.amount
        return when (transaction.type) {
            TransactionType.INCOME -> mapOf(transaction.accountId to amount)
            TransactionType.EXPENSE -> mapOf(transaction.accountId to -amount)
            TransactionType.TRANSFER -> {
                val to = transaction.toAccountId
                when {
                    to == null -> mapOf(transaction.accountId to -amount)
                    to == transaction.accountId -> mapOf(transaction.accountId to 0L)
                    else -> mapOf(transaction.accountId to -amount, to to amount)
                }
            }
        }
    }

    /** Balances (initial balance + all deltas) for every account in [accounts]. */
    fun balances(
        accounts: List<AccountEntity>,
        transactions: List<TransactionEntity>,
    ): Map<Long, Long> {
        val result = accounts.associate { it.id to it.initialBalance }.toMutableMap()
        for (tx in transactions) {
            for ((accountId, delta) in deltas(tx)) {
                result.computeIfPresent(accountId) { _, current -> current + delta }
            }
        }
        return result
    }

    /** Same as [balances] but from SQL aggregated [AccountMovement] rows. */
    fun balancesFromMovements(
        accounts: List<AccountEntity>,
        movements: List<AccountMovement>,
    ): Map<Long, Long> {
        val result = accounts.associate { it.id to it.initialBalance }.toMutableMap()
        for (m in movements) {
            val delta = m.incomeSum - m.expenseSum - m.transferOutSum + m.transferInSum
            result.computeIfPresent(m.accountId) { _, current -> current + delta }
        }
        return result
    }

    fun accountBalances(
        accounts: List<AccountEntity>,
        groups: List<AccountGroupEntity>,
        balances: Map<Long, Long>,
    ): List<AccountBalance> {
        val groupById = groups.associateBy { it.id }
        val groupOrder = groups.associate { it.id to it.sortOrder }
        return accounts
            .sortedWith(compareBy({ groupOrder[it.groupId] ?: Int.MAX_VALUE }, { it.sortOrder }, { it.id }))
            .map { AccountBalance(it, groupById[it.groupId], balances[it.id] ?: it.initialBalance) }
    }

    fun summarize(balances: List<AccountBalance>, includeArchived: Boolean = false): AssetSummary {
        var assets = 0L
        var liabilities = 0L
        for (b in balances) {
            if (b.account.isArchived && !includeArchived) continue
            if (b.balance >= 0) assets += b.balance else liabilities += -b.balance
        }
        return AssetSummary(totalAssets = assets, totalLiabilities = liabilities)
    }
}
