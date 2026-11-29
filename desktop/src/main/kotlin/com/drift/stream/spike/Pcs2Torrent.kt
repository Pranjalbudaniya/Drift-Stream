package com.drift.stream.spike

import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlin.system.exitProcess

private val DEFAULT_CLIPS =
    listOf(
        "spike/media/pcs1-1080p30.mp4",
        "spike/media/pcs2-tailindex-1080p30.mp4",
    )

private const val TOKEN_BYTES = 16
private const val EXPECTED_FPS = 30.0
private const val DEFAULT_EXPECTED_FRAMES = 300
private const val MILLIS_PER_SECOND = 1000.0
private const val NANOS_PER_MS = 1_000_000L
private const val PLAYBACK_WAIT_TIMEOUT_SECONDS = 35L
private const val SEEK_TRIGGER_PLAY_TIME_MS = 5000L
private const val SEEK_TRIGGER_TIMEOUT_MS = 20_000L
private const val SEEK_TARGET_TIME_MS = 7000L
private const val SEEK_RECOVERY_TIMEOUT_MS = 5000L
private const val MIN_POST_SEEK_TIME_MS = 6500L
private const val MIN_FRAMES_AFTER_SEEK = 15
private const val POLL_INTERVAL_MS = 25L
private const val J3_MAX_METADATA_MS = 5000L
private const val J4_MIN_DELIVERED_PCT = 95.0
private const val J5_MAX_SEEK_RECOVERY_MS = 5000L
private const val J6_MAX_STOP_MS = 3000L
private const val HS_ERR_PREFIX = "hs_err_pid"
private const val HS_ERR_SUFFIX = ".log"
private const val PERCENT_SCALE = 100.0

private data class TorrentSelfTestArgs(
    val clipPaths: List<String>,
    val outPath: String,
    val vlcDir: String?,
    val setPluginPathEnv: Boolean,
    val uploadLimitBytesPerSec: Int,
    val extraVlcArgs: List<String>,
)

private data class TorrentPlaybackReport(
    val expectedFrames: Int,
    val deliveredPct: Double,
    val firstFrameMs: Long,
    val downloadedPctAtFirstFrame: Double,
    val barsOk: Boolean,
    val seekOk: Boolean,
    val seekRecoveryMs: Long,
)

