package com.drift.stream.spike

import uk.co.caprica.vlcj.binding.support.runtime.RuntimeUtil
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private const val DEFAULT_CLIP_PATH = "spike/media/pcs1-1080p30.mp4"
private const val EXPECTED_FPS = 30.0
private const val DEFAULT_EXPECTED_FRAMES = 300
private const val FILE_PLAYBACK_TIMEOUT_SECONDS = 25L
private const val HTTP_START_TIMEOUT_MS = 8000L
private const val SEEK_TARGET_MS = 5000L
private const val MIN_POST_SEEK_TIME_MS = 4500L
private const val SEEK_TIMEOUT_MS = 6000L
private const val POLL_INTERVAL_MS = 20L
private const val MIN_HTTP_FRAMES_BEFORE_SEEK = 10
private const val MIN_HTTP_FRAMES_AFTER_SEEK = 15
private const val T1_MIN_DELIVERED_PCT = 95.0
private const val MILLIS_PER_SECOND = 1000.0
private const val NANOS_PER_MS = 1_000_000L

private data class SelfTestCliArgs(
    val clipPath: String,
    val outPath: String,
    val vlcDir: String?,
    val setPluginPathEnv: Boolean,
    val extraVlcArgs: List<String>,
)

private data class HttpVerificationResult(
    val httpOk: Boolean,
    val httpSeekOk: Boolean,
    val httpFirstFrameMs: Long,
    val postSeekTimeMs: Long,
)

private data class OriginCheckResult(
    val actualLibvlcDir: String,
    val bundlePlugins: Int,
    val systemPlugins: Int,
    val pluginsFromBundleOk: Boolean,
    val method: String,
)

fun runVlcSelfTest(args: Array<String>): Int {
    val cli = parseSelfTestArgs(args)
    val clipFile = File(cli.clipPath)
    require(clipFile.isFile) { "Self-test clip does not exist: ${clipFile.absolutePath}" }

    val frameSurface = FrameSurface(enableComposeBitmap = false)
    val startupNanos = System.nanoTime()
    frameSurface.markPlayStarted()

    val vlcArgs = listOf("--aout=dummy") + cli.extraVlcArgs
    val resourcesDir =
        System
            .getProperty(COMPOSE_RESOURCES_DIR_PROPERTY)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    var loadError: String? = null
    val loaded =
        try {
            VlcLoader.createFactory(
                explicitDir = cli.vlcDir,
                extraArgs = vlcArgs,
                resourcesDir = resourcesDir,
                setPluginPathEnv = cli.setPluginPathEnv,
            )
        } catch (error: IllegalStateException) {
            loadError = error.message ?: "IllegalStateException"
            null
        } catch (error: IllegalArgumentException) {
            loadError = error.message ?: "IllegalArgumentException"
            null
        } catch (error: UnsatisfiedLinkError) {
            loadError = error.message ?: "UnsatisfiedLinkError"
            null
        }

    return if (loaded == null) {
        writeAndPrintFailure(cli, clipFile.name, resourcesDir, loadError ?: "Unknown VLC error")
    } else {
        val factoryInitMs = ((System.nanoTime() - startupNanos) / NANOS_PER_MS).coerceAtLeast(0L)
        executeLoadedSelfTest(cli, clipFile, frameSurface, loaded, factoryInitMs)
    }
}

private fun executeLoadedSelfTest(
    cli: SelfTestCliArgs,
    clipFile: File,
    frameSurface: FrameSurface,
    loaded: LoadedVlc,
    factoryInitMs: Long,
): Int {
    val player = loaded.factory.mediaPlayers().newEmbeddedMediaPlayer()
    var expectedFrames = DEFAULT_EXPECTED_FRAMES
    val fileStats: FrameSurfaceStats
    val httpResult: HttpVerificationResult
    val originResult: OriginCheckResult

    try {
        player.videoSurface().set(frameSurface.createVideoSurface(loaded.factory))
        expectedFrames = playClipToCompletion(player, clipFile)
        fileStats = frameSurface.snapshotStats()
        httpResult = verifyHttpPlaybackAndSeek(player, frameSurface, clipFile)
        originResult = inspectPluginOrigins(loaded)
    } finally {
        player.controls().stop()
        player.release()
        loaded.factory.release()
    }

    val playback = buildPlaybackStats(clipFile.name, "A", expectedFrames, fileStats)
    val env =
        buildSpikeEnvInfo(loaded).copy(
            libvlcDir = originResult.actualLibvlcDir,
            bundleDir = loaded.bundleDir,
            resourcesDir = loaded.resourcesDir,
        )
    val passed =
        playback.deliveredPct >= T1_MIN_DELIVERED_PCT &&
            playback.barsOk &&
            httpResult.httpOk &&
            httpResult.httpSeekOk &&
            originResult.pluginsFromBundleOk

    val result =
        SpikeResult(
            env = env,
            playback = playback,
            selfTest =
                SpikeSelfTestMetrics(
                    factoryInitMs = factoryInitMs,
                    httpOk = httpResult.httpOk,
                    httpSeekOk = httpResult.httpSeekOk,
                    httpFirstFrameMs = httpResult.httpFirstFrameMs,
                    postSeekTimeMs = httpResult.postSeekTimeMs,
                    bundlePlugins = originResult.bundlePlugins,
                    systemPlugins = originResult.systemPlugins,
                    pluginsFromBundleOk = originResult.pluginsFromBundleOk,
                    pluginCheckMethod = originResult.method,
                ),
        )
    val json = result.toJson()
    writeOutputJson(cli.outPath, json)
    println("RESULT $json")
    return if (passed) 0 else 1
}

