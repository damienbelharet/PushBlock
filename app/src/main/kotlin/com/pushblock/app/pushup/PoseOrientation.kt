package com.pushblock.app.pushup

/**
 * Remise des coordonnées dans le bon repère (pure Kotlin, testable).
 *
 * Chaîne complète :
 *  1. La rotation (imageInfo.rotationDegrees) est appliquée par ML Kit via
 *     InputImage.fromMediaImage(image, rotationDegrees) : les landmarks reviennent dans le repère
 *     de l'image REDRESSÉE (largeur/hauteur échangées pour 90°/270°) -> voir [uprightSize].
 *  2. Pour la caméra frontale, l'aperçu est affiché en miroir alors que l'image d'analyse ne l'est
 *     pas : on applique le miroir horizontal ([toDisplaySpace]) pour que PoseFrame, le squelette
 *     et ce que voit l'utilisateur soient dans le même repère. Les angles et l'inclinaison ne
 *     dépendent pas du miroir, mais la cohérence évite les erreurs d'affichage.
 */
object PoseOrientation {
    /** Taille (largeur, hauteur) de l'image après rotation [rotationDegrees] (multiple de 90). */
    fun uprightSize(imageWidth: Int, imageHeight: Int, rotationDegrees: Int): Pair<Int, Int> {
        val r = ((rotationDegrees % 360) + 360) % 360
        return if (r == 90 || r == 270) imageHeight to imageWidth else imageWidth to imageHeight
    }

    fun toDisplaySpace(
        x: Float, y: Float, likelihood: Float, uprightWidth: Int, mirror: Boolean,
    ): Landmark = Landmark(if (mirror) uprightWidth - x else x, y, likelihood)
}
