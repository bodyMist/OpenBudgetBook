package com.bodymist.openbudgetbook.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bodymist.openbudgetbook.data.preferences.AppColorTheme
import com.bodymist.openbudgetbook.ui.theme.displayName
import com.bodymist.openbudgetbook.ui.theme.subtitle
import com.bodymist.openbudgetbook.ui.theme.tokens

/** Brand, income and expense dots of [theme], in the brightness currently on screen. */
@Composable
internal fun ThemeSwatches(theme: AppColorTheme, dotSize: Dp = 14.dp) {
    val tokens = theme.tokens(MaterialTheme.colorScheme.background.isDark())
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(tokens.primary, tokens.income, tokens.expense).forEach { color ->
            Spacer(
                Modifier.size(dotSize).clip(CircleShape).background(color)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
        }
    }
}

/** Selecting a row applies the palette at once; the dialog stays open so themes can be compared. */
@Composable
internal fun ColorThemeDialog(selected: AppColorTheme, dismiss: () -> Unit, select: (AppColorTheme) -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("색상 테마") },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                AppColorTheme.entries.forEach { theme ->
                    val isSelected = theme == selected
                    Row(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                            .selectable(isSelected, role = Role.RadioButton) { select(theme) }
                            .heightIn(min = 60.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(isSelected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(theme.displayName, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                theme.subtitle, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        ThemeSwatches(theme, dotSize = 16.dp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("닫기") } },
    )
}

private fun Color.isDark(): Boolean = (red * 0.299f + green * 0.587f + blue * 0.114f) < 0.5f
