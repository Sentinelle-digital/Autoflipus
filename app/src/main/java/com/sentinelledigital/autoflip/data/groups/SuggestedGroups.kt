package com.sentinelledigital.autoflip.data.groups

/**
 * Large public Belgian Facebook groups, noted by hand on 2026-12-24. Nothing is read from them
 * until the user adds one and opens it in the reader with their own account.
 */
object SuggestedGroups {
    private fun suggestion(key: String, name: String) = CommunityGroup(
        id = "suggested_$key",
        name = name,
        network = CommunityNetwork.FACEBOOK_GROUP,
        url = "https://www.facebook.com/groups/$key/"
    )

    val all: List<CommunityGroup> = listOf(
        suggestion("543603482369375", "voiture a petit prix en belgique"),
        suggestion("1657903241146331", "Véhicule occasion voiture utilitaire 4x4 Belgique import export échange"),
        suggestion("634722786631498", "Moto,Voiture à vendre Belgique"),
        suggestion("voitureavendremouscron", "voiture a vendre en Belgique (Mouscron)"),
        suggestion("107422673111803", "voiture a vendre en belgique"),
        suggestion("1712484798980142", "Ventes de voiture Belge"),
        suggestion("346192585733761", "Voiture a vendre a échange ou autres belgique"),
        suggestion("346450991392561", "Voitures d'Occasion Belgique – Achat & Vente"),
        suggestion("7028050387239523", "Voiture occasions Belgique 2024 - 2025"),
        suggestion("1467368390256889", "Auto Te Koop Verkoop"),
        suggestion("2768922076456254", "De auto verkoop tot € 5.000,- groep!"),
        suggestion("318483553377623", "Tweedehands auto verkopen/kopen. België"),
        suggestion("950522088792363", "2dehands voertuigen te koop België"),
        suggestion("autotekoopgezocht", "Tweedehandswagens in Vlaanderen"),
        suggestion("2160877044272959", "Auto's Belgie - Koop/Verkoop"),
        suggestion("1069231030351403", "Tweedehands auto in België"),
    )

    /** Suggestions the user does not follow yet, whether added from here or by hand. */
    fun notYetIn(groups: List<CommunityGroup>): List<CommunityGroup> {
        val followed = groups.map { keyOf(it.url) }.toSet()
        return all.filter { keyOf(it.url) !in followed }
    }

    private fun keyOf(url: String): String = url.substringAfter("/groups/").substringBefore('/').substringBefore('?').lowercase()
}
