package com.bodymist.openbudgetbook.feature.assets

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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import com.bodymist.openbudgetbook.data.db.AccountEntity
import com.bodymist.openbudgetbook.data.db.AccountGroupEntity
import com.bodymist.openbudgetbook.data.db.TransactionDetail
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.data.repository.BudgetRepository
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import com.bodymist.openbudgetbook.ui.common.LocalPeriodRepository
import com.bodymist.openbudgetbook.ui.common.appViewModel
import com.bodymist.openbudgetbook.ui.theme.OpenBudgetBookTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** A row of the account ledger: the joined detail plus the account-relative amounts. */
data class AccountDetailLine(val detail: TransactionDetail, val signedAmount: Long, val balanceAfter: Long)

data class AccountDetailUiState(
    val account: AccountEntity? = null,
    val group: AccountGroupEntity? = null,
    val balance: Long = 0,
    /** Null shows every transaction (전체). */
    val yearMonth: String? = null,
    val lines: List<AccountDetailLine> = emptyList(),
    val inflow: Long = 0,
    val outflow: Long = 0,
    val loading: Boolean = true,
)

class AccountDetailViewModel(
    repository: BudgetRepository,
    private val accountId: Long,
) : ViewModel() {
    private val period = MutableStateFlow<String?>(repository.currentPeriod())
    /** Month shown when switching back from 전체. */
    private var lastMonth: String = repository.currentPeriod()

    val uiState: StateFlow<AccountDetailUiState> = combine(
        repository.observeAccountBalances(),
        repository.observeTransactionsByAccount(accountId),
        period,
    ) { balances, details, ym ->
        val item = balances.firstOrNull { it.account.id == accountId }
        val balance = item?.balance ?: 0L
        val ledger = AccountMath.ledgerLines(details.map { it.transaction }, accountId, balance)
        val all = details.zip(ledger) { d, l -> AccountDetailLine(d, l.signedAmount, l.balanceAfter) }
        val range = ym?.let(repository::periodRange)
        val shown = if (range == null) all else all.filter { it.detail.transaction.dateEpochMillis in range }
        AccountDetailUiState(
            account = item?.account,
            group = item?.group,
            balance = balance,
            yearMonth = ym,
            lines = shown,
            inflow = shown.sumOf { it.signedAmount.coerceAtLeast(0) },
            outflow = -shown.sumOf { it.signedAmount.coerceAtMost(0) },
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountDetailUiState())

    /** From 전체, the arrows resume at the last month shown. */
    fun previousMonth() = showMonth(DateFormatters.previousYearMonth(period.value ?: lastMonth))

    fun nextMonth() = showMonth(DateFormatters.nextYearMonth(period.value ?: lastMonth))

    fun toggleAll() {
        period.value = if (period.value == null) lastMonth else null
    }

    private fun showMonth(yearMonth: String) {
        lastMonth = yearMonth
        period.value = yearMonth
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountDetailScreen(
    accountId: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onEditTransaction: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reports = LocalPeriodRepository.current
    val viewModel = appViewModel(key = "accountDetail_${accountId}_${reports.monthStartDay}") {
        AccountDetailViewModel(reports, accountId)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val colors = OpenBudgetBookTheme.budgetColors

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(state.account?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "뒤로") }
                },
                actions = {
                    IconButton(onClick = onEdit, enabled = state.account != null) {
                        Icon(Icons.Rounded.Edit, contentDescription = "계좌 편집")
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
            val account = state.account
            if (account == null) {
                if (!state.loading) {
                    item(key = "missing") { CenteredHint("계좌를 찾을 수 없습니다.") }
                }
                return@LazyColumn
            }
            item(key = "header") { AccountHeaderCard(account, state.group, state.balance) }
            item(key = "period") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val ym = state.yearMonth
                    IconButton(onClick = viewModel::previousMonth) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "이전 달")
                    }
                    Text(
                        ym?.let(DateFormatters::formatYearMonth) ?: "전체 기간",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(onClick = viewModel::nextMonth) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "다음 달")
                    }
                    Spacer(Modifier.weight(1f))
                    FilterChip(
                        selected = ym == null,
                        onClick = viewModel::toggleAll,
                        label = { Text("전체") },
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
            }
            item(key = "flows") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    FlowCell("입금", "+" + CurrencyFormatter.format(state.inflow), colors.income, Modifier.weight(1f))
                    FlowCell("출금", "-" + CurrencyFormatter.format(state.outflow), colors.expense, Modifier.weight(1f))
                    FlowCell(
                        "증감",
                        CurrencyFormatter.formatSigned(state.inflow - state.outflow),
                        colors.forSignedAmount(state.inflow - state.outflow, MaterialTheme.colorScheme.onSurface),
                        Modifier.weight(1f),
                    )
                }
                HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            if (state.lines.isEmpty()) {
                item(key = "empty") { CenteredHint("내역이 없습니다.") }
            }
            items(state.lines, key = { "tx_${it.detail.transaction.id}" }) { line ->
                AccountLineRow(line, accountId, onClick = { onEditTransaction(line.detail.transaction.id) })
            }
        }
    }
}

@Composable
private fun AccountHeaderCard(account: AccountEntity, group: AccountGroupEntity?, balance: Long) {
    val colors = OpenBudgetBookTheme.budgetColors
    ElevatedCard(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(group?.name ?: AccountMath.UNGROUPED_TITLE, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (account.isCreditCard) SmallBadge("신용카드", colors.expense)
                if (account.isArchived) SmallBadge("숨김", MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("현재 잔액", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                CurrencyFormatter.format(balance),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.forSignedAmount(balance, MaterialTheme.colorScheme.onSurface),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("초기 잔액", CurrencyFormatter.format(account.initialBalance))
            if (account.isCreditCard) {
                InfoRow("결산일", account.billingDay?.let { "매월 ${it}일" } ?: "미설정")
                InfoRow("결제일", account.paymentDay?.let { "매월 ${it}일" } ?: "미설정")
                InfoRow("미결제 금액", CurrencyFormatter.format(AccountMath.unpaidAmount(balance)))
            }
            if (account.memo.isNotBlank()) InfoRow("메모", account.memo)
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.4f))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.6f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
private fun FlowCell(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AccountLineRow(line: AccountDetailLine, accountId: Long, onClick: () -> Unit) {
    val colors = OpenBudgetBookTheme.budgetColors
    val tx = line.detail.transaction
    val date = DateFormatters.toLocalDate(tx.dateEpochMillis)
    val title = tx.title.ifBlank {
        when (tx.type) {
            TransactionType.TRANSFER -> "이체"
            else -> line.detail.categoryName ?: "미분류"
        }
    }
    val subtitle = when (tx.type) {
        TransactionType.TRANSFER ->
            if (tx.accountId == accountId) "→ ${line.detail.toAccountName ?: "알 수 없는 계좌"}"
            else "← ${line.detail.accountName ?: "알 수 없는 계좌"}"
        else -> line.detail.categoryName ?: "미분류"
    }
    val amountColor = when {
        tx.type == TransactionType.TRANSFER -> colors.transfer
        line.signedAmount >= 0 -> colors.income
        else -> colors.expense
    }
    Column(Modifier.clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "${date.monthValue}.${date.dayOfMonth.toString().padStart(2, '0')}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(subtitle, tx.memo.takeIf { it.isNotBlank() }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    CurrencyFormatter.formatSigned(line.signedAmount),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = amountColor,
                    maxLines = 1,
                )
                Text(
                    "잔액 ${CurrencyFormatter.format(line.balanceAfter)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}

@Composable
internal fun CenteredHint(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
}
