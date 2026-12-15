package com.drift.stream.presentation.feature.detail

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.MetaDetail
import com.drift.stream.domain.model.PlayIntent
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.model.SeasonGroup
import com.drift.stream.domain.model.Video
import com.drift.stream.domain.repository.MetaSource
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.theme.DriftTheme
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
import com.drift.stream.resources.detail_resume_episode
import org.jetbrains.compose.resources.stringResource

private const val YEAR_CHAR_COUNT = 4
private const val PREVIEW_POSITION_MS = 10_000L
private const val PREVIEW_DURATION_MS = 60_000L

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

private fun previewSampleContent(): DetailUiState.Content {
    val sampleVideo = Video("tt0944947:1:1", "Winter Is Coming", "2011-04-17", 1, 1, null, null)
    return DetailUiState.Content(
        meta =
            MetaDetail(
                id = "tt0944947",
                type = "series",
                name = "Game of Thrones",
                poster = null,
                posterShape = PosterShape.POSTER,
                background = null,
                logo = null,
                description = "Nine noble families fight for control over the lands of Westeros.",
                releaseInfo = "2011",
                released = "2011-04-17",
                runtime = "57 min",
                imdbRating = "9.2",
                genres = listOf("Action", "Adventure", "Drama"),
                cast = emptyList(),
                directors = emptyList(),
                country = null,
                language = null,
                website = null,
                links = emptyList(),
                trailers = emptyList(),
                videos = listOf(sampleVideo),
                defaultVideoId = null,
            ),
        source = MetaSource.FRESH,
        seasons = listOf(SeasonGroup(1, listOf(sampleVideo))),
        primaryPlay =
            PrimaryPlayState.Ready(
                PlayIntent.Resume("tt0944947:1:1", 1, 1, PREVIEW_POSITION_MS, PREVIEW_DURATION_MS),
                "tt0944947:1:1",
            ),
    )
}

@Preview
@Composable
internal fun DetailPageLightPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.LIGHT)) {
        Surface {
            DetailPage(
                titleFallback = "Game of Thrones",
                uiState = previewSampleContent(),
                onEvent = {},
                onBack = {},
                snackbarHostState = remember { SnackbarHostState() },
            )
        }
    }
}

@Preview
@Composable
internal fun DetailPageDarkPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
        Surface {
            DetailPage(
                titleFallback = "Game of Thrones",
                uiState = previewSampleContent(),
                onEvent = {},
                onBack = {},
                snackbarHostState = remember { SnackbarHostState() },
            )
        }
    }
}
