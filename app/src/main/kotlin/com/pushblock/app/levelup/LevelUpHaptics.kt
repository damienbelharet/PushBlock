package com.pushblock.app.levelup

/** Vibrations de l'écran de montée de niveau : légère à chaque niveau, plus forte au déverrouillage d'un rang. Injectable (tests : enregistreur). */
interface LevelUpHaptics {
    fun light()
    fun strong()
}

/** Quelles vibrations jouer (pures, testées ; la chronologie les fixe, voir [LevelUpTimeline.haptics]). */
object LevelUpHapticPlan {
    /** Vibrations dont l'instant est dans ]après, jusqu'à] (l'horloge de l'écran avance par images). */
    fun due(tl: LevelUpTimeline, afterMs: Long, upToMs: Long): List<LevelUpHaptic> = tl.haptics.filter { it.atMs > afterMs && it.atMs <= upToMs }

    /** « Supprimer les animations » : une seule vibration à l'affichage, forte si le rang change, légère sinon. */
    fun withoutAnimation(tl: LevelUpTimeline): LevelUpHaptic = LevelUpHaptic(0, strong = tl.rankChanged)

    fun play(h: LevelUpHaptics, e: LevelUpHaptic) = if (e.strong) h.strong() else h.light()
}
