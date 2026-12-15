package com.drift.stream.presentation.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drift.stream.data.remote.addon.DiscoverPageLoader
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.DiscoverCatalog
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.ContentPrefsRepository
import com.drift.stream.domain.repository.LibraryRepository
import com.drift.stream.domain.repository.ProgressRepository
import com.drift.stream.domain.repository.SearchHistoryRepository
import com.drift.stream.domain.usecase.SEARCH_DEBOUNCE_MS
import com.drift.stream.domain.usecase.SEARCH_MAX_PARALLEL
import com.drift.stream.domain.usecase.SEARCH_ROW_LIMIT
import com.drift.stream.domain.usecase.buildSearchCatalogs
import com.drift.stream.domain.usecase.isAdultContent
import com.drift.stream.domain.usecase.isSearchable
import com.drift.stream.domain.usecase.normalizeSearchQuery
import com.drift.stream.presentation.poster.PosterWatchlistController
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

data class SearchRepositories(
    val addonRepository: AddonRepository,
    val contentPrefsRepository: ContentPrefsRepository,
    val libraryRepository: LibraryRepository,
    val progressRepository: ProgressRepository,
    val searchHistoryRepository: SearchHistoryRepository,
)

class SearchViewModel(
    private val repositories: SearchRepositories,
    private val loader: DiscoverPageLoader,
    private val dispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val effects: Flow<Nothing> = emptyFlow()

    private val watchlistController =
        PosterWatchlistController(
            libraryRepository = repositories.libraryRepository,
            progressRepository = repositories.progressRepository,
            scope = viewModelScope,
        )

    private var activeSearchJob: Job? = null
    private var debounceJob: Job? = null
    private var currentNormalizedQuery: String = ""
    private var isFamilyMode: Boolean = false
    private var currentCatalogs: List<DiscoverCatalog> = emptyList()

    private sealed interface CatalogResult {
        data object Loading : CatalogResult

        data class Success(
            val items: List<MetaPreview>,
        ) : CatalogResult

        data class Failure(
            val error: AppError,
        ) : CatalogResult
    }

    private val catalogResults = mutableMapOf<String, CatalogResult>()

    init {
        observeRepositories()
    }

    private fun observeRepositories() {
        viewModelScope.launch {
            repositories.contentPrefsRepository.familyMode.collectLatest { enabled ->
                isFamilyMode = enabled
                recomputeUiState()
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
        viewModelScope.launch {
            repositories.searchHistoryRepository.observeHistory().collectLatest { history ->
                _uiState.update { it.copy(history = history) }
            }
        }
        viewModelScope.launch {
            repositories.addonRepository.observeActive().collectLatest { addons ->
                val newCatalogs = withContext(dispatcher) { buildSearchCatalogs(addons) }
                if (newCatalogs != currentCatalogs) {
                    currentCatalogs = newCatalogs
                    if (isSearchable(currentNormalizedQuery)) {
                        executeSearch(currentNormalizedQuery, saveToHistory = false)
                    }
                }
            }
        }
    }

    fun onEvent(event: SearchEvent) {
        when (event) {
            is SearchEvent.QueryChanged -> {
                handleQueryChanged(event.raw)
            }

            is SearchEvent.Submit -> {
                submitQuery(_uiState.value.rawQuery)
            }

            is SearchEvent.UseRecent -> {
                _uiState.update { it.copy(rawQuery = event.query) }
                submitQuery(event.query)
            }

            is SearchEvent.ClearQuery -> {
                handleClearQuery()
            }

            is SearchEvent.RemoveRecent -> {
                viewModelScope.launch { repositories.searchHistoryRepository.remove(event.query) }
            }

            is SearchEvent.ClearHistory -> {
                viewModelScope.launch { repositories.searchHistoryRepository.clear() }
            }

            is SearchEvent.Retry -> {
                if (isSearchable(currentNormalizedQuery)) {
                    executeSearch(currentNormalizedQuery, saveToHistory = false, onlyFailed = true)
                }
            }

            is SearchEvent.ResultOpened -> {
                if (isSearchable(currentNormalizedQuery)) {
                    viewModelScope.launch { repositories.searchHistoryRepository.save(currentNormalizedQuery) }
                }
            }

            is SearchEvent.ToggleWatchlist -> {
                watchlistController.toggle(event.item)
            }

            is SearchEvent.ConfirmRemoveWatchlist -> {
                watchlistController.confirmRemove(event.item)
            }

            is SearchEvent.DismissRemoveDialog -> {
                watchlistController.dismissRemoveDialog()
            }
        }
    }

    private fun handleQueryChanged(raw: String) {
        val normalized = normalizeSearchQuery(raw)
        _uiState.update { it.copy(rawQuery = raw) }
        if (normalized == currentNormalizedQuery) return

        currentNormalizedQuery = normalized
        debounceJob?.cancel()
        activeSearchJob?.cancel()
        catalogResults.clear()

        when {
            normalized.isEmpty() -> {
                resetResultsToPhase("", SearchPhase.Idle)
            }

            !isSearchable(normalized) -> {
                resetResultsToPhase(normalized, SearchPhase.TooShort)
            }

            else -> {
                debounceJob =
                    viewModelScope.launch {
                        delay(SEARCH_DEBOUNCE_MS)
                        executeSearch(normalized, saveToHistory = false)
                    }
            }
        }
    }

    private fun submitQuery(rawQuery: String) {
        val normalized = normalizeSearchQuery(rawQuery)
        if (isSearchable(normalized)) {
            debounceJob?.cancel()
            currentNormalizedQuery = normalized
            executeSearch(normalized, saveToHistory = true)
        }
    }

    private fun handleClearQuery() {
        debounceJob?.cancel()
        activeSearchJob?.cancel()
        currentNormalizedQuery = ""
        catalogResults.clear()
        _uiState.update {
            it.copy(
                rawQuery = "",
                normalizedQuery = "",
                phase = SearchPhase.Idle,
                isSearching = false,
                failedCount = 0,
                rows = emptyList(),
            )
        }
    }

    private fun executeSearch(
        query: String,
        saveToHistory: Boolean,
        onlyFailed: Boolean = false,
    ) {
        debounceJob?.cancel()
        if (saveToHistory && isSearchable(query)) {
            viewModelScope.launch { repositories.searchHistoryRepository.save(query) }
        }
        if (currentCatalogs.isEmpty()) {
            resetResultsToPhase(query, SearchPhase.NoSearchAddons)
            return
        }
        val targets =
            if (onlyFailed) {
                currentCatalogs.filter { catalogResults[it.key] is CatalogResult.Failure }
            } else {
                activeSearchJob?.cancel()
                catalogResults.clear()
                currentCatalogs
            }
        if (targets.isEmpty()) return

        for (catalog in targets) {
            catalogResults[catalog.key] = CatalogResult.Loading
        }
        recomputeUiState()
        launchCatalogRequests(targets, query)
    }

    private fun launchCatalogRequests(
        targets: List<DiscoverCatalog>,
        query: String,
    ) {
        val semaphore = Semaphore(SEARCH_MAX_PARALLEL)
        activeSearchJob =
            viewModelScope.launch {
                for (catalog in targets) {
                    launch {
                        semaphore.withPermit {
                            val outcome =
                                withContext(dispatcher) {
                                    loader.load(catalog, mapOf("search" to query))
                                }
                            catalogResults[catalog.key] =
                                when (outcome) {
                                    is Outcome.Success -> CatalogResult.Success(outcome.value.take(SEARCH_ROW_LIMIT))
                                    is Outcome.Failure -> CatalogResult.Failure(outcome.error)
                                }
                            recomputeUiState()
                        }
                    }
                }
            }
    }

    private fun resetResultsToPhase(
        normalizedQuery: String,
        phase: SearchPhase,
    ) {
        _uiState.update {
            it.copy(
                normalizedQuery = normalizedQuery,
                phase = phase,
                isSearching = false,
                failedCount = 0,
                rows = emptyList(),
            )
        }
    }

    private fun recomputeUiState() {
        if (!isSearchable(currentNormalizedQuery)) return
        if (currentCatalogs.isEmpty()) {
            resetResultsToPhase(currentNormalizedQuery, SearchPhase.NoSearchAddons)
            return
        }

        val visibleRows =
            currentCatalogs.mapNotNull { catalog ->
                extractVisibleRow(catalog, catalogResults[catalog.key], isFamilyMode)
            }
        val anyLoading =
            currentCatalogs.any {
                catalogResults[it.key] is CatalogResult.Loading || catalogResults[it.key] == null
            }
        val failures = currentCatalogs.mapNotNull { catalogResults[it.key] as? CatalogResult.Failure }
        val failedCount = failures.size
        val firstError = failures.firstOrNull()?.error

        val phase =
            when {
                visibleRows.isNotEmpty() -> SearchPhase.Results
                anyLoading -> SearchPhase.Searching
                failedCount == currentCatalogs.size && firstError != null -> SearchPhase.Error(firstError)
                else -> SearchPhase.NoResults
            }

        _uiState.update {
            it.copy(
                normalizedQuery = currentNormalizedQuery,
                phase = phase,
                isSearching = anyLoading,
                failedCount = failedCount,
                rows = visibleRows,
            )
        }
    }

    private companion object {
        fun extractVisibleRow(
            catalog: DiscoverCatalog,
            res: CatalogResult?,
            familyMode: Boolean,
        ): SearchRow? {
            if (res !is CatalogResult.Success) return null
            val filtered = if (familyMode) res.items.filter { !it.isAdultContent() } else res.items
            return if (filtered.isNotEmpty()) SearchRow(catalog = catalog, items = filtered) else null
        }
    }
}
