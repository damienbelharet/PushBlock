package com.pushblock.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.HealthBody
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Snackbar M3 (fond [PbColors.SnackbarContainer], texte [PbColors.Background] : pas les couleurs inverses par défaut), sans action, durée courte. Dimensions = tokens de material3 1.4.0
 * (docs/PLAN_objectifs.md §7) : hauteur 48 dp (1 ligne) / 68 dp (2 lignes), coins 4 dp, élévation 6 dp, bodyMedium 14 sp / 20 sp.
 */
class PbSnackbarState(val host: SnackbarHostState, private val scope: CoroutineScope) {
    /** Affiche [message] ; la snackbar en cours est retirée d'abord (pas de file d'attente). */
    fun show(message: String) {
        host.currentSnackbarData?.dismiss()
        scope.launch { host.showSnackbar(message, duration = SnackbarDuration.Short) }
    }

    /** Affiche [message] sans retirer la snackbar en cours (file d'attente) et attend qu'elle disparaisse ; annulée avec sa coroutine. */
    suspend fun showAndAwait(message: String) {
        host.showSnackbar(message, duration = SnackbarDuration.Short)
    }
}

@Composable
fun rememberPbSnackbarState(): PbSnackbarState {
    val scope = rememberCoroutineScope()
    return remember { PbSnackbarState(SnackbarHostState(), scope) }
}

/** Textes des snackbars de l'Accueil (partagés avec les boutons d'essai des Outils développeur). */
object PbMessages {
    /** « Badge Série de 7 jours · +50 XP ». */
    fun badgeUnlocked(title: String, xp: Int) = "Badge $title · +${com.pushblock.app.xp.FrNumber.format(xp)} XP"

    const val NO_BLOCKED_APP = "Aucune appli bloquée. Garde tes jokers pour plus tard."
    const val NO_JOKER_LEFT = "Plus de joker aujourd'hui"
    const val NO_MONITORED_APP = "Aucune appli surveillée"
}

/** Debug seulement : message à afficher à l'arrivée sur l'Accueil (bouton d'essai des Outils développeur, qui n'ont pas la barre du bas). */
object DebugSnackbar {
    val pending = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
}

/** État fourni par l'écran qui porte l'hôte (MainShell, Modifier l'accueil) ; absent hors de ces écrans. */
val LocalPbSnackbar = compositionLocalOf<PbSnackbarState?> { null }

/** Coins de la spec M3 (« extra small » = 4 dp) : le thème PushBlock redéfinit extraSmall à 10 dp, donc forme explicite. */
private val SnackbarShape = RoundedCornerShape(4.dp)

/** Token bodyMedium (14 sp / 20 sp / 0,25 sp) en Google Sans Flex : wght 440, opsz 14, wdth 100, ROND 100 (`HealthBody`). */
private val SnackbarText = TextStyle(fontFamily = HealthBody, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.25.sp)

/** Marges extérieures : aucun token M3 (la bibliothèque n'en met pas) ; choix PushBlock. */
private val SideMargin = 16.dp
private val BottomMargin = 8.dp

/** À placer dans le conteneur du contenu, juste au-dessus de la barre du bas ; se cale en bas au centre. */
@Composable
fun PbSnackbarHost(state: PbSnackbarState, modifier: Modifier = Modifier) {
    Box(modifier.padding(start = SideMargin, end = SideMargin, bottom = BottomMargin), contentAlignment = Alignment.BottomCenter) {
        SnackbarHost(state.host) { data ->
            Snackbar(shape = SnackbarShape, containerColor = PbColors.SnackbarContainer, contentColor = PbColors.Background) {
                Text(data.visuals.message, style = SnackbarText)
            }
        }
    }
}