private data class TorrentVariantResult(
    val os: String,
    val arch: String,
    val jdk: String,
    val jlibtorrentVersion: String,
    val libtorrentVersion: String,
    val nativeLoadMs: Long,
    val variant: String,
    val magnetMetadataOk: Boolean,
    val metadataMs: Long,
    val peersConnected: Int,
    val uploadLimitBytes: Int,
    val pieceLength: Int,
    val pieceCount: Int,
    val downloadCompleteMs: Long,
    val firstFrameMs: Long,
    val downloadedPctAtFirstFrame: Double,
    val deliveredPct: Double,
    val barsOk: Boolean,
    val seekOk: Boolean,
    val seekRecoveryMs: Long,
    val httpRangeRequests: Int,
    val sha256Ok: Boolean,
    val stopMs: Long,
    val cleanupOk: Boolean,
    val peakHeapMb: Double,
    val libvlcDir: String,
    val loaderChoice: String,
    val error: String? = null,
) {
    fun passedThresholds(): Boolean {
        val baseOk =
            error == null &&
                sha256Ok &&
                metadataMs in 0..J3_MAX_METADATA_MS &&
                deliveredPct >= J4_MIN_DELIVERED_PCT &&
                barsOk &&
                seekOk &&
                seekRecoveryMs in 0..J5_MAX_SEEK_RECOVERY_MS &&
                stopMs in 0..J6_MAX_STOP_MS &&
                cleanupOk
        val isFaststart = "tailindex" !in variant.lowercase(Locale.ROOT)
        return baseOk && (!isFaststart || downloadedPctAtFirstFrame < PERCENT_SCALE)
    }

    fun toJson(): String {
        val fields =
            listOf(
                "os" to os,
                "arch" to arch,
                "jdk" to jdk,
                "jlibtorrentVersion" to jlibtorrentVersion,
                "libtorrentVersion" to libtorrentVersion,
                "nativeLoadMs" to nativeLoadMs,
                "variant" to variant,
                "magnetMetadataOk" to magnetMetadataOk,
                "metadataMs" to metadataMs,
                "peersConnected" to peersConnected,
                "uploadLimitBytes" to uploadLimitBytes,
                "pieceLength" to pieceLength,
                "pieceCount" to pieceCount,
                "downloadCompleteMs" to downloadCompleteMs,
                "firstFrameMs" to firstFrameMs,
                "downloadedPctAtFirstFrame" to downloadedPctAtFirstFrame,
                "deliveredPct" to deliveredPct,
                "barsOk" to barsOk,
                "seekOk" to seekOk,
                "seekRecoveryMs" to seekRecoveryMs,
                "httpRangeRequests" to httpRangeRequests,
                "sha256Ok" to sha256Ok,
                "stopMs" to stopMs,
                "cleanupOk" to cleanupOk,
                "peakHeapMb" to peakHeapMb,
                "libvlcDir" to libvlcDir,
                "loaderChoice" to loaderChoice,
            ) + listOfNotNull(error?.let { "error" to it })
        return fields.joinToString(prefix = "{", postfix = "}", separator = ",") { (k, v) ->
            val encodedValue =
                when (v) {
                    is String -> "\"${escapeJsonString(v)}\""
                    is Double -> String.format(Locale.ROOT, "%.3f", v)
                    is Number, is Boolean -> v.toString()
                    else -> "\"${escapeJsonString(v.toString())}\""
                }
            "\"${escapeJsonString(k)}\":$encodedValue"
        }
    }

    private fun escapeJsonString(value: String): String =
        buildString(value.length) {
            for (ch in value) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(ch)
                }
            }
        }
}

private data class VariantRunSummary(
    val clipName: String,
    val playback: TorrentPlaybackReport,
    val httpRangeRequests: Int,
    val downloadCompleteMs: Long,
    val sha256Ok: Boolean,
    val peersConnected: Int,
    val shutdown: TorrentShutdownMetrics,
    val cleanLogs: Boolean,
    val error: String?,
)

fun main(args: Array<String>) {
    exitProcess(runTorrentSelfTest(args))
}

fun runTorrentSelfTest(args: Array<String>): Int {
    val cli = parseTorrentArgs(args)
    val initialCrashLogs = existingHsErrLogs()
    val libraryInfo = SpikeTorrentBackend.ensureLoaded()
    println(
        "JLIBTORRENT jlibtorrent=${libraryInfo.jlibtorrentVersion} " +
            "libtorrent=${libraryInfo.libtorrentVersion} nativeLoadMs=${libraryInfo.nativeLoadMs}",
    )

    val results =
        cli.clipPaths.map { clipPath ->
            runSingleVariant(cli, File(clipPath), libraryInfo, initialCrashLogs)
        }

    for (result in results) {
        println("RESULT ${result.toJson()}")
    }
    val hasNewCrashLog = (existingHsErrLogs() - initialCrashLogs).isNotEmpty()
    val allPassed = results.all { it.passedThresholds() } && !hasNewCrashLog
    val reportJson =
        results.joinToString(
            prefix = "{\"results\":[",
            postfix = "],\"passed\":$allPassed,\"newHsErrLogs\":$hasNewCrashLog}",
            separator = ",",
        ) { it.toJson() }
    val outTarget = Path.of(cli.outPath)
    outTarget.parent?.let { Files.createDirectories(it) }
    Files.writeString(outTarget, reportJson + System.lineSeparator())
    return if (allPassed) 0 else 1
}

