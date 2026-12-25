package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.AudioTag
import com.drift.stream.domain.model.Codec
import com.drift.stream.domain.model.HdrKind
import com.drift.stream.domain.model.ReleaseType

private val RES_2160_REGEX = Regex("""\b(2160p|4k|uhd)\b""", RegexOption.IGNORE_CASE)
private val RES_1080_REGEX = Regex("""\b1080p\b""", RegexOption.IGNORE_CASE)
private val RES_720_REGEX = Regex("""\b720p\b""", RegexOption.IGNORE_CASE)
private val RES_480_REGEX = Regex("""\b(480p|360p|sd)\b""", RegexOption.IGNORE_CASE)

private val HDR10_PLUS_REGEX = Regex("""\bhdr10\+""", RegexOption.IGNORE_CASE)
private val HDR10_REGEX = Regex("""\bhdr10\b""", RegexOption.IGNORE_CASE)
private val HDR_REGEX = Regex("""\bhdr\b""", RegexOption.IGNORE_CASE)
private val DV_REGEX = Regex("""\b(dv|dolby\s*vision)\b""", RegexOption.IGNORE_CASE)

private val HEVC_REGEX = Regex("""\b(x265|hevc|h\.?265)\b""", RegexOption.IGNORE_CASE)
private val AVC_REGEX = Regex("""\b(x264|h\.?264|avc)\b""", RegexOption.IGNORE_CASE)
private val AV1_REGEX = Regex("""\bav1\b""", RegexOption.IGNORE_CASE)

private val ATMOS_REGEX = Regex("""\batmos\b""", RegexOption.IGNORE_CASE)
private val TRUEHD_REGEX = Regex("""\btruehd\b""", RegexOption.IGNORE_CASE)
private val DTS_HD_REGEX = Regex("""\bdts[\s\-_.]?hd\b""", RegexOption.IGNORE_CASE)
private val DTS_REGEX = Regex("""\bdts\b""", RegexOption.IGNORE_CASE)
private val DDP_REGEX = Regex("""\b(ddp|dd\+|eac3|e-ac-3)(?=[^a-z]|$)""", RegexOption.IGNORE_CASE)
private val AC3_REGEX = Regex("""\b(ac3|ac-3)(?=[^a-z]|$)""", RegexOption.IGNORE_CASE)
private val DD_REGEX = Regex("""\bdd(?=[^a-z]|$)""", RegexOption.IGNORE_CASE)
private val AAC_REGEX = Regex("""\baac(?=[^a-z]|$)""", RegexOption.IGNORE_CASE)
private val CHANNELS_REGEX = Regex("""(?<=[a-z\s._\-]|^)(2\.0|5\.1|7\.1)(?=[^0-9]|$)""", RegexOption.IGNORE_CASE)
private val STEREO_REGEX = Regex("""\b(stereo|2ch)\b""", RegexOption.IGNORE_CASE)
private val MONO_REGEX = Regex("""\b(mono|1ch)\b""", RegexOption.IGNORE_CASE)

private val REMUX_REGEX = Regex("""\bremux\b""", RegexOption.IGNORE_CASE)
private val BLURAY_REGEX = Regex("""\b(bluray|blu-ray|bdrip|brrip)\b""", RegexOption.IGNORE_CASE)
private val WEB_DL_REGEX = Regex("""\b(web-dl|webdl)\b""", RegexOption.IGNORE_CASE)
private val WEBRIP_REGEX = Regex("""\bwebrip\b""", RegexOption.IGNORE_CASE)
private val HDRIP_REGEX = Regex("""\bhdrip\b""", RegexOption.IGNORE_CASE)
private val HDTV_REGEX = Regex("""\bhdtv\b""", RegexOption.IGNORE_CASE)
private val DVDRIP_REGEX = Regex("""\bdvdrip\b""", RegexOption.IGNORE_CASE)
private val CAM_REGEX = Regex("""\b(cam|hdcam|ts|telesync|telecine)\b""", RegexOption.IGNORE_CASE)

fun StreamParsing.parseResolution(text: String): Int? =
    when {
        RES_2160_REGEX.containsMatchIn(text) -> StreamParsing.RES_2160
        RES_1080_REGEX.containsMatchIn(text) -> StreamParsing.RES_1080
        RES_720_REGEX.containsMatchIn(text) -> StreamParsing.RES_720
        RES_480_REGEX.containsMatchIn(text) -> StreamParsing.RES_480
        else -> null
    }

fun StreamParsing.parseHdr(text: String): Set<HdrKind> {
    val result = mutableSetOf<HdrKind>()
    when {
        HDR10_PLUS_REGEX.containsMatchIn(text) -> result.add(HdrKind.HDR10_PLUS)
        HDR10_REGEX.containsMatchIn(text) -> result.add(HdrKind.HDR10)
        HDR_REGEX.containsMatchIn(text) -> result.add(HdrKind.HDR)
    }
    if (DV_REGEX.containsMatchIn(text)) {
        result.add(HdrKind.DOLBY_VISION)
    }
    return result
}

fun StreamParsing.parseCodec(text: String): Codec? =
    when {
        HEVC_REGEX.containsMatchIn(text) -> Codec.HEVC
        AVC_REGEX.containsMatchIn(text) -> Codec.AVC
        AV1_REGEX.containsMatchIn(text) -> Codec.AV1
        else -> null
    }

fun StreamParsing.parseAudio(text: String): Set<AudioTag> {
    val result = mutableSetOf<AudioTag>()
    if (ATMOS_REGEX.containsMatchIn(text)) result.add(AudioTag.ATMOS)
    if (TRUEHD_REGEX.containsMatchIn(text)) result.add(AudioTag.TRUEHD)
    if (DTS_HD_REGEX.containsMatchIn(text)) result.add(AudioTag.DTS_HD)
    if (DTS_REGEX.containsMatchIn(text)) result.add(AudioTag.DTS)
    if (DDP_REGEX.containsMatchIn(text)) result.add(AudioTag.DDP)
    if (AC3_REGEX.containsMatchIn(text) || (DD_REGEX.containsMatchIn(text) && !DDP_REGEX.containsMatchIn(text))) {
        result.add(AudioTag.AC3)
    }
    if (AAC_REGEX.containsMatchIn(text)) result.add(AudioTag.AAC)
    return result
}

fun StreamParsing.parseChannels(text: String): String? {
    val exact = CHANNELS_REGEX.find(text)?.groupValues?.get(1)
    return when {
        exact != null -> exact
        STEREO_REGEX.containsMatchIn(text) -> "2.0"
        MONO_REGEX.containsMatchIn(text) -> "1.0"
        else -> null
    }
}

fun StreamParsing.parseReleaseType(text: String): ReleaseType? =
    when {
        REMUX_REGEX.containsMatchIn(text) -> ReleaseType.REMUX
        BLURAY_REGEX.containsMatchIn(text) -> ReleaseType.BLURAY
        WEB_DL_REGEX.containsMatchIn(text) -> ReleaseType.WEB_DL
        WEBRIP_REGEX.containsMatchIn(text) -> ReleaseType.WEBRIP
        HDRIP_REGEX.containsMatchIn(text) -> ReleaseType.HDRIP
        HDTV_REGEX.containsMatchIn(text) -> ReleaseType.HDTV
        DVDRIP_REGEX.containsMatchIn(text) -> ReleaseType.DVDRIP
        CAM_REGEX.containsMatchIn(text) -> ReleaseType.CAM
        else -> null
    }
