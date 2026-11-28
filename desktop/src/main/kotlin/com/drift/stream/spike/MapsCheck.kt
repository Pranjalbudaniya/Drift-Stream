package com.drift.stream.spike

import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.Kernel32Util
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale

private const val MAPS_MIN_COLUMNS = 6
private const val PROC_SELF_MAPS_PATH = "/proc/self/maps"
private val LINUX_LIBVLC_REGEX = Regex(""".*/libvlc\.so(?:\.\d+)*$""")
private val LINUX_SO_REGEX = Regex(""".*\.so(?:\.\d+)*$""")

data class PluginOrigins(
    val bundlePlugins: Int,
    val systemPlugins: Int,
) {
    val ok: Boolean
        get() = bundlePlugins > 0 && systemPlugins == 0
}

fun pluginOrigins(
    mapsText: String,
    bundleDir: String,
): PluginOrigins {
    val normalizedBundlePlugins = normalizePosixPrefix(bundleDir) + "/plugins/"
    val uniquePluginPaths =
        mapsText
            .lineSequence()
            .mapNotNull(::extractMapsPath)
            .filter { path -> isPluginSharedObjectPath(path) }
            .distinct()

    var bundleCount = 0
    var systemCount = 0
    for (path in uniquePluginPaths) {
        if (path.startsWith(normalizedBundlePlugins)) {
            bundleCount++
        } else {
            systemCount++
        }
    }
    return PluginOrigins(bundlePlugins = bundleCount, systemPlugins = systemCount)
}

fun findLoadedLibvlcDir(mapsText: String): String? =
    mapsText
        .lineSequence()
        .mapNotNull(::extractMapsPath)
        .firstOrNull { path -> LINUX_LIBVLC_REGEX.matches(path) }
        ?.let { path -> File(path).parent }

fun windowsModulePluginOrigins(
    modulePaths: List<String>,
    bundleDir: String,
): PluginOrigins {
    val normalizedBundle = normalizeWindowsPrefix(bundleDir) + "\\plugins\\"
    val pluginDlls =
        modulePaths
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { path ->
                val lower = path.lowercase(Locale.ROOT)
                "\\plugins\\" in lower && lower.endsWith("_plugin.dll")
            }.distinctBy { it.lowercase(Locale.ROOT) }

    var bundleCount = 0
    var systemCount = 0
    for (path in pluginDlls) {
        if (normalizeWindowsPrefix(path).startsWith(normalizedBundle)) {
            bundleCount++
        } else {
            systemCount++
        }
    }
    return PluginOrigins(bundlePlugins = bundleCount, systemPlugins = systemCount)
}

fun findWindowsLoadedLibvlcDir(modulePaths: List<String>): String? =
    modulePaths
        .firstOrNull { path ->
            val name = File(path).name.lowercase(Locale.ROOT)
            name == "libvlc.dll"
        }?.let { path -> File(path).parent }

fun readProcSelfMaps(): String = Files.readString(Path.of(PROC_SELF_MAPS_PATH))

fun currentWindowsLoadedModulePaths(): List<String> =
    Kernel32Util
        .getModules(Kernel32.INSTANCE.GetCurrentProcessId())
        .map { entry -> entry.szExePath().trimEnd('\u0000') }

private fun extractMapsPath(line: String): String? {
    val parts = line.trim().split(Regex("\\s+"), limit = MAPS_MIN_COLUMNS)
    if (parts.size < MAPS_MIN_COLUMNS) {
        return null
    }
    val rawPath = parts[MAPS_MIN_COLUMNS - 1].removeSuffix(" (deleted)").trim()
    return rawPath.takeIf { it.startsWith("/") }
}

private fun isPluginSharedObjectPath(path: String): Boolean = "/plugins/" in path && LINUX_SO_REGEX.matches(path)

private fun normalizePosixPrefix(path: String): String = path.replace('\\', '/').trimEnd('/')

private fun normalizeWindowsPrefix(path: String): String = path.replace('/', '\\').trimEnd('\\').lowercase(Locale.ROOT)
