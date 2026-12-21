package com.bodymist.openbudgetbook.feature.assets

import com.bodymist.openbudgetbook.data.db.AccountGroupEntity
import com.bodymist.openbudgetbook.data.db.AccountGroupType
import com.bodymist.openbudgetbook.data.db.TransactionEntity
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.data.repository.AccountBalance

/** One group block of the 자산 list (`은행`, `신용카드`, ...). */
data class AccountSection(
    /** Null collects accounts whose group was removed. */
    val group: AccountGroupEntity?,
    val title: String,
    val accounts: List<AccountBalance>,
) {
    val subtotal: Long get() = accounts.sumOf { it.balance }
}

/** A transaction as seen from one account: signed amount and balance right after it. */
data class AccountLedgerLine(
    val transaction: TransactionEntity,
    /** + for money into the account, - for money out. */
    val signedAmount: Long,
    val balanceAfter: Long,
)

/** Pure account rules for the 자산 tab; no Android dependencies so they are unit-tested. */
object AccountMath {

    const val UNGROUPED_TITLE = "기타"

    /**
     * The `initialBalance` that makes the account show [desiredBalance] now.
     * Transactions stay untouched: current = initial + movements, so the movement total
     * (`currentBalance - savedInitialBalance`) is kept and only the opening balance moves.
     */
    fun adjustedInitialBalance(savedInitialBalance: Long, currentBalance: Long, desiredBalance: Long): Long =
        desiredBalance - (currentBalance - savedInitialBalance)

    /**
     * Splits [balances] (already in display order) into group sections. Archived accounts are left
     * out unless [includeArchived]; empty groups are omitted; ungrouped accounts come last.
     */
    fun sections(balances: List<AccountBalance>, includeArchived: Boolean): List<AccountSection> {
        val visible = balances.filter { includeArchived || !it.account.isArchived }
        val byGroup = LinkedHashMap<Long?, MutableList<AccountBalance>>()
        visible.filter { it.group != null }.forEach { byGroup.getOrPut(it.group!!.id) { mutableListOf() } += it }
        val result = byGroup.values.map { list -> AccountSection(list.first().group, list.first().group!!.name, list) }
        val orphans = visible.filter { it.group == null }
        return if (orphans.isEmpty()) result else result + AccountSection(null, UNGROUPED_TITLE, orphans)
    }

    /** Effect of [tx] on [accountId]: income +, expense -, transfer out -, transfer in +. */
    fun signedAmountFor(tx: TransactionEntity, accountId: Long): Long = when (tx.type) {
        TransactionType.INCOME -> if (tx.accountId == accountId) tx.amount else 0L
        TransactionType.EXPENSE -> if (tx.accountId == accountId) -tx.amount else 0L
        TransactionType.TRANSFER -> when {
            tx.accountId == accountId && tx.toAccountId == accountId -> 0L
            tx.accountId == accountId -> -tx.amount
            tx.toAccountId == accountId -> tx.amount
            else -> 0L
        }
    }

    /**
     * Running balances for [newestFirst] (every transaction of the account, newest first, as the
     * DAO returns them), walking back from [currentBalance].
     */
    fun ledgerLines(newestFirst: List<TransactionEntity>, accountId: Long, currentBalance: Long): List<AccountLedgerLine> {
        var balance = currentBalance
        return newestFirst.map { tx ->
            val signed = signedAmountFor(tx, accountId)
            AccountLedgerLine(tx, signed, balance).also { balance -= signed }
        }
    }

    /** Outstanding card debt (미결제 금액) shown for a credit card balance; never negative. */
    fun unpaidAmount(balance: Long): Long = if (balance < 0) -balance else 0L

    /** Whether a new account in a group of [type] should start as a credit card. */
    fun defaultsToCreditCard(type: AccountGroupType?): Boolean = type == AccountGroupType.CREDIT_CARD
}
