package com.pushblock.app.levelup

import com.pushblock.app.xp.Rank

/** Vibration prévue par la chronologie (la mise en œuvre est dans l'écran) : légère à chaque niveau, forte au déverrouillage d'un rang. */
data class LevelUpHaptic(val atMs: Long, val strong: Boolean)

/**
 * Chronologie d'une montée de niveau de [from] à [to] (pure, sans Compose). Port littéral de `play()` de la maquette
 * (docs/ref/levelup/maquette_levelup.dc.html) ; le code de la maquette fait foi. Tous les instants sont en ms depuis l'ouverture de l'écran.
 */
class LevelUpTimeline(val from: Int, val to: Int) {
    init { require(to > from && from >= 1) { "montée invalide : $from → $to" } }

    val fromRank: Rank = Rank.of(from)
    val finalRank: Rank = Rank.of(to)

    /** Le rang change entre le départ et l'arrivée (le texte de rang apparaît). */
    val rankChanged: Boolean = finalRank != fromRank

    /** Plus de [FAST_ABOVE] niveaux : les pas intermédiaires s'enchaînent à [FAST_STEP_MS]. */
    val fast: Boolean = to - from > FAST_ABOVE

    /** (instant, niveau affiché) : le chiffre passe à ce niveau. */
    val levelEvents = mutableListOf(0L to from)

    /** (instant, rang dont la forme est affichée). */
    val shapeEvents = mutableListOf(0L to fromRank)

    /** (instant, rang dont la couleur est utilisée) : « UP », chevrons, halo, anneau, texte de rang, bouton. */
    val colorEvents = mutableListOf(0L to fromRank)

    /** Instants où le chiffre rebondit (un pas de niveau, ou sa réapparition au déverrouillage). */
    val bumpTimes = mutableListOf<Long>()

    /** Instants des pas de niveau simples (sans changement de rang animé). */
    val plainSteps = mutableListOf<Long>()

    /** Début du changement de rang animé (null s'il n'y en a pas) ; ses phases sont à +[LOCK_AT], +[UNLOCK_AT], +[TEXT_AT]. */
    var rankStart: Long? = null
        private set

    /** Niveau d'arrivée dans le rang animé. */
    var rankLevel: Int? = null
        private set

    /** Instant où le bouton commence à apparaître. */
    val ctaAtMs: Long

    /** Fin de toute animation (le bouton a fini d'apparaître). */
    val endMs: Long

    val haptics: List<LevelUpHaptic>

    init {
        var t = FIRST_STEP_MS
        val hs = mutableListOf<LevelUpHaptic>()
        for (l in from + 1..to) {
            val r = Rank.of(l)
            val prev = Rank.of(l - 1)
            val last = l == to
            if (r != prev && r == finalRank) {
                rankStart = t
                rankLevel = l
                levelEvents += (t + LOCK_AT) to l
                shapeEvents += (t + LOCK_AT) to r
                colorEvents += (t + UNLOCK_AT) to r
                bumpTimes += t + UNLOCK_AT // le chiffre réapparaît avec son rebond
                hs += LevelUpHaptic(t + UNLOCK_AT, strong = true)
                t += RANK_CHANGE_MS
            } else {
                levelEvents += t to l
                shapeEvents += t to r
                colorEvents += t to r
                bumpTimes += t
                plainSteps += t
                // Mode rapide : pas de vibration par pas intermédiaire (bourdonnement), seulement le dernier niveau.
                if (!fast || last) hs += LevelUpHaptic(t, strong = false)
                t += if (fast && !last) FAST_STEP_MS else STEP_MS
            }
        }
        ctaAtMs = t + CTA_DELAY_MS
        endMs = ctaAtMs + com.pushblock.app.ui.theme.PbMotion.Cta
        haptics = hs
    }

    /** Début d'un état (niveau, forme, couleur) : dernier événement ≤ [t]. */
    private fun <T> List<Pair<Long, T>>.at(t: Long): T = last { it.first <= t }.second

    fun levelAt(t: Long): Int = levelEvents.at(t)
    fun shapeRankAt(t: Long): Rank = shapeEvents.at(t)
    fun colorRankAt(t: Long): Rank = colorEvents.at(t)

    /** Rang de la couleur juste avant le dernier changement de couleur ≤ [t] (départ du fondu de couleur). */
    fun previousColorRankAt(t: Long): Rank {
        val i = colorEvents.indexOfLast { it.first <= t }
        return colorEvents[(i - 1).coerceAtLeast(0)].second
    }

    /** Instant du dernier changement de couleur ≤ [t]. */
    fun colorChangedAt(t: Long): Long = colorEvents.last { it.first <= t }.first

    /** Instant où la pile rareté / nom / phrase commence à apparaître (null sans changement de rang animé). */
    fun rankTextOnAt(): Long? = rankStart?.plus(TEXT_AT)

    companion object {
        const val FIRST_STEP_MS = 1450L
        const val STEP_MS = 620L
        const val FAST_STEP_MS = 70L
        const val FAST_ABOVE = 3
        const val RANK_CHANGE_MS = 2000L
        const val LOCK_AT = 380L
        const val UNLOCK_AT = 1150L
        const val TEXT_AT = 1650L
        const val CTA_DELAY_MS = 150L

        /** Voile 0 ms, titre au centre 60 ms, titre en haut + chevrons + badge 800 ms. */
        const val TITLE_CENTER_AT = 60L
        const val TITLE_TOP_AT = 800L
    }
}
