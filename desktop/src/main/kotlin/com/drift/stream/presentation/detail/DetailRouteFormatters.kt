package com.drift.stream.presentation.detail

import androidx.compose.runtime.Composable
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.MetaDetail
import com.drift.stream.domain.model.PlayIntent
import com.drift.stream.domain.model.SeasonGroup
import com.drift.stream.domain.usecase.WatchAction
import com.drift.stream.domain.usecase.timeLeftParts
import com.drift.stream.resources.Res
import com.drift.stream.resources.detail_error_http
import com.drift.stream.resources.detail_error_invalid_url
import com.drift.stream.resources.detail_error_network
import com.drift.stream.resources.detail_error_not_found
import com.drift.stream.resources.detail_error_parse
import com.drift.stream.resources.detail_error_timeout
import com.drift.stream.resources.detail_error_unknown
import com.drift.stream.resources.detail_play
import com.drift.stream.resources.detail_play_episode
import com.drift.stream.resources.detail_play_next
import com.drift.stream.resources.detail_resume
import com.drift.stream.resources.detail_resume_a11y
import com.drift.stream.resources.detail_resume_episode
import com.drift.stream.resources.detail_season_episodes
import com.drift.stream.resources.detail_season_label
import com.drift.stream.resources.detail_season_specials
import com.drift.stream.resources.detail_time_left_bullet
import com.drift.stream.resources.detail_time_left_hr
import com.drift.stream.resources.detail_time_left_hr_min
import com.drift.stream.resources.detail_time_left_min
import com.drift.stream.resources.watch_options_add_watchlist
import com.drift.stream.resources.watch_options_mark_all_unwatched
import com.drift.stream.resources.watch_options_mark_all_watched
import com.drift.stream.resources.watch_options_mark_season_unwatched
import com.drift.stream.resources.watch_options_mark_season_watched
import com.drift.stream.resources.watch_options_mark_unwatched
import com.drift.stream.resources.watch_options_mark_watched
import com.drift.stream.resources.watch_options_remove_continue
import com.drift.stream.resources.watch_options_remove_watchlist
import org.jetbrains.compose.resources.stringResource
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val YEAR_CHAR_COUNT = 4
private const val FULL_PERCENT = 100

internal data class ResumeButtonVisuals(
    val timeLeft: String,
    val progressFraction: Float,
    val accessibilityDescription: String,
)

@Composable
internal fun formatPrimaryLabel(primaryPlay: PrimaryPlayState): String =
    when (primaryPlay) {
        is PrimaryPlayState.NotReady -> {
            stringResource(Res.string.detail_play)
        }

        is PrimaryPlayState.Ready -> {
            when (val intent = primaryPlay.intent) {
                is PlayIntent.Start -> {
                    stringResource(Res.string.detail_play)
                }

                is PlayIntent.Resume -> {
                    if (intent.season != null && intent.episode != null) {
                        stringResource(Res.string.detail_resume_episode, intent.season, intent.episode)
                    } else {
                        stringResource(Res.string.detail_resume)
                    }
                }

                is PlayIntent.Next -> {
                    if (intent.season != null && intent.episode != null) {
                        stringResource(Res.string.detail_play_episode, intent.season, intent.episode)
                    } else {
                        stringResource(Res.string.detail_play_next)
                    }
                }
            }
        }
    }

@Composable
internal fun formatResumeVisuals(intent: PlayIntent.Resume): ResumeButtonVisuals? {
    if (intent.durationMs <= 0L) return null
    val parts = timeLeftParts(intent.positionMs, intent.durationMs)
    val timeLeft =
        when {
            parts.hours > 0 && parts.minutes > 0 -> {
                stringResource(Res.string.detail_time_left_hr_min, parts.hours, parts.minutes)
            }

            parts.hours > 0 -> {
                stringResource(Res.string.detail_time_left_hr, parts.hours)
            }

            else -> {
                stringResource(Res.string.detail_time_left_min, parts.minutes)
            }
        }
    val percent =
        ((intent.positionMs.toDouble() / intent.durationMs.toDouble()) * FULL_PERCENT)
            .toInt()
            .coerceIn(0, FULL_PERCENT)
    val fraction = (intent.positionMs.toFloat() / intent.durationMs.toFloat()).coerceIn(0f, 1f)
    return ResumeButtonVisuals(
        timeLeft = stringResource(Res.string.detail_time_left_bullet, timeLeft),
        progressFraction = fraction,
        accessibilityDescription = stringResource(Res.string.detail_resume_a11y, percent, timeLeft),
    )
}

