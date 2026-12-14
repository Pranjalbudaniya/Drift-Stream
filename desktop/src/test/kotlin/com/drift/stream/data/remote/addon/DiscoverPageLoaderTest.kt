package com.drift.stream.data.remote.addon

import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.DiscoverCatalog
import com.drift.stream.domain.model.Outcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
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

@OptIn(ExperimentalCoroutinesApi::class)
class DiscoverPageLoaderTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            explicitNulls = false
        }

    private val testCatalog =
        DiscoverCatalog(
            key = "https://example.com/manifest.json|movie|top",
            type = "movie",
            catalogId = "top",
            transportUrl = "https://example.com/manifest.json",
            title = "Top",
            genre = null,
            supportsSkip = true,
        )

    private class FakeCatalogApi(
        var handler: suspend (String) -> JsonElement = { catalogJson(0) },
    ) : AddonApi {
        val urls = mutableListOf<String>()

        override suspend fun get(url: String): JsonElement {
            urls.add(url)
            return handler(url)
        }
    }

    private fun createLoader(
        api: FakeCatalogApi,
        dispatcher: CoroutineDispatcher,
    ): DiscoverPageLoader =
        DiscoverPageLoader(
            remote = AddonRemoteDataSource(api = api, json = json, dispatcher = dispatcher),
        )

    @Test
    fun DL1_success_returnsItems_andForwardsTheExtra() =
        runTest {
            val api = FakeCatalogApi { catalogJson(3) }
            val loader = createLoader(api, kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler))
            val extra = mapOf("genre" to "A", "skip" to "100")

            val result = loader.load(testCatalog, extra)

            assertTrue(result is Outcome.Success)
            val items = (result as Outcome.Success).value
            assertEquals(listOf("id_1", "id_2", "id_3"), items.map { it.id })
            assertEquals(1, api.urls.size)
            assertEquals("https://example.com/catalog/movie/top/genre=A&skip=100.json", api.urls.single())
        }

    @Test
    fun DL2_slowRemote_timesOutAfterEightSeconds() =
        runTest {
            val api =
                FakeCatalogApi {
                    delay(10_000)
                    catalogJson(0)
                }
            val loader = createLoader(api, kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler))

            val deferred = async { loader.load(testCatalog, emptyMap()) }
            advanceTimeBy(DISCOVER_TIMEOUT_MS)
            val result = deferred.await()

            assertTrue(result is Outcome.Failure)
            assertEquals(AppError.Timeout, (result as Outcome.Failure).error)
        }

    @Test
    fun DL3_remoteFailure_isPassedThrough() =
        runTest {
            val api = FakeCatalogApi { throw IOException("Network failure") }
            val loader = createLoader(api, kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler))

            val result = loader.load(testCatalog, emptyMap())

            assertTrue(result is Outcome.Failure)
            assertEquals(AppError.Network, (result as Outcome.Failure).error)
        }

    @Test
    fun DL4_cancellation_isNotSwallowed() =
        runTest {
            val api =
                FakeCatalogApi {
                    delay(2_000)
                    catalogJson(0)
                }
            val loader = createLoader(api, kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler))

            val job = async { loader.load(testCatalog, emptyMap()) }
            advanceTimeBy(500)
            job.cancel(CancellationException("Cancelled"))

            try {
                job.await()
                fail("Expected CancellationException")
            } catch (_: CancellationException) {
                // Expected cancellation propagation
            }
        }

    @Test
    fun DL5_pageIsNotTruncated() =
        runTest {
            val api = FakeCatalogApi { catalogJson(120) }
            val loader = createLoader(api, kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler))

            val result = loader.load(testCatalog, emptyMap())

            assertTrue(result is Outcome.Success)
            assertEquals(120, (result as Outcome.Success).value.size)
        }

    private companion object {
        fun catalogJson(count: Int): JsonElement =
            buildJsonObject {
                putJsonArray("metas") {
                    for (index in 1..count) {
                        add(
                            buildJsonObject {
                                put("id", "id_$index")
                                put("type", "movie")
                                put("name", "Title id_$index")
                            },
                        )
                    }
                }
            }
    }
}
