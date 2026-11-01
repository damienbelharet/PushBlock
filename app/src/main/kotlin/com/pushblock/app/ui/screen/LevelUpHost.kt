package com.pushblock.app.ui.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.levelup.LevelUpController
import com.pushblock.app.xp.LevelSeenRepository
import com.pushblock.app.xp.LevelUpDecision
import com.pushblock.app.xp.LevelUpTrigger
import com.pushblock.app.xp.XpRepository
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

/**
 * Hôte de l'écran de montée de niveau, posé à la racine de MainActivity (jamais dans l'activité de blocage). Il enveloppe le contenu de l'appli
 * ([content]) et dessine l'écran PAR-DESSUS quand une montée est demandée ; pendant ce temps l'arrière-plan est masqué à TalkBack.
 *
 * Une montée RÉELLE n'est évaluée qu'à des instants d'entrée sur l'Accueil ([LevelUpController.entered] : retour d'un autre écran, retour de l'appli
 * au premier plan, démarrage), jamais quand l'XP change pendant qu'on est déjà sur l'Accueil : voir [LevelUpTrigger]. [onHome] = l'Accueil est
 * l'écran courant. Les scénarios du panneau développeur ([LevelUpController.play]) s'affichent n'importe où et n'écrivent rien.
 */
@Composable
fun LevelUpHost(onHome: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val request by LevelUpController.request.collectAsStateWithLifecycle()
    val onHomeNow by rememberUpdatedState(onHome)
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        LevelUpController.entries.collectLatest {
            XpRepository.state.first { it.ready }
            LevelSeenRepository.ensureLoaded(context)
            repeat(2) { // une mise en cohérence silencieuse (premier lancement, XP remise à zéro), puis la vraie décision
                val level = XpRepository.state.value.level
                val decision = LevelUpTrigger.decide(
                    onHome = onHomeNow, resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED), ready = true,
                    seen = LevelSeenRepository.state.value, level = level, active = LevelUpController.request.value != null,
                )
                when (decision) {
                    LevelUpDecision.Reconcile -> LevelSeenRepository.reconcile(context, level)
                    is LevelUpDecision.Show -> { LevelUpController.show(decision.plan); return@collectLatest }
                    LevelUpDecision.Nothing -> return@collectLatest
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().then(if (request != null) Modifier.clearAndSetSemantics { } else Modifier)) { content() }
        request?.let { r ->
            key(r.id) {
                LevelUpScreen(
                    r.from, r.to,
                    // L'écran se ferme seulement une fois « vu » écrit (attendu, pas de lancement sans suite) ; NonCancellable : quitter l'écran
                    // ne doit pas interrompre l'écriture.
                    onContinue = {
                        scope.launch {
                            if (!r.debug) withContext(NonCancellable) { LevelSeenRepository.acknowledge(context, r.to) }
                            LevelUpController.dismiss()
                        }
                    },
                    onFinal = { if (!r.debug) scope.launch { withContext(NonCancellable) { LevelSeenRepository.acknowledge(context, r.to) } } },
                )
            }
        }
    }
}
