package com.drift.stream.data.repository

import com.drift.stream.data.local.db.entity.MetaCacheEntity
import com.drift.stream.data.remote.addon.AddonApi
import com.drift.stream.data.remote.addon.AddonRemoteDataSource
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.ManifestHints
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.ResourceSpec
import com.drift.stream.domain.repository.MetaSource
import com.drift.stream.testutil.FakeMetaCacheDao
import com.drift.stream.testutil.FakeUseCaseAddonRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class MetaRepositoryImplTest {
    private class FakeAddonApi : AddonApi {
        val requestedUrls = mutableListOf<String>()
        var handler: suspend (String) -> JsonElement = {
            defaultTestJson.parseToJsonElement("""{"meta":null}""")
        }

        override suspend fun get(url: String): JsonElement {
            requestedUrls.add(url)
            return handler(url)
        }
    }

    private val testDispatcher = UnconfinedTestDispatcher()
    private val fakeApi = FakeAddonApi()
    private val addonRepository = FakeUseCaseAddonRepository()
    private val fakeDao = FakeMetaCacheDao()
    private val remoteDataSource = AddonRemoteDataSource(fakeApi, defaultTestJson, testDispatcher)
    private val currentTime = 1_000_000L

    private val repository =
        MetaRepositoryImpl(
            remoteDataSource = remoteDataSource,
            addonRepository = addonRepository,
            metaCacheDao = fakeDao,
            dispatcher = testDispatcher,
            clock = { currentTime },
        )

    private val rawJson =
        """{"meta":{"id":"tt0111161","type":"movie","name":"The Shawshank Redemption"}}"""
    private val updatedJson =
        """{"meta":{"id":"tt0111161","type":"movie","name":"Updated"}}"""

    private fun testAddon(
        url: String = "https://addon.com/manifest.json",
        position: Int = 0,
    ) = Addon(
        transportUrl = url,
        manifest =
            AddonManifest(
                id = "addon_$position",
                version = "1.0.0",
                name = "Addon $position",
                description = "Desc",
                logo = null,
                background = null,
                types = listOf("movie", "series"),
                idPrefixes = listOf("tt"),
                resources =
                    listOf(
                        ResourceSpec(
                            name = "meta",
                            types = listOf("movie", "series"),
                            idPrefixes = listOf("tt"),
                        ),
                    ),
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
        position = position,
        source = AddonSource.LOCAL,
        installedAt = 0L,
    )

    @Test
    fun `fresh cache returns CACHE with no remote call`() =
        runTest(testDispatcher) {
            fakeDao.upsert(
                MetaCacheEntity(
                    metaId = "movie:tt0111161",
                    json = rawJson,
                    fetchedAt = currentTime - 3600_000L,
                ),
            )

            val outcome = repository.getMeta(type = "movie", id = "tt0111161")
            assertTrue(outcome is Outcome.Success)
            val result = (outcome as Outcome.Success).value
            assertEquals(MetaSource.CACHE, result.source)
            assertEquals("tt0111161", result.meta.id)
            assertEquals("The Shawshank Redemption", result.meta.name)
            assertTrue(fakeApi.requestedUrls.isEmpty())
        }

    @Test
    fun `forceRefresh bypasses fresh cache`() =
        runTest(testDispatcher) {
            fakeDao.upsert(
                MetaCacheEntity(
                    metaId = "movie:tt0111161",
                    json = rawJson,
                    fetchedAt = currentTime - 3600_000L,
                ),
            )
            addonRepository.addonsFlow.value = listOf(testAddon())
            fakeApi.handler = { defaultTestJson.parseToJsonElement(updatedJson) }

            val outcome = repository.getMeta(type = "movie", id = "tt0111161", forceRefresh = true)
            assertTrue(outcome is Outcome.Success)
            val result = (outcome as Outcome.Success).value
            assertEquals(MetaSource.FRESH, result.source)
            assertEquals("Updated", result.meta.name)
            assertEquals(listOf("https://addon.com/meta/movie/tt0111161.json"), fakeApi.requestedUrls)
        }

    @Test
    fun `expired cache fetches and returns FRESH and rewrites row and trims`() =
        runTest(testDispatcher) {
            fakeDao.upsert(
                MetaCacheEntity(
                    metaId = "movie:tt0111161",
                    json = rawJson,
                    fetchedAt = currentTime - 90_000_000L,
                ),
            )
            addonRepository.addonsFlow.value = listOf(testAddon())
            fakeApi.handler = { defaultTestJson.parseToJsonElement(rawJson) }

            val outcome = repository.getMeta(type = "movie", id = "tt0111161")
            assertTrue(outcome is Outcome.Success)
            val result = (outcome as Outcome.Success).value
            assertEquals(MetaSource.FRESH, result.source)

            val cachedRow = fakeDao.get("movie:tt0111161")
            assertEquals(currentTime, cachedRow?.fetchedAt)
            assertEquals(1, fakeDao.trimToCallCount)
            assertEquals(200, fakeDao.lastTrimMax)
        }

    @Test
    fun `first addon failing falls through to second addon`() =
        runTest(testDispatcher) {
            val addon1 = testAddon("https://addon1.com/manifest.json", position = 0)
            val addon2 = testAddon("https://addon2.com/manifest.json", position = 1)
            addonRepository.addonsFlow.value = listOf(addon2, addon1)
            fakeApi.handler = { url ->
                if (url.startsWith("https://addon1.com/")) {
                    throw IOException("Network failure")
                }
                defaultTestJson.parseToJsonElement(rawJson)
            }

            val outcome = repository.getMeta(type = "movie", id = "tt0111161")
            assertTrue(outcome is Outcome.Success)
            assertEquals(MetaSource.FRESH, (outcome as Outcome.Success).value.source)
            assertEquals(
                listOf(
                    "https://addon1.com/meta/movie/tt0111161.json",
                    "https://addon2.com/meta/movie/tt0111161.json",
                ),
                fakeApi.requestedUrls,
            )
        }

    @Test
    fun `all addons failing with a stale cache returns STALE`() =
        runTest(testDispatcher) {
            fakeDao.upsert(
                MetaCacheEntity(
                    metaId = "movie:tt0111161",
                    json = rawJson,
                    fetchedAt = currentTime - 100_000_000L,
                ),
            )
            addonRepository.addonsFlow.value = listOf(testAddon())
            fakeApi.handler = { throw IOException("Network failure") }

            val outcome = repository.getMeta(type = "movie", id = "tt0111161")
            assertTrue(outcome is Outcome.Success)
            assertEquals(MetaSource.STALE, (outcome as Outcome.Success).value.source)
        }

    @Test
    fun `all addons failing without cache returns first non-NotFound error`() =
        runTest(testDispatcher) {
            val addon1 = testAddon("https://addon1.com/manifest.json", position = 0)
            val addon2 = testAddon("https://addon2.com/manifest.json", position = 1)
            addonRepository.addonsFlow.value = listOf(addon1, addon2)
            fakeApi.handler = { url ->
                if (url.startsWith("https://addon1.com/")) {
                    defaultTestJson.parseToJsonElement("""{"meta":null}""")
                } else {
                    throw IOException("Network failure")
                }
            }

            val outcome = repository.getMeta(type = "movie", id = "tt0111161")
            assertTrue(outcome is Outcome.Failure)
            assertEquals(AppError.Network, (outcome as Outcome.Failure).error)
        }

    @Test
    fun `no supporting addon gives NotFound`() =
        runTest(testDispatcher) {
            addonRepository.addonsFlow.value = emptyList()

            val outcome = repository.getMeta(type = "movie", id = "tt0111161")
            assertTrue(outcome is Outcome.Failure)
            assertEquals(AppError.NotFound, (outcome as Outcome.Failure).error)
        }

    @Test
    fun `corrupt cache row is ignored`() =
        runTest(testDispatcher) {
            fakeDao.upsert(
                MetaCacheEntity(
                    metaId = "movie:tt0111161",
                    json = "not valid json {{{",
                    fetchedAt = currentTime - 1000L,
                ),
            )
            addonRepository.addonsFlow.value = listOf(testAddon())
            fakeApi.handler = { defaultTestJson.parseToJsonElement(rawJson) }

            val outcome = repository.getMeta(type = "movie", id = "tt0111161")
            assertTrue(outcome is Outcome.Success)
            assertEquals(MetaSource.FRESH, (outcome as Outcome.Success).value.source)
        }

    @Test(expected = CancellationException::class)
    fun `cancellation is always rethrown`() =
        runTest(testDispatcher) {
            addonRepository.addonsFlow.value = listOf(testAddon())
            fakeApi.handler = { throw CancellationException("Cancelled") }

            repository.getMeta(type = "movie", id = "tt0111161")
        }

    companion object {
        private val defaultTestJson =
            Json {
                ignoreUnknownKeys = true
                isLenient = true
                coerceInputValues = true
                explicitNulls = false
            }
    }
}
