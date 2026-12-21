package com.bodymist.openbudgetbook.feature.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bodymist.openbudgetbook.data.db.MonthlyTotal
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import com.bodymist.openbudgetbook.ui.theme.OpenBudgetBookTheme

/**
 * 월별: the 12 months of the year chosen in the top bar (`< 2026년 >`).
 * Tapping a month opens it in 일일.
 */
@Composable
fun LedgerMonthlyTab(
    totals: List<MonthlyTotal>,
    activeYearMonth: String,
    monthStartDay: Int,
    onOpenMonth: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentYearMonth = DateFormatters.periodYearMonthOf(java.time.LocalDate.now(), monthStartDay)
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        items(totals, key = { it.yearMonth }) { total ->
            MonthRow(
                total = total,
                monthStartDay = monthStartDay,
                isActive = total.yearMonth == activeYearMonth,
                isCurrent = total.yearMonth == currentYearMonth,
                onClick = { onOpenMonth(total.yearMonth) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun MonthRow(
    total: MonthlyTotal,
    monthStartDay: Int,
    isActive: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val colors = OpenBudgetBookTheme.budgetColors
    val ym = DateFormatters.parseYearMonth(total.yearMonth)
    val end = ym.atDay(monthStartDay).plusMonths(1).minusDays(1)
    val empty = total.income == 0L && total.expense == 0L
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isActive) Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow) else Modifier)
            .clickable(onClickLabel = "${ym.monthValue}월 내역 보기", onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.widthIn(min = 64.dp)) {
            Text(
                "${ym.monthValue}월",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "${ym.monthValue}.$monthStartDay ~ ${end.monthValue}.${end.dayOfMonth}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (empty) {
            Text(
                "내역 없음",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        } else {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(CurrencyFormatter.format(total.income), style = MaterialTheme.typography.bodyMedium, color = colors.income, maxLines = 1)
                    Text(CurrencyFormatter.format(total.expense), style = MaterialTheme.typography.bodyMedium, color = colors.expense, maxLines = 1)
                }
                Text(
                    CurrencyFormatter.formatSigned(total.net),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.forSignedAmount(total.net, MaterialTheme.colorScheme.onSurface),
                    maxLines = 1,
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
