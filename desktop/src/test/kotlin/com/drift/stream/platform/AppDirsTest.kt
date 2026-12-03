package com.drift.stream.platform

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class AppDirsTest {
    @Test
    fun AD1_linux_usesXdgDataHome_whenSetAndAbsolute() {
        val resolved =
            resolveDataDir(
                os = OsFamily.LINUX,
                env = mapOf("XDG_DATA_HOME" to "/custom/xdg-data"),
                userHome = "/home/alice",
                override = null,
            )
        assertEquals(Path.of("/custom/xdg-data", "drift-stream"), resolved)
    }

    @Test
    fun AD2_linux_fallsBackToHomeLocalShare() {
        val missingEnv =
            resolveDataDir(
                os = OsFamily.LINUX,
                env = emptyMap(),
                userHome = "/home/alice",
                override = null,
            )
        assertEquals(Path.of("/home/alice", ".local", "share", "drift-stream"), missingEnv)

        val relativeXdg =
            resolveDataDir(
                os = OsFamily.LINUX,
                env = mapOf("XDG_DATA_HOME" to "relative/path"),
                userHome = "/home/alice",
                override = null,
            )
        assertEquals(Path.of("/home/alice", ".local", "share", "drift-stream"), relativeXdg)
    }

    @Test
    fun AD3_windows_usesAppData_orRoamingFallback() {
        val withAppData =
            resolveDataDir(
                os = OsFamily.WINDOWS,
                env = mapOf("APPDATA" to "C:\\Users\\Alice\\AppData\\Roaming"),
                userHome = "C:\\Users\\Alice",
                override = null,
            )
        assertEquals(Path.of("C:\\Users\\Alice\\AppData\\Roaming", "DriftStream"), withAppData)

        val fallback =
            resolveDataDir(
                os = OsFamily.WINDOWS,
                env = emptyMap(),
                userHome = "C:\\Users\\Alice",
                override = null,
            )
        assertEquals(Path.of("C:\\Users\\Alice", "AppData", "Roaming", "DriftStream"), fallback)
    }

    @Test
    fun AD4_overrideProperty_winsOverEverything() {
        val linuxOverride =
            resolveDataDir(
                os = OsFamily.LINUX,
                env = mapOf("XDG_DATA_HOME" to "/custom/xdg-data"),
                userHome = "/home/alice",
                override = "/tmp/drift-override",
            )
        assertEquals(Path.of("/tmp/drift-override"), linuxOverride)

        val windowsOverride =
            resolveDataDir(
                os = OsFamily.WINDOWS,
                env = mapOf("APPDATA" to "C:\\Users\\Alice\\AppData\\Roaming"),
                userHome = "C:\\Users\\Alice",
                override = "D:\\DriftTest",
            )
        assertEquals(Path.of("D:\\DriftTest"), windowsOverride)
    }
}
