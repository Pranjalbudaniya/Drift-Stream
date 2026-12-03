package com.drift.stream.data.download

private const val ASCII_CONTROL_LIMIT = 0x20
private const val HEX_RADIX = 16
private const val UNICODE_HEX_DIGITS = 4

internal object DownloadJson {
    fun serializeMap(map: Map<String, String>): String =
        buildString {
            append('{')
            var first = true
            for ((key, value) in map) {
                if (!first) append(',')
                first = false
                appendQuoted(this, key)
                append(':')
                appendQuoted(this, value)
            }
            append('}')
        }

    fun parseMap(json: String): Map<String, String> =
        runCatching { JsonReader(json).readStringMap() }.getOrDefault(emptyMap())

    fun serializeList(list: List<String>): String =
        buildString {
            append('[')
            list.forEachIndexed { index, element ->
                if (index > 0) append(',')
                appendQuoted(this, element)
            }
            append(']')
        }

    fun parseList(json: String): List<String> =
        runCatching { JsonReader(json).readStringList() }.getOrDefault(emptyList())

    private fun appendQuoted(
        out: StringBuilder,
        value: String,
    ) {
        out.append('"')
        for (ch in value) {
            appendEscapedChar(out, ch)
        }
        out.append('"')
    }

    private fun appendEscapedChar(
        out: StringBuilder,
        ch: Char,
    ) {
        val escaped =
            when (ch) {
                '"' -> "\\\""
                '\\' -> "\\\\"
                '\b' -> "\\b"
                '\u000C' -> "\\f"
                '\n' -> "\\n"
                '\r' -> "\\r"
                '\t' -> "\\t"
                else -> null
            }
        when {
            escaped != null -> {
                out.append(escaped)
            }

            ch.code < ASCII_CONTROL_LIMIT -> {
                out.append("\\u").append(ch.code.toString(HEX_RADIX).padStart(UNICODE_HEX_DIGITS, '0'))
            }

            else -> {
                out.append(ch)
            }
        }
    }
}

private class JsonReader(
    private val input: String,
) {
    private var index = 0

    fun readStringMap(): Map<String, String> {
        expect('{')
        skipWhitespace()
        if (peek() == '}') {
            index++
            return emptyMap()
        }
        val result = LinkedHashMap<String, String>()
        do {
            val key = readString()
            expect(':')
            val value = readString()
            result[key] = value
        } while (consumeCommaBefore('}'))
        return result
    }

    fun readStringList(): List<String> {
        expect('[')
        skipWhitespace()
        if (peek() == ']') {
            index++
            return emptyList()
        }
        val result = mutableListOf<String>()
        do {
            result.add(readString())
        } while (consumeCommaBefore(']'))
        return result
    }

    private fun consumeCommaBefore(closing: Char): Boolean {
        skipWhitespace()
        val ch = nextChar()
        if (ch == ',') return true
        require(ch == closing) { "Expected ',' or '$closing' at index $index" }
        return false
    }

    private fun readString(): String {
        expect('"')
        val out = StringBuilder()
        while (index < input.length) {
            val ch = input[index++]
            if (ch == '"') {
                return out.toString()
            }
            if (ch == '\\') {
                out.append(readEscape())
            } else {
                out.append(ch)
            }
        }
        throw IllegalArgumentException("Unterminated string")
    }

    private fun readEscape(): Char {
        require(index < input.length) { "Unterminated escape" }
        return when (val code = input[index++]) {
            '"', '\\', '/' -> code
            'b' -> '\b'
            'f' -> '\u000C'
            'n' -> '\n'
            'r' -> '\r'
            't' -> '\t'
            'u' -> readUnicodeEscape()
            else -> throw IllegalArgumentException("Unknown escape: \\$code")
        }
    }

    private fun readUnicodeEscape(): Char {
        require(index + UNICODE_HEX_DIGITS <= input.length) { "Short unicode escape" }
        val hex = input.substring(index, index + UNICODE_HEX_DIGITS)
        index += UNICODE_HEX_DIGITS
        return hex.toInt(HEX_RADIX).toChar()
    }

    private fun expect(expected: Char) {
        skipWhitespace()
        require(index < input.length && input[index] == expected) {
            "Expected '$expected' at index $index"
        }
        index++
    }

    private fun peek(): Char? = if (index < input.length) input[index] else null

    private fun nextChar(): Char {
        require(index < input.length) { "Unexpected end of JSON" }
        return input[index++]
    }

    private fun skipWhitespace() {
        while (index < input.length && input[index].isWhitespace()) {
            index++
        }
    }
}
