package com.pushblock.app.block

import androidx.lifecycle.ViewModel
import com.pushblock.app.pushup.DetectorSnapshot
import com.pushblock.app.pushup.PushUpDetector
import com.pushblock.app.pushup.ViewMode
import com.pushblock.app.time.ClockState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class BlockPage { BLOCK, CHALLENGE }

/** Origine du défi : écran de blocage (ou « Défi » de l'Accueil, même effet) ou défi libre de l'Accueil. */
enum class ChallengeKind { BLOCK, FREE }

/** Survit aux rotations : page affichée, détecteur (le même que l'écran de test, sans copie) et dernier snapshot. */
class ChallengeViewModel : ViewModel() {
    val detector = PushUpDetector()

    private val _page = MutableStateFlow(BlockPage.BLOCK)
    val page: StateFlow<BlockPage> = _page.asStateFlow()

    private val _viewMode = MutableStateFlow(ViewMode.FRONT)
    val viewMode: StateFlow<ViewMode> = _viewMode.asStateFlow()

    private val _snapshot = MutableStateFlow<DetectorSnapshot?>(null)
    val snapshot: StateFlow<DetectorSnapshot?> = _snapshot.asStateFlow()

    /** Pompes requises, figées au début du défi. */
    @Volatile
    var required: Int = BlockConfig.DEFAULT_PUSHUPS
        private set

    /** Bip à chaque pompe, figé au début du défi. */
    @Volatile
    var beepEnabled: Boolean = false
        private set

    /** Appli bloquée que ce défi débloque : seul son cumul sera remis à zéro. Figée au début du défi. */
    @Volatile
    var targetPackage: String? = null
        private set

    /** Origine du défi en cours (figée au début). */
    @Volatile
    var kind: ChallengeKind = ChallengeKind.BLOCK
        private set

    /** Minutes promises par le choix du défi libre (le gain réel est plafonné à la réussite). */
    @Volatile
    var rewardMinutes: Int = 0
        private set

    /** Nombre de séries du défi (1 hors « Séries ») et indice (0..) de la série en cours ; [required] = pompes par série. */
    @Volatile
    var sets: Int = 1
        private set

    @Volatile
    var setIndex: Int = 0
        private set

    /** Un défi lancé depuis l'Accueil est en cours (faux après une mort du processus : l'écran revient alors à l'Accueil). */
    @Volatile
    var active: Boolean = false

    private var succeeded = false

    fun onSnapshot(s: DetectorSnapshot) {
        _snapshot.value = s
    }

    /** Démarre un défi : mode retenu, compteur à zéro. */
    fun startChallenge(config: BlockConfig, challengesToday: Int, target: String?) {
        kind = ChallengeKind.BLOCK
        rewardMinutes = 0
        begin(config.requiredFor(challengesToday), target, config)
    }

    /** Démarre un défi libre de [pushUps] pompes pour [rewardMin] minutes (aucune appli bloquée : pas de cible). */
    fun startFreeChallenge(config: BlockConfig, pushUps: Int, rewardMin: Int) {
        kind = ChallengeKind.FREE
        rewardMinutes = rewardMin
        begin(pushUps, null, config)
    }

    /** Démarre « Séries » : [sets] séries de [pushUpsPerSet] pompes avec repos, [rewardMin] minutes à la toute fin (comme un défi libre). */
    fun startSeries(config: BlockConfig, pushUpsPerSet: Int, sets: Int, rewardMin: Int) {
        kind = ChallengeKind.FREE
        rewardMinutes = rewardMin
        begin(pushUpsPerSet, null, config, sets)
    }

    /** Série suivante : compteur à zéro, même défi. */
    fun nextSet() {
        setIndex++
        succeeded = false
        detector.reset()
        _snapshot.value = null
    }

    /** Jour de confiance au lancement du défi (P14 : minuit passé pendant un défi de blocage) ; null si l'horloge n'a pas encore avancé. */
    var startDay: Long? = null
        private set

    private fun begin(pushUps: Int, target: String?, config: BlockConfig, sets: Int = 1) {
        startDay = ClockState.today.value
        this.sets = sets
        setIndex = 0
        required = pushUps
        targetPackage = target
        active = true
        beepEnabled = config.beep
        succeeded = false
        applyMode(config.lastMode)
        detector.reset()
        _snapshot.value = null
        _page.value = BlockPage.CHALLENGE
    }

    fun showBlock() {
        _page.value = BlockPage.BLOCK
        _snapshot.value = null
    }

    fun setViewMode(mode: ViewMode) {
        applyMode(mode)
        _snapshot.value = null
    }

    private fun applyMode(mode: ViewMode) {
        if (mode != detector.viewMode) detector.setViewMode(mode)
        _viewMode.value = mode
    }

    /** Vrai une seule fois, quand le total atteint [required]. */
    fun consumeSuccess(count: Int): Boolean {
        if (succeeded || count < required) return false
        succeeded = true
        return true
    }
}
