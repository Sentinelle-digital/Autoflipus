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

    /** Facebook / Marketplace interface lines copied with the post, never part of the advert. */
    private val socialNoise = Regex(
        "^(?:facebook|marketplace|voir (?:la traduction|plus|moins)|see (?:translation|more)|vertaling bekijken|meer weergeven|" +
            "j'aime|like|commenter|comment|partager|share|delen|envoyer(?: un message)?|send message|bericht sturen|" +
            "répondre|reply|sponsorisé|sponsored|public|publique|·|suivre|follow|enregistrer|save|" +
            "\\d+\\s*(?:j'aime|likes?|commentaires?|comments?|partages?|shares?)|" +
            "(?:il y a|ago|geleden)\\b.*|\\d+\\s*(?:min|h|j|d|u|w|sem)\\.?)$",
        RegexOption.IGNORE_CASE
    )

    /**
     * Cleans a shared or pasted advert: non-breaking spaces (Facebook uses them in prices),
     * emojis used as bullets, interface lines ("J'aime", "Voir plus"...).
     */
    fun normalizeAdText(raw: String): String = raw
        .replace(Regex("[\u00A0\u202F\u2007\u2009]"), " ")
        .replace("\u200B", "")
        .lineSequence()
        .map { line ->
            line.replace(Regex("[\\p{So}\\p{Cn}\\x{FE0F}\\x{200D}\\x{20E3}]|[\\x{1F000}-\\x{1FAFF}]"), " ")
                .replace(Regex("[ \\t]{2,}"), " ")
                .trim()
        }
        .filterNot { it.isBlank() || socialNoise.matches(it) }
        .joinToString("\n")

    /** "📍 Anderlecht", "Lieu : Gent", "Locatie: Rotterdam", Marketplace "· Bruxelles, Belgique". */
    private val locationLine = Regex(
        "(?:📍|(?:^|\\n)\\s*(?:lieu|localisation|localité|ville|adresse|locatie|plaats|standort|ort|ubicaci[oó]n|location)\\s*[:\\-])\\s*([\\p{L}][\\p{L} '\\-]{1,40})",
        RegexOption.IGNORE_CASE
    )

    fun parseFromTextHeuristic(rawText: String, platformHint: String = "Annonce collée"): ParsedListingDraft {
        val explicitLocation = locationLine.find(rawText.replace(Regex("[\\u00A0\\u202F]"), " "))
            ?.groupValues?.get(1)?.trim()?.trimEnd('-', ' ').orEmpty()
        val text = normalizeAdText(rawText).trim()
        val lower = text.lowercase()

        val brands = listOf(
            "Volkswagen", "VW", "BMW", "Mercedes-Benz", "Mercedes", "Audi", "Porsche",
            "Peugeot", "Renault", "Citroën", "Dacia", "Opel", "Ford", "Toyota",
            "Volvo", "Škoda", "Skoda", "Seat", "Cupra", "Hyundai", "Kia", "Mini",
            "Nissan", "Mazda", "Fiat", "Alfa Romeo", "Tesla", "Land Rover", "Range Rover", "Jeep",
            "Lexus", "Jaguar", "Smart", "Mitsubishi", "Subaru", "Chevrolet", "Chrysler", "Dodge", "DS",
            "Lancia", "Saab", "SsangYong", "MG", "BYD", "Polestar", "Maserati", "Ferrari", "Lamborghini",
            "Bentley", "Rolls-Royce", "Aston Martin", "Infiniti", "Alpine", "Abarth", "Lynk & Co", "Merco", "Benz",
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
        val modelOnly = if (detectedBrandRaw == null) VehicleModelCatalog.brandOfModel(text) else null
        val brand = when (detectedBrandRaw?.lowercase()) {
            "vw" -> "Volkswagen"
            "mercedes", "merco", "benz" -> "Mercedes-Benz"
            "skoda" -> "Škoda"
            "range rover" -> "Land Rover"
            null -> modelOnly?.first?.name.orEmpty()
            else -> detectedBrandRaw
        }
        val catalogModel = VehicleModelCatalog.findBrand(brand)?.let { VehicleModelCatalog.findModels(text, it).firstOrNull() }
            ?: modelOnly?.second
        // The line naming the brand is the title, even when the post starts with "À VENDRE".
        val brandLine = text.lineSequence().map { it.trim() }.firstOrNull { line ->
            brand.isNotBlank() && (detectedBrandRaw ?: brand).let { b -> Regex("(?i)\\b${Regex.escape(b)}\\b").containsMatchIn(line) }
        }
        val firstLine = brandLine ?: text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val modelGuess = if (catalogModel != null) catalogModel else if (brand.isNotBlank()) {
            firstLine.replace(Regex("(?i)\\b(vw|volkswagen|mercedes-benz|mercedes|bmw|audi|peugeot|renault|toyota|volvo|ford|opel|skoda|škoda|yamaha|honda|suzuki|kawasaki|ktm|ducati|triumph|harley-davidson|piaggio|vespa|aprilia|man|scania|daf|iveco|isuzu|fuso|caterpillar|komatsu|liebherr|jcb|bobcat|adria|hymer|bürstner|knaus|pilote|rapido|challenger|chausson|hobby|carthago|weinsberg|humbaur|unsinn|böckmann)\\b"), "")
                .trim()
                .split(" ", ",", "-", "|", ":", "/")
                .filter { it.isNotBlank() && !Regex("(?i)(?:à|a|te|zu)?vendre|koop|verkaufe|for|sale|\\d{4}|\\d+(?:km|€)?").matches(it) }
                .take(2)
                .joinToString(" ")
        } else ""

        val explicitYear = Regex(
            "\\b(?:ann[eé]e|mise en circulation|mec|immat\\w*|1[eè]re immat\\w*|first registration|erste zulassung|ez|baujahr|bj|bouwjaar|jaar|inschrijving|year|a[nñ]o)\\D{0,12}((?:19[8-9]|20[0-3])\\d)",
            RegexOption.IGNORE_CASE
        ).find(text)?.groupValues?.get(1)?.toIntOrNull()
        val monthYear = Regex("\\b(?:0[1-9]|1[0-2])/((?:19[8-9]|20[0-2])\\d)\\b").find(text)?.groupValues?.get(1)?.toIntOrNull()
        val looseYear = Regex("\\b(19[8-9]\\d|20[0-2]\\d)\\b").findAll(text).firstOrNull { m ->
            val after = text.substring(m.range.last + 1).trimStart().lowercase()
            !after.startsWith("km") && !after.startsWith("€") && !after.startsWith("eur")
        }?.groupValues?.get(1)?.toIntOrNull()
        val year = explicitYear ?: monthYear ?: looseYear ?: 0

        val km = parseKm(text)

        val askingPrice = parsePrice(text)

        val powerMatch = Regex("\\b(\\d{2,4})\\s*(?:ch|cv|hp|ps|pk)\\b", RegexOption.IGNORE_CASE).find(text)
        val kwMatch = Regex("\\b(\\d{2,3})\\s*kw\\b", RegexOption.IGNORE_CASE).find(text)
        val powerHp = powerMatch?.groupValues?.get(1)?.toIntOrNull()
            ?: kwMatch?.groupValues?.get(1)?.toIntOrNull()?.let { (it * 1.36).toInt() }
            ?: 0

        val fuel = when {
            "hybride" in lower || "hybrid" in lower || "phev" in lower -> "Hybride"
            "électrique" in lower || "electrique" in lower || "electric" in lower || "elektrisch" in lower || "elektro" in lower || "100% ev" in lower -> "Électrique"
            "lpg" in lower || "gpl" in lower || "cng" in lower -> "GPL / GNC"
            "diesel" in lower || "gasoil" in lower || "tdi" in lower || "hdi" in lower || "dci" in lower || "cdi" in lower ||
                "crdi" in lower || "bluehdi" in lower || "jtd" in lower || Regex("\\b\\d{3}\\s?d\\b|\\bd4d\\b|\\b\\d\\.\\d\\s?d\\b").containsMatchIn(lower) -> "Diesel"
            "essence" in lower || "tsi" in lower || "tfsi" in lower || "benzin" in lower || "petrol" in lower ||
                "puretech" in lower || "tce" in lower || "ecoboost" in lower || "gasolina" in lower || Regex("\\b\\d{3}\\s?i\\b").containsMatchIn(lower) -> "Essence"
            else -> ""
        }

        val gearbox = when {
            "automatique" in lower || "dsg" in lower || "s-tronic" in lower || "s tronic" in lower || "tiptronic" in lower || "bva" in lower ||
                "automaat" in lower || "automatik" in lower || "automatic" in lower || "boite auto" in lower || "boîte auto" in lower ||
                "bv auto" in lower || "steptronic" in lower || "pdk" in lower || "edc" in lower || "eat8" in lower || "eat6" in lower ||
                "multitronic" in lower || "cvt" in lower || "dct" in lower || Regex("\\b\\dg-?tronic\\b").containsMatchIn(lower) -> "Automatique"
            "manuelle" in lower || "manuel" in lower || "manual" in lower || "bvm" in lower || "schaltgetriebe" in lower || "schalter" in lower ||
                "handgeschakeld" in lower || "geschakeld" in lower || "handbak" in lower || "manueel" in lower -> "Manuelle"
            else -> ""
        }

        val euro = Regex("\\bEuro\\s*([1-6][a-zA-Z]?)\\b", RegexOption.IGNORE_CASE).find(text)?.let {
            "Euro ${it.groupValues[1].lowercase()}"
        } ?: ""

        val vinMatch = Regex("\\b([A-HJ-NPR-Z0-9]{17})\\b").find(text.uppercase())
        val vin = vinMatch?.groupValues?.get(1) ?: ""

        val originCountry = originCountryOf(lower, "$explicitLocation ${knownCities.firstOrNull { c -> Regex("(?<![\\p{L}])${Regex.escape(c)}(?![\\p{L}])", RegexOption.IGNORE_CASE).containsMatchIn(text) }.orEmpty()}".lowercase())

        val sellerType = when {
            "particulier" in lower || "privé" in lower || "privat" in lower || "particulier" in lower || "particuliere" in lower -> "PRIVATE"
            "garage" in lower || "gmbh" in lower || "autohaus" in lower || Regex("\\b(?:srl|sprl|bv|bvba|nv|sa|sas|sarl)\\b").containsMatchIn(lower) ||
                "professionnel" in lower || "dealer" in lower || "handelaar" in lower || "händler" in lower || "garantie 12 mois" in lower -> "DEALER"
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
        val city = explicitLocation.ifBlank {
            knownCities.firstOrNull { c ->
                Regex("(?<![\\p{L}])${Regex.escape(c)}(?![\\p{L}])", RegexOption.IGNORE_CASE).containsMatchIn(text)
            }.orEmpty()
        }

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

    /** Belgium unless the text clearly points to another market (city, country, portal, phone prefix). */
    internal fun originCountryOf(lower: String, place: String): String {
        fun any(vararg keys: String) = keys.any { it in lower || it in place }
        return when {
            any("nederland", "netherlands", "pays-bas", "holland", "amsterdam", "rotterdam", "den haag", "utrecht", "eindhoven",
                "maastricht", "tilburg", "breda", "marktplaats", "+31") -> "NL"
            any("luxembourg", "luxemburg", "esch-sur", "+352") -> "LU"
            any("mobile.de", "deutschland", "allemagne", "germany", "aachen", "köln", "koeln", "münchen", "düsseldorf",
                "dusseldorf", "dortmund", "essen", "berlin", "hamburg", "frankfurt", "stuttgart", "+49") -> "DE"
            any("españa", "espagne", "spain", "madrid", "barcelona", "valencia", "sevilla", "málaga", "wallapop", "+34") -> "ES"
            any("leboncoin", "la centrale", "france", "lille", "paris", "lyon", "marseille", "strasbourg", "bordeaux",
                "toulouse", "nantes", "+33") -> "FR"
            else -> "BE"
        }
    }

    /** "150.000 km", "150 000 kms", "150k km", "150dkm" (NL), "Kilométrage : 150000". */
    internal fun parseKm(text: String): Int {
        val kNotation = Regex("(?<![\\d.,])(\\d{1,3}(?:[.,]\\d)?)\\s*(?:k|d|mille|dzd|duizend|тис\\.?|тыс\\.?)\\s*(?:km|kms|kilom\\w*|км)(?![a-zа-я])", RegexOption.IGNORE_CASE).find(text)
        if (kNotation != null) {
            val v = kNotation.groupValues[1].replace(',', '.').toDoubleOrNull()
            if (v != null && v > 0) return (v * 1000).toInt()
        }
        Regex("(\\d{1,3}(?:[ .,']\\d{3})+|\\d{3,7})\\s*(?:km|kms|km's|klm|kilom[eè]tres?|kilometer|kilometers|kilometros|км)(?![a-zа-я])", RegexOption.IGNORE_CASE)
            .findAll(text)
            // "bj 2012 km 250000": a bare year right before "km" is not the mileage.
            .filterNot { Regex("(?:19[5-9]\\d|20[0-3]\\d)").matches(it.groupValues[1]) }
            .firstOrNull()?.groupValues?.get(1)?.replace(Regex("[^\\d]"), "")?.toIntOrNull()
            ?.takeIf { it in 1..2_000_000 }?.let { return it }
        Regex("(?:kilom[eé]trage|kilometerstand|km-stand|kilometraje|mileage|пробег|пробіг|km)\\s*[:=\\-]?\\s*(\\d{1,3}(?:[ .,']\\d{3})+|\\d{3,7})", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.replace(Regex("[^\\d]"), "")?.toIntOrNull()
            ?.takeIf { it in 1..2_000_000 }?.let { return it }
        return 0
    }

    /**
     * "12.500 €", "€12,500", "12 500 euros", "Prix : 12500", "Vraagprijs € 12.500,-", "12k5", "12,5k€",
     * "12k €". Kilometres ("150k km") are never read as a price.
     */
    internal fun parsePrice(text: String): Double {
        val number = "(\\d{1,3}(?:[ .,']\\d{3})+|\\d{3,7})(?:,-|,00|\\.00)?"
        val k = Regex("(?<![\\d.,])(\\d{1,3})(?:[.,](\\d))?\\s?k(\\d)?\\s*(€|eur\\w*|e\\b)?(?!\\s*(?:m|km|kms)\\b)", RegexOption.IGNORE_CASE)
        val label = "(?:prix(?: demand[eé]| de vente| fixe| ferme)?(?!\\s*(?:neuf|catalogue))|price|preis|\\bvb|vhb|prijs(?!\\s*nieuw)|vraagprijs|precio|tarif|ціна|цена)"
        val candidates = listOf(
            Regex("$label\\s*[:=\\-]?\\s*(?:€|eur\\w*)?\\s*$number", RegexOption.IGNORE_CASE),
            Regex("$number\\s*(?:€|eur(?!\\w)|euros?|(?<=\\d)e\\b)", RegexOption.IGNORE_CASE),
            Regex("(?:€|\\beur(?:os)?)\\s*$number", RegexOption.IGNORE_CASE)
        )
        candidates.forEach { regex ->
            regex.findAll(text).forEach { m ->
                val after = text.substring(m.range.last + 1).trimStart().lowercase()
                if (after.startsWith("km")) return@forEach
                m.groupValues[1].replace(Regex("[^\\d]"), "").toDoubleOrNull()
                    ?.takeIf { it in 300.0..5_000_000.0 }?.let { return it }
            }
        }
        k.findAll(text).forEach { m ->
            val hasLabelOrEuro = m.groupValues[4].isNotBlank() ||
                Regex("$label\\s*[:=\\-]?\\s*$", RegexOption.IGNORE_CASE).containsMatchIn(text.substring(0, m.range.first))
            if (!hasLabelOrEuro) return@forEach
            val thousands = m.groupValues[1].toIntOrNull() ?: return@forEach
            val decimal = (m.groupValues[2].ifBlank { m.groupValues[3] }).toIntOrNull() ?: 0
            val value = thousands * 1000.0 + decimal * 100.0
            if (value in 300.0..5_000_000.0) return value
        }
        return 0.0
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
