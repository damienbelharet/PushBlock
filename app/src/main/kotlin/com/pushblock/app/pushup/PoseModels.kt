package com.pushblock.app.pushup

/**
 * Modèles de pose 100 % Kotlin (aucune dépendance Android / ML Kit) pour pouvoir tester
 * la détection sans caméra. L'adaptateur ML Kit -> PoseFrame arrivera à l'étape 3.
 */
enum class BodySide { LEFT, RIGHT }

enum class LandmarkType {
    NOSE,
    LEFT_SHOULDER, LEFT_ELBOW, LEFT_WRIST, LEFT_HIP, LEFT_ANKLE,
    RIGHT_SHOULDER, RIGHT_ELBOW, RIGHT_WRIST, RIGHT_HIP, RIGHT_ANKLE,
}

/**
 * Coordonnées dans le repère image (y vers le bas), [inFrameLikelihood] dans 0..1.
 * [z] = position3D.z de ML Kit (même échelle que x ; plus petit = plus près de la caméra), 0 si inconnu.
 */
data class Landmark(val x: Float, val y: Float, val inFrameLikelihood: Float, val z: Float = 0f)

data class PoseFrame(val timestampMs: Long, val landmarks: Map<LandmarkType, Landmark>)

/** Mode de vue du test : téléphone de profil (angle de coude 2D) ou face à l'utilisateur (signaux normalisés). */
enum class ViewMode { PROFILE, FRONT }

/** Façon de détecter une répétition. */
enum class RepDetectionMode {
    /** Descente puis remontée d'au moins [PushUpConfig.repAmplitudeDeg] (indépendant des seuils fixes). */
    RELATIVE,
    /** Seuils fixes uniquement : < [PushUpConfig.downAngleDeg] puis > [PushUpConfig.upAngleDeg]. */
    ABSOLUTE,
    /** Le premier des deux critères (fixe ou relatif) qui se déclenche fait foi. */
    EITHER,
}

/** Paramètres configurables de la détection (valeurs par défaut = cahier des charges). */
data class PushUpConfig(
    /** Seuil de confiance minimal pour qu'un côté soit utilisable. */
    val minInFrameLikelihood: Float = 0.6f,
    /** Angle du coude au-dessus duquel on est "en haut" (bras tendus). Sert aussi à démarrer. */
    val upAngleDeg: Double = 155.0,
    /** Angle du coude en dessous duquel on est "en bas" (modes ABSOLUTE / EITHER). */
    val downAngleDeg: Double = 90.0,
    /**
     * Coefficient du filtre exponentiel (0.05..1) : lissé = alpha*brut + (1-alpha)*lissé.
     * 1 = aucun lissage ; 0.5 ~ 1 frame de retard à 25 FPS. Un médian sur 3 frames précède le filtre.
     */
    val smoothingAlpha: Double = 0.5,
    /** Durée minimale d'une rep (sommet -> retour en haut) pour être comptée. */
    val minRepDurationMs: Long = 350,
    /** Inclinaison max du corps (épaule->cheville) par rapport à l'horizontale. */
    val maxBodyTiltDeg: Double = 35.0,
    /** Angle épaule-hanche-cheville minimal (corps aligné, pas de dos cassé). */
    val minBodyAlignmentDeg: Double = 140.0,
    /** Durée hors position (ou côté illisible) tolérée avant d'invalider la série. */
    val positionToleranceMs: Long = 400,
    /** Durée pendant laquelle le côté retenu doit rester sous le seuil de confiance avant de changer. */
    val sideLockMs: Long = 500,
    val detectionMode: RepDetectionMode = RepDetectionMode.RELATIVE,
    /** Amplitude X (degrés) de la descente puis de la remontée en mode RELATIVE / EITHER. */
    val repAmplitudeDeg: Double = 50.0,
) {
    init {
        require(smoothingAlpha > 0.0 && smoothingAlpha <= 1.0) { "smoothingAlpha doit être dans ]0, 1]" }
        require(downAngleDeg < upAngleDeg) { "downAngleDeg doit être < upAngleDeg" }
        require(repAmplitudeDeg > 0.0) { "repAmplitudeDeg doit être > 0" }
    }
}
