package com.drift.stream.presentation.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drift.stream.data.remote.addon.DiscoverPageLoader
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.DiscoverCatalog
import com.drift.stream.domain.model.DiscoverSelection
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.ContentPrefsRepository
import com.drift.stream.domain.repository.LibraryRepository
import com.drift.stream.domain.repository.ProgressRepository
import com.drift.stream.domain.usecase.PagingState
import com.drift.stream.domain.usecase.applyPage
import com.drift.stream.domain.usecase.buildDiscoverCatalogs
import com.drift.stream.domain.usecase.discoverExtra
import com.drift.stream.domain.usecase.discoverTypes
import com.drift.stream.domain.usecase.genreKind
import com.drift.stream.domain.usecase.gridShapeOf
import com.drift.stream.domain.usecase.isAdultContent
import com.drift.stream.domain.usecase.nextSkip
import com.drift.stream.domain.usecase.resolveDiscoverSelection
import com.drift.stream.presentation.poster.PosterWatchlistController
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DiscoverViewModel(
    private val addonRepository: AddonRepository,
    private val contentPrefsRepository: ContentPrefsRepository,
    libraryRepository: LibraryRepository,
    progressRepository: ProgressRepository,
    private val loader: DiscoverPageLoader,
    private val dispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val _uiState = MutableStateFlow(DiscoverUiState())
    val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<DiscoverEffect>()
    val effects: SharedFlow<DiscoverEffect> = _effects.asSharedFlow()

    private val watchlistController =
        PosterWatchlistController(
            libraryRepository = libraryRepository,
            progressRepository = progressRepository,
            scope = viewModelScope,
        )

    private var catalogs: List<DiscoverCatalog> = emptyList()
    private var selection: DiscoverSelection? = null
    private val lastCatalogByType = mutableMapOf<String, String>()
    private var rawPaging = PagingState(items = emptyList(), pagesLoaded = 0, hasMore = true)
    private var isFamilyMode = false

    private var currentLoadJob: Job? = null
    private var currentRequestId = 0L
    private var isLoadingMore = false

    init {
        startObserving()
    }

    fun onEvent(event: DiscoverEvent) {
        when (event) {
            is DiscoverEvent.SelectType,
            is DiscoverEvent.SelectCatalog,
            is DiscoverEvent.SelectGenre,
            -> {
                applySelection(handleUserSelection(selection, catalogs, lastCatalogByType, event))
            }

            is DiscoverEvent.Retry -> {
                if (selection != null) {
                    if (_uiState.value.footer is DiscoverFooter.Error) {
                        handleLoadMore()
                    } else if (_uiState.value.phase is DiscoverPhase.Error) {
                        loadPage1()
                    }
                }
            }

            is DiscoverEvent.LoadMore -> {
                handleLoadMore()
            }

            is DiscoverEvent.Refresh -> {
                handleRefresh()
            }

            is DiscoverEvent.ToggleWatchlist -> {
                watchlistController.toggle(event.item)
            }

            is DiscoverEvent.ConfirmRemoveWatchlist -> {
                watchlistController.confirmRemove(event.item)
            }

            is DiscoverEvent.DismissRemoveDialog -> {
                watchlistController.dismissRemoveDialog()
            }
        }
    }

    private fun startObserving() {
        viewModelScope.launch {
            combine(
                addonRepository.observeAll(),
                addonRepository.observeActive(),
            ) { all, active -> all to active }
                .collectLatest { (all, active) ->
                    processAddonsUpdate(all, active)
                }
        }
        viewModelScope.launch {
            contentPrefsRepository.familyMode.collectLatest { enabled ->
                isFamilyMode = enabled
                recomputeVisibleItems()
            }
        }
        viewModelScope.launch {
            watchlistController.state.collectLatest { watchlist ->
                _uiState.update {
                    it.copy(
                        watchlistIds = watchlist.watchlistIds,
                        listStatuses = watchlist.listStatuses,
                        posterMarks = watchlist.posterMarks,
                        confirmRemoveItem = watchlist.confirmRemoveItem,
                    )
                }
            }
        }
    }

    private suspend fun processAddonsUpdate(
        all: List<Addon>,
        active: List<Addon>,
    ) {
        if (all.isEmpty()) {
            resetToEmptyPhase(DiscoverPhase.NoAddons)
            return
        }

        catalogs = withContext(dispatcher) { buildDiscoverCatalogs(active) }
        if (catalogs.isEmpty()) {
            resetToEmptyPhase(DiscoverPhase.NoCatalogs)
            return
        }

        val newSelection = resolveDiscoverSelection(catalogs, selection, lastCatalogByType)
        if (newSelection != selection) {
            selection = newSelection
            newSelection?.let { lastCatalogByType[it.type] = it.catalogKey }
            loadPage1()
        } else {
            updateHeaderUi()
        }
    }

    private fun resetToEmptyPhase(phase: DiscoverPhase) {
        currentLoadJob?.cancel()
        catalogs = emptyList()
        selection = null
        rawPaging = PagingState(emptyList(), 0, false)
        _uiState.update { clearedDiscoverUiState(it, phase) }
    }

    private fun applySelection(newSelection: DiscoverSelection?) {
        if (newSelection != null) {
            selection = newSelection
            lastCatalogByType[newSelection.type] = newSelection.catalogKey
            loadPage1()
        }
    }

    private fun handleLoadMore() {
        val currentSel = selection
        val catalog = catalogs.find { it.key == currentSel?.catalogKey }
        val idle = !isLoadingMore && !_uiState.value.isRefreshing
        if (currentSel == null || catalog == null ||
            !isLoadMoreReady(_uiState.value.phase, rawPaging.hasMore, idle)
        ) {
            return
        }

        isLoadingMore = true
        _uiState.update { it.copy(footer = DiscoverFooter.Loading) }
        val reqId = currentRequestId

        viewModelScope.launch(dispatcher) {
            val skip = nextSkip(rawPaging)
            val outcome = loader.load(catalog, discoverExtra(catalog, currentSel.genre, skip))
            if (reqId == currentRequestId) {
                isLoadingMore = false
                when (outcome) {
                    is Outcome.Failure -> {
                        _uiState.update { it.copy(footer = DiscoverFooter.Error(outcome.error)) }
                    }

                    is Outcome.Success -> {
                        rawPaging = applyPage(rawPaging, outcome.value, catalog)
                        val visible = rawPaging.items.filter { !isFamilyMode || !it.isAdultContent() }
                        _uiState.update {
                            it.copy(
                                items = visible,
                                footer = DiscoverFooter.None,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun handleRefresh() {
        val currentSel = selection
        val catalog = catalogs.find { it.key == currentSel?.catalogKey }
        if (currentSel == null || catalog == null || _uiState.value.isRefreshing) {
            return
        }

        _uiState.update { it.copy(isRefreshing = true) }
        val reqId = currentRequestId

        viewModelScope.launch(dispatcher) {
            val outcome = loader.load(catalog, discoverExtra(catalog, currentSel.genre, 0))
            if (reqId == currentRequestId) {
                when (outcome) {
                    is Outcome.Failure -> {
                        _uiState.update { it.copy(isRefreshing = false) }
                        _effects.emit(DiscoverEffect.RefreshFailed)
                    }

                    is Outcome.Success -> {
                        val finalPaging = pageUntilVisible(catalog, currentSel.genre, outcome.value, reqId)
                        if (reqId == currentRequestId) {
                            rawPaging = finalPaging
                            val visible = finalPaging.items.filter { !isFamilyMode || !it.isAdultContent() }
                            val phase = if (visible.isEmpty()) DiscoverPhase.Empty else DiscoverPhase.Content
                            _uiState.update {
                                it.copy(
                                    phase = phase,
                                    items = visible,
                                    gridShape = gridShapeOf(finalPaging.items),
                                    footer = DiscoverFooter.None,
                                    isRefreshing = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun loadPage1() {
        val currentSel = selection ?: return
        val catalog = catalogs.find { it.key == currentSel.catalogKey } ?: return

        currentLoadJob?.cancel()
        isLoadingMore = false
        rawPaging = PagingState(items = emptyList(), pagesLoaded = 0, hasMore = true)
        updateHeaderUi(phase = DiscoverPhase.Loading, items = emptyList())

        val reqId = ++currentRequestId
        currentLoadJob =
            viewModelScope.launch(dispatcher) {
                val outcome = loader.load(catalog, discoverExtra(catalog, currentSel.genre, 0))
                if (reqId == currentRequestId) {
                    when (outcome) {
                        is Outcome.Failure -> {
                            _uiState.update { it.copy(phase = DiscoverPhase.Error(outcome.error)) }
                        }

                        is Outcome.Success -> {
                            val finalPaging = pageUntilVisible(catalog, currentSel.genre, outcome.value, reqId)
                            if (reqId == currentRequestId) {
                                rawPaging = finalPaging
                                val visible = finalPaging.items.filter { !isFamilyMode || !it.isAdultContent() }
                                val phase = if (visible.isEmpty()) DiscoverPhase.Empty else DiscoverPhase.Content
                                _uiState.update {
                                    it.copy(
                                        phase = phase,
                                        items = visible,
                                        gridShape = gridShapeOf(finalPaging.items),
                                        footer = DiscoverFooter.None,
                                    )
                                }
                            }
                        }
                    }
                }
            }
    }

    private suspend fun pageUntilVisible(
        catalog: DiscoverCatalog,
        genre: String?,
        firstPageItems: List<MetaPreview>,
        reqId: Long,
    ): PagingState {
        var state = applyPage(PagingState(emptyList(), 0, true), firstPageItems, catalog)
        var visible = state.items.filter { !isFamilyMode || !it.isAdultContent() }

        while (visible.isEmpty() && state.hasMore) {
            val skip = nextSkip(state)
            val outcome = loader.load(catalog, discoverExtra(catalog, genre, skip))
            if (reqId != currentRequestId || outcome !is Outcome.Success) break
            state = applyPage(state, outcome.value, catalog)
            visible = state.items.filter { !isFamilyMode || !it.isAdultContent() }
        }
        return state
    }

    private fun recomputeVisibleItems() {
        val visible = rawPaging.items.filter { !isFamilyMode || !it.isAdultContent() }
        _uiState.update { current ->
            val newPhase =
                when (current.phase) {
                    is DiscoverPhase.Content, is DiscoverPhase.Empty -> {
                        if (visible.isEmpty()) DiscoverPhase.Empty else DiscoverPhase.Content
                    }

                    else -> {
                        current.phase
                    }
                }
            current.copy(items = visible, phase = newPhase)
        }
    }

    private fun updateHeaderUi(
        phase: DiscoverPhase? = null,
        items: List<MetaPreview>? = null,
    ) {
        val currentSel = selection
        val types = discoverTypes(catalogs)
        val selectedType = currentSel?.type
        val catalogsForType = catalogs.filter { it.type == selectedType }
        val currentCatalog = catalogsForType.find { it.key == currentSel?.catalogKey }

        val genreUi =
            currentCatalog?.genre?.let { genreSpec ->
                DiscoverGenreUi(
                    options = genreSpec.options,
                    selectedGenre = currentSel?.genre,
                    isRequired = genreSpec.required,
                    kind = genreKind(genreSpec.options),
                )
            }

        _uiState.update { current ->
            current.copy(
                phase = phase ?: current.phase,
                types = types,
                selectedType = selectedType,
                catalogs = catalogsForType,
                selectedCatalogKey = currentSel?.catalogKey,
                genreUi = genreUi,
                items = items ?: current.items,
            )
        }
    }
}
