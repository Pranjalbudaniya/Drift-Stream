package com.drift.stream.data.remote.addon

import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.HomeRowSpec
import com.drift.stream.domain.model.Outcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class HomeRowLoaderTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            explicitNulls = false
        }

    private val testSpec =
        HomeRowSpec(
            key = "https://example.com|movie|top",
            title = "Popular - Movies",
            transportUrl = "https://example.com",
            type = "movie",
            catalogId = "top",
        )

    private class FakeAddonApi(
        var handler: suspend (String) -> JsonElement = { catalogJson(0) },
    ) : AddonApi {
        val calls = AtomicInteger(0)

        override suspend fun get(url: String): JsonElement {
            calls.incrementAndGet()
            return handler(url)
        }
    }

    private fun createLoader(
        api: FakeAddonApi,
        clock: () -> Long,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
    ): HomeRowLoader =
        HomeRowLoader(
            remote = AddonRemoteDataSource(api = api, json = json, dispatcher = dispatcher),
            clock = clock,
            semaphore = Semaphore(HomeRowLoader.CONCURRENCY_LIMIT),
        )

    @Test
    fun returnsAtMost50Items() =
        runTest {
            val api = FakeAddonApi { catalogJson(60) }
            val loader = createLoader(api, { 1_000_000L }, UnconfinedTestDispatcher(testScheduler))

            val outcome = loader.load(testSpec)

            assertTrue(outcome is Outcome.Success)
            assertEquals(50, (outcome as Outcome.Success).value.size)
        }

    @Test
    fun remoteDelays9Seconds_givesTimeout() =
        runTest {
            val api =
                FakeAddonApi {
                    delay(9_000L)
                    catalogJson(0)
                }
            val loader = createLoader(api, { 1_000_000L }, UnconfinedTestDispatcher(testScheduler))

            val outcome = loader.load(testSpec)

            assertTrue(outcome is Outcome.Failure)
            assertEquals(AppError.Timeout, (outcome as Outcome.Failure).error)
        }

    @Test
    fun secondCallWithin5Minutes_makesNoRemoteCall() =
        runTest {
            var currentTime = 1_000_000L
            val api = FakeAddonApi { catalogJson(1) }
            val loader = createLoader(api, { currentTime }, UnconfinedTestDispatcher(testScheduler))

            val result1 = loader.load(testSpec)
            assertTrue(result1 is Outcome.Success)

            currentTime += 4 * 60 * 1000L

            val result2 = loader.load(testSpec)
            assertTrue(result2 is Outcome.Success)
            assertEquals(1, api.calls.get())
        }

    @Test
    fun forceTrue_bypassesCacheAndCallsAgain() =
        runTest {
            val api = FakeAddonApi { catalogJson(1) }
            val loader = createLoader(api, { 1_000_000L }, UnconfinedTestDispatcher(testScheduler))

            loader.load(testSpec)
            loader.load(testSpec, force = true)

            assertEquals(2, api.calls.get())
        }

    @Test
    fun failureIsNotCached() =
        runTest {
            var failFirst = true
            val api =
                FakeAddonApi {
                    if (failFirst) {
                        failFirst = false
                        throw IOException("Network failure")
                    }
                    catalogJson(1)
                }
            val loader = createLoader(api, { 1_000_000L }, UnconfinedTestDispatcher(testScheduler))

            val result1 = loader.load(testSpec)
            assertTrue(result1 is Outcome.Failure)

            val result2 = loader.load(testSpec)
            assertTrue(result2 is Outcome.Success)
            assertEquals(2, api.calls.get())
        }

    @Test
    fun afterTtlExpired_callsRemoteAgain() =
        runTest {
            var currentTime = 1_000_000L
            val api = FakeAddonApi { catalogJson(1) }
            val loader = createLoader(api, { currentTime }, UnconfinedTestDispatcher(testScheduler))

            loader.load(testSpec)
            currentTime += 5 * 60 * 1000L + 1L
            loader.load(testSpec)

            assertEquals(2, api.calls.get())
        }

    @Test
    fun cancellationIsRethrown() =
        runTest {
            val api =
                FakeAddonApi {
                    throw CancellationException("Explicit cancel")
                }
            val loader = createLoader(api, { 1_000_000L }, UnconfinedTestDispatcher(testScheduler))

            try {
                loader.load(testSpec)
                fail("Expected CancellationException")
            } catch (e: CancellationException) {
                assertEquals("Explicit cancel", e.message)
            }
        }

    @Test
    fun concurrencyLimit_neverMoreThan4RunAtOnce() =
        runTest {
            val runningCount = AtomicInteger(0)
            val maxObservedRunning = AtomicInteger(0)
            val api =
                FakeAddonApi {
                    val current = runningCount.incrementAndGet()
                    maxObservedRunning.updateAndGet { prev -> maxOf(prev, current) }
                    delay(1_000L)
                    runningCount.decrementAndGet()
                    catalogJson(0)
                }
            val loader = createLoader(api, { 1_000_000L }, UnconfinedTestDispatcher(testScheduler))

            val deferreds =
                (1..10).map { index ->
                    async {
                        val spec =
                            HomeRowSpec(
                                key = "key_$index",
                                title = "Title $index",
                                transportUrl = "https://addon$index.example",
                                type = "movie",
                                catalogId = "cat_$index",
                            )
                        loader.load(spec)
                    }
                }

            deferreds.awaitAll()

            assertTrue(
                "Expected max running <= 4 but observed ${maxObservedRunning.get()}",
                maxObservedRunning.get() <= 4,
            )
            assertTrue(
                "Expected concurrency > 1 but observed ${maxObservedRunning.get()}",
                maxObservedRunning.get() > 1,
            )
        }

    companion object {
        private fun catalogJson(count: Int): JsonElement =
            buildJsonObject {
                putJsonArray("metas") {
                    for (index in 1..count) {
                        add(
                            buildJsonObject {
                                put("id", "item_$index")
                                put("type", "movie")
                                put("name", "Title $index")
                            },
                        )
                    }
                }
            }
    }
}
