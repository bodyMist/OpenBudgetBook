package com.bodymist.openbudgetbook.feature.settings

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.withTransaction
import com.bodymist.openbudgetbook.data.db.CategoryType
import com.bodymist.openbudgetbook.data.db.NotificationStatus
import com.bodymist.openbudgetbook.data.db.PendingNotificationEntity
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.data.repository.MAX_TRANSACTION_AMOUNT
import com.bodymist.openbudgetbook.notification.KoreanPaymentNotificationParser
import com.bodymist.openbudgetbook.notification.NotificationAccessHelper
import com.bodymist.openbudgetbook.ui.common.CurrencyFormatter
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import com.bodymist.openbudgetbook.ui.common.LocalAppContainer
import com.bodymist.openbudgetbook.ui.theme.OpenBudgetBookTheme
import kotlinx.coroutines.launch

@Composable
fun NotificationInboxScreen(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val settings = container.settingsRepository
    val repo = container.budgetRepository
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val prefs by settings.preferences.collectAsStateWithLifecycle(initialValue = null)
    val current = prefs ?: return
    val pending by remember(repo) { repo.observePendingNotifications() }.collectAsStateWithLifecycle(emptyList())
    val granted = listenerAccess()
    var testing by remember { mutableStateOf(false) }
    var reviewing by remember { mutableStateOf<Long?>(null) }

    SettingsPage("결제 알림함", onBack) {
        if (!granted) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("알림 접근 권한이 필요합니다.", style = MaterialTheme.typography.titleMedium)
                    Text("카드·은행·간편결제 알림을 자동으로 가계부에 기록하려면 알림 접근 권한이 필요합니다. Android 설정에서 알림 읽기를 허용해 주세요.")
                    Text("결제·입출금 알림만 인식하며, 인식한 알림과 거래 내역은 기기 내부에만 저장됩니다. 외부 서버로 전송되지 않습니다.")
                    Button(onClick = {
                        try {
                            NotificationAccessHelper.openListenerSettings(context)
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, "기기 설정에서 알림 접근 권한을 허용해 주세요.", Toast.LENGTH_LONG).show()
                        }
                    }) { Text("권한 설정 열기") }
                }
            }
        }
        if (granted) item {
            Text("결제·입출금 알림은 기기 내부에서만 처리·저장하며 외부 서버로 전송하지 않습니다.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        item {
            SettingsGroup("자동 입력") {
                ToggleRow("알림 수신 활성화", current.notificationListenerEnabled) {
                    scope.launch { settings.setNotificationListenerEnabled(it) }
                }
                ToggleRow("자동 즉시 등록 (계좌 매칭 시)", current.autoRecordNotifications,
                    enabled = current.notificationListenerEnabled,
                    detail = "계좌를 찾으면 검토 없이 거래를 등록합니다.") {
                    scope.launch { settings.setAutoRecordNotifications(it) }
                }
            }
            OutlinedButton(onClick = { testing = true }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text("테스트 알림 파싱")
            }
        }
        item { Text("등록 대기 ${pending.size}건", style = MaterialTheme.typography.titleMedium) }
        if (pending.isEmpty()) item { Text("검토할 알림이 없습니다.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(pending, key = { it.id }) { item ->
            PendingCard(item, review = { reviewing = item.id }, ignore = {
                scope.launch {
                    container.database.withTransaction {
                        if (repo.getPendingNotification(item.id)?.status == NotificationStatus.PENDING) {
                            repo.ignorePendingNotification(item.id)
                        }
                    }
                }
            })
        }
    }
    if (testing) ParsingDialog { testing = false }
    pending.firstOrNull { it.id == reviewing }?.let { item ->
        key(item.id) { ReviewSheet(item) { reviewing = null } }
    }
}

