package com.sentinelledigital.autoflip.domain.monetization

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ce que l'appli dit de l'essai Pro offert : dates, suite, et jamais de prélèvement caché. */
object TrialTexts {
    const val NOTICE_DAYS = 7
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** Jours restants, le jour entamé compte. */
    fun daysLeft(entitlement: UserEntitlement, nowMs: Long): Int =
        ((entitlement.trialEndsAtMs - nowMs).coerceAtLeast(0L) + DAY_MS - 1).div(DAY_MS).toInt()

    /** Texte de la page Compte, null sans essai en cours. */
    fun status(entitlement: UserEntitlement, nowMs: Long): String? {
        if (!entitlement.isTrialActive(nowMs)) return null
        val days = daysLeft(entitlement, nowMs)
        return when {
            entitlement.trialOpenEnded && days == 0 -> "Ton essai Pro continue gratuitement. $NOT_FOR_SALE"
            entitlement.trialOpenEnded ->
                "Pro offert jusqu'au ${date(entitlement)}, encore ${daysLabel(days)}. $NOT_FOR_SALE"
            else -> "Pro offert jusqu'au ${date(entitlement)}, encore ${daysLabel(days)}. $AFTER"
        }
    }

    fun date(entitlement: UserEntitlement): String =
        SimpleDateFormat("d MMMM", Locale.FRENCH).format(Date(entitlement.trialEndsAtMs))

    fun daysLabel(days: Int): String = if (days <= 1) "1 jour" else "$days jours"

    const val AFTER = "Ensuite tu repasses en Gratuit et tes données restent. Rien n'est débité : tu n'as donné aucune carte."
    private const val NOT_FOR_SALE = "Pro n'est pas encore en vente, donc ton essai ne s'arrête pas à cette date. " +
        "La vraie fin sera affichée ici au moins $NOTICE_DAYS jours avant. Rien n'est débité sans abonnement."
}

/** Message affiché une seule fois à l'ouverture de l'appli. [key] sert à ne pas le répéter. */
data class TrialNotice(val key: String, val title: String, val message: String, val asksEmailCheck: Boolean = false) {
    companion object {
        /** Le message à montrer maintenant, null s'il n'y a rien de nouveau. */
        fun next(entitlement: UserEntitlement, nowMs: Long, alreadySeen: Set<String>): TrialNotice? {
            if (entitlement.tier != PlanTier.FREE) return null
            val days = TrialTexts.daysLeft(entitlement, nowMs)
            val end = entitlement.trialEndsAtMs
            val notice = when {
                entitlement.trialNeedsEmail -> TrialNotice(
                    "verify_email",
                    "14 jours de Pro t'attendent",
                    "Confirme ton adresse : touche le lien dans l'e-mail de Flipus, puis reviens ici. Pas reçu ? Regarde " +
                        "dans les indésirables, ou renvoie-le.",
                    asksEmailCheck = true
                )
                end <= 0L -> null
                !entitlement.isTrialActive(nowMs) -> TrialNotice(
                    "ended_$end", "Ton essai Pro est terminé",
                    "Tu es maintenant en Gratuit. Tes données restent et rien n'a été débité. Les alertes rapides sont arrêtées."
                )
                !entitlement.trialOpenEnded && days <= TrialTexts.NOTICE_DAYS -> TrialNotice(
                    "ending_$end", "Ton essai Pro finit le ${TrialTexts.date(entitlement)}",
                    "Il te reste ${TrialTexts.daysLabel(days)}. ${TrialTexts.AFTER}"
                )
                else -> TrialNotice(
                    "welcome", "Pro est offert, profite !",
                    "Recherches illimitées et alertes rapides, même appli fermée. " + TrialTexts.status(entitlement, nowMs)
                )
            }
            return notice?.takeIf { it.key !in alreadySeen }
        }
    }
}
