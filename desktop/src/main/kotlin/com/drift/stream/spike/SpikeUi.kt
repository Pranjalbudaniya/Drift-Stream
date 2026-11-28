package com.drift.stream.spike

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.drift.stream.resources.Res
import com.drift.stream.resources.spike_bars_bad
import com.drift.stream.resources.spike_bars_ok
import com.drift.stream.resources.spike_close_mini
import com.drift.stream.resources.spike_exit_fullscreen
import com.drift.stream.resources.spike_fullscreen
import com.drift.stream.resources.spike_mini_player
import com.drift.stream.resources.spike_no_frame
import com.drift.stream.resources.spike_pause
import com.drift.stream.resources.spike_play
import com.drift.stream.resources.spike_stats_format
import com.drift.stream.resources.spike_time_format
import org.jetbrains.compose.resources.stringResource
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

private const val OVERLAY_BG_ALPHA = 0.65f
private const val STATS_BG_ALPHA = 0.55f
private const val SECONDS_PER_MINUTE = 60L
private const val MILLIS_PER_SECOND_LONG = 1000L
private val overlayPadding = 16.dp
private val barSpacing = 12.dp
private val miniPadding = 8.dp
private val statsPadding = 10.dp

data class SpikeUiState(
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val isFullscreen: Boolean,
    val miniOpen: Boolean,
    val showStats: Boolean,
    val overlayVisible: Boolean,
    val deliveredFrames: Int,
    val mainDraws: Int,
    val miniDraws: Int,
    val barsOk: Boolean,
)

data class SpikeUiCallbacks(
    val onTogglePlayPause: () -> Unit,
    val onSeekTo: (Long) -> Unit,
    val onSeekBy: (Long) -> Unit,
    val onToggleFullscreen: () -> Unit,
    val onExitFullscreen: () -> Unit,
    val onToggleMini: () -> Unit,
    val onToggleStats: () -> Unit,
    val onInteraction: () -> Unit,
    val onKeyRecorded: (String) -> Unit,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SpikeMainVideoContent(
    imageBitmap: ImageBitmap?,
    uiState: SpikeUiState,
    callbacks: SpikeUiCallbacks,
    focusRequester: FocusRequester,
    onFrameDrawn: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { event -> handleSpikeKeyEvent(event, uiState.isFullscreen, callbacks) }
                .onPointerEvent(PointerEventType.Move) { callbacks.onInteraction() }
                .onPointerEvent(PointerEventType.Press) { callbacks.onInteraction() }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {
                        callbacks.onInteraction()
                        focusRequester.requestFocus()
                    },
                ),
    ) {
        LetterboxedVideoCanvas(
            imageBitmap = imageBitmap,
            waitingText = stringResource(Res.string.spike_no_frame),
            onFrameDrawn = onFrameDrawn,
        )

        if (uiState.showStats) {
            val barsLabel =
                if (uiState.barsOk) {
                    stringResource(Res.string.spike_bars_ok)
                } else {
                    stringResource(Res.string.spike_bars_bad)
                }
            Text(
                text =
                    stringResource(
                        Res.string.spike_stats_format,
                        uiState.deliveredFrames,
                        uiState.mainDraws,
                        uiState.miniDraws,
                        barsLabel,
                    ),
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(overlayPadding)
                        .background(Color.Black.copy(alpha = STATS_BG_ALPHA))
                        .padding(statsPadding),
            )
        }

        AnimatedVisibility(
            visible = uiState.overlayVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            MainOverlayBar(
                uiState = uiState,
                callbacks = callbacks,
                focusRequester = focusRequester,
            )
        }
    }
}

@Composable
private fun MainOverlayBar(
    uiState: SpikeUiState,
    callbacks: SpikeUiCallbacks,
    focusRequester: FocusRequester,
) {
    val duration = uiState.durationMs.coerceAtLeast(1L)
    val sliderFraction = (uiState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = OVERLAY_BG_ALPHA))
                .padding(overlayPadding),
        verticalArrangement = Arrangement.spacedBy(miniPadding),
    ) {
        Slider(
            value = sliderFraction,
            onValueChange = { fraction ->
                callbacks.onInteraction()
                callbacks.onSeekTo((fraction * duration).toLong())
                focusRequester.requestFocus()
            },
            colors =
                SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                ),
            modifier = Modifier.fillMaxWidth().focusProperties { canFocus = false },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(barSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = {
                    callbacks.onInteraction()
                    callbacks.onTogglePlayPause()
                    focusRequester.requestFocus()
                },
                modifier = Modifier.focusProperties { canFocus = false },
            ) {
                Text(
                    if (uiState.isPlaying) {
                        stringResource(Res.string.spike_pause)
                    } else {
                        stringResource(Res.string.spike_play)
                    },
                )
            }
            Text(
                text =
                    stringResource(
                        Res.string.spike_time_format,
                        formatDuration(uiState.positionMs),
                        formatDuration(uiState.durationMs),
                    ),
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = {
                    callbacks.onInteraction()
                    callbacks.onToggleFullscreen()
                    focusRequester.requestFocus()
                },
                modifier = Modifier.focusProperties { canFocus = false },
            ) {
                Text(
                    if (uiState.isFullscreen) {
                        stringResource(Res.string.spike_exit_fullscreen)
                    } else {
                        stringResource(Res.string.spike_fullscreen)
                    },
                )
            }
            Button(
                onClick = {
                    callbacks.onInteraction()
                    callbacks.onToggleMini()
                    focusRequester.requestFocus()
                },
                modifier = Modifier.focusProperties { canFocus = false },
            ) {
                Text(stringResource(Res.string.spike_mini_player))
            }
        }
    }
}

