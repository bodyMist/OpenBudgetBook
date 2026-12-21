package com.bodymist.openbudgetbook.data.seed

import androidx.room.withTransaction
import com.bodymist.openbudgetbook.data.db.AccountEntity
import com.bodymist.openbudgetbook.data.db.AccountGroupEntity
import com.bodymist.openbudgetbook.data.db.AccountGroupType
import com.bodymist.openbudgetbook.data.db.BudgetDatabase
import com.bodymist.openbudgetbook.data.db.CategoryEntity
import com.bodymist.openbudgetbook.data.db.CategoryType

/**
 * Seeds default account groups, accounts and categories on first launch.
 * Groups survive removal of the last account or category. Their presence distinguishes
 * an intentionally empty book from a fresh database.
 */
class DatabaseSeeder(private val database: BudgetDatabase) {

    data class SeedCategory(val name: String, val iconKey: String, val colorHex: Long)

    suspend fun seedIfNeeded() {
        database.withTransaction {
            if (database.accountGroupDao().count() > 0) return@withTransaction
            seedAccountsIfEmpty()
            seedCategoriesIfEmpty()
        }
    }

    private suspend fun seedAccountsIfEmpty() {
        val groupDao = database.accountGroupDao()
        val accountDao = database.accountDao()
        if (accountDao.count() > 0) return

        val groupIds = DEFAULT_GROUPS.mapIndexed { index, (name, type) ->
            type to groupDao.insert(AccountGroupEntity(name = name, type = type, sortOrder = index))
        }.toMap()

        accountDao.insert(
            AccountEntity(groupId = groupIds.getValue(AccountGroupType.CASH), name = "현금", sortOrder = 0),
        )
        val bankId = accountDao.insert(
            AccountEntity(groupId = groupIds.getValue(AccountGroupType.BANK), name = "주거래 통장", sortOrder = 1),
        )
        accountDao.insert(
            AccountEntity(
                groupId = groupIds.getValue(AccountGroupType.DEBIT_CARD),
                name = "체크카드",
                linkedAccountId = bankId,
                sortOrder = 2,
            ),
        )
        accountDao.insert(
            AccountEntity(
                groupId = groupIds.getValue(AccountGroupType.CREDIT_CARD),
                name = "신용카드",
                isCreditCard = true,
                billingDay = 14,
                paymentDay = 25,
                linkedAccountId = bankId,
                sortOrder = 3,
            ),
        )
    }

    private suspend fun seedCategoriesIfEmpty() {
        val categoryDao = database.categoryDao()
        if (categoryDao.count() > 0) return
        categoryDao.insertAll(
            EXPENSE_CATEGORIES.mapIndexed { i, c -> c.toEntity(CategoryType.EXPENSE, i) } +
                INCOME_CATEGORIES.mapIndexed { i, c -> c.toEntity(CategoryType.INCOME, i) },
        )
    }

    private fun SeedCategory.toEntity(type: CategoryType, order: Int) =
        CategoryEntity(name = name, type = type, iconKey = iconKey, colorHex = colorHex, sortOrder = order)

    companion object {
        val DEFAULT_GROUPS: List<Pair<String, AccountGroupType>> = listOf(
            "현금" to AccountGroupType.CASH,
            "은행" to AccountGroupType.BANK,
            "체크카드" to AccountGroupType.DEBIT_CARD,
            "신용카드" to AccountGroupType.CREDIT_CARD,
            "저축/투자" to AccountGroupType.SAVINGS,
            "대출" to AccountGroupType.LOAN,
        )

        val EXPENSE_CATEGORIES: List<SeedCategory> = listOf(
            SeedCategory("식비", "food", 0xFFE5534B),
            SeedCategory("카페/간식", "cafe", 0xFFB7791F),
            SeedCategory("교통/차량", "transport", 0xFF2563EB),
            SeedCategory("마트/편의점", "mart", 0xFF16A34A),
            SeedCategory("문화생활", "culture", 0xFF9333EA),
            SeedCategory("패션/미용", "beauty", 0xFFDB2777),
            SeedCategory("생활용품", "household", 0xFF0D9488),
            SeedCategory("주거/통신", "housing", 0xFF4F46E5),
            SeedCategory("건강", "health", 0xFFDC2626),
            SeedCategory("교육", "education", 0xFF0284C7),
            SeedCategory("경조사/회비", "event", 0xFFEA580C),
            SeedCategory("기타", "etc", 0xFF64748B),
        )

        val INCOME_CATEGORIES: List<SeedCategory> = listOf(
            SeedCategory("월급", "salary", 0xFF2563EB),
            SeedCategory("부수입", "side_income", 0xFF0891B2),
            SeedCategory("용돈", "allowance", 0xFF16A34A),
            SeedCategory("상여", "bonus", 0xFFCA8A04),
            SeedCategory("금융소득", "finance", 0xFF7C3AED),
            SeedCategory("기타", "etc_income", 0xFF64748B),
        )
    }
}
