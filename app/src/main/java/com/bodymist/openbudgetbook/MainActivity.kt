package com.bodymist.openbudgetbook

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bodymist.openbudgetbook.data.preferences.AppColorTheme
import com.bodymist.openbudgetbook.data.preferences.ThemeMode
import com.bodymist.openbudgetbook.data.repository.BudgetRepository
import com.bodymist.openbudgetbook.feature.settings.security.AppLockGate
import com.bodymist.openbudgetbook.ui.common.LocalAppContainer
import com.bodymist.openbudgetbook.ui.common.LocalPeriodRepository
import com.bodymist.openbudgetbook.ui.navigation.OpenBudgetBookAppRoot
import com.bodymist.openbudgetbook.ui.theme.OpenBudgetBookTheme
import com.bodymist.openbudgetbook.ui.theme.isDark

/**
 * Single activity. Extends [FragmentActivity] so [AppLockGate] can show `BiometricPrompt`.
 */
class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = appContainer

        setContent {
            val preferences by container.settingsRepository.preferences
                .collectAsStateWithLifecycle(initialValue = null)
            val initialized by produceState(false, container) {
                container.initialization.join()
                value = true
            }
            val darkTheme = (preferences?.themeMode ?: ThemeMode.SYSTEM).isDark()

            // Keep system bar icon contrast in sync with the in-app theme (not only the system one).
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                )
                onDispose {}
            }

            CompositionLocalProvider(LocalAppContainer provides container) {
                OpenBudgetBookTheme(
                    colorTheme = preferences?.colorTheme ?: AppColorTheme.MODERN_INDIGO,
                    darkTheme = darkTheme,
                ) {
                    // PIN / biometric lock guards app entry; content keeps its saved state while locked.
                    AppLockGate(preferences) {
                        if (initialized) {
                            val day = preferences?.monthStartDay ?: 1
                            val reports = remember(day) {
                                if (day == 1) container.budgetRepository
                                else BudgetRepository(container.database, monthStartDay = day)
                            }
                            CompositionLocalProvider(LocalPeriodRepository provides reports) {
                                OpenBudgetBookAppRoot()
                            }
                        }
                    }
                }
            }
        }
    }
}
