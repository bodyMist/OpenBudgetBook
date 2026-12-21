package com.bodymist.openbudgetbook.feature.stats

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import androidx.navigation.toRoute
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.feature.ledger.TransactionEditorRoute
import kotlinx.serialization.Serializable

/** Nested graph of the tab. Add sub-destinations inside [statsGraph] without touching AppNavHost. */
@Serializable
data object StatsGraphRoute

/** Tab home destination; the bottom bar is visible only on tab home destinations. */
@Serializable
data object StatsRoute

/**
 * Transactions of one category in one month.
 * @param categoryId [UNCATEGORIZED_ID] for entries without a category.
 * @param type [TransactionType] name (kept as a String so the route needs no custom NavType).
 */
@Serializable
data class StatsCategoryDetailRoute(
    val categoryId: Long,
    val categoryName: String,
    val yearMonth: String,
    val type: String,
) {
    val nullableCategoryId: Long? get() = categoryId.takeUnless { it == UNCATEGORIZED_ID }

    val transactionType: TransactionType
        get() = TransactionType.entries.firstOrNull { it.name == type } ?: TransactionType.EXPENSE

    companion object {
        const val UNCATEGORIZED_ID = -1L
    }
}

fun NavGraphBuilder.statsGraph(navController: NavHostController) {
    navigation<StatsGraphRoute>(startDestination = StatsRoute) {
        composable<StatsRoute> {
            StatsScreen(
                onOpenCategory = { categoryId, name, yearMonth, type ->
                    navController.navigate(
                        StatsCategoryDetailRoute(
                            categoryId = categoryId ?: StatsCategoryDetailRoute.UNCATEGORIZED_ID,
                            categoryName = name,
                            yearMonth = yearMonth,
                            type = type.name,
                        ),
                    )
                },
            )
        }
        composable<StatsCategoryDetailRoute> { entry ->
            StatsCategoryDetailScreen(
                route = entry.toRoute<StatsCategoryDetailRoute>(),
                onBack = { navController.popBackStack() },
                // The editor lives in the ledger graph; Back returns here and the list refreshes via Flow.
                onEditTransaction = { id ->
                    navController.navigate(TransactionEditorRoute(transactionId = id, initialDateMillis = null))
                },
            )
        }
    }
}
