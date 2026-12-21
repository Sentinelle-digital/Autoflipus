package com.sentinelledigital.autoflip.domain.engine

/**
 * Cleans listing descriptions coming from web portals: some portals return a JSON object
 * (sometimes truncated) as the description, and some leak HTML tags. Keeps only readable text.
 */
object ListingTextCleaner {

    private val descriptionFieldRegex = Regex(
        """"description"\s*:\s*"((?:[^"\\]|\\.)*(?:"|$))""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    fun clean(raw: String, maxChars: Int = 500): String {
        if (raw.isBlank()) return ""
        val trimmed = raw.trim()
        var text = trimmed

        if (looksLikeJson(trimmed)) {
            val extracted = descriptionFieldRegex.find(trimmed)?.groupValues?.get(1).orEmpty()
            text = if (extracted.isNotBlank()) {
                unescapeJson(extracted)
            } else {
                stripJsonBlocks(trimmed)
            }
        }

        // Remove any leftover JSON fragments, HTML tags and escape sequences.
        var cleaned = text
            .replace(Regex("\\{[^{}]*\\}"), " ")
            .replace(Regex("\\[[^\\[\\]]*\\]"), " ")
            .replace(Regex("\"[A-Za-z0-9_]+\"\\s*:\\s*"), " ")
            .replace(Regex("<[^>]+>"), " ")
        cleaned = unescapeJson(cleaned)
        cleaned = cleaned
            .replace(Regex("^[\\s\"',:]+|[\\s\"',:}]+$"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.take(maxChars)
    }

    private fun looksLikeJson(text: String): Boolean =
        text.startsWith("{") || text.startsWith("[") ||
            "\"creditText\"" in text || "\"description\":\"" in text || "\"description\" :" in text

    /** Removes balanced (and unbalanced/truncated) JSON blocks, respecting quoted strings. */
    private fun stripJsonBlocks(input: String): String {
        val out = StringBuilder()
        var depth = 0
        var inString = false
        var escaped = false
        for (ch in input) {
            if (inString) {
                if (escaped) escaped = false
                else if (ch == '\\') escaped = true
                else if (ch == '"') inString = false
                if (depth == 0) out.append(ch)
                continue
            }
            when (ch) {
                '"' -> {
                    inString = true
                    if (depth == 0) out.append(ch)
                }
                '{', '[' -> depth++
                '}', ']' -> if (depth > 0) depth-- else out.append(ch)
                else -> if (depth == 0) out.append(ch)
            }
        }
        return out.toString()
    }

    private fun unescapeJson(value: String): String {
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (val next = value[i + 1]) {
                    'n', 'r', 't' -> { out.append(' '); i += 2 }
                    '"', '\\', '/' -> { out.append(next); i += 2 }
                    'u' -> {
                        if (i + 5 < value.length) {
                            val code = value.substring(i + 2, i + 6).toIntOrNull(16)
                            if (code != null) {
                                out.append(code.toChar())
                                i += 6
                                continue
                            }
                        }
                        i += 2
                    }
                    else -> i += 2
                }
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }
}
