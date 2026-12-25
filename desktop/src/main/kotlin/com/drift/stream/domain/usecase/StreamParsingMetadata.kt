package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.DebridMark
import com.drift.stream.domain.model.StreamLanguages

private const val REGIONAL_INDICATOR_MIN = 0x1F1E6
private const val REGIONAL_INDICATOR_MAX = 0x1F1FF

private val SOURCE_SITE_REGEX =
    Regex("""(?:⚙\uFE0F?|(?:source|provider|site|indexer)\s*[:=])\s*([^💾👤\r\n\t]+)""", RegexOption.IGNORE_CASE)

private val DUAL_AUDIO_REGEX = Regex("""\bdual[\s\-_.]*audio\b""", RegexOption.IGNORE_CASE)
private val DUBBED_REGEX = Regex("""\b(dubbed|dub)\b""", RegexOption.IGNORE_CASE)
private val MULTI_AUDIO_REGEX = Regex("""\b(multi|multi[\s\-_.]*audio)\b""", RegexOption.IGNORE_CASE)

private val LANGUAGE_WORDS =
    listOf(
        "english",
        "japanese",
        "korean",
        "chinese",
        "mandarin",
        "cantonese",
        "hindi",
        "tamil",
        "telugu",
        "spanish",
        "latino",
        "french",
        "german",
        "italian",
        "portuguese",
        "russian",
        "arabic",
        "turkish",
        "thai",
        "polish",
        "dutch",
        "swedish",
        "norwegian",
        "danish",
        "finnish",
        "czech",
        "hungarian",
        "hebrew",
        "indonesian",
        "vietnamese",
    )

private val DEBRID_CACHED_REGEX = Regex("""\[([A-Z]{2,4})\+\]""")
private val DEBRID_DOWNLOAD_REGEX = Regex("""\[([A-Z]{2,4})\s+download\]""", RegexOption.IGNORE_CASE)

private val PACK_WORD_REGEX = Regex("""\bpack\b""", RegexOption.IGNORE_CASE)
private val PACK_S_REGEX = Regex("""\bS(\d{1,2})\b(?!\s*E\d)""", RegexOption.IGNORE_CASE)
private val PACK_SEASON_REGEX = Regex("""\bSeason\s*(\d{1,2})\b(?!\s*Episode)""", RegexOption.IGNORE_CASE)
private val PACK_COMPLETE_REGEX = Regex("""\bcomplete\b""", RegexOption.IGNORE_CASE)
private val PACK_SEASON_PACK_REGEX = Regex("""\bseason\s*pack\b""", RegexOption.IGNORE_CASE)

fun StreamParsing.parseSourceSite(text: String): String? {
    val match = SOURCE_SITE_REGEX.find(text) ?: return null
    val raw = match.groupValues[1].trim()
    val cleaned = raw.trimEnd('/', ',', ';').trim()
    return cleaned.ifBlank { null }
}

fun StreamParsing.parseLanguages(text: String): StreamLanguages {
    val flags = extractFlags(text)
    val names = mutableListOf<String>()
    for (word in LANGUAGE_WORDS) {
        val wordRegex = Regex("""\b$word\b""", RegexOption.IGNORE_CASE)
        if (wordRegex.containsMatchIn(text)) {
            names.add(word.replaceFirstChar { it.uppercase() })
        }
    }
    val dualAudio = DUAL_AUDIO_REGEX.containsMatchIn(text)
    val dubbed = DUBBED_REGEX.containsMatchIn(text)
    val multi = MULTI_AUDIO_REGEX.containsMatchIn(text)

    return StreamLanguages(
        flags = flags,
        names = names.distinct(),
        dualAudio = dualAudio,
        dubbed = dubbed,
        multi = multi,
    )
}

fun StreamParsing.parseDebridMark(name: String?): DebridMark? {
    if (name == null) return null
    val cachedMatch = DEBRID_CACHED_REGEX.find(name)
    val dlMatch = if (cachedMatch == null) DEBRID_DOWNLOAD_REGEX.find(name) else null
    return when {
        cachedMatch != null -> DebridMark(service = cachedMatch.groupValues[1], cached = true)
        dlMatch != null -> DebridMark(service = dlMatch.groupValues[1].uppercase(), cached = false)
        else -> null
    }
}

fun StreamParsing.parseIsPack(text: String): Boolean =
    PACK_WORD_REGEX.containsMatchIn(text) ||
        PACK_S_REGEX.containsMatchIn(text) ||
        PACK_SEASON_REGEX.containsMatchIn(text) ||
        PACK_COMPLETE_REGEX.containsMatchIn(text) ||
        PACK_SEASON_PACK_REGEX.containsMatchIn(text)

private fun extractFlags(text: String): List<String> {
    val flags = mutableListOf<String>()
    var i = 0
    while (i < text.length) {
        val cp1 = text.codePointAt(i)
        if (cp1 in REGIONAL_INDICATOR_MIN..REGIONAL_INDICATOR_MAX) {
            val len1 = Character.charCount(cp1)
            val nextIdx = i + len1
            if (nextIdx < text.length) {
                val cp2 = text.codePointAt(nextIdx)
                if (cp2 in REGIONAL_INDICATOR_MIN..REGIONAL_INDICATOR_MAX) {
                    val len2 = Character.charCount(cp2)
                    flags.add(text.substring(i, nextIdx + len2))
                    i = nextIdx + len2
                    continue
                }
            }
        }
        i += Character.charCount(cp1)
    }
    return flags.distinct()
}
