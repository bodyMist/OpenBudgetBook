package com.bodymist.openbudgetbook.feature.stats

import kotlin.math.atan2
import kotlin.math.sqrt

/** Geometry of one donut slice. Angles are in degrees, clockwise, as Compose `drawArc` expects. */
data class SliceGeometry(
    val index: Int,
    val value: Long,
    /** Share of the total in 0f..1f. */
    val fraction: Float,
    /** Absolute start angle (0 = 3 o'clock). */
    val startAngle: Float,
    /** Full sweep including the gap. */
    val sweepAngle: Float,
    /** Start/sweep to draw, with half of the gap trimmed on each side. */
    val drawStartAngle: Float,
    val drawSweepAngle: Float,
)

/** A Y axis that starts at zero and ends at [max], ticked every [step]. */
data class AxisScale(val max: Long, val step: Long) {
    /** Tick values from 0 to [max] inclusive. */
    val ticks: List<Long> get() = (0..(max / step)).map { it * step }
}

/** Pure math behind the stats charts, kept free of Compose so it is unit-testable. */
object StatsChartMath {

    const val TOP_ANGLE = -90f

    /**
     * Splits 360° among [values] starting at [startAngle]. Negative values count as zero.
     * With more than one visible slice, [gapDegrees] is trimmed from every slice so neighbours
     * are separated; a slice never shrinks below [minDrawSweep]. A zero total yields no slices.
     */
    fun slices(
        values: List<Long>,
        startAngle: Float = TOP_ANGLE,
        gapDegrees: Float = 0f,
        minDrawSweep: Float = 0.6f,
    ): List<SliceGeometry> {
        val clamped = values.map { it.coerceAtLeast(0) }
        val total = clamped.sum()
        if (total <= 0L) return emptyList()
        val visible = clamped.count { it > 0 }
        val gap = if (visible > 1) gapDegrees.coerceAtLeast(0f) else 0f
        var cursor = startAngle
        val result = ArrayList<SliceGeometry>(clamped.size)
        clamped.forEachIndexed { index, value ->
            val fraction = (value.toDouble() / total).toFloat()
            val sweep = fraction * 360f
            val drawSweep = if (value == 0L) 0f else (sweep - gap).coerceAtLeast(minOf(minDrawSweep, sweep))
            val drawStart = cursor + (sweep - drawSweep) / 2f
            result += SliceGeometry(index, value, fraction, cursor, sweep, drawStart, drawSweep)
            cursor += sweep
        }
        return result
    }

    /**
     * Percentages with one decimal that always add up to exactly 100.0 (largest remainder method),
     * so the ranked list never shows `99.9%` or `100.1%` in total. Zero total gives all zeros.
     */
    fun percentages(values: List<Long>): List<Double> {
        val clamped = values.map { it.coerceAtLeast(0) }
        val total = clamped.sum()
        if (total <= 0L) return clamped.map { 0.0 }
        // Work in tenths of a percent: 1000 units = 100.0%.
        val exact = clamped.map { it.toDouble() * 1000.0 / total }
        val floors = exact.map { kotlin.math.floor(it).toLong() }.toMutableList()
        var remaining = 1000L - floors.sum()
        val order = exact.indices
            .filter { clamped[it] > 0 }
            .sortedWith(compareByDescending<Int> { exact[it] - floors[it] }.thenByDescending { clamped[it] })
        var i = 0
        while (remaining > 0 && order.isNotEmpty()) {
            floors[order[i % order.size]] += 1
            remaining--
            i++
        }
        return floors.map { it / 10.0 }
    }

    /** `34.2` -> `34.2%`, `5.0` -> `5.0%`. */
    fun formatPercent(percent: Double): String {
        val tenths = kotlin.math.round(percent * 10).toLong()
        return "${tenths / 10}.${kotlin.math.abs(tenths % 10)}%"
    }

    /** Progress-bar fill for [value] relative to the largest value (the top row is always full). */
    fun relativeFraction(value: Long, maxValue: Long): Float =
        if (maxValue <= 0L || value <= 0L) 0f else (value.toDouble() / maxValue).toFloat().coerceIn(0f, 1f)

    /**
     * A "nice" axis (steps of 1, 2, 2.5 or 5 × 10ⁿ) covering [maxValue] with about [targetTicks]
     * intervals, e.g. 1,230,000 -> max 1,500,000 step 500,000 (`50만`, `100만`, `150만`).
     */
    fun niceAxis(maxValue: Long, targetTicks: Int = 4): AxisScale {
        val ticks = targetTicks.coerceAtLeast(1)
        if (maxValue <= 0L) return AxisScale(max = DEFAULT_STEP * ticks, step = DEFAULT_STEP)
        val raw = (maxValue - 1) / ticks + 1
        var magnitude = 1L
        while (magnitude <= raw / 10) magnitude *= 10
        // 10 × magnitude > raw always holds, so `first` never fails. 2.5 is skipped below 10.
        val step = NICE_MULTIPLIERS
            .map { it * magnitude }
            .filter { it >= 1.0 && it == kotlin.math.floor(it) }
            .map { it.toLong() }
            .first { it >= raw }
        val intervals = (maxValue - 1) / step + 1
        val max = if (intervals > Long.MAX_VALUE / step) Long.MAX_VALUE else intervals * step
        return AxisScale(max = max, step = step)
    }

    /**
     * Index of the slice under ([dx], [dy]) measured from the donut centre, or null when the point
     * is outside the ring between [innerRadius] and [outerRadius] or in a gap-free zero slice.
     */
    fun sliceIndexAt(
        slices: List<SliceGeometry>,
        dx: Float,
        dy: Float,
        innerRadius: Float,
        outerRadius: Float,
    ): Int? {
        if (slices.isEmpty()) return null
        val distance = sqrt(dx * dx + dy * dy)
        if (distance < innerRadius || distance > outerRadius) return null
        val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        val origin = slices.first().startAngle
        val relative = normalize(angle - origin)
        // Slices are laid out in ascending order from the origin, so the last visible slice that
        // starts at or before the touch angle contains it (this also absorbs float drift near 360°).
        return slices.lastOrNull { s -> s.sweepAngle > 0f && (s.startAngle - origin) <= relative }?.index
    }

    /** Wraps any angle into 0 until 360. */
    fun normalize(angle: Float): Float {
        val r = angle % 360f
        return if (r < 0f) r + 360f else r
    }

    private const val DEFAULT_STEP = 10_000L
    private val NICE_MULTIPLIERS = listOf(1.0, 2.0, 2.5, 5.0, 10.0)
}
