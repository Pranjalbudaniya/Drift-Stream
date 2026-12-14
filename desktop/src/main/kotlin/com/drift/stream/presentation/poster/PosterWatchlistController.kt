package com.drift.stream.presentation.poster

import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterMark
import com.drift.stream.domain.model.toLibrarySnapshot
import com.drift.stream.domain.repository.LibraryRepository
import com.drift.stream.domain.repository.ProgressRepository
import com.drift.stream.domain.usecase.buildPosterMarks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PosterWatchlistState(
    val listStatuses: Map<String, ListStatus> = emptyMap(),
    val posterMarks: Map<String, PosterMark> = emptyMap(),
    val confirmRemoveItem: Pair<MetaPreview, ListStatus>? = null,
) {
    val watchlistIds: Set<String>
        get() = listStatuses.keys
}

class PosterWatchlistController(
    private val libraryRepository: LibraryRepository,
    private val progressRepository: ProgressRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(PosterWatchlistState())
    val state: StateFlow<PosterWatchlistState> = _state.asStateFlow()

    private var listStatusesMap: Map<String, ListStatus> = emptyMap()
    private var watchedMovieIdsSet: Set<String> = emptySet()

    init {
        scope.launch {
            libraryRepository.observeListStatuses().collectLatest { statuses ->
                listStatusesMap = statuses
                emitMarks()
            }
        }
        scope.launch {
            progressRepository.observeWatchedMovieIds().collectLatest { ids ->
                watchedMovieIdsSet = ids
                emitMarks()
            }
        }
    }

    fun toggle(item: MetaPreview) {
        val currentStatus = listStatusesMap[item.id]
        when (currentStatus) {
            null -> {
                scope.launch {
                    libraryRepository.setStatus(item.toLibrarySnapshot(), ListStatus.PLAN_TO_WATCH)
                }
            }

            ListStatus.PLAN_TO_WATCH -> {
                scope.launch {
                    libraryRepository.setStatus(item.toLibrarySnapshot(), null)
                }
            }

            else -> {
                _state.update { it.copy(confirmRemoveItem = item to currentStatus) }
            }
        }
    }

    fun confirmRemove(item: MetaPreview) {
        _state.update { it.copy(confirmRemoveItem = null) }
        scope.launch {
            libraryRepository.setStatus(item.toLibrarySnapshot(), null)
        }
    }

    fun dismissRemoveDialog() {
        _state.update { it.copy(confirmRemoveItem = null) }
    }

    private fun emitMarks() {
        val posterMarks = buildPosterMarks(listStatusesMap, watchedMovieIdsSet)
        _state.update {
            it.copy(
                listStatuses = listStatusesMap,
                posterMarks = posterMarks,
            )
        }
    }
}
