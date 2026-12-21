package com.bodymist.openbudgetbook.feature.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bodymist.openbudgetbook.data.db.MonthlyTotal
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.ui.common.CategoryIconMapper
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import com.bodymist.openbudgetbook.ui.common.LocalPeriodRepository
import com.bodymist.openbudgetbook.ui.common.appViewModel
import com.bodymist.openbudgetbook.ui.theme.OpenBudgetBookTheme

/**
 * 통계 tab: 분류별 (donut + ranked categories) and 추이 (grouped monthly bars + summary list).
 * [onOpenCategory] receives (categoryId or null for uncategorized, name, yearMonth, type).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    onOpenCategory: (Long?, String, String, TransactionType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reports = LocalPeriodRepository.current
    val viewModel = appViewModel(key = "stats-${reports.monthStartDay}") { StatsViewModel(reports) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    MonthNavigator(
                        label = DateFormatters.formatYearMonth(state.yearMonth),
                        onPrevious = viewModel::previousMonth,
                        onNext = viewModel::nextMonth,
                    )
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        // Selection is per month/type; reset when either changes.
        var selectedSlice by remember(state.yearMonth, state.type, state.categoryRows) { mutableStateOf<Int?>(null) }
        var selectedTrendMonth by remember(state.yearMonth, state.trendRange) { mutableStateOf<String?>(null) }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item(key = "mode") {
                TwoWaySwitch(
                    options = listOf("분류별", "추이"),
                    selectedIndex = state.mode.ordinal,
                    onSelect = { viewModel.setMode(StatsViewMode.entries[it]) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            when (state.mode) {
                StatsViewMode.CATEGORY -> {
                    item(key = "typeToggle") {
                        IncomeExpenseToggle(
                            selected = state.type,
                            income = state.monthIncome,
                            expense = state.monthExpense,
                            onSelect = viewModel::setType,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    item(key = "donut") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                            CategoryDonutChart(
                                rows = state.categoryRows,
                                total = state.selectedTotal,
                                totalLabel = if (state.type == TransactionType.INCOME) "총 수입" else "총 지출",
                                selectedIndex = selectedSlice,
                                onSliceClick = { selectedSlice = it },
                                modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth(0.72f),
                            )
                        }
                    }
                    if (state.categoryRows.isEmpty() && !state.loading) {
                        item(key = "empty") { EmptyHint("이 달에는 ${if (state.type == TransactionType.INCOME) "수입" else "지출"} 내역이 없습니다.") }
                    }
                    itemsIndexed(state.categoryRows, key = { _, row -> "cat_${row.categoryId}" }) { index, row ->
                        CategoryRankRow(
                            row = row,
                            selected = selectedSlice == index,
                            onClick = {
                                selectedSlice = index
                                onOpenCategory(row.categoryId, row.name, state.yearMonth, state.type)
                            },
                        )
                    }
                }
                StatsViewMode.TREND -> {
                    item(key = "range") {
                        TwoWaySwitch(
                            options = TrendRange.entries.map { it.label },
                            selectedIndex = state.trendRange.ordinal,
                            onSelect = { viewModel.setTrendRange(TrendRange.entries[it]) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    item(key = "trendTotals") { TrendTotals(state.trend, Modifier.padding(16.dp)) }
                    item(key = "trendChart") {
                        MonthlyTrendChart(
                            months = state.trend,
                            selectedYearMonth = selectedTrendMonth,
                            onMonthClick = { selectedTrendMonth = it },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    item(key = "trendHeader") {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
                        ) {
                            Text("월", Modifier.weight(0.8f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("수입", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                            Text("지출", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                            Text("합계", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    val newestFirst = state.trend.asReversed()
                    itemsIndexed(newestFirst, key = { _, m -> "month_${m.yearMonth}" }) { _, month ->
                        MonthSummaryRow(
                            month = month,
                            selected = month.yearMonth == selectedTrendMonth,
                            onClick = {
                                selectedTrendMonth = if (selectedTrendMonth == month.yearMonth) null else month.yearMonth
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TwoWaySwitch(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { index, label ->
            SegmentedButton(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                icon = {},
            ) {
                Text(label)
            }
        }
    }
}

/** 지출 / 수입 cards that double as the type switch and show the month totals. */
@Composable
private fun IncomeExpenseToggle(
    selected: TransactionType,
    income: Long,
    expense: Long,
    onSelect: (TransactionType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenBudgetBookTheme.budgetColors
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TypeCard(
            label = "지출",
            amount = expense,
            accent = colors.expense,
            container = colors.expenseContainer,
            selected = selected == TransactionType.EXPENSE,
            onClick = { onSelect(TransactionType.EXPENSE) },
            modifier = Modifier.weight(1f),
        )
        TypeCard(
            label = "수입",
            amount = income,
            accent = colors.income,
            container = colors.incomeContainer,
            selected = selected == TransactionType.INCOME,
            onClick = { onSelect(TransactionType.INCOME) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TypeCard(
    label: String,
    amount: Long,
    accent: Color,
    container: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) container else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                CurrencyFormatter.format(amount),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CategoryRankRow(row: CategoryStatRow, selected: Boolean, onClick: () -> Unit) {
    val color = categoryColor(row.colorHex)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.surfaceContainerLow else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PercentBadge(StatsChartMath.formatPercent(row.percent), color)
        CategoryIconBadge(CategoryIconMapper.iconFor(row.iconKey), color)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    "  ${row.count}건",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    CurrencyFormatter.format(row.total),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            ThinBar(row.barFraction, color)
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun TrendTotals(months: List<MonthlyTotal>, modifier: Modifier = Modifier) {
    val colors = OpenBudgetBookTheme.budgetColors
    val income = months.sumOf { it.income }
    val expense = months.sumOf { it.expense }
    val active = months.count { it.income > 0 || it.expense > 0 }.coerceAtLeast(1)
    OutlinedCard(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            SummaryCell("총 수입", CurrencyFormatter.format(income), colors.income, Modifier.weight(1f))
            SummaryCell("총 지출", CurrencyFormatter.format(expense), colors.expense, Modifier.weight(1f))
            SummaryCell("월평균 지출", CurrencyFormatter.format(expense / active), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SummaryCell(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MonthSummaryRow(month: MonthlyTotal, selected: Boolean, onClick: () -> Unit) {
    val colors = OpenBudgetBookTheme.budgetColors
    val end = TextAlign.End
    Surface(
        onClick = onClick,
        color = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                shortMonthLabel(month.yearMonth),
                modifier = Modifier.weight(0.8f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
            Text(CurrencyFormatter.formatNumber(month.income), Modifier.weight(1f), color = colors.income, style = MaterialTheme.typography.bodyMedium, textAlign = end, maxLines = 1)
            Text(CurrencyFormatter.formatNumber(month.expense), Modifier.weight(1f), color = colors.expense, style = MaterialTheme.typography.bodyMedium, textAlign = end, maxLines = 1)
            Text(
                CurrencyFormatter.formatNumber(month.net).let { if (month.net > 0) "+$it" else it },
                Modifier.weight(1f),
                color = colors.forSignedAmount(month.net, MaterialTheme.colorScheme.onSurface),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = end,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/** `2026-12` -> `12월`; January also shows the year (`2027년 1월`) so year boundaries are clear. */
internal fun shortMonthLabel(yearMonth: String): String {
    val ym = DateFormatters.parseYearMonth(yearMonth)
    return if (ym.monthValue == 1) DateFormatters.formatYearMonth(yearMonth) else DateFormatters.formatMonth(yearMonth)
}
