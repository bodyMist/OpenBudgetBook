package com.bodymist.openbudgetbook.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class SettingsRepositoryTest {
    @Test fun readFailureDoesNotExposeUnlockedDefaultsAndPinIsAtomic() = runTest {
        var reads = 0
        var writes = 0
        val store = object : DataStore<Preferences> {
            var saved = emptyPreferences()
            override val data = flow {
                if (reads++ == 0) throw IOException()
                emit(saved)
            }
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                writes++
                saved = transform(saved)
                return saved
            }
        }
        val settings = SettingsRepository(store)
        settings.enableLock("hash")
        val first = settings.current()
        assertTrue(first.lockEnabled)
        assertEquals("hash", first.pinHash)
        assertEquals(1, writes)
        assertEquals(2, reads)
        settings.clearLock()
        assertFalse(settings.current().lockEnabled)
        assertNull(settings.current().pinHash)
    }

    @Test fun colorThemeRoundTripsAndFallsBackToModernIndigo() = runTest {
        val store = object : DataStore<Preferences> {
            var saved = emptyPreferences()
            override val data = flow { emit(saved) }
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                saved = transform(saved)
                return saved
            }
        }
        val settings = SettingsRepository(store)
        assertEquals(AppColorTheme.MODERN_INDIGO, settings.current().colorTheme)
        AppColorTheme.entries.forEach {
            settings.setColorTheme(it)
            assertEquals(it, settings.current().colorTheme)
        }
        store.saved = mutablePreferencesOf(stringPreferencesKey("color_theme") to "CORAL_RED")
        assertEquals(AppColorTheme.MODERN_INDIGO, settings.current().colorTheme)
    }
}
