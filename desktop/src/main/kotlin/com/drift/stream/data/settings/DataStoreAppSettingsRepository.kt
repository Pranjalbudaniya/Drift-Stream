package com.drift.stream.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.AppSettingsRepository
import com.drift.stream.domain.settings.NavLayout
import com.drift.stream.domain.settings.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.IOException

const val SETTINGS_SUBDIR = "settings"
const val SETTINGS_FILE_NAME = "settings.preferences_pb"

fun createAppSettingsDataStore(
    file: File,
    scope: CoroutineScope,
): DataStore<Preferences> {
    file.parentFile?.mkdirs()
    return PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
        produceFile = { file },
    )
}

/**
 * Ported from Android `data/local/prefs/SettingsRepositoryImpl.kt`, narrowed to desktop PC01
 * settings (`themeMode`, `accentColor`, `navLayout`) and device-level storage.
 */
class DataStoreAppSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : AppSettingsRepository {
    override val settings: Flow<AppSettings> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }.map { prefs ->
                prefs.toAppSettings()
            }.distinctUntilChanged()

    override suspend fun setThemeMode(mode: ThemeMode) {
        update { it.copy(themeMode = mode) }
    }

    override suspend fun setAccentColor(argb: Long?) {
        update { current ->
            current.copy(accentColor = argb?.let(::normalizeAlpha))
        }
    }

    override suspend fun setNavLayout(layout: NavLayout) {
        update { it.copy(navLayout = layout) }
    }

    private suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val updated = transform(prefs.toAppSettings())
            prefs.applyAppSettings(updated)
        }
    }

    companion object {
        private const val OPAQUE_ALPHA = 255L
        private const val ALPHA_BIT_SHIFT = 24
        private const val RGB_HEX_MASK = 0x00FFFFFFL

        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_ACCENT_COLOR = longPreferencesKey("accent_color")
        val KEY_NAV_LAYOUT = stringPreferencesKey("nav_layout")

        fun normalizeAlpha(argb: Long): Long = (OPAQUE_ALPHA shl ALPHA_BIT_SHIFT) or (argb and RGB_HEX_MASK)

        fun Preferences.toAppSettings(): AppSettings =
            AppSettings(
                themeMode = readEnum(KEY_THEME_MODE, ThemeMode.SYSTEM),
                accentColor = this[KEY_ACCENT_COLOR]?.let(::normalizeAlpha),
                navLayout = readEnum(KEY_NAV_LAYOUT, NavLayout.SIDEBAR),
            )

        fun MutablePreferences.applyAppSettings(settings: AppSettings) {
            this[KEY_THEME_MODE] = settings.themeMode.name
            this[KEY_NAV_LAYOUT] = settings.navLayout.name
            val accent = settings.accentColor
            if (accent != null) {
                this[KEY_ACCENT_COLOR] = normalizeAlpha(accent)
            } else {
                remove(KEY_ACCENT_COLOR)
            }
        }

        private inline fun <reified E : Enum<E>> Preferences.readEnum(
            key: Preferences.Key<String>,
            default: E,
        ): E {
            val raw = this[key] ?: return default
            return try {
                java.lang.Enum.valueOf(E::class.java, raw)
            } catch (_: IllegalArgumentException) {
                default
            }
        }
    }
}
