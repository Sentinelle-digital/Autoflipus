package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.GroupReaderEngine
import com.sentinelledigital.autoflip.domain.engine.GroupWatchEngine
import com.sentinelledigital.autoflip.domain.engine.ListingParserEngine
import com.sentinelledigital.autoflip.domain.engine.ListingSpecHighlighter
import com.sentinelledigital.autoflip.domain.engine.SpecTone
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.marketplace.EuroNorm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FacebookAdParsingTest {

    @Test
    fun `facebook group post with emojis and nbsp is read`() {
        val post = """
            🔥🚗 À VENDRE 🚗🔥
            BMW 320d Touring
            📅 Année : 2016
            🛣️ 152.000 kms
            ⛽ Diesel
            ⚙️ Boite auto
            💶 Prix : 12 500 €
            📍 Anderlecht
            📞 0470 12 34 56
            J'aime
            Commenter
            Partager
        """.trimIndent()
        val v = ListingParserEngine.parseFromTextHeuristic(post, "Partage Facebook").vehicle
        assertEquals("BMW", v.brand)
        assertTrue(v.model, v.model.contains("320", ignoreCase = true) || v.model.contains("Série 3", ignoreCase = true))
        assertEquals(2016, v.year)
        assertEquals(152_000, v.mileageKm)
        assertEquals("Diesel", v.fuel)
        assertEquals("Automatique", v.gearbox)
        assertEquals(12_500.0, v.askingPrice, 0.1)
        assertEquals("Anderlecht", v.location)
        assertEquals("BE", v.originCountry)
    }

    @Test
    fun `k notation prices and km`() {
        val v = ListingParserEngine.parseFromTextHeuristic("Golf 7 GTD 2017 180k km prix 12k5 à discuter").vehicle
        assertEquals("Volkswagen", v.brand)
        assertEquals(180_000, v.mileageKm)
        assertEquals(12_500.0, v.askingPrice, 0.1)
        assertEquals(12_000.0, ListingParserEngine.parsePrice("Audi A4 2015, 12k € net"), 0.1)
        assertEquals(0.0, ListingParserEngine.parsePrice("Audi A4 2015 150k km"), 0.1)
    }

    @Test
    fun `dutch marketplace format`() {
        val post = "Te koop: Volkswagen Polo 1.0 TSI\nBouwjaar 2019\n85.000 km\nHandgeschakeld\nVraagprijs € 11.250,-\nLocatie: Rotterdam\n95 pk"
        val v = ListingParserEngine.parseFromTextHeuristic(post, "Partage Facebook").vehicle
        assertEquals("Volkswagen", v.brand)
        assertEquals(2019, v.year)
        assertEquals(85_000, v.mileageKm)
        assertEquals("Manuelle", v.gearbox)
        assertEquals(11_250.0, v.askingPrice, 0.1)
        assertEquals("Rotterdam", v.location)
        assertEquals("NL", v.originCountry)
        assertEquals(95, v.powerHp)
    }

    @Test
    fun `marketplace title with nbsp price and kw power`() {
        val v = ListingParserEngine.parseFromTextHeuristic("12\u202F990\u00A0€ · 2018 Mercedes Classe C 220d · Liège\n110 kW, 98\u00A0000 km").vehicle
        assertEquals("Mercedes-Benz", v.brand)
        assertEquals(12_990.0, v.askingPrice, 0.1)
        assertEquals(98_000, v.mileageKm)
        assertEquals(149, v.powerHp)
        assertEquals("Diesel", v.fuel)
    }

    @Test
    fun `bva is not a dealer and prix neuf is ignored`() {
        val v = ListingParserEngine.parseFromTextHeuristic("Peugeot 3008 BVA 2020 particulier, 60 000 km, prix neuf 38 000 €, prix 19 900 €").vehicle
        assertEquals("PRIVATE", v.sellerType)
        assertEquals(19_900.0, v.askingPrice, 0.1)
        assertEquals("Automatique", v.gearbox)
    }

    @Test
    fun `group reader keeps the longer version of the same post`() {
        val short = "Audi A3 Sportback 2018 diesel 95 000 km 15 900 € … Voir plus"
        val long = "Audi A3 Sportback 2018 diesel 95 000 km 15 900 € carnet complet, 2 clés, CT ok, Car-Pass, à Namur, pas d'échange"
        val first = GroupReaderEngine.newAds(emptyMap(), listOf(short, "Salut tout le monde"))
        assertEquals(1, first.size)
        val captured = first.toMap()
        val second = GroupReaderEngine.newAds(captured, listOf(long))
        assertEquals(1, second.size)
        assertEquals(first.single().first, second.single().first)
        assertTrue(GroupReaderEngine.newAds(captured + second.toMap(), listOf(long)).isEmpty())
    }

    @Test
    fun `link only facebook shares are detected`() {
        assertTrue(GroupReaderEngine.isLinkOnly("https://www.facebook.com/share/p/1AbCdEf/"))
        assertTrue(GroupReaderEngine.isLinkOnly("Découvre cet article sur Marketplace https://www.facebook.com/marketplace/item/123456/"))
        assertFalse(GroupReaderEngine.isLinkOnly("BMW 320d 2016 12 500 € https://www.facebook.com/marketplace/item/123456/"))
        assertTrue(GroupReaderEngine.isFacebookUrl("https://m.facebook.com/groups/123"))
        assertTrue(GroupWatchEngine.isLikelyVehicleAd("Clio 4 2015 essence 12\u00A0500 €"))
    }

    @Test
    fun `spec chips are coloured by meaning`() {
        val listing = LiveWebListing(id = "x", title = "BMW 330e", brand = "BMW", model = "330e", year = 2024, mileageKm = 210_000, fuel = "Hybride", gearbox = "Automatique", powerHp = 292)
        val chips = ListingSpecHighlighter.chips(listing, currentYear = 2026).associate { it.text to it.tone }
        assertEquals(SpecTone.GOOD, chips["2024"])
        assertEquals(SpecTone.BAD, chips["210 000 km"])
        assertEquals(SpecTone.HYBRID, chips["Hybride"])
        assertEquals(SpecTone.AUTOMATIC, chips["Automatique"])
        assertEquals(SpecTone.POWER, chips["292 ch"])
        assertEquals(SpecTone.CAUTION, ListingSpecHighlighter.kmTone(80_000, 2025, 2026))
        assertEquals(SpecTone.BAD, ListingSpecHighlighter.euroTone(EuroNorm.EURO_4))
        assertEquals(SpecTone.GOOD, ListingSpecHighlighter.euroTone(EuroNorm.EURO_6D))
        assertEquals(SpecTone.BAD, ListingSpecHighlighter.yearTone(2008, 2026))
    }
}

class TelegramDiasporaFormatTest {
    @Test
    fun `ukrainian and russian labels are read`() {
        val ua = ListingParserEngine.parseFromTextHeuristic("Марка: Volkswagen Модель: Caddy\nРік: 2016\nПробіг: 210 000 км\n💶 Ціна: 6500.0\n📍 Nordhausen").vehicle
        assertEquals("Volkswagen", ua.brand)
        assertEquals(210_000, ua.mileageKm)
        assertEquals(6_500.0, ua.askingPrice, 0.1)
        val ru = ListingParserEngine.parseFromTextHeuristic("PEUGEOT 308 2015 💰 Ціна: €5.800 Пробіг: 303 тис.км").vehicle
        assertEquals(303_000, ru.mileageKm)
        assertEquals(5_800.0, ru.askingPrice, 0.1)
    }
}
