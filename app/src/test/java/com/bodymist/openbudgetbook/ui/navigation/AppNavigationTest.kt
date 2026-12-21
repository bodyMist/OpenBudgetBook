package com.bodymist.openbudgetbook.ui.navigation

import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.createGraph
import androidx.navigation.toRoute
import com.bodymist.openbudgetbook.feature.assets.AccountDetailRoute
import com.bodymist.openbudgetbook.feature.ledger.LedgerGraphRoute
import com.bodymist.openbudgetbook.feature.ledger.TransactionEditorRoute
import com.bodymist.openbudgetbook.feature.ledger.closeEditor
import com.bodymist.openbudgetbook.feature.ledger.useSideKeypad
import com.bodymist.openbudgetbook.feature.stats.StatsCategoryDetailRoute
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class AppNavigationTest {
    @Test fun shortLandscapeKeepsCalculatorBesideForm() {
        assertFalse(useSideKeypad(384, 853))
        assertTrue(useSideKeypad(853, 384))
        assertTrue(useSideKeypad(800, 360))
        assertFalse(useSideKeypad(420, 420))
    }

    @Test fun editingFromDetailsPreservesCallerAndTab() {
        val nav = NavHostController(RuntimeEnvironment.getApplication())
        nav.navigatorProvider.addNavigator(ComposeNavigator())
        nav.graph = nav.createGraph(startDestination = LedgerGraphRoute) { appDestinations(nav) }
        val category = StatsCategoryDetailRoute(-1, "미분류", "2026-12", "EXPENSE")
        for ((tab, detail) in listOf(
            TopLevelDestination.STATS to category,
            TopLevelDestination.ASSETS to AccountDetailRoute(22),
        )) {
            nav.navigateToTopLevel(tab)
            nav.navigate(detail)
            val caller = nav.currentBackStackEntry
            if (detail == category) assertEquals(category, caller!!.toRoute<StatsCategoryDetailRoute>())
            val edit = TransactionEditorRoute(transactionId = 42)
            nav.navigate(edit)
            val editor = nav.currentBackStackEntry!!
            assertEquals(edit, editor.toRoute<TransactionEditorRoute>())
            assertSame(caller, nav.previousBackStackEntry)
            nav.closeEditor(editor)
            nav.closeEditor(editor)
            assertSame(caller, nav.currentBackStackEntry)
            assertTrue(nav.popBackStack())
            assertTrue(nav.currentDestination!!.hasRoute(tab.homeRoute))
        }
    }
}