private fun runSingleVariant(
    cli: TorrentSelfTestArgs,
    clipFile: File,
    libraryInfo: TorrentLibraryInfo,
    initialCrashLogs: Set<String>,
): TorrentVariantResult {
    require(clipFile.isFile) { "Torrent self-test clip missing: ${clipFile.absolutePath}" }
    val resourcesDir =
        System
            .getProperty(COMPOSE_RESOURCES_DIR_PROPERTY)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    val loadedVlc =
        VlcLoader.createFactory(
            explicitDir = cli.vlcDir,
            extraArgs = listOf("--aout=dummy") + cli.extraVlcArgs,
            resourcesDir = resourcesDir,
            setPluginPathEnv = cli.setPluginPathEnv,
        )

    return executeVariantWithVlc(cli, clipFile, libraryInfo, loadedVlc, initialCrashLogs)
}

private fun executeVariantWithVlc(
    cli: TorrentSelfTestArgs,
    clipFile: File,
    libraryInfo: TorrentLibraryInfo,
    loadedVlc: LoadedVlc,
    initialCrashLogs: Set<String>,
): TorrentVariantResult {
    val variantConfig =
        TorrentVariantConfig(
            clipFile = clipFile,
            uploadLimitBytesPerSec = cli.uploadLimitBytesPerSec,
        )
    val session = SpikeTorrentBackend.startLoopbackSession(variantConfig)
    val player = loadedVlc.factory.mediaPlayers().newEmbeddedMediaPlayer()
    val frameSurface = FrameSurface(enableComposeBitmap = false)
    val tokenBytes = ByteArray(TOKEN_BYTES).also { SecureRandom().nextBytes(it) }
    val tokenHex = tokenBytes.joinToString(separator = "") { "%02x".format(Locale.ROOT, it) }
    val streamRoute = "/t/$tokenHex/stream.mp4"

    var playbackReport =
        TorrentPlaybackReport(
            expectedFrames = DEFAULT_EXPECTED_FRAMES,
            deliveredPct = 0.0,
            firstFrameMs = -1L,
            downloadedPctAtFirstFrame = 0.0,
            barsOk = false,
            seekOk = false,
            seekRecoveryMs = -1L,
        )
    var httpRequests = 0
    var downloadCompleteMs = -1L
    var sha256Ok = false
    var variantError: String? = null

    try {
        LocalHttpServer(session.createByteSource(), streamRoute).use { server ->
            playbackReport = playTorrentStream(player, loadedVlc, frameSurface, session, server.url)
            httpRequests = server.httpRangeRequests
        }
        downloadCompleteMs = session.awaitDownloadComplete()
        sha256Ok = sha256Hex(clipFile) == sha256Hex(session.clipFileOnDisk)
    } catch (error: IOException) {
        variantError = error.message ?: "IOException"
    } catch (error: IllegalStateException) {
        variantError = error.message ?: "IllegalStateException"
    } finally {
        player.controls().stop()
        player.release()
        loadedVlc.factory.release()
    }

    val summary =
        VariantRunSummary(
            clipName = clipFile.name,
            playback = playbackReport,
            httpRangeRequests = httpRequests,
            downloadCompleteMs = downloadCompleteMs,
            sha256Ok = sha256Ok,
            peersConnected = session.samplePeersConnected(),
            shutdown = session.shutdownAndCleanup(),
            cleanLogs = (existingHsErrLogs() - initialCrashLogs).isEmpty(),
            error = variantError,
        )
    return buildVariantResult(cli, libraryInfo, loadedVlc, session.startup, summary)
}

