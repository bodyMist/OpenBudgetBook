package com.bodymist.openbudgetbook.feature.settings

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bodymist.openbudgetbook.data.db.CategoryEntity
import com.bodymist.openbudgetbook.data.db.CategoryType
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.data.repository.BudgetProgress
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import com.bodymist.openbudgetbook.ui.common.LocalPeriodRepository
import kotlinx.coroutines.launch

private data class BudgetLine(val category: CategoryEntity?, val progress: BudgetProgress?, val spent: Long) {
    val label get() = category?.name ?: "전체 예산"
}

@Composable
fun BudgetManagerScreen(onBack: () -> Unit) {
    val repo = LocalPeriodRepository.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var month by rememberSaveable(repo.monthStartDay) { mutableStateOf(repo.currentPeriod()) }
    var copying by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<BudgetLine?>(null) }
    val categories by remember(repo) { repo.observeCategories() }.collectAsStateWithLifecycle(emptyList())
    val progress by key(month) {
        remember(repo) { repo.observeBudgetProgress(month) }.collectAsStateWithLifecycle(emptyList())
    }
    val totals by key(month) {
        remember(repo) { repo.observeCategoryTotals(month, TransactionType.EXPENSE) }.collectAsStateWithLifecycle(emptyList())
    }
    val budgets = progress.associateBy { it.budget.categoryId }
    val spent = totals.associate { it.categoryId to it.total }
    val lines = categories.filter { it.type == CategoryType.EXPENSE && (!it.isArchived || it.id in budgets) }
        .map { BudgetLine(it, budgets[it.id], spent[it.id] ?: 0L) }
    val previous = DateFormatters.previousYearMonth(month)
    SettingsPage("예산 관리", onBack) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = previous }) { Icon(Icons.Rounded.ChevronLeft, "이전 달") }
                Text(DateFormatters.formatYearMonth(month), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = { month = DateFormatters.nextYearMonth(month) }) {
                    Icon(Icons.Rounded.ChevronRight, "다음 달")
                }
            }
            OutlinedButton(onClick = { copying = true }, modifier = Modifier.fillMaxWidth()) { Text("전월 예산 복사") }
        }
        item {
            BudgetCard(BudgetLine(null, budgets[null], totals.sumOf { it.total })) { editing = it }
        }
        item { Text("카테고리별 예산", style = MaterialTheme.typography.titleMedium) }
        items(lines, key = { it.category!!.id }) { line -> BudgetCard(line) { editing = it } }
    }
    if (copying) ConfirmDialog("전월 예산 복사",
        "${DateFormatters.formatYearMonth(previous)} 예산을 복사합니다. 같은 항목의 기존 금액은 교체됩니다.",
        "복사", { copying = false }) {
        copying = false
        val target = month
        scope.launch { repo.copyBudgets(previous, target) }
    }
    editing?.let { line ->
        var amount by remember { mutableStateOf(line.progress?.budget?.amount?.toString().orEmpty()) }
        fun save(value: Long) {
            val target = month
            editing = null
            scope.launch {
                try {
                    repo.setBudget(target, line.category?.id, value)
                } catch (e: IllegalArgumentException) {
                    Toast.makeText(context, e.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
        AlertDialog(
            onDismissRequest = { editing = null }, title = { Text(line.label) },
            text = {
                Column {
                    AmountField(amount) { amount = it }
                    if (line.progress != null) TextButton(onClick = { save(0) }) { Text("예산 삭제") }
                }
            },
            confirmButton = {
                TextButton(enabled = (amount.toLongOrNull() ?: 0L) > 0, onClick = { save(amount.toLong()) }) { Text("저장") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("취소") } },
        )
    }
}

@Composable
private fun BudgetCard(line: BudgetLine, edit: (BudgetLine) -> Unit) {
    val progress = line.progress
    val overall = line.category == null
    Card(
        onClick = { edit(line) }, modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = if (overall) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                line.category?.let { CategoryBadge(it) }
                Text(line.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(progress?.let { CurrencyFormatter.format(it.budget.amount) } ?: "예산 설정")
            }
            if (progress != null) {
                val over = progress.remaining < 0
                LinearProgressIndicator(
                    progress = { progress.ratio.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(),
                    color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                )
                val remaining = if (over) "${CurrencyFormatter.format(-progress.remaining)} 초과"
                    else "${CurrencyFormatter.format(progress.remaining)} 남음"
                Text("${CurrencyFormatter.format(progress.spent)} 사용 · $remaining", style = MaterialTheme.typography.bodySmall)
            } else Text("${CurrencyFormatter.format(line.spent)} 사용", style = MaterialTheme.typography.bodySmall)
        }
    }
}
