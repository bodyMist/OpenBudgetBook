package com.bodymist.openbudgetbook.feature.settings

import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bodymist.openbudgetbook.data.preferences.LedgerSubTab
import com.bodymist.openbudgetbook.data.preferences.ThemeMode
import com.bodymist.openbudgetbook.feature.settings.security.AUTHENTICATORS
import com.bodymist.openbudgetbook.feature.settings.security.PinField
import com.bodymist.openbudgetbook.feature.settings.security.PinHasher
import com.bodymist.openbudgetbook.ui.common.LocalAppContainer
import com.bodymist.openbudgetbook.ui.theme.displayName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val themes = mapOf(ThemeMode.SYSTEM to "시스템", ThemeMode.LIGHT to "라이트", ThemeMode.DARK to "다크")
private val tabs = mapOf(
    LedgerSubTab.DAILY to "일일", LedgerSubTab.CALENDAR to "달력",
    LedgerSubTab.MONTHLY to "월별", LedgerSubTab.SUMMARY to "합계",
)
private enum class Dialog { THEME, COLOR_THEME, TAB, DAY, SET_PIN, DISABLE_LOCK }

@Composable
fun SettingsScreen(onInbox: () -> Unit, onCategories: () -> Unit, onBudgets: () -> Unit) {
    val container = LocalAppContainer.current
    val settings = container.settingsRepository
    val prefs by settings.preferences.collectAsStateWithLifecycle(initialValue = null)
    val current = prefs ?: return
    val pending by remember(container) { container.budgetRepository.observePendingNotificationCount() }
        .collectAsStateWithLifecycle(initialValue = 0)
    val granted = listenerAccess()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    val dismiss = { dialog = null }
    val backup = backupSection()
    SettingsPage("더보기") {
        item {
            SettingsGroup("결제 알림 자동 입력") {
                val status = when {
                    !granted -> "알림 접근 권한이 필요합니다."
                    current.notificationListenerEnabled -> "알림을 수신하고 있습니다."
                    else -> "접근 허용됨 · 수신 꺼짐"
                }
                SettingRow("알림함", status, Icons.Rounded.Notifications, trailing = {
                    if (pending > 0) Badge { Text(pending.toString()) }
                    else Icon(Icons.Rounded.ChevronRight, null)
                }, onClick = onInbox)
            }
        }
        item {
            SettingsGroup("가계부 관리") {
                SettingRow("카테고리 관리", icon = Icons.Rounded.Category, onClick = onCategories)
                SettingRow("예산 관리", icon = Icons.Rounded.Savings, onClick = onBudgets)
            }
        }
        item {
            SettingsGroup("화면 및 일반 설정") {
                SettingRow(
                    "색상 테마", current.colorTheme.displayName, Icons.Rounded.Palette,
                    trailing = { ThemeSwatches(current.colorTheme) },
                ) { dialog = Dialog.COLOR_THEME }
                SettingRow("화면 모드", themes[current.themeMode], Icons.Rounded.DarkMode) { dialog = Dialog.THEME }
                SettingRow("가계부 첫 화면", tabs[current.defaultLedgerTab], Icons.Rounded.CalendarMonth) { dialog = Dialog.TAB }
                SettingRow("월 시작일", "매월 ${current.monthStartDay}일", Icons.Rounded.Today) { dialog = Dialog.DAY }
            }
        }
        item {
            SettingsGroup("보안") {
                ToggleRow("앱 잠금", current.lockEnabled) {
                    dialog = if (it) Dialog.SET_PIN else Dialog.DISABLE_LOCK
                }
                if (current.lockEnabled) SettingRow("PIN 변경") { dialog = Dialog.SET_PIN }
                ToggleRow("생체 인증", current.biometricEnabled, current.lockEnabled,
                    if (current.lockEnabled) "지문 또는 얼굴로 잠금을 해제합니다." else "먼저 PIN을 설정해 주세요.") { enabled ->
                    if (enabled && BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) != BiometricManager.BIOMETRIC_SUCCESS) {
                        Toast.makeText(context, "기기에서 생체 인증을 사용할 수 없습니다.", Toast.LENGTH_SHORT).show()
                    } else scope.launch { settings.setBiometricEnabled(enabled) }
                }
            }
        }
        item { backup() }
        item {
            SettingsGroup("앱 정보") {
                Column(Modifier.padding(16.dp)) {
                    Text("오픈가계부 v1.0", style = MaterialTheme.typography.titleMedium)
                    Text("광고 없음 · 100% 로컬 저장", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    when (dialog) {
        Dialog.COLOR_THEME -> ColorThemeDialog(current.colorTheme, dismiss) {
            scope.launch { settings.setColorTheme(it) }
        }
        Dialog.THEME -> ChoiceDialog("화면 모드", ThemeMode.entries, current.themeMode, themes::getValue, dismiss) {
            scope.launch { settings.setThemeMode(it) }
            dismiss()
        }
        Dialog.TAB -> ChoiceDialog("가계부 첫 화면", LedgerSubTab.entries, current.defaultLedgerTab, tabs::getValue, dismiss) {
            scope.launch { settings.setDefaultLedgerTab(it) }
            dismiss()
        }
        Dialog.DAY -> ChoiceDialog("월 시작일", (1..28).toList(), current.monthStartDay, { "${it}일" }, dismiss) {
            scope.launch { settings.setMonthStartDay(it) }
            dismiss()
        }
        Dialog.SET_PIN, Dialog.DISABLE_LOCK -> PinDialog(
            current.pinHash.takeIf { current.lockEnabled }, dialog == Dialog.DISABLE_LOCK, dismiss,
        ) { hash ->
            if (hash == null) settings.clearLock() else settings.enableLock(hash)
        }
        null -> Unit
    }
}

@Composable
private fun PinDialog(oldHash: String?, disable: Boolean, dismiss: () -> Unit, save: suspend (String?) -> Unit) {
    var old by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) dismiss() },
        title = { Text(if (disable) "앱 잠금 끄기" else if (oldHash == null) "PIN 설정" else "PIN 변경") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (oldHash != null) PinField("현재 PIN", old) { old = it; invalid = false }
                if (invalid) Text("현재 PIN이 일치하지 않습니다.", color = MaterialTheme.colorScheme.error)
                if (!disable) {
                    PinField("새 PIN (숫자 4~8자리)", pin) { pin = it }
                    PinField("새 PIN 확인", confirm) { confirm = it }
                    if (confirm.isNotEmpty() && pin != confirm) Text("새 PIN이 일치하지 않습니다.")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && (oldHash == null || old.length >= 4) && (disable || pin.length >= 4 && pin == confirm),
                onClick = {
                    busy = true
                    val input = old
                    val newPin = pin
                    scope.launch {
                        invalid = oldHash != null && !withContext(Dispatchers.Default) { PinHasher.verify(input, oldHash) }
                        if (!invalid) {
                            save(if (disable) null else withContext(Dispatchers.Default) { PinHasher.create(newPin) })
                            dismiss()
                        }
                        busy = false
                    }
                },
            ) { Text(if (disable) "끄기" else "저장") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = dismiss) { Text("취소") } },
    )
}
