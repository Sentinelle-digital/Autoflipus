package com.sentinelledigital.autoflip.domain.marketplace

import java.text.Normalizer
import java.util.Locale

/**
 * Spelling variants of model names. Sellers write "TMAX", "T-Max", "T MAX" or "Tmax" for
 * the same scooter: the search must find all of them whatever the user typed.
 */
object SearchSpelling {

    /** Lower-case, accent-free text. */
    fun foldAccents(raw: String): String =
        Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /** "tmax" → "t[ -./]?m[ -./]?a[ -./]?x" between word boundaries. */
    fun flexiblePattern(keyword: String): String? {
        val compact = foldAccents(keyword).replace(Regex("[^a-z0-9]"), "")
        if (compact.length < 4) return null
        return "(?<![a-z0-9])" + compact.toList().joinToString("[\\s\\-./_]?") { Regex.escape(it.toString()) } + "(?![a-z0-9])"
    }

    /** Bike model names that sellers glue, split or hyphenate. */
    val MOTO_MODELS: List<String> = listOf(
        "tmax", "xmax", "nmax", "techmax", "xadv", "mt07", "mt09", "mt03", "mt10", "mt125", "r1250gs", "r1300gs",
        "r1200gs", "f800gs", "f900r", "f900xr", "s1000rr", "c400x", "c400gt", "cb500", "cb650", "cb750", "cb1000",
        "nc750", "sh125", "sh300", "gsxr", "gsxs", "vstrom", "z900", "z650", "rc390", "sv650", "crf", "yzf", "fz6",
        "xj6", "tracer", "tenere", "africatwin", "hayabusa", "ninja", "goldwing", "burgman", "forza", "pcx"
    )

    val flexibleMotoRegex: Regex by lazy {
        Regex(MOTO_MODELS.mapNotNull { flexiblePattern(it) }.joinToString("|"))
    }

    /** Glued spellings the portals' own search answers best ("t-max" brings loaders and fitness gear). */
    private val portalGlued = listOf(
        Regex("(?<![a-z0-9])([txn])[\\s\\-.]+max(?![a-z0-9])", RegexOption.IGNORE_CASE) to "$1max",
        Regex("(?<![a-z0-9])tech[\\s\\-.]+max(?![a-z0-9])", RegexOption.IGNORE_CASE) to "techmax"
    )

    /** Query sent to the marketplaces: "T-MAX 560" → "tmax 560", other words unchanged. */
    fun portalQuery(raw: String): String {
        var out = raw.trim()
        portalGlued.forEach { (regex, replacement) -> out = regex.replace(out, replacement) }
        return out.replace(Regex("(?i)(?<![a-z0-9])([txn])max(?![a-z0-9])")) { it.groupValues[1].lowercase(Locale.ROOT) + "max" }
    }

    /** Words of [raw] plus each pair of neighbours glued ("t", "max" → "tmax"). */
    fun wordsWithGluedPairs(raw: String): List<String> {
        val words = foldAccents(raw).split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        return words + words.zipWithNext { a, b -> a + b }
    }
}
