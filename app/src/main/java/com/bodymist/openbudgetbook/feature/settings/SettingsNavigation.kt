package com.bodymist.openbudgetbook.feature.settings

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import kotlinx.serialization.Serializable

/** Nested graph of the tab. Add sub-destinations inside [settingsGraph] without touching AppNavHost. */
@Serializable
data object SettingsGraphRoute

/** Tab home destination; the bottom bar is visible only on tab home destinations. */
@Serializable
data object SettingsRoute

fun NavGraphBuilder.settingsGraph(navController: NavHostController) {
    navigation<SettingsGraphRoute>(startDestination = SettingsRoute) {
        composable<SettingsRoute> {
            SettingsScreen()
        }
    }
}
