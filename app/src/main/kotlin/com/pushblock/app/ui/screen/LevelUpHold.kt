package com.pushblock.app.ui.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.levelup.LevelUpController
import com.pushblock.app.xp.LevelSeenRepository
import com.pushblock.app.xp.XpRepository

/**
 * Une montée de niveau est à jouer, ou va s'afficher par-dessus (niveau actuel au-dessus du dernier niveau vu, ou chargement du « vu » en cours ; les scénarios du
 * panneau développeur ne retiennent rien). Vaut pour tout `MainShell` (Accueil ET hub Progrès : `LevelUpHost` se dessine par-dessus quel que soit l'onglet) :
 * tout ce qui va s'animer attend la fermeture du voile (`AppearanceGate`).
 */
@Composable
fun rememberLevelUpHold(): Boolean {
    val context = LocalContext.current
    val xp by XpRepository.state.collectAsStateWithLifecycle()
    val levelSeen by LevelSeenRepository.state.collectAsStateWithLifecycle()
    val levelUpRequest by LevelUpController.request.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { LevelSeenRepository.ensureLoaded(context) }
    return levelSeen == null || levelSeen?.pending(xp.level) != null || levelUpRequest?.debug == false
}
