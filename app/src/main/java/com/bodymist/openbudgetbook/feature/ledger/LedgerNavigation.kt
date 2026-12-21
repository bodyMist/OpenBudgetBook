package com.bodymist.openbudgetbook.feature.ledger

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable

/** Nested graph of the tab. Add sub-destinations inside [ledgerGraph] without touching AppNavHost. */
@Serializable
data object LedgerGraphRoute

/** Tab home destination; the bottom bar is visible only on tab home destinations. */
@Serializable
data object LedgerRoute

/**
 * 내역 추가 / 수정. [transactionId] null creates a new entry dated [initialDateMillis]
 * (now when null).
 */
@Serializable
data class TransactionEditorRoute(
    val transactionId: Long? = null,
    val initialDateMillis: Long? = null,
)

/** 내역 검색. */
@Serializable
data object LedgerSearchRoute

fun NavGraphBuilder.ledgerGraph(navController: NavHostController) {
    navigation<LedgerGraphRoute>(startDestination = LedgerRoute) {
        composable<LedgerRoute> {
            LedgerScreen(
                onAddTransaction = { dateMillis ->
                    navController.navigate(TransactionEditorRoute(initialDateMillis = dateMillis))
                },
                onEditTransaction = { id -> navController.navigate(TransactionEditorRoute(transactionId = id)) },
                onOpenSearch = { navController.navigate(LedgerSearchRoute) { launchSingleTop = true } },
            )
        }
        composable<TransactionEditorRoute> { entry ->
            val route = entry.toRoute<TransactionEditorRoute>()
            TransactionEditorScreen(
                transactionId = route.transactionId,
                initialDateMillis = route.initialDateMillis,
                onClose = { navController.closeEditor(entry) },
            )
        }
        composable<LedgerSearchRoute> {
            LedgerSearchScreen(
                onBack = { navController.popBackStack() },
                onEditTransaction = { id -> navController.navigate(TransactionEditorRoute(transactionId = id)) },
            )
        }
    }
}

/** Back may already have closed this editor while a database write was finishing. */
internal fun NavHostController.closeEditor(entry: NavBackStackEntry) {
    if (currentBackStackEntry === entry) popBackStack()
}
