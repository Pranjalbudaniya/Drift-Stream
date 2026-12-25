package com.drift.stream.presentation.streams

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.ParsedStream
import com.drift.stream.domain.model.PlaybackCapabilities
import com.drift.stream.domain.model.SourceFingerprint
import com.drift.stream.domain.model.StreamSort
import com.drift.stream.domain.model.supports
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.PlayerPrefsRepository
import com.drift.stream.domain.repository.SourceMemoryRepository
import com.drift.stream.domain.repository.StreamRepository
import com.drift.stream.domain.repository.StreamsState
import com.drift.stream.domain.usecase.ResumeInput
import com.drift.stream.domain.usecase.ResumeProgress
import com.drift.stream.domain.usecase.ResumeStep
import com.drift.stream.domain.usecase.StreamOrdering
import com.drift.stream.domain.usecase.decideResume
import com.drift.stream.domain.usecase.lastUsedKey
import com.drift.stream.domain.usecase.progressKeyFor
import com.drift.stream.resources.Res
import com.drift.stream.resources.streams_filename_copied
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RESUME_WAIT_MS = 12_000L

class StreamsViewModel(
    private val streamRepository: StreamRepository,
    private val addonRepository: AddonRepository,
    private val playerPrefsRepository: PlayerPrefsRepository,
    private val playbackCapabilities: PlaybackCapabilities,
    private val sourceMemoryRepository: SourceMemoryRepository,
    private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val _uiState = MutableStateFlow(StreamsUiState())
    val uiState: StateFlow<StreamsUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<StreamsEffect>()
    val effects: SharedFlow<StreamsEffect> = _effects.asSharedFlow()

    private var loadingJob: Job? = null
    private var addonJob: Job? = null
    private var waitJob: Job? = null
    private var fingerprintDeferred: Deferred<SourceFingerprint?>? = null
    private var cachedActiveAddons: List<Addon> = emptyList()
    private var addonsLoaded = false
    private var userPicked = false
    private var handled = false
    private var waitExpired = false

    private data class PrefSettings(
        val sort: StreamSort,
        val preferredLanguage: String?,
        val preferredQuality: Int?,
        val hideCam: Boolean,
    )

    init {
        viewModelScope.launch {
            combine(
                playerPrefsRepository.sort,
                playerPrefsRepository.preferredLanguage,
                playerPrefsRepository.preferredQuality,
                playerPrefsRepository.hideCam,
            ) { sort, lang, quality, hideCam ->
                PrefSettings(sort, lang, quality, hideCam)
            }.collect { prefs ->
                _uiState.update { state ->
                    val sorted = StreamsFilterReducer.updateSort(state, cachedActiveAddons, prefs.sort)
                    StreamsFilterReducer.updatePreferences(
                        sorted,
                        cachedActiveAddons,
                        prefs.preferredLanguage,
                        prefs.preferredQuality,
                        prefs.hideCam,
                    )
                }
            }
        }
    }

    fun onEvent(event: StreamsEvent) {
        if (handleActionOrFilterEvent(event)) return
        when (event) {
            is StreamsEvent.SetRequest -> {
                handleSetRequest(event.request)
            }

            StreamsEvent.ClearRequest -> {
                handleClearRequest()
            }

            is StreamsEvent.ShowDetails -> {
                _uiState.update { it.copy(detailsStream = event.stream) }
            }

            StreamsEvent.DismissDetails -> {
                _uiState.update { it.copy(detailsStream = null) }
            }

            is StreamsEvent.CopyFileName -> {
                viewModelScope.launch {
                    _effects.emit(StreamsEffect.CopyText(event.fileName))
                    _effects.emit(StreamsEffect.ShowMessage(Res.string.streams_filename_copied))
                }
            }

            StreamsEvent.Refresh -> {
                reload(failedOnly = false)
            }

            StreamsEvent.RetryFailed -> {
                reload(failedOnly = true)
            }

            StreamsEvent.FindStreams -> {
                viewModelScope.launch {
                    _effects.emit(StreamsEffect.NavigateToStore("STREAMS"))
                    _effects.emit(StreamsEffect.DismissSheet)
                }
            }

            StreamsEvent.Dismiss -> {
                viewModelScope.launch {
                    handleClearRequest()
                    _effects.emit(StreamsEffect.DismissSheet)
                }
            }

            else -> {
            }
        }
    }

    private fun handleActionOrFilterEvent(event: StreamsEvent): Boolean =
        when (event) {
            is StreamsEvent.PlayStream -> {
                userPicked = true
                _uiState.update { it.copy(resume = ResumeUi.None) }
                viewModelScope.launch { playStream(event.stream) }
                true
            }

            is StreamsEvent.CopyLink,
            is StreamsEvent.OpenLinkExternal,
            -> {
                StreamsViewModelHelpers.linkEffectFor(event)?.let { effect ->
                    viewModelScope.launch { _effects.emit(effect) }
                }
                true
            }

            is StreamsEvent.SelectSort -> {
                viewModelScope.launch { playerPrefsRepository.setSort(event.sort) }
                _uiState.update { StreamsFilterReducer.updateSort(it, cachedActiveAddons, event.sort) }
                true
            }

            StreamsEvent.ClearFilters -> {
                StreamFilterMemory.reset()
                _uiState.update { StreamsFilterReducer.clearFilters(it, cachedActiveAddons) }
                true
            }

            else -> {
                val updated = StreamsViewModelHelpers.updatedFiltersOrNull(_uiState.value, event)
                if (updated != null) {
                    _uiState.update { StreamsFilterReducer.updateFilters(it, cachedActiveAddons, updated) }
                }
                updated != null
            }
        }

    private fun handleSetRequest(request: StreamsRequest) {
        loadingJob?.cancel()
        addonJob?.cancel()
        waitJob?.cancel()
        fingerprintDeferred?.cancel()
        cachedActiveAddons = emptyList()
        addonsLoaded = false
        userPicked = false
        handled = false
        waitExpired = false
        _uiState.update {
            StreamsUiState(
                request = request,
                isLoading = true,
                selectedResolution = StreamFilterMemory.resolution,
                selectedLanguage = StreamFilterMemory.language,
                selectedType = StreamFilterMemory.type,
                cachedOnly = StreamFilterMemory.cachedOnly,
                selectedAddon = null,
                sort = it.sort,
                preferredLanguage = it.preferredLanguage,
                preferredQuality = it.preferredQuality,
                hideCam = it.hideCam,
                quickPlayHandled = false,
                resume = if (request.autoResume) ResumeUi.Looking else ResumeUi.None,
                lastUsedKey = null,
            )
        }
        val progressKey = request.sourceHintKey ?: progressKeyFor(request.type, request.metaId, request.videoId)
        fingerprintDeferred =
            viewModelScope.async {
                try {
                    sourceMemoryRepository.get(progressKey)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
        if (request.autoResume) {
            viewModelScope.launch {
                fingerprintDeferred?.await()
                evaluateResumeDecision()
            }
            waitJob =
                viewModelScope.launch {
                    delay(RESUME_WAIT_MS)
                    waitExpired = true
                    evaluateResumeDecision()
                }
        }
        observeActiveAddons(request)
        startLoading(request = request, forceRefresh = false, onlyAddons = null, mergeExisting = false)
    }

    private fun handleClearRequest() {
        loadingJob?.cancel()
        loadingJob = null
        addonJob?.cancel()
        addonJob = null
        waitJob?.cancel()
        fingerprintDeferred?.cancel()
        _uiState.update { StreamsUiState() }
    }

    private fun observeActiveAddons(request: StreamsRequest) {
        addonJob =
            viewModelScope.launch {
                addonRepository.observeActive().collect { activeList ->
                    val matching =
                        activeList.filter {
                            it.manifest.supports("stream", request.type, request.videoId)
                        }
                    cachedActiveAddons = matching
                    addonsLoaded = true
                    _uiState.update { StreamsFilterReducer.updateActiveAddons(it, matching) }
                    if (request.autoResume) {
                        evaluateResumeDecision()
                    }
                }
            }
    }

    private fun reload(failedOnly: Boolean) {
        val req = _uiState.value.request ?: return
        val failedUrls =
            if (failedOnly) {
                _uiState.value.failures
                    .map { it.transportUrl }
                    .filter { it.isNotBlank() }
                    .toSet()
            } else {
                null
            }
        if (!failedOnly || !failedUrls.isNullOrEmpty()) {
            loadingJob?.cancel()
            _uiState.update {
                it.copy(
                    isLoading = true,
                    quickPlayHandled = if (!failedOnly) false else it.quickPlayHandled,
                )
            }
            startLoading(
                request = req,
                forceRefresh = true,
                onlyAddons = failedUrls,
                mergeExisting = failedOnly,
            )
        }
    }

    private fun startLoading(
        request: StreamsRequest,
        forceRefresh: Boolean,
        onlyAddons: Set<String>?,
        mergeExisting: Boolean,
    ) {
        loadingJob =
            viewModelScope.launch {
                val initialItems = if (mergeExisting) _uiState.value.allStreams else emptyList()
                streamRepository
                    .streams(
                        type = request.type,
                        videoId = request.videoId,
                        forceRefresh = forceRefresh,
                        onlyAddons = onlyAddons,
                    ).collect { emission ->
                        processEmission(request, emission, initialItems)
                    }
            }
    }

    private suspend fun processEmission(
        request: StreamsRequest,
        emission: StreamsState,
        initialItems: List<ParsedStream>,
    ) {
        val combined =
            withContext(defaultDispatcher) {
                StreamsViewModelHelpers.enrichAndCombine(request, emission.items, initialItems)
            }

        _uiState.update {
            StreamsFilterReducer.buildEmissionState(
                state = it,
                emission = emission,
                combined = combined,
                matching = cachedActiveAddons,
            )
        }

        evaluateResumeDecision()
        val fp = awaitFingerprintSafely(fingerprintDeferred)
        val suppressQuickPlay = request.autoResume && fp != null

        if (emission.done && !_uiState.value.quickPlayHandled) {
            _uiState.update { it.copy(quickPlayHandled = true) }
            if (!suppressQuickPlay && playerPrefsRepository.quickPlay.first()) {
                val candidate =
                    StreamOrdering.bestPlayable(
                        list = combined,
                        capabilities = playbackCapabilities,
                        preferredLanguage = _uiState.value.preferredLanguage,
                        preferredQuality = _uiState.value.preferredQuality,
                    )
                if (candidate != null) {
                    playStream(candidate)
                }
            }
        }
    }

    private suspend fun evaluateResumeDecision() {
        val req = _uiState.value.request
        val deferred = fingerprintDeferred
        if (req == null || deferred == null) return
        val fp = awaitFingerprintSafely(deferred)
        val allStreams = _uiState.value.allStreams
        val key = lastUsedKey(fp, allStreams)
        _uiState.update { it.copy(lastUsedKey = key) }

        if (!req.autoResume) return

        val isAddonDisabled = StreamsViewModelHelpers.isResumeAddonDisabled(addonsLoaded, fp, cachedActiveAddons)
        val allDone = _uiState.value.isDone
        val step =
            decideResume(
                ResumeInput(
                    autoResume = req.autoResume,
                    fingerprint = fp,
                    streams = allStreams,
                    progress =
                        ResumeProgress(
                            addonAnswered = isAddonDisabled || allDone,
                            allDone = allDone,
                            waitExpired = waitExpired,
                            userPicked = userPicked,
                            handled = handled,
                        ),
                ),
            )

        if (step !is ResumeStep.Waiting) waitJob?.cancel()
        when (step) {
            ResumeStep.Waiting -> {
                _uiState.update { it.copy(resume = ResumeUi.Looking) }
            }

            is ResumeStep.Start -> {
                handled = true
                _uiState.update { it.copy(resume = ResumeUi.None) }
                playStream(step.stream)
            }

            ResumeStep.NotFound -> {
                handled = true
                _uiState.update { it.copy(resume = ResumeUi.NotFound) }
            }

            ResumeStep.NotApplicable -> {
                _uiState.update { it.copy(resume = ResumeUi.None) }
            }
        }
    }

    private suspend fun playStream(stream: ParsedStream) {
        val req = _uiState.value.request ?: return
        _effects.emit(StreamsEffect.PlayStream(req, stream))
    }

    private suspend fun awaitFingerprintSafely(deferred: Deferred<SourceFingerprint?>?): SourceFingerprint? =
        try {
            deferred?.await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
}
