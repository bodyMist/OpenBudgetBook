package com.bodymist.openbudgetbook.feature.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bodymist.openbudgetbook.data.db.CategoryTotal
import com.bodymist.openbudgetbook.data.db.MonthlyTotal
import com.bodymist.openbudgetbook.data.db.TransactionDetail
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.data.preferences.LedgerSubTab
import com.bodymist.openbudgetbook.data.preferences.SettingsRepository
import com.bodymist.openbudgetbook.data.repository.BudgetProgress
import com.bodymist.openbudgetbook.data.repository.BudgetRepository
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/** Transactions of the active month, pre-grouped for the 일일 and 달력 tabs. */
data class LedgerMonthData(
    val yearMonth: String,
    val transactions: List<TransactionDetail> = emptyList(),
    val sections: List<DaySection> = emptyList(),
    val totalsByDay: Map<LocalDate, DayTotal> = emptyMap(),
    val total: DayTotal = DayTotal(),
    val isLoading: Boolean = true,
)

/** Navigation state of the ledger: month, selected day, sub tab and the 월별 tab's year. */
data class LedgerSelection(
    val yearMonth: String,
    val selectedDate: LocalDate,
    /** Null until the default tab is read from settings, so the wrong tab never flashes. */
    val subTab: LedgerSubTab?,
    val year: Int,
)

@OptIn(ExperimentalCoroutinesApi::class)
class LedgerViewModel(
    private val repository: BudgetRepository,
    private val settings: SettingsRepository,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val today: () -> LocalDate = { LocalDate.now(zone()) },
) : ViewModel() {

    private val startDay = repository.monthStartDay
    private fun periodOf(date: LocalDate) = DateFormatters.periodYearMonthOf(date, startDay)

    private val _selection = MutableStateFlow(
        today().let { LedgerSelection(periodOf(it), it, subTab = null, year = YearMonth.parse(periodOf(it)).year) },
    )
    val selection: StateFlow<LedgerSelection> = _selection.asStateFlow()

    private val yearMonth = _selection.map { it.yearMonth }.distinctUntilChanged()
    private val year = _selection.map { it.year }.distinctUntilChanged()

    val month: StateFlow<LedgerMonthData> = yearMonth
        .flatMapLatest { ym ->
            repository.observeTransactionsByYearMonth(ym).map { list ->
                val z = zone()
                LedgerMonthData(
                    yearMonth = ym,
                    transactions = list,
                    sections = LedgerAggregator.groupByDay(list, z),
                    totalsByDay = LedgerAggregator.totalsByDay(list, z),
                    total = LedgerAggregator.totalOf(list),
                    isLoading = false,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LedgerMonthData(_selection.value.yearMonth))

    val monthlyTotals: StateFlow<List<MonthlyTotal>> = year
        .flatMapLatest { y -> repository.observeMonthlyTotals("$y-01", "$y-12") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val budgetProgress: StateFlow<List<BudgetProgress>> = yearMonth
        .flatMapLatest { repository.observeBudgetProgress(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val expenseByCategory: StateFlow<List<CategoryTotal>> = yearMonth
        .flatMapLatest { repository.observeCategoryTotals(it, TransactionType.EXPENSE) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            val default = runCatching { settings.current().defaultLedgerTab }.getOrDefault(LedgerSubTab.DAILY)
            _selection.update { if (it.subTab == null) it.copy(subTab = default) else it }
        }
    }

    fun selectSubTab(tab: LedgerSubTab) = _selection.update { current ->
        // Entering 월별 shows the year of the month being viewed.
        val y = if (tab == LedgerSubTab.MONTHLY && current.subTab != LedgerSubTab.MONTHLY) {
            DateFormatters.parseYearMonth(current.yearMonth).year
        } else {
            current.year
        }
        current.copy(subTab = tab, year = y)
    }

    fun previousPeriod() = shift(-1)

    fun nextPeriod() = shift(1)

    /** Month title tap: back to this month and today. */
    fun goToToday() {
        val now = today()
        _selection.update {
            it.copy(yearMonth = periodOf(now), selectedDate = now, year = YearMonth.parse(periodOf(now)).year)
        }
    }

    fun selectDate(date: LocalDate) {
        _selection.update { it.copy(yearMonth = periodOf(date), selectedDate = date) }
    }

    /** 월별 row tap: open that month in 일일. */
    fun openMonth(yearMonth: String) {
        _selection.update {
            it.copy(
                yearMonth = yearMonth,
                selectedDate = defaultDateFor(yearMonth),
                subTab = LedgerSubTab.DAILY,
                year = DateFormatters.parseYearMonth(yearMonth).year,
            )
        }
    }

    /** Date for a new entry: the selected day at the current time of day. */
    fun newEntryDateMillis(): Long {
        val z = zone()
        val time = LocalTime.now(z).withSecond(0).withNano(0)
        return _selection.value.selectedDate.atTime(time).atZone(z).toInstant().toEpochMilli()
    }

    private fun shift(delta: Long) {
        _selection.update { s ->
            if (s.subTab == LedgerSubTab.MONTHLY) {
                s.copy(year = s.year + delta.toInt())
            } else {
                val ym = DateFormatters.shiftYearMonth(s.yearMonth, delta)
                s.copy(yearMonth = ym, selectedDate = defaultDateFor(ym))
            }
        }
    }

    /** Today when it lies in [yearMonth], otherwise the first day of the accounting period. */
    private fun defaultDateFor(yearMonth: String): LocalDate {
        val now = today()
        return if (periodOf(now) == yearMonth) now else YearMonth.parse(yearMonth).atDay(startDay)
    }
}
