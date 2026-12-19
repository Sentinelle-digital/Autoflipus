package com.sentinelledigital.autoflip.data.groups

import android.content.Context
import com.sentinelledigital.autoflip.domain.engine.GroupWatchEngine
import com.sentinelledigital.autoflip.domain.engine.SharedListingAnalyzer
import com.sentinelledigital.autoflip.domain.engine.SharedListingAssessment

/**
 * Routes a text shared to AutoFlip from another app.
 * - An already captured vehicle ad is ignored before any analysis (null, no callback).
 * - A new ad is analysed; with auto-import on it goes straight to stock, otherwise an
 *   assessment is returned for the dialog.
 * - Text that is not a vehicle ad keeps the usual analysis + assessment flow.
 */
object GroupWatchShareRouter {

    fun route(
        context: Context,
        raw: String,
        analyze: (rawText: String, sourcePlatform: String) -> Unit,
        importToStock: (raw: String) -> Unit,
        assess: (rawText: String) -> SharedListingAssessment = { SharedListingAnalyzer.assess(it) }
    ): SharedListingAssessment? {
        val wasLikelyAd = GroupWatchEngine.isLikelyVehicleAd(raw)
        val captured = GroupWatchStore.record(context, raw)
        if (captured == null && wasLikelyAd) {
            // Annonce véhicule déjà captée : doublon ignoré sans boîte d'analyse.
            return null
        }
        analyze(raw, "Partage Android")
        if (captured != null && GroupWatchStore.isAutoImportEnabled(context)) {
            // Veille groupes : l'annonce partagée entre directement dans le stock.
            importToStock(raw)
            return null
        }
        return assess(raw)
    }
}
