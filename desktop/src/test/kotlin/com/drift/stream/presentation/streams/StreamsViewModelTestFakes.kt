package com.drift.stream.presentation.streams

import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.ManifestHints
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.ParsedStream
import com.drift.stream.domain.model.PlaybackCapabilities
import com.drift.stream.domain.model.ResourceSpec
import com.drift.stream.domain.model.SourceFingerprint
import com.drift.stream.domain.model.Stream
import com.drift.stream.domain.model.StreamKind
import com.drift.stream.domain.model.StreamSort
import com.drift.stream.domain.model.StreamSource
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.PlayerPrefsRepository
import com.drift.stream.domain.repository.SourceMemoryRepository
import com.drift.stream.domain.repository.StreamRepository
import com.drift.stream.domain.repository.StreamsState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

internal val defaultTestRequest =
    StreamsRequest(
        type = "movie",
        metaId = "tt123456",
        videoId = "tt123456",
        title = "Test Movie",
    )

internal fun createTestStreamAddon(
    id: String,
    name: String,
    transportUrl: String = "https://$id.com/manifest.json",
    types: List<String> = listOf("movie", "series"),
): Addon =
    Addon(
        transportUrl = transportUrl,
        manifest =
            AddonManifest(
                id = id,
                version = "1.0.0",
                name = name,
                description = "desc",
                logo = null,
                background = null,
                types = types,
                idPrefixes = null,
                resources = listOf(ResourceSpec(name = "stream", types = types, idPrefixes = null)),
                catalogs = emptyList(),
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

internal fun createTestParsedStream(
    key: String,
    kind: StreamKind = StreamKind.Direct,
    resolution: Int? = 1080,
    fileName: String? = null,
    addonKeys: List<String> = listOf("https://addon1.com/manifest.json"),
): ParsedStream {
    val source =
        when (kind) {
            StreamKind.Direct -> {
                StreamSource.Url("https://example.com/video.mp4", emptyMap())
            }

            StreamKind.Torrent -> {
                StreamSource.Torrent(
                    "0123456789abcdef0123456789abcdef01234567",
                    0,
                    listOf("udp://tracker.opentrackr.org:1337"),
                )
            }

            StreamKind.ExternalLink -> {
                StreamSource.External("https://example.com/video.mp4")
            }
        }
    return ParsedStream(
        key = key,
        stream =
            Stream(
                source = source,
                name = "Stream $key",
                description = null,
                subtitles = emptyList(),
                bingeGroup = null,
                notWebReady = false,
                videoSize = null,
                filename = null,
                videoHash = null,
            ),
        addonNames = listOf("Addon 1"),
        addonKeys = addonKeys,
        resolution = resolution,
        hdr = emptySet(),
        codec = null,
        sizeBytes = null,
        seeders = 10,
        kind = kind,
        needsHeaders = false,
        displayName = "Stream $key",
        fileName = fileName,
    )
}

internal data class StreamRepoCall(
    val type: String,
    val videoId: String,
    val forceRefresh: Boolean,
    val onlyAddons: Set<String>?,
)

internal class FakeStreamsRepository : StreamRepository {
    val calls = mutableListOf<StreamRepoCall>()
    private val queuedFlows = ArrayDeque<Flow<StreamsState>>()
    var handler: (StreamRepoCall) -> Flow<StreamsState> = {
        queuedFlows.removeFirstOrNull() ?: MutableSharedFlow()
    }

    fun stubFlows(vararg flows: Flow<StreamsState>) {
        queuedFlows.clear()
        queuedFlows.addAll(flows.toList())
    }

    override fun streams(
        type: String,
        videoId: String,
        forceRefresh: Boolean,
        onlyAddons: Set<String>?,
    ): Flow<StreamsState> {
        val call = StreamRepoCall(type, videoId, forceRefresh, onlyAddons)
        calls.add(call)
        return handler(call)
    }
}

internal class FakeStreamsAddonRepository : AddonRepository {
    val activeAddonsFlow = MutableStateFlow<List<Addon>>(emptyList())

    override fun observeAll(): Flow<List<Addon>> = activeAddonsFlow

    override fun observeEnabled(): Flow<List<Addon>> = activeAddonsFlow

    override fun observeActive(): Flow<List<Addon>> = activeAddonsFlow

    override fun observeHiddenSharedCount(): Flow<Int> = MutableStateFlow(0)

    override suspend fun get(transportUrl: String): Addon? = null

    override suspend fun fetchManifest(transportUrl: String): Outcome<AddonManifest> =
        Outcome.Failure(AppError.NotFound)

    override suspend fun install(transportUrl: String): Outcome<Addon> = Outcome.Failure(AppError.NotFound)

    override suspend fun refresh(transportUrl: String): Outcome<Addon> = Outcome.Failure(AppError.NotFound)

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

internal class FakeStreamsPlayerPrefsRepository : PlayerPrefsRepository {
    val quickPlayFlow = MutableStateFlow(false)
    val sortFlow = MutableStateFlow(StreamSort.BEST)
    val preferredLanguageFlow = MutableStateFlow<String?>(null)
    val preferredQualityFlow = MutableStateFlow<Int?>(null)
    val hideCamFlow = MutableStateFlow(false)
    val recordedSorts = mutableListOf<StreamSort>()

    override val quickPlay: Flow<Boolean> = quickPlayFlow
    override val sort: Flow<StreamSort> = sortFlow
    override val preferredLanguage: Flow<String?> = preferredLanguageFlow
    override val preferredQuality: Flow<Int?> = preferredQualityFlow
    override val hideCam: Flow<Boolean> = hideCamFlow

    override suspend fun setQuickPlay(enabled: Boolean) {
        quickPlayFlow.value = enabled
    }

    override suspend fun setSort(sort: StreamSort) {
        recordedSorts.add(sort)
        sortFlow.value = sort
    }

    override suspend fun setPreferredLanguage(code: String?) {
        preferredLanguageFlow.value = code
    }

    override suspend fun setPreferredQuality(quality: Int?) {
        preferredQualityFlow.value = quality
    }

    override suspend fun setHideCam(hideCam: Boolean) {
        hideCamFlow.value = hideCam
    }
}

internal class FakeStreamsSourceMemoryRepository : SourceMemoryRepository {
    val requestedKeys = mutableListOf<String>()
    var nextProvider: suspend (String) -> SourceFingerprint? = { entries[it] }
    private val entries = mutableMapOf<String, SourceFingerprint>()

    override suspend fun get(key: String): SourceFingerprint? {
        requestedKeys.add(key)
        return nextProvider(key)
    }

    override suspend fun remember(
        key: String,
        fingerprint: SourceFingerprint,
    ) {
        entries[key] = fingerprint
    }

    override suspend fun forget(key: String) {
        entries.remove(key)
    }
}

internal class StreamsViewModelTestHarness(
    val dispatcher: CoroutineDispatcher,
) {
    val streamRepository = FakeStreamsRepository()
    val addonRepository = FakeStreamsAddonRepository()
    val playerPrefsRepository = FakeStreamsPlayerPrefsRepository()
    val sourceMemoryRepository = FakeStreamsSourceMemoryRepository()

    fun createViewModel(
        capabilities: PlaybackCapabilities = PlaybackCapabilities(supportsTorrent = false),
    ): StreamsViewModel =
        StreamsViewModel(
            streamRepository = streamRepository,
            addonRepository = addonRepository,
            playerPrefsRepository = playerPrefsRepository,
            playbackCapabilities = capabilities,
            sourceMemoryRepository = sourceMemoryRepository,
            defaultDispatcher = dispatcher,
        )

    fun stubSingleEmission(state: StreamsState) {
        streamRepository.handler = { flowOf(state) }
    }
}
