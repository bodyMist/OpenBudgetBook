package com.bodymist.openbudgetbook.feature.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.bodymist.openbudgetbook.data.db.TransactionDetail
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.data.repository.BudgetRepository
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import com.bodymist.openbudgetbook.ui.common.appViewModel
import com.bodymist.openbudgetbook.ui.theme.OpenBudgetBookTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Type filter of the search screen; null type = 전체. */
enum class SearchFilter(val label: String, val type: TransactionType?) {
    ALL("전체", null),
    EXPENSE("지출", TransactionType.EXPENSE),
    INCOME("수입", TransactionType.INCOME),
    TRANSFER("이체", TransactionType.TRANSFER),
}

data class SearchResults(
    /** Trimmed query the results belong to; blank before the user typed anything. */
    val query: String = "",
    val items: List<TransactionDetail> = emptyList(),
    val total: DayTotal = DayTotal(),
    val isSearching: Boolean = false,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class LedgerSearchViewModel(private val repository: BudgetRepository) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filter = MutableStateFlow(SearchFilter.ALL)
    val filter: StateFlow<SearchFilter> = _filter.asStateFlow()

    private val matches = _query
        .map { it.trim() }
        .distinctUntilChanged()
        .debounce { if (it.isEmpty()) 0L else DEBOUNCE_MILLIS }
        .flatMapLatest { q ->
            if (q.isEmpty()) flowOf(q to emptyList()) else repository.searchTransactions(q).map { q to it }
        }

    val results: StateFlow<SearchResults> = combine(matches, _filter, _query) { (q, list), filter, raw ->
        val filtered = filter.type?.let { t -> list.filter { it.transaction.type == t } } ?: list
        SearchResults(
            query = q,
            items = filtered,
            total = LedgerAggregator.totalOf(filtered),
            isSearching = raw.trim() != q,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchResults())

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setFilter(value: SearchFilter) {
        _filter.value = value
    }

    private companion object {
        const val DEBOUNCE_MILLIS = 250L
    }
}

/** 내역 검색: title / memo search with type filter chips and a totals bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerSearchScreen(
    onBack: () -> Unit,
    onEditTransaction: (Long) -> Unit,
) {
    val viewModel = appViewModel { LedgerSearchViewModel(it.budgetRepository) }
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        // Auto-focus only on first entry, not when coming back from the editor with results.
        if (viewModel.query.value.isEmpty()) focusRequester.requestFocus()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "뒤로")
                    }
                },
                title = {
                    TextField(
                        value = query,
                        onValueChange = viewModel::setQuery,
                        placeholder = { Text("내용, 메모로 검색") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = {
                                    viewModel.setQuery("")
                                    focusRequester.requestFocus()
                                }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "검색어 지우기")
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                        shape = RoundedCornerShape(28.dp),
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 12.dp)
                            .focusRequester(focusRequester),
                    )
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(SearchFilter.entries) { f ->
                    FilterChip(
                        selected = f == filter,
                        onClick = { viewModel.setFilter(f) },
                        label = { Text(f.label) },
                    )
                }
            }
            if (results.query.isNotEmpty()) {
                SearchSummaryBar(results)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            when {
                results.query.isEmpty() -> LedgerEmptyState(
                    icon = Icons.Rounded.Search,
                    title = "무엇을 찾으세요?",
                    description = "내용이나 메모에 들어간 단어로\n지난 내역을 찾아 드려요.",
                )
                results.items.isEmpty() && !results.isSearching -> LedgerEmptyState(
                    icon = Icons.Rounded.SearchOff,
                    title = "'${results.query}' 검색 결과가 없어요",
                    description = if (filter == SearchFilter.ALL) "다른 단어로 검색해 보세요." else "필터를 '전체'로 바꿔 보세요.",
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(results.items, key = { it.transaction.id }) { detail ->
                        TransactionRow(detail, onClick = { onEditTransaction(detail.transaction.id) }, showDate = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSummaryBar(results: SearchResults) {
    val colors = OpenBudgetBookTheme.budgetColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${results.items.size}건",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Text("수입 ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(CurrencyFormatter.format(results.total.income), style = MaterialTheme.typography.labelLarge, color = colors.income)
        Text("   지출 ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(CurrencyFormatter.format(results.total.expense), style = MaterialTheme.typography.labelLarge, color = colors.expense)
    }
}
