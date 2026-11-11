package com.pushblock.app.levelup

import com.pushblock.app.xp.LevelUpPlan
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * État global de l'écran de montée de niveau, lu par l'hôte posé à la racine de MainActivity : la demande en cours (réelle ou simulée par le
 * panneau développeur) et le compteur des « entrées sur l'Accueil » (seuls instants où une montée réelle est évaluée).
 */
object LevelUpController {
    /** [debug] : simulée (panneau développeur) : n'écrit jamais l'XP ni le dernier niveau vu. */
    data class Request(val from: Int, val to: Int, val debug: Boolean, val id: Long)

    private val _request = MutableStateFlow<Request?>(null)
    val request: StateFlow<Request?> = _request.asStateFlow()

    private val _entries = MutableStateFlow(0)

    /** Compteur incrémenté à chaque entrée sur l'Accueil (retour d'un autre écran, retour de l'appli au premier plan, démarrage). */
    val entries: StateFlow<Int> = _entries.asStateFlow()

    private var nextId = 0L

    fun entered() = _entries.update { it + 1 }

    /** Montée réelle à jouer. */
    fun show(plan: LevelUpPlan) { _request.value = Request(plan.from, plan.to, debug = false, id = nextId++) }

    /** Scénario du panneau développeur : joue [from] → [to] sans toucher à l'XP réelle. */
    fun play(from: Int, to: Int) { _request.value = Request(from, to, debug = true, id = nextId++) }

    fun dismiss() { _request.value = null }

    @androidx.annotation.VisibleForTesting
    internal fun resetForTest() { _request.value = null; _entries.value = 0 }
}
