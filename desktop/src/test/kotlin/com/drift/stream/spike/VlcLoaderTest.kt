package com.drift.stream.spike

import org.junit.Test
import java.nio.file.Files
import kotlin.test.assertEquals

class VlcLoaderTest {
    @Test
    fun VL1_explicitDir_missing_isInvalid_neverDiscover() {
        val tempDir = Files.createTempDirectory("vlc-loader-test")
        try {
            val existing =
                resolveVlcDir(tempDir.toString()) {
                    Files.isDirectory(
                        java.nio.file.Path
                            .of(it),
                    )
                }
            assertEquals(VlcDirChoice.Explicit(tempDir.toString()), existing)

            val missingPath = tempDir.resolve("does-not-exist").toString()
            val missing =
                resolveVlcDir(missingPath) {
                    Files.isDirectory(
                        java.nio.file.Path
                            .of(it),
                    )
                }
            assertEquals(VlcDirChoice.Invalid(missingPath), missing)

            val discover = resolveVlcDir(null) { true }
            assertEquals(VlcDirChoice.Discover, discover)
        } finally {
            Files.deleteIfExists(tempDir)
        }
    }
}
