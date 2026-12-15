package com.drift.stream.data.repository

import com.drift.stream.data.download.DownloadRepositoryImpl
import com.drift.stream.data.local.db.DB_FILE_NAME
import com.drift.stream.data.local.db.DriftDatabase
import com.drift.stream.data.local.db.RoomTransactionRunner
import com.drift.stream.data.local.db.createDriftDatabase
import com.drift.stream.data.local.db.entity.ProfileEntity
import com.drift.stream.data.profile.ActiveProfileHolder
import com.drift.stream.data.profile.ProfileRepositoryImpl
import com.drift.stream.data.remote.addon.AddonApi
import com.drift.stream.data.remote.addon.AddonRemoteDataSource
import com.drift.stream.domain.model.DownloadItem
import com.drift.stream.domain.model.DownloadKind
import com.drift.stream.domain.model.DownloadSource
import com.drift.stream.domain.model.DownloadState
import com.drift.stream.domain.model.EpisodeRef
import com.drift.stream.domain.model.LibraryMetaSnapshot
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.MetaCacheEntry
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.model.WatchProgress
import com.drift.stream.testutil.FakeContentPrefsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun RP1_libraryRepository_readsAndWritesForTheActiveProfile() =
        runTest {
            val env = createTestEnv(StandardTestDispatcher(testScheduler))
            try {
                env.bootstrapOwnerAndGuest()
                env.activeProfile.setActive(1L)

                val movie = LibraryMetaSnapshot(id = "tt1", type = "movie", name = "First Movie", poster = "p1")
                env.library.setStatus(movie, ListStatus.WATCHING)
                assertEquals(ListStatus.WATCHING, env.library.getItem("tt1")?.status)
                assertEquals(mapOf("tt1" to ListStatus.WATCHING), env.library.observeListStatuses().first())
                assertEquals(
                    listOf("tt1"),
                    env.library
                        .observeWatchlist()
                        .first()
                        .map { it.metaId },
                )

                env.library.setStatus(movie, null)
                assertFalse(env.library.getItem("tt1")?.inWatchlist ?: true)
                assertTrue(
                    env.library
                        .observeWatchlist()
                        .first()
                        .isEmpty(),
                )

                assertDownloadRoundTrip(env.downloads)
                assertSearchHistoryCap(env.searchHistory)
                assertMetaCacheAndProgress(env)
            } finally {
                env.db.close()
            }
        }

    @Test
    fun RP2_switchingTheActiveProfile_switchesTheFlow() =
        runTest {
            val env = createTestEnv(StandardTestDispatcher(testScheduler))
            try {
                val guestId = env.bootstrapOwnerAndGuest()
                env.activeProfile.setActive(1L)
                env.library.setStatus(LibraryMetaSnapshot("tt100", "movie", "Owner Movie"), ListStatus.PLAN_TO_WATCH)
                env.progress.upsert(inProgress("tt100", "Owner Episode", positionMs = 90_000L, updatedAt = 100L))
                assertTrue(env.addons.install("https://addon-one.example") is Outcome.Success)

                env.activeProfile.setActive(guestId)
                env.library.setStatus(LibraryMetaSnapshot("tt200", "series", "Guest Series"), ListStatus.COMPLETED)
                env.progress.upsert(inProgress("tt200", "Guest Ep", positionMs = 120_000L, updatedAt = 200L))
                assertTrue(env.addons.install("https://addon-two.example") is Outcome.Success)

                assertEquals(mapOf("tt200" to ListStatus.COMPLETED), env.library.observeListStatuses().first())
                assertEquals(
                    listOf("tt200"),
                    env.progress
                        .observeContinueWatching()
                        .first()
                        .map { it.metaId },
                )
                assertEquals(
                    listOf("https://addon-two.example/"),
                    env.addons
                        .observeAll()
                        .first()
                        .map { it.transportUrl },
                )

                assertTrue(env.activeProfile.setActive(1L))
                assertEquals(mapOf("tt100" to ListStatus.PLAN_TO_WATCH), env.library.observeListStatuses().first())
                assertEquals(
                    listOf("tt100"),
                    env.progress
                        .observeContinueWatching()
                        .first()
                        .map { it.metaId },
                )
                assertEquals(
                    listOf("https://addon-one.example/"),
                    env.addons
                        .observeAll()
                        .first()
                        .map { it.transportUrl },
                )
            } finally {
                env.db.close()
            }
        }

    private suspend fun assertDownloadRoundTrip(downloads: DownloadRepositoryImpl) {
        val headers = mapOf("Authorization" to "Bearer abc\"123", "X-Custom" to "a:b\\c")
        val trackers = listOf("udp://tracker.example:6969/announce?a=1&b=2", "http://backup.test/ann")
        val httpItem =
            sampleDownload(
                id = "dl-http",
                source = DownloadSource.Http(url = "https://cdn.example/video.mp4", headers = headers),
                kind = DownloadKind.HTTP,
            )
        val torrentItem =
            sampleDownload(
                id = "dl-torrent",
                source = DownloadSource.Torrent(infoHash = "deadbeef", trackers = trackers, fileIdx = 2),
                kind = DownloadKind.TORRENT,
            )
        downloads.insert(httpItem)
        downloads.insert(torrentItem)

        val loadedHttp = downloads.get("dl-http")?.source as? DownloadSource.Http
        val loadedTorrent = downloads.get("dl-torrent")?.source as? DownloadSource.Torrent
        assertEquals(headers, loadedHttp?.headers)
        assertEquals(trackers, loadedTorrent?.trackers)
        assertEquals(2, loadedTorrent?.fileIdx)
    }

    private suspend fun assertSearchHistoryCap(searchHistory: SearchHistoryRepositoryImpl) {
        searchHistory.save("a")
        assertTrue(searchHistory.observeHistory().first().isEmpty())

        for (index in 1..25) {
            searchHistory.save("  query   $index ")
        }
        val history = searchHistory.observeHistory().first()
        assertEquals(20, history.size)
        assertEquals("query 25", history.first())
    }

    private suspend fun assertMetaCacheAndProgress(env: TestEnv) {
        env.metaCache.put(MetaCacheEntry("m1", "{\"id\":\"m1\"}", fetchedAt = 10L))
        env.metaCache.put(MetaCacheEntry("m2", "{\"id\":\"m2\"}", fetchedAt = 20L))
        env.metaCache.trimTo(1)
        assertNotNull(env.metaCache.get("m2"))

        env.progress.setWatched(
            meta =
                MetaPreview(
                    id = "tt9",
                    type = "movie",
                    name = "Movie 9",
                    poster = null,
                    posterShape = PosterShape.POSTER,
                    background = null,
                    logo = null,
                    description = null,
                    releaseInfo = null,
                    imdbRating = null,
                    genres = emptyList(),
                ),
            episode = EpisodeRef(videoId = "tt9", type = "movie"),
            watched = true,
        )
        assertTrue("tt9" in env.progress.observeWatchedMovieIds().first())
        assertEquals(
            1,
            env.history
                .observeHistory()
                .first()
                .size,
        )
    }

    private fun createTestEnv(dispatcher: CoroutineDispatcher): TestEnv {
        val db = createDriftDatabase(tempFolder.newFolder("repo").resolve(DB_FILE_NAME), dispatcher)
        var tick = 1_000L
        return TestEnv(
            db = db,
            dispatcher = dispatcher,
            clock = { ++tick },
        )
    }
}

