package com.drift.stream.spike

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.drift.stream.platform.WindowDefaults
import com.drift.stream.presentation.theme.AppTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.spike_mini_title
import com.drift.stream.resources.spike_window_title
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import java.awt.AWTException
import java.awt.Dimension
import java.awt.Robot
import java.awt.event.KeyEvent
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.system.exitProcess

private const val EXPECTED_FPS = 30.0
private const val DEFAULT_EXPECTED_FRAMES = 300
private const val MILLIS_PER_SECOND = 1000.0
private const val MILLIS_PER_SECOND_NS = 1_000_000.0
private const val OVERLAY_AUTO_HIDE_MS = 3000L
private const val STATUS_POLL_MS = 100L
private const val PLACEMENT_POLL_MS = 10L
private const val FULLSCREEN_ADVANCE_WAIT_MS = 500L
private const val FULLSCREEN_WAIT_MAX_MS = 2000L
private const val MINI_WAIT_MAX_MS = 2000L
private const val ROBOT_WAIT_MS = 200L
private const val AUTO_PAUSE_RESUME_GAP_MS = 250L
private const val AUTO_FIRST_SPACE_MS = 2000L
private const val AUTO_FULLSCREEN_ON_MS = 4000L
private const val AUTO_FULLSCREEN_OFF_MS = 6000L
private const val AUTO_MINI_ON_MS = 7000L
private const val AUTO_MINI_OFF_MS = 9000L
private const val AUTO_FINISH_MS = 11000L
private const val T2_MAX_FIRST_FRAME_MS = 2000L
private const val T6_MAX_TOGGLE_MS = 1000L
private val miniWidth = 480.dp
private val miniHeight = 270.dp

private class SpikeController(
    cli: SpikeCliArgs,
) {
    val clipFile = File(cli.clipPath).also { require(it.isFile) { "Clip missing: ${it.absolutePath}" } }
    val loaded: LoadedVlc = VlcLoader.createFactory(cli.vlcDir)
    val player: EmbeddedMediaPlayer = loaded.factory.mediaPlayers().newEmbeddedMediaPlayer()
    val frameSurface = FrameSurface(enableComposeBitmap = true)

    var isPlaying by mutableStateOf(true)
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    var isFullscreen by mutableStateOf(false)
    var miniOpen by mutableStateOf(false)
    var showStats by mutableStateOf(true)
    var overlayVisible by mutableStateOf(true)
    var lastInteractionMs by mutableLongStateOf(System.currentTimeMillis())

    val keysHandled = ConcurrentHashMap<String, AtomicInteger>()
    var alwaysOnTopFlag: Boolean = false
    var miniReportedBounds: String = ""
    var miniShownNs: Long = 0L
    var mainDrawnLastFrame: Int = -1
    var miniDrawnLastFrame: Int = -1
    var miniDeliveredStart: Int = 0
    var miniDeliveredEnd: Int = 0

    init {
        player.videoSurface().set(frameSurface.createVideoSurface(loaded.factory))
        player.events().addMediaPlayerEventListener(
            object : MediaPlayerEventAdapter() {
                override fun playing(mediaPlayer: MediaPlayer) {
                    isPlaying = true
                }

                override fun paused(mediaPlayer: MediaPlayer) {
                    isPlaying = false
                }

                override fun finished(mediaPlayer: MediaPlayer) {
                    isPlaying = false
                }
            },
        )
    }

    fun startPlayback() {
        frameSurface.markPlayStarted()
        player.media().play(clipFile.absolutePath)
    }

    fun togglePlayPause() {
        player.controls().pause()
        isPlaying = !isPlaying
    }

    fun seekTo(targetMs: Long) {
        val len = player.status().length().coerceAtLeast(1L)
        val clamped = targetMs.coerceIn(0L, len)
        player.controls().setTime(clamped)
        positionMs = clamped
    }

    fun seekBy(deltaMs: Long) {
        seekTo(player.status().time() + deltaMs)
    }

    fun toggleFullscreen() {
        isFullscreen = !isFullscreen
    }

    fun exitFullscreen() {
        isFullscreen = false
    }

    fun toggleMini() {
        if (!miniOpen) {
            miniDeliveredStart = frameSurface.deliveredCount
            miniOpen = true
        } else {
            miniDeliveredEnd = frameSurface.deliveredCount
            miniOpen = false
        }
    }

    fun recordKey(keyTag: String) {
        keysHandled.computeIfAbsent(keyTag) { AtomicInteger(0) }.incrementAndGet()
    }

    fun release() {
        player.controls().stop()
        player.release()
        loaded.factory.release()
    }
}

