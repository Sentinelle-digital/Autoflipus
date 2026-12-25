package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import com.sentinelledigital.autoflip.domain.engine.SavedSearch
import com.sentinelledigital.autoflip.i18n.TextCatalogue
import com.sentinelledigital.autoflip.i18n.Translations
import com.sentinelledigital.autoflip.i18n.tr
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.Locale

class DutchTranslationTest {
    private val phoneLocale = Locale.getDefault()

    @Before
    fun dutchPhone() = Locale.setDefault(Locale("nl", "BE"))

    @After
    fun restoreLocale() = Locale.setDefault(phoneLocale)

    @Test
    fun `only a Dutch phone leaves French`() {
        assertEquals("Waarschuw mij", tr("M'alerter"))
        listOf(Locale.FRANCE, Locale("fr", "BE"), Locale.UK, Locale.GERMANY).forEach {
            Locale.setDefault(it)
            assertEquals("M'alerter", tr("M'alerter"))
        }
    }

    @Test
    fun `texts made of several pieces are translated`() {
        mapOf(
            "Diesel • Manuelle • 125\u202F000 km • 150 ch" to "Diesel • Handgeschakeld • 125\u202F000 km • 150 pk",
            "BELGIQUE" to "BELGIË",
            "Statut : Vendu" to "Status: Verkocht",
            "Baisse de prix + Dans le budget cible" to "Prijsdaling + Binnen het doelbudget",
            "« Alertes même app fermée » est inclus dans le forfait Pro (19,99 € / mois)." to
                "“Meldingen, ook als de app dicht is” zit in Pro (19,99 € / maand).",
            "Nouvelle annonce — Golf 7" to "Nieuwe advertentie — Golf 7",
            "\n Sourcing : trouve les bonnes affaires " to "\n Sourcing: vind goede deals ",
            "Contrôles encore à faire (9/9) : Voiture vue en vrai, Numéro de châssis vérifié sur la voiture…" to
                "Nog te doen controles (9/9): Auto in het echt gezien, Chassisnummer op de auto gecontroleerd…"
        ).forEach { (french, dutch) -> assertEquals(dutch, tr(french)) }
    }

    @Test
    fun `words written by a seller stay as they are`() {
        listOf(
            "BMW 320d Touring 150 ch Automatique (2017)",
            "Très belle voiture en bon état, contactez-moi.",
            "12 000 €",
            ""
        ).forEach { assertEquals(it, tr(it)) }
    }

    @Test
    fun `every entry keeps its placeholders and is listed once`() {
        val entries = Translations.dutch.entries
        assertTrue("${entries.size}", entries.size > 1_600)
        assertEquals(entries.size, entries.map { it.first }.toSet().size)
        entries.forEach { (french, dutch) ->
            assertEquals(french, french.placeholders(), dutch.placeholders())
        }
    }

    /** A new text on a screen needs its line in `resources/i18n/nl.txt`, or its place in [SAME_IN_DUTCH]. */
    @Test
    fun `no text of the screens is missing in Dutch`() {
        val screens = File("src/main/java/com/sentinelledigital/autoflip/ui")
        val texts = screens.walkTopDown().filter { it.extension == "kt" }
            .flatMap { file -> SCREEN_TEXT.findAll(file.readText()).map { file.name to it.groupValues[1] } }
            .map { (file, text) -> file to text.replace(VALUE, "7") }
            .toList()
        assertTrue("${texts.size}", texts.size > 200)
        val missing = texts.filter { (_, text) ->
            '$' !in text && text.count { it.isLetter() } > 2 && text !in SAME_IN_DUTCH && tr(text) == text
        }
        assertEquals(emptyList<Pair<String, String>>(), missing)
    }

    @Test
    fun `country codes stay as they are`() {
        listOf("BE", "NL", "LU", "FR", "DE", "ES").forEach { assertEquals(it, tr(it)) }
        assertEquals("Gelezen", tr("Lu"))
    }

    @Test
    fun `the server is told which language to use`() {
        val search = SavedSearch(id = "s", name = "Golf", query = "golf")
        fun language() = ServerAlertSync.alertPayloadJson(search, "token")["language"].toString()
        assertEquals("\"nl\"", language())
        Locale.setDefault(Locale.FRANCE)
        assertEquals("\"fr\"", language())
    }

    private fun String.placeholders() = TextCatalogue.PLACEHOLDER.findAll(this).count()

    private companion object {
        val SCREEN_TEXT = Regex("(?<!Advert)Text\\(\\s*(?:text = )?\"([^\"\\\\]+)\"\\s*[,)]")
        val VALUE = Regex("\\$\\{[^{}\"]*\\}|\\$\\w+")
        val SAME_IN_DUTCH = setOf(
            "AutoScout24, 2ememain, Leboncoin, La Centrale, Gocar, mobile.de, Kleinanzeigen, Marktplaats…",
            "Budget", "CSV / JSON", "E-mail", "Flipus 7", "Max (€)", "Min (€)", "autoDNA", "carVertical"
        )
    }
}
