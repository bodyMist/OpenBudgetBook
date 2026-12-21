package com.bodymist.openbudgetbook.feature.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bodymist.openbudgetbook.data.db.CategoryTotal
import com.bodymist.openbudgetbook.data.repository.BudgetProgress
import com.bodymist.openbudgetbook.ui.common.CategoryIconMapper
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import com.bodymist.openbudgetbook.ui.theme.OpenBudgetBookTheme
import kotlin.math.roundToInt

private const val TOP_CATEGORY_COUNT = 5

/** 합계: month overview, budget progress and top spending categories. */
@Composable
fun LedgerSummaryTab(
    yearMonth: String,
    total: DayTotal,
    budgets: List<BudgetProgress>,
    categories: List<CategoryTotal>,
    modifier: Modifier = Modifier,
) {
    val monthLabel = DateFormatters.formatMonth(yearMonth)
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "overview") { OverviewCard(monthLabel, total) }
        item(key = "budgets") { BudgetCard(monthLabel, budgets) }
        item(key = "categories") { TopCategoriesCard(monthLabel, categories) }
    }
}

@Composable
private fun SummaryCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun OverviewCard(monthLabel: String, total: DayTotal) {
    val colors = OpenBudgetBookTheme.budgetColors
    SummaryCard("$monthLabel 수입 · 지출") {
        AmountLine("수입", CurrencyFormatter.format(total.income), colors.income)
        AmountLine("지출", CurrencyFormatter.format(total.expense), colors.expense)
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("합계", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                CurrencyFormatter.formatSigned(total.net),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.forSignedAmount(total.net, MaterialTheme.colorScheme.onSurface),
            )
        }
        if (total.income > 0) {
            val savingRate = (total.net.toDouble() / total.income * 100).roundToInt()
            Text(
                "수입 대비 ${if (savingRate >= 0) "저축률 $savingRate%" else "초과 지출 ${-savingRate}%"}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.End).padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun AmountLine(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium, color = color)
    }
}

@Composable
private fun BudgetCard(monthLabel: String, budgets: List<BudgetProgress>) {
    SummaryCard("$monthLabel 예산") {
        if (budgets.isEmpty()) {
            Text(
                "설정된 예산이 없어요. 설정 > 예산에서 월 예산을 정하면 진행률을 보여 드려요.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            // Overall budget first, then category budgets by size.
            val ordered = budgets.sortedWith(
                compareBy<BudgetProgress> { it.budget.categoryId != null }.thenByDescending { it.budget.amount },
            )
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ordered.forEach { BudgetLine(it) }
            }
        }
    }
}

@Composable
private fun BudgetLine(progress: BudgetProgress) {
    val colors = OpenBudgetBookTheme.budgetColors
    val over = progress.remaining < 0
    val percent = (progress.ratio * 100).roundToInt()
    val barColor = when {
        over -> colors.expense
        progress.ratio >= 0.8f -> Color(0xFFF59E0B)
        else -> colors.income
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (progress.budget.categoryId == null) "전체 예산" else progress.categoryName ?: "삭제된 분류",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (progress.budget.categoryId == null) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("$percent%", style = MaterialTheme.typography.labelLarge, color = barColor)
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progress.ratio.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(4.dp))
        Row {
            Text(
                "${CurrencyFormatter.format(progress.spent)} / ${CurrencyFormatter.format(progress.budget.amount)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (over) "${CurrencyFormatter.format(-progress.remaining)} 초과" else "${CurrencyFormatter.format(progress.remaining)} 남음",
                style = MaterialTheme.typography.labelMedium,
                color = if (over) colors.expense else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TopCategoriesCard(monthLabel: String, categories: List<CategoryTotal>) {
    SummaryCard("$monthLabel 지출 상위 분류") {
        val sum = categories.sumOf { it.total }
        if (categories.isEmpty() || sum <= 0) {
            Text(
                "이번 달 지출 내역이 아직 없어요.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                categories.sortedByDescending { it.total }.take(TOP_CATEGORY_COUNT).forEach { c ->
                    val color = c.colorHex?.let { Color(it.toInt()) } ?: MaterialTheme.colorScheme.onSurfaceVariant
                    val share = c.total.toFloat() / sum
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryIconCircle(CategoryIconMapper.iconFor(c.iconKey), color, size = 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    c.categoryName ?: "미분류",
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(CurrencyFormatter.format(c.total), style = MaterialTheme.typography.titleSmall)
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LinearProgressIndicator(
                                    progress = { share },
                                    modifier = Modifier.weight(1f).height(6.dp),
                                    color = color,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    strokeCap = StrokeCap.Round,
                                    gapSize = 0.dp,
                                    drawStopIndicator = {},
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "${(share * 100).roundToInt()}% · ${c.count}건",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
