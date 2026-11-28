package com.drift.stream.spike

import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlin.system.exitProcess

private const val DEFAULT_CLIP_PATH = "spike/media/pcs1-1080p30.mp4"
private const val EXPECTED_FPS = 30.0
private const val DEFAULT_EXPECTED_FRAMES = 300
private const val MAX_PLAYBACK_SECONDS = 20L
private const val T1_MIN_DELIVERED_PCT = 95.0
private const val PERCENT_SCALE = 100.0
private const val MILLIS_PER_SECOND = 1000.0
private const val PERCENTILE_P50 = 50
private const val PERCENTILE_P95 = 95

fun parseSpikeArgs(args: Array<String>): SpikeCliArgs {
    var clipPath = DEFAULT_CLIP_PATH
    var vlcDir: String? = null
    var autoMode = false
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "--clip" -> {
                if (i + 1 < args.size) {
                    clipPath = args[++i]
                }
            }

            "--vlc-dir" -> {
                if (i + 1 < args.size) {
                    vlcDir = args[++i]
                }
            }

            "--auto" -> {
                autoMode = true
            }
        }
        i++
    }
    return SpikeCliArgs(clipPath = clipPath, vlcDir = vlcDir, autoMode = autoMode)
}

data class SpikeCliArgs(
    val clipPath: String,
    val vlcDir: String?,
    val autoMode: Boolean,
)

fun main(args: Array<String>) {
    val cli = parseSpikeArgs(args)
    val clipFile = File(cli.clipPath)
    require(clipFile.isFile) { "Clip file does not exist: ${clipFile.absolutePath}" }

    val loaded = VlcLoader.createFactory(cli.vlcDir, listOf("--aout=dummy"))
    val factory = loaded.factory
    val player = factory.mediaPlayers().newEmbeddedMediaPlayer()
    val frameSurface = FrameSurface(enableComposeBitmap = false)
    player.videoSurface().set(frameSurface.createVideoSurface(factory))

    val doneLatch = CountDownLatch(1)
    player.events().addMediaPlayerEventListener(
        object : MediaPlayerEventAdapter() {
            override fun finished(mediaPlayer: MediaPlayer) {
                doneLatch.countDown()
            }

            override fun error(mediaPlayer: MediaPlayer) {
                doneLatch.countDown()
            }
        },
    )

    frameSurface.markPlayStarted()
    player.media().play(clipFile.absolutePath)
    doneLatch.await(MAX_PLAYBACK_SECONDS, TimeUnit.SECONDS)

    val durationMs = player.status().length().takeIf { it > 0 }
    val expectedFrames =
        if (durationMs != null) {
            (durationMs * EXPECTED_FPS / MILLIS_PER_SECOND).roundToInt()
        } else {
            DEFAULT_EXPECTED_FRAMES
        }

    player.controls().stop()
    player.release()
    factory.release()

    val stats = frameSurface.snapshotStats()
    val result = buildHeadlessResult(loaded, clipFile.name, expectedFrames, stats)
    val json = result.toJson()
    writeSpikeResult(mode = "headless", json = json)
    println("RESULT $json")
    val passed = result.playback.deliveredPct >= T1_MIN_DELIVERED_PCT && stats.barsOk
    exitProcess(if (passed) 0 else 1)
}

fun buildSpikeEnvInfo(loaded: LoadedVlc): SpikeEnvironmentInfo =
    SpikeEnvironmentInfo(
        os = System.getProperty("os.name").orEmpty(),
        arch = System.getProperty("os.arch").orEmpty(),
        jdk = Runtime.version().toString(),
        vlcjVersion = VlcLoader.vlcjLibraryVersion(),
        libvlcVersion = loaded.libvlcVersion,
        libvlcDir = loaded.libvlcDir,
        loaderChoice = loaded.loaderChoice,
    )

fun buildPlaybackStats(
    clipName: String,
    approach: String,
    expectedFrames: Int,
    stats: FrameSurfaceStats,
): SpikePlaybackStats {
    val deliveredPct =
        if (expectedFrames > 0) (stats.deliveredFrames * PERCENT_SCALE) / expectedFrames else 0.0
    return SpikePlaybackStats(
        clip = clipName,
        approach = approach,
        expectedFrames = expectedFrames,
        deliveredFrames = stats.deliveredFrames,
        deliveredPct = deliveredPct,
        firstFrameMs = stats.firstFrameMs,
        copyMsP50 = percentileNearestRank(stats.copyDurationsMs, PERCENTILE_P50),
        copyMsP95 = percentileNearestRank(stats.copyDurationsMs, PERCENTILE_P95),
        lateFrames = countLateFrames(stats.deliveryTimestampsMs, MILLIS_PER_SECOND / EXPECTED_FPS),
        barsOk = stats.barsOk,
        cpuSeconds = currentProcessCpuSeconds(),
        peakHeapMb = currentPeakHeapMb(),
    )
}

private fun buildHeadlessResult(
    loaded: LoadedVlc,
    clipName: String,
    expectedFrames: Int,
    stats: FrameSurfaceStats,
): SpikeResult =
    SpikeResult(
        env = buildSpikeEnvInfo(loaded),
        playback = buildPlaybackStats(clipName, "A", expectedFrames, stats),
    )
