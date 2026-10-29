package com.pushblock.app.pushup

enum class PushUpPhase {
    /** Pas de pose fiable ou pas en position de pompe : rien n'est compté. */
    NOT_IN_POSITION,
    UP,
    DOWN,
}

data class PushUpState(
    val count: Int = 0,
    val phase: PushUpPhase = PushUpPhase.NOT_IN_POSITION,
    val smoothedAngleDeg: Double? = null,
    /** Message à afficher à l'utilisateur (null si tout va bien). */
    val message: String? = PushUpCounter.MSG_GET_IN_POSITION,
    val side: BodySide? = null,
)

/**
 * Machine à états UP -> DOWN -> UP (+1) avec :
 *  - médian sur 3 frames (rejette un point aberrant isolé) puis filtre exponentiel réglable,
 *  - détection par amplitude relative (descente puis remontée d'au moins X°) et/ou seuils fixes,
 *  - garde-fou anti-triche (corps horizontal et aligné) avec tolérance : la série n'est invalidée
 *    qu'après [PushUpConfig.positionToleranceMs] consécutives hors position ; pendant ce délai les
 *    frames invalides sont ignorées (filtre et phase conservés),
 *  - côté retenu verrouillé tant que sa confiance ne reste pas sous le seuil [PushUpConfig.sideLockMs],
 *  - durée minimale de rep (sommet -> retour en haut) au lieu d'un debounce.
 * Logique pure, non thread-safe : appeler [process] depuis un seul thread.
 */
