package com.bodymist.openbudgetbook.feature.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import com.bodymist.openbudgetbook.ui.theme.OpenBudgetBookTheme
import java.time.LocalDate

/** 달력: 7-column month grid with daily totals, and the selected day's entries below. */
@Composable
fun LedgerCalendarTab(
    month: LedgerMonthData,
    monthStartDay: Int,
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    onEdit: (Long) -> Unit,
    onAddForSelectedDate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val grid = remember(month.yearMonth, monthStartDay) {
        CalendarMonthGrid.of(DateFormatters.parseYearMonth(month.yearMonth), monthStartDay = monthStartDay)
    }
    val dayItems = remember(month.sections, selectedDate) {
        month.sections.firstOrNull { it.date == selectedDate }
    }
    val today = LocalDate.now()

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "grid", contentType = "grid") {
            CalendarGrid(
                grid = grid,
                totals = month.totalsByDay,
                today = today,
                selectedDate = selectedDate,
                onSelectDate = onSelectDate,
            )
        }
        item(key = "selected-header", contentType = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        DateFormatters.formatMonthDay(selectedDate),
                        style = MaterialTheme.typography.titleSmall,
                        color = weekdayColor(selectedDate.dayOfWeek),
                    )
                    val total = dayItems?.total ?: DayTotal()
                    if (!total.isEmpty) {
                        val colors = OpenBudgetBookTheme.budgetColors
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (total.income > 0) {
                                Text("수입 " + CurrencyFormatter.format(total.income), style = MaterialTheme.typography.labelMedium, color = colors.income)
                            }
                            if (total.expense > 0) {
                                Text("지출 " + CurrencyFormatter.format(total.expense), style = MaterialTheme.typography.labelMedium, color = colors.expense)
                            }
                        }
                    }
                }
                FilledTonalButton(onClick = onAddForSelectedDate, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("이 날 추가")
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        val entries = dayItems?.items.orEmpty()
        if (entries.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                Text(
                    "이 날의 내역이 없어요",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                )
            }
        } else {
            items(entries, key = { it.transaction.id }, contentType = { "transaction" }) { detail ->
                TransactionRow(detail, onClick = { onEdit(detail.transaction.id) })
            }
        }
    }
}

@Composable
private fun CalendarGrid(
    grid: CalendarMonthGrid,
    totals: Map<LocalDate, DayTotal>,
    today: LocalDate,
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            grid.weekdays.forEach { dow ->
                Text(
                    DateFormatters.weekdayShort(dow),
                    style = MaterialTheme.typography.labelMedium,
                    color = weekdayColor(dow, MaterialTheme.colorScheme.onSurfaceVariant),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        grid.weeks.forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { cell ->
                    CalendarDayCell(
                        cell = cell,
                        total = if (cell.inCurrentMonth) totals[cell.date] else null,
                        isToday = cell.date == today,
                        isSelected = cell.date == selectedDate,
                        onClick = { onSelectDate(cell.date) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    cell: CalendarCell,
    total: DayTotal?,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenBudgetBookTheme.budgetColors
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier = modifier
            .height(64.dp)
            .padding(1.5.dp)
            .clip(shape)
            .then(
                if (isSelected) {
                    Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                        .border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick)
            .alpha(if (cell.inCurrentMonth) 1f else 0.35f)
            .padding(horizontal = 2.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .then(if (isToday) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                cell.date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                color = if (isToday) MaterialTheme.colorScheme.onPrimary else weekdayColor(cell.date.dayOfWeek),
            )
        }
        Spacer(Modifier.height(2.dp))
        if (total != null) {
            if (total.income > 0) CellAmount(total.income, colors.income)
            if (total.expense > 0) CellAmount(total.expense, colors.expense)
        }
    }
}

/** One line that shrinks (10sp → 7sp) instead of clipping on narrow cells. */
@Composable
private fun CellAmount(amount: Long, color: Color) {
    BasicText(
        text = CalendarMonthGrid.compactAmount(amount),
        style = TextStyle(color = color, fontSize = 10.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 10.sp, stepSize = 0.5.sp),
        modifier = Modifier.fillMaxWidth(),
    )
}
