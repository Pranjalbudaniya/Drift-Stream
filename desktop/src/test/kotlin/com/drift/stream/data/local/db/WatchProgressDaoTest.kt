package com.drift.stream.data.local.db

import com.drift.stream.data.local.db.entity.LibraryItemEntity
import com.drift.stream.data.local.db.entity.WatchProgressEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchProgressDaoTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun WP1_upsert_replacesByProfileAndKey() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("wp1").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.progressDao()
                dao.upsert(
                    progress(metaId = "tt1", videoId = "tt1", positionMs = 15_000L, updatedAt = 100L, profileId = 1L),
                )
                dao.upsert(
                    progress(metaId = "tt1", videoId = "tt1", positionMs = 45_000L, updatedAt = 200L, profileId = 1L),
                )
                dao.upsert(
                    progress(metaId = "tt1", videoId = "tt1", positionMs = 5_000L, updatedAt = 300L, profileId = 2L),
                )

                assertEquals(45_000L, dao.get(1L, "tt1|tt1")?.positionMs)
                assertEquals(5_000L, dao.get(2L, "tt1|tt1")?.positionMs)
            } finally {
                db.close()
            }
        }

    @Test
    fun WP2_continueWatchingRows_orderedAndScoped() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("wp2").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.progressDao()
                dao.upsertAll(
                    listOf(
                        progress(metaId = "tt1", videoId = "ep1", updatedAt = 100L, profileId = 1L),
                        progress(metaId = "tt1", videoId = "ep2", updatedAt = 300L, profileId = 1L),
                        progress(metaId = "tt2", videoId = "tt2", updatedAt = 200L, profileId = 1L),
                        progress(metaId = "tt3", videoId = "tt3", updatedAt = 500L, profileId = 2L),
                    ),
                )

                val rows = dao.observeContinueRows(1L).first()
                assertEquals(listOf("ep2", "tt2"), rows.map { it.videoId })
            } finally {
                db.close()
            }
        }

    @Test
    fun WP3_historyRows_joinMatchesProfileOnBothSides() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("wp3").resolve(DB_FILE_NAME), dispatcher)
            try {
                db.libraryDao().upsert(
                    LibraryItemEntity(
                        metaId = "tt10",
                        type = "movie",
                        name = "LeakedFromProfile2",
                        poster = "https://p2/poster.jpg",
                        background = null,
                        inWatchlist = true,
                        addedAt = 50L,
                        listStatus = "COMPLETED",
                        profileId = 2L,
                    ),
                )
                db.progressDao().upsert(
                    progress(metaId = "tt10", videoId = "tt10", updatedAt = 400L, profileId = 1L),
                )

                val historyRows = db.progressDao().observeHistoryRows(profileId = 1L, limit = 20).first()
                assertEquals(1, historyRows.size)
                assertNull(historyRows.first().name)
                assertFalse(historyRows.first().inWatchlist)

                val continueRows = db.progressDao().observeContinueRows(1L).first()
                assertNull(continueRows.first().name)
                assertFalse(continueRows.first().inWatchlist)
            } finally {
                db.close()
            }
        }

    @Test
    fun WP4_deleteAllForProfile_leavesOtherProfile() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = createDriftDatabase(tempFolder.newFolder("wp4").resolve(DB_FILE_NAME), dispatcher)
            try {
                val dao = db.progressDao()
                dao.upsertAll(
                    listOf(
                        progress(metaId = "tt1", videoId = "tt1", updatedAt = 100L, profileId = 1L),
                        progress(metaId = "tt1", videoId = "tt1", updatedAt = 200L, profileId = 2L),
                    ),
                )

                dao.deleteAllForProfile(1L)

                assertTrue(dao.getAllForProfile(1L).isEmpty())
                assertEquals(1, dao.getAllForProfile(2L).size)
            } finally {
                db.close()
            }
        }

    private fun progress(
        metaId: String = "tt1",
        videoId: String = "tt1",
        positionMs: Long = 20_000L,
        updatedAt: Long = 100L,
        profileId: Long = 1L,
    ): WatchProgressEntity =
        WatchProgressEntity(
            key = "$metaId|$videoId",
            metaId = metaId,
            videoId = videoId,
            type = "movie",
            season = null,
            episode = null,
            positionMs = positionMs,
            durationMs = 120_000L,
            watched = false,
            updatedAt = updatedAt,
            profileId = profileId,
        )
}
