package com.drift.stream.presentation.poster

import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.EpisodeRef
import com.drift.stream.domain.model.LibraryItem
import com.drift.stream.domain.model.LibraryMetaSnapshot
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterMark
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.model.ProgressTarget
import com.drift.stream.domain.model.WatchProgress
import com.drift.stream.domain.model.WatchlistEntry
import com.drift.stream.domain.model.toLibrarySnapshot
import com.drift.stream.domain.repository.LibraryRepository
import com.drift.stream.domain.repository.ProgressRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PosterWatchlistControllerTest {
    @Test
    fun PW1_toggleRules_absentSetsPlanToWatch_planToWatchRemoves_otherAsksConfirm() =
        runTest {
            val library = FakeLibraryRepo()
            val progress = FakeProgressRepo()
            val controllerScope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob())
            val controller = PosterWatchlistController(library, progress, controllerScope)
            val movie = samplePreview("tt1", "Arrival")

            advanceUntilIdle()
            controller.toggle(movie)
            advanceUntilIdle()

            val expectedPlan: Pair<LibraryMetaSnapshot, ListStatus?> =
                movie.toLibrarySnapshot() to ListStatus.PLAN_TO_WATCH
            assertEquals(listOf(expectedPlan), library.setStatusCalls)
            assertNull(controller.state.value.confirmRemoveItem)

            controller.toggle(movie)
            advanceUntilIdle()

            assertNull(library.setStatusCalls.last().second)
            assertNull(controller.state.value.confirmRemoveItem)

            library.statuses.value = mapOf("tt1" to ListStatus.WATCHING)
            advanceUntilIdle()

            controller.toggle(movie)
            advanceUntilIdle()

            assertEquals(movie to ListStatus.WATCHING, controller.state.value.confirmRemoveItem)
            val callsBeforeConfirm = library.setStatusCalls.size

            controller.dismissRemoveDialog()
            advanceUntilIdle()
            assertNull(controller.state.value.confirmRemoveItem)
            assertEquals(callsBeforeConfirm, library.setStatusCalls.size)

            controller.toggle(movie)
            advanceUntilIdle()
            controller.confirmRemove(movie)
            advanceUntilIdle()

            assertNull(controller.state.value.confirmRemoveItem)
            assertEquals(callsBeforeConfirm + 1, library.setStatusCalls.size)
            assertNull(library.setStatusCalls.last().second)
            controllerScope.cancel()
        }

    @Test
    fun PW2_marks_followLibraryStatusesAndWatchedMovieFlows() =
        runTest {
            val library = FakeLibraryRepo()
            val progress = FakeProgressRepo()
            val controllerScope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob())
            val controller = PosterWatchlistController(library, progress, controllerScope)
            advanceUntilIdle()

            library.statuses.value =
                mapOf(
                    "s1" to ListStatus.COMPLETED,
                    "s2" to ListStatus.WATCHING,
                    "p1" to ListStatus.PLAN_TO_WATCH,
                )
            progress.watchedMovieIds.value = setOf("m1", "s2")
            advanceUntilIdle()

            val state = controller.state.value
            assertEquals(setOf("s1", "s2", "p1"), state.watchlistIds)
            assertEquals(PosterMark.WATCHED, state.posterMarks["s1"])
            assertEquals(PosterMark.WATCHED, state.posterMarks["s2"])
            assertEquals(PosterMark.WATCHED, state.posterMarks["m1"])
            assertTrue("p1" !in state.posterMarks)
            controllerScope.cancel()
        }

    private fun samplePreview(
        id: String,
        name: String,
    ): MetaPreview =
        MetaPreview(
            id = id,
            type = "movie",
            name = name,
            poster = null,
            posterShape = PosterShape.POSTER,
            background = null,
            logo = null,
            description = null,
            releaseInfo = "2016",
            imdbRating = "7.9",
            genres = emptyList(),
        )
}

private class FakeLibraryRepo : LibraryRepository {
    val statuses = MutableStateFlow<Map<String, ListStatus>>(emptyMap())
    val setStatusCalls = mutableListOf<Pair<LibraryMetaSnapshot, ListStatus?>>()

    override fun observeListStatuses(): Flow<Map<String, ListStatus>> = statuses

    override fun observeWatchlist(): Flow<List<WatchlistEntry>> = MutableStateFlow(emptyList())

    override suspend fun getItem(metaId: String): LibraryItem? = null

    override suspend fun setStatus(
        snapshot: LibraryMetaSnapshot,
        status: ListStatus?,
    ) {
        setStatusCalls.add(snapshot to status)
        statuses.value =
            if (status == null) {
                statuses.value - snapshot.id
            } else {
                statuses.value + (snapshot.id to status)
            }
    }

    override suspend fun ensureSnapshot(target: ProgressTarget) = Unit

    override suspend fun setStatusById(
        metaId: String,
        status: ListStatus?,
    ) = Unit
}

private class FakeProgressRepo : ProgressRepository {
    val watchedMovieIds = MutableStateFlow<Set<String>>(emptySet())

    override suspend fun get(key: String): WatchProgress? = null

    override suspend fun upsert(progress: WatchProgress) = Unit

    override fun observeContinueWatching(): Flow<List<ContinueWatchingItem>> = MutableStateFlow(emptyList())

    override suspend fun removeFromContinueWatching(metaId: String) = Unit

    override fun observeEpisodeProgress(metaId: String): Flow<Map<String, EpisodeProgress>> =
        MutableStateFlow(emptyMap())

    override suspend fun setWatched(
        metaId: String,
        episode: EpisodeRef,
        watched: Boolean,
        nowMs: Long,
    ) = Unit

    override suspend fun setWatchedMany(
        metaId: String,
        episodes: List<EpisodeRef>,
        watched: Boolean,
        nowMs: Long,
    ) = Unit

    override suspend fun clearInProgress(metaId: String) = Unit

    override fun observeWatchedMovieIds(): Flow<Set<String>> = watchedMovieIds
}