fun main(args: Array<String>) {
    val cli = parseSpikeArgs(args)
    val controller = SpikeController(cli)
    var exitCode = 0

    application(exitProcessOnExit = false) {
        SpikeApplicationContent(
            autoMode = cli.autoMode,
            controller = controller,
            onAutoComplete = { code ->
                exitCode = code
                exitApplication()
            },
        )
    }

    if (cli.autoMode) {
        exitProcess(exitCode)
    }
}

@Composable
private fun ApplicationScope.SpikeApplicationContent(
    autoMode: Boolean,
    controller: SpikeController,
    onAutoComplete: (Int) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val mainState =
        rememberWindowState(
            width = WindowDefaults.defaultWidth,
            height = WindowDefaults.defaultHeight,
            position = WindowPosition(Alignment.Center),
        )
    val miniState =
        rememberWindowState(
            width = miniWidth,
            height = miniHeight,
            position = WindowPosition(Alignment.BottomEnd),
        )
    val callbacks = remember(controller) { createSpikeCallbacks(controller) }

    DisposableEffect(Unit) {
        controller.startPlayback()
        onDispose { controller.release() }
    }
    LaunchedEffect(controller.isFullscreen) {
        mainState.placement =
            if (controller.isFullscreen) WindowPlacement.Fullscreen else WindowPlacement.Floating
    }
    LaunchedEffect(Unit) {
        while (true) {
            controller.positionMs =
                controller.player
                    .status()
                    .time()
                    .coerceAtLeast(0L)
            controller.durationMs =
                controller.player
                    .status()
                    .length()
                    .coerceAtLeast(0L)
            delay(STATUS_POLL_MS)
        }
    }
    LaunchedEffect(controller.lastInteractionMs, controller.isPlaying) {
        if (controller.isPlaying) {
            delay(OVERLAY_AUTO_HIDE_MS)
            controller.overlayVisible = false
        } else {
            controller.overlayVisible = true
        }
    }

    Window(
        onCloseRequest = { exitApplication() },
        state = mainState,
        title = stringResource(Res.string.spike_window_title),
    ) {
        LaunchedEffect(window) {
            window.minimumSize = Dimension(WindowDefaults.MIN_WIDTH_PX, WindowDefaults.MIN_HEIGHT_PX)
        }
        LaunchedEffect(controller.miniOpen) {
            if (!controller.miniOpen) {
                window.toFront()
                window.requestFocus()
                focusRequester.requestFocus()
            }
        }
        if (autoMode) {
            LaunchedEffect(Unit) {
                val passed = runAutoScript(controller, mainState, focusRequester)
                onAutoComplete(if (passed) 0 else 1)
            }
        }
        AppTheme(darkTheme = true) {
            SpikeMainVideoContent(
                imageBitmap = controller.frameSurface.imageBitmap.value,
                uiState = buildSpikeUiState(controller),
                callbacks = callbacks,
                focusRequester = focusRequester,
                onFrameDrawn = {
                    val currentDelivered = controller.frameSurface.deliveredCount
                    if (currentDelivered != controller.mainDrawnLastFrame) {
                        controller.mainDrawnLastFrame = currentDelivered
                        controller.frameSurface.recordMainWindowDraw()
                    }
                },
            )
        }
    }

    if (controller.miniOpen) {
        SpikeMiniWindow(controller, miniState, callbacks)
    }
}

@Composable
private fun SpikeMiniWindow(
    controller: SpikeController,
    miniState: WindowState,
    callbacks: SpikeUiCallbacks,
) {
    Window(
        onCloseRequest = { controller.toggleMini() },
        state = miniState,
        title = stringResource(Res.string.spike_mini_title),
        undecorated = true,
        alwaysOnTop = true,
        resizable = true,
    ) {
        LaunchedEffect(window) {
            controller.alwaysOnTopFlag = window.isAlwaysOnTop
            controller.miniReportedBounds = window.bounds.toString()
            controller.miniShownNs = System.nanoTime()
        }
        AppTheme(darkTheme = true) {
            SpikeMiniPlayerContent(
                imageBitmap = controller.frameSurface.imageBitmap.value,
                isPlaying = controller.isPlaying,
                isFullscreen = controller.isFullscreen,
                callbacks = callbacks,
                onFrameDrawn = {
                    val currentDelivered = controller.frameSurface.deliveredCount
                    if (currentDelivered != controller.miniDrawnLastFrame) {
                        controller.miniDrawnLastFrame = currentDelivered
                        controller.frameSurface.recordMiniWindowDraw()
                    }
                },
            )
        }
    }
}

