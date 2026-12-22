package com.bodymist.openbudgetbook.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.bodymist.openbudgetbook.data.preferences.AppColorTheme

/** Raw design tokens of one palette in one brightness. [ColorScheme] and [BudgetColors] are derived from it. */
@Immutable
data class PaletteTokens(
    val background: Color,
    val surfaceLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val outlineVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val transfer: Color,
    val transferContainer: Color,
)

@Immutable
data class ThemePalette(val light: PaletteTokens, val dark: PaletteTokens)

private fun c(argb: Long) = Color(argb)

private val ModernIndigo = ThemePalette(
    light = PaletteTokens(
        background = c(0xFFFFFFFF), surfaceLow = c(0xFFF5F7FC), surfaceContainer = c(0xFFEEF1FA),
        surfaceContainerHigh = c(0xFFE5EAF6), surfaceContainerHighest = c(0xFFDCE2F0),
        onSurface = c(0xFF111827), onSurfaceVariant = c(0xFF4B5563),
        outline = c(0xFFCBD5E1), outlineVariant = c(0xFFDFE4F2),
        primary = c(0xFF4338CA), onPrimary = c(0xFFFFFFFF),
        primaryContainer = c(0xFFE0E7FF), onPrimaryContainer = c(0xFF312E81),
        secondary = c(0xFF0284C7),
        income = c(0xFF0284C7), incomeContainer = c(0xFFE0F2FE),
        expense = c(0xFFEA580C), expenseContainer = c(0xFFFFEDD5),
        transfer = c(0xFF64748B), transferContainer = c(0xFFE2E8F0),
    ),
    dark = PaletteTokens(
        background = c(0xFF000000), surfaceLow = c(0xFF0A0C14), surfaceContainer = c(0xFF131624),
        surfaceContainerHigh = c(0xFF1B2033), surfaceContainerHighest = c(0xFF252B42),
        onSurface = c(0xFFF3F4F6), onSurfaceVariant = c(0xFF9CA3AF),
        outline = c(0xFF374151), outlineVariant = c(0xFF22273D),
        primary = c(0xFF818CF8), onPrimary = c(0xFF1E1B4B),
        primaryContainer = c(0xFF312E81), onPrimaryContainer = c(0xFFE0E7FF),
        secondary = c(0xFF38BDF8),
        income = c(0xFF38BDF8), incomeContainer = c(0xFF0C4A6E),
        expense = c(0xFFFB923C), expenseContainer = c(0xFF431407),
        transfer = c(0xFF94A3B8), transferContainer = c(0xFF1E293B),
    ),
)

private val ForestEmerald = ThemePalette(
    light = PaletteTokens(
        background = c(0xFFFFFFFF), surfaceLow = c(0xFFF4F8F7), surfaceContainer = c(0xFFEAF2F0),
        surfaceContainerHigh = c(0xFFE0ECE9), surfaceContainerHighest = c(0xFFD4E4E0),
        onSurface = c(0xFF0F172A), onSurfaceVariant = c(0xFF475569),
        outline = c(0xFFCBD5E1), outlineVariant = c(0xFFDCE6E3),
        primary = c(0xFF0F766E), onPrimary = c(0xFFFFFFFF),
        primaryContainer = c(0xFFCCFBF1), onPrimaryContainer = c(0xFF115E59),
        secondary = c(0xFF059669),
        income = c(0xFF059669), incomeContainer = c(0xFFD1FAE5),
        expense = c(0xFFE11D48), expenseContainer = c(0xFFFFE4E6),
        transfer = c(0xFF64748B), transferContainer = c(0xFFE2E8F0),
    ),
    dark = PaletteTokens(
        background = c(0xFF000000), surfaceLow = c(0xFF0A100F), surfaceContainer = c(0xFF121C1A),
        surfaceContainerHigh = c(0xFF1A2725), surfaceContainerHighest = c(0xFF233431),
        onSurface = c(0xFFF1F5F9), onSurfaceVariant = c(0xFF94A3B8),
        outline = c(0xFF334155), outlineVariant = c(0xFF1E2D2A),
        primary = c(0xFF2DD4BF), onPrimary = c(0xFF042F2E),
        primaryContainer = c(0xFF115E59), onPrimaryContainer = c(0xFFCCFBF1),
        secondary = c(0xFF34D399),
        income = c(0xFF34D399), incomeContainer = c(0xFF064E3B),
        expense = c(0xFFFB7185), expenseContainer = c(0xFF4C0519),
        transfer = c(0xFF94A3B8), transferContainer = c(0xFF1E293B),
    ),
)

