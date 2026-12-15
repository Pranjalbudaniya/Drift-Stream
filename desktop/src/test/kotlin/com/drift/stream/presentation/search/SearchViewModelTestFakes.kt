package com.drift.stream.presentation.search

import com.drift.stream.data.remote.addon.AddonApi
import com.drift.stream.data.remote.addon.AddonRemoteDataSource
import com.drift.stream.data.remote.addon.DiscoverPageLoader
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.CatalogSpec
import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.EpisodeRef
import com.drift.stream.domain.model.ExtraSpec
import com.drift.stream.domain.model.LibraryItem
import com.drift.stream.domain.model.LibraryMetaSnapshot
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.ManifestHints
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.model.ProgressTarget
import com.drift.stream.domain.model.WatchProgress
import com.drift.stream.domain.model.WatchlistEntry
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.ContentPrefsRepository
import com.drift.stream.domain.repository.LibraryRepository
import com.drift.stream.domain.repository.ProgressRepository
import com.drift.stream.domain.repository.SearchHistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

internal class SearchViewModelHarness {
    val testDispatcher = StandardTestDispatcher()
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            explicitNulls = false
        }

    val addonRepository = FakeSearchAddonRepository()
    val contentPrefsRepository = FakeSearchContentPrefsRepository()
    val libraryRepository = FakeSearchLibraryRepository()
    val progressRepository = FakeSearchProgressRepository()
    val searchHistoryRepository = FakeSearchHistoryRepository()
    val catalogApi = FakeSearchCatalogApi()
    val loader =
        DiscoverPageLoader(
            remote = AddonRemoteDataSource(api = catalogApi, json = json, dispatcher = testDispatcher),
        )

    val searchMovieCatalog =
        CatalogSpec(
            type = "movie",
            id = "top",
            name = "Popular",
            extras = listOf(ExtraSpec("search", isRequired = false, options = emptyList())),
        )

    val searchSeriesCatalog =
        CatalogSpec(
            type = "series",
            id = "top",
            name = "Popular Series",
            extras = listOf(ExtraSpec("search", isRequired = false, options = emptyList())),
        )

    val standardAddon =
        sampleSearchAddon(
            transportUrl = "https://addon.com/manifest.json",
            name = "Addon",
            catalogs = listOf(searchMovieCatalog),
        )

    init {
        addonRepository.setAddons(listOf(standardAddon))
    }

    fun createViewModel(): SearchViewModel =
        SearchViewModel(
            repositories =
                SearchRepositories(
                    addonRepository = addonRepository,
                    contentPrefsRepository = contentPrefsRepository,
                    libraryRepository = libraryRepository,
                    progressRepository = progressRepository,
                    searchHistoryRepository = searchHistoryRepository,
                ),
            loader = loader,
            dispatcher = testDispatcher,
        )
}

internal class FakeSearchAddonRepository : AddonRepository {
    val allFlow = MutableStateFlow<List<Addon>>(emptyList())
    val activeFlow = MutableStateFlow<List<Addon>>(emptyList())

    fun setAddons(addons: List<Addon>) {
        allFlow.value = addons
        activeFlow.value = addons.filter { it.enabled }
    }

    override fun observeAll(): Flow<List<Addon>> = allFlow.asStateFlow()

    override fun observeEnabled(): Flow<List<Addon>> = activeFlow.asStateFlow()

    override fun observeActive(): Flow<List<Addon>> = activeFlow.asStateFlow()

    override fun observeHiddenSharedCount(): Flow<Int> = MutableStateFlow(0)

    override suspend fun get(transportUrl: String): Addon? = allFlow.value.find { it.transportUrl == transportUrl }

    override suspend fun fetchManifest(transportUrl: String): Outcome<AddonManifest> =
        throw UnsupportedOperationException()

    override suspend fun install(transportUrl: String): Outcome<Addon> = throw UnsupportedOperationException()

    override suspend fun refresh(transportUrl: String): Outcome<Addon> = throw UnsupportedOperationException()

    override suspend fun remove(transportUrl: String) = Unit

    override suspend fun setEnabled(
        transportUrl: String,
        enabled: Boolean,
    ) = Unit

    override suspend fun move(
        transportUrl: String,
        toPosition: Int,
    ) = Unit

