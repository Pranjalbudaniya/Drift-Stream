package com.drift.stream.presentation.streams

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.drift.stream.domain.model.PlaybackCapabilities
import com.drift.stream.domain.model.hashAddonKey
import com.drift.stream.domain.repository.StreamsState
import com.drift.stream.domain.usecase.cand
import com.drift.stream.domain.usecase.fp
import com.drift.stream.domain.usecase.withFpMedia
import com.drift.stream.domain.usecase.withMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.IOException
import kotlin.reflect.KClass
import kotlin.reflect.cast
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StreamsViewModelResumeTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var harness: StreamsViewModelTestHarness

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        harness = StreamsViewModelTestHarness(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        StreamFilterMemory.reset()
    }

    @Test
    fun AR1_autoResume_matchFound_startsItOnce() =
        runTest {
            harness.addonRepository.activeAddonsFlow.value =
                listOf(createTestStreamAddon("addon-1", "Addon 1", transportUrl = "addon-1"))
            val f = fp(addons = listOf(hashAddonKey("addon-1")), binge = "g")
            harness.sourceMemoryRepository.nextProvider = { f }
            val request = defaultTestRequest.copy(autoResume = true)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel(PlaybackCapabilities(supportsTorrent = true))
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(request))
            runCurrent()

            val hit = cand(key = "hit", addon = "addon-1", binge = "g")
            streamFlow.emit(
                StreamsState(items = listOf(hit), answered = 1, total = 2, failures = emptyList(), done = false),
            )
            runCurrent()

            assertEquals(listOf<StreamsEffect>(StreamsEffect.PlayStream(request, hit)), effects)
            assertEquals(ResumeUi.None, viewModel.uiState.value.resume)
            job.cancel()
        }

    @Test
    fun AR2_autoResume_noFingerprint_behavesAsBefore() =
        runTest {
            harness.sourceMemoryRepository.nextProvider = { null }
            harness.playerPrefsRepository.quickPlayFlow.value = true
            val request = defaultTestRequest.copy(autoResume = true)
            val s1 = createTestParsedStream("s1", resolution = 1080)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(request))
            advanceUntilIdle()

            streamFlow.emit(
                StreamsState(items = listOf(s1), answered = 1, total = 1, failures = emptyList(), done = true),
            )
            advanceUntilIdle()

            assertEquals(listOf<StreamsEffect>(StreamsEffect.PlayStream(request, s1)), effects)
            assertEquals(ResumeUi.None, viewModel.uiState.value.resume)
            job.cancel()
        }

    @Test
    fun AR3_autoResume_noMatch_afterAddonAnswered_notFound_startsNothing() =
        runTest {
            harness.addonRepository.activeAddonsFlow.value =
                listOf(createTestStreamAddon("addon-1", "Addon 1", transportUrl = "addon-1"))
            val f = fp(addons = listOf(hashAddonKey("addon-1")), binge = "g")
            harness.sourceMemoryRepository.nextProvider = { f }
            val request = defaultTestRequest.copy(autoResume = true)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(request))
            runCurrent()

            val miss = cand(key = "miss", addon = "addon-1", binge = "other").withMedia(res = 720)
            streamFlow.emit(
                StreamsState(items = listOf(miss), answered = 1, total = 1, failures = emptyList(), done = true),
            )
            runCurrent()

            assertTrue(effects.isEmpty())
            assertEquals(ResumeUi.NotFound, viewModel.uiState.value.resume)
            job.cancel()
        }

    @Test
    fun AR4_autoResume_noMatch_quickPlayOn_doesNotQuickPlay() =
        runTest {
            harness.playerPrefsRepository.quickPlayFlow.value = true
            harness.addonRepository.activeAddonsFlow.value =
                listOf(createTestStreamAddon("addon-1", "Addon 1", transportUrl = "addon-1"))
            val f = fp(addons = listOf(hashAddonKey("addon-1")), binge = "g")
            harness.sourceMemoryRepository.nextProvider = { f }
            val request = defaultTestRequest.copy(autoResume = true)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(request))
            runCurrent()

            val miss = cand(key = "miss", addon = "addon-1", binge = "other").withMedia(res = 720)
            streamFlow.emit(
                StreamsState(items = listOf(miss), answered = 1, total = 1, failures = emptyList(), done = true),
            )
            runCurrent()

            assertTrue(effects.isEmpty())
            assertEquals(ResumeUi.NotFound, viewModel.uiState.value.resume)
            job.cancel()
        }

    @Test
    fun AR5_autoResume_fingerprintAddonNotEnabled_notFoundAtOnce() =
        runTest {
            harness.addonRepository.activeAddonsFlow.value =
                listOf(createTestStreamAddon("addon-1", "Addon 1", transportUrl = "addon-1"))
            val f = fp(addons = listOf(hashAddonKey("disabled-addon")), binge = "g")
            harness.sourceMemoryRepository.nextProvider = { f }
            val request = defaultTestRequest.copy(autoResume = true)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(request))
            advanceUntilIdle()

            assertEquals(ResumeUi.NotFound, viewModel.uiState.value.resume)
            assertTrue(effects.isEmpty())
            job.cancel()
        }

    @Test
    fun AR6_userPicksBeforeAutoPick_noAutoStart() =
        runTest {
            harness.addonRepository.activeAddonsFlow.value =
                listOf(createTestStreamAddon("addon-1", "Addon 1", transportUrl = "addon-1"))
            val f = fp(addons = listOf(hashAddonKey("addon-1")), binge = "g")
            harness.sourceMemoryRepository.nextProvider = { f }
            val request = defaultTestRequest.copy(autoResume = true)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(request))
            runCurrent()

            val miss = cand(key = "miss", addon = "addon-1", binge = "other").withMedia(res = 720)
            streamFlow.emit(
                StreamsState(items = listOf(miss), answered = 0, total = 1, failures = emptyList(), done = false),
            )
            runCurrent()
            assertEquals(ResumeUi.Looking, viewModel.uiState.value.resume)

            val other = cand(key = "other", addon = "addon-1", binge = "diff")
            viewModel.onEvent(StreamsEvent.PlayStream(other))
            runCurrent()
            assertEquals(listOf<StreamsEffect>(StreamsEffect.PlayStream(request, other)), effects)
            assertEquals(ResumeUi.None, viewModel.uiState.value.resume)

            val hit = cand(key = "hit", addon = "addon-1", binge = "g")
            streamFlow.emit(
                StreamsState(items = listOf(miss, hit), answered = 1, total = 1, failures = emptyList(), done = true),
            )
            runCurrent()

            assertEquals(1, effects.size)
            assertEquals(ResumeUi.None, viewModel.uiState.value.resume)
            job.cancel()
        }

    @Test
    fun AR7_autoResume_matchArrivesInALaterEmission_startsThen() =
        runTest {
            harness.addonRepository.activeAddonsFlow.value =
                listOf(createTestStreamAddon("addon-1", "Addon 1", transportUrl = "addon-1"))
            val f = fp(addons = listOf(hashAddonKey("addon-1")), binge = "g")
            harness.sourceMemoryRepository.nextProvider = { f }
            val request = defaultTestRequest.copy(autoResume = true)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel(PlaybackCapabilities(supportsTorrent = true))
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(request))
            runCurrent()

            val miss = cand(key = "miss", addon = "addon-1", binge = "other").withMedia(res = 720)
            streamFlow.emit(
                StreamsState(items = listOf(miss), answered = 0, total = 2, failures = emptyList(), done = false),
            )
            runCurrent()
            assertTrue(effects.isEmpty())
            assertEquals(ResumeUi.Looking, viewModel.uiState.value.resume)

            val hit = cand(key = "hit", addon = "addon-1", binge = "g")
            streamFlow.emit(
                StreamsState(items = listOf(miss, hit), answered = 1, total = 2, failures = emptyList(), done = false),
            )
            runCurrent()

            assertEquals(listOf<StreamsEffect>(StreamsEffect.PlayStream(request, hit)), effects)
            job.cancel()
        }

    @Test
    fun AR8_autoResume_waitCapReached_notFound() =
        runTest {
            harness.addonRepository.activeAddonsFlow.value =
                listOf(createTestStreamAddon("addon-1", "Addon 1", transportUrl = "addon-1"))
            val f = fp(addons = listOf(hashAddonKey("addon-1")), binge = "g")
            harness.sourceMemoryRepository.nextProvider = { f }
            val request = defaultTestRequest.copy(autoResume = true)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(request))
            runCurrent()

            val miss = cand(key = "miss", addon = "addon-1", binge = "other").withMedia(res = 720)
            streamFlow.emit(
                StreamsState(items = listOf(miss), answered = 0, total = 1, failures = emptyList(), done = false),
            )
            runCurrent()
            assertEquals(ResumeUi.Looking, viewModel.uiState.value.resume)

            advanceTimeBy(12_000L)
            runCurrent()

            assertEquals(ResumeUi.NotFound, viewModel.uiState.value.resume)
            assertTrue(effects.isEmpty())
            job.cancel()
        }

    @Test
    fun AR9_autoResume_isOneShot() =
        runTest {
            harness.addonRepository.activeAddonsFlow.value =
                listOf(createTestStreamAddon("addon-1", "Addon 1", transportUrl = "addon-1"))
            val f = fp(addons = listOf(hashAddonKey("addon-1")), binge = "g")
            harness.sourceMemoryRepository.nextProvider = { f }
            val request = defaultTestRequest.copy(autoResume = true)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel(PlaybackCapabilities(supportsTorrent = true))
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(request))
            runCurrent()

            val hit1 = cand(key = "hit1", addon = "addon-1", binge = "g")
            streamFlow.emit(
                StreamsState(items = listOf(hit1), answered = 1, total = 2, failures = emptyList(), done = false),
            )
            runCurrent()
            assertEquals(1, effects.count { it is StreamsEffect.PlayStream })

            val hit2 = cand(key = "hit2", addon = "addon-1", binge = "g")
            streamFlow.emit(
                StreamsState(items = listOf(hit1, hit2), answered = 2, total = 2, failures = emptyList(), done = true),
            )
            runCurrent()
            assertEquals(1, effects.count { it is StreamsEffect.PlayStream })
            job.cancel()
        }

    @Test
    fun AR10_plainPlay_withFingerprint_noAutoStart_butBadge() =
        runTest {
            harness.addonRepository.activeAddonsFlow.value =
                listOf(createTestStreamAddon("addon-1", "Addon 1", transportUrl = "addon-1"))
            val f = fp(addons = listOf(hashAddonKey("addon-1")), binge = "g")
            harness.sourceMemoryRepository.nextProvider = { f }
            val request = defaultTestRequest.copy(autoResume = false)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel(PlaybackCapabilities(supportsTorrent = true))
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(request))
            advanceUntilIdle()

            val hit = cand(key = "hit", addon = "addon-1", binge = "g")
            streamFlow.emit(
                StreamsState(items = listOf(hit), answered = 1, total = 1, failures = emptyList(), done = true),
            )
            advanceUntilIdle()

            assertTrue(effects.isEmpty())
            assertEquals("hit", viewModel.uiState.value.lastUsedKey)
            assertEquals(ResumeUi.None, viewModel.uiState.value.resume)
            job.cancel()
        }

    @Test
    fun AR11_badge_isOnTheBestMatchOnly() =
        runTest {
            harness.addonRepository.activeAddonsFlow.value =
                listOf(createTestStreamAddon("addon-1", "Addon 1", transportUrl = "addon-1"))
            val f = fp(addons = listOf(hashAddonKey("addon-1")), binge = "g").withFpMedia(res = 1080)
            harness.sourceMemoryRepository.nextProvider = { f }
            val request = defaultTestRequest.copy(autoResume = false)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(request))
            advanceUntilIdle()

            val bestMatch = cand(key = "best", addon = "addon-1", binge = "g").withMedia(res = 1080)
            val goodMatch = cand(key = "good", addon = "addon-1", binge = "g").withMedia(res = 720)
            streamFlow.emit(
                StreamsState(
                    items = listOf(goodMatch, bestMatch),
                    answered = 1,
                    total = 1,
                    failures = emptyList(),
                    done = true,
                ),
            )
            advanceUntilIdle()

            assertEquals("best", viewModel.uiState.value.lastUsedKey)
        }

    @Test
    fun AR12_movieKey_usesMetaIdTwice() =
        runTest {
            harness.sourceMemoryRepository.nextProvider = { null }
            val movieRequest =
                StreamsRequest(
                    type = "movie",
                    metaId = "kitsu:1",
                    videoId = "kitsu:1:1",
                    title = "Movie",
                    autoResume = true,
                )
            harness.streamRepository.stubFlows(MutableSharedFlow())

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(movieRequest))
            advanceUntilIdle()

            assertEquals(listOf("kitsu:1|kitsu:1"), harness.sourceMemoryRepository.requestedKeys)
        }

    @Test
    fun AR13_fingerprintReadFails_treatedAsNone_noCrash() =
        runTest {
            harness.sourceMemoryRepository.nextProvider = { throw IOException("disk read error") }
            harness.playerPrefsRepository.quickPlayFlow.value = true
            val request = defaultTestRequest.copy(autoResume = true)
            val s1 = createTestParsedStream("s1", resolution = 1080)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(request))
            advanceUntilIdle()

            streamFlow.emit(
                StreamsState(items = listOf(s1), answered = 1, total = 1, failures = emptyList(), done = true),
            )
            advanceUntilIdle()

            assertEquals(ResumeUi.None, viewModel.uiState.value.resume)
            assertEquals(listOf<StreamsEffect>(StreamsEffect.PlayStream(request, s1)), effects)
            job.cancel()
        }

    @Test
    fun AR15_clearedViewModel_cancelsThePendingWait() =
        runTest {
            harness.addonRepository.activeAddonsFlow.value =
                listOf(createTestStreamAddon("addon-1", "Addon 1", transportUrl = "addon-1"))
            val f = fp(addons = listOf(hashAddonKey("addon-1")), binge = "g")
            harness.sourceMemoryRepository.nextProvider = { f }
            val request = defaultTestRequest.copy(autoResume = true)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val store = ViewModelStore()
            val factory =
                object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(
                        modelClass: KClass<T>,
                        extras: androidx.lifecycle.viewmodel.CreationExtras,
                    ): T = modelClass.cast(harness.createViewModel())
                }
            val viewModel = ViewModelProvider.create(store, factory)[StreamsViewModel::class]
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(request))
            runCurrent()

            val miss = cand(key = "miss", addon = "addon-1", binge = "other").withMedia(res = 720)
            streamFlow.emit(
                StreamsState(items = listOf(miss), answered = 0, total = 1, failures = emptyList(), done = false),
            )
            runCurrent()
            assertEquals(ResumeUi.Looking, viewModel.uiState.value.resume)

            store.clear()
            advanceTimeBy(12_000L)
            runCurrent()

            assertTrue(effects.isEmpty())
            assertEquals(ResumeUi.Looking, viewModel.uiState.value.resume)
            job.cancel()
        }

    @Test
    fun SH1_sourceHintKey_isUsedToReadTheFingerprint() =
        runTest {
            harness.sourceMemoryRepository.nextProvider = { null }
            val request = defaultTestRequest.copy(sourceHintKey = "k|k")
            harness.streamRepository.stubFlows(MutableSharedFlow())

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(request))
            advanceUntilIdle()

            assertEquals(listOf("k|k"), harness.sourceMemoryRepository.requestedKeys)
        }

    @Test
    fun SH2_noSourceHintKey_usesTheOwnKey() =
        runTest {
            harness.sourceMemoryRepository.nextProvider = { null }
            val request = defaultTestRequest.copy(sourceHintKey = null)
            harness.streamRepository.stubFlows(MutableSharedFlow())

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(request))
            advanceUntilIdle()

            assertEquals(listOf("tt123456|tt123456"), harness.sourceMemoryRepository.requestedKeys)
        }

    @Test
    fun SH3_sourceHintKey_doesNotChangeAnythingElse() =
        runTest {
            harness.addonRepository.activeAddonsFlow.value =
                listOf(createTestStreamAddon("addon-1", "Addon 1", transportUrl = "addon-1"))
            val f = fp(addons = listOf(hashAddonKey("addon-1")), binge = "g")
            harness.sourceMemoryRepository.nextProvider = { key -> if (key == "hint|hint") f else null }
            val request = defaultTestRequest.copy(autoResume = true, sourceHintKey = "hint|hint")
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel(PlaybackCapabilities(supportsTorrent = true))
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(request))
            runCurrent()

            val hit = cand(key = "hit", addon = "addon-1", binge = "g")
            streamFlow.emit(
                StreamsState(items = listOf(hit), answered = 1, total = 1, failures = emptyList(), done = true),
            )
            runCurrent()

            assertEquals(listOf<StreamsEffect>(StreamsEffect.PlayStream(request, hit)), effects)
            assertEquals("hit", viewModel.uiState.value.lastUsedKey)
            job.cancel()
        }
}
