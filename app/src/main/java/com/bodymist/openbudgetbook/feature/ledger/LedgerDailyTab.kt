package com.bodymist.openbudgetbook.feature.ledger

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import java.time.LocalDate

/** 일일: the month's entries grouped by day, newest day first. */
@Composable
fun LedgerDailyTab(
    month: LedgerMonthData,
    onEdit: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        month.isLoading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        month.sections.isEmpty() -> LedgerEmptyState(
            icon = Icons.AutoMirrored.Rounded.ReceiptLong,
            title = "${DateFormatters.formatMonth(month.yearMonth)}에는 아직 내역이 없어요",
            description = "오른쪽 아래 + 버튼을 눌러\n첫 수입이나 지출을 기록해 보세요.",
            modifier = modifier,
        )
        else -> {
            val listState = rememberLazyListState()
            // Start at the top when another month is shown, but keep the position when coming
            // back from the editor (the composable re-enters composition then).
            var shownMonth by rememberSaveable { mutableStateOf(month.yearMonth) }
            LaunchedEffect(month.yearMonth) {
                if (shownMonth != month.yearMonth) {
                    shownMonth = month.yearMonth
                    listState.scrollToItem(0)
                }
            }
            val today = LocalDate.now()
            LazyColumn(
                state = listState,
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                month.sections.forEach { section ->
                    item(key = "day-${section.date}", contentType = "header") {
                        DayHeader(section.date, section.total, isToday = section.date == today)
                    }
                    items(
                        items = section.items,
                        key = { it.transaction.id },
                        contentType = { "transaction" },
                    ) { detail ->
                        TransactionRow(detail, onClick = { onEdit(detail.transaction.id) })
                    }
                }
            }
        }
    }
}
