package com.drift.stream.presentation.feature.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.EpisodeRef
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.toLibrarySnapshot
import com.drift.stream.domain.model.toPreview
import com.drift.stream.domain.repository.MetaResult
import com.drift.stream.domain.usecase.WatchActionsInput
import com.drift.stream.domain.usecase.groupEpisodes
import com.drift.stream.domain.usecase.isReleased
import com.drift.stream.domain.usecase.watchActions
import com.drift.stream.util.youtubeWatchUrlOrNull
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class DetailViewModel(
    val type: String,
    val id: String,
    private val dependencies: DetailDependencies,
) : ViewModel() {
    private val _uiState = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<DetailEffect>()
    val effects: SharedFlow<DetailEffect> = _effects.asSharedFlow()

    private var userSelectedSeason: Int? = null
    private var currentListStatus: ListStatus? = null
    private var progressEmitted: Boolean = false
    private var latestProgress: Map<String, EpisodeProgress>? = null

    init {
        loadMeta(forceRefresh = false)
        observeUserData()
    }

    fun onEvent(event: DetailEvent) {
        if (event is DetailEvent.Retry) {
            loadMeta(forceRefresh = false)
            return
        }
        val current = _uiState.value as? DetailUiState.Content ?: return
        handleContentEvent(event, current)
    }

    private fun handlePlaybackEvent(
        event: DetailEvent,
        content: DetailUiState.Content,
    ): Boolean =
        when (event) {
            DetailEvent.PlayMain -> {
                content.activeVideoId?.let { targetId ->
                    openStreamsSheet(targetId, content.meta.name, isResumable(content))
                }
                true
            }

            DetailEvent.ChooseSource -> {
                val targetId = content.activeVideoId
                if (isResumable(content) && targetId != null) {
                    openStreamsSheet(targetId, content.meta.name, autoResume = false)
                }
                true
            }

            is DetailEvent.PlayEpisode -> {
                handlePlayEpisode(content, event.videoId)
                true
            }

            DetailEvent.OpenTrailer -> {
                content.trailerUrl?.let { url ->
                    viewModelScope.launch { _effects.emit(DetailEffect.OpenUrl(url)) }
                }
                true
            }

            else -> {
                false
            }
        }

    private fun handleSheetEvent(event: DetailEvent): Boolean =
        when (event) {
            DetailEvent.DismissStreamsSheet -> {
                _uiState.updateContent {
                    it.copy(
                        showStreamsSheet = false,
                        streamsSheetVideoId = null,
                        streamsSheetTitle = null,
                        streamsSheetAutoResume = false,
                    )
                }
                true
            }

            DetailEvent.DismissWatchOptions -> {
                _uiState.updateContent { it.copy(showWatchOptionsSheet = false) }
                true
            }

            is DetailEvent.OpenAll -> {
                _uiState.updateContent { it.copy(allSheetKind = event.kind) }
                true
            }

            DetailEvent.DismissAllSheet -> {
                _uiState.updateContent { it.copy(allSheetKind = null) }
                true
            }

            else -> {
                false
            }
        }

    private fun handlePlayEpisode(
        content: DetailUiState.Content,
        videoId: String,
    ) {
        val video = content.meta.videos.find { it.id == videoId } ?: return
        if (!video.isReleased(dependencies.clock())) {
            viewModelScope.launch { _effects.emit(DetailEffect.ShowMessage("Not released yet")) }
        } else {
            openStreamsSheet(
                targetId = videoId,
                title = "${content.meta.name} - ${video.title}",
                autoResume = false,
            )
        }
    }

    private fun openStreamsSheet(
        targetId: String,
        title: String,
        autoResume: Boolean,
    ) {
        _uiState.updateContent {
            it.copy(
                showStreamsSheet = true,
                streamsSheetVideoId = targetId,
                streamsSheetTitle = title,
                streamsSheetAutoResume = autoResume,
            )
        }
    }

    private fun handleContentEvent(
        event: DetailEvent,
        content: DetailUiState.Content,
    ) {
        if (handlePlaybackEvent(event, content) || handleSheetEvent(event)) {
            return
        }
        when (event) {
            DetailEvent.Refresh -> {
                _uiState.value = content.copy(isRefreshing = true)
                loadMeta(forceRefresh = true)
            }

            DetailEvent.ToggleWatchlist -> {
                val newStatus = if (content.inWatchlist) null else ListStatus.PLAN_TO_WATCH
                viewModelScope.launch {
                    dependencies.libraryRepository.setStatus(
                        content.meta.toPreview().toLibrarySnapshot(),
                        newStatus,
                    )
                }
            }

            is DetailEvent.SetListStatus -> {
                viewModelScope.launch {
                    dependencies.libraryRepository.setStatus(
                        content.meta.toPreview().toLibrarySnapshot(),
                        event.status,
                    )
                }
            }

            DetailEvent.ToggleSynopsis -> {
                _uiState.updateContent { it.copy(isSynopsisExpanded = !it.isSynopsisExpanded) }
            }

            is DetailEvent.SelectSeason -> {
                userSelectedSeason = event.season
                _uiState.updateContent { it.copy(selectedSeason = event.season) }
            }

            is DetailEvent.ToggleWatched -> {
                val video = content.meta.videos.find { it.id == event.videoId }
                val isWatched = content.episodeProgress[event.videoId]?.watched == true
                viewModelScope.launch {
                    dependencies.progressRepository.setWatched(
                        meta = content.meta.toPreview(),
                        episode =
                            EpisodeRef(
                                videoId = event.videoId,
                                type = content.meta.type,
                                season = video?.season,
                                episode = video?.episode,
                            ),
                        watched = !isWatched,
                    )
                }
            }

            else -> {
                handleWatchEvent(event, content)
            }
        }
    }

    private fun handleWatchEvent(
        event: DetailEvent,
        content: DetailUiState.Content,
    ) {
        when (event) {
            DetailEvent.OpenWatchOptions -> {
                val actions =
                    watchActions(
                        WatchActionsInput(
                            type = content.meta.type,
                            videos = content.meta.videos,
                            progress = content.episodeProgress,
                            metaId = content.meta.id,
                            inWatchlist = content.inWatchlist,
                            selectedSeason = content.selectedSeason,
                            now = dependencies.clock(),
                        ),
                    )
                _uiState.updateContent { it.copy(showWatchOptionsSheet = true, watchActions = actions) }
            }

            is DetailEvent.ApplyWatchAction -> {
                _uiState.updateContent { it.copy(showWatchOptionsSheet = false) }
                if (requiresUnwatchConfirmation(event.action)) {
                    _uiState.updateContent { it.copy(pendingConfirmationAction = event.action) }
                } else {
                    viewModelScope.launch {
                        val msg = executeWatchAction(content, event.action, dependencies)
                        _effects.emit(DetailEffect.ShowMessage(msg))
                    }
                }
            }

            DetailEvent.ConfirmPending -> {
                content.pendingConfirmationAction?.let { action ->
                    _uiState.updateContent { it.copy(pendingConfirmationAction = null) }
                    viewModelScope.launch {
                        val msg = executeWatchAction(content, action, dependencies)
                        _effects.emit(DetailEffect.ShowMessage(msg))
                    }
                }
            }

            DetailEvent.CancelPending -> {
                _uiState.updateContent { it.copy(pendingConfirmationAction = null) }
            }

            else -> {}
        }
    }

    private fun loadMeta(forceRefresh: Boolean) {
        viewModelScope.launch {
            if (!forceRefresh) {
                _uiState.value = DetailUiState.Loading
            }
            when (val outcome = dependencies.metaRepository.getMeta(type, id, forceRefresh)) {
                is Outcome.Success -> {
                    updateWithResult(outcome.value)
                }

                is Outcome.Failure -> {
                    val current = _uiState.value
                    if (current is DetailUiState.Content) {
                        _uiState.value = current.copy(isRefreshing = false)
                        _effects.emit(DetailEffect.ShowMessage("Couldn't refresh."))
                    } else {
                        _uiState.value = DetailUiState.Error(outcome.error)
                    }
                }
            }
        }
    }

    private fun updateWithResult(result: MetaResult) {
        val meta = result.meta
        val seasons = if (meta.videos.isNotEmpty()) groupEpisodes(meta.videos) else emptyList()
        val trailerUrl = meta.trailers.firstNotNullOfOrNull { youtubeWatchUrlOrNull(it) }

        val currentContent = _uiState.value as? DetailUiState.Content
        val status = currentListStatus ?: currentContent?.listStatus
        val progress = latestProgress ?: currentContent?.episodeProgress.orEmpty()
        val synopsisExpanded = currentContent?.isSynopsisExpanded ?: false

        val selectedSeason = userSelectedSeason ?: calculateDefaultSeason(seasons, progress)
        val primaryPlay =
            if (progressEmitted) {
                buildPrimaryPlayState(meta, progress, dependencies.clock())
            } else {
                PrimaryPlayState.NotReady
            }

        _uiState.value =
            DetailUiState.Content(
                meta = meta,
                source = result.source,
                inWatchlist = status != null,
                listStatus = status,
                isSynopsisExpanded = synopsisExpanded,
                seasons = seasons,
                selectedSeason = selectedSeason,
                episodeProgress = progress,
                trailerUrl = trailerUrl,
                primaryPlay = primaryPlay,
                isRefreshing = false,
            )
    }

    private fun observeUserData() {
        viewModelScope.launch {
            combine(
                dependencies.libraryRepository.observeListStatuses(),
                dependencies.progressRepository.observeEpisodeProgress(id),
            ) { statuses, progressMap ->
                statuses[id] to progressMap
            }.collect { (listStatus, progressMap) ->
                progressEmitted = true
                latestProgress = progressMap
                currentListStatus = listStatus
                _uiState.updateContent { current ->
                    val inWatchlist = listStatus != null
                    val selectedSeason =
                        userSelectedSeason ?: calculateDefaultSeason(current.seasons, progressMap)
                    val primaryPlay = buildPrimaryPlayState(current.meta, progressMap, dependencies.clock())
                    val actions =
                        if (current.showWatchOptionsSheet) {
                            watchActions(
                                WatchActionsInput(
                                    type = current.meta.type,
                                    videos = current.meta.videos,
                                    progress = progressMap,
                                    metaId = current.meta.id,
                                    inWatchlist = inWatchlist,
                                    selectedSeason = selectedSeason,
                                    now = dependencies.clock(),
                                ),
                            )
                        } else {
                            current.watchActions
                        }

                    current.copy(
                        inWatchlist = inWatchlist,
                        listStatus = listStatus,
                        episodeProgress = progressMap,
                        selectedSeason = selectedSeason,
                        primaryPlay = primaryPlay,
                        watchActions = actions,
                    )
                }
            }
        }
    }
}

private inline fun MutableStateFlow<DetailUiState>.updateContent(
    crossinline transform: (DetailUiState.Content) -> DetailUiState.Content,
) {
    update { state ->
        if (state is DetailUiState.Content) transform(state) else state
    }
}
