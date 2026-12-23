package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.marketplace.EuroNorm
import com.sentinelledigital.autoflip.domain.marketplace.EuroNormEngine
import com.sentinelledigital.autoflip.domain.marketplace.EuroNormEstimate
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import java.util.Calendar
import java.util.Locale

/** Meaning of a spec chip; the UI maps each tone to one colour. */
enum class SpecTone { GOOD, NEUTRAL, CAUTION, BAD, ELECTRIC, HYBRID, DIESEL, PETROL, GAS, AUTOMATIC, MANUAL, POWER }

data class SpecChip(val text: String, val tone: SpecTone)

/**
 * Turns the key facts of an advert (year, km, fuel, gearbox, Euro norm, power) into coloured
 * chips: green = good for resale, amber = check it, red = a real brake (old, high km, LEZ).
 */
object ListingSpecHighlighter {

    fun chips(
        listing: LiveWebListing,
        euro: EuroNormEstimate = EuroNormEngine.infer(listing),
        currentYear: Int = Calendar.getInstance().get(Calendar.YEAR)
    ): List<SpecChip> = buildList {
        // Mileage first and always shown: a missing figure is a question to ask the seller.
        val km = mileageOf(listing)
        if (km > 0) {
            add(SpecChip("${ProfitabilityEngine.formatEuroInt(km.toDouble())} km", kmTone(km, listing.year, currentYear)))
        } else {
            add(SpecChip("Km ?", SpecTone.CAUTION))
        }
        if (listing.year > 1990) add(SpecChip(listing.year.toString(), yearTone(listing.year, currentYear)))
        fuelTone(listing.fuel)?.let { add(SpecChip(listing.fuel, it)) }
        gearboxTone(listing.gearbox)?.let { add(SpecChip(listing.gearbox, it)) }
        if (listing.powerHp >= 60) {
            add(SpecChip("${listing.powerHp} ch", if (listing.powerHp >= 250) SpecTone.POWER else SpecTone.NEUTRAL))
        }
        if (euro.norm != EuroNorm.INCONNUE) add(SpecChip(EuroNormEngine.label(euro), euroTone(euro.norm)))
    }

    /** Mileage of the listing, or the one written in its title / description when the site gave none. */
    fun mileageOf(listing: LiveWebListing): Int =
        listing.mileageKm.takeIf { it > 0 }
            ?: ListingParserEngine.parseKm("${listing.title} ${listing.version} ${listing.summary}")

    /** Same listing with its mileage filled from the text when the site left it empty. */
    fun withTextMileage(listing: LiveWebListing): LiveWebListing =
        if (listing.mileageKm > 0) listing else mileageOf(listing).let { km -> if (km > 0) listing.copy(mileageKm = km) else listing }

    fun yearTone(year: Int, currentYear: Int): SpecTone {
        val age = currentYear - year
        return when {
            age <= 3 -> SpecTone.GOOD
            age <= 8 -> SpecTone.NEUTRAL
            age <= 14 -> SpecTone.CAUTION
            else -> SpecTone.BAD
        }
    }

    fun kmTone(km: Int, year: Int, currentYear: Int): SpecTone {
        val base = when {
            km < 50_000 -> SpecTone.GOOD
            km < 130_000 -> SpecTone.NEUTRAL
            km < 200_000 -> SpecTone.CAUTION
            else -> SpecTone.BAD
        }
        // A young car that already ran a lot (taxi, rental, long distance) is worth a check.
        val age = (currentYear - year).coerceAtLeast(1)
        val perYear = if (year > 1990) km / age else 0
        return if (perYear > 35_000 && base.ordinal < SpecTone.CAUTION.ordinal) SpecTone.CAUTION else base
    }

    fun euroTone(norm: EuroNorm): SpecTone = when {
        norm.rank >= EuroNorm.EURO_6.rank -> SpecTone.GOOD
        norm == EuroNorm.EURO_5 -> SpecTone.CAUTION
        else -> SpecTone.BAD
    }

    fun fuelTone(fuel: String): SpecTone? {
        val f = fuel.lowercase(Locale.ROOT)
        return when {
            f.isBlank() || "vérifier" in f -> null
            "électrique" in f || "electrique" in f || "electric" in f || "elektr" in f -> SpecTone.ELECTRIC
            "hybride" in f || "hybrid" in f -> SpecTone.HYBRID
            "diesel" in f -> SpecTone.DIESEL
            "gpl" in f || "lpg" in f || "cng" in f || "gnc" in f || "gaz" in f -> SpecTone.GAS
            else -> SpecTone.PETROL
        }
    }

    fun gearboxTone(gearbox: String): SpecTone? {
        val g = gearbox.lowercase(Locale.ROOT)
        return when {
            g.isBlank() || "vérifier" in g -> null
            "auto" in g -> SpecTone.AUTOMATIC
            else -> SpecTone.MANUAL
        }
    }
}
