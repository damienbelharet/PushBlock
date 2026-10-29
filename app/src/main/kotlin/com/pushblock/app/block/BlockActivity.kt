package com.pushblock.app.block

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.usage.UsageTracker
import kotlinx.coroutines.launch

/**
 * Écran de blocage puis défi de pompes. Lancé par le service d'accessibilité (singleTask, tâche dédiée,
 * absent des Récents). Retour désactivé sur l'écran de blocage ; Accueil reste possible.
 */
class BlockActivity : ComponentActivity() {
    private val vm: ChallengeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            BlockSettings.ensureLoaded(applicationContext)
            UsageTracker.ensureLoaded(applicationContext)
        }
        setContent {
            PushBlockTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val page by vm.page.collectAsStateWithLifecycle()
                    val config by BlockSettings.config.collectAsStateWithLifecycle()
                    val usage by UsageTracker.state.collectAsStateWithLifecycle()
                    when (page) {
                        BlockPage.BLOCK -> {
                            BackHandler { } // le bouton retour ne ferme pas l'écran de blocage
                            BlockScreen(
                                config.requiredFor(usage.challengesToday),
                                ChallengeProgression.label(usage.challengesToday, config.progressive),
                                usage.emergencyLeft,
                                onStart = { vm.startChallenge(BlockSettings.config.value, UsageTracker.state.value.challengesToday) },
                                onEmergency = ::onEmergency,
                            )
                        }
                        BlockPage.CHALLENGE -> {
                            BackHandler { vm.showBlock() }
                            // Le mode choisi ne vaut que pour ce défi : le mode de départ est un réglage.
                            ChallengeScreen(vm, onModeChosen = { mode -> vm.setViewMode(mode) }, onSuccess = ::onChallengeSuccess)
                        }
                    }
                }
            }
        }
    }

    /** Déblocage d'urgence confirmé : grâce sans remise à zéro du cumul, le blocage reviendra à la fin. */
    private fun onEmergency() {
        val ok = UsageTracker.useEmergency(BlockSettings.config.value.emergencyMs)
        Log.i("PushBlockA11y", "Déblocage d'urgence (activité) : ${if (ok) "accordé" else "refusé, plus d'urgence"}")
        if (ok) finish()
    }

    private fun onChallengeSuccess() {
        val grace = BlockSettings.config.value.graceMs
        Log.i("PushBlockA11y", "Défi réussi : cumul à 0, grâce ${grace / 1000} s")
        UsageTracker.completeChallenge(grace, vm.required)
        finish()
    }

    /** Relancé par le service (CLEAR_TOP) : on repart toujours de l'écran de blocage. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        vm.showBlock()
    }

    override fun onStart() {
        super.onStart()
        BlockUiState.activityVisible = true
    }

    override fun onStop() {
        BlockUiState.activityVisible = false
        // Accueil pendant le défi : la caméra est libérée, au retour on repart de l'écran de blocage.
        if (!isChangingConfigurations) vm.showBlock()
        super.onStop()
    }
}
