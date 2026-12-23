package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.catalog.VehicleCatalog
import com.sentinelledigital.autoflip.domain.engine.SourcingCriteriaParser
import com.sentinelledigital.autoflip.domain.engine.VehicleModelCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.AfterClass
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

class VehicleCatalogTest {
    companion object {
        @BeforeClass
        @JvmStatic
        fun loadCatalog() {
            val file = listOf("src/main/assets/vehicle_catalog.json", "app/src/main/assets/vehicle_catalog.json")
                .map(::File).first { it.exists() }
            VehicleCatalog.load(file.readText())
        }

        @AfterClass
        @JvmStatic
        fun unloadCatalog() = VehicleCatalog.clear()
    }

    @Test
    fun catalogueIsBigAndClean() {
        assertTrue(VehicleCatalog.brands.size >= 80)
        assertTrue(VehicleCatalog.modelCount >= 1000)
        VehicleCatalog.brands.forEach { brand ->
            brand.models.forEach { model ->
                assertTrue("${brand.brand} ${model.name}", model.generations.isNotEmpty())
                model.generations.forEach { gen ->
                    assertTrue("${brand.brand} ${model.name} ${gen.name}", gen.from in 1900..2027)
                    assertTrue("${brand.brand} ${model.name} ${gen.name}", gen.to == null || gen.to!! >= gen.from)
                }
            }
        }
    }

    @Test
    fun pickerFindsBrandsModelsAndGenerations() {
        val vw = VehicleCatalog.searchBrands("volks").first()
        assertEquals("Volkswagen", vw.brand)
        val golf = VehicleCatalog.modelsOf(vw, "golf").first { it.name == "Golf" }
        assertTrue(golf.generations.size >= 6)
        val golf7 = golf.generations.first { it.from in 2012..2013 }
        assertTrue(golf7.euro.any { it.startsWith("Euro 6") } || golf7.euro.contains("Euro 5"))
        // A model typed without its brand, and an alias.
        assertEquals("Volkswagen", VehicleCatalog.searchModels("golf").first().first.brand)
        assertNotNull(VehicleCatalog.findBrand("VW"))
    }

    @Test
    fun electricGenerationsAreZeroEmission() {
        val tesla = VehicleCatalog.findBrand("Tesla") ?: return // world brands may be merged later
        tesla.models.flatMap { it.generations }.forEach { assertEquals(listOf("Zéro émission"), it.euro) }
    }

    @Test
    fun searchRecognisesCatalogueModels() {
        // A brand outside the old hand-written list is now known, with its models.
        assertEquals("Alpine", SourcingCriteriaParser.parse("Alpine A110").brand)
        assertTrue(VehicleModelCatalog.suggestions("Lamborghini").any { it.startsWith("Lamborghini ") })
        assertTrue(VehicleModelCatalog.suggestions("Peugeot 30").any { it == "Peugeot 308" })
        // Exact model filter still works with the bigger catalogue.
        assertEquals(listOf("RS3"), VehicleModelCatalog.findModels("Audi RS3"))
    }
}
