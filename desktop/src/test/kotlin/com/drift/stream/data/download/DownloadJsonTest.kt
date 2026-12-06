package com.drift.stream.data.download

import org.junit.Test
import kotlin.test.assertEquals

class DownloadJsonTest {
    @Test
    fun mapRoundTrip_preservesKeysAndValues() {
        val original =
            mapOf(
                "Authorization" to "Bearer token-123",
                "Referer" to "https://example.com/watch?id=1&lang=en",
            )
        val encoded = DownloadJson.serializeMap(original)
        assertEquals(original, DownloadJson.parseMap(encoded))
        assertEquals(emptyMap(), DownloadJson.parseMap(DownloadJson.serializeMap(emptyMap())))
    }

    @Test
    fun listRoundTrip_preservesOrderAndEntries() {
        val original =
            listOf(
                "udp://tracker.example:6969/announce?a=1&b=2",
                "http://backup.test/ann",
                "wss://tracker.ws/announce",
            )
        val encoded = DownloadJson.serializeList(original)
        assertEquals(original, DownloadJson.parseList(encoded))
        assertEquals(emptyList(), DownloadJson.parseList(DownloadJson.serializeList(emptyList())))
    }

    @Test
    fun roundTrip_preservesQuotesBackslashesControlCharsAndEmoji() {
        val complexMap =
            mapOf(
                "quote\"key" to "val\\with\\backslashes",
                "controls" to "line1\nline2\r\ttab\b\u000C\u0001\u001F",
                "unicode" to "Drift 🎬 Stream — café",
            )
        val complexList =
            listOf(
                "item \"1\" \\ path",
                "line\nbreak\u0007bell",
                "🍿🎬✨",
            )

        assertEquals(complexMap, DownloadJson.parseMap(DownloadJson.serializeMap(complexMap)))
        assertEquals(complexList, DownloadJson.parseList(DownloadJson.serializeList(complexList)))
    }

    @Test
    fun parse_acceptsAndroidFormattedJsonWithWhitespaceEscapesAndUnicode() {
        val androidHeaders =
            """
            {
              "X-Url" : "https:\/\/cdn.example\/file\u0026x=1",
              "X-Title" : "\uD83C\uDFAC Movie"
            }
            """.trimIndent()
        val androidTrackers =
            """
            [
              "udp:\/\/tracker.one:80\/announce",
              "http:\/\/tracker.two\/ann?p=\u0031"
            ]
            """.trimIndent()

        assertEquals(
            mapOf(
                "X-Url" to "https://cdn.example/file&x=1",
                "X-Title" to "🎬 Movie",
            ),
            DownloadJson.parseMap(androidHeaders),
        )
        assertEquals(
            listOf(
                "udp://tracker.one:80/announce",
                "http://tracker.two/ann?p=1",
            ),
            DownloadJson.parseList(androidTrackers),
        )
    }

    @Test
    fun parse_malformedOrWrongShapeJson_returnsEmptyFallback() {
        assertEquals(emptyMap(), DownloadJson.parseMap("{ not json"))
        assertEquals(emptyMap(), DownloadJson.parseMap("""["not", "a", "map"]"""))
        assertEquals(emptyList(), DownloadJson.parseList("[ unclosed"))
        assertEquals(emptyList(), DownloadJson.parseList("""{"not":"a list"}"""))
    }
}
