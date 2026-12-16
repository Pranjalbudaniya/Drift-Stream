package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.ParsedStream
import com.drift.stream.domain.model.Stream
import com.drift.stream.domain.model.StreamKind
import com.drift.stream.domain.model.StreamSource

data class MatchTarget(
    val season: Int? = null,
    val episode: Int? = null,
    val year: Int? = null,
)

object StreamParsing {
    const val RES_2160 = 2160
    const val RES_1080 = 1080
    const val RES_720 = 720
    const val RES_480 = 480

    private val SEEDERS_REGEX = Regex("""(?:👤\s*|seed(?:er)?s?\s*[:=]?\s*)(\d+)""", RegexOption.IGNORE_CASE)

    fun parse(
        stream: Stream,
        addonName: String,
        addonKey: String = "",
        target: MatchTarget? = null,
    ): ParsedStream? {
        val (kind, key) = resolveKindAndKey(stream.source) ?: return null
        val text = buildText(stream)
        val displayName = resolveDisplayName(stream)
        val fileName = resolveFileName(stream)
        val needsHeaders = (stream.source as? StreamSource.Url)?.requestHeaders?.isNotEmpty() == true
        val match = StreamMatching.matchOf(fileName, target?.season, target?.episode, target?.year)

        return ParsedStream(
            key = key,
            stream = stream,
            addonNames = listOf(addonName),
            addonKeys = if (addonKey.isNotBlank()) listOf(addonKey) else emptyList(),
            resolution = parseResolution(text),
            hdr = parseHdr(text),
            codec = parseCodec(text),
            sizeBytes = parseSize(stream, text),
            seeders = parseSeeders(text),
            kind = kind,
            needsHeaders = needsHeaders,
            displayName = displayName,
            fileName = fileName,
            sourceSite = parseSourceSite(text),
            languages = parseLanguages(text),
            audio = parseAudio(text),
            channels = parseChannels(text),
            releaseType = parseReleaseType(text),
            debrid = parseDebridMark(stream.name),
            isPack = parseIsPack(text),
            infoLines = parseInfoLines(stream),
            match = match,
        )
    }

    fun resolveFileName(stream: Stream): String? {
        val fromFilename = stream.filename?.trim()?.ifBlank { null }
        val descFirst =
            stream.description
                ?.lines()
                ?.map { it.trim() }
                ?.firstOrNull { it.isNotBlank() }
        val nameLines =
            stream.name
                ?.lines()
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
        return when {
            fromFilename != null -> fromFilename
            descFirst != null -> descFirst
            nameLines.isNullOrEmpty() -> null
            nameLines.size > 1 -> nameLines[1]
            else -> nameLines[0].replace(Regex("""^\[[^\]]+\]\s*"""), "").trim().ifBlank { nameLines[0] }
        }
    }

    fun parseInfoLines(stream: Stream): List<String> {
        val lines = mutableListOf<String>()
        stream.name
            ?.lines()
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.let { lines.addAll(it) }
        stream.description
            ?.lines()
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.let { lines.addAll(it) }
        return lines
    }

    fun parseSeeders(text: String): Int? =
        SEEDERS_REGEX
            .find(text)
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull()

    fun parseSize(
        stream: Stream,
        text: String,
    ): Long? {
        val videoSize = stream.videoSize
        if (videoSize != null && videoSize > 0) return videoSize
        return parseTextSize(text)
    }

    fun resolveDisplayName(stream: Stream): String {
        val fromName =
            stream.name
                ?.lines()
                ?.firstOrNull { it.isNotBlank() }
                ?.trim()
        val fromDesc =
            stream.description
                ?.lines()
                ?.firstOrNull { it.isNotBlank() }
                ?.trim()
        return fromName ?: fromDesc ?: stream.filename?.trim() ?: "Stream"
    }
}

private const val BYTES_PER_MB = 1024L * 1024L
private const val BYTES_PER_GB = 1024L * 1024L * 1024L
private val SIZE_REGEX = Regex("""(\d+(?:[.,]\d+)?)\s*(GB|GiB|MB|MiB)\b""", RegexOption.IGNORE_CASE)

private fun parseTextSize(text: String): Long? {
    val match = SIZE_REGEX.find(text)
    val num =
        match
            ?.groupValues
            ?.get(1)
            ?.replace(',', '.')
            ?.toDoubleOrNull()
    val unit = match?.groupValues?.get(2)
    if (num == null || unit == null) return null
    val multiplier = if (unit.startsWith("G", ignoreCase = true)) BYTES_PER_GB else BYTES_PER_MB
    return (num * multiplier).toLong()
}

private fun resolveKindAndKey(source: StreamSource): Pair<StreamKind, String>? =
    when (source) {
        is StreamSource.Url -> StreamKind.Direct to "u:${source.url}"
        is StreamSource.Torrent -> StreamKind.Torrent to "t:${source.infoHash.lowercase()}:${source.fileIdx ?: -1}"
        is StreamSource.External -> StreamKind.ExternalLink to "e:${source.url}"
        is StreamSource.YouTube, is StreamSource.Unsupported -> null
    }

private fun buildText(stream: Stream): String = "${stream.name.orEmpty()}\n${stream.description.orEmpty()}"
