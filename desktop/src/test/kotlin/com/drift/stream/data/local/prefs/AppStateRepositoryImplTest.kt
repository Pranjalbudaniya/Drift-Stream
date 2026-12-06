package com.drift.stream.data.local.prefs

import com.drift.stream.data.settings.SETTINGS_SUBDIR
import com.drift.stream.data.settings.createAppSettingsDataStore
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

class AppStateRepositoryImplTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun appStateFile(): File =
        File(File(tempFolder.newFolder("app-state"), SETTINGS_SUBDIR), APP_STATE_FILE_NAME)

    @Test
    fun AS1_initialFlow_isEmpty_andMarkPersistsAcrossInstances() =
        runBlocking {
            val file = appStateFile()
            val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val repo1 = AppStateRepositoryImpl(createAppSettingsDataStore(file, scope1))
                assertEquals(emptySet(), repo1.defaultAddonsSeededProfiles.first())
                repo1.markDefaultAddonsSeeded(1L)
                repo1.markDefaultAddonsSeeded(2L)
                repo1.markDefaultAddonsSeeded(1L)
                assertEquals(setOf(1L, 2L), repo1.defaultAddonsSeededProfiles.first())
            } finally {
                scope1.coroutineContext.job.cancelAndJoin()
            }

            val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val repo2 = AppStateRepositoryImpl(createAppSettingsDataStore(file, scope2))
                assertEquals(setOf(1L, 2L), repo2.defaultAddonsSeededProfiles.first())
            } finally {
                scope2.coroutineContext.job.cancelAndJoin()
            }
        }

    @Test
    fun AS2_corruptFile_fallsBackToEmptySet_andCanRecover() =
        runBlocking {
            val file = appStateFile()
            file.parentFile?.mkdirs()
            file.writeBytes(byteArrayOf(0xFF.toByte(), 0x00, 0x7F, 0x12, 0x34))

            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val repo = AppStateRepositoryImpl(createAppSettingsDataStore(file, scope))
                assertEquals(emptySet(), repo.defaultAddonsSeededProfiles.first())
                repo.markDefaultAddonsSeeded(3L)
                assertEquals(setOf(3L), repo.defaultAddonsSeededProfiles.first())
            } finally {
                scope.coroutineContext.job.cancelAndJoin()
            }
        }
}