private fun playClipToCompletion(
    player: EmbeddedMediaPlayer,
    clipFile: File,
): Int {
    val doneLatch = CountDownLatch(1)
    val listener =
        object : MediaPlayerEventAdapter() {
            override fun finished(mediaPlayer: MediaPlayer) {
                doneLatch.countDown()
            }

            override fun error(mediaPlayer: MediaPlayer) {
                doneLatch.countDown()
            }
        }
    player.events().addMediaPlayerEventListener(listener)
    player.media().play(clipFile.absolutePath)
    doneLatch.await(FILE_PLAYBACK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    val durationMs = player.status().length().takeIf { it > 0 }
    player.controls().stop()
    player.events().removeMediaPlayerEventListener(listener)
    return if (durationMs != null) {
        (durationMs * EXPECTED_FPS / MILLIS_PER_SECOND).roundToInt()
    } else {
        DEFAULT_EXPECTED_FRAMES
    }
}

private fun verifyHttpPlaybackAndSeek(
    player: EmbeddedMediaPlayer,
    frameSurface: FrameSurface,
    clipFile: File,
): HttpVerificationResult {
    LocalHttpServer(clipFile).use { server ->
        val beforeHttpFrames = frameSurface.deliveredCount
        val httpStartNanos = System.nanoTime()
        player.media().play(server.url)

        val firstFrameArrived =
            waitUntil(HTTP_START_TIMEOUT_MS) {
                frameSurface.deliveredCount > beforeHttpFrames
            }
        val httpFirstFrameMs =
            if (firstFrameArrived) {
                ((System.nanoTime() - httpStartNanos) / NANOS_PER_MS).coerceAtLeast(0L)
            } else {
                -1L
            }

        val httpFramesReady =
            firstFrameArrived &&
                waitUntil(HTTP_START_TIMEOUT_MS) {
                    frameSurface.deliveredCount >= beforeHttpFrames + MIN_HTTP_FRAMES_BEFORE_SEEK
                }
        if (!httpFramesReady) {
            return HttpVerificationResult(
                httpOk = false,
                httpSeekOk = false,
                httpFirstFrameMs = httpFirstFrameMs,
                postSeekTimeMs = player.status().time(),
            )
        }

        val framesBeforeSeek = frameSurface.deliveredCount
        player.controls().setTime(SEEK_TARGET_MS)
        val seekAdvanced =
            waitUntil(SEEK_TIMEOUT_MS) {
                val timeNow = player.status().time()
                val newFrames = frameSurface.deliveredCount - framesBeforeSeek
                timeNow >= MIN_POST_SEEK_TIME_MS && newFrames >= MIN_HTTP_FRAMES_AFTER_SEEK
            }
        val postSeekTimeMs = player.status().time()
        val barsStillOk = frameSurface.snapshotStats().barsOk
        return HttpVerificationResult(
            httpOk = barsStillOk,
            httpSeekOk = seekAdvanced && barsStillOk,
            httpFirstFrameMs = httpFirstFrameMs,
            postSeekTimeMs = postSeekTimeMs,
        )
    }
}

private fun inspectPluginOrigins(loaded: LoadedVlc): OriginCheckResult {
    val bundleDir = loaded.bundleDir
    val isWindows = RuntimeUtil.isWindows()
    val method = if (isWindows) "win32_toolhelp32_modules" else "proc_self_maps"

    val (actualLibvlcDir, origins) =
        if (isWindows) {
            val modules = currentWindowsLoadedModulePaths()
            val libDir = findWindowsLoadedLibvlcDir(modules) ?: loaded.libvlcDir
            val parsedOrigins =
                if (bundleDir.isNullOrBlank()) {
                    PluginOrigins(bundlePlugins = 0, systemPlugins = 0)
                } else {
                    windowsModulePluginOrigins(modules, bundleDir)
                }
            libDir to parsedOrigins
        } else {
            val mapsText = readProcSelfMaps()
            logLinuxCoreMapping(mapsText)
            val libDir = findLoadedLibvlcDir(mapsText) ?: loaded.libvlcDir
            val parsedOrigins =
                if (bundleDir.isNullOrBlank()) {
                    PluginOrigins(bundlePlugins = 0, systemPlugins = 0)
                } else {
                    pluginOrigins(mapsText = mapsText, bundleDir = bundleDir)
                }
            libDir to parsedOrigins
        }

    val libFromBundle =
        !bundleDir.isNullOrBlank() &&
            File(actualLibvlcDir).canonicalPath.equals(
                File(bundleDir).canonicalPath,
                ignoreCase = isWindows,
            )
    return OriginCheckResult(
        actualLibvlcDir = actualLibvlcDir,
        bundlePlugins = origins.bundlePlugins,
        systemPlugins = origins.systemPlugins,
        pluginsFromBundleOk = libFromBundle && origins.ok && loaded.loaderChoice == "bundled",
        method = method,
    )
}

private fun logLinuxCoreMapping(mapsText: String) {
    val mapped =
        mapsText
            .lineSequence()
            .filter { line -> "libvlc" in line }
            .mapNotNull { line -> line.trim().split(Regex("\\s+")).lastOrNull() }
            .distinct()
            .joinToString(", ")
    System.err.println("MAPS_VLC_LIBS $mapped")
}

private fun writeAndPrintFailure(
    cli: SelfTestCliArgs,
    clipName: String,
    resourcesDir: String?,
    message: String,
): Int {
    System.err.println("SELFTEST_ERROR $message")
    val json = buildFailureResult(cli, clipName, resourcesDir, message).toJson()
    writeOutputJson(cli.outPath, json)
    println("RESULT $json")
    return 1
}

private fun buildFailureResult(
    cli: SelfTestCliArgs,
    clipName: String,
    resourcesDir: String?,
    message: String,
): SpikeResult {
    val choice = resolveVlcDir(cli.vlcDir, resourcesDir) { File(it).isDirectory }
    val (loaderChoice, bundleDir) =
        when (choice) {
            is VlcDirChoice.Explicit -> "explicit" to null
            is VlcDirChoice.Invalid -> "invalid" to null
            is VlcDirChoice.Bundled -> "bundled" to File(choice.path).absolutePath
            VlcDirChoice.Discover -> "discover" to null
        }
    return SpikeResult(
        env =
            SpikeEnvironmentInfo(
                os = System.getProperty("os.name").orEmpty(),
                arch = System.getProperty("os.arch").orEmpty(),
                jdk = Runtime.version().toString(),
                vlcjVersion = VlcLoader.vlcjLibraryVersion(),
                libvlcVersion = "error",
                libvlcDir = "none",
                loaderChoice = loaderChoice,
                bundleDir = bundleDir,
                resourcesDir = resourcesDir,
            ),
        playback =
            SpikePlaybackStats(
                clip = clipName,
                approach = "A",
                expectedFrames = DEFAULT_EXPECTED_FRAMES,
                deliveredFrames = 0,
                deliveredPct = 0.0,
                firstFrameMs = -1L,
                copyMsP50 = 0.0,
                copyMsP95 = 0.0,
                lateFrames = 0,
                barsOk = false,
                cpuSeconds = currentProcessCpuSeconds(),
                peakHeapMb = currentPeakHeapMb(),
            ),
        selfTest =
            SpikeSelfTestMetrics(
                factoryInitMs = -1L,
                httpOk = false,
                httpSeekOk = false,
                httpFirstFrameMs = -1L,
                postSeekTimeMs = -1L,
                bundlePlugins = 0,
                systemPlugins = 0,
                pluginsFromBundleOk = false,
                pluginCheckMethod = if (RuntimeUtil.isWindows()) "win32_toolhelp32_modules" else "proc_self_maps",
                error = message,
            ),
    )
}

private fun waitUntil(
    timeoutMs: Long,
    condition: () -> Boolean,
): Boolean {
    val deadlineNanos = System.nanoTime() + timeoutMs * NANOS_PER_MS
    var satisfied = condition()
    while (!satisfied && System.nanoTime() < deadlineNanos) {
        Thread.sleep(POLL_INTERVAL_MS)
        satisfied = condition()
    }
    return satisfied
}

private fun writeOutputJson(
    outPath: String,
    json: String,
) {
    val target = Path.of(outPath)
    target.parent?.let { Files.createDirectories(it) }
    Files.writeString(target, json + System.lineSeparator())
}

private fun parseSelfTestArgs(args: Array<String>): SelfTestCliArgs {
    var clipPath = DEFAULT_CLIP_PATH
    var outPath = "build/spike/pcs1b-${spikeOsTag()}-selftest.json"
    var vlcDir: String? = null
    var setPluginPathEnv = true
    val extraVlcArgs = mutableListOf<String>()

    var i = 0
    while (i < args.size) {
        val arg = args[i]
        when {
            arg == "--clip" && i + 1 < args.size -> clipPath = args[++i]
            arg == "--out" && i + 1 < args.size -> outPath = args[++i]
            arg == "--vlc-dir" && i + 1 < args.size -> vlcDir = args[++i]
            arg == "--no-plugin-env" -> setPluginPathEnv = false
            arg == "--vlc-arg" && i + 1 < args.size -> extraVlcArgs.add(args[++i])
            arg.startsWith("--vlc-arg=") -> extraVlcArgs.add(arg.removePrefix("--vlc-arg="))
        }
        i++
    }
    return SelfTestCliArgs(
        clipPath = clipPath,
        outPath = outPath,
        vlcDir = vlcDir,
        setPluginPathEnv = setPluginPathEnv,
        extraVlcArgs = extraVlcArgs,
    )
}
