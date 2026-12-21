package com.bodymist.openbudgetbook.feature.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter

/** Palette for categories without a stored color (and for the uncategorized slice). */
val UncategorizedColor = Color(0xFF9CA3AF)

fun categoryColor(colorHex: Long?): Color = colorHex?.let { Color(it.toInt()) } ?: UncategorizedColor

/**
 * Donut chart of [rows]. Tapping a slice reports its index through [onSliceClick]; tapping the
 * hole or the same slice again passes null. The centre shows the total, or the selected slice.
 */
@Composable
fun CategoryDonutChart(
    rows: List<CategoryStatRow>,
    total: Long,
    totalLabel: String,
    selectedIndex: Int?,
    onSliceClick: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    ringWidth: Dp = 30.dp,
    gapDegrees: Float = 1.6f,
) {
    val slices = remember(rows, gapDegrees) {
        StatsChartMath.slices(rows.map { it.total }, gapDegrees = gapDegrees)
    }
    // Sweep-in animation whenever the data set changes (smooth at 120 Hz).
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(rows) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(durationMillis = 650, easing = FastOutSlowInEasing))
    }
    val emphasis by animateFloatAsState(
        targetValue = if (selectedIndex != null) 1f else 0f,
        animationSpec = tween(220),
        label = "donutEmphasis",
    )
    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentOnClick by rememberUpdatedState(onSliceClick)
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val colors = remember(rows) { rows.map { categoryColor(it.colorHex) } }
    val selected = selectedIndex?.let(rows::getOrNull)
    val description = rows.joinToString { "${it.name} ${StatsChartMath.formatPercent(it.percent)}" }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .semantics { contentDescription = "분류별 차트: $description" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(slices, ringWidth) {
                    detectTapGestures { pos ->
                        val stroke = ringWidth.toPx()
                        val outer = size.width.coerceAtMost(size.height) / 2f
                        val hit = StatsChartMath.sliceIndexAt(
                            slices = slices,
                            dx = pos.x - size.width / 2f,
                            dy = pos.y - size.height / 2f,
                            innerRadius = outer - stroke * 1.6f,
                            outerRadius = outer,
                        )
                        currentOnClick(if (hit == null || hit == currentSelected) null else hit)
                    }
                },
        ) {
            val stroke = ringWidth.toPx()
            val extra = stroke * 0.22f
            val diameter = size.minDimension - stroke - extra * 2
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)

            if (slices.isEmpty()) {
                drawArc(trackColor, 0f, 360f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke))
                return@Canvas
            }
            val progress = reveal.value
            val limit = StatsChartMath.TOP_ANGLE + 360f * progress
            slices.forEach { s ->
                if (s.drawSweepAngle <= 0f || s.drawStartAngle >= limit) return@forEach
                val sweep = minOf(s.drawSweepAngle, limit - s.drawStartAngle)
                val isSelected = s.index == selectedIndex
                val alpha = if (isSelected) 1f else 1f - 0.6f * emphasis
                val width = if (isSelected) stroke + extra * 2 * emphasis else stroke
                drawArc(
                    color = colors[s.index].copy(alpha = alpha),
                    startAngle = s.drawStartAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width),
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = ringWidth * 2),
        ) {
            if (selected != null) {
                Text(
                    selected.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = categoryColor(selected.colorHex),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    StatsChartMath.formatPercent(selected.percent),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    CurrencyFormatter.format(selected.total),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            } else {
                Text(
                    totalLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    CurrencyFormatter.format(total),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (rows.isEmpty()) {
                    Text(
                        "내역이 없습니다",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
