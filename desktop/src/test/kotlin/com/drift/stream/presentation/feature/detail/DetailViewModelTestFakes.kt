package com.drift.stream.presentation.feature.detail

import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.EpisodeRef
import com.drift.stream.domain.model.LibraryItem
import com.drift.stream.domain.model.LibraryMetaSnapshot
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.MetaDetail
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.model.ProgressTarget
import com.drift.stream.domain.model.Video
import com.drift.stream.domain.model.WatchProgress
import com.drift.stream.domain.model.WatchlistEntry
import com.drift.stream.domain.repository.LibraryRepository
import com.drift.stream.domain.repository.MetaRepository
import com.drift.stream.domain.repository.MetaResult
import com.drift.stream.domain.repository.MetaSource
import com.drift.stream.domain.repository.ProgressRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

internal class FakeDetailMetaRepository : MetaRepository {
    var handler: suspend (String, String, Boolean) -> Outcome<MetaResult> = { _, _, _ ->
        Outcome.Failure(AppError.NotFound)
    }

    override suspend fun getMeta(
        type: String,
        id: String,
        forceRefresh: Boolean,
    ): Outcome<MetaResult> = handler(type, id, forceRefresh)
}

internal class FakeDetailLibraryRepository : LibraryRepository {
    val setStatusCalls = mutableListOf<Pair<LibraryMetaSnapshot, ListStatus?>>()
    var listStatusesFlow: Flow<Map<String, ListStatus>> = flowOf(emptyMap())

    override fun observeListStatuses(): Flow<Map<String, ListStatus>> = listStatusesFlow

    override fun observeWatchlist(): Flow<List<WatchlistEntry>> = MutableStateFlow(emptyList())

    override suspend fun getItem(metaId: String): LibraryItem? = null

    override suspend fun setStatus(
        snapshot: LibraryMetaSnapshot,
        status: ListStatus?,
    ) {
        setStatusCalls.add(snapshot to status)
    }

    override suspend fun ensureSnapshot(target: ProgressTarget) = Unit

    override suspend fun setStatusById(
        metaId: String,
        status: ListStatus?,
    ) = Unit
}

internal class FakeDetailProgressRepository : ProgressRepository {
    data class SetWatchedCall(
        val meta: MetaPreview,
        val episode: EpisodeRef,
        val watched: Boolean,
    )

    data class SetWatchedManyCall(
        val meta: MetaPreview,
        val episodes: List<EpisodeRef>,
        val watched: Boolean,
    )

    val setWatchedCalls = mutableListOf<SetWatchedCall>()
    val setWatchedManyCalls = mutableListOf<SetWatchedManyCall>()
    var progressFlowProvider: (String) -> Flow<Map<String, EpisodeProgress>> = { flowOf(emptyMap()) }

    override suspend fun get(key: String): WatchProgress? = null

    override suspend fun upsert(progress: WatchProgress) = Unit

    override fun observeContinueWatching(): Flow<List<ContinueWatchingItem>> = MutableStateFlow(emptyList())

    override suspend fun removeFromContinueWatching(metaId: String) = Unit

    override fun observeEpisodeProgress(metaId: String): Flow<Map<String, EpisodeProgress>> =
        progressFlowProvider(metaId)

    override suspend fun setWatched(
        meta: MetaPreview,
        episode: EpisodeRef,
        watched: Boolean,
    ) {
        setWatchedCalls.add(SetWatchedCall(meta, episode, watched))
    }

    override suspend fun setWatchedMany(
        meta: MetaPreview,
        episodes: List<EpisodeRef>,
        watched: Boolean,
    ) {
        setWatchedManyCalls.add(SetWatchedManyCall(meta, episodes, watched))
    }

    override suspend fun clearInProgress(metaId: String) = Unit

    override fun observeWatchedMovieIds(): Flow<Set<String>> = MutableStateFlow(emptySet())
}

internal class DetailTestHarness(
    val fixedTime: Long = 1_000_000L,
) {
    val metaRepository = FakeDetailMetaRepository()
    val libraryRepository = FakeDetailLibraryRepository()
    val progressRepository = FakeDetailProgressRepository()

    fun createViewModel(
        type: String = "movie",
        id: String = "m1",
        clock: () -> Long = { fixedTime },
    ): DetailViewModel =
        DetailViewModel(
            type = type,
            id = id,
            dependencies =
                DetailDependencies(
                    metaRepository = metaRepository,
                    libraryRepository = libraryRepository,
                    progressRepository = progressRepository,
                    clock = clock,
                ),
        )
}

internal fun testDetailMeta(
    id: String = "m1",
    type: String = "movie",
    trailers: List<String> = emptyList(),
    videos: List<Video> = emptyList(),
) = MetaDetail(
    id = id,
    type = type,
    name = "Test Title",
    poster = "https://poster.jpg",
    posterShape = PosterShape.POSTER,
    background = null,
    logo = null,
    description = "Description",
    releaseInfo = "2024",
    released = "2024-01-01",
    runtime = "120 min",
    imdbRating = "8.0",
    genres = listOf("Action"),
    cast = listOf("Actor"),
    directors = listOf("Director"),
    country = null,
    language = null,
    website = null,
    links = emptyList(),
    trailers = trailers,
    videos = videos,
    defaultVideoId = null,
)
