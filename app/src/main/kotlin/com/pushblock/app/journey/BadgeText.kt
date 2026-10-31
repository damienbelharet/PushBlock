package com.pushblock.app.journey

import com.pushblock.app.xp.BadgeFamilies
import com.pushblock.app.xp.BadgeFamily
import com.pushblock.app.xp.BadgeProgress
import com.pushblock.app.xp.XpState

/** Textes de l'écran « Badges » et de la feuille d'une famille (visibles et TalkBack), purs et testés. */
object BadgeText {
    fun summary(xp: XpState) = "${xp.tiersObtained} ${if (xp.tiersObtained > 1) "paliers" else "palier"} sur ${BadgeFamilies.totalTiers}"

    fun xpEarned(xp: XpState) = "+${BadgeFamilies.thousands(xp.badgeXp)} XP gagnés avec les badges"

    /** Puce de l'en-tête du Parcours (icône badge + chevron) : « Badges 5 / 23 ». */
    fun chip(xp: XpState) = "Badges ${xp.tiersObtained} / ${BadgeFamilies.totalTiers}"

    fun chipDescription(xp: XpState) = "Badges, ${xp.tiersObtained} ${if (xp.tiersObtained > 1) "paliers" else "palier"} sur ${BadgeFamilies.totalTiers}"

    /** Progression sous la tuile : « 340 / 500 » ou « Complet ». */
    fun progressLine(p: BadgeProgress): String =
        if (p.complete) "Complet" else "${BadgeFamilies.thousands(p.counter.coerceAtMost(p.next!!.threshold))} / ${BadgeFamilies.thousands(p.next!!.threshold)}"

    /**
     * TalkBack d'une tuile : « Pompes, palier 2 sur 5, 340 sur 500 pour le palier 3 » ; « Défis libres, aucun palier, 0 sur 1 » ;
     * « Pompes, palier 5 sur 5, complet ».
     */
    fun tileSentence(p: BadgeProgress): String {
        val f = p.family
        val total = f.tiers.size
        return when {
            p.complete -> "${f.title}, palier ${p.highest} sur $total, complet"
            p.highest == 0 -> "${f.title}, aucun palier, ${BadgeFamilies.thousands(p.counter.coerceAtMost(p.next!!.threshold))} sur ${BadgeFamilies.thousands(p.next!!.threshold)}"
            else -> "${f.title}, palier ${p.highest} sur $total, ${BadgeFamilies.thousands(p.counter.coerceAtMost(p.next!!.threshold))} sur ${BadgeFamilies.thousands(p.next!!.threshold)} pour le palier ${p.nextN}"
        }
    }

    /** « +75 XP ». */
    fun tierXp(xp: Int) = "+${BadgeFamilies.thousands(xp)} XP"

    /** Seuil d'un palier : « 500 pompes ». */
    fun tierThreshold(f: BadgeFamily, n: Int) = f.thresholdText(f.tiers[n - 1].threshold)

    /** Date de la feuille : « 30 oct. » ; null si inconnue. */
    fun tierDate(day: Long?): String? = JourneyDates.short(day)

    /** TalkBack d'une ligne de palier de la feuille. */
    fun tierRowSentence(p: BadgeProgress, n: Int): String {
        val f = p.family
        val head = "${f.title} ${BadgeFamilies.roman(n)}, ${tierThreshold(f, n)}, ${tierXp(f.tiers[n - 1].xp)}"
        return when {
            n in p.obtained -> head + ", obtenu" + (JourneyDates.spoken(p.obtained[n])?.let { " le $it" } ?: "")
            n == p.nextN -> head + ", ${BadgeFamilies.thousands(p.counter.coerceAtMost(p.next!!.threshold))} sur ${BadgeFamilies.thousands(p.next!!.threshold)}"
            else -> "$head, à venir"
        }
    }
}
