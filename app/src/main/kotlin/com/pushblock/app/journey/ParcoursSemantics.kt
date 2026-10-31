package com.pushblock.app.journey

import com.pushblock.app.xp.LevelRewards
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.XpState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Libellés de dates du Parcours. */
object JourneyDates {
    private val FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRANCE)
    private val SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.FRANCE)
    private val LONG = DateTimeFormatter.ofPattern("d MMMM", Locale.FRANCE)

    /** Date inconnue. */
    const val UNKNOWN_DAY = -1L

    /** « 12 oct. 2026 » ; « » pour une date inconnue ([UNKNOWN_DAY]). */
    fun label(epochDay: Long): String = if (epochDay == UNKNOWN_DAY) "" else LocalDate.ofEpochDay(epochDay).format(FORMAT)

    /** « 30 oct. » (l'année s'ajoute si elle n'est pas [thisYear]) ; null pour une date inconnue. */
    fun short(epochDay: Long?, thisYear: Int = LocalDate.now().year): String? = epochDay?.takeIf { it != UNKNOWN_DAY }?.let {
        val d = LocalDate.ofEpochDay(it)
        if (d.year == thisYear) d.format(SHORT) else d.format(FORMAT)
    }

    /** « 12 octobre » pour TalkBack ; null pour une date inconnue. */
    fun spoken(epochDay: Long?): String? = epochDay?.takeIf { it != UNKNOWN_DAY }?.let { LocalDate.ofEpochDay(it).format(LONG) }

    /** « Atteint le 12 oct. 2026 » (ou « Atteint » sans date), avec le verbe donné. */
    fun sentence(verb: String, epochDay: Long): String = label(epochDay).let { if (it.isEmpty()) verb else "$verb le $it" }
}

/**
 * Textes des lignes : libellés visibles et textes TalkBack (nom + état) calculés au même endroit pour que l'écran et l'accessibilité disent
 * la même chose. Pur, testé.
 */
object ParcoursText {
    private const val NARROW_SPACE = ' '

    /** 1125 -> « 1 125 » (espace fine insécable). */
    fun xpText(n: Int): String = if (n < 1_000) "$n" else "${n / 1_000}$NARROW_SPACE${"%03d".format(n % 1_000)}"

    fun levelsAway(n: Int): String = "dans $n ${if (n > 1) "niveaux" else "niveau"}"

    // --- En-tête ---

    fun headerSentence(xp: XpState): String {
        val p = xp.progress
        return "${Rank.of(xp.level).title}, niveau ${p.level}, ${p.xpInto} sur ${p.xpSpan} XP"
    }

    /** Puce : « Récompense · niveau 10 » ; null après la dernière récompense. */
    fun rewardChip(xp: XpState): String? = LevelRewards.nextRewardLevel(xp.level)?.let { "Récompense · niveau $it" }

    fun rewardChipDescription(xp: XpState): String? =
        LevelRewards.nextRewardLevel(xp.level)?.let { "Prochaine récompense, niveau $it. Aller à la récompense" }

    // --- Carte de progression ---

    fun progressTitle(level: Int) = "Vers le niveau ${level + 1}"

    fun percent(xp: XpState): Int = (xp.progress.fraction * 100f).toInt().coerceIn(0, 100)

    fun progressRemaining(xp: XpState) = "Encore ${xpText(xp.progress.remaining)} XP"

    // --- Niveau ---

    fun levelTitle(level: Int) = "Niveau $level"

    fun levelState(level: Int, state: RowState, xp: XpState): String =
        if (state == RowState.REACHED) "atteint" + (JourneyDates.spoken(xp.levelDays[level])?.let { " le $it" } ?: "") else "verrouillé"

    // --- Récompense ---

    fun rewardTitle(level: Int, state: RowState) = if (state == RowState.REACHED) "Récompense du niveau $level" else "Récompense mystère"

    fun rewardLine(level: Int, state: RowState, xp: XpState): String =
        if (state == RowState.REACHED) "Obtenue" + (JourneyDates.short(xp.levelDays[level])?.let { " le $it" } ?: "")
        else "Niveau $level · ${levelsAway(level - xp.level)}"

    fun rewardState(level: Int, state: RowState, xp: XpState): String =
        if (state == RowState.REACHED) "obtenue" + (JourneyDates.spoken(xp.levelDays[level])?.let { " le $it" } ?: "")
        else "niveau $level, verrouillé, ${levelsAway(level - xp.level)}"

    // --- Bannière de rang ---

    /** « Rang suivant · niveau 10 » (le prochain), « Rang à venir · niveau 20 » (les suivants), « Rang atteint le 30 oct. ». */
    fun bannerLine(rank: Rank, state: RowState, xp: XpState): String = when {
        state == RowState.REACHED -> "Rang atteint" + (JourneyDates.short(xp.levelDays[rank.fromLevel])?.let { " le $it" } ?: "")
        rank == Rank.next(xp.level) -> "Rang suivant · niveau ${rank.fromLevel}"
        else -> "Rang à venir · niveau ${rank.fromLevel}"
    }

    fun bannerName(rank: Rank, state: RowState, xp: XpState): String = when {
        state == RowState.REACHED -> "Rang ${rank.title}"
        rank == Rank.next(xp.level) -> "Rang suivant ${rank.title}"
        else -> "Rang à venir ${rank.title}"
    }

    fun bannerState(rank: Rank, state: RowState, xp: XpState): String =
        if (state == RowState.REACHED) "atteint" + (JourneyDates.spoken(xp.levelDays[rank.fromLevel])?.let { " le $it" } ?: "")
        else "niveau ${rank.fromLevel}, verrouillé"

    // --- Nom et état TalkBack de toutes les lignes ---

    fun name(row: ParcoursRow, state: RowState, xp: XpState): String = when (row) {
        is ParcoursRow.RankBanner -> bannerName(row.rank, state, xp)
        is ParcoursRow.Level -> levelTitle(row.level)
        is ParcoursRow.Progress -> progressTitle(row.level)
        is ParcoursRow.Reward -> rewardTitle(row.level, state)
    }

    fun stateText(row: ParcoursRow, state: RowState, xp: XpState): String = when (row) {
        is ParcoursRow.RankBanner -> bannerState(row.rank, state, xp)
        is ParcoursRow.Level -> levelState(row.level, state, xp)
        is ParcoursRow.Progress -> "${percent(xp)} %, ${progressRemaining(xp).replaceFirstChar { it.lowercase() }}"
        is ParcoursRow.Reward -> rewardState(row.level, state, xp)
    }

    /** Phrase complète : « Niveau 6, atteint le 30 octobre », « Vers le niveau 8, 37 %, encore 110 XP ». */
    fun sentence(row: ParcoursRow, state: RowState, xp: XpState): String = "${name(row, state, xp)}, ${stateText(row, state, xp)}"
}
