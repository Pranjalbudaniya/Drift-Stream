package com.drift.stream.data.settings

import androidx.datastore.preferences.core.edit
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.NavLayout
import com.drift.stream.domain.settings.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class AppSettingsRepositoryTest {
    private fun newSettingsFile(): File {
        val dir = Files.createTempDirectory("pc01-settings-test-").toFile()
        return File(File(dir, SETTINGS_SUBDIR), SETTINGS_FILE_NAME)
    }

    @Test
    fun SR1_noFile_givesDefaults() =
        runBlocking {
            val file = newSettingsFile()
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val repo = DataStoreAppSettingsRepository(createAppSettingsDataStore(file, scope))
                assertEquals(AppSettings(), repo.settings.first())
            } finally {
                scope.coroutineContext.job.cancelAndJoin()
                file.parentFile?.parentFile?.deleteRecursively()
            }
        }

    @Test
    fun SR2_roundTrip_survivesANewRepositoryOnTheSameFolder() =
        runBlocking {
            val file = newSettingsFile()
            val expectedAccent = 0xFF3F51B5L
            val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val repo1 = DataStoreAppSettingsRepository(createAppSettingsDataStore(file, scope1))
                repo1.setThemeMode(ThemeMode.DARK)
                repo1.setAccentColor(expectedAccent)
                repo1.setNavLayout(NavLayout.ICON_RAIL)
            } finally {
                scope1.coroutineContext.job.cancelAndJoin()
            }

            val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val repo2 = DataStoreAppSettingsRepository(createAppSettingsDataStore(file, scope2))
                assertEquals(
                    AppSettings(
                        themeMode = ThemeMode.DARK,
                        accentColor = expectedAccent,
                        navLayout = NavLayout.ICON_RAIL,
                    ),
                    repo2.settings.first(),
                )
            } finally {
                scope2.coroutineContext.job.cancelAndJoin()
                file.parentFile?.parentFile?.deleteRecursively()
            }
        }

    @Test
    fun SR3_corruptFile_fallsBackToDefaults() =
        runBlocking {
            val file = newSettingsFile()
            file.parentFile?.mkdirs()
            file.writeBytes(byteArrayOf(0xFF.toByte(), 0x7F, 0x00, 0x13, 0x42))

            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val repo = DataStoreAppSettingsRepository(createAppSettingsDataStore(file, scope))
                assertEquals(AppSettings(), repo.settings.first())
            } finally {
                scope.coroutineContext.job.cancelAndJoin()
                file.parentFile?.parentFile?.deleteRecursively()
            }
        }

    @Test
    fun SR4_unknownLayoutOrModeValue_fallsBackToDefault() =
        runBlocking {
            val file = newSettingsFile()
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val store = createAppSettingsDataStore(file, scope)
                store.edit { prefs ->
                    prefs[DataStoreAppSettingsRepository.KEY_THEME_MODE] = "HOLOGRAPHIC_UNKNOWN"
                    prefs[DataStoreAppSettingsRepository.KEY_NAV_LAYOUT] = "CAROUSEL_UNKNOWN"
                }
                val repo = DataStoreAppSettingsRepository(store)
                assertEquals(AppSettings(), repo.settings.first())
            } finally {
                scope.coroutineContext.job.cancelAndJoin()
                file.parentFile?.parentFile?.deleteRecursively()
            }
        }
}
