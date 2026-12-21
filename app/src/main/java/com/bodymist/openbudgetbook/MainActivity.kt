package com.bodymist.openbudgetbook

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bodymist.openbudgetbook.data.preferences.UserPreferences
import com.bodymist.openbudgetbook.feature.settings.security.AppLockGate
import com.bodymist.openbudgetbook.ui.common.LocalAppContainer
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
                .collectAsStateWithLifecycle(initialValue = UserPreferences())
            val darkTheme = preferences.themeMode.isDark()

            // Keep system bar icon contrast in sync with the in-app theme (not only the system one).
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                )
                onDispose {}
            }

            CompositionLocalProvider(LocalAppContainer provides container) {
                OpenBudgetBookTheme(darkTheme = darkTheme) {
                    // PIN / biometric lock guards app entry; content keeps its saved state while locked.
                    AppLockGate {
                        OpenBudgetBookAppRoot()
                    }
                }
            }
        }
    }
}
