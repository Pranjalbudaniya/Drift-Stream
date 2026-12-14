package com.drift.stream.data.repository

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.drift.stream.data.local.db.DriftDatabase
import com.drift.stream.data.local.db.RoomTransactionRunner
import com.drift.stream.data.local.db.entity.LibraryItemEntity
import com.drift.stream.data.local.db.entity.WatchProgressEntity
import com.drift.stream.domain.model.ContinueKind
import com.drift.stream.domain.model.EpisodeRef
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.ProgressTarget
import com.drift.stream.domain.repository.ActiveProfileProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressRepositoryImplTest {
    private val activeProfile =
        object : ActiveProfileProvider {
            override val activeProfileId = MutableStateFlow<Long?>(1L)
        }
    private var currentTime = 1000L

    private fun openInMemoryDb(dispatcher: CoroutineDispatcher): DriftDatabase =
        Room
            .inMemoryDatabaseBuilder<DriftDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(dispatcher)
            .build()

    private fun createProgressRepo(
        db: DriftDatabase,
        dispatcher: CoroutineDispatcher,
    ): ProgressRepositoryImpl =
        ProgressRepositoryImpl(
            dao = db.progressDao(),
            transactionRunner = RoomTransactionRunner(db),
            activeProfile = activeProfile,
            ioDispatcher = dispatcher,
            clock = { currentTime },
        )

    private fun createLibraryRepo(
        db: DriftDatabase,
        dispatcher: CoroutineDispatcher,
    ): LibraryRepositoryImpl =
        LibraryRepositoryImpl(
            dao = db.libraryDao(),
            transactionRunner = RoomTransactionRunner(db),
            activeProfile = activeProfile,
            ioDispatcher = dispatcher,
            clock = { currentTime },
        )

    private fun testTarget(id: String = "s1"): ProgressTarget =
        ProgressTarget(
            metaId = id,
            videoId = "$id:1:1",
            type = "series",
            isMovie = false,
            season = 1,
            episode = 1,
            name = "Test Series",
            poster = "https://poster.jpg",
            background = "https://bg.jpg",
        )

    @Test
    fun observeContinueWatching_appliesRules() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repo = createProgressRepo(db, dispatcher)
                db.libraryDao().upsertAll(
                    listOf(
                        libraryItem("m1", "Movie 1", "https://poster1.jpg"),
                        libraryItem("m2", "Movie 2", "https://poster2.jpg"),
                    ),
                )
                db.progressDao().upsertAll(
                    listOf(
                        progressEntity(
                            metaId = "m1",
                            episode = EpisodeRef("m1", "movie"),
                            spec = ProgressSpec(positionMs = 120_000L, durationMs = 600_000L, updatedAt = 2000L),
                        ),
                        progressEntity(
                            metaId = "m2",
                            episode = EpisodeRef("m2", "movie"),
                            spec = ProgressSpec(positionMs = 30_000L, durationMs = 600_000L, updatedAt = 1000L),
                        ),
                    ),
                )

                val result = repo.observeContinueWatching().first()
                assertEquals(1, result.size)
                assertEquals("m1", result[0].metaId)
                assertEquals("Movie 1", result[0].name)
            } finally {
                db.close()
            }
        }

    @Test
    fun CR1_observeContinueWatching_passesClockToRules() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repo = createProgressRepo(db, dispatcher)
                db.libraryDao().upsert(
                    libraryItem(
                        metaId = "s1",
                        name = "Series 1",
                        poster = "https://poster.jpg",
                        inWatchlist = true,
                        status = ListStatus.WATCHING.name,
                    ),
                )
                db.progressDao().upsert(
                    progressEntity(
                        metaId = "s1",
                        episode = EpisodeRef("s1:1:1", "series", season = 1, episode = 1),
                        spec =
                            ProgressSpec(
                                positionMs = 1_800_000L,
                                durationMs = 1_800_000L,
                                watched = true,
                                updatedAt = 100_000L,
                            ),
                    ),
                )

                currentTime = 100_000L + 5L * 24 * 60 * 60 * 1000L
                val result5Days = repo.observeContinueWatching().first()
                assertEquals(1, result5Days.size)
                assertEquals(ContinueKind.UP_NEXT, result5Days[0].kind)

                currentTime = 100_000L + 61L * 24 * 60 * 60 * 1000L
                val result61Days = repo.observeContinueWatching().first()
                assertTrue(result61Days.isEmpty())
            } finally {
                db.close()
            }
        }

    @Test
    fun removeFromContinueWatching_removesOnlyInProgressAndKeepsWatched() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repo = createProgressRepo(db, dispatcher)
                val dao = db.progressDao()
                dao.upsertAll(
                    listOf(
                        progressEntity(
                            metaId = "m1",
                            episode = EpisodeRef("v1", "series", season = 1, episode = 1),
                            spec = ProgressSpec(positionMs = 100L, durationMs = 200L, watched = true, updatedAt = 100L),
                        ),
                        progressEntity(
                            metaId = "m1",
                            episode = EpisodeRef("v2", "series", season = 1, episode = 2),
                            spec =
                                ProgressSpec(
                                    positionMs = 150L,
                                    durationMs = 200L,
                                    watched = false,
                                    updatedAt = 200L,
                                ),
                        ),
                        progressEntity(
                            metaId = "m2",
                            episode = EpisodeRef("v1", "movie"),
                            spec =
                                ProgressSpec(
                                    positionMs = 120_000L,
                                    durationMs = 600_000L,
                                    watched = false,
                                    updatedAt = 300L,
                                ),
                        ),
                    ),
                )

                repo.removeFromContinueWatching("m1")

                val remaining = dao.getAllForProfile(1L).associateBy { it.key }
                assertEquals(2, remaining.size)
                assertTrue(remaining.containsKey("m1|v1"))
                assertEquals(true, remaining["m1|v1"]?.watched)
                assertFalse(remaining.containsKey("m1|v2"))
                assertTrue(remaining.containsKey("m2|v1"))
            } finally {
                db.close()
            }
        }

    @Test
    fun clearInProgress_removesOnlyUnwatchedAndKeepsWatched() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repo = createProgressRepo(db, dispatcher)
                val dao = db.progressDao()
                dao.upsertAll(
                    listOf(
                        progressEntity(
                            metaId = "m1",
                            episode = EpisodeRef("v1", "series", season = 1, episode = 1),
                            spec = ProgressSpec(watched = true, updatedAt = 100L),
                        ),
                        progressEntity(
                            metaId = "m1",
                            episode = EpisodeRef("v2", "series", season = 1, episode = 2),
                            spec = ProgressSpec(positionMs = 50L, durationMs = 100L, watched = false, updatedAt = 200L),
                        ),
                    ),
                )

                repo.clearInProgress("m1")

                val remaining = dao.getAllForProfile(1L).associateBy { it.key }
                assertEquals(1, remaining.size)
                assertTrue(remaining.containsKey("m1|v1"))
                assertFalse(remaining.containsKey("m1|v2"))
            } finally {
                db.close()
            }
        }

    @Test
    fun seriesInProgress_leavesContinueWatchingAfterClearInProgressWhileWatchedRemain() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repo = createProgressRepo(db, dispatcher)
                db.libraryDao().upsert(libraryItem("s1", "Test Series", "https://poster.jpg"))
                db.progressDao().upsertAll(
                    listOf(
                        progressEntity(
                            metaId = "s1",
                            episode = EpisodeRef("v1", "series", season = 1, episode = 1),
                            spec = ProgressSpec(watched = true, updatedAt = 100L),
                        ),
                        progressEntity(
                            metaId = "s1",
                            episode = EpisodeRef("v2", "series", season = 1, episode = 2),
                            spec =
                                ProgressSpec(
                                    positionMs = 500_000L,
                                    durationMs = 1_000_000L,
                                    watched = false,
                                    updatedAt = 200L,
                                ),
                        ),
                    ),
                )

                val before = repo.observeContinueWatching().first()
                assertEquals(1, before.size)
                assertEquals("s1", before[0].metaId)

                repo.clearInProgress("s1")

                val after = repo.observeContinueWatching().first()
                assertTrue(after.isEmpty())
                val remaining = db.progressDao().getAllForProfile(1L).associateBy { it.key }
                assertEquals(1, remaining.size)
                assertTrue(remaining.containsKey("s1|v1"))
                assertFalse(remaining.containsKey("s1|v2"))
            } finally {
                db.close()
            }
        }

    @Test
    fun setWatchedManyTrue_writesWatchedRowsAndEnsureSnapshotKeepsInWatchlistFalse() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val progress = createProgressRepo(db, dispatcher)
                val library = createLibraryRepo(db, dispatcher)
                currentTime = 6000L
                val episodes =
                    listOf(
                        EpisodeRef(videoId = "s1:1:1", type = "series", season = 1, episode = 1),
                        EpisodeRef(videoId = "s1:1:2", type = "series", season = 1, episode = 2),
                    )

                library.ensureSnapshot(testTarget("s1"))
                progress.setWatchedMany(metaId = "s1", episodes = episodes, watched = true, nowMs = currentTime)

                val snapshot = db.libraryDao().get(1L, "s1")
                assertNotNull(snapshot)
                assertEquals("Test Series", snapshot?.name)
                assertFalse(snapshot?.inWatchlist == true)

                val ep1 = db.progressDao().get(1L, "s1|s1:1:1")
                val ep2 = db.progressDao().get(1L, "s1|s1:1:2")
                assertEquals(true, ep1?.watched)
                assertEquals(true, ep2?.watched)
                assertEquals(6000L, ep1?.updatedAt)
                assertEquals(6000L, ep2?.updatedAt)
            } finally {
                db.close()
            }
        }

    @Test
    fun setWatchedManyFalse_deletesOnlyRequestedVideoIds() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repo = createProgressRepo(db, dispatcher)
                db.progressDao().upsertAll(
                    listOf(
                        progressEntity("s1", EpisodeRef("s1:1:1", "series", 1, 1), ProgressSpec(watched = true)),
                        progressEntity("s1", EpisodeRef("s1:1:2", "series", 1, 2), ProgressSpec(watched = true)),
                        progressEntity("s1", EpisodeRef("s1:1:3", "series", 1, 3), ProgressSpec(watched = true)),
                    ),
                )
                val toDelete =
                    listOf(
                        EpisodeRef(videoId = "s1:1:1", type = "series", season = 1, episode = 1),
                        EpisodeRef(videoId = "s1:1:2", type = "series", season = 1, episode = 2),
                    )

                repo.setWatchedMany(metaId = "s1", episodes = toDelete, watched = false, nowMs = 2000L)

                val remaining = db.progressDao().getAllForProfile(1L).associateBy { it.key }
                assertEquals(1, remaining.size)
                assertNull(remaining["s1|s1:1:1"])
                assertNull(remaining["s1|s1:1:2"])
                assertTrue(remaining.containsKey("s1|s1:1:3"))
            } finally {
                db.close()
            }
        }

    @Test
    fun setWatchedTrue_writesWatchedRowAndEnsureSnapshotKeepsInWatchlistFalse() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val progress = createProgressRepo(db, dispatcher)
                val library = createLibraryRepo(db, dispatcher)
                currentTime = 5000L

                library.ensureSnapshot(testTarget("s1"))
                progress.setWatched(
                    metaId = "s1",
                    episode = EpisodeRef(videoId = "s1:1:1", type = "series", season = 1, episode = 1),
                    watched = true,
                    nowMs = currentTime,
                )

                val snapshot = db.libraryDao().get(1L, "s1")
                assertNotNull(snapshot)
                assertEquals("Test Series", snapshot?.name)
                assertFalse(snapshot?.inWatchlist == true)
                assertEquals(5000L, snapshot?.addedAt)

                val row = db.progressDao().get(1L, "s1|s1:1:1")
                assertNotNull(row)
                assertEquals(true, row?.watched)
                assertEquals(0L, row?.positionMs)
                assertEquals(0L, row?.durationMs)
                assertEquals(5000L, row?.updatedAt)
            } finally {
                db.close()
            }
        }

    @Test
    fun setWatchedTrue_preservesExistingInWatchlistState() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val progress = createProgressRepo(db, dispatcher)
                val library = createLibraryRepo(db, dispatcher)
                db.libraryDao().upsert(libraryItem("s1", "Existing Series", null, inWatchlist = true))

                library.ensureSnapshot(testTarget("s1"))
                progress.setWatched(
                    metaId = "s1",
                    episode = EpisodeRef(videoId = "s1:1:2", type = "series", season = 1, episode = 2),
                    watched = true,
                    nowMs = 5000L,
                )

                val snapshot = db.libraryDao().get(1L, "s1")
                assertEquals(true, snapshot?.inWatchlist)
            } finally {
                db.close()
            }
        }

    @Test
    fun setWatchedFalse_deletesOnlyThatEpisodeRow() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repo = createProgressRepo(db, dispatcher)
                db.progressDao().upsertAll(
                    listOf(
                        progressEntity("s1", EpisodeRef("s1:1:1", "series", 1, 1), ProgressSpec(watched = true)),
                        progressEntity("s1", EpisodeRef("s1:1:2", "series", 1, 2), ProgressSpec(watched = true)),
                    ),
                )

                repo.setWatched(
                    metaId = "s1",
                    episode = EpisodeRef(videoId = "s1:1:1", type = "series", season = 1, episode = 1),
                    watched = false,
                    nowMs = 2000L,
                )

                assertNull(db.progressDao().get(1L, "s1|s1:1:1"))
                assertNotNull(db.progressDao().get(1L, "s1|s1:1:2"))
            } finally {
                db.close()
            }
        }

    @Test
    fun observeEpisodeProgress_mapsRowsByVideoId() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val db = openInMemoryDb(dispatcher)
            try {
                val repo = createProgressRepo(db, dispatcher)
                db.progressDao().upsertAll(
                    listOf(
                        progressEntity(
                            metaId = "s1",
                            episode = EpisodeRef("s1:1:1", "series", 1, 1),
                            spec =
                                ProgressSpec(
                                    positionMs = 30_000L,
                                    durationMs = 120_000L,
                                    watched = false,
                                    updatedAt = 2000L,
                                ),
                        ),
                        progressEntity(
                            metaId = "s1",
                            episode = EpisodeRef("s1:1:2", "series", 1, 2),
                            spec = ProgressSpec(watched = true, updatedAt = 3000L),
                        ),
                    ),
                )

                val progressMap = repo.observeEpisodeProgress("s1").first()
                assertEquals(2, progressMap.size)
                assertEquals(30_000L, progressMap["s1:1:1"]?.positionMs)
                assertFalse(progressMap["s1:1:1"]?.watched == true)
                assertTrue(progressMap["s1:1:2"]?.watched == true)
            } finally {
                db.close()
            }
        }

    private data class ProgressSpec(
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val watched: Boolean = false,
        val updatedAt: Long = 1000L,
    )

    private fun libraryItem(
        metaId: String,
        name: String,
        poster: String?,
        inWatchlist: Boolean = false,
        status: String = ListStatus.PLAN_TO_WATCH.name,
    ): LibraryItemEntity =
        LibraryItemEntity(
            metaId = metaId,
            type = "movie",
            name = name,
            poster = poster,
            background = null,
            inWatchlist = inWatchlist,
            addedAt = 100L,
            listStatus = status,
            profileId = 1L,
        )

    private fun progressEntity(
        metaId: String,
        episode: EpisodeRef,
        spec: ProgressSpec = ProgressSpec(),
    ): WatchProgressEntity =
        WatchProgressEntity(
            key = "$metaId|${episode.videoId}",
            metaId = metaId,
            videoId = episode.videoId,
            type = episode.type,
            season = episode.season,
            episode = episode.episode,
            positionMs = spec.positionMs,
            durationMs = spec.durationMs,
            watched = spec.watched,
            updatedAt = spec.updatedAt,
            profileId = 1L,
        )
}
