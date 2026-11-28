package com.drift.stream.spike

import java.lang.management.ManagementFactory
import java.lang.management.MemoryType
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.time.Duration
import java.util.Locale
import kotlin.math.ceil

private const val PERCENT_DIVISOR = 100.0
private const val LATE_FRAME_MULTIPLIER = 1.5
private const val NANOS_PER_SECOND = 1_000_000_000.0
private const val BYTES_PER_MB = 1024.0 * 1024.0

fun percentileNearestRank(
    values: List<Double>,
    percentile: Int,
): Double {
    if (values.isEmpty()) return 0.0
    val sorted = values.sorted()
    val rank = ceil(percentile / PERCENT_DIVISOR * sorted.size).toInt().coerceIn(1, sorted.size)
    return sorted[rank - 1]
}

fun countLateFrames(
    timestampsMs: List<Long>,
    expectedFrameIntervalMs: Double,
): Int {
    if (timestampsMs.size < 2) return 0
    val threshold = expectedFrameIntervalMs * LATE_FRAME_MULTIPLIER
    var late = 0
    for (i in 1 until timestampsMs.size) {
        if ((timestampsMs[i] - timestampsMs[i - 1]) > threshold) {
            late++
        }
    }
    return late
}

fun currentProcessCpuSeconds(): Double {
    val cpuDuration =
        ProcessHandle
            .current()
            .info()
            .totalCpuDuration()
            .orElse(Duration.ZERO)
    return cpuDuration.toNanos() / NANOS_PER_SECOND
}

fun currentPeakHeapMb(): Double {
    val peakBytes =
        ManagementFactory
            .getMemoryPoolMXBeans()
            .filter { it.type == MemoryType.HEAP }
            .sumOf { it.peakUsage.used.coerceAtLeast(0L) }
    return peakBytes / BYTES_PER_MB
}

fun spikeOsTag(osName: String = System.getProperty("os.name").orEmpty()): String {
    val lower = osName.lowercase(Locale.ROOT)
    return when {
        "win" in lower -> "windows"
        "mac" in lower -> "macos"
        else -> "linux"
    }
}

data class SpikeEnvironmentInfo(
    val os: String,
    val arch: String,
    val jdk: String,
    val vlcjVersion: String,
    val libvlcVersion: String,
    val libvlcDir: String,
    val loaderChoice: String,
)

data class SpikePlaybackStats(
    val clip: String,
    val approach: String,
    val expectedFrames: Int,
    val deliveredFrames: Int,
    val deliveredPct: Double,
    val firstFrameMs: Long,
    val copyMsP50: Double,
    val copyMsP95: Double,
    val lateFrames: Int,
    val barsOk: Boolean,
    val cpuSeconds: Double,
    val peakHeapMb: Double,
)

data class SpikeWindowedMetrics(
    val composeFramesMain: Int,
    val composeFramesMini: Int,
    val fullscreenToggleMsMax: Long,
    val framesAfterFullscreenOk: Boolean,
    val miniOpenMs: Long,
    val robotKeys: Boolean,
    val keysHandled: Map<String, Int>,
    val composeBarsOk: Boolean,
    val alwaysOnTopFlag: Boolean,
    val sessionType: String,
)

data class SpikeResult(
    val env: SpikeEnvironmentInfo,
    val playback: SpikePlaybackStats,
    val windowed: SpikeWindowedMetrics? = null,
) {
    fun toJson(): String {
        val pairs =
            buildList {
                add("os" to env.os)
                add("arch" to env.arch)
                add("jdk" to env.jdk)
                add("vlcjVersion" to env.vlcjVersion)
                add("libvlcVersion" to env.libvlcVersion)
                add("libvlcDir" to env.libvlcDir)
                add("loaderChoice" to env.loaderChoice)
                add("clip" to playback.clip)
                add("approach" to playback.approach)
                add("expectedFrames" to playback.expectedFrames)
                add("deliveredFrames" to playback.deliveredFrames)
                add("deliveredPct" to playback.deliveredPct)
                add("firstFrameMs" to playback.firstFrameMs)
                add("copyMsP50" to playback.copyMsP50)
                add("copyMsP95" to playback.copyMsP95)
                add("lateFrames" to playback.lateFrames)
                add("barsOk" to playback.barsOk)
                add("cpuSeconds" to playback.cpuSeconds)
                add("peakHeapMb" to playback.peakHeapMb)
                windowed?.let { w ->
                    add("composeFramesMain" to w.composeFramesMain)
                    add("composeFramesMini" to w.composeFramesMini)
                    add("fullscreenToggleMsMax" to w.fullscreenToggleMsMax)
                    add("framesAfterFullscreenOk" to w.framesAfterFullscreenOk)
                    add("miniOpenMs" to w.miniOpenMs)
                    add("robotKeys" to w.robotKeys)
                    add("keysHandled" to w.keysHandled)
                    add("composeBarsOk" to w.composeBarsOk)
                    add("alwaysOnTopFlag" to w.alwaysOnTopFlag)
                    add("sessionType" to w.sessionType)
                }
            }
        return pairs.joinToString(prefix = "{", postfix = "}", separator = ",") { (k, v) ->
            "\"${escapeJson(k)}\":${formatJsonValue(v)}"
        }
    }
}

private fun formatJsonValue(value: Any?): String =
    when (value) {
        null -> {
            "null"
        }

        is String -> {
            "\"${escapeJson(value)}\""
        }

        is Double -> {
            String.format(Locale.US, "%.3f", value)
        }

        is Number, is Boolean -> {
            value.toString()
        }

        is Map<*, *> -> {
            value.entries.joinToString(prefix = "{", postfix = "}", separator = ",") { (k, v) ->
                "\"${escapeJson(k.toString())}\":${formatJsonValue(v)}"
            }
        }

        else -> {
            "\"${escapeJson(value.toString())}\""
        }
    }

private fun escapeJson(value: String): String =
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

fun writeSpikeResult(
    mode: String,
    json: String,
): Path {
    val dir = Paths.get("build", "spike")
    Files.createDirectories(dir)
    val path = dir.resolve("pcs1-${spikeOsTag()}-$mode.json")
    Files.writeString(path, json + System.lineSeparator())
    return path
}
