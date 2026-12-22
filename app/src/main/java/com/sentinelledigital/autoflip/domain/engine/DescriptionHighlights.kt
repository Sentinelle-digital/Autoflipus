package com.sentinelledigital.autoflip.domain.engine

import java.text.Normalizer
import java.util.Locale

/**
 * Turns a seller's free-text description into short labels ("Carnet d'entretien",
 * "Accidentée"…) so the card can show the essentials at a glance. FR/NL/DE/EN keywords.
 */
object DescriptionHighlights {

    data class Highlight(val label: String, val positive: Boolean)

    private val rules: List<Triple<String, Boolean, List<String>>> = listOf(
        Triple("Carnet d'entretien", true, listOf("carnet d'entretien", "carnet entretien", "historique complet", "scheckheft", "onderhoudsboekje", "full service history")),
        Triple("1er propriétaire", true, listOf("1er proprietaire", "premiere main", "premier proprietaire", "1ere main", "erste hand", "1. hand", "eerste eigenaar", "one owner")),
        Triple("Garantie", true, listOf("garantie", "warranty", "gewahrleistung")),
        Triple("Contrôle technique OK", true, listOf("ct ok", "controle technique ok", "ct vierge", "car-pass", "carpass", "tuv neu", "keuring ok", "apk")),
        Triple("Non fumeur", true, listOf("non fumeur", "nichtraucher", "niet roker", "non smoker")),
        Triple("Distribution faite", true, listOf("distribution faite", "courroie faite", "zahnriemen neu", "distributieriem vervangen")),
        Triple("Jamais accidentée", true, listOf("jamais accidente", "non accidente", "sans accident", "unfallfrei", "schadevrij", "geen schade", "no accident")),
        Triple("Accidentée", false, listOf("accidente", "sinistre", "unfall", "schade", "accident")),
        Triple("À réparer", false, listOf("a reparer", "pour pieces", "en panne", "moteur hs", "defekt", "motorschaden", "defect")),
        Triple("Export uniquement", false, listOf("export uniquement", "pour export", "nur export", "alleen export", "export only")),
        Triple("Sans contrôle technique", false, listOf("sans ct", "sans controle technique", "vendu en l'etat", "ohne tuv", "zonder keuring"))
    )

    /** "pas accidentée", "geen schade", "kein Unfall": a negated keyword says the opposite. */
    private val negation = Regex("(?<![a-z0-9])(?:pas|non|jamais|sans|aucun|aucune|geen|kein|keine|no|never|nooit)\\s+(?:\\S+\\s+)?$")

    private fun normalize(raw: String): String =
        Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("\\s+"), " ")

    /** Labels found in [description], warnings first, without duplicates. */
    fun extract(description: String): List<Highlight> {
        if (description.isBlank()) return emptyList()
        val text = " ${normalize(description)} "
        return rules
            .filter { (_, positive, keywords) ->
                keywords.any { kw ->
                    // French agreement: "accidenté" also matches "accidentée(s)".
                    Regex("(?<![a-z0-9])${Regex.escape(normalize(kw))}(?:e|es|s)?(?![a-z0-9])").findAll(text).any { match ->
                        positive || !negation.containsMatchIn(text.substring(maxOf(0, match.range.first - 20), match.range.first))
                    }
                }
            }
            .map { (label, positive, _) -> Highlight(label, positive) }
            .sortedBy { it.positive }
    }
}
