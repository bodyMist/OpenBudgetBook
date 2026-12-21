package com.bodymist.openbudgetbook.feature.settings.security

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bodymist.openbudgetbook.ui.common.LocalAppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val AUTHENTICATORS = BiometricManager.Authenticators.BIOMETRIC_WEAK

@Composable
fun AppLockGate(content: @Composable () -> Unit) {
    val settings = LocalAppContainer.current.settingsRepository
    val prefs by settings.preferences.collectAsStateWithLifecycle(initialValue = null)
    val current = prefs ?: return
    val activity = LocalActivity.current as? FragmentActivity
    val state = rememberSaveableStateHolder()
    var unlocked by remember(current.pinHash, current.lockEnabled) { mutableStateOf(false) }
    var session by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        session++
        unlocked = false
    }
    if (current.lockEnabled && activity != null) {
        DisposableEffect(activity) {
            val flag = WindowManager.LayoutParams.FLAG_SECURE
            val alreadySecure = activity.window.attributes.flags and flag != 0
            activity.window.addFlags(flag)
            onDispose { if (!alreadySecure) activity.window.clearFlags(flag) }
        }
    }
    if (!current.lockEnabled || unlocked) {
        state.SaveableStateProvider("app", content)
    } else {
        key(session, current.pinHash) {
            val attemptSession = session
            UnlockScreen(current.pinHash, if (current.biometricEnabled) activity else null) {
                if (session == attemptSession) unlocked = true
            }
        }
    }
}

@Composable
private fun UnlockScreen(hash: String?, activity: FragmentActivity?, unlock: () -> Unit) {
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    val prompt = remember(activity) {
        activity?.let {
            BiometricPrompt(it, ContextCompat.getMainExecutor(it), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = unlock()
            })
        }
    }
    DisposableEffect(prompt) { onDispose { prompt?.cancelAuthentication() } }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary)
            Text("앱 잠금 해제", style = MaterialTheme.typography.headlineSmall)
            PinField("PIN", pin) { pin = it; error = false }
            if (error) Text("PIN이 일치하지 않습니다.", color = MaterialTheme.colorScheme.error)
            Button(
                enabled = !checking && pin.length >= 4,
                onClick = {
                    checking = true
                    val input = pin
                    scope.launch {
                        if (hash != null && withContext(Dispatchers.Default) { PinHasher.verify(input, hash) }) {
                            unlock()
                        } else {
                            pin = ""
                            error = true
                        }
                        checking = false
                    }
                },
            ) { Text("잠금 해제") }
            if (prompt != null) {
                TextButton(onClick = {
                    prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
                        .setTitle("오픈가계부 잠금 해제")
                        .setAllowedAuthenticators(AUTHENTICATORS)
                        .setNegativeButtonText("PIN 사용").build())
                }) { Text("생체 인증으로 잠금 해제") }
            }
        }
    }
}

@Composable
internal fun PinField(label: String, pin: String, change: (String) -> Unit) {
    OutlinedTextField(
        value = pin, onValueChange = { if (it.length <= 8 && it.all { c -> c in '0'..'9' }) change(it) },
        label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        visualTransformation = PasswordVisualTransformation(),
    )
}
