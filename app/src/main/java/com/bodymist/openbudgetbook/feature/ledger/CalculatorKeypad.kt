package com.bodymist.openbudgetbook.feature.ledger

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class KeyStyle { Digit, Operator, Function, Accent }

/**
 * Built-in calculator keypad for the amount field:
 * ```
 *  7   8   9   ÷
 *  4   5   6   ×
 *  1   2   3   -
 *  00  0   ⌫   +
 *  C   =   [  완료  ]
 * ```
 * Long-pressing ⌫ clears everything. Each press gives a light keyboard haptic.
 */
@Composable
fun CalculatorKeypad(
    onKey: (CalcKey) -> Unit,
    onDone: () -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            KeyRow {
                Digit(7, onKey); Digit(8, onKey); Digit(9, onKey)
                Key("÷", KeyStyle.Operator, accentColor, description = "나누기") { onKey(CalcKey.Operator(CalculatorEvaluator.DIVIDE)) }
            }
            KeyRow {
                Digit(4, onKey); Digit(5, onKey); Digit(6, onKey)
                Key("×", KeyStyle.Operator, accentColor, description = "곱하기") { onKey(CalcKey.Operator(CalculatorEvaluator.TIMES)) }
            }
            KeyRow {
                Digit(1, onKey); Digit(2, onKey); Digit(3, onKey)
                Key("−", KeyStyle.Operator, accentColor, description = "빼기") { onKey(CalcKey.Operator(CalculatorEvaluator.MINUS)) }
            }
            KeyRow {
                Key("00", KeyStyle.Digit, accentColor) { onKey(CalcKey.DoubleZero) }
                Digit(0, onKey)
                Key(
                    label = null,
                    style = KeyStyle.Function,
                    accentColor = accentColor,
                    description = "지우기",
                    onLongClick = { onKey(CalcKey.Clear) },
                    onClick = { onKey(CalcKey.Backspace) },
                )
                Key("+", KeyStyle.Operator, accentColor, description = "더하기") { onKey(CalcKey.Operator(CalculatorEvaluator.PLUS)) }
            }
            KeyRow {
                Key("C", KeyStyle.Function, accentColor, description = "모두 지우기") { onKey(CalcKey.Clear) }
                Key("=", KeyStyle.Operator, accentColor, description = "계산") { onKey(CalcKey.Equals) }
                Key("완료", KeyStyle.Accent, accentColor, weight = 2f, onClick = onDone)
            }
        }
    }
}

@Composable
private fun KeyRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

@Composable
private fun RowScope.Digit(n: Int, onKey: (CalcKey) -> Unit) {
    Key(n.toString(), KeyStyle.Digit, Color.Unspecified) { onKey(CalcKey.Digit(n)) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.Key(
    label: String?,
    style: KeyStyle,
    accentColor: Color,
    description: String? = null,
    weight: Float = 1f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (style) {
        KeyStyle.Digit -> scheme.surfaceContainerLowest to scheme.onSurface
        KeyStyle.Operator -> scheme.surfaceContainerHighest to accentColor
        KeyStyle.Function -> scheme.surfaceContainerHigh to scheme.onSurfaceVariant
        KeyStyle.Accent -> accentColor to Color.White
    }
    Box(
        modifier = Modifier
            .weight(weight)
            .height(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(container)
            .combinedClickable(
                role = Role.Button,
                onLongClick = onLongClick?.let { action ->
                    {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        action()
                    }
                },
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                },
            )
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (label == null) {
            Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = null, tint = content)
        } else {
            Text(
                label,
                color = content,
                fontSize = if (style == KeyStyle.Accent) 17.sp else 22.sp,
                fontWeight = if (style == KeyStyle.Digit) FontWeight.Medium else FontWeight.SemiBold,
            )
        }
    }
}
