package com.bodymist.openbudgetbook.feature.assets

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import androidx.navigation.toRoute
import com.bodymist.openbudgetbook.feature.ledger.TransactionEditorRoute
import kotlinx.serialization.Serializable

/** Nested graph of the tab. Add sub-destinations inside [assetsGraph] without touching AppNavHost. */
@Serializable
data object AssetsGraphRoute

/** Tab home destination; the bottom bar is visible only on tab home destinations. */
@Serializable
data object AssetsRoute

/** Balance, card info and transactions of one account. */
@Serializable
data class AccountDetailRoute(val accountId: Long)

/** Creates an account when [accountId] is [NEW_ACCOUNT], otherwise edits it. */
@Serializable
data class AccountEditorRoute(val accountId: Long = NEW_ACCOUNT) {
    companion object {
        const val NEW_ACCOUNT = 0L
    }
}

fun NavGraphBuilder.assetsGraph(navController: NavHostController) {
    navigation<AssetsGraphRoute>(startDestination = AssetsRoute) {
        composable<AssetsRoute> {
            AssetsScreen(
                onOpenAccount = { navController.navigate(AccountDetailRoute(it)) },
                onAddAccount = { navController.navigate(AccountEditorRoute()) },
            )
        }
        composable<AccountDetailRoute> { entry ->
            val route = entry.toRoute<AccountDetailRoute>()
            AccountDetailScreen(
                accountId = route.accountId,
                onBack = { navController.popBackStack() },
                onEdit = { navController.navigate(AccountEditorRoute(route.accountId)) },
                // The editor lives in the ledger graph; Back returns here and the list refreshes via Flow.
                onEditTransaction = { id ->
                    navController.navigate(TransactionEditorRoute(transactionId = id, initialDateMillis = null))
                },
            )
        }
        composable<AccountEditorRoute> { entry ->
            val route = entry.toRoute<AccountEditorRoute>()
            AccountEditorScreen(
                accountId = route.accountId,
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
                // The detail screen of a deleted account has nothing to show: return to the list.
                onDeleted = { navController.popBackStack(AssetsRoute, inclusive = false) },
            )
        }
    }
}
