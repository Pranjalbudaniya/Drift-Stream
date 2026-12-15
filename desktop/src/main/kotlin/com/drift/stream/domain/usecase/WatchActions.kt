package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.Video

fun watchActions(input: WatchActionsInput): List<WatchAction> {
    val actions = mutableListOf<WatchAction>()

    actions.add(WatchAction.ToggleWatchlist(add = !input.inWatchlist))

    if (input.type.equals("movie", ignoreCase = true)) {
        val watchedNow = input.progress[input.metaId]?.watched == true
        actions.add(WatchAction.SetMovieWatched(watched = !watchedNow))
    } else if (input.type.equals("series", ignoreCase = true)) {
        addSeriesWatchActions(
            videos = input.videos,
            progress = input.progress,
            selectedSeason = input.selectedSeason,
            now = input.now,
            actions = actions,
        )
    }

    val hasInProgress = input.progress.values.any { !it.watched && it.positionMs > 0 }
    if (hasInProgress) {
        actions.add(WatchAction.RemoveFromContinue)
    }

    return actions
}

private fun addSeriesWatchActions(
    videos: List<Video>,
    progress: Map<String, EpisodeProgress>,
    selectedSeason: Int?,
    now: Long,
    actions: MutableList<WatchAction>,
) {
    val releasedVideos = videos.filter { it.isReleased(now) }
    if (releasedVideos.isEmpty()) return

    val seasonReleased = releasedVideos.filter { it.season == selectedSeason }
    if (seasonReleased.isNotEmpty()) {
        val allReleasedInSeasonWatched = seasonReleased.all { progress[it.id]?.watched == true }
        val targetSeasonWatched = !allReleasedInSeasonWatched
        val count =
            if (targetSeasonWatched) {
                seasonReleased.count { progress[it.id]?.watched != true }
            } else {
                seasonReleased.count { progress[it.id]?.watched == true }
            }
        if (count > 0) {
            actions.add(
                WatchAction.SetSeasonWatched(
                    season = selectedSeason,
                    watched = targetSeasonWatched,
                    count = count,
                ),
            )
        }
    }

    val allReleasedWatched = releasedVideos.all { progress[it.id]?.watched == true }
    val targetAllWatched = !allReleasedWatched
    val allCount =
        if (targetAllWatched) {
            releasedVideos.count { progress[it.id]?.watched != true }
        } else {
            releasedVideos.count { progress[it.id]?.watched == true }
        }
    if (allCount > 0) {
        actions.add(
            WatchAction.SetAllWatched(
                watched = targetAllWatched,
                count = allCount,
            ),
        )
    }
}