class PushUpCounter(
    config: PushUpConfig = PushUpConfig(),
    private val calculator: PoseAngleCalculator = PoseAngleCalculator(config),
) {
    var config: PushUpConfig = config
        private set

    /** Dernière mesure du côté retenu (même hors position ; null si côté illisible) : debug/enregistrement. */
    var lastMeasurement: PoseMeasurement? = null
        private set

    private val recent = ArrayDeque<Double>()
    private var ema: Double? = null

    private var lockedSide: BodySide? = null
    private var sideLowSinceMs: Long? = null
    private var invalidSinceMs: Long? = null

    private var peak = 0.0
    private var peakTimestampMs = 0L
    private var trough = 0.0

    var state: PushUpState = PushUpState()
        private set

    fun process(frame: PoseFrame): PushUpState {
        val t = frame.timestampMs
        val side = resolveSide(frame, t)
        val m = side?.let { calculator.measureSide(frame, it) }
        lastMeasurement = m
        if (m == null) return invalid(t, MSG_SIDE_VIEW, null)
        if (!m.isInPushUpPosition) return invalid(t, MSG_GET_IN_POSITION, m.side)
        invalidSinceMs = null

        val smoothed = filter(m.elbowAngleDeg)
        val c = config
        val useAbs = c.detectionMode != RepDetectionMode.RELATIVE
        val useRel = c.detectionMode != RepDetectionMode.ABSOLUTE
        var count = state.count
        var phase = state.phase
        when (phase) {
            PushUpPhase.NOT_IN_POSITION ->
                if (smoothed >= c.upAngleDeg) {
                    phase = PushUpPhase.UP
                    peak = smoothed; peakTimestampMs = t
                }
            PushUpPhase.UP -> {
                if (smoothed > peak) { peak = smoothed; peakTimestampMs = t }
                if ((useAbs && smoothed <= c.downAngleDeg) || (useRel && peak - smoothed >= c.repAmplitudeDeg)) {
                    phase = PushUpPhase.DOWN
                    trough = smoothed
                }
            }
            PushUpPhase.DOWN -> {
                if (smoothed < trough) trough = smoothed
                if ((useAbs && smoothed >= c.upAngleDeg) || (useRel && smoothed - trough >= c.repAmplitudeDeg)) {
                    phase = PushUpPhase.UP
                    if (t - peakTimestampMs >= c.minRepDurationMs) count++
                    peak = smoothed; peakTimestampMs = t
                }
            }
        }

        val message = if (phase == PushUpPhase.NOT_IN_POSITION) MSG_EXTEND_ARMS else null
        state = PushUpState(count, phase, smoothed, message, m.side)
        return state
    }

    /** Change les réglages à chaud : compteur, phase, filtre et verrou de côté sont conservés. */
    fun updateConfig(newConfig: PushUpConfig) {
        config = newConfig
        calculator.config = newConfig
    }

    /** Remet tout à zéro (compteur compris). */
    fun reset() {
        clearSeries()
        lastMeasurement = null
        state = PushUpState()
    }

    private fun clearSeries() {
        recent.clear()
        ema = null
        lockedSide = null
        sideLowSinceMs = null
        invalidSinceMs = null
    }

    /** Médian sur 3 puis exponentiel. */
    private fun filter(raw: Double): Double {
        recent.addLast(raw)
        while (recent.size > 3) recent.removeFirst()
        val med = when (recent.size) {
            3 -> recent.sorted()[1]
            2 -> recent.average()
            else -> raw
        }
        val prev = ema
        val out = if (prev == null) med else config.smoothingAlpha * med + (1 - config.smoothingAlpha) * prev
        ema = out
        return out
    }

    /**
     * Côté verrouillé : on ne change que si sa confiance reste sous le seuil pendant sideLockMs.
     * Retourne null si le côté courant est (temporairement) inutilisable.
     */
    private fun resolveSide(frame: PoseFrame, t: Long): BodySide? {
        val thr = config.minInFrameLikelihood
        val left = calculator.sideConfidence(frame, BodySide.LEFT)
        val right = calculator.sideConfidence(frame, BodySide.RIGHT)
        val best = if (left >= right) BodySide.LEFT else BodySide.RIGHT
        val locked = lockedSide
        if (locked == null) {
            val bestScore = maxOf(left, right)
            if (bestScore < thr) return null
            lockedSide = best
            sideLowSinceMs = null
            return best
        }
        val lockedScore = if (locked == BodySide.LEFT) left else right
        if (lockedScore >= thr) {
            sideLowSinceMs = null
            return locked
        }
        val since = sideLowSinceMs ?: t.also { sideLowSinceMs = it }
        if (t - since < config.sideLockMs) return null
        // Le côté verrouillé est perdu depuis assez longtemps : on bascule si l'autre est fiable.
        sideLowSinceMs = null
        val other = if (locked == BodySide.LEFT) BodySide.RIGHT else BodySide.LEFT
        val otherScore = if (other == BodySide.LEFT) left else right
        return if (otherScore >= thr) {
            lockedSide = other
            recent.clear(); ema = null // l'angle de l'autre côté peut différer : on repart propre
            other
        } else {
            lockedSide = null
            null
        }
    }

    /** Frame inutilisable : tolérée (état conservé) jusqu'à positionToleranceMs, puis série invalidée. */
    private fun invalid(t: Long, message: String, side: BodySide?): PushUpState {
        val since = invalidSinceMs ?: t.also { invalidSinceMs = it }
        if (state.phase == PushUpPhase.NOT_IN_POSITION || t - since >= config.positionToleranceMs) {
            return lostPosition(message, side)
        }
        state = state.copy(side = side ?: state.side)
        return state
    }

    private fun lostPosition(message: String, side: BodySide?): PushUpState {
        clearSeries()
        state = PushUpState(
            count = state.count,
            phase = PushUpPhase.NOT_IN_POSITION,
            smoothedAngleDeg = null,
            message = message,
            side = side,
        )
        return state
    }

    companion object {
        const val MSG_GET_IN_POSITION = "Mets-toi en position de pompe"
        const val MSG_SIDE_VIEW = "Place-toi de profil, en entier dans le cadre"
        const val MSG_EXTEND_ARMS = "Tends les bras pour commencer"
    }
}
