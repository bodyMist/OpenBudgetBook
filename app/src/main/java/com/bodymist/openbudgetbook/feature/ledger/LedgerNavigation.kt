package com.bodymist.openbudgetbook.feature.ledger

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import kotlinx.serialization.Serializable

/** Nested graph of the tab. Add sub-destinations inside [ledgerGraph] without touching AppNavHost. */
@Serializable
data object LedgerGraphRoute

/** Tab home destination; the bottom bar is visible only on tab home destinations. */
@Serializable
data object LedgerRoute

fun NavGraphBuilder.ledgerGraph(navController: NavHostController) {
    navigation<LedgerGraphRoute>(startDestination = LedgerRoute) {
        composable<LedgerRoute> {
            LedgerScreen()
        }
    }
}
