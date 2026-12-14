package com.drift.stream.presentation.discover

import com.drift.stream.data.remote.addon.AddonApi
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.CatalogSpec
import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.EpisodeRef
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

internal class FakeDiscoverAddonRepository : AddonRepository {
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

internal class FakeDiscoverContentPrefsRepository : ContentPrefsRepository {
    val familyModeFlow = MutableStateFlow(false)
    override val familyMode: Flow<Boolean> = familyModeFlow.asStateFlow()

    override suspend fun setFamilyMode(enabled: Boolean) {
        familyModeFlow.value = enabled
    }
}

internal class FakeDiscoverLibraryRepository : LibraryRepository {
    val listStatusesFlow = MutableStateFlow<Map<String, ListStatus>>(emptyMap())
    val setStatusCalls = mutableListOf<Pair<LibraryMetaSnapshot, ListStatus?>>()

    override fun observeListStatuses(): Flow<Map<String, ListStatus>> = listStatusesFlow.asStateFlow()

    override fun observeWatchlist(): Flow<List<WatchlistEntry>> = MutableStateFlow(emptyList())

    override suspend fun getItem(metaId: String): LibraryItem? = null

    override suspend fun setStatus(
        snapshot: LibraryMetaSnapshot,
        status: ListStatus?,
    ) {
        setStatusCalls.add(snapshot to status)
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

internal class FakeDiscoverProgressRepository : ProgressRepository {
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

internal class FakeDiscoverCatalogApi : AddonApi {
    val urls = mutableListOf<String>()
    var onGet: suspend (String) -> JsonElement = {
        buildJsonObject { putJsonArray("metas") {} }
    }

    fun skipCalls(): List<String> = urls.filter { "skip=" in it }

    fun nonSkipCalls(): List<String> = urls.filter { "skip=" !in it }

    override suspend fun get(url: String): JsonElement {
        urls.add(url)
        return onGet(url)
    }
}

internal fun sampleDiscoverAddon(
    transportUrl: String,
    name: String = "Test Addon",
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

internal fun sampleDiscoverMeta(
    id: String,
    name: String = "Title $id",
    type: String = "movie",
): MetaPreview =
    MetaPreview(
        id = id,
        type = type,
        name = name,
        poster = null,
        posterShape = PosterShape.POSTER,
        background = null,
        logo = null,
        description = null,
        releaseInfo = null,
        imdbRating = null,
        genres = emptyList(),
    )

internal fun sampleCatalogJson(items: List<MetaPreview>): JsonElement =
    buildJsonObject {
        putJsonArray("metas") {
            for (item in items) {
                add(
                    buildJsonObject {
                        put("id", item.id)
                        put("type", item.type)
                        put("name", item.name)
                    },
                )
            }
        }
    }
