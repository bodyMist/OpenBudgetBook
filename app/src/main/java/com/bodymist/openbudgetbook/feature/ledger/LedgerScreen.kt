package com.bodymist.openbudgetbook.feature.ledger

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bodymist.openbudgetbook.data.preferences.LedgerSubTab
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import com.bodymist.openbudgetbook.ui.common.LocalPeriodRepository
import com.bodymist.openbudgetbook.ui.common.appViewModel

private val LedgerSubTab.label: String
    get() = when (this) {
        LedgerSubTab.DAILY -> "일일"
        LedgerSubTab.CALENDAR -> "달력"
        LedgerSubTab.MONTHLY -> "월별"
        LedgerSubTab.SUMMARY -> "합계"
    }

/** 가계부 tab home: month selector, 일일 / 달력 / 월별 / 합계 sub tabs and the add button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerScreen(
    onAddTransaction: (dateMillis: Long) -> Unit,
    onEditTransaction: (transactionId: Long) -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reports = LocalPeriodRepository.current
    val viewModel = appViewModel(key = "ledger-${reports.monthStartDay}") {
        LedgerViewModel(reports, it.settingsRepository)
    }
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val month by viewModel.month.collectAsStateWithLifecycle()
    val monthlyTotals by viewModel.monthlyTotals.collectAsStateWithLifecycle()
    val budgets by viewModel.budgetProgress.collectAsStateWithLifecycle()
    val categories by viewModel.expenseByCategory.collectAsStateWithLifecycle()
    val subTab = selection.subTab
    val isMonthlyTab = subTab == LedgerSubTab.MONTHLY

    Scaffold(
        modifier = modifier,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    PeriodSelector(
                        label = if (isMonthlyTab) "${selection.year}년" else DateFormatters.formatYearMonth(selection.yearMonth),
                        onPrevious = viewModel::previousPeriod,
                        onNext = viewModel::nextPeriod,
                        onLabelClick = viewModel::goToToday,
                    )
                },
                actions = {
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Rounded.Search, contentDescription = "검색")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onAddTransaction(viewModel.newEntryDateMillis()) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "내역 추가")
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val tabs = LedgerSubTab.entries
            PrimaryTabRow(
                selectedTabIndex = tabs.indexOf(subTab ?: LedgerSubTab.DAILY),
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                tabs.forEach { tab ->
                    Tab(
                        selected = tab == subTab,
                        onClick = { viewModel.selectSubTab(tab) },
                        text = { Text(tab.label, fontWeight = if (tab == subTab) FontWeight.SemiBold else FontWeight.Normal) },
                        selectedContentColor = MaterialTheme.colorScheme.onSurface,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (isMonthlyTab) {
                val income = remember(monthlyTotals) { monthlyTotals.sumOf { it.income } }
                val expense = remember(monthlyTotals) { monthlyTotals.sumOf { it.expense } }
                SummaryStrip(income, expense)
            } else {
                SummaryStrip(month.total.income, month.total.expense)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (subTab != null) {
                Crossfade(targetState = subTab, label = "ledgerSubTab", modifier = Modifier.weight(1f)) { tab ->
                    when (tab) {
                        LedgerSubTab.DAILY -> LedgerDailyTab(
                            month = month,
                            onEdit = onEditTransaction,
                        )
                        LedgerSubTab.CALENDAR -> LedgerCalendarTab(
                            month = month,
                            monthStartDay = reports.monthStartDay,
                            selectedDate = selection.selectedDate,
                            onSelectDate = viewModel::selectDate,
                            onEdit = onEditTransaction,
                            onAddForSelectedDate = { onAddTransaction(viewModel.newEntryDateMillis()) },
                        )
                        LedgerSubTab.MONTHLY -> LedgerMonthlyTab(
                            totals = monthlyTotals,
                            activeYearMonth = selection.yearMonth,
                            monthStartDay = reports.monthStartDay,
                            onOpenMonth = viewModel::openMonth,
                        )
                        LedgerSubTab.SUMMARY -> LedgerSummaryTab(
                            yearMonth = selection.yearMonth,
                            total = month.total,
                            budgets = budgets,
                            categories = categories,
                        )
                    }
                }
            }
        }
    }
}

/** `<  2026년 12월  >`; tapping the label jumps back to the current month. */
@Composable
private fun PeriodSelector(
    label: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onLabelClick: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "이전")
        }
        Text(
            label,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClickLabel = "이번 달로 이동", role = Role.Button, onClick = onLabelClick)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
        IconButton(onClick = onNext) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "다음")
        }
    }
}
