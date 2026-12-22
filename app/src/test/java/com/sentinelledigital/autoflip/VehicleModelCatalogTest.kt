package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.DescriptionHighlights
import com.sentinelledigital.autoflip.domain.engine.SourcingCriteriaParser
import com.sentinelledigital.autoflip.domain.engine.VehicleModelCatalog
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleModelCatalogTest {

    private fun listing(title: String, brand: String = "Audi", model: String = "") =
        LiveWebListing(id = title, title = title, brand = brand, model = model)

    @Test
    fun rs3SearchKeepsOnlyRs3Listings() {
        val criteria = SourcingCriteriaParser.parse("RS3")
        assertEquals(listOf("RS3"), criteria.models)
        val kept = listOf(
            listing("Audi RS3 Sportback 2.5 TFSI"),
            listing("Audi RS 3 Berline quattro"),
            listing("Audi A3 Sportback 35 TFSI"),
            listing("Audi S3 2.0 TFSI"),
            listing("Audi RS4 Avant")
        ).filter { SourcingCriteriaParser.matches(it, criteria) }.map { it.title }
        assertEquals(listOf("Audi RS3 Sportback 2.5 TFSI", "Audi RS 3 Berline quattro"), kept)
    }

    @Test
    fun brandAndModelBothFiltered() {
        val criteria = SourcingCriteriaParser.parse("bmw x5 diesel")
        assertEquals("Bmw", criteria.brand)
        assertEquals(listOf("X5"), criteria.models)
        assertTrue(SourcingCriteriaParser.matches(listing("BMW X5 xDrive30d", "BMW"), criteria))
        assertFalse(SourcingCriteriaParser.matches(listing("BMW X3 xDrive20d", "BMW"), criteria))
        assertFalse(SourcingCriteriaParser.matches(listing("BMW X5M Competition", "BMW"), criteria))
    }

    @Test
    fun mostSpecificModelWins() {
        assertEquals(listOf("Golf GTI"), VehicleModelCatalog.findModels("VW Golf GTI"))
        assertEquals(listOf("A3 Sportback"), VehicleModelCatalog.findModels("Audi A3 Sportback"))
        val criteria = SourcingCriteriaParser.parse("Audi A3 Sportback")
        assertTrue(SourcingCriteriaParser.matches(listing("Audi A3 35 TFSI Sportback S line"), criteria))
        assertFalse(SourcingCriteriaParser.matches(listing("Audi A3 Berline"), criteria))
    }

    @Test
    fun mercedesAliasMatchesBrand() {
        val criteria = SourcingCriteriaParser.parse("mercedes classe c")
        assertEquals(listOf("Classe C"), criteria.models)
        assertTrue(SourcingCriteriaParser.matches(listing("Mercedes Classe C 220d", "Mercedes"), criteria))
        assertFalse(SourcingCriteriaParser.matches(listing("Mercedes Classe A 180", "Mercedes"), criteria))
    }

    @Test
    fun queryWithoutKnownModelKeepsEverything() {
        val criteria = SourcingCriteriaParser.parse("voiture pas chère")
        assertTrue(criteria.models.isEmpty())
        assertTrue(SourcingCriteriaParser.matches(listing("Peugeot 208", "Peugeot"), criteria))
    }

    @Test
    fun suggestionsPrepareModelsForBrand() {
        val audi = VehicleModelCatalog.suggestions("Audi")
        assertTrue(audi.containsAll(listOf("Audi A1", "Audi A3", "Audi Q2")))
        assertTrue(VehicleModelCatalog.suggestions("Audi", limit = 100).containsAll(listOf("Audi RS3", "Audi Q7")))
        assertTrue(VehicleModelCatalog.suggestions("bmw").contains("BMW X5") ||
            VehicleModelCatalog.suggestions("bmw", limit = 100).contains("BMW X5"))
        assertEquals(listOf("Audi RS3", "Audi RS4", "Audi RS5", "Audi RS6", "Audi RS7", "Audi RS Q3", "Audi RS Q8"),
            VehicleModelCatalog.suggestions("Audi RS"))
        assertTrue(VehicleModelCatalog.suggestions("Au").contains("Audi"))
        assertTrue(VehicleModelCatalog.suggestions("rs3").contains("Audi RS3"))
        assertTrue(VehicleModelCatalog.suggestions("Audi RS3").isEmpty())
    }

    @Test
    fun rangeNamesCoverTheirVersions() {
        val serie3 = SourcingCriteriaParser.parse("BMW Série 3")
        listOf("BMW 320d Touring", "BMW 330 i M Sport", "BMW M340i xDrive", "BMW 3er Limousine", "BMW 3 Series 318d")
            .forEach { assertTrue(it, SourcingCriteriaParser.matches(listing(it, "BMW"), serie3)) }
        listOf("BMW 520d Touring", "BMW X3 150 ch", "BMW 118i")
            .forEach { assertFalse(it, SourcingCriteriaParser.matches(listing(it, "BMW"), serie3)) }
        val classeC = SourcingCriteriaParser.parse("Mercedes Classe C")
        assertTrue(SourcingCriteriaParser.matches(listing("Mercedes C220d AMG Line", "Mercedes"), classeC))
        assertTrue(SourcingCriteriaParser.matches(listing("Mercedes-Benz C 200 Break", "Mercedes-Benz"), classeC))
        assertTrue(SourcingCriteriaParser.matches(listing("Mercedes C-Klasse T-Modell", "Mercedes"), classeC))
        assertFalse(SourcingCriteriaParser.matches(listing("Mercedes E220d", "Mercedes"), classeC))
    }

    @Test
    fun descriptionHighlightsReadNegations() {
        val labels = DescriptionHighlights.extract(
            "Première main, carnet d'entretien complet, jamais accidentée, non fumeur."
        ).map { it.label }
        assertTrue(labels.containsAll(listOf("1er propriétaire", "Carnet d'entretien", "Jamais accidentée", "Non fumeur")))
        assertFalse("Accidentée" in labels)
        val warnings = DescriptionHighlights.extract("Vendu en l'état, moteur HS, pour export").filter { !it.positive }
        assertEquals(setOf("À réparer", "Export uniquement", "Sans contrôle technique"), warnings.map { it.label }.toSet())
    }
}
