package com.bodymist.openbudgetbook.feature.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bodymist.openbudgetbook.data.db.AccountEntity
import com.bodymist.openbudgetbook.data.db.AccountGroupEntity
import com.bodymist.openbudgetbook.data.db.CategoryEntity
import com.bodymist.openbudgetbook.data.db.CategoryType
import com.bodymist.openbudgetbook.data.db.TransactionEntity
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.data.repository.BudgetRepository
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** 일시불 plus the usual card installment plans. */
val INSTALLMENT_OPTIONS: List<Int?> = listOf(null, 2, 3, 6, 10, 12)

data class TransactionEditorState(
    val transactionId: Long?,
    val isLoaded: Boolean,
    val type: TransactionType = TransactionType.EXPENSE,
    val dateTime: LocalDateTime,
    val accountId: Long? = null,
    val toAccountId: Long? = null,
    val categoryId: Long? = null,
    /** Raw calculator expression, e.g. `12000+3500`. */
    val expression: String = "",
    val title: String = "",
    val memo: String = "",
    val installmentMonths: Int? = null,
    val isSaving: Boolean = false,
) {
    val isEditing: Boolean get() = transactionId != null
    val categoryType: CategoryType get() = if (type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
    val evaluation: CalcResult get() = CalculatorEvaluator.evaluate(expression)
}

/** Accounts, groups and categories offered by the pickers. */
data class EditorOptions(
    val groups: List<AccountGroupEntity> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
) {
    fun account(id: Long?): AccountEntity? = id?.let { i -> accounts.firstOrNull { it.id == i } }
    fun category(id: Long?): CategoryEntity? = id?.let { i -> categories.firstOrNull { it.id == i } }

    /** Active accounts plus [keepIds] (an archived account the entry already uses). */
    fun selectableAccounts(vararg keepIds: Long?): List<AccountEntity> =
        accounts.filter { !it.isArchived || it.id in keepIds }

    fun selectableCategories(type: CategoryType, keepId: Long?): List<CategoryEntity> =
        categories.filter { it.type == type && (!it.isArchived || it.id == keepId) }
}

sealed interface EditorEvent {
    data object Saved : EditorEvent
    data object SavedAndContinue : EditorEvent
    data object Deleted : EditorEvent
    data object NotFound : EditorEvent
    data class Message(val text: String) : EditorEvent
}

class TransactionEditorViewModel(
    private val repository: BudgetRepository,
    private val transactionId: Long?,
    initialDateMillis: Long?,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {

    private var original: TransactionEntity? = null

    private val _state = MutableStateFlow(
        TransactionEditorState(
            transactionId = transactionId,
            isLoaded = transactionId == null,
            dateTime = initialDateMillis?.let { DateFormatters.toLocalDateTime(it, zone()) }
                ?: LocalDateTime.now(zone()).withSecond(0).withNano(0),
        ),
    )
    val state: StateFlow<TransactionEditorState> = _state.asStateFlow()

    val options: StateFlow<EditorOptions> = combine(
        repository.observeAccountGroups(),
        repository.observeAccounts(),
        repository.observeCategories(),
        ::EditorOptions,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EditorOptions())

    private val _events = Channel<EditorEvent>(Channel.BUFFERED)
    val events: Flow<EditorEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            if (transactionId != null) {
                val tx = repository.getTransaction(transactionId)
                if (tx == null) {
                    _events.send(EditorEvent.NotFound)
                    return@launch
                }
                original = tx
                _state.update {
                    it.copy(
                        isLoaded = true,
                        type = tx.type,
                        dateTime = DateFormatters.toLocalDateTime(tx.dateEpochMillis, zone()),
                        accountId = tx.accountId,
                        toAccountId = tx.toAccountId,
                        categoryId = tx.categoryId,
                        expression = CalculatorInput.fromAmount(tx.amount),
                        title = tx.title,
                        memo = tx.memo,
                        installmentMonths = tx.installmentMonths,
                    )
                }
            } else {
                // Preselect the first active account for quick entry.
                val first = repository.observeActiveAccounts().first().firstOrNull()
                _state.update { if (it.accountId == null) it.copy(accountId = first?.id) else it }
            }
        }
    }

    fun setType(type: TransactionType) = _state.update { s ->
        if (s.type == type) return@update s
        val opts = options.value
        val keepCategory = opts.category(s.categoryId)?.type == (if (type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE)
        s.copy(
            type = type,
            categoryId = if (type != TransactionType.TRANSFER && keepCategory) s.categoryId else null,
            toAccountId = if (type == TransactionType.TRANSFER) s.toAccountId?.takeIf { it != s.accountId } else null,
            installmentMonths = if (type == TransactionType.EXPENSE) s.installmentMonths else null,
        )
    }

    fun setDate(date: LocalDate) = _state.update { it.copy(dateTime = date.atTime(it.dateTime.toLocalTime())) }

    fun setTime(time: LocalTime) = _state.update { it.copy(dateTime = it.dateTime.toLocalDate().atTime(time)) }

    fun setAccount(id: Long) = _state.update { s ->
        val isCard = options.value.account(id)?.isCreditCard == true
        s.copy(
            accountId = id,
            toAccountId = s.toAccountId?.takeIf { it != id },
            installmentMonths = if (isCard) s.installmentMonths else null,
        )
    }

    fun setToAccount(id: Long) = _state.update { s ->
        s.copy(toAccountId = id, accountId = s.accountId?.takeIf { it != id })
    }

    fun setCategory(id: Long?) = _state.update { it.copy(categoryId = id) }

    fun onKey(key: CalcKey) = _state.update { it.copy(expression = CalculatorInput.reduce(it.expression, key)) }

    /** Collapses the expression into its result (keypad 완료). */
    fun commitExpression() = onKey(CalcKey.Equals)

    fun setTitle(value: String) = _state.update { it.copy(title = value) }

    fun setMemo(value: String) = _state.update { it.copy(memo = value) }

    fun setInstallment(months: Int?) = _state.update { it.copy(installmentMonths = months) }

    /** True when the selected account is a credit card and the entry is an expense. */
    fun showsInstallment(state: TransactionEditorState, options: EditorOptions): Boolean =
        state.type == TransactionType.EXPENSE && options.account(state.accountId)?.isCreditCard == true

    fun save(continueEntry: Boolean = false) {
        val s = _state.value
        if (s.isSaving || !s.isLoaded) return
        val error = validate(s)
        if (error != null) {
            viewModelScope.launch { _events.send(EditorEvent.Message(error)) }
            return
        }
        val amount = (s.evaluation as CalcResult.Value).amount
        val opts = options.value
        val base = original ?: TransactionEntity(type = s.type, amount = amount, dateEpochMillis = 0, yearMonth = "", accountId = 0)
        val entity = base.copy(
            type = s.type,
            amount = amount,
            dateEpochMillis = DateFormatters.toEpochMillis(s.dateTime, zone()),
            categoryId = if (s.type == TransactionType.TRANSFER) null else s.categoryId,
            accountId = s.accountId!!,
            toAccountId = if (s.type == TransactionType.TRANSFER) s.toAccountId else null,
            title = s.title.trim(),
            memo = s.memo.trim(),
            installmentMonths = if (showsInstallment(s, opts)) s.installmentMonths else null,
        )
        _state.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = runCatching { repository.saveTransaction(entity) }
            result.onSuccess {
                if (continueEntry && !s.isEditing) {
                    _state.update {
                        it.copy(isSaving = false, expression = "", title = "", memo = "", installmentMonths = null)
                    }
                    _events.send(EditorEvent.SavedAndContinue)
                } else {
                    _events.send(EditorEvent.Saved)
                }
            }.onFailure { e ->
                _state.update { it.copy(isSaving = false) }
                _events.send(EditorEvent.Message("저장하지 못했어요: ${e.message ?: "알 수 없는 오류"}"))
            }
        }
    }

    fun delete() {
        val id = transactionId ?: return
        if (_state.value.isSaving) return
        _state.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            runCatching { repository.deleteTransaction(id) }
                .onSuccess { _events.send(EditorEvent.Deleted) }
                .onFailure {
                    _state.update { it.copy(isSaving = false) }
                    _events.send(EditorEvent.Message("삭제하지 못했어요"))
                }
        }
    }

    private fun validate(s: TransactionEditorState): String? {
        when (val r = s.evaluation) {
            is CalcResult.Value -> if (r.amount <= 0) return "금액은 0원보다 커야 해요"
            CalcResult.Empty -> return "금액을 입력해 주세요"
            CalcResult.DivisionByZero -> return "0으로 나눌 수 없어요"
            CalcResult.Overflow -> return "금액이 너무 커요"
            CalcResult.Invalid -> return "계산식을 확인해 주세요"
        }
        if (s.accountId == null) {
            return if (s.type == TransactionType.TRANSFER) "출금 자산을 선택해 주세요" else "자산을 선택해 주세요"
        }
        if (s.type == TransactionType.TRANSFER) {
            if (s.toAccountId == null) return "입금 자산을 선택해 주세요"
            if (s.toAccountId == s.accountId) return "출금 자산과 입금 자산이 같아요"
        }
        return null
    }
}
