package com.drift.stream.spike

import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals

class VlcLoaderTest {
    @Test
    fun VL1_explicitDir_missing_isInvalid_neverDiscover() {
        val tempDir = Files.createTempDirectory("vlc-loader-test")
        try {
            val bundledResourcesDir = tempDir.resolve("res").toFile()
            File(bundledResourcesDir, "vlc").mkdirs()

            val existing =
                resolveVlcDir(tempDir.toString(), bundledResourcesDir.path) {
                    Files.isDirectory(Path.of(it))
                }
            assertEquals(VlcDirChoice.Explicit(tempDir.toString()), existing)

            val missingPath = tempDir.resolve("does-not-exist").toString()
            val missing =
                resolveVlcDir(missingPath, bundledResourcesDir.path) {
                    Files.isDirectory(Path.of(it))
                }
            assertEquals(VlcDirChoice.Invalid(missingPath), missing)

            val discover = resolveVlcDir(null, null) { true }
            assertEquals(VlcDirChoice.Discover, discover)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun VL2_bundledDir_usedWhenNoExplicit() {
        val resourcesDir = "/app/resources"
        val expectedBundled = File(resourcesDir, "vlc").path

        val choice =
            resolveVlcDir(null, resourcesDir) { path ->
                path == expectedBundled
            }

        assertEquals(VlcDirChoice.Bundled(expectedBundled), choice)
    }

    @Test
    fun VL3_explicitDir_beatsBundled() {
        val explicitDir = "/opt/vlc-custom"
        val resourcesDir = "/app/resources"

        val choice =
            resolveVlcDir(explicitDir, resourcesDir) { true }

        assertEquals(VlcDirChoice.Explicit(explicitDir), choice)
    }

    @Test
    fun VL4_bundledMissing_fallsBackToDiscover() {
        val resourcesDir = "/app/resources"

        val choice =
            resolveVlcDir("  ", resourcesDir) { false }

        assertEquals(VlcDirChoice.Discover, choice)
    }
}