private val WarmCharcoal = ThemePalette(
    light = PaletteTokens(
        background = c(0xFFFAFAF9), surfaceLow = c(0xFFF5F5F4), surfaceContainer = c(0xFFECECE9),
        surfaceContainerHigh = c(0xFFE4E4E0), surfaceContainerHighest = c(0xFFD8D8D3),
        onSurface = c(0xFF18181B), onSurfaceVariant = c(0xFF52525B),
        outline = c(0xFFD4D4D8), outlineVariant = c(0xFFE4E4E7),
        primary = c(0xFF18181B), onPrimary = c(0xFFFFFFFF),
        primaryContainer = c(0xFFFEF3C7), onPrimaryContainer = c(0xFF92400E),
        secondary = c(0xFFD97706),
        income = c(0xFF15803D), incomeContainer = c(0xFFDCFCE7),
        expense = c(0xFFC2410C), expenseContainer = c(0xFFFFEDD5),
        transfer = c(0xFF71717A), transferContainer = c(0xFFE4E4E7),
    ),
    dark = PaletteTokens(
        background = c(0xFF000000), surfaceLow = c(0xFF0D0D0E), surfaceContainer = c(0xFF18181B),
        surfaceContainerHigh = c(0xFF222226), surfaceContainerHighest = c(0xFF2E2E33),
        onSurface = c(0xFFFAFAFA), onSurfaceVariant = c(0xFFA1A1AA),
        outline = c(0xFF3F3F46), outlineVariant = c(0xFF27272A),
        primary = c(0xFFF59E0B), onPrimary = c(0xFF18181B),
        primaryContainer = c(0xFF451A03), onPrimaryContainer = c(0xFFFEF3C7),
        secondary = c(0xFFFBBF24),
        income = c(0xFF4ADE80), incomeContainer = c(0xFF052E16),
        expense = c(0xFFFB923C), expenseContainer = c(0xFF431407),
        transfer = c(0xFFA1A1AA), transferContainer = c(0xFF27272A),
    ),
)

private val OceanTeal = ThemePalette(
    light = PaletteTokens(
        background = c(0xFFFFFFFF), surfaceLow = c(0xFFF2F8FC), surfaceContainer = c(0xFFE6F2FA),
        surfaceContainerHigh = c(0xFFDAEBF7), surfaceContainerHighest = c(0xFFCCE2F2),
        onSurface = c(0xFF0F172A), onSurfaceVariant = c(0xFF475569),
        outline = c(0xFFCBD5E1), outlineVariant = c(0xFFD6E7F5),
        primary = c(0xFF0369A1), onPrimary = c(0xFFFFFFFF),
        primaryContainer = c(0xFFE0F2FE), onPrimaryContainer = c(0xFF0C4A6E),
        secondary = c(0xFF0D9488),
        income = c(0xFF0D9488), incomeContainer = c(0xFFCCFBF1),
        expense = c(0xFFF97316), expenseContainer = c(0xFFFFEDD5),
        transfer = c(0xFF64748B), transferContainer = c(0xFFE2E8F0),
    ),
    dark = PaletteTokens(
        background = c(0xFF000000), surfaceLow = c(0xFF071017), surfaceContainer = c(0xFF0E1B26),
        surfaceContainerHigh = c(0xFF152635), surfaceContainerHighest = c(0xFF1D3346),
        onSurface = c(0xFFF0F9FF), onSurfaceVariant = c(0xFF94A3B8),
        outline = c(0xFF334155), outlineVariant = c(0xFF1A2E3F),
        primary = c(0xFF38BDF8), onPrimary = c(0xFF082F49),
        primaryContainer = c(0xFF0C4A6E), onPrimaryContainer = c(0xFFE0F2FE),
        secondary = c(0xFF2DD4BF),
        income = c(0xFF2DD4BF), incomeContainer = c(0xFF134E4A),
        expense = c(0xFFFB923C), expenseContainer = c(0xFF431407),
        transfer = c(0xFF94A3B8), transferContainer = c(0xFF1E293B),
    ),
)