private class TestEnv(
    val db: DriftDatabase,
    dispatcher: CoroutineDispatcher,
    clock: () -> Long,
) {
    private val tx = RoomTransactionRunner(db)
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            explicitNulls = false
        }
    private val remoteDataSource = AddonRemoteDataSource(StubManifestApi(), json, dispatcher)
    val activeProfile = ActiveProfileHolder(db.profileDao(), dispatcher)
    val profiles = ProfileRepositoryImpl(db, tx, dispatcher, activeProfile, clock)
    val library = LibraryRepositoryImpl(db.libraryDao(), tx, activeProfile, dispatcher, clock)
    val progress = ProgressRepositoryImpl(db.progressDao(), db.libraryDao(), tx, activeProfile, dispatcher, clock)
    val history = HistoryRepositoryImpl(db.progressDao(), activeProfile, dispatcher)
    val searchHistory = SearchHistoryRepositoryImpl(db.searchHistoryDao(), activeProfile, dispatcher, clock)
    private val contentPrefs = FakeContentPrefsRepository()
    val addons =
        AddonRepositoryImpl(
            queryDelegate = AddonQueryDelegate(db, activeProfile, remoteDataSource, json, contentPrefs, dispatcher),
            transactionRunner = tx,
        )
    val downloads = DownloadRepositoryImpl(db.downloadDao(), activeProfile, dispatcher)
    val metaCache = MetaCacheRepositoryImpl(db.metaCacheDao(), dispatcher)

    suspend fun bootstrapOwnerAndGuest(): Long {
        profiles.ensureOwnerProfile()
        return db.profileDao().insert(
            ProfileEntity(
                name = "Guest",
                avatarColor = 1,
                avatarEmoji = null,
                isOwner = false,
                needsSetup = false,
                pinHash = null,
                pinSalt = null,
                pinIterations = null,
                createdAt = 100L,
                lastUsedAt = 100L,
                sortOrder = 1,
            ),
        )
    }
}

private fun inProgress(
    metaId: String,
    videoId: String,
    positionMs: Long,
    updatedAt: Long,
): WatchProgress =
    WatchProgress(
        key = "$metaId|$videoId",
        metaId = metaId,
        videoId = videoId,
        type = "movie",
        positionMs = positionMs,
        durationMs = 100_000L,
        watched = false,
        updatedAt = updatedAt,
    )

private class StubManifestApi : AddonApi {
    override suspend fun get(url: String): JsonElement =
        buildJsonObject {
            put("id", "org.stub.${url.hashCode()}")
            put("name", "Stub Addon")
            put("version", "1.0.0")
            putJsonArray("resources") { add(JsonPrimitive("catalog")) }
            putJsonArray("types") { add(JsonPrimitive("movie")) }
        }
}

private fun sampleDownload(
    id: String,
    source: DownloadSource,
    kind: DownloadKind,
): DownloadItem =
    DownloadItem(
        id = id,
        kind = kind,
        source = source,
        metaId = "tt1",
        type = "movie",
        title = "Sample",
        videoId = "tt1",
        fileName = "sample.mp4",
        state = DownloadState.QUEUED,
        createdAt = 100L,
        updatedAt = 100L,
        profileId = 1L,
    )
