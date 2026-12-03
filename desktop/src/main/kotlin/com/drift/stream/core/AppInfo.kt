package com.drift.stream.core

import java.io.InputStream
import java.util.Properties

/**
 * Application version metadata loaded from the bundled `app.properties` resource.
 */
class AppInfo(
    val versionName: String,
) {
    companion object {
        private const val RESOURCE_PATH = "/app.properties"
        private const val VERSION_KEY = "version"
        const val UNKNOWN_VERSION = "unknown"

        fun load(
            resourceLoader: (String) -> InputStream? = { path ->
                AppInfo::class.java.getResourceAsStream(path)
            },
        ): AppInfo {
            val version =
                resourceLoader(RESOURCE_PATH)
                    ?.use { stream ->
                        Properties().apply { load(stream) }.getProperty(VERSION_KEY)
                    }?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: UNKNOWN_VERSION
            return AppInfo(versionName = version)
        }
    }
}