private fun buildVariantResult(
    cli: TorrentSelfTestArgs,
    libraryInfo: TorrentLibraryInfo,
    loadedVlc: LoadedVlc,
    startup: TorrentStartupMetrics,
    summary: VariantRunSummary,
): TorrentVariantResult =
    TorrentVariantResult(
        os = System.getProperty("os.name").orEmpty(),
        arch = System.getProperty("os.arch").orEmpty(),
        jdk = Runtime.version().toString(),
        jlibtorrentVersion = libraryInfo.jlibtorrentVersion,
        libtorrentVersion = libraryInfo.libtorrentVersion,
        nativeLoadMs = libraryInfo.nativeLoadMs,
        variant = summary.clipName,
        magnetMetadataOk = startup.magnetMetadataOk,
        metadataMs = startup.metadataMs,
        peersConnected = summary.peersConnected,
        uploadLimitBytes = cli.uploadLimitBytesPerSec,
        pieceLength = startup.pieceLength,
        pieceCount = startup.pieceCount,
        downloadCompleteMs = summary.downloadCompleteMs,
        firstFrameMs = summary.playback.firstFrameMs,
        downloadedPctAtFirstFrame = summary.playback.downloadedPctAtFirstFrame,
        deliveredPct = summary.playback.deliveredPct,
        barsOk = summary.playback.barsOk,
        seekOk = summary.playback.seekOk,
        seekRecoveryMs = summary.playback.seekRecoveryMs,
        httpRangeRequests = summary.httpRangeRequests,
        sha256Ok = summary.sha256Ok,
        stopMs = summary.shutdown.stopMs,
        cleanupOk = summary.shutdown.cleanupOk && summary.cleanLogs,
        peakHeapMb = currentPeakHeapMb(),
        libvlcDir = loadedVlc.libvlcDir,
        loaderChoice = loadedVlc.loaderChoice,
        error = summary.error,
    )

private fun playTorrentStream(
    player: EmbeddedMediaPlayer,
    loadedVlc: LoadedVlc,
    frameSurface: FrameSurface,
    session: SpikeTorrentSession,
    streamUrl: String,
): TorrentPlaybackReport {
    player.videoSurface().set(frameSurface.createVideoSurface(loadedVlc.factory))
    val doneLatch = CountDownLatch(1)
    val listener =
        object : MediaPlayerEventAdapter() {
            override fun finished(mediaPlayer: MediaPlayer) = doneLatch.countDown()

            override fun error(mediaPlayer: MediaPlayer) = doneLatch.countDown()
        }
    player.events().addMediaPlayerEventListener(listener)

    frameSurface.markPlayStarted()
    player.media().play(streamUrl)

    var firstFrameRecorded = false
    var downloadedPctAtFirstFrame = 0.0
    var seekReady = false
    val triggerDeadline = System.nanoTime() + SEEK_TRIGGER_TIMEOUT_MS * NANOS_PER_MS
    while (!seekReady && System.nanoTime() < triggerDeadline && doneLatch.count > 0L) {
        session.pollProgress()
        if (!firstFrameRecorded && frameSurface.deliveredCount > 0) {
            downloadedPctAtFirstFrame = session.downloadedClipPct()
            firstFrameRecorded = true
        }
        seekReady = firstFrameRecorded && player.status().time() >= SEEK_TRIGGER_PLAY_TIME_MS
        if (!seekReady) Thread.sleep(POLL_INTERVAL_MS)
    }

    val preSeekTimeMs = player.status().time().coerceAtLeast(0L)
    val framesBeforeSeek = frameSurface.deliveredCount
    val seekStartNanos = System.nanoTime()
    player.controls().setTime(SEEK_TARGET_TIME_MS)
    val seekOk = awaitSeekRecovery(player, frameSurface, session, framesBeforeSeek)
    val seekRecoveryMs = ((System.nanoTime() - seekStartNanos) / NANOS_PER_MS).coerceAtLeast(0L)

    val finishDeadline = seekStartNanos + PLAYBACK_WAIT_TIMEOUT_SECONDS * MILLIS_PER_SECOND.toLong() * NANOS_PER_MS
    while (doneLatch.count > 0L && System.nanoTime() < finishDeadline) {
        session.pollProgress()
        doneLatch.await(POLL_INTERVAL_MS, TimeUnit.MILLISECONDS)
    }
    val durationMs = player.status().length().takeIf { it > 0 }
    val skippedMs = (SEEK_TARGET_TIME_MS - preSeekTimeMs).coerceAtLeast(0L)
    val expectedFrames =
        durationMs?.let { ((it - skippedMs).coerceAtLeast(1L) * EXPECTED_FPS / MILLIS_PER_SECOND).roundToInt() }
            ?: DEFAULT_EXPECTED_FRAMES
    player.events().removeMediaPlayerEventListener(listener)
    val stats = frameSurface.snapshotStats()
    val deliveredPct = ((stats.deliveredFrames.toDouble() / expectedFrames) * PERCENT_SCALE).coerceAtMost(PERCENT_SCALE)
    return TorrentPlaybackReport(
        expectedFrames = expectedFrames,
        deliveredPct = deliveredPct,
        firstFrameMs = stats.firstFrameMs,
        downloadedPctAtFirstFrame = downloadedPctAtFirstFrame,
        barsOk = stats.barsOk,
        seekOk = seekOk,
        seekRecoveryMs = seekRecoveryMs,
    )
}

