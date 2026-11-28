package com.drift.stream.spike

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MapsCheckTest {
    @Test
    fun MC1_pluginOrigins_countsBundleAndSystemPlugins() {
        val bundleDir = "/opt/drift-stream/lib/app/resources/vlc"
        val mapsText =
            """
            7f1000001000-7f1000020000 r-xp 00000000 08:01 101 $bundleDir/libvlc.so.5
            7f1000020000-7f1000030000 r-xp 00000000 08:01 102 $bundleDir/plugins/codec/libavcodec_plugin.so
            7f1000030000-7f1000040000 rw-p 00010000 08:01 102 $bundleDir/plugins/codec/libavcodec_plugin.so
            7f1000040000-7f1000050000 r-xp 00000000 08:01 103 $bundleDir/plugins/access/libhttp_plugin.so
            7f1000050000-7f1000060000 r-xp 00000000 08:01 104 /usr/lib/vlc/plugins/demux/libmp4_plugin.so
            """.trimIndent()

        val origins = pluginOrigins(mapsText = mapsText, bundleDir = bundleDir)

        assertEquals(2, origins.bundlePlugins)
        assertEquals(1, origins.systemPlugins)
        assertFalse(origins.ok)
    }

    @Test
    fun MC2_noBundlePlugins_isNotOk() {
        val bundleDir = "/opt/drift-stream/lib/app/resources/vlc"
        val mapsText =
            """
            7f1000001000-7f1000020000 r-xp 00000000 08:01 101 /usr/lib/libvlc.so.5
            7f1000050000-7f1000060000 r-xp 00000000 08:01 104 /usr/lib/vlc/plugins/demux/libmp4_plugin.so
            """.trimIndent()

        val origins = pluginOrigins(mapsText = mapsText, bundleDir = bundleDir)

        assertEquals(0, origins.bundlePlugins)
        assertEquals(1, origins.systemPlugins)
        assertFalse(origins.ok)

        val onlyBundleLine =
            "7f1000020000-7f1000030000 r-xp 00000000 08:01 102 " +
                "$bundleDir/plugins/video_output/libvmem_plugin.so"
        val onlyBundle = pluginOrigins(mapsText = onlyBundleLine, bundleDir = bundleDir)
        assertTrue(onlyBundle.ok)
    }
}
