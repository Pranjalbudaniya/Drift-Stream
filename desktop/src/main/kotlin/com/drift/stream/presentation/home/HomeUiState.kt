package com.drift.stream.presentation.home

import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.HomeRowSpec
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterMark

sealed interface RowStatus {
    data object Loading : RowStatus

    data class Loaded(
        val items: List<MetaPreview>,
    ) : RowStatus

    data class Failed(
        val error: AppError,
    ) : RowStatus
}

data class HomeRow(
    val spec: HomeRowSpec,
    val status: RowStatus,
)

data class HomeUiState(
    val rows: List<HomeRow> = emptyList(),
    val watchlistIds: Set<String> = emptySet(),
    val listStatuses: Map<String, ListStatus> = emptyMap(),
    val posterMarks: Map<String, PosterMark> = emptyMap(),
    val confirmRemoveItem: Pair<MetaPreview, ListStatus>? = null,
    val continueWatching: List<ContinueWatchingItem> = emptyList(),
    val hasAddons: Boolean = false,
    val hasCatalogRows: Boolean = false,
    val seedFailed: Boolean = false,
    val offline: Boolean = false,
    val isRefreshing: Boolean = false,
)

sealed interface HomeEvent {
    data class Retry(
        val key: String,
    ) : HomeEvent

    data object Refresh : HomeEvent

    data object RetrySeed : HomeEvent

    data class ToggleWatchlist(
        val item: MetaPreview,
    ) : HomeEvent

    data class ConfirmRemoveWatchlist(
        val item: MetaPreview,
    ) : HomeEvent

    data object DismissRemoveDialog : HomeEvent

    data class RemoveContinue(
        val metaId: String,
    ) : HomeEvent
}

sealed interface HomeEffect
