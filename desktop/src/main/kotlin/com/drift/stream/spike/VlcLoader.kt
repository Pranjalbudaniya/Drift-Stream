package com.drift.stream.spike

import uk.co.caprica.vlcj.binding.lib.LibC
import uk.co.caprica.vlcj.binding.support.runtime.RuntimeUtil
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.factory.discovery.strategy.NativeDiscoveryStrategy
import java.io.File

sealed interface VlcDirChoice {
    data class Explicit(
        val path: String,
    ) : VlcDirChoice

    data object Discover : VlcDirChoice

    data class Invalid(
        val path: String,
    ) : VlcDirChoice
}

fun resolveVlcDir(
    explicitDir: String?,
    exists: (String) -> Boolean,
): VlcDirChoice {
    val trimmed = explicitDir?.trim().orEmpty()
    if (trimmed.isEmpty()) {
        return VlcDirChoice.Discover
    }
    return if (exists(trimmed)) {
        VlcDirChoice.Explicit(trimmed)
    } else {
        VlcDirChoice.Invalid(trimmed)
    }
}

data class LoadedVlc(
    val factory: MediaPlayerFactory,
    val libvlcVersion: String,
    val libvlcDir: String,
    val loaderChoice: String,
)

private class ExplicitDirNativeDiscoveryStrategy(
    private val vlcDir: String,
) : NativeDiscoveryStrategy {
    override fun supported(): Boolean = true

    override fun discover(): String? {
        val dir = File(vlcDir)
        val files = dir.listFiles(File::isFile) ?: return null
        val libVlcRegex =
            if (RuntimeUtil.isWindows()) {
                Regex("""libvlc\.dll""", RegexOption.IGNORE_CASE)
            } else {
                Regex("""libvlc\.so(?:\.\d+)*""")
            }
        val found = files.any { file -> libVlcRegex.matches(file.name) }
        return if (found) dir.absolutePath else null
    }

    override fun onFound(path: String): Boolean = true

    override fun onSetPluginPath(path: String): Boolean {
        val pluginsDir = File(path, "plugins")
        if (!pluginsDir.isDirectory) return false
        val pluginsPath = pluginsDir.absolutePath
        return if (RuntimeUtil.isWindows()) {
            LibC.INSTANCE._putenv("VLC_PLUGIN_PATH=$pluginsPath") == 0
        } else {
            LibC.INSTANCE.setenv("VLC_PLUGIN_PATH", pluginsPath, 1) == 0
        }
    }
}

object VlcLoader {
    fun createFactory(
        explicitDir: String?,
        extraArgs: List<String> = emptyList(),
    ): LoadedVlc =
        when (val choice = resolveVlcDir(explicitDir) { File(it).isDirectory }) {
            is VlcDirChoice.Invalid -> {
                throw IllegalArgumentException("Explicit VLC directory does not exist: ${choice.path}")
            }

            is VlcDirChoice.Explicit -> {
                val discovery = NativeDiscovery(ExplicitDirNativeDiscoveryStrategy(choice.path))
                check(discovery.discover()) {
                    "Explicit VLC directory does not contain libvlc: ${choice.path}"
                }
                val factory = MediaPlayerFactory(discovery, extraArgs)
                LoadedVlc(
                    factory = factory,
                    libvlcVersion = factory.application().version(),
                    libvlcDir = discovery.discoveredPath() ?: choice.path,
                    loaderChoice = "explicit",
                )
            }

            VlcDirChoice.Discover -> {
                val discovery = NativeDiscovery()
                val factory = MediaPlayerFactory(discovery, extraArgs)
                LoadedVlc(
                    factory = factory,
                    libvlcVersion = factory.application().version(),
                    libvlcDir = discovery.discoveredPath() ?: "system-default",
                    loaderChoice = "discover",
                )
            }
        }

    fun vlcjLibraryVersion(): String =
        VlcLoader::class.java.classLoader
            .getResource("META-INF/maven/uk.co.caprica/vlcj/pom.properties")
            ?.openStream()
            ?.use { stream ->
                java.util
                    .Properties()
                    .apply { load(stream) }
                    .getProperty("version")
            }
            ?: "unknown"
}