private val PlumViolet = ThemePalette(
    light = PaletteTokens(
        background = c(0xFFFFFFFF), surfaceLow = c(0xFFFAF7FD), surfaceContainer = c(0xFFF3ECFA),
        surfaceContainerHigh = c(0xFFE9DFF5), surfaceContainerHighest = c(0xFFDFD2F0),
        onSurface = c(0xFF1F1630), onSurfaceVariant = c(0xFF5B4F70),
        outline = c(0xFFD5C9E6), outlineVariant = c(0xFFE8DEF5),
        primary = c(0xFF7C3AED), onPrimary = c(0xFFFFFFFF),
        primaryContainer = c(0xFFEDE9FE), onPrimaryContainer = c(0xFF4C1D95),
        secondary = c(0xFF10B981),
        income = c(0xFF10B981), incomeContainer = c(0xFFD1FAE5),
        expense = c(0xFFDB2777), expenseContainer = c(0xFFFCE7F3),
        transfer = c(0xFF71717A), transferContainer = c(0xFFE4E4E7),
    ),
    dark = PaletteTokens(
        background = c(0xFF000000), surfaceLow = c(0xFF0E0A14), surfaceContainer = c(0xFF191224),
        surfaceContainerHigh = c(0xFF241A33), surfaceContainerHighest = c(0xFF302344),
        onSurface = c(0xFFF5F3FF), onSurfaceVariant = c(0xFFA79BBF),
        outline = c(0xFF43355C), outlineVariant = c(0xFF2B2040),
        primary = c(0xFFC4B5FD), onPrimary = c(0xFF2E1065),
        primaryContainer = c(0xFF4C1D95), onPrimaryContainer = c(0xFFEDE9FE),
        secondary = c(0xFF34D399),
        income = c(0xFF34D399), incomeContainer = c(0xFF064E3B),
        expense = c(0xFFF472B6), expenseContainer = c(0xFF500724),
        transfer = c(0xFFA1A1AA), transferContainer = c(0xFF27272A),
    ),
)

val AppColorTheme.palette: ThemePalette
    get() = when (this) {
        AppColorTheme.MODERN_INDIGO -> ModernIndigo
        AppColorTheme.FOREST_EMERALD -> ForestEmerald
        AppColorTheme.WARM_CHARCOAL -> WarmCharcoal
        AppColorTheme.OCEAN_TEAL -> OceanTeal
        AppColorTheme.PLUM_VIOLET -> PlumViolet
    }

fun AppColorTheme.tokens(dark: Boolean): PaletteTokens = if (dark) palette.dark else palette.light

/** Korean name shown in Settings. */
val AppColorTheme.displayName: String
    get() = when (this) {
        AppColorTheme.MODERN_INDIGO -> "모던 인디고"
        AppColorTheme.FOREST_EMERALD -> "포레스트 에메랄드"
        AppColorTheme.WARM_CHARCOAL -> "웜 차콜"
        AppColorTheme.OCEAN_TEAL -> "오션 틸"
        AppColorTheme.PLUM_VIOLET -> "플럼 바이올렛"
    }

/** Short style description shown under the name in the theme picker. */
val AppColorTheme.subtitle: String
    get() = when (this) {
        AppColorTheme.MODERN_INDIGO -> "선명하고 차분한 기본 테마"
        AppColorTheme.FOREST_EMERALD -> "편안한 숲의 녹색 톤"
        AppColorTheme.WARM_CHARCOAL -> "따뜻한 무채색과 앰버 포인트"
        AppColorTheme.OCEAN_TEAL -> "시원한 바다의 블루 톤"
        AppColorTheme.PLUM_VIOLET -> "부드럽고 감각적인 보라 톤"
    }
