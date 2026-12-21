package com.bodymist.openbudgetbook.feature.assets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.bodymist.openbudgetbook.data.db.AccountEntity
import com.bodymist.openbudgetbook.data.db.AccountGroupEntity
import com.bodymist.openbudgetbook.data.db.AccountGroupType
import com.bodymist.openbudgetbook.data.repository.BudgetRepository
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import com.bodymist.openbudgetbook.ui.common.appViewModel
import com.bodymist.openbudgetbook.ui.theme.OpenBudgetBookTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Editable fields of an account. */
data class AccountForm(
    val name: String = "",
    val groupId: Long? = null,
    val initialBalance: Long = 0,
    val memo: String = "",
    val isCreditCard: Boolean = false,
    val billingDay: Int? = null,
    val paymentDay: Int? = null,
    val linkedAccountId: Long? = null,
    val isArchived: Boolean = false,
)

private fun AccountEntity.toForm() = AccountForm(
    name = name,
    groupId = groupId,
    initialBalance = initialBalance,
    memo = memo,
    isCreditCard = isCreditCard,
    billingDay = billingDay,
    paymentDay = paymentDay,
    linkedAccountId = linkedAccountId,
    isArchived = isArchived,
)

data class AccountEditorUiState(
    val isNew: Boolean,
    val loaded: Boolean = false,
    val form: AccountForm = AccountForm(),
    val groups: List<AccountGroupEntity> = emptyList(),
    /** Accounts a card can be paid from: active, not a credit card, not this account. */
    val linkCandidates: List<AccountEntity> = emptyList(),
    val savedInitialBalance: Long = 0,
    val currentBalance: Long = 0,
    val linkedTransactionCount: Int = 0,
    val nameError: Boolean = false,
    val saving: Boolean = false,
) {
    val selectedGroup: AccountGroupEntity? get() = groups.firstOrNull { it.id == form.groupId }

    /** Credit and debit cards draw from a bank account. */
    val showsLinkedAccount: Boolean
        get() = form.isCreditCard || selectedGroup?.type == AccountGroupType.DEBIT_CARD
}

sealed interface AccountEditorEvent {
    data object Saved : AccountEditorEvent
    data object Deleted : AccountEditorEvent
    data class Failed(val message: String) : AccountEditorEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class AccountEditorViewModel(
    private val repository: BudgetRepository,
    private val accountId: Long,
) : ViewModel() {
    private val isNew = accountId == AccountEditorRoute.NEW_ACCOUNT
    private var original: AccountEntity? = null

    private val form = MutableStateFlow(AccountForm())
    private val flags = MutableStateFlow(EditorFlags())

    private data class EditorFlags(val loaded: Boolean = false, val nameError: Boolean = false, val saving: Boolean = false)

    private val _events = Channel<AccountEditorEvent>(Channel.BUFFERED)
    val events: Flow<AccountEditorEvent> = _events.receiveAsFlow()

    private val linkedCount: Flow<Int> =
        if (isNew) flowOf(0) else repository.observeTransactionsByAccount(accountId).map { it.size }

    val uiState: StateFlow<AccountEditorUiState> = combine(
        form,
        flags,
        repository.observeAccountGroups(),
        repository.observeAccountBalances(),
        linkedCount,
    ) { f, fl, groups, balances, count ->
        val mine = balances.firstOrNull { it.account.id == accountId }
        AccountEditorUiState(
            isNew = isNew,
            loaded = fl.loaded,
            form = f,
            groups = groups,
            linkCandidates = balances
                .map { it.account }
                .filter { it.id != accountId && !it.isCreditCard && (!it.isArchived || it.id == f.linkedAccountId) },
            savedInitialBalance = mine?.account?.initialBalance ?: 0,
            currentBalance = mine?.balance ?: 0,
            linkedTransactionCount = count,
            nameError = fl.nameError,
            saving = fl.saving,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountEditorUiState(isNew = isNew))

    init {
        viewModelScope.launch {
            if (isNew) {
                val firstGroup = repository.observeAccountGroups().first().firstOrNull()
                form.update { it.copy(groupId = it.groupId ?: firstGroup?.id, isCreditCard = AccountMath.defaultsToCreditCard(firstGroup?.type)) }
            } else {
                val account = repository.getAccount(accountId)
                if (account == null) {
                    _events.send(AccountEditorEvent.Deleted)
                    return@launch
                }
                original = account
                form.value = account.toForm()
            }
            flags.update { it.copy(loaded = true) }
        }
    }

    fun setName(value: String) {
        form.update { it.copy(name = value) }
        if (value.isNotBlank()) flags.update { it.copy(nameError = false) }
    }

    fun setGroup(group: AccountGroupEntity) = form.update {
        // New accounts follow the group's nature; existing ones keep the user's explicit choice.
        val card = if (isNew) AccountMath.defaultsToCreditCard(group.type) else it.isCreditCard
        it.copy(groupId = group.id, isCreditCard = card)
    }

    fun setInitialBalance(value: Long) = form.update { it.copy(initialBalance = value) }

    /** Fills the opening balance so that the account will show [desiredBalance] after saving. */
    fun adjustToCurrentBalance(desiredBalance: Long) {
        val s = uiState.value
        form.update {
            it.copy(initialBalance = AccountMath.adjustedInitialBalance(s.savedInitialBalance, s.currentBalance, desiredBalance))
        }
    }

    fun setMemo(value: String) = form.update { it.copy(memo = value) }

    fun setCreditCard(value: Boolean) = form.update { it.copy(isCreditCard = value) }

    fun setBillingDay(day: Int?) = form.update { it.copy(billingDay = day) }

    fun setPaymentDay(day: Int?) = form.update { it.copy(paymentDay = day) }

    fun setLinkedAccount(id: Long?) = form.update { it.copy(linkedAccountId = id) }

    fun setArchived(value: Boolean) = form.update { it.copy(isArchived = value) }

    fun save() {
        if (!flags.value.loaded || flags.value.saving) return
        val f = form.value
        if (f.name.isBlank()) {
            flags.update { it.copy(nameError = true) }
            return
        }
        val groupId = f.groupId ?: run {
            _events.trySend(AccountEditorEvent.Failed("계좌 그룹을 선택하세요."))
            return
        }
        flags.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val state = uiState.value
                val base = original ?: AccountEntity(
                    groupId = groupId,
                    name = f.name,
                    sortOrder = (repository.observeAccounts().first().maxOfOrNull { it.sortOrder } ?: -1) + 1,
                )
                repository.saveAccount(
                    base.copy(
                        groupId = groupId,
                        name = f.name.trim(),
                        initialBalance = f.initialBalance,
                        memo = f.memo.trim(),
                        isCreditCard = f.isCreditCard,
                        billingDay = if (f.isCreditCard) f.billingDay else null,
                        paymentDay = if (f.isCreditCard) f.paymentDay else null,
                        linkedAccountId = if (state.showsLinkedAccount) f.linkedAccountId else null,
                        isArchived = f.isArchived,
                    ),
                )
                _events.send(AccountEditorEvent.Saved)
            } catch (e: IllegalArgumentException) {
                flags.update { it.copy(saving = false) }
                _events.send(AccountEditorEvent.Failed(e.message ?: "저장하지 못했습니다."))
            }
        }
    }

