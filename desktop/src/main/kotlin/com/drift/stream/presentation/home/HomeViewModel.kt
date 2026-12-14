package com.drift.stream.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drift.stream.data.remote.addon.HomeRowLoader
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.HomeRowSpec
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.repository.ActiveProfileProvider
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.ContentPrefsRepository
import com.drift.stream.domain.repository.LibraryRepository
import com.drift.stream.domain.repository.ProgressRepository
import com.drift.stream.domain.usecase.BuildHomeRows
import com.drift.stream.domain.usecase.EnsureDefaultAddons
import com.drift.stream.domain.usecase.isAdultContent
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val OFFLINE_FAILURE_THRESHOLD = 2

data class HomeRepositories(
    val addonRepository: AddonRepository,
    val libraryRepository: LibraryRepository,
    val progressRepository: ProgressRepository,
    val contentPrefsRepository: ContentPrefsRepository,
    val activeProfileProvider: ActiveProfileProvider,
)

class HomeViewModel(
    private val repositories: HomeRepositories,
    private val ensureDefaultAddons: EnsureDefaultAddons,
    private val homeRowLoader: HomeRowLoader,
    private val dispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val buildHomeRows = BuildHomeRows()

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val continueWatching: List<ContinueWatchingItem>
        get() = _uiState.value.continueWatching

    val watchlistIds: Set<String>
        get() = _uiState.value.watchlistIds

    private val _effects = MutableSharedFlow<HomeEffect>()
    val effects: SharedFlow<HomeEffect> = _effects.asSharedFlow()

    private val rowStates = mutableMapOf<String, HomeRow>()
    private val rowJobs = mutableMapOf<String, Job>()
    private var seedJob: Job? = null
    private var currentSpecs: List<HomeRowSpec> = emptyList()
    private var hasAddons = false
    private var seedFailed = false
    private var isRefreshing = false
    private var isFamilyMode = true

    private val watchlistController =
        PosterWatchlistController(
            libraryRepository = repositories.libraryRepository,
            progressRepository = repositories.progressRepository,
            scope = viewModelScope,
        )

    init {
        observeActiveProfile()
        observeState()
    }

    fun onEvent(event: HomeEvent) {
        when (event) {
            is HomeEvent.Retry -> {
                onRetryRow(event.key)
            }

            is HomeEvent.Refresh -> {
                onRefresh()
            }

            is HomeEvent.RetrySeed -> {
                runSeed()
            }

            is HomeEvent.ToggleWatchlist -> {
                watchlistController.toggle(event.item)
            }

            is HomeEvent.ConfirmRemoveWatchlist -> {
                watchlistController.confirmRemove(event.item)
            }

            is HomeEvent.DismissRemoveDialog -> {
                watchlistController.dismissRemoveDialog()
            }

            is HomeEvent.RemoveContinue -> {
                viewModelScope.launch {
                    repositories.progressRepository.removeFromContinueWatching(event.metaId)
                }
            }
        }
    }

    private fun observeActiveProfile() {
        viewModelScope.launch {
            repositories.activeProfileProvider.activeProfileId
                .filterNotNull()
                .distinctUntilChanged()
                .collect {
                    seedJob?.cancel()
                    seedFailed = false
                    recomputeUiState()
                    seedJob = launchSeedJob()
                }
        }
    }

    private fun observeState() {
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
            repositories.progressRepository.observeContinueWatching().collectLatest { items ->
                _uiState.update { it.copy(continueWatching = items) }
            }
        }
        viewModelScope.launch {
            combine(
                repositories.addonRepository.observeAll(),
                repositories.addonRepository.observeActive(),
            ) { all, active ->
                all to active
            }.collectLatest { (all, active) ->
                hasAddons = all.isNotEmpty()
                val specs = withContext(dispatcher) { buildHomeRows(active) }
                syncRowsWithSpecs(specs)
                recomputeUiState()
            }
        }
    }

    private fun syncRowsWithSpecs(specs: List<HomeRowSpec>) {
        currentSpecs = specs
        val newKeySet = specs.map { it.key }.toSet()
        val removedKeys = rowStates.keys - newKeySet
        for (key in removedKeys) {
            rowJobs.remove(key)?.cancel()
            rowStates.remove(key)
        }
        for (spec in specs) {
            if (spec.key !in rowStates) {
                rowStates[spec.key] = HomeRow(spec = spec, status = RowStatus.Loading)
                loadRow(spec, force = false)
            }
        }
    }

    private fun loadRow(
        spec: HomeRowSpec,
        force: Boolean,
    ) {
        rowJobs[spec.key]?.cancel()
        rowStates[spec.key] = HomeRow(spec = spec, status = RowStatus.Loading)
        recomputeUiState()

        rowJobs[spec.key] =
            viewModelScope.launch {
                val outcome = homeRowLoader.load(spec, force = force)
                if (spec.key in rowStates) {
                    rowStates[spec.key] = HomeRow(spec = spec, status = outcome.toRowStatus())
                    recomputeUiState()
                }
            }
    }

    private fun onRetryRow(key: String) {
        val spec = rowStates[key]?.spec ?: currentSpecs.find { it.key == key } ?: return
        loadRow(spec, force = true)
    }

    private fun onRefresh() {
        if (seedFailed) {
            runSeed()
        }
        isRefreshing = true
        recomputeUiState()

        viewModelScope.launch {
            homeRowLoader.clearAll()
            val jobs =
                currentSpecs.map { spec ->
                    rowJobs[spec.key]?.cancel()
                    rowStates[spec.key] = HomeRow(spec = spec, status = RowStatus.Loading)
                    launch {
                        val outcome = homeRowLoader.load(spec, force = true)
                        if (spec.key in rowStates) {
                            rowStates[spec.key] = HomeRow(spec = spec, status = outcome.toRowStatus())
                            recomputeUiState()
                        }
                    }
                }
            recomputeUiState()
            jobs.joinAll()
            isRefreshing = false
            recomputeUiState()
        }
    }

    private fun runSeed() {
        seedJob?.cancel()
        seedFailed = false
        recomputeUiState()
        seedJob = launchSeedJob()
    }

    private fun launchSeedJob(): Job =
        viewModelScope.launch {
            when (ensureDefaultAddons()) {
                is Outcome.Success -> {
                    seedFailed = false
                    recomputeUiState()
                }

                is Outcome.Failure -> {
                    seedFailed = true
                    recomputeUiState()
                }
            }
        }

    private fun recomputeUiState() {
        val orderedRows = currentSpecs.mapNotNull { rowStates[it.key] }
        val filteredRows = orderedRows.mapNotNull { filterRowForFamilyMode(it, isFamilyMode) }
        val networkFailures =
            filteredRows.count {
                it.status is RowStatus.Failed && it.status.error is AppError.Network
            }
        val anyLoading = filteredRows.any { it.status is RowStatus.Loading }
        val offline = networkFailures >= OFFLINE_FAILURE_THRESHOLD && !anyLoading

        _uiState.update {
            it.copy(
                rows = filteredRows,
                hasAddons = hasAddons,
                hasCatalogRows = currentSpecs.isNotEmpty(),
                seedFailed = seedFailed,
                offline = offline,
                isRefreshing = isRefreshing,
            )
        }
    }
}

private fun filterRowForFamilyMode(
    row: HomeRow,
    isFamilyMode: Boolean,
): HomeRow? {
    val status = row.status
    if (status !is RowStatus.Loaded) return row
    val items = if (isFamilyMode) status.items.filterNot { it.isAdultContent() } else status.items
    return if (isFamilyMode && status.items.isNotEmpty() && items.isEmpty()) {
        null
    } else {
        row.copy(status = RowStatus.Loaded(items))
    }
}

private fun Outcome<List<MetaPreview>>.toRowStatus(): RowStatus =
    when (this) {
        is Outcome.Success -> RowStatus.Loaded(value)
        is Outcome.Failure -> RowStatus.Failed(error)
    }
