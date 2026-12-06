package com.drift.stream.platform

import java.awt.Desktop
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException

interface UrlOpener {
    fun open(url: String): Boolean
}

internal enum class UrlOpenMethod {
    DESKTOP_BROWSE,
    XDG_OPEN,
    UNSUPPORTED,
}

internal fun isHttpOrHttpsUrl(url: String): Boolean {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return false
    return try {
        val uri = URI(trimmed)
        val scheme = uri.scheme?.lowercase()
        (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
    } catch (_: URISyntaxException) {
        false
    }
}

internal fun chooseUrlOpenMethod(
    desktopBrowseSupported: Boolean,
    osName: String = System.getProperty("os.name").orEmpty(),
): UrlOpenMethod =
    when {
        desktopBrowseSupported -> UrlOpenMethod.DESKTOP_BROWSE
        osName.contains("linux", ignoreCase = true) -> UrlOpenMethod.XDG_OPEN
        else -> UrlOpenMethod.UNSUPPORTED
    }

class JdkUrlOpener internal constructor(
    private val desktopBrowseSupported: () -> Boolean,
    private val browseWithDesktop: (URI) -> Boolean,
    private val startXdgOpen: (String) -> Boolean,
    private val osNameProvider: () -> String,
) : UrlOpener {
    constructor() : this(
        desktopBrowseSupported = ::defaultDesktopBrowseSupported,
        browseWithDesktop = ::defaultBrowseWithDesktop,
        startXdgOpen = ::defaultStartXdgOpen,
        osNameProvider = { System.getProperty("os.name").orEmpty() },
    )

    override fun open(url: String): Boolean {
        if (!isHttpOrHttpsUrl(url)) return false
        val trimmed = url.trim()
        return when (chooseUrlOpenMethod(desktopBrowseSupported(), osNameProvider())) {
            UrlOpenMethod.DESKTOP_BROWSE -> {
                try {
                    browseWithDesktop(URI(trimmed))
                } catch (_: URISyntaxException) {
                    false
                }
            }

            UrlOpenMethod.XDG_OPEN -> {
                startXdgOpen(trimmed)
            }

            UrlOpenMethod.UNSUPPORTED -> {
                false
            }
        }
    }
}

private fun defaultDesktopBrowseSupported(): Boolean =
    try {
        Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)
    } catch (_: UnsupportedOperationException) {
        false
    }

private fun defaultBrowseWithDesktop(uri: URI): Boolean =
    try {
        Desktop.getDesktop().browse(uri)
        true
    } catch (_: IOException) {
        false
    } catch (_: UnsupportedOperationException) {
        false
    } catch (_: SecurityException) {
        false
    }

private fun defaultStartXdgOpen(url: String): Boolean =
    try {
        ProcessBuilder("xdg-open", url).start()
        true
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    }