    fun delete() {
        val account = original ?: return
        if (flags.value.saving) return
        flags.update { it.copy(saving = true) }
        viewModelScope.launch {
            repository.deleteAccount(account)
            _events.send(AccountEditorEvent.Deleted)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountEditorScreen(
    accountId: Long,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = appViewModel(key = "accountEditor_$accountId") { AccountEditorViewModel(it.budgetRepository, accountId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showAdjust by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                AccountEditorEvent.Saved -> onSaved()
                AccountEditorEvent.Deleted -> onDeleted()
                is AccountEditorEvent.Failed -> errorMessage = event.message
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) "계좌 추가" else "계좌 편집") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "뒤로") }
                },
                actions = {
                    TextButton(onClick = viewModel::save, enabled = state.loaded && !state.saving) { Text("저장") }
                },
            )
        },
    ) { padding ->
        val form = state.form
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedTextField(
                value = form.name,
                onValueChange = viewModel::setName,
                label = { Text("이름") },
                singleLine = true,
                isError = state.nameError,
                supportingText = if (state.nameError) ({ Text("이름을 입력하세요.") }) else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )

            SelectorField(
                label = "그룹",
                selectedText = state.selectedGroup?.name ?: "선택",
                options = state.groups.map { it to it.name },
                onSelect = viewModel::setGroup,
            )

            SignedAmountField(
                label = "초기 잔액",
                amount = form.initialBalance,
                onAmountChange = viewModel::setInitialBalance,
                supportingText = "카드 미결제 금액이나 대출처럼 갚을 돈은 − 로 입력합니다.",
            )

            if (!state.isNew) {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("현재 잔액", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                CurrencyFormatter.format(state.currentBalance),
                                style = MaterialTheme.typography.titleMedium,
                                color = OpenBudgetBookTheme.budgetColors.forSignedAmount(state.currentBalance, MaterialTheme.colorScheme.onSurface),
                            )
                        }
                        TextButton(onClick = { showAdjust = true }) { Text("현재 잔액으로 보정") }
                    }
                }
            }

            OutlinedTextField(
                value = form.memo,
                onValueChange = viewModel::setMemo,
                label = { Text("메모") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            SwitchRow(
                title = "신용카드",
                subtitle = "결산일·결제일을 관리하고 잔액을 미결제 금액으로 표시합니다.",
                checked = form.isCreditCard,
                onCheckedChange = viewModel::setCreditCard,
            )
            if (form.isCreditCard) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val days = listOf<Int?>(null) + (1..31).toList()
                    SelectorField(
                        label = "결산일",
                        selectedText = form.billingDay?.let { "${it}일" } ?: "미설정",
                        options = days.map { it to (it?.let { d -> "${d}일" } ?: "미설정") },
                        onSelect = viewModel::setBillingDay,
                        modifier = Modifier.weight(1f),
                    )
                    SelectorField(
                        label = "결제일",
                        selectedText = form.paymentDay?.let { "${it}일" } ?: "미설정",
                        options = days.map { it to (it?.let { d -> "${d}일" } ?: "미설정") },
                        onSelect = viewModel::setPaymentDay,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (state.showsLinkedAccount) {
                val linked = state.linkCandidates.firstOrNull { it.id == form.linkedAccountId }
                SelectorField(
                    label = "결제 계좌",
                    selectedText = linked?.name ?: "없음",
                    options = listOf<Pair<Long?, String>>(null to "없음") + state.linkCandidates.map { it.id to it.name },
                    onSelect = viewModel::setLinkedAccount,
                )
            }

            if (!state.isNew) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(
                    title = "숨기기 (보관)",
                    subtitle = "자산 목록과 합계에서 제외합니다. 거래 내역은 그대로 남습니다.",
                    checked = form.isArchived,
                    onCheckedChange = viewModel::setArchived,
                )
            }

            Button(
                onClick = viewModel::save,
                enabled = state.loaded && !state.saving,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("저장") }

            if (!state.isNew) {
                OutlinedButton(
                    onClick = { showDelete = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("계좌 삭제") }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showAdjust) {
        BalanceAdjustDialog(
            currentBalance = state.currentBalance,
            savedInitialBalance = state.savedInitialBalance,
            onDismiss = { showAdjust = false },
            onConfirm = {
                viewModel.adjustToCurrentBalance(it)
                showAdjust = false
            },
        )
    }
    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("계좌를 삭제할까요?") },
            text = {
                Text(
                    "'${state.form.name}' 계좌와 연결된 거래 ${state.linkedTransactionCount}건(이체 포함)이 함께 삭제되며 되돌릴 수 없습니다. " +
                        "내역을 남기려면 삭제 대신 '숨기기'를 사용하세요.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDelete = false
                        viewModel.delete()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("삭제") }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("취소") } },
        )
    }
    errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { errorMessage = null }) { Text("확인") } },
        )
    }
}

