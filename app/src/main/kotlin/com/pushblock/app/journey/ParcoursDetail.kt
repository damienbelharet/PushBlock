package com.pushblock.app.journey

import com.pushblock.app.mouvement.XpPos
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.XpCurve
import com.pushblock.app.xp.XpEntry
import com.pushblock.app.xp.XpRules
import com.pushblock.app.xp.XpSource
import com.pushblock.app.xp.XpState

/** Une ligne « libellé / valeur » de la section d'une feuille ; [total] = ligne de total (séparateur fin au-dessus, en gras). */
data class DetailRow(val label: String, val value: String, val total: Boolean = false, val amount: Int? = null)

/**
 * Contenu de la feuille de détail d'une ligne du Parcours : titre, sous-titre, lignes, et une section de lignes « libellé / valeur ».
 * [arena] : feuille d'arène (visuel du rang en tête, [arenaLocked] = atténué + cadenas, pilule de rareté en couleur du rang) ;
 * [rank] : petite forme du rang + « Rang Civil » (feuille de niveau atteint) ; [barFraction] : barre d'XP sous le titre.
 */
data class ParcoursDetail(
    val title: String,
    val subtitle: String? = null,
    val lines: List<String> = emptyList(),
    val sectionTitle: String? = null,
    val section: List<DetailRow> = emptyList(),
    val arena: Rank? = null,
    val arenaLocked: Boolean = false,
    val rank: Rank? = null,
    val barFraction: Float? = null,
    /** Position d'XP de la barre (carte de progression) : la feuille la remplit de 0 à cette position à chaque ouverture, en couleur du rang. */
    val barPos: XpPos? = null,
)

/** Textes des feuilles de détail (purs, testés). [dayEntries] : entrées du journal du jour (carte de progression). */
object ParcoursDetails {
    /** Libellé d'une source d'XP dans le détail du jour. */
    fun sourceLabel(source: String): String = when (source) {
        XpSource.PUSHUPS_BLOCK, XpSource.PUSHUPS_FREE -> "Pompes"
        XpSource.DAY_GOAL -> "Objectif de pompes"
        XpSource.DAY_VALID -> "Jour validé"
        XpSource.DAY_COMPLETE -> "Journée complète"
        XpSource.WEEK_UNDER_LIMITS -> "7 jours sous tes limites"
        XpSource.BADGE -> "Badges"
        XpSource.REPAIR -> "Correction" // plancher d'XP (Q9 du chantier horloge + série)
        else -> "Autre"
    }

    /** XP du jour par source (pompes de blocage et libres regroupées), dans l'ordre d'apparition, sans les lignes à 0. */
    fun dayBreakdown(entries: List<XpEntry>): List<Pair<String, Int>> =
        entries.filter { it.amount > 0 }.groupBy { sourceLabel(it.source) }.map { (label, es) -> label to es.sumOf { it.amount } }

    /** « 30 oct. » (l'année s'ajoute seulement si elle n'est pas l'année en cours) : la fonction de date existante [JourneyDates.short]. */
    private fun date(day: Long?): String? = JourneyDates.short(day)

    fun of(row: ParcoursRow, state: RowState, xp: XpState, dayEntries: List<XpEntry> = emptyList()): ParcoursDetail = when (row) {
        is ParcoursRow.Level -> level(row.level, state, xp)
        is ParcoursRow.Progress -> progress(row.level, xp, dayEntries)
        is ParcoursRow.Reward -> reward(row.level, state, xp)
        is ParcoursRow.Arena -> arena(row.rank, state, xp)
        ParcoursRow.Finale -> arena(Rank.GIGACHAD, state, xp)
    }

    private fun level(level: Int, state: RowState, xp: XpState): ParcoursDetail {
        val title = ParcoursText.levelTitle(level)
        if (state == RowState.REACHED) {
            val day = xp.levelDays[level]
            return ParcoursDetail(
                title,
                lines = listOf(
                    if (level == 1) "Niveau de départ" else date(day)?.let { "Atteint le $it" } ?: "Atteint",
                    "${ParcoursText.xpText(XpCurve.xpForLevel(level))} XP au total",
                ),
                rank = Rank.of(level),
            )
        }
        val remaining = (XpCurve.xpForLevel(level) - xp.totalXp).coerceAtLeast(0)
        return ParcoursDetail(title, lines = listOf("Pas encore atteint", "Encore ${ParcoursText.xpText(remaining)} XP pour l'atteindre"))
    }

    private fun progress(level: Int, xp: XpState, dayEntries: List<XpEntry>): ParcoursDetail {
        val breakdown = dayBreakdown(dayEntries)
        return ParcoursDetail(
            ParcoursText.progressTitle(level),
            subtitle = "${ParcoursText.percent(xp)} % · ${ParcoursText.progressRemaining(xp).replaceFirstChar { it.lowercase() }}",
            lines = listOf("${ParcoursText.xpText(xp.progress.xpInto)} / ${ParcoursText.xpText(xp.progress.xpSpan)} XP"),
            sectionTitle = "XP du jour",
            section = if (breakdown.isEmpty()) emptyList() else breakdown.map { (l, v) -> DetailRow(l, "+${ParcoursText.xpText(v)} XP", amount = v) } +
                DetailRow("Total", "+${ParcoursText.xpText(breakdown.sumOf { it.second })} XP", total = true, amount = breakdown.sumOf { it.second }),
            barFraction = xp.progress.fraction,
            barPos = XpPos.of(xp),
        )
    }

    private fun reward(level: Int, state: RowState, xp: XpState): ParcoursDetail {
        if (state == RowState.REACHED) {
            return ParcoursDetail(
                if (level == XpRules.LAST_PATH_LEVEL) "Récompense finale" else "Récompense du niveau $level",
                lines = listOf(date(xp.levelDays[level])?.let { "Obtenue le $it" } ?: "Obtenue"),
            )
        }
        return ParcoursDetail(
            if (level == XpRules.LAST_PATH_LEVEL) "Récompense finale" else "Récompense mystère",
            lines = listOf("Niveau $level", "Révélée quand elle sera disponible"),
        )
    }

    private fun arena(rank: Rank, state: RowState, xp: XpState): ParcoursDetail {
        val reached = state == RowState.REACHED
        val range = rank.toLevel?.let { "Niveaux ${rank.fromLevel} à $it" } ?: "Niveau ${rank.fromLevel} · niveau maximum"
        val status = if (reached) {
            date(xp.levelDays[rank.fromLevel])?.let { "Atteint le $it" } ?: "Atteint"
        } else "Débloqué au niveau ${rank.fromLevel}"
        return ParcoursDetail(
            rank.title, lines = listOf(ParcoursText.arenaPhrase(rank), range, status), arena = rank, arenaLocked = !reached,
        )
    }
}
