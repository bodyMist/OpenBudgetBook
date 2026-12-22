package com.bodymist.openbudgetbook.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Selectable color palettes. Persisted by name; unknown names fall back to [MODERN_INDIGO]. */
enum class AppColorTheme { MODERN_INDIGO, FOREST_EMERALD, WARM_CHARCOAL, OCEAN_TEAL, PLUM_VIOLET }

/** Sub tabs of the 가계부 screen: 일일 / 달력 / 월별 / 요약. */
enum class LedgerSubTab { DAILY, CALENDAR, MONTHLY, SUMMARY }

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorTheme: AppColorTheme = AppColorTheme.MODERN_INDIGO,
    val defaultLedgerTab: LedgerSubTab = LedgerSubTab.DAILY,
    /** First day of the accounting month (1..28). */
    val monthStartDay: Int = 1,
    val lockEnabled: Boolean = false,
    /** Salted hash of the app-lock PIN; null when no PIN is set. */
    val pinHash: String? = null,
    val biometricEnabled: Boolean = false,
    /** Record parsed card notifications as transactions without review. */
    val autoRecordNotifications: Boolean = false,
    /** User turned the notification capture feature on inside the app. */
    val notificationListenerEnabled: Boolean = false,
)

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.settingsDataStore)

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_THEME = stringPreferencesKey("color_theme")
        val DEFAULT_LEDGER_TAB = stringPreferencesKey("default_ledger_tab")
        val MONTH_START_DAY = intPreferencesKey("month_start_day")
        val LOCK_ENABLED = booleanPreferencesKey("lock_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val AUTO_RECORD_NOTIFICATIONS = booleanPreferencesKey("auto_record_notifications")
        val NOTIFICATION_LISTENER_ENABLED = booleanPreferencesKey("notification_listener_enabled")
    }

    val preferences: Flow<UserPreferences> = dataStore.data
        // A failed read says nothing about the lock. Never emit unlocked defaults on failure.
        .retryWhen { cause, _ ->
            if (cause !is IOException) return@retryWhen false
            delay(1_000)
            true
        }
        .map(::toUserPreferences)
        .distinctUntilChanged()

    suspend fun current(): UserPreferences = preferences.first()

    suspend fun setThemeMode(mode: ThemeMode) = dataStore.edit { it[Keys.THEME_MODE] = mode.name }

    suspend fun setColorTheme(theme: AppColorTheme) = dataStore.edit { it[Keys.COLOR_THEME] = theme.name }

    suspend fun setDefaultLedgerTab(tab: LedgerSubTab) = dataStore.edit { it[Keys.DEFAULT_LEDGER_TAB] = tab.name }

    suspend fun setMonthStartDay(day: Int) =
        dataStore.edit { it[Keys.MONTH_START_DAY] = day.coerceIn(MIN_MONTH_START_DAY, MAX_MONTH_START_DAY) }

    suspend fun enableLock(hash: String) = dataStore.edit {
        require(hash.isNotBlank())
        it[Keys.PIN_HASH] = hash
        it[Keys.LOCK_ENABLED] = true
    }

    suspend fun setBiometricEnabled(enabled: Boolean) = dataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }

    suspend fun setAutoRecordNotifications(enabled: Boolean) =
        dataStore.edit { it[Keys.AUTO_RECORD_NOTIFICATIONS] = enabled }

    suspend fun setNotificationListenerEnabled(enabled: Boolean) =
        dataStore.edit { it[Keys.NOTIFICATION_LISTENER_ENABLED] = enabled }

    /** Turns the lock off and forgets the PIN and biometric preference. */
    suspend fun clearLock() = dataStore.edit {
        it[Keys.LOCK_ENABLED] = false
        it[Keys.BIOMETRIC_ENABLED] = false
        it.remove(Keys.PIN_HASH)
    }

    private fun toUserPreferences(p: Preferences) = UserPreferences(
        themeMode = enumOrDefault(p[Keys.THEME_MODE], ThemeMode.SYSTEM),
        colorTheme = enumOrDefault(p[Keys.COLOR_THEME], AppColorTheme.MODERN_INDIGO),
        defaultLedgerTab = enumOrDefault(p[Keys.DEFAULT_LEDGER_TAB], LedgerSubTab.DAILY),
        monthStartDay = (p[Keys.MONTH_START_DAY] ?: 1).coerceIn(MIN_MONTH_START_DAY, MAX_MONTH_START_DAY),
        lockEnabled = p[Keys.LOCK_ENABLED] ?: false,
        pinHash = p[Keys.PIN_HASH],
        biometricEnabled = p[Keys.BIOMETRIC_ENABLED] ?: false,
        autoRecordNotifications = p[Keys.AUTO_RECORD_NOTIFICATIONS] ?: false,
        notificationListenerEnabled = p[Keys.NOTIFICATION_LISTENER_ENABLED] ?: false,
    )

    companion object {
        const val MIN_MONTH_START_DAY = 1
        const val MAX_MONTH_START_DAY = 28

        private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
            name?.let { n -> enumValues<T>().firstOrNull { it.name == n } } ?: default
    }
}
