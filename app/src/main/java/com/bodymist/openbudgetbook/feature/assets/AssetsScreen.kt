package com.bodymist.openbudgetbook.feature.assets

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.bodymist.openbudgetbook.ui.common.PlaceholderScreen

/** Placeholder; replaced in Stage 2. */
@Composable
fun AssetsScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = "자산",
        icon = Icons.Rounded.AccountBalanceWallet,
        description = "자산 · 부채 · 순자산과 계좌별 잔액이 이곳에 들어갑니다.",
        modifier = modifier,
    )
}
