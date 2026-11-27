package com.drift.stream.core

import org.junit.Test
import kotlin.test.assertEquals

class AppInfoTest {
    @Test
    fun AI1_version_isReadFromTheAppPropertiesResource() {
        val info = AppInfo.load()
        assertEquals("0.1.0", info.versionName)
    }

    @Test
    fun AI2_missingResource_fallsBackToUnknown() {
        val missingResourceInfo = AppInfo.load { null }
        assertEquals(AppInfo.UNKNOWN_VERSION, missingResourceInfo.versionName)

        val missingKeyInfo = AppInfo.load { "other=value\n".byteInputStream() }
        assertEquals(AppInfo.UNKNOWN_VERSION, missingKeyInfo.versionName)
    }
}
