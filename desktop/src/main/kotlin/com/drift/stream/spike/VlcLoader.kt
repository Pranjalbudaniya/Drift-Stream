package com.drift.stream.spike

import com.sun.jna.NativeLibrary
import com.sun.jna.StringArray
import uk.co.caprica.vlcj.binding.lib.LibC
import uk.co.caprica.vlcj.binding.lib.LibVlc
import uk.co.caprica.vlcj.binding.support.runtime.RuntimeUtil
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.factory.discovery.strategy.NativeDiscoveryStrategy
import java.io.File

const val COMPOSE_RESOURCES_DIR_PROPERTY = "compose.application.resources.dir"
private const val BUNDLED_VLC_SUBDIR = "vlc"

sealed interface VlcDirChoice {
    data class Explicit(
        val path: String,
    ) : VlcDirChoice

    data class Bundled(
        val path: String,
    ) : VlcDirChoice

    data object Discover : VlcDirChoice

    data class Invalid(
        val path: String,
    ) : VlcDirChoice
}

fun resolveVlcDir(
    explicitDir: String?,
    resourcesDir: String?,
    exists: (String) -> Boolean,
): VlcDirChoice {
    val trimmedExplicit = explicitDir?.trim().orEmpty()
    val trimmedResources = resourcesDir?.trim().orEmpty()
    val bundledPath =
        if (trimmedResources.isNotEmpty()) {
            File(trimmedResources, BUNDLED_VLC_SUBDIR).path
        } else {
            null
        }
    return when {
        trimmedExplicit.isNotEmpty() -> {
            if (exists(trimmedExplicit)) {
                VlcDirChoice.Explicit(trimmedExplicit)
            } else {
                VlcDirChoice.Invalid(trimmedExplicit)
            }
        }

        bundledPath != null && exists(bundledPath) -> {
            VlcDirChoice.Bundled(bundledPath)
        }

        else -> {
            VlcDirChoice.Discover
        }
    }
}

data class LoadedVlc(
    val factory: MediaPlayerFactory,
    val libvlcVersion: String,
    val libvlcDir: String,
    val loaderChoice: String,
    val bundleDir: String? = null,
    val resourcesDir: String? = null,
)

private data class DirectoryLoadRequest(
    val dirPath: String,
    val loaderChoice: String,
    val bundleDir: String?,
    val resourcesDir: String?,
    val extraArgs: List<String>,
    val setPluginPathEnv: Boolean,
)

private class ExplicitDirNativeDiscoveryStrategy(
    private val vlcDir: String,
    private val setPluginPathEnv: Boolean,
) : NativeDiscoveryStrategy {
    override fun supported(): Boolean = true

    override fun discover(): String? {
        val dir = File(vlcDir)
        val entries = dir.listFiles() ?: return null
        val libVlcRegex =
            if (RuntimeUtil.isWindows()) {
                Regex("""libvlc\.dll""", RegexOption.IGNORE_CASE)
            } else {
                Regex("""libvlc\.so(?:\.\d+)*""")
            }
        val found = entries.any { entry -> entry.isFile && libVlcRegex.matches(entry.name) }
        return if (found) dir.absolutePath else null
    }

    override fun onFound(path: String): Boolean = true

    override fun onSetPluginPath(path: String): Boolean {
        val pluginsDir = File(path, "plugins")
        return when {
            !setPluginPathEnv -> {
                true
            }

            !pluginsDir.isDirectory -> {
                false
            }

            RuntimeUtil.isWindows() -> {
                LibC.INSTANCE._putenv("VLC_PLUGIN_PATH=${pluginsDir.absolutePath}") == 0
            }

            else -> {
                LibC.INSTANCE.setenv("VLC_PLUGIN_PATH", pluginsDir.absolutePath, 1) == 0
            }
        }
    }
}

object VlcLoader {
    fun createFactory(
        explicitDir: String?,
        extraArgs: List<String> = emptyList(),
        resourcesDir: String? = System.getProperty(COMPOSE_RESOURCES_DIR_PROPERTY),
        setPluginPathEnv: Boolean = true,
    ): LoadedVlc {
        val normalizedResourcesDir = resourcesDir?.trim()?.takeIf { it.isNotEmpty() }
        return when (val choice = resolveVlcDir(explicitDir, normalizedResourcesDir) { File(it).isDirectory }) {
            is VlcDirChoice.Invalid -> {
                throw IllegalArgumentException("Explicit VLC directory does not exist: ${choice.path}")
            }

            is VlcDirChoice.Explicit -> {
                loadFromDirectory(
                    DirectoryLoadRequest(
                        dirPath = choice.path,
                        loaderChoice = "explicit",
                        bundleDir = null,
                        resourcesDir = normalizedResourcesDir,
                        extraArgs = extraArgs,
                        setPluginPathEnv = setPluginPathEnv,
                    ),
                )
            }

            is VlcDirChoice.Bundled -> {
                loadFromDirectory(
                    DirectoryLoadRequest(
                        dirPath = choice.path,
                        loaderChoice = "bundled",
                        bundleDir = File(choice.path).absolutePath,
                        resourcesDir = normalizedResourcesDir,
                        extraArgs = extraArgs,
                        setPluginPathEnv = setPluginPathEnv,
                    ),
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
                    bundleDir = null,
                    resourcesDir = normalizedResourcesDir,
                )
            }
        }
    }

    private fun loadFromDirectory(request: DirectoryLoadRequest): LoadedVlc {
        val strategy =
            ExplicitDirNativeDiscoveryStrategy(
                vlcDir = request.dirPath,
                setPluginPathEnv = request.setPluginPathEnv,
            )
        val (factory, discoveredDir) =
            if (!request.setPluginPathEnv) {
                val foundPath =
                    checkNotNull(strategy.discover()) {
                        "VLC directory (${request.loaderChoice}) failed: ${request.dirPath}"
                    }
                NativeLibrary.addSearchPath(RuntimeUtil.getLibVlcLibraryName(), foundPath)
                val argsArray = request.extraArgs.toTypedArray()
                val probe =
                    checkNotNull(LibVlc.libvlc_new(argsArray.size, StringArray(argsArray))) {
                        "libvlc_new returned null without VLC_PLUGIN_PATH (args=${request.extraArgs})"
                    }
                LibVlc.libvlc_release(probe)
                val nullDiscovery: NativeDiscovery? = null
                MediaPlayerFactory(nullDiscovery, request.extraArgs) to foundPath
            } else {
                val discovery = NativeDiscovery(strategy)
                check(discovery.discover()) {
                    "VLC directory (${request.loaderChoice}) failed to load libvlc: ${request.dirPath}"
                }
                MediaPlayerFactory(discovery, request.extraArgs) to
                    (discovery.discoveredPath() ?: request.dirPath)
            }
        return LoadedVlc(
            factory = factory,
            libvlcVersion = factory.application().version(),
            libvlcDir = discoveredDir,
            loaderChoice = request.loaderChoice,
            bundleDir = request.bundleDir,
            resourcesDir = request.resourcesDir,
        )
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
