package com.bodymist.openbudgetbook.feature.assets

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.bodymist.openbudgetbook.data.repository.AccountBalance
import com.bodymist.openbudgetbook.data.repository.AssetSummary
import com.bodymist.openbudgetbook.data.repository.BudgetRepository
import com.bodymist.openbudgetbook.ui.common.CategoryIconMapper
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import com.bodymist.openbudgetbook.ui.common.appViewModel
import com.bodymist.openbudgetbook.ui.theme.OpenBudgetBookTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class AssetsUiState(
    val summary: AssetSummary = AssetSummary.EMPTY,
    val sections: List<AccountSection> = emptyList(),
    val showArchived: Boolean = false,
    val archivedCount: Int = 0,
    val loading: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AssetsViewModel(repository: BudgetRepository) : ViewModel() {
    private val showArchived = MutableStateFlow(false)

    val uiState: StateFlow<AssetsUiState> = combine(
        repository.observeAccountBalances(),
        showArchived.flatMapLatest { repository.observeAssetSummary(includeArchived = it) },
        showArchived,
    ) { balances, summary, archived ->
        AssetsUiState(
            summary = summary,
            sections = AccountMath.sections(balances, includeArchived = archived),
            showArchived = archived,
            archivedCount = balances.count { it.account.isArchived },
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AssetsUiState())

    fun toggleArchived() = showArchived.update { !it }
}

/** 자산 tab: 자산 / 부채 / 순자산 strip and accounts grouped by account group. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetsScreen(
    onOpenAccount: (Long) -> Unit,
    onAddAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = appViewModel { AssetsViewModel(it.budgetRepository) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("자산") },
                navigationIcon = {
                    IconToggleButton(checked = state.showArchived, onCheckedChange = { viewModel.toggleArchived() }) {
                        Icon(
                            if (state.showArchived) Icons.Rounded.Inventory2 else Icons.Outlined.Inventory2,
                            contentDescription = if (state.showArchived) "숨긴 계좌 감추기" else "숨긴 계좌 보기",
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onAddAccount) {
                        Icon(Icons.Rounded.Add, contentDescription = "계좌 추가")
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
            item(key = "summary") {
                NetWorthStrip(state.summary, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            if (state.showArchived && state.archivedCount > 0) {
                item(key = "archivedHint") {
                    Text(
                        "숨긴 계좌 ${state.archivedCount}개를 함께 표시하고 합계에 포함합니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
            }
            if (state.sections.isEmpty() && !state.loading) {
                item(key = "empty") {
                    Column(
                        Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "등록된 계좌가 없습니다.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = onAddAccount) { Text("계좌 추가") }
                    }
                }
            }
            state.sections.forEach { section ->
                item(key = "group_${section.group?.id ?: "none"}") {
                    GroupHeader(section)
                }
                items(section.accounts, key = { "account_${it.account.id}" }) { balance ->
                    AccountRow(balance, onClick = { onOpenAccount(balance.account.id) })
                }
            }
        }
    }
}

/** 편한가계부-style 3-column strip: 자산 | 부채 | 합계. */
@Composable
internal fun NetWorthStrip(summary: AssetSummary, modifier: Modifier = Modifier) {
    val colors = OpenBudgetBookTheme.budgetColors
    ElevatedCard(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            StripCell("자산", CurrencyFormatter.format(summary.totalAssets), colors.asset, Modifier.weight(1f))
            StripDivider()
            StripCell("부채", CurrencyFormatter.format(summary.totalLiabilities), colors.liability, Modifier.weight(1f))
            StripDivider()
            StripCell(
                "합계",
                CurrencyFormatter.format(summary.netWorth),
                MaterialTheme.colorScheme.onSurface,
                Modifier.weight(1f),
                bold = true,
            )
        }
    }
}

@Composable
private fun StripDivider() {
    Box(Modifier.width(1.dp).height(32.dp).background(MaterialTheme.colorScheme.outlineVariant))
}

@Composable
private fun StripCell(label: String, value: String, color: Color, modifier: Modifier = Modifier, bold: Boolean = false) {
    Column(modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(
            value,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun GroupHeader(section: AccountSection) {
    val colors = OpenBudgetBookTheme.budgetColors
    Column(Modifier.padding(top = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                section.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                CurrencyFormatter.format(section.subtotal),
                style = MaterialTheme.typography.titleSmall,
                color = colors.forSignedAmount(section.subtotal, MaterialTheme.colorScheme.onSurfaceVariant),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun AccountRow(item: AccountBalance, onClick: () -> Unit) {
    val colors = OpenBudgetBookTheme.budgetColors
    val account = item.account
    val dim = if (account.isArchived) 0.55f else 1f
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val icon = item.group?.type?.let(CategoryIconMapper::iconForAccountGroup) ?: CategoryIconMapper.fallback
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = dim), modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    account.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = dim),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (account.isCreditCard) SmallBadge("신용", colors.expense)
                if (account.isArchived) SmallBadge("숨김", MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val sub = buildList {
                if (account.isCreditCard) {
                    account.paymentDay?.let { add("결제일 ${it}일") }
                    val unpaid = AccountMath.unpaidAmount(item.balance)
                    if (unpaid > 0) add("미결제 ${CurrencyFormatter.format(unpaid)}")
                }
                account.memo.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() }?.let(::add)
            }
            if (sub.isNotEmpty()) {
                Text(
                    sub.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            CurrencyFormatter.format(item.balance),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.forSignedAmount(item.balance, MaterialTheme.colorScheme.onSurface).copy(alpha = dim),
            maxLines = 1,
        )
    }
}

@Composable
internal fun SmallBadge(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}
