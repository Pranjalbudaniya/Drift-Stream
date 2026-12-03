package com.drift.stream.domain.usecase

const val HISTORY_LIMIT = 20

private const val SEARCH_MIN_CHARS = 2
private val MULTISPACE_REGEX = Regex("\\s+")

fun normalizeSearchQuery(raw: String): String = raw.trim().replace(MULTISPACE_REGEX, " ")

fun isSearchable(query: String): Boolean {
    val count = query.codePointCount(0, query.length)
    return count >= SEARCH_MIN_CHARS ||
        (count == 1 && isCjkScript(Character.UnicodeScript.of(query.codePointAt(0))))
}

private fun isCjkScript(script: Character.UnicodeScript): Boolean =
    script == Character.UnicodeScript.HAN ||
        script == Character.UnicodeScript.HIRAGANA ||
        script == Character.UnicodeScript.KATAKANA ||
        script == Character.UnicodeScript.HANGUL
