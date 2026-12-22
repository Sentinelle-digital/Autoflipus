package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.MarketCountry
import com.sentinelledigital.autoflip.domain.model.MarketComparable
import com.sentinelledigital.autoflip.domain.model.Vehicle
import org.json.JSONArray
import org.json.JSONObject

data class ParsedListingDraft(
    val vehicle: Vehicle,
    val detectedScamHints: List<String>,
    val extractionSource: String,
    /** True only when the value was really found in the text (never defaulted). */
    val hasYear: Boolean = true,
    val hasMileage: Boolean = true,
    val hasPrice: Boolean = true,
    val hasPower: Boolean = true,
    val hasFuel: Boolean = true,
    val hasGearbox: Boolean = true
)

object ListingParserEngine {

    /** Main cities of the six markets, used to fill the city of a pasted advert. */
    private val knownCities = listOf(
        "Bruxelles", "Brussel", "Anvers", "Antwerpen", "Gand", "Gent", "Charleroi", "Liège", "Liege", "Namur",
        "Mons", "Louvain", "Leuven", "Bruges", "Brugge", "Hasselt", "Malines", "Mechelen", "Wavre", "Arlon", "Tournai",
        "Luxembourg", "Esch-sur-Alzette", "Amsterdam", "Rotterdam", "Den Haag", "Utrecht", "Eindhoven", "Maastricht",
        "Paris", "Lille", "Lyon", "Marseille", "Strasbourg", "Metz", "Nancy", "Reims", "Bordeaux", "Toulouse", "Nantes",
        "Berlin", "Köln", "Koeln", "Cologne", "Aachen", "Aix-la-Chapelle", "Düsseldorf", "Dusseldorf", "Frankfurt",
        "Hamburg", "München", "Munich", "Stuttgart", "Madrid", "Barcelona", "Valencia", "Sevilla", "Málaga", "Malaga"
    )

