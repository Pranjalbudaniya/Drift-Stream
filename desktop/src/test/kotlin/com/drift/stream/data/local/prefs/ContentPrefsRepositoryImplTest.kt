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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ContentPrefsRepositoryImplTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun contentPrefsFile(): File =
        File(File(tempFolder.newFolder("content-prefs"), SETTINGS_SUBDIR), CONTENT_PREFS_FILE_NAME)

    @Test
    fun CP1_defaultFamilyMode_isTrue_andCorruptFallsBackToTrue() =
        runBlocking {
            val file = contentPrefsFile()
            val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val repo1 = ContentPrefsRepositoryImpl(createAppSettingsDataStore(file, scope1))
                assertTrue(repo1.familyMode.first())
            } finally {
                scope1.coroutineContext.job.cancelAndJoin()
            }

            file.parentFile?.mkdirs()
            file.writeBytes(byteArrayOf(0xFF.toByte(), 0x00, 0x7F, 0x12, 0x34))
            val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val repo2 = ContentPrefsRepositoryImpl(createAppSettingsDataStore(file, scope2))
                assertTrue(repo2.familyMode.first())
            } finally {
                scope2.coroutineContext.job.cancelAndJoin()
            }
        }

    @Test
    fun CP2_setFamilyMode_roundTripSurvivesNewInstance() =
        runBlocking {
            val file = contentPrefsFile()
            val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val repo1 = ContentPrefsRepositoryImpl(createAppSettingsDataStore(file, scope1))
                repo1.setFamilyMode(false)
                assertFalse(repo1.familyMode.first())
            } finally {
                scope1.coroutineContext.job.cancelAndJoin()
            }

            val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val repo2 = ContentPrefsRepositoryImpl(createAppSettingsDataStore(file, scope2))
                assertFalse(repo2.familyMode.first())
            } finally {
                scope2.coroutineContext.job.cancelAndJoin()
            }
        }
}
