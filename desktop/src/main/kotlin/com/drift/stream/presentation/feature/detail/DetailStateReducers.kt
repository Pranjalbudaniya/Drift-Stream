package com.drift.stream.presentation.feature.detail

import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.EpisodeRef
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.MetaDetail
import com.drift.stream.domain.model.PlayIntent
import com.drift.stream.domain.model.SeasonGroup
import com.drift.stream.domain.model.toLibrarySnapshot
import com.drift.stream.domain.model.toPreview
import com.drift.stream.domain.repository.ProgressRepository
import com.drift.stream.domain.usecase.WatchAction
import com.drift.stream.domain.usecase.defaultSeason
import com.drift.stream.domain.usecase.isReleased
import com.drift.stream.domain.usecase.resolvePlayIntent
import com.drift.stream.domain.usecase.usesMovieRule

internal fun calculateDefaultSeason(
    seasons: List<SeasonGroup>,
    progress: Map<String, EpisodeProgress>,
): Int? {
    val latestProgress =
        progress.values
            .sortedByDescending { it.updatedAt }
            .firstOrNull()
    return defaultSeason(seasons, latestProgress?.videoId)
}

internal fun buildPrimaryPlayState(
    meta: MetaDetail,
    progress: Map<String, EpisodeProgress>,
    now: Long,
): PrimaryPlayState.Ready {
    val intent =
        resolvePlayIntent(
            type = meta.type,
            metaId = meta.id,
            videos = meta.videos,
            progress = progress,
            now = now,
        )
    return PrimaryPlayState.Ready(
        intent = intent,
        targetVideoId = resolveTargetVideoId(meta, intent, now),
        isEnabled = resolvePlayEnabled(meta, intent, now),
    )
}

private fun resolveTargetVideoId(
    meta: MetaDetail,
    intent: PlayIntent,
    now: Long,
): String? =
    when (intent) {
        is PlayIntent.Start -> {
            if (meta.type == "series") {
                val firstReleased =
                    meta.videos.firstOrNull { it.isReleased(now) } ?: meta.videos.firstOrNull()
                firstReleased?.id
            } else {
                meta.defaultVideoId ?: meta.id
            }
        }

        is PlayIntent.Resume -> {
            if (usesMovieRule(meta.type, meta.videos)) {
                meta.defaultVideoId ?: meta.id
            } else {
                intent.videoId
            }
        }

        is PlayIntent.Next -> {
            intent.videoId
        }
    }

private fun resolvePlayEnabled(
    meta: MetaDetail,
    intent: PlayIntent,
    now: Long,
): Boolean =
    when (intent) {
        is PlayIntent.Start -> {
            if (meta.type == "series") {
                val firstReleased =
                    meta.videos.firstOrNull { it.isReleased(now) } ?: meta.videos.firstOrNull()
                firstReleased != null
            } else {
                true
            }
        }

        is PlayIntent.Resume,
        is PlayIntent.Next,
        -> {
            true
        }
    }

internal fun isResumable(content: DetailUiState.Content): Boolean =
    content.primaryPlay is PrimaryPlayState.Ready && content.primaryPlay.intent is PlayIntent.Resume

internal fun requiresUnwatchConfirmation(action: WatchAction): Boolean =
    when (action) {
        is WatchAction.SetSeasonWatched -> !action.watched && action.count > 1
        is WatchAction.SetAllWatched -> !action.watched && action.count > 1
        else -> false
    }

internal suspend fun executeWatchAction(
    content: DetailUiState.Content,
    action: WatchAction,
    dependencies: DetailDependencies,
): String =
    when (action) {
        is WatchAction.ToggleWatchlist -> {
            val status = if (action.add) ListStatus.PLAN_TO_WATCH else null
            dependencies.libraryRepository.setStatus(
                content.meta.toPreview().toLibrarySnapshot(),
                status,
            )
            if (action.add) "Added to watchlist" else "Removed from watchlist"
        }

        is WatchAction.SetMovieWatched -> {
            dependencies.progressRepository.setWatched(
                meta = content.meta.toPreview(),
                episode = EpisodeRef(videoId = content.meta.id, type = "movie"),
                watched = action.watched,
            )
            if (action.watched) "Marked as watched" else "Marked as unwatched"
        }

        is WatchAction.SetSeasonWatched -> {
            val now = dependencies.clock()
            val targets =
                content.meta.videos
                    .filter { it.season == action.season && it.isReleased(now) }
                    .map {
                        EpisodeRef(
                            videoId = it.id,
                            type = content.meta.type,
                            season = it.season,
                            episode = it.episode,
                        )
                    }
            dependencies.progressRepository.bulkMark(content, targets, action.watched, action.count)
        }

        is WatchAction.SetAllWatched -> {
            val now = dependencies.clock()
            val targets =
                content.meta.videos
                    .filter { it.isReleased(now) }
                    .map {
                        EpisodeRef(
                            videoId = it.id,
                            type = content.meta.type,
                            season = it.season,
                            episode = it.episode,
                        )
                    }
            dependencies.progressRepository.bulkMark(content, targets, action.watched, action.count)
        }

        is WatchAction.RemoveFromContinue -> {
            dependencies.progressRepository.clearInProgress(content.meta.id)
            "Removed from Continue watching"
        }
    }

private suspend fun ProgressRepository.bulkMark(
    content: DetailUiState.Content,
    episodes: List<EpisodeRef>,
    watched: Boolean,
    count: Int,
): String {
    setWatchedMany(content.meta.toPreview(), episodes, watched)
    return if (watched) "Marked $count episodes as watched" else "Marked $count episodes as unwatched"
}
