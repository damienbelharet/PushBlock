package com.pushblock.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Constraints
import com.pushblock.app.ui.theme.TNUM
import kotlin.math.roundToInt

/**
 * Texte dont UN nombre défile ([shown] de 0 à [final], `tnum`) dans une mise en page calculée sur le texte FINAL (`format(final)`), sur une ou plusieurs lignes :
 * le texte final est posé en transparent (il fixe la taille, les retours à la ligne et l'ellipse), le texte courant est dessiné par-dessus, aligné sur la même
 * ligne et coupé aux MÊMES endroits (la fin du texte courant est celle du texte final : seul le nombre du début change). Rien ne bouge pendant le défilement.
 * TalkBack lit toujours la valeur FINALE ; les tests lisent aussi le texte dessiné ([ShownText]) et la mise en page finale (`GetTextLayoutResult`).
 * [textAlign] au centre ou à droite : le texte courant part du début de la ligne finale (une seule ligne ; sur plusieurs lignes, le texte final est posé tel quel).
 */
@Composable
fun StableCountText(
    shown: Int, final: Int, format: (Int) -> String, modifier: Modifier = Modifier,
    fontFamily: FontFamily? = null, fontSize: TextUnit = TextUnit.Unspecified, color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Start, maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip,
) {
    val finalText = format(final)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val lay = layout
    val current = if (shown == final) finalText else format(shown)
    val drawn = StableCount.drawnText(current, finalText, lay?.lineCount ?: 1, lay?.let { if (it.lineCount > 1) finalText.substring(it.getLineEnd(0, visibleEnd = false).coerceIn(0, finalText.length)) else "" } ?: "", textAlign == TextAlign.Start)
    val style = LocalTextStyle.current.copy(fontFeatureSettings = TNUM)
    val left = if (textAlign != TextAlign.Start && lay != null && lay.lineCount == 1) lay.getLineLeft(0).roundToInt() else 0
    Box(
        modifier.clearAndSetSemantics {
            text = AnnotatedString(finalText)
            shownText = drawn
            getTextLayoutResult { out -> layout?.let { out.add(it); true } ?: false }
        },
    ) {
        Text(
            finalText, if (textAlign == TextAlign.Center) Modifier.fillMaxWidth() else Modifier, color = Color.Transparent, fontSize = fontSize, fontFamily = fontFamily,
            textAlign = textAlign, maxLines = maxLines, overflow = overflow, style = style, onTextLayout = { layout = it },
        )
        if (shown == final) {
            // Posé : exactement la même mise en page que le texte final (mêmes contraintes, même alignement) : identique au pixel à l'état sans animation.
            Text(
                finalText, if (textAlign == TextAlign.Center) Modifier.fillMaxWidth() else Modifier, color = color, fontSize = fontSize, fontFamily = fontFamily,
                textAlign = textAlign, maxLines = maxLines, overflow = overflow, style = style,
            )
        } else {
            Text(
                drawn, Modifier.layout { m, _ ->
                    val p = m.measure(Constraints())
                    layout(0, 0) { p.place(left, 0) }
                }, color = color, fontSize = fontSize, fontFamily = fontFamily, softWrap = false, maxLines = Int.MAX_VALUE, style = style,
            )
        }
    }
}

/** Règle pure du texte dessiné par [StableCountText] (testée). */
object StableCount {
    /**
     * Texte à dessiner. [rest] : le texte final après la première ligne (vide si une seule ligne). Une seule ligne, ou texte courant égal au final : le courant tel quel ;
     * plusieurs lignes alignées au début : le courant dont la fin est [rest], avec un saut de ligne juste avant (mêmes coupures que le texte final) ; sinon (centré ou
     * à droite sur plusieurs lignes, ou fin différente) : le texte final.
     */
    fun drawnText(current: String, final: String, lineCount: Int, rest: String, startAligned: Boolean): String = when {
        current == final || lineCount <= 1 -> current
        !startAligned -> final
        rest.isNotEmpty() && current.endsWith(rest) -> current.dropLast(rest.length) + "\n" + rest
        else -> final
    }
}
