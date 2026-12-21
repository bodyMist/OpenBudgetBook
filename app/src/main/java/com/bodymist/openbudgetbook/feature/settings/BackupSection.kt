package com.bodymist.openbudgetbook.feature.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bodymist.openbudgetbook.data.backup.BackupImportResult
import com.bodymist.openbudgetbook.data.backup.BudgetBackupManager
import com.bodymist.openbudgetbook.ui.common.LocalAppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
            Text("파일은 암호화되지 않습니다. 안전한 위치에 보관해 주세요.",
                Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
        }
    }
}
