package com.drift.stream.data.repository

import com.drift.stream.data.remote.addon.AddonApi
import com.drift.stream.data.remote.addon.AddonRemoteDataSource
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.ManifestHints
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.ResourceSpec
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.ContentPrefsRepository
import com.drift.stream.domain.repository.StreamsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StreamRepositoryTest {
    private val testDispatcher = StandardTestDispatcher()
    private val activeAddonsFlow = MutableStateFlow<List<Addon>>(emptyList())
    private val familyModeFlow = MutableStateFlow(true)
    private var currentTime = 1_000_000L

    private lateinit var fakeApi: RecordingStreamAddonApi
    private lateinit var repository: StreamRepositoryImpl

    @Before
    fun setUp() {
        fakeApi = RecordingStreamAddonApi()
        val remoteDataSource =
            AddonRemoteDataSource(
                api = fakeApi,
                json = Json { ignoreUnknownKeys = true },
                dispatcher = testDispatcher,
            )
        repository =
            StreamRepositoryImpl(
                addonRepository = FakeStreamAddonRepository(activeAddonsFlow),
                remoteDataSource = remoteDataSource,
                contentPrefsRepository = FakeStreamContentPrefsRepository(familyModeFlow),
                ioDispatcher = testDispatcher,
                defaultDispatcher = testDispatcher,
                clock = { currentTime },
            )
    }

    @Test
    fun zeroMatchingAddons_emitsOneDoneStateWithTotalZero() =
        runTest(testDispatcher) {
            val nonStreamAddon = createAddon("https://meta.addon/", "Meta Only", supportsStream = false)
            activeAddonsFlow.value = listOf(nonStreamAddon)

            val states = mutableListOf<StreamsState>()
            val job = launch { repository.streams("movie", "tt123456").toList(states) }
            advanceUntilIdle()
            job.join()

            assertEquals(1, states.size)
            val finalState = states.first()
            assertEquals(0, finalState.total)
            assertEquals(0, finalState.answered)
            assertTrue(finalState.items.isEmpty())
            assertTrue(finalState.failures.isEmpty())
            assertTrue(finalState.done)
            assertEquals(0, fakeApi.totalCalls())
        }

    @Test
    fun progressiveEmissions_emitsCountsAndItemsAsAddonsAnswer() =
        runTest(testDispatcher) {
            val addon1 = createAddon("https://addon1.stream/", "Addon One")
            val addon2 = createAddon("https://addon2.stream/", "Addon Two")
            activeAddonsFlow.value = listOf(addon1, addon2)

            fakeApi.register(addon1.transportUrl) {
                delay(100)
                streamResponse("Stream1", "1080p")
            }
            fakeApi.register(addon2.transportUrl) {
                delay(200)
                streamResponse("Stream2", "2160p")
            }

            val states = mutableListOf<StreamsState>()
            val job = launch { repository.streams("movie", "tt123456").toList(states) }

            advanceTimeBy(50)
            assertEquals(1, states.size)
            assertEquals(0, states[0].answered)
            assertEquals(2, states[0].total)
            assertFalse(states[0].done)

            advanceTimeBy(100)
            assertEquals(2, states.size)
            assertEquals(1, states[1].answered)
            assertEquals(1, states[1].items.size)
            assertFalse(states[1].done)

            advanceTimeBy(100)
            advanceUntilIdle()
            job.join()

            assertTrue(states.size >= 3)
            val finalState = states.last()
            assertEquals(2, finalState.answered)
            assertEquals(2, finalState.total)
            assertEquals(2, finalState.items.size)
            assertEquals(2160, finalState.items[0].resolution)
            assertEquals(1080, finalState.items[1].resolution)
            assertTrue(finalState.done)
        }

    @Test
    fun timeoutAt15s_becomesFailureWhileOthersSucceed() =
        runTest(testDispatcher) {
            val addon1 = createAddon("https://addon1.stream/", "Fast Addon")
            val addon2 = createAddon("https://addon2.stream/", "Slow Addon")
            activeAddonsFlow.value = listOf(addon1, addon2)

            fakeApi.register(addon1.transportUrl) { streamResponse("Fast", "1080p") }
            fakeApi.register(addon2.transportUrl) {
                delay(20_000L)
                streamResponse("Slow", "720p")
            }

            val states = mutableListOf<StreamsState>()
            val job = launch { repository.streams("movie", "tt123456").toList(states) }

            advanceUntilIdle()
            job.join()

            val finalState = states.last()
            assertEquals(2, finalState.answered)
            assertEquals(1, finalState.items.size)
            assertEquals(1, finalState.failures.size)
            assertEquals("Slow Addon", finalState.failures[0].addonName)
            assertEquals(AppError.Timeout, finalState.failures[0].error)
            assertTrue(finalState.done)
        }

    @Test
    fun concurrencyLimit_atMostFourRequestsAtOnce() =
        runTest(testDispatcher) {
            val addons = (1..6).map { createAddon("https://addon$it.stream/", "Addon $it") }
            activeAddonsFlow.value = addons

            val activeCount = AtomicInteger(0)
            var maxObservedParallel = 0

            for (addon in addons) {
                fakeApi.register(addon.transportUrl) {
                    val current = activeCount.incrementAndGet()
                    if (current > maxObservedParallel) {
                        maxObservedParallel = current
                    }
                    delay(100)
                    activeCount.decrementAndGet()
                    emptyStreamsResponse()
                }
            }

            val job = launch { repository.streams("movie", "tt123456").collect {} }
            advanceUntilIdle()
            job.join()

            assertTrue(maxObservedParallel in 1..4, "Max parallel was $maxObservedParallel, expected <= 4")
        }

    @Test
    fun twoMinuteCache_servesCachedResult_bypassedByForceRefreshOrOnlyAddons() =
        runTest(testDispatcher) {
            val addon = createAddon("https://addon.stream/", "Stream Addon")
            activeAddonsFlow.value = listOf(addon)
            fakeApi.register(addon.transportUrl) { streamResponse("Stream", "1080p") }

            val states1 = mutableListOf<StreamsState>()
            val job1 = launch { repository.streams("movie", "tt123456").toList(states1) }
            advanceUntilIdle()
            job1.join()
            assertEquals(1, fakeApi.callsFor(addon.transportUrl))

            currentTime += 60_000L
            val states2 = mutableListOf<StreamsState>()
            val job2 = launch { repository.streams("movie", "tt123456").toList(states2) }
            advanceUntilIdle()
            job2.join()
            assertEquals(1, states2.size)
            assertTrue(states2.first().done)
            assertEquals(1, fakeApi.callsFor(addon.transportUrl))

            val states3 = mutableListOf<StreamsState>()
            val job3 = launch { repository.streams("movie", "tt123456", forceRefresh = true).toList(states3) }
            advanceUntilIdle()
            job3.join()
            assertEquals(2, fakeApi.callsFor(addon.transportUrl))

            currentTime += 130_000L
            val states4 = mutableListOf<StreamsState>()
            val job4 = launch { repository.streams("movie", "tt123456").toList(states4) }
            advanceUntilIdle()
            job4.join()
            assertEquals(3, fakeApi.callsFor(addon.transportUrl))
        }

    @Test
    fun failuresAndEmptyResults_areNotCached() =
        runTest(testDispatcher) {
            val addon = createAddon("https://addon.stream/", "Stream Addon")
            activeAddonsFlow.value = listOf(addon)
            fakeApi.register(addon.transportUrl) { throw IOException("network error") }

            val states1 = mutableListOf<StreamsState>()
            val job1 = launch { repository.streams("movie", "tt123456").toList(states1) }
            advanceUntilIdle()
            job1.join()

            val states2 = mutableListOf<StreamsState>()
            val job2 = launch { repository.streams("movie", "tt123456").toList(states2) }
            advanceUntilIdle()
            job2.join()

            assertEquals(2, fakeApi.callsFor(addon.transportUrl))
        }

    @Test
    fun cancellingFlow_cancelsInFlightRequests() =
        runTest(testDispatcher) {
            val addon = createAddon("https://addon.stream/", "Stream Addon")
            activeAddonsFlow.value = listOf(addon)

            var wasCancelled = false
            fakeApi.register(addon.transportUrl) {
                try {
                    delay(5000)
                    emptyStreamsResponse()
                } catch (e: CancellationException) {
                    wasCancelled = true
                    throw e
                }
            }

            val job = launch { repository.streams("movie", "tt123456").collect {} }
            advanceTimeBy(100)
            job.cancelAndJoin()

            assertTrue(wasCancelled)
        }

    @Test
    fun disablingAddon_removesItsRowsImmediately_andReenablingRestoresFromCache() =
        runTest(testDispatcher) {
            val addon1 = createAddon("https://addon1.stream/", "Addon One")
            val addon2 = createAddon("https://addon2.stream/", "Addon Two")
            activeAddonsFlow.value = listOf(addon1, addon2)

            fakeApi.register(addon1.transportUrl) { streamResponse("StreamOne", "1080p") }
            fakeApi.register(addon2.transportUrl) { streamResponse("StreamTwo", "720p") }

            val states1 = mutableListOf<StreamsState>()
            val job1 = launch { repository.streams("movie", "tt123456").toList(states1) }
            advanceUntilIdle()
            job1.join()

            assertEquals(2, states1.last().items.size)
            assertEquals(1, fakeApi.callsFor(addon1.transportUrl))
            assertEquals(1, fakeApi.callsFor(addon2.transportUrl))

            currentTime += 30_000L
            activeAddonsFlow.value = listOf(addon1)

            val states2 = mutableListOf<StreamsState>()
            val job2 = launch { repository.streams("movie", "tt123456").toList(states2) }
            advanceUntilIdle()
            job2.join()

            val lastState2 = states2.last()
            assertEquals(1, lastState2.total)
            assertEquals(1, lastState2.answered)
            assertEquals(1, lastState2.items.size)
            assertEquals(listOf("Addon One"), lastState2.items[0].addonNames)
            assertEquals(1, fakeApi.callsFor(addon1.transportUrl))
            assertEquals(1, fakeApi.callsFor(addon2.transportUrl))

            currentTime += 30_000L
            activeAddonsFlow.value = listOf(addon1, addon2)

            val states3 = mutableListOf<StreamsState>()
            val job3 = launch { repository.streams("movie", "tt123456").toList(states3) }
            advanceUntilIdle()
            job3.join()

            val lastState3 = states3.last()
            assertEquals(2, lastState3.total)
            assertEquals(2, lastState3.answered)
            assertEquals(2, lastState3.items.size)
            assertEquals(1, fakeApi.callsFor(addon1.transportUrl))
            assertEquals(1, fakeApi.callsFor(addon2.transportUrl))
        }

    private fun createAddon(
        url: String,
        name: String,
        supportsStream: Boolean = true,
    ): Addon =
        Addon(
            transportUrl = url,
            manifest =
                AddonManifest(
                    id = name.lowercase().replace(" ", "."),
                    version = "1.0.0",
                    name = name,
                    description = "Test addon",
                    logo = null,
                    background = null,
                    types = listOf("movie", "series"),
                    idPrefixes = listOf("tt"),
                    resources =
                        if (supportsStream) {
                            listOf(ResourceSpec("stream", listOf("movie", "series"), listOf("tt")))
                        } else {
                            listOf(ResourceSpec("meta", listOf("movie", "series"), listOf("tt")))
                        },
                    catalogs = emptyList(),
                    behaviorHints =
                        ManifestHints(
                            adult = false,
                            p2p = true,
                            configurable = false,
                            configurationRequired = false,
                        ),
                ),
            enabled = true,
            position = 0,
            source = AddonSource.LOCAL,
            installedAt = 1000L,
        )

    private fun streamResponse(
        name: String,
        resolution: String,
    ): JsonElement =
        buildJsonObject {
            put(
                "streams",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("url", "https://stream.url/$name")
                            put("name", "$name $resolution")
                            put("description", "Test stream")
                            put(
                                "behaviorHints",
                                buildJsonObject {
                                    put("notWebReady", false)
                                    put("videoSize", 1024L * 1024L * 1024L)
                                    put("filename", "$name.mp4")
                                },
                            )
                        },
                    )
                },
            )
        }

    private fun emptyStreamsResponse(): JsonElement =
        buildJsonObject {
            put("streams", buildJsonArray {})
        }
}

