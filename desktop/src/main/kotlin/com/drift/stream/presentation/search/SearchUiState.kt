package com.drift.stream.presentation.search

import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.DiscoverCatalog
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterMark

sealed interface SearchPhase {
    data object Idle : SearchPhase

    data object TooShort : SearchPhase

    data object NoSearchAddons : SearchPhase

    data object Searching : SearchPhase

    data object Results : SearchPhase

    data object NoResults : SearchPhase

    data class Error(
        val error: AppError,
    ) : SearchPhase
}

data class SearchRow(
    val catalog: DiscoverCatalog,
    val items: List<MetaPreview>,
)

data class SearchUiState(
    val rawQuery: String = "",
    val normalizedQuery: String = "",
    val phase: SearchPhase = SearchPhase.Idle,
    val isSearching: Boolean = false,
    val failedCount: Int = 0,
    val rows: List<SearchRow> = emptyList(),
    val history: List<String> = emptyList(),
    val posterMarks: Map<String, PosterMark> = emptyMap(),
    val watchlistIds: Set<String> = emptySet(),
    val listStatuses: Map<String, ListStatus> = emptyMap(),
    val confirmRemoveItem: Pair<MetaPreview, ListStatus>? = null,
)

sealed interface SearchEvent {
    data class QueryChanged(
        val raw: String,
    ) : SearchEvent

    data object Submit : SearchEvent

    data object ClearQuery : SearchEvent

    data class UseRecent(
        val query: String,
    ) : SearchEvent

    data class RemoveRecent(
        val query: String,
    ) : SearchEvent

    data object ClearHistory : SearchEvent

    data object Retry : SearchEvent

    data class ResultOpened(
        val type: String = "",
        val id: String = "",
    ) : SearchEvent

    data class ToggleWatchlist(
        val item: MetaPreview,
    ) : SearchEvent

    data class ConfirmRemoveWatchlist(
        val item: MetaPreview,
    ) : SearchEvent

    data object DismissRemoveDialog : SearchEvent
}
