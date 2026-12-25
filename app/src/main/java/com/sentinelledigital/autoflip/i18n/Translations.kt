package com.sentinelledigital.autoflip.i18n

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * The app is written in French. On a Dutch phone every text shown is looked up in `i18n/nl.txt`;
 * a text that is not listed there stays in French. Only what is displayed is translated: the French
 * labels are also used as values (filters, statuses), so they must not change inside the app.
 */
fun tr(text: String): String = if (Translations.isDutch) Translations.dutch.translate(text) else text

object Translations {
    /** Language of the phone, or the one chosen for Flipus in the Android settings. */
    val isDutch: Boolean get() = Locale.getDefault().language == "nl"

    /** Languages with their own texts; the server uses the same codes for its alerts. */
    val languageCode: String get() = if (isDutch) "nl" else "fr"

    /** For dates with the month in letters. */
    val dateLocale: Locale get() = if (isDutch) Locale.getDefault() else Locale.FRENCH

    val dutch: TextCatalogue by lazy {
        val stream = Translations::class.java.getResourceAsStream("/i18n/nl.txt")
        TextCatalogue(stream?.bufferedReader(Charsets.UTF_8)?.use { parse(it.readText()) }.orEmpty())
    }

    /** Blocks of two lines, French then translation, separated by an empty line. */
    internal fun parse(content: String): List<Pair<String, String>> =
        content.split(Regex("\\n\\s*\\n")).mapNotNull { block ->
            val lines = block.lines().filter { it.isNotBlank() && !it.startsWith("## ") }
            if (lines.size == 2) lines[0] to lines[1] else null
        }
}

/**
 * Finds the translation of a finished sentence. `{}` in an entry stands for any text (a name, a
 * price, another entry) and `{#}` for a number only. A line made of several texts ("Diesel • 12 000 km")
 * is translated piece by piece.
 */
class TextCatalogue(val entries: List<Pair<String, String>>) {
    private class Template(source: String, target: String) {
        val numberOnly = PLACEHOLDER.findAll(source).map { it.value == NUMBER }.toList()
        val source = source.split(PLACEHOLDER)
        val target = target.split(PLACEHOLDER)
        val weight = this.source.sumOf { it.length }

        /** Ranges of [text] that take the place of the placeholders, or null when it does not match. */
        fun match(text: String): List<IntRange>? {
            if (!text.startsWith(source.first()) || !text.endsWith(source.last())) return null
            val end = text.length - source.last().length
            var position = source.first().length
            if (position > end) return null
            return source.drop(1).mapIndexed { index, part ->
                val next = if (index == source.size - 2) end else text.indexOf(part, position)
                if (next < position || next + part.length > text.length) return null
                val range = position until next
                if (numberOnly[index] && !text.substring(range).isNumber()) return null
                position = next + part.length
                range
            }
        }
    }

    private val exact = entries.filterNot { PLACEHOLDER in it.first }.associate { plain(it.first) to it.second }
    /** Not for two letters: "LU" is Luxembourg, not the "Lu" button. */
    private val capitals = exact.entries.filter { it.key.length > 2 }.associate { it.key.uppercase(Locale.FRENCH) to it.value }
    private val templates = entries.filter { PLACEHOLDER in it.first }
        .map { Template(plain(it.first), it.second) }
        .sortedByDescending { it.weight }
    private val cache = ConcurrentHashMap<String, String>()

    fun translate(text: String): String {
        if (text.length > MAX_LENGTH || text.none { it.isLetter() }) return text
        cache[text]?.let { return it }
        if (cache.size > MAX_CACHED) cache.clear()
        return (find(text, 0) ?: text).also { cache[text] = it }
    }

    private fun find(text: String, depth: Int): String? {
        val core = text.trim()
        if (depth > MAX_DEPTH || core.none { it.isLetter() }) return null
        val start = text.indexOf(core)
        val found = whole(core, depth) ?: withoutSymbols(core, depth) ?: pieces(core, depth) ?: return null
        return text.substring(0, start) + found + text.substring(start + core.length)
    }

    private fun whole(text: String, depth: Int): String? {
        val plain = plain(text)
        exact[plain]?.let { return it }
        if (plain == plain.uppercase(Locale.FRENCH)) capitals[plain]?.let { return it.uppercase() }
        templates.forEach { template ->
            val ranges = template.match(plain) ?: return@forEach
            return buildString {
                append(template.target.first())
                ranges.forEachIndexed { index, range ->
                    val value = text.substring(range)
                    append(find(value, depth + 1) ?: value)
                    append(template.target[index + 1])
                }
            }
        }
        return null
    }

    /** "● Diesel", "+ Suivre"... */
    private fun withoutSymbols(text: String, depth: Int): String? {
        val first = text.indexOfFirst { it.isLetterOrDigit() || it in "«({" }
        return if (first > 0) find(text.substring(first), depth + 1)?.let { text.substring(0, first) + it } else null
    }

    private fun pieces(text: String, depth: Int): String? {
        SEPARATORS.forEach { separator ->
            if (separator in text) return join(text.split(separator), separator, depth)
        }
        val sentences = text.split(SENTENCE_END)
        if (sentences.size > 1) join(sentences, " ", depth)?.let { return it }
        val colon = plain(text).indexOf(" : ")
        if (colon > 0) {
            val label = find(text.substring(0, colon), depth + 1)
            val value = text.substring(colon + 3)
            val newValue = find(value, depth + 1)
            if (label != null || newValue != null) {
                return "${label ?: text.substring(0, colon)}: ${newValue ?: value}"
            }
        }
        val bracket = text.lastIndexOf(" (")
        if (bracket > 0 && text.endsWith(")")) {
            return join(listOf(text.substring(0, bracket), text.substring(bracket + 2, text.length - 1)), " (", depth)
                ?.plus(")")
        }
        if (text.endsWith("…")) return find(text.dropLast(1), depth + 1)?.plus("…")
        val list = text.split(", ")
        if (list.size > 1) {
            return list.map { whole(it.trim(), depth + 1) ?: return null }.joinToString(", ")
        }
        return null
    }

    private fun join(parts: List<String>, separator: String, depth: Int): String? {
        val translated = parts.map { find(it, depth + 1) }
        if (translated.all { it == null }) return null
        return parts.indices.joinToString(separator) { translated[it] ?: parts[it] }
    }

    companion object {
        private const val NUMBER = "{#}"
        private const val MAX_LENGTH = 4_000
        private const val MAX_CACHED = 4_000
        private const val MAX_DEPTH = 8
        val PLACEHOLDER = Regex("\\{#?\\}")
        private val SEPARATORS = listOf("\n", " • ", " · ", " | ", " — ", " + ")
        private val SENTENCE_END = Regex("(?<=[.!?…])\\s+(?=[^\\p{Ll}])")

        /** French typography uses unbreakable spaces and curly apostrophes; same length as [text]. */
        private fun plain(text: String): String =
            text.replace('\u00A0', ' ').replace('\u202F', ' ').replace('’', '\'')

        private fun String.isNumber(): Boolean = any { it.isDigit() } && none { it.isLetter() }
    }
}
