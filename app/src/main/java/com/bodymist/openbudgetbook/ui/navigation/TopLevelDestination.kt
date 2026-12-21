package com.bodymist.openbudgetbook.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.ui.graphics.vector.ImageVector
import com.bodymist.openbudgetbook.R
import com.bodymist.openbudgetbook.feature.assets.AssetsGraphRoute
import com.bodymist.openbudgetbook.feature.assets.AssetsRoute
import com.bodymist.openbudgetbook.feature.ledger.LedgerGraphRoute
import com.bodymist.openbudgetbook.feature.ledger.LedgerRoute
import com.bodymist.openbudgetbook.feature.settings.SettingsGraphRoute
import com.bodymist.openbudgetbook.feature.settings.SettingsRoute
import com.bodymist.openbudgetbook.feature.stats.StatsGraphRoute
import com.bodymist.openbudgetbook.feature.stats.StatsRoute
import kotlin.reflect.KClass

/** The four bottom navigation tabs: 가계부 · 통계 · 자산 · 더보기. */
enum class TopLevelDestination(
    @param:StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    /** Nested graph route navigated to when the tab is tapped. */
    val graphRoute: Any,
    /** Home destination of the tab (bottom bar is visible there). */
    val homeRoute: KClass<*>,
) {
    LEDGER(
        R.string.tab_ledger,
        Icons.AutoMirrored.Rounded.MenuBook,
        Icons.AutoMirrored.Outlined.MenuBook,
        LedgerGraphRoute,
        LedgerRoute::class,
    ),
    STATS(R.string.tab_stats, Icons.Rounded.PieChart, Icons.Outlined.PieChart, StatsGraphRoute, StatsRoute::class),
    ASSETS(
        R.string.tab_assets,
        Icons.Rounded.AccountBalanceWallet,
        Icons.Outlined.AccountBalanceWallet,
        AssetsGraphRoute,
        AssetsRoute::class,
    ),
    MORE(R.string.tab_more, Icons.Rounded.MoreHoriz, Icons.Outlined.MoreHoriz, SettingsGraphRoute, SettingsRoute::class),
    ;

    val graphRouteClass: KClass<*> get() = graphRoute::class
}
