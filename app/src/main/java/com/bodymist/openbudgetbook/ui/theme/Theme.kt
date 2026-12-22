package com.bodymist.openbudgetbook.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.data.preferences.AppColorTheme
import com.bodymist.openbudgetbook.data.preferences.ThemeMode

/** Semantic money colors that Material 3 roles do not cover. */
@Immutable
data class BudgetColors(
    val income: Color,
    val expense: Color,
    val transfer: Color,
    val incomeContainer: Color,
    val expenseContainer: Color,
    val transferContainer: Color,
    val asset: Color,
    val liability: Color,
) {
    fun forType(type: TransactionType): Color = when (type) {
        TransactionType.INCOME -> income
        TransactionType.EXPENSE -> expense
        TransactionType.TRANSFER -> transfer
    }

    /** Color for a signed balance: positive = income, negative = expense. */
    fun forSignedAmount(amount: Long, zero: Color): Color = when {
        amount > 0 -> income
        amount < 0 -> expense
        else -> zero
    }
}

internal fun PaletteTokens.toBudgetColors() = BudgetColors(
    income = income,
    expense = expense,
    transfer = transfer,
    incomeContainer = incomeContainer,
    expenseContainer = expenseContainer,
    transferContainer = transferContainer,
    asset = income,
    liability = expense,
)

internal fun PaletteTokens.toColorScheme(dark: Boolean): ColorScheme {
    val base = if (dark) {
        darkColorScheme(error = Color(0xFFF87171), onError = Color(0xFF450A0A))
    } else {
        lightColorScheme(error = Color(0xFFB91C1C), onError = Color.White)
    }
    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        inversePrimary = primaryContainer,
        secondary = secondary,
        onSecondary = background,
        secondaryContainer = incomeContainer,
        onSecondaryContainer = onSurface,
        tertiary = transfer,
        onTertiary = background,
        tertiaryContainer = transferContainer,
        onTertiaryContainer = onSurface,
        background = background,
        onBackground = onSurface,
        surface = background,
        onSurface = onSurface,
        surfaceVariant = surfaceContainerHigh,
        onSurfaceVariant = onSurfaceVariant,
        surfaceTint = primary,
        surfaceContainerLowest = background,
        surfaceContainerLow = surfaceLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        surfaceBright = if (dark) surfaceContainerHighest else background,
        surfaceDim = if (dark) background else surfaceContainerHighest,
        inverseSurface = onSurface,
        inverseOnSurface = background,
        outline = outline,
        outlineVariant = outlineVariant,
        scrim = Color.Black,
    )
}

val LocalBudgetColors = staticCompositionLocalOf { AppColorTheme.MODERN_INDIGO.tokens(dark = false).toBudgetColors() }

@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/**
 * Applies the selected [colorTheme] palette in light or AMOLED dark form, including the ledger money colors.
 */
@Composable
fun OpenBudgetBookTheme(
    colorTheme: AppColorTheme = AppColorTheme.MODERN_INDIGO,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val tokens = colorTheme.tokens(darkTheme)
    val colorScheme = remember(tokens, darkTheme) { tokens.toColorScheme(darkTheme) }
    val budgetColors = remember(tokens) { tokens.toBudgetColors() }
    CompositionLocalProvider(LocalBudgetColors provides budgetColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

/** Accessors mirroring `MaterialTheme.colorScheme`: `OpenBudgetBookTheme.budgetColors.expense`. */
object OpenBudgetBookTheme {
    val budgetColors: BudgetColors
        @Composable @ReadOnlyComposable get() = LocalBudgetColors.current
}
