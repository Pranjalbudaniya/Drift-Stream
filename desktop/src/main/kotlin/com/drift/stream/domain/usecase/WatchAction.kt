package com.drift.stream.domain.usecase

sealed interface WatchAction {
    data class ToggleWatchlist(
        val add: Boolean,
    ) : WatchAction

    data class SetMovieWatched(
        val watched: Boolean,
    ) : WatchAction

    data class SetSeasonWatched(
        val season: Int?,
        val watched: Boolean,
        val count: Int,
    ) : WatchAction

    data class SetAllWatched(
        val watched: Boolean,
        val count: Int,
    ) : WatchAction

    data object RemoveFromContinue : WatchAction
}
