package com.drift.stream.presentation.discover

import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.DiscoverCatalog
import com.drift.stream.domain.model.GenreKind
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterMark
import com.drift.stream.domain.model.PosterShape

sealed interface DiscoverPhase {
    data object NoAddons : DiscoverPhase

    data object NoCatalogs : DiscoverPhase

    data object Loading : DiscoverPhase

    data object Content : DiscoverPhase

    data object Empty : DiscoverPhase

    data class Error(
        val error: AppError,
    ) : DiscoverPhase
}

sealed interface DiscoverFooter {
    data object None : DiscoverFooter

    data object Loading : DiscoverFooter

    data class Error(
        val error: AppError,
    ) : DiscoverFooter
}

data class DiscoverGenreUi(
    val options: List<String>,
    val selectedGenre: String?,
    val isRequired: Boolean,
    val kind: GenreKind,
)

data class DiscoverUiState(
    val phase: DiscoverPhase = DiscoverPhase.Loading,
    val types: List<String> = emptyList(),
    val selectedType: String? = null,
    val catalogs: List<DiscoverCatalog> = emptyList(),
    val selectedCatalogKey: String? = null,
    val genreUi: DiscoverGenreUi? = null,
    val items: List<MetaPreview> = emptyList(),
    val gridShape: PosterShape = PosterShape.POSTER,
    val footer: DiscoverFooter = DiscoverFooter.None,
    val isRefreshing: Boolean = false,
    val posterMarks: Map<String, PosterMark> = emptyMap(),
    val watchlistIds: Set<String> = emptySet(),
    val listStatuses: Map<String, ListStatus> = emptyMap(),
    val confirmRemoveItem: Pair<MetaPreview, ListStatus>? = null,
)

sealed interface DiscoverEvent {
    data class SelectType(
        val type: String,
    ) : DiscoverEvent

    data class SelectCatalog(
        val catalogKey: String,
    ) : DiscoverEvent

    data class SelectGenre(
        val genre: String?,
    ) : DiscoverEvent

    data object LoadMore : DiscoverEvent

    data object Retry : DiscoverEvent

    data object Refresh : DiscoverEvent

    data class ToggleWatchlist(
        val item: MetaPreview,
    ) : DiscoverEvent

    data class ConfirmRemoveWatchlist(
        val item: MetaPreview,
    ) : DiscoverEvent

    data object DismissRemoveDialog : DiscoverEvent
}

sealed interface DiscoverEffect {
    data object RefreshFailed : DiscoverEffect
}
