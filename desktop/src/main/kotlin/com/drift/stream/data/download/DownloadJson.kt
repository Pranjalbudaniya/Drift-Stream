package com.drift.stream.data.download

import kotlinx.serialization.json.Json

private val downloadJson = Json

internal object DownloadJson {
    fun serializeMap(map: Map<String, String>): String = downloadJson.encodeToString(map)

    fun parseMap(json: String): Map<String, String> =
        runCatching { downloadJson.decodeFromString<Map<String, String>>(json) }.getOrDefault(emptyMap())

    fun serializeList(list: List<String>): String = downloadJson.encodeToString(list)

    fun parseList(json: String): List<String> =
        runCatching { downloadJson.decodeFromString<List<String>>(json) }.getOrDefault(emptyList())
}
