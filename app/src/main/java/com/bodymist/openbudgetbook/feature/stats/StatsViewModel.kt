package com.bodymist.openbudgetbook.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bodymist.openbudgetbook.data.db.CategoryTotal
import com.bodymist.openbudgetbook.data.db.MonthlyTotal
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.data.repository.BudgetRepository
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class StatsViewMode { CATEGORY, TREND }

enum class TrendRange(val months: Int, val label: String) {
    SIX_MONTHS(6, "최근 6개월"),
    TWELVE_MONTHS(12, "12개월 (연간)"),
}

/** One ranked row of the category breakdown. */
data class CategoryStatRow(
    val categoryId: Long?,
    val name: String,
    val iconKey: String?,
    /** ARGB from the category, null for uncategorized (UI picks a fallback). */
    val colorHex: Long?,
    val total: Long,
    val count: Int,
    /** One-decimal percentage; all rows add up to 100.0. */
    val percent: Double,
    /** Progress bar fill relative to the top row. */
    val barFraction: Float,
)

const val UNCATEGORIZED_NAME = "미분류"

/** Sorts [totals] by amount and attaches percentages / bar fractions. */
fun buildCategoryRows(totals: List<CategoryTotal>): List<CategoryStatRow> {
    val sorted = totals.filter { it.total > 0 }.sortedWith(compareByDescending<CategoryTotal> { it.total }.thenBy { it.categoryName })
    val percents = StatsChartMath.percentages(sorted.map { it.total })
    val max = sorted.firstOrNull()?.total ?: 0L
    return sorted.mapIndexed { i, t ->
        CategoryStatRow(
            categoryId = t.categoryId,
            name = t.categoryName ?: UNCATEGORIZED_NAME,
            iconKey = t.iconKey,
            colorHex = t.colorHex,
            total = t.total,
            count = t.count,
            percent = percents[i],
            barFraction = StatsChartMath.relativeFraction(t.total, max),
        )
    }
}

data class StatsUiState(
    val yearMonth: String,
    val mode: StatsViewMode = StatsViewMode.CATEGORY,
    val type: TransactionType = TransactionType.EXPENSE,
    val trendRange: TrendRange = TrendRange.SIX_MONTHS,
    val monthIncome: Long = 0,
    val monthExpense: Long = 0,
    val categoryRows: List<CategoryStatRow> = emptyList(),
    val trend: List<MonthlyTotal> = emptyList(),
    val loading: Boolean = true,
) {
    val selectedTotal: Long get() = if (type == TransactionType.INCOME) monthIncome else monthExpense
}

private data class StatsSelection(
    val yearMonth: String,
    val type: TransactionType,
    val trendRange: TrendRange,
)

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(
    private val repository: BudgetRepository,
    initialYearMonth: String = DateFormatters.currentYearMonth(),
) : ViewModel() {

    private val selection = MutableStateFlow(
        StatsSelection(initialYearMonth, TransactionType.EXPENSE, TrendRange.SIX_MONTHS),
    )

    /** Kept apart from [selection] so switching views does not re-run the queries. */
    private val mode = MutableStateFlow(StatsViewMode.CATEGORY)

    private val data = selection.flatMapLatest { sel ->
        val monthTotals = repository.observeMonthlyTotals(sel.yearMonth, sel.yearMonth)
        val categories = repository.observeCategoryTotals(sel.yearMonth, sel.type).map(::buildCategoryRows)
        val trendFrom = DateFormatters.shiftYearMonth(sel.yearMonth, -(sel.trendRange.months - 1).toLong())
        val trend = repository.observeMonthlyTotals(trendFrom, sel.yearMonth)
        combine(monthTotals, categories, trend) { month, rows, trendRows ->
            val m = month.firstOrNull()
            StatsUiState(
                yearMonth = sel.yearMonth,
                type = sel.type,
                trendRange = sel.trendRange,
                monthIncome = m?.income ?: 0,
                monthExpense = m?.expense ?: 0,
                categoryRows = rows,
                trend = trendRows,
                loading = false,
            )
        }
    }

    val uiState: StateFlow<StatsUiState> = combine(data, mode) { state, m -> state.copy(mode = m) }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        StatsUiState(yearMonth = initialYearMonth),
    )

    fun previousMonth() = selection.update { it.copy(yearMonth = DateFormatters.previousYearMonth(it.yearMonth)) }

    fun nextMonth() = selection.update { it.copy(yearMonth = DateFormatters.nextYearMonth(it.yearMonth)) }

    fun setMode(mode: StatsViewMode) {
        this.mode.value = mode
    }

    fun setType(type: TransactionType) = selection.update { it.copy(type = type) }

    fun setTrendRange(range: TrendRange) = selection.update { it.copy(trendRange = range) }
}
