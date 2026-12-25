package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.ManifestHints
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.ResourceSpec
import com.drift.stream.domain.model.hashAddonKey
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.StreamRepository
import com.drift.stream.domain.repository.StreamsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SameSourceFinderTest {
    private val streamRepository = FakeFinderStreamRepository()
    private val addonRepository = FakeFinderAddonRepository()
    private val finder = SameSourceFinder(streamRepository, addonRepository)

    private val type = "series"
    private val videoId = "tt123:1:4"

    private fun createTestAddon(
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

    @Test
    fun SS1_matchInFirstEmission_found() =
        runTest {
            val addonUrl = "https://addon1.com/manifest.json"
            addonRepository.active = listOf(createTestAddon("addon-1", "Addon 1", addonUrl))
            val fingerprint = fp(addons = listOf(hashAddonKey(addonUrl)), binge = "g")
            val matchingStream = cand(key = "hit", addon = addonUrl, binge = "g")

            streamRepository.nextFlow =
                flowOf(
                    StreamsState(
                        items = listOf(matchingStream),
                        answered = 1,
                        total = 1,
                        failures = emptyList(),
                        done = true,
                    ),
                )

            val result = finder.find(type, videoId, fingerprint)
            assertTrue(result is SameSourceResult.Found)
            assertEquals("hit", result.stream.key)
        }

    @Test
    fun SS2_matchInLaterEmission_found() =
        runTest {
            val addonUrl = "https://addon1.com/manifest.json"
            addonRepository.active = listOf(createTestAddon("addon-1", "Addon 1", addonUrl))
            val fingerprint = fp(addons = listOf(hashAddonKey(addonUrl)), binge = "g")
            val missStream = cand(key = "miss", addon = addonUrl, binge = "other").withMedia(res = 720)
            val matchingStream = cand(key = "hit", addon = addonUrl, binge = "g")

            val streamFlow = MutableSharedFlow<StreamsState>()
            streamRepository.nextFlow = streamFlow

            val deferred = async { finder.find(type, videoId, fingerprint) }
            runCurrent()

            streamFlow.emit(
                StreamsState(items = listOf(missStream), answered = 0, total = 1, failures = emptyList(), done = false),
            )
            runCurrent()
            assertTrue(deferred.isActive)

            streamFlow.emit(
                StreamsState(
                    items = listOf(missStream, matchingStream),
                    answered = 1,
                    total = 1,
                    failures = emptyList(),
                    done = true,
                ),
            )
            runCurrent()

            val result = deferred.await()
            assertTrue(result is SameSourceResult.Found)
            assertEquals("hit", result.stream.key)
        }

    @Test
    fun SS3_addonAnsweredWithoutMatch_noMatch() =
        runTest {
            val addonUrl = "https://addon1.com/manifest.json"
            addonRepository.active = listOf(createTestAddon("addon-1", "Addon 1", addonUrl))
            val fingerprint = fp(addons = listOf(hashAddonKey(addonUrl)), binge = "g")
            val missStream = cand(key = "miss", addon = addonUrl, binge = "other").withMedia(res = 720)

            streamRepository.nextFlow =
                flowOf(
                    StreamsState(
                        items = listOf(missStream),
                        answered = 1,
                        total = 1,
                        failures = emptyList(),
                        done = true,
                    ),
                )

            val result = finder.find(type, videoId, fingerprint)
            assertEquals(SameSourceResult.NotFound(SameSourceReason.NO_MATCH), result)
        }

    @Test
    fun SS4_addonNotEnabled_unavailable_withoutLoading() =
        runTest {
            val activeAddonUrl = "https://addon2.com/manifest.json"
            addonRepository.active = listOf(createTestAddon("addon-2", "Addon 2", activeAddonUrl))
            val fingerprint = fp(addons = listOf(hashAddonKey("https://addon1.com/manifest.json")), binge = "g")

            val result = finder.find(type, videoId, fingerprint)
            assertEquals(SameSourceResult.NotFound(SameSourceReason.ADDON_UNAVAILABLE), result)
            assertEquals(0, streamRepository.callCount)
        }

    @Test
    fun SS5_noAnswerWithinTwelveSeconds_timeout() =
        runTest {
            val addonUrl = "https://addon1.com/manifest.json"
            addonRepository.active = listOf(createTestAddon("addon-1", "Addon 1", addonUrl))
            val fingerprint = fp(addons = listOf(hashAddonKey(addonUrl)), binge = "g")

            val streamFlow = MutableSharedFlow<StreamsState>()
            streamRepository.nextFlow = streamFlow

            val deferred = async { finder.find(type, videoId, fingerprint) }
            runCurrent()

            advanceTimeBy(12_001L)
            runCurrent()

            val result = deferred.await()
            assertEquals(SameSourceResult.NotFound(SameSourceReason.TIMEOUT), result)
        }

    @Test
    fun SS6_loaderThrows_loadFailed() =
        runTest {
            val addonUrl = "https://addon1.com/manifest.json"
            addonRepository.active = listOf(createTestAddon("addon-1", "Addon 1", addonUrl))
            val fingerprint = fp(addons = listOf(hashAddonKey(addonUrl)), binge = "g")

            streamRepository.nextFlow = flow { throw IOException("Connection reset") }

            val result = finder.find(type, videoId, fingerprint)
            assertEquals(SameSourceResult.NotFound(SameSourceReason.LOAD_FAILED), result)
        }

    @Test
    fun SS7_cancellation_propagates() =
        runTest {
            val addonUrl = "https://addon1.com/manifest.json"
            addonRepository.active = listOf(createTestAddon("addon-1", "Addon 1", addonUrl))
            val fingerprint = fp(addons = listOf(hashAddonKey(addonUrl)), binge = "g")

            streamRepository.nextFlow = flow { throw CancellationException("Cancelled") }

            assertFailsWith<CancellationException> {
                finder.find(type, videoId, fingerprint)
            }
        }

    @Test
    fun SS8_usesDecideResumeAndMatchSourceUnchanged() =
        runTest {
            val addonUrl = "https://addon1.com/manifest.json"
            addonRepository.active = listOf(createTestAddon("addon-1", "Addon 1", addonUrl))
            val fingerprint = fp(addons = listOf(hashAddonKey(addonUrl)), binge = "g")

            val externalStream = cand(key = "ext", addon = addonUrl, binge = "g").withFlags(external = true)
            val notOkStream = cand(key = "bad", addon = addonUrl, binge = "g").withFlags(ok = false)

            streamRepository.nextFlow =
                flowOf(
                    StreamsState(
                        items = listOf(externalStream, notOkStream),
                        answered = 1,
                        total = 1,
                        failures = emptyList(),
                        done = true,
                    ),
                )

            val result = finder.find(type, videoId, fingerprint)
            assertEquals(SameSourceResult.NotFound(SameSourceReason.NO_MATCH), result)
        }

    @Test
    fun NG6_sameSource_ignoresNotOkAndExternalStreams() =
        runTest {
            val addonUrl = "https://addon1.com/manifest.json"
            addonRepository.active = listOf(createTestAddon("addon-1", "Addon 1", addonUrl))
            val fingerprint = fp(addons = listOf(hashAddonKey(addonUrl)), binge = "g")

            val externalStream = cand(key = "ext", addon = addonUrl, binge = "g").withFlags(external = true)
            val notOkStream = cand(key = "bad", addon = addonUrl, binge = "g").withFlags(ok = false)

            streamRepository.nextFlow =
                flowOf(
                    StreamsState(
                        items = listOf(externalStream, notOkStream),
                        answered = 1,
                        total = 1,
                        failures = emptyList(),
                        done = true,
                    ),
                )

            val result = finder.find(type, videoId, fingerprint)
            assertEquals(SameSourceResult.NotFound(SameSourceReason.NO_MATCH), result)
        }
}

private class FakeFinderStreamRepository : StreamRepository {
    var callCount = 0
    var nextFlow: Flow<StreamsState> = flowOf()

    override fun streams(
        type: String,
        videoId: String,
        forceRefresh: Boolean,
        onlyAddons: Set<String>?,
    ): Flow<StreamsState> {
        callCount++
        return nextFlow
    }
}

private class FakeFinderAddonRepository : AddonRepository {
    var active: List<Addon> = emptyList()

    override fun observeAll(): Flow<List<Addon>> = flowOf(active)

    override fun observeEnabled(): Flow<List<Addon>> = flowOf(active)

    override fun observeActive(): Flow<List<Addon>> = flowOf(active)

    override fun observeHiddenSharedCount(): Flow<Int> = MutableStateFlow(0)

    override suspend fun get(transportUrl: String): Addon? = active.firstOrNull { it.transportUrl == transportUrl }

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