/** Asks for the real balance and previews the opening balance that produces it. */
@Composable
private fun BalanceAdjustDialog(
    currentBalance: Long,
    savedInitialBalance: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    var desired by rememberSaveable { mutableLongStateOf(currentBalance) }
    val newInitial = AccountMath.adjustedInitialBalance(savedInitialBalance, currentBalance, desired)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("현재 잔액으로 보정") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "실제 잔액을 입력하면 거래 내역은 그대로 두고 초기 잔액을 조정해 맞춥니다.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                SignedAmountField(label = "실제 잔액", amount = desired, onAmountChange = { desired = it })
                Text(
                    "초기 잔액 ${CurrencyFormatter.format(savedInitialBalance)} → ${CurrencyFormatter.format(newInitial)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(desired) }) { Text("적용") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/**
 * Money input with thousands separators and a +/− toggle (number pads often lack a minus key).
 * The cursor stays at the end, which suits amount entry.
 */
@Composable
internal fun SignedAmountField(
    label: String,
    amount: Long,
    onAmountChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
) {
    // Remembers a "−" chosen before any digit was typed.
    var negativeZero by remember { mutableStateOf(false) }
    val negative = amount < 0 || (amount == 0L && negativeZero)
    val magnitude = if (amount == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(amount)
    val text = if (magnitude == 0L) "" else CurrencyFormatter.formatNumber(magnitude)
    OutlinedTextField(
        value = TextFieldValue(text, TextRange(text.length)),
        onValueChange = { input ->
            val digits = input.text.filter(Char::isDigit).take(MAX_DIGITS)
            val value = digits.toLongOrNull() ?: 0L
            onAmountChange(if (negative) -value else value)
        },
        label = { Text(label) },
        placeholder = { Text("0") },
        singleLine = true,
        leadingIcon = {
            TextButton(onClick = {
                if (amount == 0L) negativeZero = !negativeZero else onAmountChange(-amount)
            }) {
                Text(
                    if (negative) "−" else "+",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (negative) OpenBudgetBookTheme.budgetColors.expense else OpenBudgetBookTheme.budgetColors.income,
                )
            }
        },
        suffix = { Text(CurrencyFormatter.UNIT) },
        supportingText = supportingText?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        modifier = modifier.fillMaxWidth(),
    )
}

private const val MAX_DIGITS = 15

/** Read-only field that opens a dropdown of [options] (value to label). */
@Composable
private fun <T> SelectorField(
    label: String,
    selectedText: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = selectedText,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
        )
        // Transparent overlay: a read-only text field would otherwise just take focus.
        Box(Modifier.matchParentSize().clickable(enabled = options.isNotEmpty()) { expanded = true })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
