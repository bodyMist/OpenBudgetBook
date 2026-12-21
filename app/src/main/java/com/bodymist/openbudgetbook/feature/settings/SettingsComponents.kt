package com.bodymist.openbudgetbook.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.bodymist.openbudgetbook.notification.NotificationAccessHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsPage(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "뒤로")
                    }
                },
                actions = actions,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
internal fun SettingsGroup(label: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(label, Modifier.padding(6.dp, 8.dp), color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            content = content,
        )
    }
}

@Composable
internal fun SettingRow(
    label: String,
    detail: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    checked: Boolean? = null,
    trailing: @Composable () -> Unit = { Icon(Icons.Rounded.ChevronRight, null) },
    onClick: () -> Unit,
) {
    val action = if (checked == null) Modifier.clickable(enabled = enabled, onClick = onClick)
        else Modifier.toggleable(checked, enabled, Role.Switch) { onClick() }
    Row(
        Modifier.fillMaxWidth().then(action)
            .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

@Composable
internal fun ToggleRow(label: String, checked: Boolean, enabled: Boolean = true,
                       detail: String? = null, onChange: (Boolean) -> Unit) {
    SettingRow(label, detail, enabled = enabled, checked = checked, trailing = {
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }) { onChange(!checked) }
}

@Composable
internal fun ConfirmDialog(title: String, message: String, action: String, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss, title = { Text(title) }, text = { Text(message) },
        confirmButton = { TextButton(onClick = confirm) { Text(action) } },
        dismissButton = { TextButton(onClick = dismiss) { Text("취소") } },
    )
}

@Composable
internal fun <T> ChoiceDialog(
    title: String, options: List<T>, selected: T, label: (T) -> String, dismiss: () -> Unit, select: (T) -> Unit,
) {
    AlertDialog(
        onDismissRequest = dismiss, title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected == option, role = Role.RadioButton) {
                            select(option)
                        }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected == option, onClick = null, modifier = Modifier.padding(end = 12.dp))
                        Text(label(option))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("닫기") } },
    )
}

@Composable
internal fun AmountField(value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = { if (it.isEmpty() || it.all(Char::isDigit) && it.toLongOrNull() != null) onValueChange(it) },
        label = { Text("금액") }, suffix = { Text("원") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
internal fun listenerAccess(): Boolean {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(NotificationAccessHelper.isListenerEnabled(context)) }
    LifecycleResumeEffect(context) {
        granted = NotificationAccessHelper.isListenerEnabled(context)
        onPauseOrDispose {}
    }
    return granted
}