    fun parseFromTextHeuristic(rawText: String, platformHint: String = "Annonce collée"): ParsedListingDraft {
        val text = rawText.trim()
        val lower = text.lowercase()

        val brands = listOf(
            "Volkswagen", "VW", "BMW", "Mercedes-Benz", "Mercedes", "Audi", "Porsche",
            "Peugeot", "Renault", "Citroën", "Dacia", "Opel", "Ford", "Toyota",
            "Volvo", "Škoda", "Skoda", "Seat", "Cupra", "Hyundai", "Kia", "Mini",
            "Nissan", "Mazda", "Fiat", "Alfa Romeo", "Tesla", "Land Rover", "Jeep",
            // Motorcycles, scooters & quads
            "Yamaha", "Honda", "Suzuki", "Kawasaki", "KTM", "Ducati", "Triumph",
            "Harley-Davidson", "Piaggio", "Vespa", "Aprilia", "Benelli", "Royal Enfield",
            "CFMOTO", "Kymco", "Peugeot Motocycles", "Can-Am", "Polaris",
            // Trucks, buses & heavy equipment
            "MAN", "Scania", "DAF", "Iveco", "Isuzu", "Fuso", "Renault Trucks",
            "Setra", "Neoplan", "Van Hool", "Solaris", "Caterpillar", "Komatsu",
            "Liebherr", "JCB", "Bobcat", "Volvo CE", "Claas", "Fendt", "John Deere",
            "New Holland", "Massey Ferguson", "Linde", "Jungheinrich", "Still", "Toyota Material Handling",
            // Motorhomes, caravans & trailers
            "Adria", "Hymer", "Bürstner", "Knaus", "Pilote", "Rapido", "Challenger",
            "Chausson", "Hobby", "Carthago", "Weinsberg", "Sunlight", "Carado", "Eriba",
            "Frankia", "Dethleffs", "Bavaria", "Humbaur", "Unsinn", "Böckmann",
            "Brian James", "Vlemmix", "Hapert"
        )
        val detectedBrandRaw = brands.firstOrNull { Regex("\\b${Regex.escape(it.lowercase())}\\b").containsMatchIn(lower) }
        val brand = when (detectedBrandRaw?.lowercase()) {
            "vw" -> "Volkswagen"
            "mercedes" -> "Mercedes-Benz"
            "skoda" -> "Škoda"
            null -> ""
            else -> detectedBrandRaw
        }

        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val modelGuess = if (brand.isNotBlank()) {
            firstLine.replace(Regex("(?i)\\b(vw|volkswagen|mercedes-benz|mercedes|bmw|audi|peugeot|renault|toyota|volvo|ford|opel|skoda|škoda|yamaha|honda|suzuki|kawasaki|ktm|ducati|triumph|harley-davidson|piaggio|vespa|aprilia|man|scania|daf|iveco|isuzu|fuso|caterpillar|komatsu|liebherr|jcb|bobcat|adria|hymer|bürstner|knaus|pilote|rapido|challenger|chausson|hobby|carthago|weinsberg|humbaur|unsinn|böckmann)\\b"), "")
                .trim()
                .split(" ", ",", "-", "|")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString(" ")
        } else ""

        val explicitYear = Regex(
            "(?:ann[eé]e|mise en circulation|first registration|erste zulassung|baujahr|bj|jaar|year)\\D{0,12}((?:19[8-9]|20[0-2])\\d)",
            RegexOption.IGNORE_CASE
        ).find(text)?.groupValues?.get(1)?.toIntOrNull()
        val monthYear = Regex("\\b(?:0[1-9]|1[0-2])/((?:19[8-9]|20[0-2])\\d)\\b").find(text)?.groupValues?.get(1)?.toIntOrNull()
        val looseYear = Regex("\\b(19[8-9]\\d|20[0-2]\\d)\\b").findAll(text).firstOrNull { m ->
            val after = text.substring(m.range.last + 1).trimStart().lowercase()
            !after.startsWith("km") && !after.startsWith("€") && !after.startsWith("eur")
        }?.groupValues?.get(1)?.toIntOrNull()
        val year = explicitYear ?: monthYear ?: looseYear ?: 0

        val kmRegex = Regex("(\\d{1,3}(?:[\\s.,']\\d{3})+|\\d{4,7})\\s*(?:km|kilom[eè]tres?|kilometer)\\b", RegexOption.IGNORE_CASE)
        val kmMatch = kmRegex.find(text)
        val km = kmMatch?.groupValues?.get(1)?.replace(Regex("[^\\d]"), "")?.toIntOrNull() ?: 0

        val priceNumber = "(\\d{1,3}(?:[\\s.,']\\d{3})+|\\d{3,7})"
        val priceBefore = Regex("$priceNumber\\s*(?:€|eur(?!\\w)|euros?|(?<=\\d)e\\b)", RegexOption.IGNORE_CASE).find(text)
        val priceAfter = Regex("(?:€|\\beur(?:os)?|prix|preis|prijs)\\s*$priceNumber", RegexOption.IGNORE_CASE).find(text)
        val askingPrice = (priceBefore ?: priceAfter)?.groupValues?.get(1)
            ?.replace(Regex("[^\\d]"), "")
            ?.toDoubleOrNull()
            ?.takeIf { it in 300.0..5_000_000.0 }
            ?: 0.0

        val powerMatch = Regex("\\b(\\d{2,4})\\s*(?:ch|cv|hp|ps)\\b", RegexOption.IGNORE_CASE).find(text)
        val powerHp = powerMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0

        val fuel = when {
            "hybride" in lower || "hybrid" in lower || "phev" in lower -> "Hybride"
            "électrique" in lower || "electrique" in lower || "electric" in lower -> "Électrique"
            "diesel" in lower || "tdi" in lower || "hdi" in lower || "dci" in lower || "cdi" in lower -> "Diesel"
            "essence" in lower || "tsi" in lower || "tfsi" in lower || "benzin" in lower || "petrol" in lower -> "Essence"
            else -> ""
        }

        val gearbox = when {
            "automatique" in lower || "dsg" in lower || "s-tronic" in lower || "tiptronic" in lower || "bva" in lower || "automaat" in lower || "automatik" in lower -> "Automatique"
            "manuelle" in lower || "bvm" in lower || "schaltgetriebe" in lower || "handgeschakeld" in lower -> "Manuelle"
            else -> ""
        }

        val euro = Regex("\\bEuro\\s*([1-6][a-zA-Z]?)\\b", RegexOption.IGNORE_CASE).find(text)?.let {
            "Euro ${it.groupValues[1].lowercase()}"
        } ?: ""

        val vinMatch = Regex("\\b([A-HJ-NPR-Z0-9]{17})\\b").find(text.uppercase())
        val vin = vinMatch?.groupValues?.get(1) ?: ""

        val originCountry = when {
            "mobile.de" in lower || "deutschland" in lower || "allemagne" in lower || "aachen" in lower || "köln" in lower || "münchen" in lower -> "DE"
            "leboncoin" in lower || "france" in lower || "lille" in lower || "paris" in lower -> "FR"
            "2ememain" in lower || "car-pass" in lower || "bruxelles" in lower || "liège" in lower || "antwerpen" in lower || "gent" in lower || "belgique" in lower -> "BE"
            else -> "BE"
        }

        val sellerType = when {
            "garage" in lower || "gmbh" in lower || "autohaus" in lower || "srl" in lower || "bv" in lower || "professionnel" in lower -> "DEALER"
            "particulier" in lower || "privat" in lower -> "PRIVATE"
            else -> "UNKNOWN"
        }

        val knownEquipment = listOf(
            "CarPlay", "Android Auto", "LED", "Matrix", "GPS", "Caméra de recul",
            "Toit panoramique", "Cuir", "Sièges chauffants", "Attelage", "Régulateur adaptatif",
            "Car-Pass", "Historique complet", "4x4"
        ).filter { it.lowercase() in lower }

        val missing = buildList {
            if (brand.isBlank()) add("Marque")
            if (modelGuess.isBlank()) add("Modèle")
            if (year == 0) add("Année")
            if (km == 0) add("Kilométrage")
            if (fuel.isBlank()) add("Carburant")
            if (gearbox.isBlank()) add("Boîte de vitesse")
            if (powerHp == 0) add("Puissance (ch)")
            if (euro.isBlank()) add("Norme Euro")
            if (askingPrice == 0.0) add("Prix demandé")
            if (vin.isBlank()) add("VIN (17 caractères)")
        }

        val sellerPhone = extractPhoneFallback(text)
        val city = knownCities.firstOrNull { c ->
            Regex("(?<![\\p{L}])${Regex.escape(c)}(?![\\p{L}])", RegexOption.IGNORE_CASE).containsMatchIn(text)
        }.orEmpty()

        val vehicle = Vehicle(
            brand = brand.ifBlank { "À préciser" },
            model = modelGuess.ifBlank { "À préciser" },
            year = if (year in 1950..2035) year else 2020,
            mileageKm = km,
            fuel = fuel.ifBlank { "À vérifier" },
            powerHp = powerHp,
            gearbox = gearbox.ifBlank { "À vérifier" },
            euroStandard = euro.ifBlank { "Inconnue" },
            originCountry = originCountry,
            sellerType = sellerType,
            askingPrice = askingPrice,
            negotiatedPrice = (askingPrice * 0.94).toInt().toDouble(),
            vin = vin,
            sourcePlatform = platformHint,
            sellerPhone = sellerPhone,
            location = city,
            equipment = knownEquipment,
            missingFields = missing
        )

        return ParsedListingDraft(
            vehicle = vehicle,
            detectedScamHints = emptyList(),
            extractionSource = "Analyse locale structurée",
            hasYear = year in 1950..2035,
            hasMileage = km > 0,
            hasPrice = askingPrice > 0.0,
            hasPower = powerHp > 0,
            hasFuel = fuel.isNotBlank(),
            hasGearbox = gearbox.isNotBlank()
        )
    }