@Composable
fun SpikeMiniPlayerContent(
    imageBitmap: ImageBitmap?,
    isPlaying: Boolean,
    isFullscreen: Boolean,
    callbacks: SpikeUiCallbacks,
    onFrameDrawn: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onPreviewKeyEvent { event -> handleSpikeKeyEvent(event, isFullscreen, callbacks) },
    ) {
        LetterboxedVideoCanvas(
            imageBitmap = imageBitmap,
            waitingText = stringResource(Res.string.spike_no_frame),
            onFrameDrawn = onFrameDrawn,
        )
        Row(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = OVERLAY_BG_ALPHA))
                    .padding(miniPadding),
            horizontalArrangement = Arrangement.spacedBy(miniPadding, Alignment.CenterHorizontally),
        ) {
            Button(
                onClick = callbacks.onTogglePlayPause,
                modifier = Modifier.focusProperties { canFocus = false },
            ) {
                Text(
                    if (isPlaying) {
                        stringResource(Res.string.spike_pause)
                    } else {
                        stringResource(Res.string.spike_play)
                    },
                )
            }
            Button(
                onClick = callbacks.onToggleMini,
                modifier = Modifier.focusProperties { canFocus = false },
            ) {
                Text(stringResource(Res.string.spike_close_mini))
            }
        }
    }
}

@Composable
private fun LetterboxedVideoCanvas(
    imageBitmap: ImageBitmap?,
    waitingText: String,
    onFrameDrawn: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (imageBitmap == null) {
            Text(text = waitingText, color = Color.White)
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val scale =
                    min(
                        size.width / imageBitmap.width.toFloat(),
                        size.height / imageBitmap.height.toFloat(),
                    )
                val dstWidth = (imageBitmap.width * scale).roundToInt().coerceAtLeast(1)
                val dstHeight = (imageBitmap.height * scale).roundToInt().coerceAtLeast(1)
                val offsetX = ((size.width - dstWidth) / 2f).roundToInt()
                val offsetY = ((size.height - dstHeight) / 2f).roundToInt()
                drawImage(
                    image = imageBitmap,
                    dstOffset = IntOffset(offsetX, offsetY),
                    dstSize = IntSize(dstWidth, dstHeight),
                )
                onFrameDrawn()
            }
        }
    }
}

private const val SEEK_STEP_MS = 5000L

private data class KeyBinding(
    val tag: String,
    val action: (SpikeUiCallbacks) -> Unit,
)

private val keyBindings: Map<Key, KeyBinding> =
    mapOf(
        Key.Spacebar to KeyBinding("Space") { it.onTogglePlayPause() },
        Key.F to KeyBinding("F") { it.onToggleFullscreen() },
        Key.I to KeyBinding("I") { it.onToggleStats() },
        Key.DirectionLeft to KeyBinding("Left") { it.onSeekBy(-SEEK_STEP_MS) },
        Key.DirectionRight to KeyBinding("Right") { it.onSeekBy(SEEK_STEP_MS) },
        Key.M to KeyBinding("M") { it.onToggleMini() },
    )

fun handleSpikeKeyEvent(
    event: KeyEvent,
    isFullscreen: Boolean,
    callbacks: SpikeUiCallbacks,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val binding =
        if (event.key == Key.Escape && isFullscreen) {
            KeyBinding("Esc") { it.onExitFullscreen() }
        } else {
            keyBindings[event.key]
        }
    if (binding != null) {
        binding.action(callbacks)
        callbacks.onInteraction()
        callbacks.onKeyRecorded(binding.tag)
    }
    return binding != null
}

private fun formatDuration(millis: Long): String {
    val totalSeconds = (millis.coerceAtLeast(0L)) / MILLIS_PER_SECOND_LONG
    val minutes = totalSeconds / SECONDS_PER_MINUTE
    val seconds = totalSeconds % SECONDS_PER_MINUTE
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
