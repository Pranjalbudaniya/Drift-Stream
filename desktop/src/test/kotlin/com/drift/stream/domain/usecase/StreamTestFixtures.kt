package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.Codec
import com.drift.stream.domain.model.HdrKind
import com.drift.stream.domain.model.ParsedStream
import com.drift.stream.domain.model.SourceFingerprint
import com.drift.stream.domain.model.Stream
import com.drift.stream.domain.model.StreamKind
import com.drift.stream.domain.model.StreamMatch
import com.drift.stream.domain.model.StreamSource
import com.drift.stream.domain.model.hashAddonKey

internal val torrentKind = StreamKind.Torrent
internal val otherKind = StreamKind.Direct
internal val codecA = Codec.HEVC
internal val codecB = Codec.AVC
internal val hdrA = HdrKind.HDR

internal fun cand(
    key: String = "c",
    addon: String = "addon-1",
    kind: Any = torrentKind,
    binge: String? = null,
    hash: String? = null,
): ParsedStream {
    val streamKind = kind as StreamKind
    val streamSource =
        when {
            hash != null -> StreamSource.Torrent(hash, 3, emptyList())
            else -> StreamSource.Url("https://example.com/video.mp4", emptyMap())
        }
    val defaultSize = 2_000_000_000L
    val stream =
        Stream(
            source = streamSource,
            name = "Test Stream",
            description = null,
            subtitles = emptyList(),
            bingeGroup = binge,
            notWebReady = false,
            videoSize = defaultSize,
            filename = null,
            videoHash = null,
        )
    return ParsedStream(
        key = key,
        stream = stream,
        addonNames = listOf("Addon 1"),
        addonKeys = listOf(addon),
        resolution = 1080,
        hdr = emptySet(),
        codec = codecA,
        sizeBytes = defaultSize,
        seeders = 10,
        kind = streamKind,
        needsHeaders = false,
        displayName = "Candidate Stream",
        match = StreamMatch.OK,
    )
}

internal fun ParsedStream.withMedia(
    res: Int? = resolution,
    codec: Any? = this.codec,
    hdr: Set<Any> = this.hdr,
    size: Long? = sizeBytes,
    seeders: Int? = this.seeders,
): ParsedStream =
    copy(
        stream = stream.copy(videoSize = size),
        resolution = res,
        codec = codec as? Codec,
        hdr = hdr.map { it as HdrKind }.toSet(),
        sizeBytes = size,
        seeders = seeders,
    )

internal fun ParsedStream.withFlags(
    ok: Boolean = match == StreamMatch.OK,
    external: Boolean = stream.source is StreamSource.External,
): ParsedStream {
    val updatedSource =
        if (external) {
            StreamSource.External("https://example.com/external")
        } else {
            stream.source
        }
    return copy(
        stream = stream.copy(source = updatedSource),
        match = if (ok) StreamMatch.OK else StreamMatch.WRONG_SEASON,
    )
}

internal fun fp(
    addons: List<String> = listOf(hashAddonKey("addon-1")),
    kind: String = torrentKind.toString(),
    binge: String? = null,
    hash: String? = null,
): SourceFingerprint =
    SourceFingerprint(
        addonKeyHashes = addons,
        kind = kind,
        bingeGroup = binge,
        infoHash = hash,
        resolution = 1080,
        codec = codecA.toString(),
        hdr = emptyList(),
        sizeBytes = 2_000_000_000L,
    )

internal fun SourceFingerprint.withFpMedia(
    res: Int? = resolution,
    codec: String? = this.codec,
    hdr: List<String> = this.hdr,
    size: Long? = sizeBytes,
): SourceFingerprint =
    copy(
        resolution = res,
        codec = codec,
        hdr = hdr,
        sizeBytes = size,
    )
