package com.drift.stream.platform

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale

const val DATA_DIR_OVERRIDE_PROPERTY = "drift.data.dir"
private const val ENV_XDG_DATA_HOME = "XDG_DATA_HOME"
private const val ENV_APPDATA = "APPDATA"
private const val LINUX_DIR_NAME = "drift-stream"
private const val WINDOWS_DIR_NAME = "DriftStream"

enum class OsFamily {
    LINUX,
    WINDOWS,
    OTHER,
}

fun detectOsFamily(osName: String = System.getProperty("os.name").orEmpty()): OsFamily {
    val lower = osName.lowercase(Locale.ROOT)
    return when {
        "win" in lower -> OsFamily.WINDOWS
        "linux" in lower || "nix" in lower -> OsFamily.LINUX
        else -> OsFamily.OTHER
    }
}

fun resolveDataDir(
    os: OsFamily,
    env: Map<String, String>,
    userHome: String,
    override: String?,
): Path {
    val explicitOverride = override?.trim()?.takeIf { it.isNotEmpty() }
    if (explicitOverride != null) {
        return Path.of(explicitOverride)
    }
    return when (os) {
        OsFamily.LINUX -> {
            val xdg = env[ENV_XDG_DATA_HOME]?.trim()?.takeIf { it.startsWith("/") }
            if (xdg != null) {
                Path.of(xdg, LINUX_DIR_NAME)
            } else {
                Path.of(userHome, ".local", "share", LINUX_DIR_NAME)
            }
        }

        OsFamily.WINDOWS -> {
            val appData = env[ENV_APPDATA]?.trim()?.takeIf { it.isNotEmpty() }
            if (appData != null) {
                Path.of(appData, WINDOWS_DIR_NAME)
            } else {
                Path.of(userHome, "AppData", "Roaming", WINDOWS_DIR_NAME)
            }
        }

        OsFamily.OTHER -> {
            throw UnsupportedOperationException(
                "Unsupported operating system for Drift Stream user data directory: $os",
            )
        }
    }
}

fun ensureDataDir(): Path {
    val target =
        resolveDataDir(
            os = detectOsFamily(),
            env = System.getenv(),
            userHome = System.getProperty("user.home").orEmpty(),
            override = System.getProperty(DATA_DIR_OVERRIDE_PROPERTY),
        )
    try {
        Files.createDirectories(target)
    } catch (error: IOException) {
        throw IllegalStateException("Cannot create user data directory: $target", error)
    }
    check(Files.isDirectory(target) && Files.isWritable(target)) {
        "User data path is not a writable directory: $target"
    }
    return target
}
