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
    val bundleDir: String? = null,
    val resourcesDir: String? = null,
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

data class SpikeSelfTestMetrics(
    val factoryInitMs: Long,
    val httpOk: Boolean,
    val httpSeekOk: Boolean,
    val httpFirstFrameMs: Long,
    val postSeekTimeMs: Long,
    val bundlePlugins: Int,
    val systemPlugins: Int,
    val pluginsFromBundleOk: Boolean,
    val pluginCheckMethod: String,
    val error: String? = null,
)

data class SpikeResult(
    val env: SpikeEnvironmentInfo,
    val playback: SpikePlaybackStats,
    val windowed: SpikeWindowedMetrics? = null,
    val selfTest: SpikeSelfTestMetrics? = null,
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
                add("bundleDir" to env.bundleDir)
                add("resourcesDir" to env.resourcesDir)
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
                appendWindowedPairs(this, windowed)
                appendSelfTestPairs(this, selfTest)
            }
        return pairs.joinToString(prefix = "{", postfix = "}", separator = ",") { (k, v) ->
            "\"${escapeJson(k)}\":${formatJsonValue(v)}"
        }
    }
}

private fun appendWindowedPairs(
    pairs: MutableList<Pair<String, Any?>>,
    windowed: SpikeWindowedMetrics?,
) {
    windowed?.let { w ->
        pairs.add("composeFramesMain" to w.composeFramesMain)
        pairs.add("composeFramesMini" to w.composeFramesMini)
        pairs.add("fullscreenToggleMsMax" to w.fullscreenToggleMsMax)
        pairs.add("framesAfterFullscreenOk" to w.framesAfterFullscreenOk)
        pairs.add("miniOpenMs" to w.miniOpenMs)
        pairs.add("robotKeys" to w.robotKeys)
        pairs.add("keysHandled" to w.keysHandled)
        pairs.add("composeBarsOk" to w.composeBarsOk)
        pairs.add("alwaysOnTopFlag" to w.alwaysOnTopFlag)
        pairs.add("sessionType" to w.sessionType)
    }
}

private fun appendSelfTestPairs(
    pairs: MutableList<Pair<String, Any?>>,
    selfTest: SpikeSelfTestMetrics?,
) {
    selfTest?.let { st ->
        pairs.add("factoryInitMs" to st.factoryInitMs)
        pairs.add("httpOk" to st.httpOk)
        pairs.add("httpSeekOk" to st.httpSeekOk)
        pairs.add("httpFirstFrameMs" to st.httpFirstFrameMs)
        pairs.add("postSeekTimeMs" to st.postSeekTimeMs)
        pairs.add("bundlePlugins" to st.bundlePlugins)
        pairs.add("systemPlugins" to st.systemPlugins)
        pairs.add("pluginsFromBundleOk" to st.pluginsFromBundleOk)
        pairs.add("pluginCheckMethod" to st.pluginCheckMethod)
        st.error?.let { err -> pairs.add("error" to err) }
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
