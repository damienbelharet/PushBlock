package com.pushblock.app.journey

import com.pushblock.app.xp.LevelRewards
import com.pushblock.app.xp.XpCurve
import com.pushblock.app.xp.XpState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Libellés de dates du Parcours. */
object JourneyDates {
    private val FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRANCE)
    private val LONG = DateTimeFormatter.ofPattern("d MMMM", Locale.FRANCE)

    /** Date inconnue. */
    const val UNKNOWN_DAY = -1L

    /** « 12 oct. 2026 » ; « » pour une date inconnue ([UNKNOWN_DAY]). */
    fun label(epochDay: Long): String = if (epochDay == UNKNOWN_DAY) "" else LocalDate.ofEpochDay(epochDay).format(FORMAT)

    /** « 12 octobre » pour TalkBack ; null pour une date inconnue. */
    fun spoken(epochDay: Long?): String? = epochDay?.takeIf { it != UNKNOWN_DAY }?.let { LocalDate.ofEpochDay(it).format(LONG) }

    /** « Atteint le 12 oct. 2026 » (ou « Atteint » sans date), avec le verbe donné. */
    fun sentence(verb: String, epochDay: Long): String = label(epochDay).let { if (it.isEmpty()) verb else "$verb le $it" }
}

/**
 * Textes d'un nœud : libellé visible (titre + ligne) et texte pour TalkBack (nom + état), calculés au même endroit pour que l'écran et
 * l'accessibilité disent la même chose. Pur, testé.
 */
object ParcoursText {
    private const val NARROW_SPACE = ' '

    /** 1125 -> « 1 125 » (espace fine insécable). */
    fun xp(n: Int): String = if (n < 1_000) "$n" else "${n / 1_000}$NARROW_SPACE${"%03d".format(n % 1_000)}"

    fun title(item: ParcoursItem): String = when (item) {
        is ParcoursItem.Level -> "Niveau ${item.level}"
        is ParcoursItem.Badge -> item.badge.title
        is ParcoursItem.Reward -> "Récompense"
    }

    /** Deuxième ligne du libellé visible (jamais le texte d'une récompense : elle reste un mystère). */
    fun line(item: ParcoursItem, state: NodeState, xpState: XpState): String = when (item) {
        is ParcoursItem.Level ->
            if (state == NodeState.CURRENT) "${xp(xpState.progress.xpInto)} / ${xp(xpState.progress.xpSpan)} XP" else "${xp(XpCurve.xpForLevel(item.level))} XP"
        is ParcoursItem.Badge -> "+${item.badge.xp} XP"
        is ParcoursItem.Reward -> "Niveau ${item.level}"
    }

    /** Nom du nœud pour TalkBack. */
    fun name(item: ParcoursItem): String = when (item) {
        is ParcoursItem.Level -> "Niveau ${item.level}"
        is ParcoursItem.Badge -> "Badge ${item.badge.title}"
        is ParcoursItem.Reward -> "Récompense mystère, niveau ${item.level}"
    }

    /** État du nœud pour TalkBack : « en cours, 40 sur 75 XP », « obtenu le 12 octobre », « verrouillé ». */
    fun stateText(item: ParcoursItem, state: NodeState, xpState: XpState): String = when (item) {
        is ParcoursItem.Level -> when (state) {
            NodeState.CURRENT -> "en cours, ${xpState.progress.xpInto} sur ${xpState.progress.xpSpan} XP"
            NodeState.OBTAINED -> "atteint" + (JourneyDates.spoken(xpState.levelDays[item.level])?.let { " le $it" } ?: "")
            NodeState.LOCKED -> "verrouillé"
        }
        is ParcoursItem.Badge ->
            if (state == NodeState.OBTAINED) "obtenu" + (JourneyDates.spoken(xpState.badgeDays[item.badge])?.let { " le $it" } ?: "") else "verrouillé"
        is ParcoursItem.Reward -> if (state == NodeState.OBTAINED) "débloquée" else "verrouillé"
    }

    /** Phrase complète : « Niveau 3, en cours, 40 sur 75 XP ». */
    fun sentence(item: ParcoursItem, state: NodeState, xpState: XpState): String = "${name(item)}, ${stateText(item, state, xpState)}"

    /** En-tête : « Niveau 3, 40 sur 75 XP, prochaine récompense au niveau 5 ». */
    fun headerSentence(xpState: XpState): String {
        val p = xpState.progress
        val next = LevelRewards.nextRewardLevel(xpState.level)
        return "Niveau ${p.level}, ${p.xpInto} sur ${p.xpSpan} XP" + (next?.let { ", prochaine récompense mystère au niveau $it" } ?: "")
    }

    /** Ligne d'en-tête : « Prochaine récompense : ? · niveau 5 » ; null après la dernière récompense. */
    fun nextReward(xpState: XpState): String? = LevelRewards.nextRewardLevel(xpState.level)?.let { "Prochaine récompense : ? · niveau $it" }
}
