package com.bodymist.openbudgetbook.feature.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.bodymist.openbudgetbook.data.db.TransactionDetail
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.data.repository.BudgetRepository
import com.bodymist.openbudgetbook.ui.common.CategoryIconMapper
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import com.bodymist.openbudgetbook.ui.common.appViewModel
import com.bodymist.openbudgetbook.ui.theme.OpenBudgetBookTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.ZoneId

/** Transactions of one day with the day's sum. */
data class DayGroup(val date: LocalDate, val items: List<TransactionDetail>, val total: Long)

/** Groups [details] by local date, newest day first, keeping the query order inside a day. */
fun groupByDate(details: List<TransactionDetail>, zone: ZoneId = ZoneId.systemDefault()): List<DayGroup> =
    details
        .groupBy { DateFormatters.toLocalDate(it.transaction.dateEpochMillis, zone) }
        .toSortedMap(compareByDescending { it })
        .map { (date, items) -> DayGroup(date, items, items.sumOf { it.transaction.amount }) }

data class CategoryDetailUiState(
    val name: String,
    val iconKey: String? = null,
    val colorHex: Long? = null,
    val yearMonth: String,
    val type: TransactionType,
    val days: List<DayGroup> = emptyList(),
    val total: Long = 0,
    val count: Int = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
class StatsCategoryDetailViewModel(
    private val repository: BudgetRepository,
    private val route: StatsCategoryDetailRoute,
) : ViewModel() {
    private val yearMonth = MutableStateFlow(route.yearMonth)
    private val type = route.transactionType
    private val isUncategorized = route.categoryId == StatsCategoryDetailRoute.UNCATEGORIZED_ID

    private val category = repository.observeCategories().map { list -> list.firstOrNull { it.id == route.categoryId } }

    private val transactions = yearMonth.flatMapLatest { ym ->
        if (isUncategorized) {
            repository.observeTransactionsByYearMonth(ym).map { list ->
                list.filter { it.transaction.categoryId == null && it.transaction.type == type }
            }
        } else {
            repository.observeTransactionsByCategory(route.categoryId, ym).map { list ->
                list.filter { it.transaction.type == type }
            }
        }
    }

    val uiState: StateFlow<CategoryDetailUiState> = combine(yearMonth, category, transactions) { ym, cat, list ->
        CategoryDetailUiState(
            name = cat?.name ?: route.categoryName,
            iconKey = cat?.iconKey,
            colorHex = cat?.colorHex,
            yearMonth = ym,
            type = type,
            days = groupByDate(list),
            total = list.sumOf { it.transaction.amount },
            count = list.size,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        CategoryDetailUiState(name = route.categoryName, yearMonth = route.yearMonth, type = type),
    )

    fun previousMonth() = yearMonth.update(DateFormatters::previousYearMonth)

    fun nextMonth() = yearMonth.update(DateFormatters::nextYearMonth)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsCategoryDetailScreen(
    route: StatsCategoryDetailRoute,
    onBack: () -> Unit,
    onEditTransaction: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = appViewModel(key = "statsCategory_${route.categoryId}_${route.type}") {
        StatsCategoryDetailViewModel(it.budgetRepository, route)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val accent = categoryColor(state.colorHex)
    val typeColor = OpenBudgetBookTheme.budgetColors.forType(state.type)

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(state.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "뒤로")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item(key = "header") {
                ElevatedCard(Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CategoryIconBadge(CategoryIconMapper.iconFor(state.iconKey), accent, size = 44.dp)
                            Column(Modifier.weight(1f)) {
                                Text(state.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${if (state.type == TransactionType.INCOME) "수입" else "지출"} · ${state.count}건",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MonthNavigator(
                                label = DateFormatters.formatYearMonth(state.yearMonth),
                                onPrevious = viewModel::previousMonth,
                                onNext = viewModel::nextMonth,
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                CurrencyFormatter.format(state.total),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = typeColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            if (state.days.isEmpty()) {
                item(key = "empty") { EmptyHint("이 달의 내역이 없습니다.") }
            }
            state.days.forEach { day ->
                item(key = "day_${day.date}") {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            DateFormatters.formatMonthDay(day.date),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            CurrencyFormatter.format(day.total),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
                items(day.items, key = { "tx_${it.transaction.id}" }) { detail ->
                    CategoryTransactionRow(detail, typeColor, onClick = { onEditTransaction(detail.transaction.id) })
                }
            }
        }
    }
}

@Composable
private fun CategoryTransactionRow(
    detail: TransactionDetail,
    amountColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val tx = detail.transaction
    val time = DateFormatters.formatTime(DateFormatters.toLocalDateTime(tx.dateEpochMillis))
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                tx.title.ifBlank { detail.categoryName ?: UNCATEGORIZED_NAME },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                listOfNotNull(time, detail.accountName, tx.memo.takeIf { it.isNotBlank() }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            CurrencyFormatter.formatForType(tx.amount, tx.type),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = amountColor,
            maxLines = 1,
        )
    }
}
