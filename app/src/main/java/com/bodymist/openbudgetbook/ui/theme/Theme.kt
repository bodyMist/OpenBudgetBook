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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.bodymist.openbudgetbook.data.db.TransactionType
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

    /** Color for a signed balance: positive = income blue, negative = expense red. */
    fun forSignedAmount(amount: Long, zero: Color): Color = when {
        amount > 0 -> income
        amount < 0 -> expense
        else -> zero
    }
}

private val LightBudgetColors = BudgetColors(
    income = RoyalBlue,
    expense = CoralRed,
    transfer = Slate500,
    incomeContainer = Color(0xFFDBEAFE),
    expenseContainer = Color(0xFFFDE2E0),
    transferContainer = Color(0xFFE2E8F0),
    asset = RoyalBlue,
    liability = CoralRed,
)

private val DarkBudgetColors = BudgetColors(
    income = RoyalBlueLight,
    expense = CoralRedLight,
    transfer = Slate400,
    incomeContainer = Color(0xFF172554),
    expenseContainer = Color(0xFF3B1210),
    transferContainer = Color(0xFF1E293B),
    asset = RoyalBlueLight,
    liability = CoralRedLight,
)

private val LightColors: ColorScheme = lightColorScheme(
    primary = CoralRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFDE2E0),
    onPrimaryContainer = Color(0xFF5C1210),
    secondary = RoyalBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = Color(0xFF0B2A6B),
    tertiary = Slate500,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceContainerHigh,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = Color(0xFFB91C1C),
    onError = Color.White,
)

private val DarkColors: ColorScheme = darkColorScheme(
    primary = CoralRedLight,
    onPrimary = Color(0xFF3B0907),
    primaryContainer = CoralRedDark,
    onPrimaryContainer = Color.White,
    secondary = RoyalBlueLight,
    onSecondary = Color(0xFF0B2A6B),
    secondaryContainer = Color(0xFF1E3A8A),
    onSecondaryContainer = Color(0xFFDBEAFE),
    tertiary = Slate400,
    onTertiary = Color(0xFF0F172A),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainerHigh,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
)

val LocalBudgetColors = staticCompositionLocalOf { LightBudgetColors }

@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/**
 * App theme. Brand colors are used instead of dynamic color so income/expense meaning stays
 * consistent with Realbyte-style ledgers (red = expense, blue = income).
 */
@Composable
fun OpenBudgetBookTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalBudgetColors provides if (darkTheme) DarkBudgetColors else LightBudgetColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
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
