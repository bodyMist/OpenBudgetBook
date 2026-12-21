package com.bodymist.openbudgetbook.feature.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.ui.common.CategoryIconMapper
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import com.bodymist.openbudgetbook.ui.common.appViewModel
import com.bodymist.openbudgetbook.ui.theme.OpenBudgetBookTheme
import kotlinx.coroutines.flow.collectLatest

private enum class EditorSheet { Account, ToAccount, Category, Date, Time }

private val TransactionType.label: String
    get() = when (this) {
        TransactionType.EXPENSE -> "지출"
        TransactionType.INCOME -> "수입"
        TransactionType.TRANSFER -> "이체"
    }

/** 내역 추가 / 수정 with the built-in calculator keypad. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorScreen(
    transactionId: Long?,
    initialDateMillis: Long?,
    onClose: () -> Unit,
) {
    val viewModel = appViewModel(key = "editor-$transactionId-$initialDateMillis") {
        TransactionEditorViewModel(it.budgetRepository, transactionId, initialDateMillis)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    var keypadVisible by rememberSaveable { mutableStateOf(transactionId == null) }
    var sheet by remember { mutableStateOf<EditorSheet?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            when (event) {
                EditorEvent.Saved, EditorEvent.Deleted, EditorEvent.NotFound -> onClose()
                EditorEvent.SavedAndContinue -> {
                    keypadVisible = true
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar("저장했어요. 다음 내역을 입력하세요.")
                }
                is EditorEvent.Message -> {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(event.text)
                }
            }
        }
    }

    BackHandler(enabled = keypadVisible) { keypadVisible = false }

    val colors = OpenBudgetBookTheme.budgetColors
    val typeColor = colors.forType(state.type)

    fun openKeypad() {
        focusManager.clearFocus()
        keyboard?.hide()
        keypadVisible = true
    }

    fun openSheet(target: EditorSheet) {
        focusManager.clearFocus()
        keypadVisible = false
        sheet = target
    }

    EditorScaffold(
        keypadVisible = keypadVisible,
        keypad = {
            CalculatorKeypad(
                onKey = viewModel::onKey,
                onDone = {
                    viewModel.commitExpression()
                    keypadVisible = false
                },
                accentColor = typeColor,
            )
        },
        topBar = {
            TopAppBar(
                title = { Text(if (state.isEditing) "내역 수정" else "내역 추가") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "뒤로")
                    }
                },
                actions = {
                    if (state.isEditing) {
                        IconButton(onClick = { confirmDelete = true }, enabled = state.isLoaded) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "삭제")
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        actions = {
            EditorActions(
                isEditing = state.isEditing,
                enabled = state.isLoaded && !state.isSaving,
                accentColor = typeColor,
                onSave = { viewModel.save() },
                onSaveAndContinue = { viewModel.save(continueEntry = true) },
            )
        },
    ) { padding ->
        if (!state.isLoaded) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@EditorScaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            TypeSelector(
                selected = state.type,
                onSelect = viewModel::setType,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )

            val date = state.dateTime.toLocalDate()
            EditorRow(label = "날짜") {
                Text(
                    DateFormatters.formatFullDate(date),
                    style = MaterialTheme.typography.bodyLarge,
                    color = weekdayColor(date.dayOfWeek),
                    modifier = Modifier.clickable(role = Role.Button) { openSheet(EditorSheet.Date) }.padding(vertical = 4.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    DateFormatters.formatTime(state.dateTime),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable(role = Role.Button) { openSheet(EditorSheet.Time) }.padding(vertical = 4.dp),
                )
            }

            val account = options.account(state.accountId)
            if (state.type == TransactionType.TRANSFER) {
                PickerRow("출금", account?.name, "출금 자산 선택") { openSheet(EditorSheet.Account) }
                PickerRow("입금", options.account(state.toAccountId)?.name, "입금 자산 선택") { openSheet(EditorSheet.ToAccount) }
            } else {
                PickerRow("자산", account?.name, "자산 선택") { openSheet(EditorSheet.Account) }
                val category = options.category(state.categoryId)
                EditorRow(label = "분류", onClick = { openSheet(EditorSheet.Category) }) {
                    if (category != null) {
                        val c = Color(category.colorHex.toInt())
                        CategoryIconCircle(CategoryIconMapper.iconFor(category.iconKey), c, size = 28.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(category.name, style = MaterialTheme.typography.bodyLarge)
                    } else {
                        Placeholder("분류 선택")
                    }
                }
            }

            AmountRow(
                expression = state.expression,
                evaluation = state.evaluation,
                color = typeColor,
                active = keypadVisible,
                onClick = { openKeypad() },
            )

            AnimatedVisibility(
                visible = viewModel.showsInstallment(state, options),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                InstallmentRow(selected = state.installmentMonths, onSelect = viewModel::setInstallment)
            }

            EditorTextField(
                label = "내용",
                value = state.title,
                onValueChange = viewModel::setTitle,
                placeholder = "어디에 썼나요? (예: 스타벅스)",
                imeAction = ImeAction.Next,
                onFocused = { keypadVisible = false },
            )
            EditorTextField(
                label = "메모",
                value = state.memo,
                onValueChange = viewModel::setMemo,
                placeholder = "메모를 남겨 보세요",
                imeAction = ImeAction.Done,
                singleLine = false,
                onFocused = { keypadVisible = false },
            )
        }
    }

    when (sheet) {
        EditorSheet.Account -> AccountPickerSheet(
            title = if (state.type == TransactionType.TRANSFER) "출금 자산" else "자산",
            groups = options.groups,
            accounts = options.selectableAccounts(state.accountId, state.toAccountId),
            selectedId = state.accountId,
            disabledId = if (state.type == TransactionType.TRANSFER) state.toAccountId else null,
            disabledReason = "입금 자산으로 선택됨",
            onSelect = { viewModel.setAccount(it.id) },
            onDismiss = { sheet = null },
        )
        EditorSheet.ToAccount -> AccountPickerSheet(
            title = "입금 자산",
            groups = options.groups,
            accounts = options.selectableAccounts(state.accountId, state.toAccountId),
            selectedId = state.toAccountId,
            disabledId = state.accountId,
            disabledReason = "출금 자산으로 선택됨",
            onSelect = { viewModel.setToAccount(it.id) },
            onDismiss = { sheet = null },
        )
        EditorSheet.Category -> CategoryPickerSheet(
            title = if (state.type == TransactionType.INCOME) "수입 분류" else "지출 분류",
            categories = options.selectableCategories(state.categoryType, state.categoryId),
            selectedId = state.categoryId,
            onSelect = viewModel::setCategory,
            onDismiss = { sheet = null },
        )
        EditorSheet.Date -> LedgerDatePickerDialog(
            initial = state.dateTime.toLocalDate(),
            onConfirm = viewModel::setDate,
            onDismiss = { sheet = null },
        )
        EditorSheet.Time -> LedgerTimePickerDialog(
            initial = state.dateTime.toLocalTime(),
            onConfirm = viewModel::setTime,
            onDismiss = { sheet = null },
        )
        null -> Unit
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("내역 삭제") },
            text = { Text("이 내역을 삭제할까요? 삭제한 내역은 되돌릴 수 없어요.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        viewModel.delete()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("삭제") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } },
        )
    }
}

// Five keypad rows need 310dp before system bars. Leave room for the toolbar and amount.
internal fun useSideKeypad(widthDp: Int, heightDp: Int) = widthDp >= 600 && heightDp < 560

@Composable
private fun EditorScaffold(
    keypadVisible: Boolean,
    keypad: @Composable () -> Unit,
    topBar: @Composable () -> Unit,
    snackbarHost: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = useSideKeypad(maxWidth.value.toInt(), maxHeight.value.toInt())
        Row(Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier.weight(1f),
                topBar = topBar,
                snackbarHost = snackbarHost,
                bottomBar = {
                    Box(Modifier.imePadding()) {
                        if (!side) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = keypadVisible,
                                enter = slideInVertically { it } + fadeIn(),
                                exit = slideOutVertically { it } + fadeOut(),
                            ) { keypad() }
                        }
                        if (!keypadVisible) actions()
                    }
                },
                content = content,
            )
            if (side && keypadVisible) {
                Box(Modifier.fillMaxWidth(0.44f).safeDrawingPadding().verticalScroll(rememberScrollState())) {
                    keypad()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TypeSelector(
    selected: TransactionType,
    onSelect: (TransactionType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenBudgetBookTheme.budgetColors
    val order = listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER)
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        order.forEachIndexed { index, type ->
            val (container, content) = when (type) {
                TransactionType.EXPENSE -> colors.expenseContainer to colors.expense
                TransactionType.INCOME -> colors.incomeContainer to colors.income
                TransactionType.TRANSFER -> colors.transferContainer to colors.transfer
            }
            SegmentedButton(
                selected = type == selected,
                onClick = { onSelect(type) },
                shape = SegmentedButtonDefaults.itemShape(index, order.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = container,
                    activeContentColor = content,
                    activeBorderColor = content,
                ),
                icon = {},
                label = { Text(type.label, fontWeight = if (type == selected) FontWeight.Bold else FontWeight.Normal) },
            )
        }
    }
}

/** Label on the left (fixed width), content on the right, divider below. */
@Composable
private fun EditorRow(
    label: String,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(horizontal = 20.dp)
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(56.dp),
            )
            content()
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun PickerRow(label: String, value: String?, placeholder: String, onClick: () -> Unit) {
    EditorRow(label = label, onClick = onClick) {
        if (value != null) {
            Text(value, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            Placeholder(placeholder)
        }
    }
}

@Composable
private fun Placeholder(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
}

@Composable
private fun AmountRow(
    expression: String,
    evaluation: CalcResult,
    color: Color,
    active: Boolean,
    onClick: () -> Unit,
) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(active, CalculatorEvaluator.hasOperation(expression)) {
        if (active) requester.bringIntoView()
    }
    Column(
        Modifier
            .bringIntoViewRequester(requester)
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "금액 입력", onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "금액",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(56.dp),
            )
            val shown = CalculatorEvaluator.formatExpression(expression)
            Text(
                if (shown.isEmpty()) "0원" else shown + if (CalculatorEvaluator.hasOperation(expression)) "" else "원",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                fontSize = if (shown.length > 16) 20.sp else 26.sp,
                color = if (shown.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else color,
                textAlign = TextAlign.End,
                maxLines = 2,
                modifier = Modifier.weight(1f),
            )
        }
        if (CalculatorEvaluator.hasOperation(expression)) {
            val preview = when (evaluation) {
                is CalcResult.Value -> "= " + CurrencyFormatter.format(evaluation.amount)
                CalcResult.DivisionByZero -> "0으로 나눌 수 없어요"
                CalcResult.Overflow -> "금액이 너무 커요"
                else -> ""
            }
            Text(
                preview,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(
            thickness = if (active) 2.dp else 1.dp,
            color = if (active) color else MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

@Composable
private fun InstallmentRow(selected: Int?, onSelect: (Int?) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text("할부", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            INSTALLMENT_OPTIONS.forEach { months ->
                FilterChip(
                    selected = selected == months,
                    onClick = { onSelect(months) },
                    label = { Text(months?.let { "${it}개월" } ?: "일시불") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                )
            }
        }
    }
}

@Composable
private fun EditorTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    imeAction: ImeAction,
    onFocused: () -> Unit,
    singleLine: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = 56.dp),
        )
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder) },
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else 4,
            keyboardOptions = KeyboardOptions(imeAction = imeAction),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
            ),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { if (it.isFocused) onFocused() },
        )
    }
}

@Composable
private fun EditorActions(
    isEditing: Boolean,
    enabled: Boolean,
    accentColor: Color,
    onSave: () -> Unit,
    onSaveAndContinue: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!isEditing) {
                OutlinedButton(
                    onClick = onSaveAndContinue,
                    enabled = enabled,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(52.dp),
                ) { Text("계속 입력") }
            }
            Button(
                onClick = onSave,
                enabled = enabled,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.White),
                modifier = Modifier.weight(if (isEditing) 1f else 1.6f).height(52.dp),
            ) { Text("저장", fontWeight = FontWeight.Bold) }
        }
    }
}
