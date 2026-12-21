package com.bodymist.openbudgetbook.feature.stats

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import kotlinx.serialization.Serializable

/** Nested graph of the tab. Add sub-destinations inside [statsGraph] without touching AppNavHost. */
@Serializable
data object StatsGraphRoute

/** Tab home destination; the bottom bar is visible only on tab home destinations. */
@Serializable
data object StatsRoute

fun NavGraphBuilder.statsGraph(navController: NavHostController) {
    navigation<StatsGraphRoute>(startDestination = StatsRoute) {
        composable<StatsRoute> {
            StatsScreen()
        }
    }
}
