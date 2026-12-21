package com.bodymist.openbudgetbook.feature.stats

import com.bodymist.openbudgetbook.data.db.CategoryTotal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class StatsChartMathTest {

    private val eps = 0.001f

    // ------------------------------------------------------------ slices

    @Test
    fun slices_splitFullCircleProportionallyFromTop() {
        val slices = StatsChartMath.slices(listOf(50, 30, 20))
        assertEquals(3, slices.size)
        assertEquals(180f, slices[0].sweepAngle, eps)
        assertEquals(108f, slices[1].sweepAngle, eps)
        assertEquals(72f, slices[2].sweepAngle, eps)
        assertEquals(-90f, slices[0].startAngle, eps)
        assertEquals(90f, slices[1].startAngle, eps)
        assertEquals(198f, slices[2].startAngle, eps)
        assertEquals(360f, slices.sumOf { it.sweepAngle.toDouble() }.toFloat(), eps)
        assertEquals(0.5f, slices[0].fraction, eps)
    }

    @Test
    fun slices_zeroTotalYieldsNoSlices() {
        assertTrue(StatsChartMath.slices(emptyList()).isEmpty())
        assertTrue(StatsChartMath.slices(listOf(0, 0)).isEmpty())
        assertTrue(StatsChartMath.slices(listOf(-5, 0)).isEmpty())
    }

    @Test
    fun slices_gapIsTrimmedSymmetrically() {
        val slices = StatsChartMath.slices(listOf(1, 1), gapDegrees = 2f)
        assertEquals(178f, slices[0].drawSweepAngle, eps)
        assertEquals(-89f, slices[0].drawStartAngle, eps)
        assertEquals(91f, slices[1].drawStartAngle, eps)
    }

    @Test
    fun slices_singleSliceHasNoGap() {
        val slices = StatsChartMath.slices(listOf(0, 42, 0), gapDegrees = 2f)
        assertEquals(360f, slices[1].drawSweepAngle, eps)
        assertEquals(0f, slices[0].drawSweepAngle, eps)
        assertEquals(0f, slices[2].drawSweepAngle, eps)
    }

    @Test
    fun slices_tinySliceKeepsMinimumVisibleSweep() {
        val slices = StatsChartMath.slices(listOf(10_000, 1), gapDegrees = 2f, minDrawSweep = 0.6f)
        // 1/10001 of 360° is ~0.036°, smaller than the gap: drawn at its own full sweep instead.
        assertEquals(slices[1].sweepAngle, slices[1].drawSweepAngle, eps)
        assertTrue(slices[1].drawSweepAngle > 0f)
    }

    // ------------------------------------------------------------ hit testing

    private fun pointAt(angleDeg: Float, radius: Float): Pair<Float, Float> {
        val rad = Math.toRadians(angleDeg.toDouble())
        return (cos(rad) * radius).toFloat() to (sin(rad) * radius).toFloat()
    }

    @Test
    fun sliceIndexAt_findsSliceByAngle() {
        val slices = StatsChartMath.slices(listOf(50, 30, 20))
        val (x0, y0) = pointAt(0f, 90f) // 3 o'clock: inside the first half
        assertEquals(0, StatsChartMath.sliceIndexAt(slices, x0, y0, 70f, 100f))
        val (x1, y1) = pointAt(150f, 90f)
        assertEquals(1, StatsChartMath.sliceIndexAt(slices, x1, y1, 70f, 100f))
        val (x2, y2) = pointAt(-100f, 90f) // just before 12 o'clock: last slice
        assertEquals(2, StatsChartMath.sliceIndexAt(slices, x2, y2, 70f, 100f))
    }

    @Test
    fun sliceIndexAt_ignoresHoleAndOutside() {
        val slices = StatsChartMath.slices(listOf(1, 1))
        assertNull(StatsChartMath.sliceIndexAt(slices, 0f, 10f, 70f, 100f))
        assertNull(StatsChartMath.sliceIndexAt(slices, 0f, 120f, 70f, 100f))
        assertNull(StatsChartMath.sliceIndexAt(emptyList(), 0f, 90f, 70f, 100f))
    }

    @Test
    fun normalize_wrapsAngles() {
        assertEquals(270f, StatsChartMath.normalize(-90f), eps)
        assertEquals(10f, StatsChartMath.normalize(370f), eps)
        assertEquals(0f, StatsChartMath.normalize(360f), eps)
    }

    // ------------------------------------------------------------ percentages

    @Test
    fun percentages_alwaysSumToHundred() {
        val p = StatsChartMath.percentages(listOf(1, 1, 1))
        assertEquals(listOf(33.4, 33.3, 33.3), p)
        assertEquals(1000L, p.sumOf { Math.round(it * 10) })

        val q = StatsChartMath.percentages(listOf(342, 333, 200, 125))
        assertEquals(listOf(34.2, 33.3, 20.0, 12.5), q)

        val r = StatsChartMath.percentages(listOf(7, 7, 7, 7, 7, 7))
        assertEquals(1000L, r.sumOf { Math.round(it * 10) })
    }

    @Test
    fun percentages_zeroTotalGivesZeros() {
        assertEquals(listOf(0.0, 0.0), StatsChartMath.percentages(listOf(0, 0)))
        assertTrue(StatsChartMath.percentages(emptyList()).isEmpty())
    }

    @Test
    fun percentages_zeroEntriesNeverReceiveRemainder() {
        val p = StatsChartMath.percentages(listOf(1, 0, 2))
        assertEquals(0.0, p[1], 0.0)
        assertEquals(100.0, p.sum(), 1e-9)
    }

    @Test
    fun formatPercent_oneDecimal() {
        assertEquals("34.2%", StatsChartMath.formatPercent(34.2))
        assertEquals("5.0%", StatsChartMath.formatPercent(5.0))
        assertEquals("100.0%", StatsChartMath.formatPercent(100.0))
        assertEquals("0.0%", StatsChartMath.formatPercent(0.0))
    }

    @Test
    fun relativeFraction_handlesZero() {
        assertEquals(1f, StatsChartMath.relativeFraction(500, 500), eps)
        assertEquals(0.25f, StatsChartMath.relativeFraction(125, 500), eps)
        assertEquals(0f, StatsChartMath.relativeFraction(0, 0), eps)
        assertEquals(0f, StatsChartMath.relativeFraction(10, 0), eps)
    }

    // ------------------------------------------------------------ nice axis

    @Test
    fun niceAxis_roundsUpToNiceSteps() {
        assertEquals(AxisScale(max = 1_500_000, step = 500_000), StatsChartMath.niceAxis(1_230_000))
        assertEquals(AxisScale(max = 2_000_000, step = 500_000), StatsChartMath.niceAxis(1_800_000))
        assertEquals(AxisScale(max = 400_000, step = 100_000), StatsChartMath.niceAxis(400_000))
        assertEquals(AxisScale(max = 3_000_000, step = 1_000_000), StatsChartMath.niceAxis(2_600_000))
        assertEquals(AxisScale(max = 100_000, step = 25_000), StatsChartMath.niceAxis(90_000))
    }

    @Test
    fun niceAxis_ticksCoverMax() {
        val axis = StatsChartMath.niceAxis(1_230_000)
        assertEquals(listOf(0L, 500_000L, 1_000_000L, 1_500_000L), axis.ticks)
        listOf(1L, 7L, 99L, 12_345L, 987_654_321L).forEach { v ->
            val a = StatsChartMath.niceAxis(v)
            assertTrue("max ${a.max} < $v", a.max >= v)
            assertEquals(0L, a.max % a.step)
            assertTrue(a.ticks.size in 2..6)
        }
    }

    @Test
    fun niceAxis_zeroOrNegativeFallsBackToDefault() {
        val axis = StatsChartMath.niceAxis(0)
        assertEquals(10_000L, axis.step)
        assertEquals(40_000L, axis.max)
        assertEquals(axis, StatsChartMath.niceAxis(-50))
    }

    @Test
    fun niceAxis_smallValuesAvoidFractionalSteps() {
        val axis = StatsChartMath.niceAxis(9)
        assertTrue(axis.step >= 1)
        assertTrue(axis.max >= 9)
    }

    // ------------------------------------------------------------ category rows

    @Test
    fun buildCategoryRows_ranksAndLabels() {
        val rows = buildCategoryRows(
            listOf(
                CategoryTotal(2, "카페", "cafe", 0xFF795548, 20_000, 4),
                CategoryTotal(null, null, null, null, 10_000, 1),
                CategoryTotal(1, "식비", "food", 0xFFE5534B, 70_000, 9),
                CategoryTotal(3, "빈 분류", "etc", 0xFF000000, 0, 0),
            ),
        )
        assertEquals(listOf("식비", "카페", UNCATEGORIZED_NAME), rows.map { it.name })
        assertEquals(listOf(70.0, 20.0, 10.0), rows.map { it.percent })
        assertEquals(1f, rows[0].barFraction, eps)
        assertEquals(20_000f / 70_000f, rows[1].barFraction, eps)
        assertNull(rows[2].categoryId)
    }
}
