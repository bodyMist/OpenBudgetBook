package com.bodymist.openbudgetbook.ui.theme

import androidx.compose.ui.graphics.Color
import com.bodymist.openbudgetbook.data.preferences.AppColorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorThemeTest {
    @Test fun everyThemeProvidesLightAndDarkSchemes() {
        assertEquals(5, AppColorTheme.entries.size)
        AppColorTheme.entries.forEach { theme ->
            listOf(false, true).forEach { dark ->
                val tokens = theme.tokens(dark)
                val scheme = tokens.toColorScheme(dark)
                val money = tokens.toBudgetColors()
                val name = "$theme dark=$dark"
                assertEquals(name, tokens.primary, scheme.primary)
                assertEquals(name, tokens.background, scheme.background)
                assertEquals(name, tokens.surfaceLow, scheme.surfaceContainerLow)
                assertEquals(name, tokens.onSurface, scheme.onSurface)
                assertEquals(name, tokens.outlineVariant, scheme.outlineVariant)
                listOf(scheme.primary, scheme.onPrimary, scheme.surface, scheme.onSurface,
                    money.income, money.expense, money.transfer,
                    money.incomeContainer, money.expenseContainer, money.transferContainer).forEach {
                    assertTrue(name, it != Color.Unspecified && it.alpha == 1f)
                }
                assertNotEquals(name, money.income, money.expense)
                assertNotEquals(name, scheme.primary, scheme.onPrimary)
                if (dark) assertEquals(name, Color.Black, scheme.background)
            }
            assertTrue(theme.displayName.isNotBlank() && theme.subtitle.isNotBlank())
        }
    }

    @Test fun defaultIsModernIndigo() {
        assertEquals(Color(0xFF4338CA), AppColorTheme.MODERN_INDIGO.tokens(dark = false).primary)
        assertEquals(Color(0xFF818CF8), AppColorTheme.MODERN_INDIGO.tokens(dark = true).primary)
    }
}
