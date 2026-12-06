package com.drift.stream.platform

import org.junit.Test
import java.awt.HeadlessException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlatformHelpersTest {
    @Test
    fun urlOpener_allowsOnlyHttpAndHttpsUrls() {
        var opened = false
        val opener =
            JdkUrlOpener(
                desktopBrowseSupported = { true },
                browseWithDesktop = {
                    opened = true
                    true
                },
                startXdgOpen = {
                    opened = true
                    true
                },
                osNameProvider = { "Linux" },
            )

        assertFalse(opener.open(""))
        assertFalse(opener.open("file:///etc/passwd"))
        assertFalse(opener.open("javascript:alert(1)"))
        assertFalse(opener.open("stremio://v3-cinemeta.strem.io/manifest.json"))
        assertFalse(opener.open("http://"))
        assertFalse(opened)

        assertTrue(opener.open("http://localhost:8080/configure"))
        assertTrue(opener.open("https://example.com/configure"))
        assertTrue(opened)
    }

    @Test
    fun chooseUrlOpenMethod_usesXdgOpenFallbackWhenDesktopUnsupportedOnLinux() {
        assertEquals(
            UrlOpenMethod.DESKTOP_BROWSE,
            chooseUrlOpenMethod(desktopBrowseSupported = true, osName = "Linux"),
        )
        assertEquals(
            UrlOpenMethod.XDG_OPEN,
            chooseUrlOpenMethod(desktopBrowseSupported = false, osName = "Linux"),
        )
        assertEquals(
            UrlOpenMethod.UNSUPPORTED,
            chooseUrlOpenMethod(desktopBrowseSupported = false, osName = "Windows 11"),
        )

        var xdgCalledWith: String? = null
        val opener =
            JdkUrlOpener(
                desktopBrowseSupported = { false },
                browseWithDesktop = { error("Desktop browse must not be called") },
                startXdgOpen = { url ->
                    xdgCalledWith = url
                    true
                },
                osNameProvider = { "Linux" },
            )
        assertTrue(opener.open("  https://addon.example/configure  "))
        assertEquals("https://addon.example/configure", xdgCalledWith)
    }

    @Test
    fun clipboardWriter_returnsFalseInHeadlessEnvironmentWithoutThrowing() {
        val headlessWriter =
            JdkClipboardWriter(
                isHeadless = { true },
                toolkitProvider = { error("Toolkit must not be queried when headless") },
            )
        assertFalse(headlessWriter.copy("https://v3-cinemeta.strem.io/manifest.json"))

        val exceptionWriter =
            JdkClipboardWriter(
                isHeadless = { false },
                toolkitProvider = { throw HeadlessException("No display") },
            )
        assertFalse(exceptionWriter.copy("https://v3-cinemeta.strem.io/manifest.json"))
    }
}
