package com.pushblock.app.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.mouvement.ResultPreviewController

/**
 * Hôte des scénarios de l'écran de fin du défi libre lancés par le panneau développeur (debug) : l'écran se dessine par-dessus tout, avec des valeurs
 * fabriquées ; il n'écrit rien (ni XP, ni dernier niveau vu, ni mémoire d'XP vue, ni temps gagné). « Terminer » et le retour le ferment.
 */
@Composable
fun ResultPreviewHost() {
    val request by ResultPreviewController.request.collectAsStateWithLifecycle()
    request?.let { r ->
        key(r.id) {
            BackHandler { ResultPreviewController.dismiss() }
            FreeChallengeResultScreen(r.view, onDone = { ResultPreviewController.dismiss() }, modifier = Modifier.fillMaxSize())
        }
    }
}
