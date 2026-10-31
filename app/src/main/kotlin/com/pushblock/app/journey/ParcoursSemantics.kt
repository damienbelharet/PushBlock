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

    /** Titre visible : « Récompense · niv. 5 » (une ligne à ×1,3), « Récompense mystère » tant qu'elle n'est pas obtenue, « Récompense finale » au niveau 50. */
    fun rewardTitle(level: Int, state: RowState) = when {
        level == FINAL_LEVEL -> "Récompense finale"
        state == RowState.REACHED -> "Récompense · niv. $level"
        else -> "Récompense mystère"
    }

    /** Nom TalkBack (forme longue). */
    fun rewardSpokenName(level: Int, state: RowState) = when {
        level == FINAL_LEVEL -> "Récompense finale"
        state == RowState.REACHED -> "Récompense du niveau $level"
        else -> "Récompense mystère"
    }

    /** « dans N niveaux » seulement sur la PROCHAINE récompense ; les autres : « Niveau 20 » ; la finale : « Débloquée au niveau 50 ». */
    fun rewardLine(level: Int, state: RowState, xp: XpState): String = when {
        state == RowState.REACHED -> "Obtenue" + (JourneyDates.short(xp.levelDays[level])?.let { " le $it" } ?: "")
        level == FINAL_LEVEL -> "Niveau $level" // une ligne à ×1,3 ; le chip dit « dans N niveaux »
        ParcoursRows.isNextReward(level, xp) -> "Niveau $level · ${levelsAway(level - xp.level)}"
        else -> "Niveau $level"
    }

    fun rewardState(level: Int, state: RowState, xp: XpState): String =
        if (state == RowState.REACHED) "obtenue" + (JourneyDates.spoken(xp.levelDays[level])?.let { " le $it" } ?: "")
        else "niveau $level, verrouillé" + if (ParcoursRows.isNextReward(level, xp)) ", ${levelsAway(level - xp.level)}" else ""

    // --- Arène ---

    /** « Débloqué au niveau 10 · niveaux 10 à 19 », « Atteint le 31 oct. · niveaux 6 à 9 » ; le rang 1 : « Atteint · niveaux 1 à 2 » sans date inconnue. */
    fun arenaLine(rank: Rank, state: RowState, xp: XpState): String {
        val range = rank.toLevel?.let { "niveaux ${rank.fromLevel} à $it" } ?: "niveau ${rank.fromLevel}"
        val head = if (state == RowState.REACHED) "Atteint" + (JourneyDates.short(xp.levelDays[rank.fromLevel])?.let { " le $it" } ?: "")
        else "Débloqué au niveau ${rank.fromLevel}"
        return "$head · $range"
    }

    fun arenaPhrase(rank: Rank) = "« ${rank.phrase} »"

    fun arenaName(rank: Rank) = "Arène ${rank.title}, ${rank.spokenRarity}"

    fun arenaState(rank: Rank, state: RowState, xp: XpState): String =
        if (state == RowState.REACHED) "atteinte" + (JourneyDates.spoken(xp.levelDays[rank.fromLevel])?.let { " le $it" } ?: "")
        else "verrouillée, débloquée au niveau ${rank.fromLevel}"

    // --- Finale Gigachad ---

    const val FINAL_LEVEL = 50

    const val FINALE_TAG = "ULTIME · NIVEAU MAX"

    fun finaleLine(state: RowState) =
        if (state == RowState.REACHED) "Niveau max atteint" else "Niveau $FINAL_LEVEL · le sommet du Parcours"

    fun finaleName() = "Gigachad"

    fun finaleState(state: RowState, xp: XpState): String =
        if (state == RowState.REACHED) "niveau maximum, atteint" + (JourneyDates.spoken(xp.levelDays[FINAL_LEVEL])?.let { " le $it" } ?: "")
        else "niveau maximum, verrouillé"

    // --- Nom et état TalkBack de toutes les lignes ---

    fun name(row: ParcoursRow, state: RowState, xp: XpState): String = when (row) {
        is ParcoursRow.Arena -> arenaName(row.rank)
        ParcoursRow.Finale -> finaleName()
        is ParcoursRow.Level -> levelTitle(row.level)
        is ParcoursRow.Progress -> progressTitle(row.level)
        is ParcoursRow.Reward -> rewardSpokenName(row.level, state)
    }

    fun stateText(row: ParcoursRow, state: RowState, xp: XpState): String = when (row) {
        is ParcoursRow.Arena -> arenaState(row.rank, state, xp)
        ParcoursRow.Finale -> finaleState(state, xp)
        is ParcoursRow.Level -> levelState(row.level, state, xp)
        is ParcoursRow.Progress -> "${percent(xp)} %, ${progressRemaining(xp).replaceFirstChar { it.lowercase() }}"
        is ParcoursRow.Reward -> rewardState(row.level, state, xp)
    }

    /** Phrase complète : « Niveau 6, atteint le 30 octobre », « Vers le niveau 8, 37 %, encore 110 XP ». */
    fun sentence(row: ParcoursRow, state: RowState, xp: XpState): String = "${name(row, state, xp)}, ${stateText(row, state, xp)}"
}