private fun awaitSeekRecovery(
    player: EmbeddedMediaPlayer,
    frameSurface: FrameSurface,
    session: SpikeTorrentSession,
    framesBeforeSeek: Int,
): Boolean {
    val deadline = System.nanoTime() + SEEK_RECOVERY_TIMEOUT_MS * NANOS_PER_MS
    while (System.nanoTime() < deadline) {
        session.pollProgress()
        val currentTime = player.status().time()
        val postSeekFrames = frameSurface.deliveredCount - framesBeforeSeek
        if (currentTime >= MIN_POST_SEEK_TIME_MS && postSeekFrames >= MIN_FRAMES_AFTER_SEEK) {
            return true
        }
        Thread.sleep(POLL_INTERVAL_MS)
    }
    return false
}

private fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(SPIKE_PIECE_LENGTH_BYTES)
        var read = input.read(buffer)
        while (read > 0) {
            digest.update(buffer, 0, read)
            read = input.read(buffer)
        }
    }
    return digest.digest().joinToString(separator = "") { "%02x".format(Locale.ROOT, it) }
}

private fun existingHsErrLogs(): Set<String> {
    val cwd = File(System.getProperty("user.dir").orEmpty().ifEmpty { "." })
    return cwd
        .listFiles { _, name -> name.startsWith(HS_ERR_PREFIX) && name.endsWith(HS_ERR_SUFFIX) }
        ?.map { it.name }
        ?.toSet()
        .orEmpty()
}

private fun parseTorrentArgs(args: Array<String>): TorrentSelfTestArgs {
    val clips = mutableListOf<String>()
    val extraVlcArgs = mutableListOf<String>()
    val singles = mutableMapOf<String, String>()
    var index = 0
    while (index < args.size) {
        val current = args[index]
        when {
            current == "--clip" -> args.getOrNull(++index)?.let(clips::add)
            current == "--vlc-arg" -> args.getOrNull(++index)?.let(extraVlcArgs::add)
            current.startsWith("--vlc-arg=") -> extraVlcArgs.add(current.removePrefix("--vlc-arg="))
            current.startsWith("--no-") -> singles[current] = "true"
            else -> args.getOrNull(++index)?.let { singles[current] = it }
        }
        index++
    }
    val uploadLimit = singles["--upload-limit"]?.toIntOrNull() ?: DEFAULT_UPLOAD_LIMIT_BYTES_PER_SEC
    return TorrentSelfTestArgs(
        clipPaths = clips.ifEmpty { DEFAULT_CLIPS },
        outPath = singles["--out"] ?: "build/spike/pcs2-${spikeOsTag()}-selftest.json",
        vlcDir = singles["--vlc-dir"],
        setPluginPathEnv = "--no-plugin-env" !in singles,
        uploadLimitBytesPerSec = uploadLimit,
        extraVlcArgs = extraVlcArgs,
    )
}
