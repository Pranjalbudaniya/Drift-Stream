package com.drift.stream.presentation.feature.detail

import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.MetaDetail
import com.drift.stream.domain.model.PlayIntent
import com.drift.stream.domain.model.SeasonGroup
import com.drift.stream.domain.repository.LibraryRepository
import com.drift.stream.domain.repository.MetaRepository
import com.drift.stream.domain.repository.MetaSource
import com.drift.stream.domain.repository.ProgressRepository
import com.drift.stream.domain.usecase.WatchAction

enum class AllItemsKind {
    GENRES,
    CAST,
    DIRECTORS,
}

sealed interface PrimaryPlayState {
    data object NotReady : PrimaryPlayState

    data class Ready(
        val intent: PlayIntent,
        val targetVideoId: String?,
        val isEnabled: Boolean = true,
    ) : PrimaryPlayState
}

sealed interface DetailUiState {
    data object Loading : DetailUiState

    data class Content(
        val meta: MetaDetail,
        val source: MetaSource,
        val inWatchlist: Boolean = false,
        val listStatus: ListStatus? = null,
        val isSynopsisExpanded: Boolean = false,
        val seasons: List<SeasonGroup> = emptyList(),
        val selectedSeason: Int? = null,
        val episodeProgress: Map<String, EpisodeProgress> = emptyMap(),
        val trailerUrl: String? = null,
        val primaryPlay: PrimaryPlayState = PrimaryPlayState.NotReady,
        val isRefreshing: Boolean = false,
        val showStreamsSheet: Boolean = false,
        val streamsSheetVideoId: String? = null,
        val streamsSheetTitle: String? = null,
        val streamsSheetAutoResume: Boolean = false,
        val showWatchOptionsSheet: Boolean = false,
        val watchActions: List<WatchAction> = emptyList(),
        val pendingConfirmationAction: WatchAction? = null,
        val allSheetKind: AllItemsKind? = null,
    ) : DetailUiState {
        val activeVideoId: String?
            get() = (primaryPlay as? PrimaryPlayState.Ready)?.targetVideoId

        val isPlayEnabled: Boolean
            get() = (primaryPlay as? PrimaryPlayState.Ready)?.isEnabled == true
    }

    data class Error(
        val error: com.drift.stream.domain.model.AppError,
    ) : DetailUiState
}

sealed interface DetailEvent {
    data object Retry : DetailEvent

    data object Refresh : DetailEvent

    data object ToggleWatchlist : DetailEvent

    data class SetListStatus(
        val status: ListStatus?,
    ) : DetailEvent

    data object PlayMain : DetailEvent

    data object ChooseSource : DetailEvent

    data class PlayEpisode(
        val videoId: String,
    ) : DetailEvent

    data object OpenTrailer : DetailEvent

    data object ToggleSynopsis : DetailEvent

    data class SelectSeason(
        val season: Int?,
    ) : DetailEvent

    data class ToggleWatched(
        val videoId: String,
    ) : DetailEvent

    data object DismissStreamsSheet : DetailEvent

    data object OpenWatchOptions : DetailEvent

    data object DismissWatchOptions : DetailEvent

    data class ApplyWatchAction(
        val action: WatchAction,
    ) : DetailEvent

    data object ConfirmPending : DetailEvent

    data object CancelPending : DetailEvent

    data class OpenAll(
        val kind: AllItemsKind,
    ) : DetailEvent

    data object DismissAllSheet : DetailEvent
}

sealed interface DetailEffect {
    data class OpenUrl(
        val url: String,
    ) : DetailEffect

    data class ShowMessage(
        val message: String,
    ) : DetailEffect
}

data class DetailDependencies(
    val metaRepository: MetaRepository,
    val libraryRepository: LibraryRepository,
    val progressRepository: ProgressRepository,
    val clock: () -> Long = System::currentTimeMillis,
)
