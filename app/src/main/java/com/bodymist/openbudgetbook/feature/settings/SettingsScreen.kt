package com.bodymist.openbudgetbook.feature.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.bodymist.openbudgetbook.ui.common.PlaceholderScreen

/** Placeholder; replaced in Stage 2. */
@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = "더보기",
        icon = Icons.Rounded.MoreHoriz,
        description = "설정, 카테고리 관리, 잠금, 알림 자동 기록이 이곳에 들어갑니다.",
        modifier = modifier,
    )
}