@Composable
internal fun formatDetailError(error: AppError): String =
    when (error) {
        is AppError.Network -> stringResource(Res.string.detail_error_network)
        is AppError.Timeout -> stringResource(Res.string.detail_error_timeout)
        is AppError.NotFound -> stringResource(Res.string.detail_error_not_found)
        is AppError.Parse -> stringResource(Res.string.detail_error_parse)
        is AppError.InvalidUrl -> stringResource(Res.string.detail_error_invalid_url)
        is AppError.Http -> stringResource(Res.string.detail_error_http, error.code)
        is AppError.Unknown -> stringResource(Res.string.detail_error_unknown)
    }

internal fun formatMetadataLine(meta: MetaDetail): String? {
    val year =
        meta.releaseInfo?.takeIf { it.isNotBlank() }
            ?: meta.released
                ?.trim()
                ?.takeIf { it.length >= YEAR_CHAR_COUNT }
                ?.take(YEAR_CHAR_COUNT)
    val parts =
        listOfNotNull(
            year,
            meta.imdbRating?.takeIf { it.isNotBlank() },
            meta.runtime?.takeIf { it.isNotBlank() },
            meta.genres.takeIf { it.isNotEmpty() }?.joinToString(", "),
        )
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

@Composable
internal fun formatSeasonTitle(season: Int?): String =
    when (season) {
        null -> stringResource(Res.string.detail_season_episodes)
        0 -> stringResource(Res.string.detail_season_specials)
        else -> stringResource(Res.string.detail_season_label, season)
    }

@Composable
internal fun formatWatchActionLabel(action: WatchAction): String =
    when (action) {
        is WatchAction.ToggleWatchlist -> {
            stringResource(
                if (action.add) {
                    Res.string.watch_options_add_watchlist
                } else {
                    Res.string.watch_options_remove_watchlist
                },
            )
        }

        is WatchAction.SetMovieWatched -> {
            stringResource(
                if (action.watched) {
                    Res.string.watch_options_mark_watched
                } else {
                    Res.string.watch_options_mark_unwatched
                },
            )
        }

        is WatchAction.SetSeasonWatched -> {
            val seasonTitle = formatSeasonTitle(action.season)
            stringResource(
                if (action.watched) {
                    Res.string.watch_options_mark_season_watched
                } else {
                    Res.string.watch_options_mark_season_unwatched
                },
                seasonTitle,
            )
        }

        is WatchAction.SetAllWatched -> {
            stringResource(
                if (action.watched) {
                    Res.string.watch_options_mark_all_watched
                } else {
                    Res.string.watch_options_mark_all_unwatched
                },
            )
        }

        is WatchAction.RemoveFromContinue -> {
            stringResource(Res.string.watch_options_remove_continue)
        }
    }

internal fun formatReleaseDate(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    return try {
        val instant =
            try {
                Instant.parse(raw)
            } catch (_: Exception) {
                try {
                    OffsetDateTime.parse(raw).toInstant()
                } catch (_: Exception) {
                    LocalDate.parse(raw).atStartOfDay(ZoneId.of("UTC")).toInstant()
                }
            }
        val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())
        formatter.format(instant)
    } catch (_: Exception) {
        null
    }
}

internal fun resolveActiveSeasonGroup(
    seasons: List<SeasonGroup>,
    selectedSeason: Int?,
): SeasonGroup? = seasons.find { it.season == selectedSeason } ?: seasons.firstOrNull()
