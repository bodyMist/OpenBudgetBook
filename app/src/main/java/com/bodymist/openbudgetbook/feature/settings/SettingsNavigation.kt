package com.bodymist.openbudgetbook.feature.settings

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import kotlinx.serialization.Serializable

@Serializable data object SettingsGraphRoute
@Serializable data object SettingsRoute
@Serializable data object CategoryManagerRoute
@Serializable data object BudgetManagerRoute
@Serializable data object NotificationInboxRoute

fun NavGraphBuilder.settingsGraph(navController: NavHostController) {
    navigation<SettingsGraphRoute>(startDestination = SettingsRoute) {
        composable<SettingsRoute> {
            SettingsScreen(
                onInbox = { navController.navigate(NotificationInboxRoute) },
                onCategories = { navController.navigate(CategoryManagerRoute) },
                onBudgets = { navController.navigate(BudgetManagerRoute) },
            )
        }
        composable<CategoryManagerRoute> { CategoryManagerScreen { navController.navigateUp() } }
        composable<BudgetManagerRoute> { BudgetManagerScreen { navController.navigateUp() } }
        composable<NotificationInboxRoute> { NotificationInboxScreen { navController.navigateUp() } }
    }
}