@Composable
private fun PendingCard(item: PendingNotificationEntity, review: () -> Unit, ignore: () -> Unit) {
    val time = DateFormatters.toLocalDateTime(item.receivedAt)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(item.parsedMerchant ?: item.rawTitle, style = MaterialTheme.typography.titleMedium)
            Text(item.parsedAmount?.let { CurrencyFormatter.formatForType(it, item.parsedType) } ?: "금액 확인 필요",
                color = OpenBudgetBookTheme.budgetColors.forType(item.parsedType), style = MaterialTheme.typography.titleLarge)
            Text("${item.parsedCardHint ?: item.appName} · ${DateFormatters.formatMonthDay(time.toLocalDate())} ${DateFormatters.formatTime(time)}",
                style = MaterialTheme.typography.bodySmall)
            Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = ignore) { Text("무시") }
                Button(onClick = review) { Text("등록") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewSheet(item: PendingNotificationEntity, dismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val repo = container.budgetRepository
    val scope = rememberCoroutineScope()
    val type = if (item.parsedType == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
    val accounts by remember { repo.observeActiveAccounts() }.collectAsStateWithLifecycle(emptyList())
    val categories by remember { repo.observeActiveCategories(type) }.collectAsStateWithLifecycle(emptyList())
    var accountId by remember { mutableStateOf(item.matchedAccountId) }
    var categoryId by remember { mutableStateOf(item.matchedCategoryId) }
    var amount by remember { mutableStateOf(item.parsedAmount?.toString().orEmpty()) }
    var title by remember { mutableStateOf(item.parsedMerchant ?: item.rawTitle) }
    var pickAccount by remember { mutableStateOf(false) }
    var pickCategory by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val account = accounts.firstOrNull { it.id == accountId }
    val category = categories.firstOrNull { it.id == categoryId }
    val months = remember(item) {
        KoreanPaymentNotificationParser.parse(item.packageName, item.rawTitle, item.rawText)?.installmentMonths
    }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (type == CategoryType.EXPENSE) "지출 등록" else "수입 등록", style = MaterialTheme.typography.titleLarge)
            Text(item.rawText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AmountField(amount) { amount = it }
            OutlinedTextField(title, { title = it }, label = { Text("내용") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            if (months != null) Text("${months}개월 할부")
            SettingRow("자산", account?.name ?: if (accounts.isEmpty()) "자산 탭에서 계좌를 추가해 주세요." else "선택해 주세요.",
                enabled = accounts.isNotEmpty()) { pickAccount = true }
            SettingRow("카테고리", category?.name ?: "미분류") { pickCategory = true }
            if ((amount.toLongOrNull() ?: 0) > MAX_TRANSACTION_AMOUNT) {
                Text("금액은 15자리까지 입력할 수 있습니다.", color = MaterialTheme.colorScheme.error)
            }
            failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                enabled = !saving && account != null && (amount.toLongOrNull() ?: 0) in 1..MAX_TRANSACTION_AMOUNT,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val value = amount.toLong()
                    val content = title.trim()
                    saving = true
                    scope.launch {
                        try {
                            container.database.withTransaction {
                                val latest = repo.getPendingNotification(item.id) ?: return@withTransaction
                                if (latest.status != NotificationStatus.PENDING || latest.receivedAt != item.receivedAt) return@withTransaction
                                if (account == null || repo.getAccount(account.id)?.isArchived != false) return@withTransaction
                                // A null approval argument means "use the original match" in the repository.
                                val selected = category?.id?.takeIf { repo.getCategory(it)?.isArchived == false }
                                repo.updatePendingNotification(latest.copy(matchedCategoryId = selected))
                                repo.approvePendingNotification(item.id, accountId = account.id, amount = value,
                                    title = content, installmentMonths = months)
                            }
                            dismiss()
                        } catch (e: IllegalArgumentException) {
                            saving = false
                            failure = e.message
                        }
                    }
                },
            ) { Text("등록") }
        }
    }
    if (pickAccount) ChoiceDialog("자산", accounts, account, { it?.name.orEmpty() }, { pickAccount = false }) {
        accountId = it?.id
        pickAccount = false
    }
    if (pickCategory) ChoiceDialog("카테고리", listOf(null) + categories, category,
        { it?.name ?: "미분류" }, { pickCategory = false }) {
        categoryId = it?.id
        pickCategory = false
    }
}

@Composable
private fun ParsingDialog(dismiss: () -> Unit) {
    var sample by remember { mutableStateOf("") }
    val result = remember(sample) { KoreanPaymentNotificationParser.parse("", "", sample) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("테스트 알림 파싱") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("알림 내용을 붙여 넣어 보세요. 테스트 결과는 저장하지 않습니다.")
                OutlinedTextField(sample, { sample = it }, label = { Text("알림 내용") }, minLines = 3, maxLines = 6)
                if (result != null) {
                    Text("${result.merchant} · ${CurrencyFormatter.formatForType(result.amount, result.type)}")
                    Text(result.cardOrAccountHint ?: "카드 또는 계좌 정보 없음")
                    result.installmentMonths?.let { Text("${it}개월 할부") }
                } else if (sample.isNotBlank()) Text("거래로 인식할 수 없는 알림입니다.")
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("닫기") } },
    )
}