private fun createSpikeCallbacks(controller: SpikeController): SpikeUiCallbacks =
    SpikeUiCallbacks(
        onTogglePlayPause = { controller.togglePlayPause() },
        onSeekTo = { controller.seekTo(it) },
        onSeekBy = { controller.seekBy(it) },
        onToggleFullscreen = { controller.toggleFullscreen() },
        onExitFullscreen = { controller.exitFullscreen() },
        onToggleMini = { controller.toggleMini() },
        onToggleStats = { controller.showStats = !controller.showStats },
        onInteraction = {
            controller.lastInteractionMs = System.currentTimeMillis()
            controller.overlayVisible = true
        },
        onKeyRecorded = { controller.recordKey(it) },
    )

private fun buildSpikeUiState(controller: SpikeController): SpikeUiState {
    val stats = controller.frameSurface.snapshotStats()
    return SpikeUiState(
        isPlaying = controller.isPlaying,
        positionMs = controller.positionMs,
        durationMs = controller.durationMs,
        isFullscreen = controller.isFullscreen,
        miniOpen = controller.miniOpen,
        showStats = controller.showStats,
        overlayVisible = controller.overlayVisible,
        deliveredFrames = stats.deliveredFrames,
        mainDraws = stats.mainWindowDraws,
        miniDraws = stats.miniWindowDraws,
        barsOk = stats.barsOk,
    )
}

private class AutoScriptDriver(
    private val controller: SpikeController,
    private val mainState: WindowState,
    private val focusRequester: FocusRequester,
) {
    private val robot: Robot? =
        try {
            Robot()
        } catch (e: AWTException) {
            println("Robot init failed: ${e.message}")
            null
        } catch (e: SecurityException) {
            println("Robot init denied: ${e.message}")
            null
        }

    var robotKeysOk = robot != null
    var maxToggleMs = 0L
    var framesAfterFullscreenOk = true
    var miniOpenMs = 0L

    suspend fun triggerKey(
        awtKeyCode: Int,
        keyTag: String,
        fallbackAction: () -> Unit,
    ) {
        val before = controller.keysHandled[keyTag]?.get() ?: 0
        if (robot != null) {
            try {
                if (!controller.miniOpen) {
                    focusRequester.requestFocus()
                }
                robot.keyPress(awtKeyCode)
                robot.keyRelease(awtKeyCode)
            } catch (e: SecurityException) {
                println("Robot key failed ($keyTag): ${e.message}")
                robotKeysOk = false
            }
            delay(ROBOT_WAIT_MS)
        }
        val after = controller.keysHandled[keyTag]?.get() ?: 0
        if (after == before) {
            robotKeysOk = false
            fallbackAction()
            controller.recordKey(keyTag)
        }
    }

    suspend fun awaitFullscreenTransition(expectedPlacement: WindowPlacement) {
        val startNs = System.nanoTime()
        var elapsed = 0L
        while (mainState.placement != expectedPlacement && elapsed < FULLSCREEN_WAIT_MAX_MS) {
            delay(PLACEMENT_POLL_MS)
            elapsed = ((System.nanoTime() - startNs) / MILLIS_PER_SECOND_NS).toLong()
        }
        maxToggleMs = max(maxToggleMs, elapsed)
        val countBefore = controller.frameSurface.deliveredCount
        delay(FULLSCREEN_ADVANCE_WAIT_MS)
        if (controller.frameSurface.deliveredCount <= countBefore) {
            framesAfterFullscreenOk = false
        }
    }

    suspend fun awaitMiniOpen() {
        val startNs = System.nanoTime()
        var elapsed = 0L
        while (controller.miniShownNs == 0L && elapsed < MINI_WAIT_MAX_MS) {
            delay(PLACEMENT_POLL_MS)
            elapsed = ((System.nanoTime() - startNs) / MILLIS_PER_SECOND_NS).toLong()
        }
        miniOpenMs = elapsed
    }
}

