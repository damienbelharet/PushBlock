package com.pushblock.app.journey

import androidx.compose.ui.geometry.Offset
import kotlin.math.sqrt

/**
 * Géométrie du tracé en S (pure, testée). Chaque ligne de la liste dessine SON morceau : une moitié basse (du bord bas de la ligne au centre de
 * son nœud) et une moitié haute (du centre du nœud au bord haut). Le tracé reste continu même si les lignes n'ont pas la même hauteur : à la
 * jonction de deux lignes les deux moitiés passent au même abscisse (milieu des deux nœuds) avec la même tangente, calculée à partir des seules
 * abscisses et d'un dénivelé de référence commun, jamais de la hauteur du voisin.
 */
object ParcoursPath {
    const val LEFT = 0.27f
    const val RIGHT = 0.73f

    /** Part de la demi-hauteur de ligne que le tracé garde (quasi) vertical en quittant un nœud : plus elle est grande, plus il laisse la place au libellé. */
    const val REACH = 0.62f

    /** Position horizontale du centre du nœud d'indice [index] (part de la largeur) : alterne gauche / droite, d'où le S. */
    fun centerFraction(index: Int): Float = if (index % 2 == 0) LEFT else RIGHT

    /** Nœud à gauche : son libellé est à droite. */
    fun isLeft(index: Int): Boolean = index % 2 == 0

    /** Courbe de Bézier cubique. */
    data class Curve(val p0: Offset, val c1: Offset, val c2: Offset, val p3: Offset)

    /**
     * Tangente unitaire du tracé à la jonction entre un nœud d'abscisse [xBelow] et le nœud d'au-dessus d'abscisse [xAbove] (sens de la montée,
     * y vers le haut négatif) : celle de la courbe de Bézier à tangentes verticales entre les deux nœuds, à mi-parcours, avec le dénivelé [rise].
     */
    fun junctionTangent(xBelow: Float, xAbove: Float, rise: Float): Offset {
        val dx = 2f * (xAbove - xBelow)
        val dy = -rise
        val n = sqrt(dx * dx + dy * dy)
        return Offset(dx / n, dy / n)
    }

    /**
     * Moitié basse de la ligne [index] : du centre du nœud (tangente verticale) au milieu du bord bas ([height] = hauteur de la ligne, [cy] = ordonnée
     * du centre du nœud). Null pour la première ligne (le chemin commence au niveau 1).
     */
    fun lowerHalf(index: Int, width: Float, height: Float, cy: Float, rise: Float): Curve? {
        if (index <= 0) return null
        val x = centerFraction(index) * width
        val xPrev = centerFraction(index - 1) * width
        val m = Offset((x + xPrev) / 2f, height)
        val t = junctionTangent(xPrev, x, rise)
        val reach = REACH * (height - cy)
        return Curve(Offset(x, cy), Offset(x, cy + reach), m + t * reach, m)
    }

    /** Moitié haute de la ligne [index] : du centre du nœud au milieu du bord haut. Null pour la dernière ligne ([count] lignes). */
    fun upperHalf(index: Int, count: Int, width: Float, cy: Float, rise: Float): Curve? {
        if (index >= count - 1) return null
        val x = centerFraction(index) * width
        val xNext = centerFraction(index + 1) * width
        val m = Offset((x + xNext) / 2f, 0f)
        val t = junctionTangent(x, xNext, rise)
        val reach = REACH * cy
        return Curve(Offset(x, cy), Offset(x, cy - reach), m - t * reach, m)
    }

    /** Moitié basse pleine ? La liaison entre le nœud i − 1 et le nœud i est pleine quand i est au plus le niveau courant. */
    fun lowerSolid(index: Int, pathIndex: Int): Boolean = index <= pathIndex

    /** Moitié haute pleine ? La liaison entre i et i + 1 est pleine quand i est strictement sous le niveau courant. */
    fun upperSolid(index: Int, pathIndex: Int): Boolean = index < pathIndex

    /** Points échantillonnés d'une courbe (tests de collision et de continuité). */
    fun sample(c: Curve, steps: Int = 24): List<Offset> = (0..steps).map { i ->
        val t = i / steps.toFloat()
        val u = 1f - t
        c.p0 * (u * u * u) + c.c1 * (3f * u * u * t) + c.c2 * (3f * u * t * t) + c.p3 * (t * t * t)
    }
}