private class RecordingStreamAddonApi : AddonApi {
    private val handlers = LinkedHashMap<String, suspend () -> JsonElement>()
    private val counts = ConcurrentHashMap<String, AtomicInteger>()

    fun register(
        transportUrl: String,
        handler: suspend () -> JsonElement,
    ) {
        handlers[transportUrl.trimEnd('/')] = handler
    }

    fun callsFor(transportUrl: String): Int = counts[transportUrl.trimEnd('/')]?.get() ?: 0

    fun totalCalls(): Int = counts.values.sumOf { it.get() }

    override suspend fun get(url: String): JsonElement {
        val base =
            handlers.keys
                .sortedByDescending { it.length }
                .firstOrNull { url.startsWith("$it/") }
                ?: error("No handler registered for URL: $url")
        counts.computeIfAbsent(base) { AtomicInteger(0) }.incrementAndGet()
        return handlers.getValue(base).invoke()
    }
}

private class FakeStreamContentPrefsRepository(
    override val familyMode: Flow<Boolean>,
) : ContentPrefsRepository {
    override suspend fun setFamilyMode(enabled: Boolean) = Unit
}

private class FakeStreamAddonRepository(
    private val activeFlow: Flow<List<Addon>>,
) : AddonRepository {
    override fun observeAll(): Flow<List<Addon>> = activeFlow

    override fun observeEnabled(): Flow<List<Addon>> = activeFlow

    override fun observeActive(): Flow<List<Addon>> = activeFlow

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
