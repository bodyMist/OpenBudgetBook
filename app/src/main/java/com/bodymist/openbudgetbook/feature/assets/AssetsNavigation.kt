package com.bodymist.openbudgetbook.feature.assets

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import kotlinx.serialization.Serializable

/** Nested graph of the tab. Add sub-destinations inside [assetsGraph] without touching AppNavHost. */
@Serializable
data object AssetsGraphRoute

/** Tab home destination; the bottom bar is visible only on tab home destinations. */
@Serializable
data object AssetsRoute

fun NavGraphBuilder.assetsGraph(navController: NavHostController) {
    navigation<AssetsGraphRoute>(startDestination = AssetsRoute) {
        composable<AssetsRoute> {
            AssetsScreen()
        }
    }
}
