package com.drift.stream.data.repository

import com.drift.stream.data.remote.addon.AddonRemoteDataSource
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.ParsedStream
import com.drift.stream.domain.model.Stream
import com.drift.stream.domain.model.supports
import com.drift.stream.domain.repository.AddonFailure
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.ContentPrefsRepository
import com.drift.stream.domain.repository.StreamRepository
import com.drift.stream.domain.repository.StreamsState
import com.drift.stream.domain.usecase.StreamOrdering
import com.drift.stream.domain.usecase.StreamParsing
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

class StreamRepositoryImpl(
    private val addonRepository: AddonRepository,
    private val remoteDataSource: AddonRemoteDataSource,
    private val contentPrefsRepository: ContentPrefsRepository,
    private val ioDispatcher: CoroutineDispatcher,
    private val defaultDispatcher: CoroutineDispatcher,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : StreamRepository {
    private data class AddonCacheKey(
        val transportUrl: String,
        val type: String,
        val videoId: String,
    )

    private data class AddonCacheEntry(
        val items: List<ParsedStream>,
        val timestamp: Long,
    )

    private data class StreamQueryRequest(
        val matching: List<Addon>,
        val type: String,
        val videoId: String,
        val forceRefresh: Boolean,
        val onlyAddons: Set<String>?,
    )

    private data class QueryLaunchContext(
        val type: String,
        val videoId: String,
        val semaphore: Semaphore,
        val mutex: Mutex,
        val accumulator: StreamAccumulator,
    )

    private val addonCache = ConcurrentHashMap<AddonCacheKey, AddonCacheEntry>()

    override fun streams(
        type: String,
        videoId: String,
        forceRefresh: Boolean,
        onlyAddons: Set<String>?,
    ): Flow<StreamsState> =
        channelFlow {
            val matching = resolveMatchingAddons(type, videoId, onlyAddons)
            if (matching.isEmpty()) {
                send(StreamsState(emptyList(), answered = 0, total = 0, failures = emptyList(), done = true))
                return@channelFlow
            }

            executeStreamRequests(
                StreamQueryRequest(
                    matching = matching,
                    type = type,
                    videoId = videoId,
                    forceRefresh = forceRefresh,
                    onlyAddons = onlyAddons,
                ),
            )
        }

    private suspend fun resolveMatchingAddons(
        type: String,
        videoId: String,
        onlyAddons: Set<String>?,
    ): List<Addon> {
        val activeAddons = withContext(ioDispatcher) { addonRepository.observeActive().first() }
        return activeAddons.filter { addon ->
            addon.manifest.supports("stream", type, videoId) &&
                (onlyAddons == null || addon.transportUrl in onlyAddons)
        }
    }

    private suspend fun ProducerScope<StreamsState>.executeStreamRequests(request: StreamQueryRequest) {
        val familyMode = withContext(ioDispatcher) { contentPrefsRepository.familyMode.first() }
        val accumulator = StreamAccumulator(total = request.matching.size, familyMode = familyMode)
        val toQuery = partitionCachedAddons(request, accumulator)

        send(accumulator.buildState())
        if (toQuery.isEmpty()) {
            return
        }

        val context =
            QueryLaunchContext(
                type = request.type,
                videoId = request.videoId,
                semaphore = Semaphore(MAX_PARALLEL_REQUESTS),
                mutex = Mutex(),
                accumulator = accumulator,
            )
        for (addon in toQuery) {
            launchAddonQuery(addon, context)
        }
    }

    private fun partitionCachedAddons(
        request: StreamQueryRequest,
        accumulator: StreamAccumulator,
    ): List<Addon> {
        val toQuery = mutableListOf<Addon>()
        val now = clock()
        for (addon in request.matching) {
            val shouldBypass =
                request.forceRefresh || (request.onlyAddons != null && addon.transportUrl in request.onlyAddons)
            val entry =
                if (!shouldBypass) {
                    addonCache[AddonCacheKey(addon.transportUrl, request.type, request.videoId)]
                } else {
                    null
                }
            if (entry != null && (now - entry.timestamp < CACHE_DURATION_MS)) {
                accumulator.recordCached(entry.items)
            } else {
                toQuery.add(addon)
            }
        }
        return toQuery
    }

    private fun ProducerScope<StreamsState>.launchAddonQuery(
        addon: Addon,
        context: QueryLaunchContext,
    ) {
        launch(ioDispatcher) {
            val result = queryAddonWithTimeout(addon.transportUrl, context.type, context.videoId, context.semaphore)
            val updatedState =
                context.mutex.withLock {
                    withContext(defaultDispatcher) {
                        val parsed = context.accumulator.recordResult(addon.manifest.name, addon.transportUrl, result)
                        if (parsed.isNotEmpty()) {
                            addonCache[AddonCacheKey(addon.transportUrl, context.type, context.videoId)] =
                                AddonCacheEntry(parsed, clock())
                        }
                        context.accumulator.buildState()
                    }
                }
            send(updatedState)
        }
    }

    private suspend fun queryAddonWithTimeout(
        transportUrl: String,
        type: String,
        videoId: String,
        semaphore: Semaphore,
    ): Outcome<List<Stream>> =
        semaphore.withPermit {
            withTimeoutOrNull(ADDON_TIMEOUT_MS) {
                remoteDataSource.streams(transportUrl, type, videoId)
            } ?: Outcome.Failure(AppError.Timeout)
        }

    private class StreamAccumulator(
        private val total: Int,
        private val familyMode: Boolean,
    ) {
        private var answeredCount = 0
        private val allItems = mutableListOf<ParsedStream>()
        private val allFailures = mutableListOf<AddonFailure>()

        fun recordCached(items: List<ParsedStream>) {
            answeredCount++
            val filtered = if (familyMode) items.filter { StreamOrdering.isFamilySafe(it.stream) } else items
            allItems.addAll(filtered)
        }

        fun recordResult(
            addonName: String,
            transportUrl: String,
            result: Outcome<List<Stream>>,
        ): List<ParsedStream> {
            answeredCount++
            return when (result) {
                is Outcome.Success -> {
                    val parsed =
                        result.value
                            .filter { if (familyMode) StreamOrdering.isFamilySafe(it) else true }
                            .mapNotNull { StreamParsing.parse(it, addonName, transportUrl) }
                    allItems.addAll(parsed)
                    parsed
                }

                is Outcome.Failure -> {
                    allFailures.add(AddonFailure(addonName, result.error, transportUrl))
                    emptyList()
                }
            }
        }

        fun buildState(): StreamsState {
            val dedupedSorted = StreamOrdering.sort(StreamOrdering.dedupe(allItems))
            return StreamsState(
                items = dedupedSorted,
                answered = answeredCount,
                total = total,
                failures = allFailures.toList(),
                done = answeredCount == total,
            )
        }
    }

    companion object {
        private const val ADDON_TIMEOUT_MS = 15_000L
        private const val MAX_PARALLEL_REQUESTS = 4
        private const val CACHE_DURATION_MS = 2 * 60 * 1000L
    }
}
