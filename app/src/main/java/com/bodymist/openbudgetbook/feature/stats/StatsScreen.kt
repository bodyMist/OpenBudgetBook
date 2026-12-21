package com.bodymist.openbudgetbook.feature.stats

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.bodymist.openbudgetbook.ui.common.PlaceholderScreen

/** Placeholder; replaced in Stage 2. */
@Composable
fun StatsScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = "통계",
        icon = Icons.Rounded.PieChart,
        description = "카테고리별 지출 · 수입 통계와 예산 현황이 이곳에 들어갑니다.",
        modifier = modifier,
    )
}
