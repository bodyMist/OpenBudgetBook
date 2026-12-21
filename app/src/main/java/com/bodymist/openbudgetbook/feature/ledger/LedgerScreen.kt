package com.bodymist.openbudgetbook.feature.ledger

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.bodymist.openbudgetbook.ui.common.PlaceholderScreen

/** Placeholder; replaced in Stage 2. */
@Composable
fun LedgerScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = "가계부",
        icon = Icons.AutoMirrored.Rounded.MenuBook,
        description = "일일 · 달력 · 월별 · 요약 화면이 이곳에 들어갑니다.",
        modifier = modifier,
    )
}
