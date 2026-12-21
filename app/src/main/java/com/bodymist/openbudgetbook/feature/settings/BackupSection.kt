package com.bodymist.openbudgetbook.feature.settings

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.bodymist.openbudgetbook.data.backup.BackupImportResult
import com.bodymist.openbudgetbook.data.backup.BudgetBackupManager
import com.bodymist.openbudgetbook.data.backup.ImportSizeException
import com.bodymist.openbudgetbook.data.backup.MoneyManagerImportPreview
import com.bodymist.openbudgetbook.data.backup.MoneyManagerImporter
import com.bodymist.openbudgetbook.data.backup.UnsupportedLegacyXlsException
import com.bodymist.openbudgetbook.ui.common.LocalAppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private enum class Operation { JSON, CSV, RESTORE }

// Register launchers for the lifetime of the destination, even when its list item is offscreen.
@Composable
internal fun backupSection(): @Composable () -> Unit {
    val context = LocalContext.current.applicationContext
    val container = LocalAppContainer.current
    var restoreUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<MoneyManagerImportPreview?>(null) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val importer = remember(container) { MoneyManagerImporter(container.database) }

    fun feedback(message: String) {
        if (scope.isActive) {
            scope.launch { snackbar.showSnackbar(message, duration = SnackbarDuration.Long) }
        } else {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    // Keep feedback visible even if the backup card has scrolled out of the lazy list.
    if (snackbar.currentSnackbarData != null) {
        Popup(alignment = Alignment.BottomCenter) {
            SnackbarHost(snackbar, Modifier.navigationBarsPadding().padding(12.dp))
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            try {
                preview = withContext(Dispatchers.IO) {
                    val resolver = context.contentResolver
                    val name = try {
                        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { if (it.moveToFirst()) it.getString(0) else null }
                    } catch (_: RuntimeException) {
                        // Some document providers only support opening the stream.
                        null
                    }
                    checkNotNull(resolver.openInputStream(uri)).use { importer.previewImport(it, name) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnsupportedLegacyXlsException) {
                feedback(e.message.orEmpty())
            } catch (e: ImportSizeException) {
                feedback(e.message.orEmpty())
            } catch (_: Exception) {
                feedback("파일을 읽지 못했습니다. 파일 형식과 날짜, 자산, 금액, 유형 열을 확인해 주세요.")
            } finally {
                busy = false
            }
        }
    }
    preview?.let { data ->
        ImportPreviewDialog(data, onDismiss = { preview = null }) { skip ->
            if (busy) return@ImportPreviewDialog
            preview = null
            busy = true
            container.applicationScope.launch(Dispatchers.IO) {
                val message = try {
                    val result = importer.executeImport(data, skip)
                    "가져오기 완료: ${result.insertedCount}건 등록 (중복 ${result.skippedDuplicateCount}건 건너뜀)"
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    "가져오기에 실패했습니다. 기존 데이터를 유지했습니다."
                }
                withContext(Dispatchers.Main) {
                    busy = false
                    feedback(message)
                }
            }
        }
    }

    fun run(operation: Operation, uri: Uri?) {
        if (uri == null || busy) return
        busy = true
        container.applicationScope.launch(Dispatchers.IO) {
            val resolver = context.contentResolver
            val manager = BudgetBackupManager(container.database)
            val message = try {
                if (operation == Operation.RESTORE) {
                    when (val result = checkNotNull(resolver.openInputStream(uri)).use { manager.importJson(it) }) {
                        BackupImportResult.InvalidBackup -> "올바른 백업 파일이 아닙니다. 기존 데이터를 유지했습니다."
                        is BackupImportResult.Success -> "거래 ${result.transactionCount}건을 복원했습니다."
                    }
                } else {
                    checkNotNull(resolver.openOutputStream(uri, "wt")).use {
                        if (operation == Operation.JSON) manager.exportJson(it) else manager.exportCsv(it)
                    }
                    "파일을 저장했습니다."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "파일 처리에 실패했습니다. 파일과 접근 권한을 확인해 주세요."
            }
            withContext(Dispatchers.Main) {
                busy = false
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { run(Operation.JSON, it) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { run(Operation.CSV, it) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreUri = it }
    restoreUri?.let { uri ->
        ConfirmDialog("가계부를 복원할까요?",
            "현재 자산, 카테고리, 거래, 예산이 백업 내용으로 교체되며 알림함은 비워집니다. 복원 후에는 되돌릴 수 없습니다.",
            "복원", { restoreUri = null }) {
            restoreUri = null
            run(Operation.RESTORE, uri)
        }
    }
    return {
        SettingsGroup("데이터 백업 / 내보내기") {
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            SettingRow("JSON 백업 저장", icon = Icons.Rounded.Download, enabled = !busy) {
                json.launch("오픈가계부-${LocalDate.now()}.json")
            }
            SettingRow("JSON 백업 복원", icon = Icons.Rounded.Restore, enabled = !busy) {
                restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
            }
            SettingRow("엑셀(CSV) 내보내기", icon = Icons.Rounded.TableChart, enabled = !busy) {
                csv.launch("오픈가계부-${LocalDate.now()}.csv")
            }
            SettingRow("편한가계부 데이터 가져오기", "엑셀(.xlsx) · CSV · TSV 파일 불러오기",
                Icons.Rounded.FileOpen, enabled = !busy) {
                picker.launch(arrayOf("*/*"))
            }
            Text("파일은 암호화되지 않습니다. 안전한 위치에 보관해 주세요.",
                Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ImportPreviewDialog(
    preview: MoneyManagerImportPreview,
    onDismiss: () -> Unit,
    onConfirm: (Boolean) -> Unit,
) {
    var skip by remember(preview) { mutableStateOf(true) }
    val selected = if (skip) preview.withoutDuplicates else preview
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("가져오기 미리보기") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${preview.sourceFormatLabel} · 가져올 내역 ${selected.totalParsedCount}건",
                    style = MaterialTheme.typography.titleMedium)
                Text("수입 ${selected.incomeCount}건 · 지출 ${selected.expenseCount}건 · 이체 ${selected.transferCount}건")
                Text("자동 생성할 자산 ${selected.newAccountNames.size}개" + sample(selected.newAccountNames))
                Text("자동 생성할 분류 ${selected.newCategoryPairs.size}개" +
                    sample(selected.newCategoryPairs.take(3).map { it.first }, selected.newCategoryPairs.size))
                ToggleRow("중복 내역 건너뛰기", skip, detail = "예상 중복 내역 ${preview.duplicateCount}건") { skip = it }
                if (preview.skippedTransferInCount > 0) {
                    Text("이체가 두 번 기록되지 않도록 이체 입금 ${preview.skippedTransferInCount}건을 제외했습니다.")
                }
                if (preview.skippedRowCount > 0) {
                    Text("날짜, 금액, 자산 또는 유형을 확인할 수 없는 ${preview.skippedRowCount}행을 건너뛰었습니다.")
                }
                if (preview.totalParsedCount == 0) Text("가져올 수 있는 거래가 없습니다.")
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(skip) }, enabled = selected.totalParsedCount > 0) {
                Text("가져오기")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

private fun sample(names: List<String>, total: Int = names.size): String {
    if (names.isEmpty()) return ""
    val examples = names.take(3).joinToString(", ") { if (it.length > 20) it.take(20) + "…" else it }
    return if (total > 3) " ($examples 외 ${total - 3}개)" else " ($examples)"
}