    fun parseVehiclesFromJsonOrCsv(rawContent: String): List<Vehicle> {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return emptyList()
        return if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            parseVehiclesFromJson(trimmed)
        } else {
            parseVehiclesFromCsv(trimmed)
        }
    }

    private fun parseVehiclesFromJson(rawJson: String): List<Vehicle> {
        val objects = mutableListOf<JSONObject>()
        if (rawJson.startsWith("[")) {
            val arr = JSONArray(rawJson)
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { objects += it }
            }
        } else {
            val obj = JSONObject(rawJson)
            val listArr = obj.optJSONArray("vehicles") ?: obj.optJSONArray("listings") ?: obj.optJSONArray("items")
            if (listArr != null) {
                for (i in 0 until listArr.length()) {
                    listArr.optJSONObject(i)?.let { objects += it }
                }
            } else {
                objects += obj
            }
        }

        return objects.mapNotNull { obj ->
            val brand = obj.optString("brand", obj.optString("marque", "")).trim()
            val model = obj.optString("model", obj.optString("modele", "")).trim()
            if (brand.isBlank() && model.isBlank()) return@mapNotNull null
            val price = obj.optDouble("askingPrice", obj.optDouble("price", obj.optDouble("prix", 0.0)))
                .let { if (it.isNaN()) 0.0 else it }
            val year = obj.optInt("year", obj.optInt("annee", 2020))
            val km = obj.optInt("mileageKm", obj.optInt("mileage", obj.optInt("km", 0)))
            val fuel = obj.optString("fuel", obj.optString("carburant", "À vérifier"))
            val gearbox = obj.optString("gearbox", obj.optString("boite", "À vérifier"))
            val euro = obj.optString("euroStandard", obj.optString("euro", "Inconnue"))
            val origin = obj.optString("originCountry", obj.optString("country", obj.optString("pays", "BE"))).uppercase()
            val location = obj.optString("location", obj.optString("ville", ""))
            val vin = obj.optString("vin", "")
            val platform = obj.optString("sourcePlatform", obj.optString("source", "Import JSON"))

            Vehicle(
                brand = brand.ifBlank { "Inconnu" },
                model = model.ifBlank { "Modèle" },
                version = obj.optString("version", ""),
                year = year.coerceIn(1950, 2035),
                mileageKm = km.coerceAtLeast(0),
                fuel = fuel.ifBlank { "À vérifier" },
                powerHp = obj.optInt("powerHp", obj.optInt("power", 0)),
                gearbox = gearbox,
                euroStandard = euro,
                originCountry = MarketCountry.normalizeOrigin(origin),
                location = location,
                askingPrice = price.coerceAtLeast(0.0),
                negotiatedPrice = (price * 0.94).coerceAtLeast(0.0),
                vin = vin,
                sourcePlatform = platform,
                listingUrl = obj.optString("url", obj.optString("listingUrl", "")),
                sellerPhone = obj.optString("sellerPhone", obj.optString("phone", obj.optString("telephone", "")))
            )
        }
    }

    private fun parseVehiclesFromCsv(rawCsv: String): List<Vehicle> {
        val lines = rawCsv.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.size < 2) return emptyList()
        val delimiter = if (lines.first().count { it == ';' } >= lines.first().count { it == ',' }) ';' else ','
        val headers = splitCsvLine(lines.first(), delimiter).map { it.lowercase().trim() }

        return lines.drop(1).mapNotNull { row ->
            val cols = splitCsvLine(row, delimiter)
            if (cols.isEmpty()) return@mapNotNull null
            fun col(vararg names: String): String {
                val idx = headers.indexOfFirst { h -> names.any { n -> n in h } }
                return if (idx in cols.indices) cols[idx].trim() else ""
            }

            val brand = col("brand", "marque", "make")
            val model = col("model", "modele", "modèle")
            if (brand.isBlank() && model.isBlank()) return@mapNotNull null
            val year = col("year", "annee", "année").toIntOrNull() ?: 2020
            val km = col("km", "mileage", "kilometrage").replace(Regex("[^\\d]"), "").toIntOrNull() ?: 0
            val price = col("price", "prix").replace(Regex("[^\\d.]"), "").toDoubleOrNull() ?: 0.0
            val origin = col("country", "pays", "origin").uppercase()

            Vehicle(
                brand = brand.ifBlank { "Inconnu" },
                model = model.ifBlank { "Modèle" },
                version = col("version", "trim"),
                year = year.coerceIn(1950, 2035),
                mileageKm = km,
                fuel = col("fuel", "carburant").ifBlank { "À vérifier" },
                powerHp = col("power", "puissance", "hp", "ch").replace(Regex("[^\\d]"), "").toIntOrNull() ?: 0,
                gearbox = col("gearbox", "boite", "boîte").ifBlank { "À vérifier" },
                euroStandard = col("euro").ifBlank { "Inconnue" },
                originCountry = MarketCountry.normalizeOrigin(origin, fallback = "BE"),
                location = col("location", "ville", "city"),
                askingPrice = price,
                negotiatedPrice = price * 0.94,
                vin = col("vin"),
                sourcePlatform = col("source", "platform").ifBlank { "Import CSV" },
                listingUrl = col("url", "link"),
                sellerPhone = col("phone", "tel", "telephone", "whatsapp")
            )
        }
    }

    fun parseComparablesFromCsvOrJson(
        rawContent: String,
        vehicleId: String,
        defaultMarket: String,
        todayIso: String
    ): List<MarketComparable> {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            val arr = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONArray().apply { put(JSONObject(trimmed)) }
            return (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val price = obj.optDouble("price", obj.optDouble("prix", 0.0))
                if (price.isNaN() || price <= 0.0) return@mapNotNull null
                MarketComparable(
                    vehicleId = vehicleId,
                    market = obj.optString("market", defaultMarket).uppercase().let { if (it in MarketCountry.SUPPORTED_CODES) it else defaultMarket },
                    title = obj.optString("title", obj.optString("titre", "Comparable importé")).take(160),
                    year = obj.optInt("year", obj.optInt("annee", 2020)).coerceIn(1950, 2035),
                    mileageKm = obj.optInt("mileageKm", obj.optInt("km", 0)).coerceAtLeast(0),
                    price = price,
                    sourceName = obj.optString("sourceName", obj.optString("source", "Import JSON")).take(100),
                    sourceUrl = obj.optString("url", ""),
                    region = obj.optString("region", ""),
                    importedDate = obj.optString("importedDate", todayIso).ifBlank { todayIso }
                )
            }
        }

        val lines = trimmed.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.size < 2) return emptyList()
        val delimiter = if (lines.first().count { it == ';' } >= lines.first().count { it == ',' }) ';' else ','
        val headers = splitCsvLine(lines.first(), delimiter).map { it.lowercase().trim() }

        return lines.drop(1).mapNotNull { row ->
            val cols = splitCsvLine(row, delimiter)
            fun col(vararg names: String): String {
                val idx = headers.indexOfFirst { h -> names.any { n -> n in h } }
                return if (idx in cols.indices) cols[idx].trim() else ""
            }
            val price = col("price", "prix").replace(Regex("[^\\d.]"), "").toDoubleOrNull() ?: 0.0
            if (price <= 0.0) return@mapNotNull null
            val mkt = col("market", "pays", "country").uppercase().let { if (it in MarketCountry.SUPPORTED_CODES) it else defaultMarket }
            MarketComparable(
                vehicleId = vehicleId,
                market = mkt,
                title = col("title", "titre", "model", "modele").ifBlank { "Comparable CSV" }.take(160),
                year = col("year", "annee").toIntOrNull()?.coerceIn(1950, 2035) ?: 2020,
                mileageKm = col("km", "mileage").replace(Regex("[^\\d]"), "").toIntOrNull() ?: 0,
                price = price,
                sourceName = col("source", "platform").ifBlank { "Import CSV utilisateur" }.take(100),
                sourceUrl = col("url", "link"),
                region = col("region", "ville"),
                importedDate = todayIso
            )
        }
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == delimiter && !inQuotes -> {
                    result += current.toString()
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        result += current.toString()
        return result
    }

    private fun extractPhoneFallback(text: String): String {
        val m = Regex("""(?<!\d)(\+(?:32|33|49|31|352)[\s.\-/]?(?:\(0\)[\s.\-/]?)?[1-9](?:[\s.\-/]?\d){7,10}|04\d{2}(?:[\s.\-/]?\d{2}){3}|0[67](?:[\s.\-/]?\d{2}){4}|01[567]\d[\s.\-/]?\d{7,9})(?!\s*(?:km|€|eur))""", RegexOption.IGNORE_CASE)
            .find(text) ?: return ""
        val raw = m.value.trim()
        val hasPlus = raw.startsWith("+")
        val digits = raw.filter(Char::isDigit)
        if (digits.length !in 9..14) return ""
        return if (hasPlus) "+$digits" else digits
    }
}
