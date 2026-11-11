package com.pushblock.app.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer

/** Texte réellement dessiné par un [StableText] à cet instant (propriété de sémantique propre, que les lecteurs d'écran n'annoncent pas) : sert aux tests. */
val ShownText = SemanticsPropertyKey<String>("ShownText")
var SemanticsPropertyReceiver.shownText by ShownText

/**
 * Texte qui change à chaque image (chiffre qui défile) dans une mise en page calculée sur le texte FINAL ([finalText]) : la largeur occupée est celle du texte final,
 * le texte courant [text] est dessiné dedans, aligné à gauche, sans jamais la faire varier (« 59 min » → « 1 h » → « 1 h 58 min » : rien ne bouge). Un seul texte à
 * l'écran. TalkBack lit toujours la valeur FINALE ([finalText]) : la sémantique remplace le texte courant par le texte final (la fusion avec la carte parente garde
 * ainsi titre, valeur et phrase), jamais l'image courante.
 */
@Composable
fun StableText(text: AnnotatedString, finalText: AnnotatedString, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current
    val finalWidth = remember(finalText, style) { measurer.measure(finalText, style, softWrap = false, maxLines = 1).size.width }
    Text(
        text,
        modifier.clearAndSetSemantics { this.text = finalText; shownText = text.text }.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0))
            val w = maxOf(finalWidth, placeable.width).coerceIn(constraints.minWidth, constraints.maxWidth)
            layout(w, placeable.height, mapOf(FirstBaseline to placeable[FirstBaseline], LastBaseline to placeable[LastBaseline])) { placeable.place(0, 0) }
        },
        maxLines = 1,
    )
}
