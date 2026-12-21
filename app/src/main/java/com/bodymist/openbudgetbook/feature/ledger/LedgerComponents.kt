package com.bodymist.openbudgetbook.feature.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bodymist.openbudgetbook.data.db.TransactionDetail
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.ui.common.CategoryIconMapper
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import com.bodymist.openbudgetbook.ui.theme.OpenBudgetBookTheme
import java.time.DayOfWeek
import java.time.LocalDate

/** Sunday red, Saturday blue, other days [default]. */
@Composable
fun weekdayColor(dayOfWeek: DayOfWeek, default: Color = MaterialTheme.colorScheme.onSurface): Color {
    val colors = OpenBudgetBookTheme.budgetColors
    return when (dayOfWeek) {
        DayOfWeek.SUNDAY -> colors.expense
        DayOfWeek.SATURDAY -> colors.income
        else -> default
    }
}

/** Round tinted badge with a category (or transfer) icon. */
@Composable
fun CategoryIconCircle(
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(size * 0.55f))
    }
}

/** Icon and tint for a transaction row. */
@Composable
fun TransactionDetail.iconAndColor(): Pair<ImageVector, Color> {
    val colors = OpenBudgetBookTheme.budgetColors
    return when {
        transaction.type == TransactionType.TRANSFER -> CategoryIconMapper.transferIcon to colors.transfer
        categoryColorHex != null -> CategoryIconMapper.iconFor(categoryIconKey) to Color(categoryColorHex.toInt())
        else -> CategoryIconMapper.fallback to MaterialTheme.colorScheme.onSurfaceVariant
    }
}

/** `이체`, the category name or `미분류`. */
val TransactionDetail.categoryLabel: String
    get() = when {
        transaction.type == TransactionType.TRANSFER -> "이체"
        else -> categoryName ?: "미분류"
    }

/** `현금` or `국민은행 → 카카오뱅크` for transfers. */
val TransactionDetail.accountLabel: String
    get() = if (transaction.type == TransactionType.TRANSFER) {
        "${accountName ?: "?"} → ${toAccountName ?: "?"}"
    } else {
        accountName ?: "삭제된 자산"
    }

/** Title, else memo, else the category label. */
val TransactionDetail.headline: String
    get() = transaction.title.ifBlank { transaction.memo.ifBlank { categoryLabel } }

@Composable
fun TransactionRow(
    detail: TransactionDetail,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDate: Boolean = false,
) {
    val tx = detail.transaction
    val (icon, tint) = detail.iconAndColor()
    val colors = OpenBudgetBookTheme.budgetColors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIconCircle(icon, tint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                detail.headline,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val prefix = buildString {
                    if (showDate) {
                        append(DateFormatters.formatMonthDay(DateFormatters.toLocalDate(tx.dateEpochMillis)))
                        append(" · ")
                    }
                    // Avoid repeating the category when it is already the headline.
                    if (detail.headline != detail.categoryLabel) {
                        append(detail.categoryLabel)
                        append(" · ")
                    }
                    append(detail.accountLabel)
                }
                Text(
                    prefix,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                tx.installmentMonths?.let { InstallmentBadge(it) }
            }
            if (tx.title.isNotBlank() && tx.memo.isNotBlank()) {
                Text(
                    tx.memo,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            CurrencyFormatter.format(tx.amount),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.forType(tx.type),
            maxLines = 1,
        )
    }
}

@Composable
fun InstallmentBadge(months: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            "${months}개월",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            maxLines = 1,
        )
    }
}

/** `21일 (월)` header with the day's income and expense. */
@Composable
fun DayHeader(date: LocalDate, total: DayTotal, modifier: Modifier = Modifier, isToday: Boolean = false) {
    val colors = OpenBudgetBookTheme.budgetColors
    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                buildAnnotatedString {
                    append("${date.dayOfMonth}일 ")
                    withStyle(SpanStyle(color = weekdayColor(date.dayOfWeek, MaterialTheme.colorScheme.onSurfaceVariant))) {
                        append("(${DateFormatters.weekdayShort(date.dayOfWeek)})")
                    }
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (isToday) {
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Text(
                        "오늘",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (total.income > 0) {
                Text(
                    CurrencyFormatter.format(total.income),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.income,
                    maxLines = 1,
                )
            }
            if (total.income > 0 && total.expense > 0) Spacer(Modifier.width(10.dp))
            if (total.expense > 0) {
                Text(
                    CurrencyFormatter.format(total.expense),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.expense,
                    maxLines = 1,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** 수입 / 지출 / 합계 strip under the sub tabs. */
@Composable
fun SummaryStrip(income: Long, expense: Long, modifier: Modifier = Modifier) {
    val colors = OpenBudgetBookTheme.budgetColors
    val net = income - expense
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        SummaryCell("수입", CurrencyFormatter.format(income), colors.income, Modifier.weight(1f))
        SummaryCell("지출", CurrencyFormatter.format(expense), colors.expense, Modifier.weight(1f))
        SummaryCell(
            "합계",
            CurrencyFormatter.formatSigned(net),
            colors.forSignedAmount(net, MaterialTheme.colorScheme.onSurface),
            Modifier.weight(1f),
        )
    }
}

@Composable
private fun SummaryCell(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.size(2.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun LedgerEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(44.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        )
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
