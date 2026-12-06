package com.drift.stream.presentation.addons

import com.drift.stream.data.remote.addon.AddonUrlBuilder
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonCategory
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.CINEMETA_URL
import com.drift.stream.domain.model.CatalogSpec
import com.drift.stream.domain.model.ManifestHints
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.ResourceSpec
import com.drift.stream.domain.repository.ActiveProfileProvider
import com.drift.stream.domain.repository.AppStateRepository
import com.drift.stream.domain.usecase.EnsureDefaultAddons
import com.drift.stream.domain.usecase.RefreshAllAddons
import com.drift.stream.resources.Res
import com.drift.stream.resources.error_addon_network
import com.drift.stream.testutil.FakeContentPrefsRepository
import com.drift.stream.testutil.FakeUseCaseAddonRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AddonManagerViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var addonRepository: FakeUseCaseAddonRepository
    private lateinit var appStateRepository: FakeVmAppStateRepository
    private lateinit var activeProfileProvider: FakeVmActiveProfileProvider
    private lateinit var contentPrefsRepository: FakeContentPrefsRepository

    private val sampleManifest =
        AddonManifest(
            id = "org.stremio.cinemeta",
            version = "3.0.14",
            name = "Cinemeta",
            description = "Official movie directory",
            logo = null,
            background = null,
            types = listOf("movie"),
            idPrefixes = null,
            resources = listOf(ResourceSpec("catalog", null, null)),
            catalogs = listOf(CatalogSpec("movie", "top", "Top", emptyList())),
            behaviorHints =
                ManifestHints(
                    adult = false,
                    p2p = false,
                    configurable = false,
                    configurationRequired = false,
                ),
        )

    private val streamsManifest =
        AddonManifest(
            id = "org.stream.provider",
            version = "1.0.0",
            name = "Torrent Streams",
            description = "Fast streams",
            logo = null,
            background = null,
            types = listOf("movie"),
            idPrefixes = null,
            resources = listOf(ResourceSpec("stream", null, null)),
            catalogs = emptyList(),
            behaviorHints =
                ManifestHints(
                    adult = false,
                    p2p = true,
                    configurable = false,
                    configurationRequired = false,
                ),
        )

    private val adultManifest =
        AddonManifest(
            id = "org.adult.addon",
            version = "1.0.0",
            name = "Adult Addon",
            description = "Adult videos",
            logo = null,
            background = null,
            types = listOf("movie"),
            idPrefixes = null,
            resources = listOf(ResourceSpec("stream", null, null)),
            catalogs = emptyList(),
            behaviorHints =
                ManifestHints(
                    adult = true,
                    p2p = false,
                    configurable = false,
                    configurationRequired = false,
                ),
        )

    private val normalizedCinemeta = AddonUrlBuilder.normalize(CINEMETA_URL)!!.toString()

    private val sampleAddon =
        Addon(
            transportUrl = normalizedCinemeta,
            manifest = sampleManifest,
            enabled = true,
            position = 0,
            source = AddonSource.LOCAL,
            installedAt = 1000L,
        )

    private val streamsAddon =
        Addon(
            transportUrl = "https://streams.addon.local/manifest.json",
            manifest = streamsManifest,
            enabled = true,
            position = 1,
            source = AddonSource.LOCAL,
            installedAt = 1500L,
        )

    private val adultAddon =
        Addon(
            transportUrl = "https://adult.addon.local/manifest.json",
            manifest = adultManifest,
            enabled = false,
            position = 2,
            source = AddonSource.LOCAL,
            installedAt = 2000L,
        )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        addonRepository = FakeUseCaseAddonRepository()
        addonRepository.onInstall = { Outcome.Success(sampleAddon) }
        appStateRepository = FakeVmAppStateRepository()
        activeProfileProvider = FakeVmActiveProfileProvider(1L)
        contentPrefsRepository = FakeContentPrefsRepository(initialFamilyMode = true)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): AddonManagerViewModel =
        AddonManagerViewModel(
            addonRepository = addonRepository,
            ensureDefaultAddons = EnsureDefaultAddons(addonRepository, appStateRepository, activeProfileProvider),
            contentPrefsRepository = contentPrefsRepository,
            refreshAllAddons = RefreshAllAddons(addonRepository),
        )

    @Test
    fun init_seedsSuccessfully_setsSeedFailedFalse() =
        runTest(testDispatcher) {
            addonRepository.onInstall = { Outcome.Success(sampleAddon) }
            val viewModel = createViewModel()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.seedFailed)
            assertFalse(viewModel.uiState.value.seedLoading)
        }

    @Test
    fun init_seedsFailure_setsSeedFailedTrue() =
        runTest(testDispatcher) {
            addonRepository.onInstall = { Outcome.Failure(AppError.Network) }
            val viewModel = createViewModel()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.seedFailed)
            assertFalse(viewModel.uiState.value.seedLoading)
        }

    @Test
    fun checkSuccess_givesPreviewWithAlreadyInstalledAndIsHttp() =
        runTest(testDispatcher) {
            val httpUrl = "http://example.com/manifest.json"
            val normalizedHttp = AddonUrlBuilder.normalize(httpUrl)!!.toString()
            addonRepository.addonsFlow.value = listOf(sampleAddon)
            addonRepository.onFetchManifest = { url ->
                if (url == normalizedHttp) Outcome.Success(sampleManifest) else Outcome.Failure(AppError.NotFound)
            }

            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onEvent(AddonManagerEvent.OpenAdd())
            viewModel.onEvent(AddonManagerEvent.UrlChanged(httpUrl))
            viewModel.onEvent(AddonManagerEvent.Check)
            advanceUntilIdle()

            val state = viewModel.uiState.value.addSheetState
            assertTrue(state is AddSheetState.Preview)
            val preview = state as AddSheetState.Preview
            assertTrue(preview.isHttp)
            assertFalse(preview.alreadyInstalled)
            assertTrue(preview.usable)
            assertFalse(preview.isAdultBlocked)
        }

    @Test
    fun checkSuccess_adultManifestWhenFamilyModeOn_setsIsAdultBlocked() =
        runTest(testDispatcher) {
            val adultUrl = "https://adult.addon.local/manifest.json"
            addonRepository.onFetchManifest = { Outcome.Success(adultManifest) }

            val viewModel = createViewModel()
            advanceUntilIdle()
            addonRepository.installedUrls.clear()

            viewModel.onEvent(AddonManagerEvent.OpenAdd())
            viewModel.onEvent(AddonManagerEvent.UrlChanged(adultUrl))
            viewModel.onEvent(AddonManagerEvent.Check)
            advanceUntilIdle()

            val state = viewModel.uiState.value.addSheetState
            assertTrue(state is AddSheetState.Preview)
            val preview = state as AddSheetState.Preview
            assertTrue(preview.isAdultBlocked)

            viewModel.onEvent(AddonManagerEvent.Install)
            advanceUntilIdle()

            assertTrue(addonRepository.installedUrls.isEmpty())
        }

    @Test
    fun setEnabled_adultAddonWhenFamilyModeOn_isIgnored() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onEvent(AddonManagerEvent.SetEnabled(adultAddon, true))
            advanceUntilIdle()

            assertTrue(addonRepository.enabledCalls.isEmpty())
        }

    @Test
    fun checkFailure_mapsToErrorStringInInputState() =
        runTest(testDispatcher) {
            val validUrl = "https://example.com/manifest.json"
            addonRepository.onFetchManifest = { Outcome.Failure(AppError.Network) }

            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onEvent(AddonManagerEvent.OpenAdd())
            viewModel.onEvent(AddonManagerEvent.UrlChanged(validUrl))
            viewModel.onEvent(AddonManagerEvent.Check)
            advanceUntilIdle()

            val state = viewModel.uiState.value.addSheetState
            assertTrue(state is AddSheetState.Input)
            val input = state as AddSheetState.Input
            assertEquals(Res.string.error_addon_network, input.error?.resId)
        }

    @Test
    fun installSuccess_emitsMessageAndCloses() =
        runTest(testDispatcher) {
            val url = "https://example.com/manifest.json"
            val normalized = AddonUrlBuilder.normalize(url)!!.toString()
            addonRepository.onFetchManifest = { Outcome.Success(sampleManifest) }

            val viewModel = createViewModel()
            advanceUntilIdle()
            addonRepository.installedUrls.clear()

            viewModel.onEvent(AddonManagerEvent.OpenAdd())
            viewModel.onEvent(AddonManagerEvent.UrlChanged(url))
            viewModel.onEvent(AddonManagerEvent.Check)
            advanceUntilIdle()

            viewModel.onEvent(AddonManagerEvent.Install)
            advanceUntilIdle()

            assertEquals(AddSheetState.Closed, viewModel.uiState.value.addSheetState)
            assertEquals(listOf(normalized), addonRepository.installedUrls)
        }

    @Test
    fun toggleEnabled_callsRepository() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onEvent(AddonManagerEvent.SetEnabled(sampleAddon, false))
            advanceUntilIdle()

            assertEquals(listOf(sampleAddon.transportUrl to false), addonRepository.enabledCalls)
        }

    @Test
    fun searchAndCategoryChips_filterAddonsAndCount() =
        runTest(testDispatcher) {
            addonRepository.addonsFlow.value = listOf(sampleAddon, streamsAddon)
            val viewModel = createViewModel()
            advanceUntilIdle()

            assertEquals(2, viewModel.uiState.value.flattenedVisibleAddons.size)
            assertEquals(1, viewModel.uiState.value.categoryCounts[AddonCategory.CATALOGS])
            assertEquals(1, viewModel.uiState.value.categoryCounts[AddonCategory.STREAMS])

            viewModel.onEvent(AddonManagerEvent.SearchQueryChanged("Torrent"))
            assertEquals(1, viewModel.uiState.value.flattenedVisibleAddons.size)
            assertEquals(
                "Torrent Streams",
                viewModel.uiState.value.flattenedVisibleAddons
                    .first()
                    .manifest.name,
            )

            viewModel.onEvent(AddonManagerEvent.ClearSearch)
            assertEquals(2, viewModel.uiState.value.flattenedVisibleAddons.size)

            viewModel.onEvent(AddonManagerEvent.SelectCategory(AddonCategory.STREAMS))
            assertEquals(1, viewModel.uiState.value.visibleAddons.size)
            assertEquals(
                streamsAddon.transportUrl,
                viewModel.uiState.value.visibleAddons
                    .first()
                    .transportUrl,
            )

            viewModel.onEvent(AddonManagerEvent.SelectCategory(null))
            assertEquals(2, viewModel.uiState.value.flattenedVisibleAddons.size)
        }

    @Test
    fun reorder_usesVisibleNeighborPosition() =
        runTest(testDispatcher) {
            addonRepository.addonsFlow.value = listOf(sampleAddon, streamsAddon)
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onEvent(AddonManagerEvent.MoveUp(sampleAddon))
            advanceUntilIdle()
            assertTrue(addonRepository.moveCalls.isEmpty())

            viewModel.onEvent(AddonManagerEvent.MoveDown(sampleAddon))
            advanceUntilIdle()
            assertEquals(listOf(sampleAddon.transportUrl to 1), addonRepository.moveCalls)

            addonRepository.moveCalls.clear()
            viewModel.onEvent(AddonManagerEvent.MoveUp(streamsAddon))
            advanceUntilIdle()
            assertEquals(listOf(streamsAddon.transportUrl to 0), addonRepository.moveCalls)

            addonRepository.moveCalls.clear()
            viewModel.onEvent(AddonManagerEvent.MoveDown(streamsAddon))
            advanceUntilIdle()
            assertTrue(addonRepository.moveCalls.isEmpty())
        }

    @Test
    fun refreshAll_tracksProgressAndUpdatesFailedSet() =
        runTest(testDispatcher) {
            val failingAddon = streamsAddon.copy(manifest = streamsManifest.copy(name = "Failing Addon"))
            addonRepository.addonsFlow.value = listOf(sampleAddon, failingAddon)
            addonRepository.onRefresh = { url ->
                if (url ==
                    failingAddon.transportUrl
                ) {
                    Outcome.Failure(AppError.Network)
                } else {
                    Outcome.Success(sampleAddon)
                }
            }

            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onEvent(AddonManagerEvent.RefreshAll)
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isRefreshingAll)
            assertTrue(
                viewModel.uiState.value.failedRefreshAddons
                    .contains("Failing Addon"),
            )
        }

    @Test
    fun removeFlow_requestCancelConfirm() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.onEvent(AddonManagerEvent.RequestRemove(sampleAddon))
            assertEquals(sampleAddon, viewModel.uiState.value.removeTarget)

            viewModel.onEvent(AddonManagerEvent.CancelRemove)
            assertNull(viewModel.uiState.value.removeTarget)

            viewModel.onEvent(AddonManagerEvent.RequestRemove(sampleAddon))
            viewModel.onEvent(AddonManagerEvent.ConfirmRemove)
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.removeTarget)
            assertEquals(listOf(sampleAddon.transportUrl), addonRepository.removedUrls)
        }

    @Test
    fun noErrorMessageContainsUrl() {
        val errors =
            listOf(
                AppError.InvalidUrl,
                AppError.Network,
                AppError.NotFound,
                AppError.Parse,
                AppError.Timeout,
                AppError.Http(404),
                AppError.Http(500),
                AppError.Unknown("custom message"),
            )

        for (err in errors) {
            val userMsg = err.toUserMessage()
            for (arg in userMsg.formatArgs) {
                val str = arg.toString()
                val hasUrl = str.contains("http://") || str.contains("https://")
                assertFalse("Error argument should not contain http:// or https://: $str", hasUrl)
            }
        }
    }
}

private class FakeVmAppStateRepository(
    initialSeededProfiles: Set<Long> = emptySet(),
) : AppStateRepository {
    private val seededProfilesState = MutableStateFlow(initialSeededProfiles)
    override val defaultAddonsSeededProfiles: Flow<Set<Long>> = seededProfilesState.asStateFlow()

    override suspend fun markDefaultAddonsSeeded(profileId: Long) {
        seededProfilesState.value += profileId
    }
}

private class FakeVmActiveProfileProvider(
    initialProfileId: Long? = 1L,
) : ActiveProfileProvider {
    private val state = MutableStateFlow(initialProfileId)
    override val activeProfileId: StateFlow<Long?> = state.asStateFlow()
}
