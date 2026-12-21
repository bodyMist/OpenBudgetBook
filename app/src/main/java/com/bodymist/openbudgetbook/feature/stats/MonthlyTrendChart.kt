package com.bodymist.openbudgetbook.feature.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.bodymist.openbudgetbook.data.db.MonthlyTotal
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import com.bodymist.openbudgetbook.ui.theme.OpenBudgetBookTheme

/**
 * Grouped bar chart: income (blue) and expense (coral red) per month, with horizontal grid lines,
 * compact Y labels (`50만`, `100만`) and month labels. Tapping a month group selects it.
 */
@Composable
fun MonthlyTrendChart(
    months: List<MonthlyTotal>,
    selectedYearMonth: String?,
    onMonthClick: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenBudgetBookTheme.budgetColors
    val incomeColor = colors.income
    val expenseColor = colors.expense
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val highlightColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = labelColor)
    val selectedLabelStyle = labelStyle.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()

    val axis = remember(months) {
        StatsChartMath.niceAxis(months.maxOfOrNull { maxOf(it.income, it.expense) } ?: 0L)
    }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(months) {
        grow.snapTo(0f)
        grow.animateTo(1f, tween(durationMillis = 600, easing = FastOutSlowInEasing))
    }
    val currentMonths by rememberUpdatedState(months)
    val currentSelected by rememberUpdatedState(selectedYearMonth)
    val currentOnClick by rememberUpdatedState(onMonthClick)

    Column(modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            LegendDot(incomeColor, "수입")
            LegendDot(expenseColor, "지출")
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .semantics {
                    contentDescription = "월별 추이 차트: " + months.joinToString {
                        "${DateFormatters.formatMonth(it.yearMonth)} 수입 ${CurrencyFormatter.format(it.income)} 지출 ${CurrencyFormatter.format(it.expense)}"
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        val list = currentMonths
                        if (list.isEmpty()) return@detectTapGestures
                        val left = Y_LABEL_WIDTH.toPx()
                        val slot = (size.width - left) / list.size
                        val index = ((pos.x - left) / slot).toInt()
                        val ym = list.getOrNull(index)?.yearMonth
                        currentOnClick(if (ym == null || ym == currentSelected) null else ym)
                    }
                },
        ) {
            val left = Y_LABEL_WIDTH.toPx()
            val bottomLabels = 22.dp.toPx()
            val top = 8.dp.toPx()
            val plotHeight = size.height - bottomLabels - top
            val plotBottom = top + plotHeight

            // Grid lines + Y labels.
            axis.ticks.forEach { tick ->
                val y = plotBottom - plotHeight * (tick.toFloat() / axis.max)
                drawLine(
                    color = gridColor,
                    start = Offset(left, y),
                    end = Offset(size.width, y),
                    strokeWidth = if (tick == 0L) 1.2.dp.toPx() else 0.8.dp.toPx(),
                )
                val text = if (tick == 0L) "0" else CurrencyFormatter.formatCompact(tick)
                val layout = measurer.measure(text, labelStyle)
                drawText(
                    layout,
                    topLeft = Offset(left - layout.size.width - 6.dp.toPx(), y - layout.size.height / 2f),
                )
            }
            if (months.isEmpty()) return@Canvas

            val slot = (size.width - left) / months.size
            val barWidth = (slot * 0.26f).coerceAtMost(14.dp.toPx())
            val pairGap = 3.dp.toPx()
            val radius = CornerRadius(barWidth / 2.5f, barWidth / 2.5f)
            val progress = grow.value

            months.forEachIndexed { i, m ->
                val centerX = left + slot * i + slot / 2f
                val isSelected = m.yearMonth == selectedYearMonth
                if (isSelected) {
                    drawRoundRect(
                        color = highlightColor,
                        topLeft = Offset(centerX - slot / 2f + 2.dp.toPx(), top),
                        size = Size(slot - 4.dp.toPx(), plotHeight),
                        cornerRadius = CornerRadius(8.dp.toPx()),
                    )
                }
                val dim = selectedYearMonth != null && !isSelected
                drawBar(incomeColor.dimIf(dim), centerX - pairGap / 2f - barWidth, barWidth, m.income, axis.max, plotBottom, plotHeight * progress, radius)
                drawBar(expenseColor.dimIf(dim), centerX + pairGap / 2f, barWidth, m.expense, axis.max, plotBottom, plotHeight * progress, radius)

                val label = measurer.measure(DateFormatters.formatMonth(m.yearMonth), if (isSelected) selectedLabelStyle else labelStyle)
                drawText(
                    label,
                    topLeft = Offset(centerX - label.size.width / 2f, plotBottom + 5.dp.toPx()),
                )
            }
        }
    }
}

private val Y_LABEL_WIDTH = 44.dp

private fun Color.dimIf(dim: Boolean): Color = if (dim) copy(alpha = 0.35f) else this

/** A bar rounded only at the top, growing from [bottom]. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBar(
    color: Color,
    x: Float,
    width: Float,
    value: Long,
    max: Long,
    bottom: Float,
    fullHeight: Float,
    radius: CornerRadius,
) {
    if (value <= 0L || max <= 0L) return
    val h = (fullHeight * (value.toFloat() / max)).coerceAtLeast(1.5f)
    drawRoundRect(color, topLeft = Offset(x, bottom - h), size = Size(width, h), cornerRadius = radius)
    // Square off the bottom corners.
    val square = minOf(radius.y, h / 2f)
    drawRect(color, topLeft = Offset(x, bottom - square), size = Size(width, square))
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.foundation.layout.Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
