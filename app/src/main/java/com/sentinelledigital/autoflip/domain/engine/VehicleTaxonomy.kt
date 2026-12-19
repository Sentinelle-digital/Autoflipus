package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory

/**
 * Shared vocabulary for every vehicle family the pro can source: cars, vans, trucks, buses,
 * motorcycles, motorhomes, trailers and construction equipment. Texts are matched in French,
 * Dutch, German and Spanish because group ads and portals mix all four languages.
 */
object VehicleTaxonomy {

    private val commercialKeywords = listOf(
        // Vans / light commercial
        "utilitaire", "fourgon", "camionnette", "fourgonnette", "van", "trafic", "transit",
        "sprinter", "crafter", "master", "vivaro", "expert", "jumpy", "ducato", "boxer",
        "berlingo", "partner", "caddy", "doblo", "bestelwagen", "bestelbus", "bedrijfswagen",
        "kastenwagen", "lieferwagen", "nutzfahrzeug", "furgoneta", "furgón", "vehículo comercial",
        "vehiculo comercial", "truckscout",
        // Trucks / heavy goods
        "camion", "poids lourd", "porteur", "tracteur routier", "semi-remorque", "ampliroll",
        "vrachtwagen", "trekker", "lkw", "lastwagen", "lastkraftwagen", "sattelzug", "muldenkipper",
        "camión", "camion", "tractora", "volquete", "cisterna",
        "tgx", "tgs", "tgl", "tge", "scania", "actros", "arocs", "atego", "axor", "econic",
        "daf", "daf xf", "daf cf", "daf lf", "iveco", "s-way", "stralis", "trakker", "eurocargo",
        "volvo fh", "volvo fm", "volvo fe", "volvo fl", "fh16", "renault t", "renault c", "magnum", "kerax",
        // Motorhomes / caravans
        "camping-car", "camping car", "mobilhome", "motorhome", "van aménagé", "van amenage",
        "wohnmobil", "reismobil", "camper", "kampeerwagen", "autocaravana", "caravana", "caravaning",
        "adria", "hymer", "knaus", "pilote", "rapido", "challenger", "benimar", "mclouis", "sunlight",
        "carado", "burstner", "bürstner", "dethleffs", "weinsberg", "frankia", "roller team", "rimor",
        "elddis", "bailey", "concorde", "morelo", "niesmann", "bischoff", "laika", "chausson", "fleurette",
        "pössl", "possl", "font-vendome", "font vendome", "eura mobil", "euramobil", "karmann", "notin",
        "wingamm", "ahorn", "lunar", "auto-roller", "autoroller", "sunliving", "mobilvetta", "trigano",
        "hobby", "carthago", "bavaria",
        // Buses
        "minibus", "autocar", "autobus", "bus", "toerbus", "reisebus", "linienbus", "autobús", "autobus",
        "setra", "neoplan", "van hool", "vdl", "bova", "irisbus", "temsa", "otokar", "yutong", "king long",
        "higer", "golden dragon", "lion's coach", "lion's city", "tourismo", "travego", "cityliner", "skyliner",
        // Trailers / transporters
        "remorque", "porte-voiture", "porte voiture", "plateau", "aanhanger", "dieplader",
        "anhänger", "transportanhänger", "tieflader", "remolque", "portacoches", "góndola",
        "böckmann", "boeckmann", "humbaur", "saris", "erde", "anze", "hapert", "henra", "pongratz",
        "temared", "nugent", "ifor williams", "brian james", "indespension", "stema", "tippet", "horten",
        // Construction / farm equipment
        "engin de chantier", "engin chantier", "tractopelle", "mini-pelle", "pelleteuse",
        "chargeuse", "bulldozer", "niveleuse", "compacteur", "chariot élévateur", "chariot elevateur",
        "grue mobile", "télescopique", "telehandler", "dumper", "tracteur agricole", "moissonneuse",
        "graafmachine", "shovel", "heftruck", "werktuigbouwer", "radlader", "bagger", "stapler",
        "maquinaria", "retroexcavadora", "excavadora", "carretilla elevadora", "grúa",
        "caterpillar", "komatsu", "liebherr", "jcb", "takeuchi", "yanmar", "doosan", "bobcat", "kubota",
        "case ih", "case construction", "new holland", "fendt", "john deere", "claas", "massey ferguson",
        "deutz-fahr", "deutz", "valtra", "mccormick", "manitou", "merlo", "jlg", "genie", "linde",
        "still", "jungheinrich", "hitachi", "kobelco", "terex", "atlas copco", "wacker neuson", "bomag",
        "hamm", "ammann",
    )

    private val leisureKeywords = listOf(
        "moto", "motocicleta", "motorrad", "motor", "scooter", "roller", "quad", "atv", "ssv",
        "motocross", "enduro", "trial", "roadster", "trike", "side-car", "sidecar", "jet-ski",
        "quadricycle", "scooter 125", "125 cc", "125cc",
        "yamaha", "kawasaki", "suzuki", "ktm", "ducati", "triumph", "piaggio", "aprilia", "benelli",
        "cfmoto", "harley", "harley-davidson", "royal enfield", "husqvarna", "gasgas", "moto guzzi",
        "sur-ron", "talaria", "sym", "kymco", "xadv", "nc750", "africa twin", "tenere", "ténéré",
        "goldwing", "hayabusa", "ninja", "cbr", "rc390", "sv650", "monster", "panigale", "streetfighter",
        "bonneville", "tiger", "burgman", "sh125", "pcx", "forza", "nmax"
    )

    private fun patterns(words: List<String>): List<Regex> =
        words.map { word -> Regex("(?<![a-z0-9])${Regex.escape(word)}(?![a-z0-9])") }

    private val commercialPatterns: List<Regex> by lazy { patterns(commercialKeywords) }
    private val leisurePatterns: List<Regex> by lazy { patterns(leisureKeywords) }

    fun isCommercialOrUtility(text: String): Boolean {
        val lower = text.lowercase()
        return commercialPatterns.any { it.containsMatchIn(lower) }
    }

    fun isMotorcycleOrLeisure(text: String): Boolean {
        val lower = text.lowercase()
        return leisurePatterns.any { it.containsMatchIn(lower) }
    }

    /** Best category guess for a free-text ad. Returns TOUTES when nothing matches. */
    fun detectCategory(text: String): VehicleCategory = VehicleCategory.detectFromText(text)
}
