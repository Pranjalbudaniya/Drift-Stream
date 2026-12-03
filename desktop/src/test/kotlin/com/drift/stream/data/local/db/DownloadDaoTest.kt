package com.drift.stream.data.local.db

import com.drift.stream.data.local.db.entity.DownloadEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DownloadDaoTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun DL1_upsertAndObserve_scopedByProfile() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("dl1").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.downloadDao()
                dao.upsert(download(id = "d1", profileId = 1L, createdAt = 100L))
                dao.upsert(download(id = "d2", profileId = 2L, createdAt = 200L))

                assertEquals(listOf("d1"), dao.observeAll(1L).first().map { it.id })
                assertEquals(listOf("d2"), dao.observeAll(2L).first().map { it.id })
            } finally {
                db.close()
            }
        }

    @Test
    fun DL2_updateStatusAndProgress() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("dl2").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.downloadDao()
                dao.upsert(download(id = "d1", profileId = 1L))

                dao.updateProgress(
                    id = "d1",
                    downloadedBytes = 512L,
                    totalBytes = 1024L,
                    state = "DOWNLOADING",
                    updatedAt = 200L,
                )
                val mid = dao.get("d1")!!
                assertEquals(512L, mid.downloadedBytes)
                assertEquals(1024L, mid.totalBytes)
                assertEquals("DOWNLOADING", mid.state)

                dao.updateState(
                    id = "d1",
                    state = "PAUSED",
                    updatedAt = 300L,
                    pauseReason = "USER",
                    failure = null,
                )
                assertEquals("PAUSED", dao.get("d1")?.state)
                assertEquals("USER", dao.get("d1")?.pauseReason)

                dao.updateCompleted(
                    id = "d1",
                    filePath = "/tmp/movie.mp4",
                    totalBytes = 1024L,
                    completedAt = 400L,
                    updatedAt = 400L,
                )
                val done = dao.get("d1")!!
                assertEquals("COMPLETED", done.state)
                assertEquals("/tmp/movie.mp4", done.filePath)
                assertEquals(400L, done.completedAt)
            } finally {
                db.close()
            }
        }

    @Test
    fun DL3_deleteForProfile() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("dl3").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.downloadDao()
                dao.upsert(download(id = "d1", profileId = 1L))
                dao.upsert(download(id = "d2", profileId = 2L))

                dao.deleteAllForProfile(1L)

                assertNull(dao.get("d1"))
                assertTrue(dao.getAllForProfile(1L).isEmpty())
                assertEquals(listOf("d2"), dao.getAllForProfile(2L).map { it.id })
            } finally {
                db.close()
            }
        }

    private fun download(
        id: String,
        profileId: Long = 1L,
        createdAt: Long = 100L,
    ): DownloadEntity =
        DownloadEntity(
            id = id,
            kind = "HTTP",
            url = "https://cdn.test/$id.mp4",
            headersJson = null,
            infoHash = null,
            trackersJson = null,
            fileIdx = null,
            metaId = "tt1",
            type = "movie",
            title = "Movie",
            metaName = null,
            posterUrl = null,
            videoId = "tt1",
            season = null,
            episode = null,
            fileNameHint = null,
            fileName = "$id.mp4",
            totalBytes = 1024L,
            downloadedBytes = 0L,
            state = "QUEUED",
            pauseReason = null,
            failure = null,
            filePath = null,
            supportsResume = true,
            etag = null,
            lastModified = null,
            allowMetered = false,
            createdAt = createdAt,
            updatedAt = createdAt,
            completedAt = null,
            profileId = profileId,
        )
}
