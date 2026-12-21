package com.bodymist.openbudgetbook.data.repository

/** The transaction keypad accepts fifteen digits. The same limit applies to external entries. */
internal const val MAX_TRANSACTION_AMOUNT = 999_999_999_999_999L

/**
 * Bound the sum of absolute opening balances and transaction amounts. A transfer can contribute
 * at most once to either side of the summary. This also bounds intermediate SQL SUMs and
 * historical balances, including after a deletion or archive.
 */
internal fun remainingCapacity(capacity: Long, amount: Long): Long {
    require(amount in -capacity..capacity) { "가계부에 기록할 수 있는 금액 범위를 초과했습니다." }
    return capacity - kotlin.math.abs(amount)
}