    override suspend fun setShared(
        transportUrl: String,
        shared: Boolean,
    ): Outcome<Unit> = Outcome.Success(Unit)

    override suspend fun setSharedEnabled(
        ownerProfileId: Long,
        transportUrl: String,
        enabled: Boolean,
    ) = Unit
}

internal class FakeSearchContentPrefsRepository : ContentPrefsRepository {
    val familyModeFlow = MutableStateFlow(false)
    override val familyMode: Flow<Boolean> = familyModeFlow.asStateFlow()

    override suspend fun setFamilyMode(enabled: Boolean) {
        familyModeFlow.value = enabled
    }
}

internal class FakeSearchLibraryRepository : LibraryRepository {
    val listStatusesFlow = MutableStateFlow<Map<String, ListStatus>>(emptyMap())

    override fun observeListStatuses(): Flow<Map<String, ListStatus>> = listStatusesFlow.asStateFlow()

    override fun observeWatchlist(): Flow<List<WatchlistEntry>> = MutableStateFlow(emptyList())

    override suspend fun getItem(metaId: String): LibraryItem? = null

    override suspend fun setStatus(
        snapshot: LibraryMetaSnapshot,
        status: ListStatus?,
    ) {
        val updated = listStatusesFlow.value.toMutableMap()
        if (status == null) {
            updated.remove(snapshot.id)
        } else {
            updated[snapshot.id] = status
        }
        listStatusesFlow.value = updated
    }

    override suspend fun ensureSnapshot(target: ProgressTarget) = Unit

    override suspend fun setStatusById(
        metaId: String,
        status: ListStatus?,
    ) = Unit
}

internal class FakeSearchProgressRepository : ProgressRepository {
    val watchedMovieIdsFlow = MutableStateFlow<Set<String>>(emptySet())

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

    override fun observeWatchedMovieIds(): Flow<Set<String>> = watchedMovieIdsFlow.asStateFlow()
}

internal class FakeSearchHistoryRepository : SearchHistoryRepository {
    val historyFlow = MutableStateFlow<List<String>>(emptyList())
    val savedQueries = mutableListOf<String>()
    val removedQueries = mutableListOf<String>()
    var clearCount = 0

    override fun observeHistory(): Flow<List<String>> = historyFlow.asStateFlow()

    override suspend fun save(query: String) {
        savedQueries.add(query)
    }

    override suspend fun remove(query: String) {
        removedQueries.add(query)
    }

    override suspend fun clear() {
        clearCount += 1
    }
}

internal class FakeSearchCatalogApi : AddonApi {
    val urls = mutableListOf<String>()
    var onGet: suspend (String) -> JsonElement = {
        sampleSearchCatalogJson(listOf(sampleSearchMeta("1")))
    }

    override suspend fun get(url: String): JsonElement {
        urls.add(url)
        return onGet(url)
    }
}

internal fun sampleSearchAddon(
    transportUrl: String,
    name: String = "Addon",
    catalogs: List<CatalogSpec>,
): Addon =
    Addon(
        transportUrl = transportUrl,
        manifest =
            AddonManifest(
                id = "id.$name",
                version = "1.0.0",
                name = name,
                description = "",
                logo = null,
                background = null,
                types = catalogs.map { it.type }.distinct(),
                idPrefixes = null,
                resources = emptyList(),
                catalogs = catalogs,
                behaviorHints =
                    ManifestHints(
                        adult = false,
                        p2p = false,
                        configurable = false,
                        configurationRequired = false,
                    ),
            ),
        enabled = true,
        position = 0,
        source = AddonSource.LOCAL,
        installedAt = 0L,
    )

internal fun sampleSearchMeta(
    id: String,
    name: String = "Title $id",
    genres: List<String> = emptyList(),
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
        releaseInfo = null,
        imdbRating = null,
        genres = genres,
    )

internal fun sampleSearchCatalogJson(items: List<MetaPreview>): JsonElement =
    buildJsonObject {
        putJsonArray("metas") {
            for (item in items) {
                add(
                    buildJsonObject {
                        put("id", item.id)
                        put("type", item.type)
                        put("name", item.name)
                        if (item.genres.isNotEmpty()) {
                            putJsonArray("genres") {
                                for (genre in item.genres) {
                                    add(JsonPrimitive(genre))
                                }
                            }
                        }
                    },
                )
            }
        }
    }
