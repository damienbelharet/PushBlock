package com.pushblock.app.horloge

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.text.TextLayoutResult

/** Un texte affiché : boîte (px), nombre de lignes, drapeaux de défaut, et sa mise en page (lignes). */
class Mesure(
    val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float, val lines: Int, val flags: MutableList<String>,
    val layout: TextLayoutResult,
)

/**
 * Mesure chaque texte placé de l'écran (mêmes règles que `TypographieCaptureTest`) : points de suspension, mot coupé, ligne plus large que sa
 * boîte, lignes masquées, hors écran, rogné en hauteur, chevauchement de deux textes.
 */
object MesureTextes {
    fun mesurer(rule: ComposeContentTestRule): List<Mesure> {
        val width = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().resources.displayMetrics.widthPixels
        val nodes = rule.onAllNodes(SemanticsMatcher("texte") { it.config.contains(SemanticsActions.GetTextLayoutResult) }, useUnmergedTree = true)
            .fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
        val items = nodes.map { n ->
            val results = mutableListOf<TextLayoutResult>()
            n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val r = results.first()
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: r.layoutInput.text.text
            val b = n.boundsInRoot
            val flags = mutableListOf<String>()
            val txt = r.layoutInput.text.text
            if ((0 until r.lineCount).any { r.isLineEllipsized(it) }) flags += "points-de-suspension"
            if ((0 until r.lineCount - 1).any { i -> val e = r.getLineEnd(i, visibleEnd = false); e in 1 until txt.length && txt[e - 1].isLetterOrDigit() && txt[e].isLetterOrDigit() }) flags += "mot-coupé"
            if ((0 until r.lineCount).any { i -> r.getLineRight(i) - r.getLineLeft(i) > n.size.width + 1f }) flags += "plus-large-que-sa-boîte"
            if (r.lineCount > 0 && r.getLineEnd(r.lineCount - 1, visibleEnd = true) < txt.trimEnd().length) flags += "lignes-masquées"
            if (b.right > width + 1f || b.left < -1f) flags += "hors-écran"
            if (b.height < n.size.height - 1f) flags += "rogné-en-hauteur"
            Mesure(text.replace("\n", " ⏎ "), b.left, b.top, b.right, b.bottom, r.lineCount, flags, r)
        }
        for (i in items.indices) for (j in i + 1 until items.size) {
            val a = items[i]; val c = items[j]
            if (a.text.isBlank() || c.text.isBlank()) continue
            val w = minOf(a.right, c.right) - maxOf(a.left, c.left); val h = minOf(a.bottom, c.bottom) - maxOf(a.top, c.top)
            if (w > 3f && h > 3f && h > 0.25f * minOf(a.bottom - a.top, c.bottom - c.top)) { a.flags += "chevauche:«${c.text.take(24)}»"; c.flags += "chevauche:«${a.text.take(24)}»" }
        }
        return items
    }

    /** Ligne (dans [m]) du caractère [index] du texte mis en page. */
    fun lineOf(m: Mesure, index: Int): Int = m.layout.getLineForOffset(index)
}
