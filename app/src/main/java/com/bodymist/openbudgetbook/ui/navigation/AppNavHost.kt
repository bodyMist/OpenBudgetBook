package com.bodymist.openbudgetbook.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.bodymist.openbudgetbook.feature.assets.assetsGraph
import com.bodymist.openbudgetbook.feature.ledger.LedgerGraphRoute
import com.bodymist.openbudgetbook.feature.ledger.ledgerGraph
import com.bodymist.openbudgetbook.feature.settings.settingsGraph
import com.bodymist.openbudgetbook.feature.stats.statsGraph
import com.bodymist.openbudgetbook.ui.common.LocalAppContainer

/**
 * Root scaffold: bottom NavigationBar + NavHost.
 *
 * The root handles side cutouts, landscape system bars and the bottom bar. Each screen draws edge-to-edge
 * and handles the status bar itself (e.g. via its own Scaffold/TopAppBar). On sub-screens the
 * bottom bar is hidden and screens receive the full system-bar insets.
 */
@Composable
fun OpenBudgetBookAppRoot(
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = currentDestination == null ||
        TopLevelDestination.entries.any { currentDestination.hasRoute(it.homeRoute) }

    Scaffold(
        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBottomBar) {
                AppNavigationBar(
                    currentDestination = currentDestination,
                    onSelect = { navController.navigateToTopLevel(it) },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = LedgerGraphRoute,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() },
        ) {
            appDestinations(navController)
        }
    }
}

internal fun NavGraphBuilder.appDestinations(navController: NavHostController) {
    ledgerGraph(navController)
    statsGraph(navController)
    assetsGraph(navController)
    settingsGraph(navController)
}

@Composable
private fun AppNavigationBar(
    currentDestination: NavDestination?,
    onSelect: (TopLevelDestination) -> Unit,
) {
    val pendingCount by LocalAppContainer.current.budgetRepository.observePendingNotificationCount()
        .collectAsStateWithLifecycle(initialValue = 0)
    NavigationBar {
        TopLevelDestination.entries.forEach { destination ->
            val selected = currentDestination.isInTab(destination)
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(destination) },
                icon = {
                    // 더보기 tab hosts the notification inbox: badge the number of unreviewed captures.
                    val badgeCount = if (destination == TopLevelDestination.MORE) pendingCount else 0
                    BadgedBox(
                        badge = {
                            if (badgeCount > 0) {
                                val label = if (badgeCount > 99) "99+" else badgeCount.toString()
                                Badge(Modifier.semantics { contentDescription = "확인할 알림 ${badgeCount}건" }) {
                                    Text(label)
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                            contentDescription = null,
                        )
                    }
                },
                label = { Text(stringResource(destination.labelRes)) },
            )
        }
    }
}

private fun NavDestination?.isInTab(destination: TopLevelDestination): Boolean =
    this?.hierarchy?.any { it.hasRoute(destination.graphRouteClass) } ?: (destination == TopLevelDestination.LEDGER)

/** Switches tabs, keeping a single copy of each tab's back stack (state saved and restored). */
fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.graphRoute) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
