package com.drift.stream.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.drift.stream.data.local.prefs.PLAYER_PREFS_FILE_NAME
import com.drift.stream.data.local.prefs.PlayerPrefsRepositoryImpl
import com.drift.stream.data.settings.SETTINGS_SUBDIR
import com.drift.stream.data.settings.createAppSettingsDataStore
import com.drift.stream.domain.model.SourceFingerprint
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

class SourceMemoryRepositoryImplTest {
    @get:Rule
    val tmpFolder = TemporaryFolder()

    private var currentClock = 1000L

    private fun storeFile(
        dirName: String,
        fileName: String = SOURCE_MEMORY_FILE_NAME,
    ): File = File(File(tmpFolder.newFolder(dirName), SETTINGS_SUBDIR), fileName)

    private suspend fun withStore(
        file: File,
        block: suspend (SourceMemoryRepositoryImpl, DataStore<Preferences>) -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val ds = createAppSettingsDataStore(file = file, scope = scope)
            block(SourceMemoryRepositoryImpl(ds) { currentClock }, ds)
        } finally {
            scope.coroutineContext.job.cancelAndJoin()
        }
    }

    private fun sampleFp(
        kind: String = "Torrent",
        res: Int? = 1080,
        infoHash: String? = "abc123def",
    ) = SourceFingerprint(
        addonKeyHashes = listOf("hash1", "hash2"),
        kind = kind,
        bingeGroup = "group1",
        infoHash = infoHash,
        resolution = res,
        codec = "HEVC",
        hdr = listOf("HDR"),
        sizeBytes = 2_000_000_000L,
    )

    @Test
    fun SR1_rememberThenGet_returnsTheSameFingerprint() =
        runBlocking {
            withStore(storeFile("sr1")) { repo, _ ->
                val fp = sampleFp()
                repo.remember("key1", fp)

                val retrieved = repo.get("key1")
                assertEquals(fp, retrieved)
                assertNull(repo.get("other"))
            }
        }

    @Test
    fun SR2_rememberTwice_overwrites() =
        runBlocking {
            withStore(storeFile("sr2")) { repo, _ ->
                val fp1 = sampleFp(res = 720)
                val fp2 = sampleFp(res = 1080)

                repo.remember("key1", fp1)
                assertEquals(720, repo.get("key1")?.resolution)

                repo.remember("key1", fp2)
                assertEquals(1080, repo.get("key1")?.resolution)
            }
        }

    @Test
    fun SR3_forget_removesOnlyThatKey() =
        runBlocking {
            withStore(storeFile("sr3")) { repo, _ ->
                val fp1 = sampleFp(res = 720)
                val fp2 = sampleFp(res = 1080)

                repo.remember("key1", fp1)
                repo.remember("key2", fp2)

                repo.forget("key1")

                assertNull(repo.get("key1"))
                assertEquals(fp2, repo.get("key2"))
            }
        }

    @Test
    fun SR4_prune_keepsTheNewestFourHundred() =
        runBlocking {
            withStore(storeFile("sr4")) { repo, ds ->
                for (i in 1..405) {
                    currentClock = i * 1000L
                    repo.remember("k$i", sampleFp(res = i))
                }

                val map = ds.data.first().asMap()
                assertEquals(400, map.size)

                for (i in 1..5) {
                    assertNull(repo.get("k$i"))
                }
                for (i in 6..405) {
                    assertEquals(i, repo.get("k$i")?.resolution)
                }
            }
        }

    @Test
    fun SR5_undecodableValue_readsAsNull_andCountsAsOldestForPruning() =
        runBlocking {
            withStore(storeFile("sr5")) { repo, ds ->
                ds.edit { prefs ->
                    prefs[stringPreferencesKey("src.bad")] = "not valid json {{"
                }
                assertNull(repo.get("bad"))

                for (i in 1..400) {
                    currentClock = i * 1000L
                    repo.remember("k$i", sampleFp(res = i))
                }

                val map = ds.data.first().asMap()
                assertEquals(400, map.size)
                assertFalse(map.containsKey(stringPreferencesKey("src.bad")))
                assertNull(repo.get("bad"))
                for (i in 1..400) {
                    assertEquals(i, repo.get("k$i")?.resolution)
                }
            }
        }

    @Test
    fun SR6_getNeverThrows_onCorruptStoreFile() =
        runBlocking {
            val corruptFile = storeFile("sr6", "corrupt.preferences_pb")
            corruptFile.parentFile?.mkdirs()
            corruptFile.writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08))

            withStore(corruptFile) { repo, _ ->
                val result = repo.get("k")
                assertNull(result)
            }
        }

    @Test
    fun SR7_keysAreNamespaced_notMixedWithPlayerPrefs() =
        runBlocking {
            val sourceFile = storeFile("sr7-src", SOURCE_MEMORY_FILE_NAME)
            val playerFile = storeFile("sr7-player", PLAYER_PREFS_FILE_NAME)
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val sourceDs = createAppSettingsDataStore(sourceFile, scope)
                val playerDs = createAppSettingsDataStore(playerFile, scope)
                val sourceRepo = SourceMemoryRepositoryImpl(sourceDs) { currentClock }
                val playerRepo = PlayerPrefsRepositoryImpl(playerDs)

                sourceRepo.remember("item1", sampleFp())
                playerRepo.setQuickPlay(true)

                val sourceKeys =
                    sourceDs.data
                        .first()
                        .asMap()
                        .keys
                        .map { it.name }
                val playerKeys =
                    playerDs.data
                        .first()
                        .asMap()
                        .keys
                        .map { it.name }

                assertTrue(sourceKeys.all { it.startsWith("src.") })
                assertTrue(playerKeys.none { it.startsWith("src.") })
            } finally {
                scope.coroutineContext.job.cancelAndJoin()
            }
        }
}
