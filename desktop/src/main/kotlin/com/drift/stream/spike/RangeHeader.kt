package com.drift.stream.spike

const val HTTP_RANGE_HEADER = "Range"
const val HTTP_CONTENT_RANGE_HEADER = "Content-Range"
private const val BYTES_PREFIX = "bytes="

sealed interface RangeResult {
    data object Full : RangeResult

    data class Partial(
        val start: Long,
        val endInclusive: Long,
    ) : RangeResult

    data object NotSatisfiable : RangeResult
}

/**
 * Ported from Android `domain/usecase/RangeSpec.kt`, tightened so any non-blank malformed
 * `Range` header resolves to [RangeResult.NotSatisfiable] to match local HTTP 416 handling.
 */
fun parseRange(
    header: String?,
    size: Long,
): RangeResult {
    val trimmed = header?.trim()
    return when {
        trimmed.isNullOrEmpty() -> if (size >= 0L) RangeResult.Full else RangeResult.NotSatisfiable
        size <= 0L -> RangeResult.NotSatisfiable
        else -> parseNonEmptyRange(trimmed, size)
    }
}

private fun parseNonEmptyRange(
    trimmed: String,
    size: Long,
): RangeResult {
    val validSyntax = trimmed.startsWith(BYTES_PREFIX, ignoreCase = true) && !trimmed.contains(',')
    val spec = if (validSyntax) trimmed.substring(BYTES_PREFIX.length) else ""
    val dashIndex = spec.indexOf('-')
    val singleDash = dashIndex >= 0 && spec.indexOf('-', dashIndex + 1) < 0 && !spec.contains(' ')
    return if (!singleDash) {
        RangeResult.NotSatisfiable
    } else {
        val first = spec.substring(0, dashIndex)
        val second = spec.substring(dashIndex + 1)
        evaluateBounds(first, second, size)
    }
}

private fun evaluateBounds(
    first: String,
    second: String,
    size: Long,
): RangeResult =
    when {
        first.isNotEmpty() && second.isNotEmpty() -> parseExplicitRange(first, second, size)
        first.isNotEmpty() -> parseOpenRange(first, size)
        second.isNotEmpty() -> parseSuffixRange(second, size)
        else -> RangeResult.NotSatisfiable
    }

private fun parseExplicitRange(
    first: String,
    second: String,
    size: Long,
): RangeResult {
    val start = parseNonNegativeDigits(first)
    val end = parseNonNegativeDigits(second)
    return when {
        start == null || end == null || end < start || start >= size -> RangeResult.NotSatisfiable
        else -> RangeResult.Partial(start, minOf(end, size - 1L))
    }
}

private fun parseOpenRange(
    first: String,
    size: Long,
): RangeResult {
    val start = parseNonNegativeDigits(first)
    return when {
        start == null || start >= size -> RangeResult.NotSatisfiable
        else -> RangeResult.Partial(start, size - 1L)
    }
}

private fun parseSuffixRange(
    second: String,
    size: Long,
): RangeResult {
    val suffixLength = parseNonNegativeDigits(second)
    return when {
        suffixLength == null || suffixLength == 0L -> RangeResult.NotSatisfiable
        else -> RangeResult.Partial(maxOf(0L, size - suffixLength), size - 1L)
    }
}

private fun parseNonNegativeDigits(value: String): Long? =
    if (value.isNotEmpty() && value.all { it.isDigit() }) {
        value.toLongOrNull()
    } else {
        null
    }
