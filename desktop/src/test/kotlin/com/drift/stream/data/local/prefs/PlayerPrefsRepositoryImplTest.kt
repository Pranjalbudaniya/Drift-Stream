package com.drift.stream.data.local.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.drift.stream.data.settings.SETTINGS_SUBDIR
import com.drift.stream.data.settings.createAppSettingsDataStore
import com.drift.stream.domain.model.StreamSort
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerPrefsRepositoryImplTest {
    @get:Rule
    val tmpFolder = TemporaryFolder()

    private fun prefsFile(
        dirName: String,
        fileName: String = PLAYER_PREFS_FILE_NAME,
    ): File = File(File(tmpFolder.newFolder(dirName), SETTINGS_SUBDIR), fileName)

    private suspend fun withRepository(
        file: File,
        useCorruptionHandler: Boolean = true,
        block: suspend (PlayerPrefsRepositoryImpl, DataStore<Preferences>) -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore =
                if (useCorruptionHandler) {
                    createAppSettingsDataStore(file = file, scope = scope)
                } else {
                    file.parentFile?.mkdirs()
                    PreferenceDataStoreFactory.create(
                        scope = scope,
                        produceFile = { file },
                    )
                }
            block(PlayerPrefsRepositoryImpl(dataStore), dataStore)
        } finally {
            scope.coroutineContext.job.cancelAndJoin()
        }
    }

    @Test
    fun defaultsAreCorrect() =
        runBlocking {
            withRepository(prefsFile("defaults")) { repo, _ ->
                assertFalse(repo.quickPlay.first())
                assertEquals(StreamSort.BEST, repo.sort.first())
                assertNull(repo.preferredLanguage.first())
                assertNull(repo.preferredQuality.first())
                assertFalse(repo.hideCam.first())
            }
        }

    @Test
    fun setQuickPlayPersistsValue() =
        runBlocking {
            val file = prefsFile("quick-play")
            withRepository(file) { repo, _ ->
                assertFalse(repo.quickPlay.first())

                repo.setQuickPlay(true)
                assertTrue(repo.quickPlay.first())

                repo.setQuickPlay(false)
                assertFalse(repo.quickPlay.first())
            }
        }

    @Test
    fun setSortPersistsValue() =
        runBlocking {
            val file = prefsFile("sort")
            withRepository(file) { repo, _ ->
                assertEquals(StreamSort.BEST, repo.sort.first())

                repo.setSort(StreamSort.SEEDERS)
                assertEquals(StreamSort.SEEDERS, repo.sort.first())

                repo.setSort(StreamSort.QUALITY)
                assertEquals(StreamSort.QUALITY, repo.sort.first())
            }
        }

    @Test
    fun setPreferredLanguagePersistsValue() =
        runBlocking {
            val file = prefsFile("lang")
            withRepository(file) { repo, _ ->
                assertNull(repo.preferredLanguage.first())

                repo.setPreferredLanguage("en")
                assertEquals("en", repo.preferredLanguage.first())

                repo.setPreferredLanguage(null)
                assertNull(repo.preferredLanguage.first())

                repo.setPreferredLanguage("fr")
                assertEquals("fr", repo.preferredLanguage.first())

                repo.setPreferredLanguage("")
                assertNull(repo.preferredLanguage.first())
            }
        }

    @Test
    fun setPreferredQualityPersistsValue() =
        runBlocking {
            val file = prefsFile("qual")
            withRepository(file) { repo, _ ->
                assertNull(repo.preferredQuality.first())

                repo.setPreferredQuality(1080)
                assertEquals(1080, repo.preferredQuality.first())

                repo.setPreferredQuality(null)
                assertNull(repo.preferredQuality.first())

                repo.setPreferredQuality(2160)
                assertEquals(2160, repo.preferredQuality.first())

                repo.setPreferredQuality(0)
                assertNull(repo.preferredQuality.first())
            }
        }

    @Test
    fun setHideCamPersistsValue() =
        runBlocking {
            val file = prefsFile("hide-cam")
            withRepository(file) { repo, _ ->
                assertFalse(repo.hideCam.first())

                repo.setHideCam(true)
                assertTrue(repo.hideCam.first())

                repo.setHideCam(false)
                assertFalse(repo.hideCam.first())
            }
        }

    @Test
    fun invalidSortStringDefaultsToBest() =
        runBlocking {
            val file = prefsFile("invalid-sort")
            withRepository(file) { repo, dataStore ->
                dataStore.edit { prefs ->
                    prefs[stringPreferencesKey("stream_sort")] = "UNKNOWN_SORT_MODE"
                }
                assertEquals(StreamSort.BEST, repo.sort.first())
            }
        }

    @Test
    fun corruptFileReadsAsDefaults() =
        runBlocking {
            val corruptFile = prefsFile("corrupt", "corrupt_player_prefs.preferences_pb")
            corruptFile.parentFile?.mkdirs()
            corruptFile.writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x7F, -1, -2))

            withRepository(corruptFile, useCorruptionHandler = false) { repo, _ ->
                assertFalse(repo.quickPlay.first())
                assertEquals(StreamSort.BEST, repo.sort.first())
                assertNull(repo.preferredLanguage.first())
                assertNull(repo.preferredQuality.first())
                assertFalse(repo.hideCam.first())
            }
        }
}
