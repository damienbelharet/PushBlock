package com.pushblock.app.ui.screen

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.GaugeMemory
import com.pushblock.app.ui.components.GaugeShown
import com.pushblock.app.xp.StreakSeenRepository
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Session de l'Accueil (docs/PLAN_mouvement.md §21) : vit autant que l'ACTIVITÉ principale (fermer l'appli depuis les applis récentes la détruit ; le processus,
 * lui, survit grâce aux services : un singleton de processus ne conviendrait pas, ni `rememberSaveable`). Porte :
 * - l'[appearance] : la cascade ne joue qu'UNE fois par session (changer d'onglet, revenir d'un sous-écran ou du fond ne la rejoue pas) ;
 * - les dernières valeurs affichées par élément ([GaugeMemory]) : inchangée = posée, changée = cet élément seul glisse ;
 * - la dernière série vue pour la flamme (clé [FLAME], persistée dans le DataStore « journey » par [StreakSeenRepository], écriture attendue).
 */
class HomeSessionViewModel(private val app: Application) : AndroidViewModel(app), GaugeMemory {
    val appearance: Appearance = Appearance.session()

    /**
     * Apparition du hub Progrès (docs/PLAN_mouvement.md §23) : même mécanisme que celle de l'Accueil, un exemplaire distinct (autre zone défilante, autres cartes), même
     * session : une cascade par session, jamais de rejeu à l'aller-retour d'onglet. Ses valeurs mémorisées partagent [shown] sous des clés préfixées [PROGRESS].
     */
    val progressAppearance: Appearance = Appearance.session()

    /**
     * Apparition de l'écran Badges (docs/PLAN_mouvement.md §25) : une cascade par session, clés de mémoire préfixées [BADGES]. Les feuilles de famille ont chacune la leur
     * ([badgeSheetAppearance]) : la première ouverture de la session anime, les suivantes (retour de la feuille) sont posées.
     */
    val badgesAppearance: Appearance = Appearance.session()
    private val sheets = HashMap<String, Appearance>()

    fun badgeSheetAppearance(familyId: String): Appearance = sheets.getOrPut(familyId) { Appearance.session().also { it.tracker.reportCard(0, 0, true, 0L) } }

    private val shown = HashMap<String, GaugeShown>()

    /** Faux tant que la dernière série vue n'est pas chargée (l'apparition attend, comme pour le « dernier niveau vu »). */
    var streakLoaded by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            StreakSeenRepository.ensureLoaded(app)
            StreakSeenRepository.state.value?.value?.let { shown.putIfAbsent(FLAME, GaugeShown(0f, it.toFloat())) }
            streakLoaded = true
        }
    }

    override fun last(key: String): GaugeShown? = shown[key]

    override fun put(key: String, value: GaugeShown) {
        val previous = shown.put(key, value)
        if (key == FLAME && previous != value) rememberStreak(value.number.toInt())
    }

    /** Série vue : écrite (et attendue, même si l'activité disparaît) puis publiée par le dépôt. */
    fun rememberStreak(value: Int) {
        // ATOMIC + NonCancellable : l'écriture va jusqu'au bout même si l'activité (donc ce ViewModel) est détruite juste après.
        viewModelScope.launch(start = CoroutineStart.ATOMIC) { withContext(NonCancellable) { StreakSeenRepository.acknowledge(app, value) } }
    }

    companion object {
        const val FLAME = "flame"
        /** Préfixe des clés de mémoire du hub Progrès (« progres/<métrique>/value », « progres/<métrique>/bar:3 »…). */
        const val PROGRESS = "progres/"
        /** Préfixe des clés de mémoire de l'écran Badges (« badges/tiers », « badges/pompes/count », « badges/pompes/sheet:bar »…). */
        const val BADGES = "badges/"
    }
}