private suspend fun runAutoScript(
    controller: SpikeController,
    mainState: WindowState,
    focusRequester: FocusRequester,
): Boolean {
    val startMs = System.currentTimeMillis()
    val driver = AutoScriptDriver(controller, mainState, focusRequester)

    delay((AUTO_FIRST_SPACE_MS - (System.currentTimeMillis() - startMs)).coerceAtLeast(0L))
    driver.triggerKey(KeyEvent.VK_SPACE, "Space") { controller.togglePlayPause() }
    delay(AUTO_PAUSE_RESUME_GAP_MS)
    driver.triggerKey(KeyEvent.VK_SPACE, "Space") { controller.togglePlayPause() }

    delay((AUTO_FULLSCREEN_ON_MS - (System.currentTimeMillis() - startMs)).coerceAtLeast(0L))
    driver.triggerKey(KeyEvent.VK_F, "F") { controller.toggleFullscreen() }
    driver.awaitFullscreenTransition(WindowPlacement.Fullscreen)

    delay((AUTO_FULLSCREEN_OFF_MS - (System.currentTimeMillis() - startMs)).coerceAtLeast(0L))
    driver.triggerKey(KeyEvent.VK_F, "F") { controller.toggleFullscreen() }
    driver.awaitFullscreenTransition(WindowPlacement.Floating)

    delay((AUTO_MINI_ON_MS - (System.currentTimeMillis() - startMs)).coerceAtLeast(0L))
    val cpuBeforeMini = currentProcessCpuSeconds()
    driver.triggerKey(KeyEvent.VK_M, "M") { controller.toggleMini() }
    driver.awaitMiniOpen()

    delay((AUTO_MINI_OFF_MS - (System.currentTimeMillis() - startMs)).coerceAtLeast(0L))
    val cpuAtMiniClose = currentProcessCpuSeconds()
    driver.triggerKey(KeyEvent.VK_M, "M") { controller.toggleMini() }

    delay((AUTO_FINISH_MS - (System.currentTimeMillis() - startMs)).coerceAtLeast(0L))
    return finishAutoRun(controller, driver, cpuBeforeMini, cpuAtMiniClose)
}

private fun finishAutoRun(
    controller: SpikeController,
    driver: AutoScriptDriver,
    cpuBeforeMini: Double,
    cpuAtMiniClose: Double,
): Boolean {
    val composeBitmap = controller.frameSurface.imageBitmap.value
    val composeBarsOk = composeBitmap != null && classifyImageBitmapBars(composeBitmap).allOk
    val stats = controller.frameSurface.snapshotStats()
    val expectedFrames =
        controller.durationMs
            .takeIf { it > 0 }
            ?.let { (it * EXPECTED_FPS / MILLIS_PER_SECOND).roundToInt() }
            ?: DEFAULT_EXPECTED_FRAMES
    val keysMap = controller.keysHandled.mapValues { it.value.get() }
    val sessionType =
        listOfNotNull(
            System.getenv("XDG_SESSION_TYPE")?.let { "xdg=$it" },
            System.getenv("WAYLAND_DISPLAY")?.let { "wayland=$it" },
            System.getenv("DISPLAY")?.let { "display=$it" },
        ).joinToString(";")

    val result =
        SpikeResult(
            env = buildSpikeEnvInfo(controller.loaded),
            playback = buildPlaybackStats(controller.clipFile.name, "A", expectedFrames, stats),
            windowed =
                SpikeWindowedMetrics(
                    composeFramesMain = stats.mainWindowDraws,
                    composeFramesMini = stats.miniWindowDraws,
                    fullscreenToggleMsMax = driver.maxToggleMs,
                    framesAfterFullscreenOk = driver.framesAfterFullscreenOk,
                    miniOpenMs = driver.miniOpenMs,
                    robotKeys = driver.robotKeysOk,
                    keysHandled = keysMap,
                    composeBarsOk = composeBarsOk,
                    alwaysOnTopFlag = controller.alwaysOnTopFlag,
                    sessionType = sessionType,
                ),
        )
    val json = result.toJson()
    writeSpikeResult(mode = "windowed", json = json)
    println("RESULT $json")
    println(
        "WINDOW_FACTS miniBounds=${controller.miniReportedBounds} " +
            "miniDelivered=${controller.miniDeliveredEnd - controller.miniDeliveredStart} " +
            "cpuBeforeMini=$cpuBeforeMini cpuAtMiniClose=$cpuAtMiniClose",
    )

    val firstFrameOk = stats.firstFrameMs in 0..T2_MAX_FIRST_FRAME_MS
    val fullscreenOk = driver.maxToggleMs <= T6_MAX_TOGGLE_MS && driver.framesAfterFullscreenOk
    return firstFrameOk &&
        stats.barsOk &&
        composeBarsOk &&
        fullscreenOk &&
        stats.mainWindowDraws > 0 &&
        stats.miniWindowDraws > 0
}
