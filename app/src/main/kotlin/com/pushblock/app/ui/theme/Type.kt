package com.pushblock.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pushblock.app.R

/**
 * Google Sans Flex (SIL OFL 1.1, docs/ref/OFL_google_sans_flex.txt), police variable. Les axes de chaque style viennent d'un
 * balayage sur les captures Health (graisse de fût / capitale et largeur, voir docs/ref) : wght, ROND, opsz, wdth.
 */
@OptIn(ExperimentalTextApi::class)
internal fun flex(wght: Int, rond: Int, opsz: Int, wdth: Int) = FontFamily(
    Font(
        R.font.google_sans_flex, FontWeight.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(wght), FontVariation.Setting("ROND", rond.toFloat()),
            FontVariation.Setting("opsz", opsz.toFloat()), FontVariation.width(wdth.toFloat()),
        ),
    ),
)

/** Chiffre central de l'anneau. */
val HealthDigit = flex(wght = 460, rond = 100, opsz = 24, wdth = 100)
/** Valeur d'une tuile ("7h 8m"). */
val HealthValue = flex(wght = 445, rond = 100, opsz = 12, wdth = 90)
/** Libellé d'une tuile ("Heart rate"). */
val HealthLabel = flex(wght = 550, rond = 50, opsz = 12, wdth = 100)
/**
 * Écrans détail Progrès (docs/ref/progress/health_energy_*, health_sleep_*) : axes déduits par balayage (docs/ref/tools/fit_font.py : largeur et
 * masse d'encre d'un texte de la capture comparées à un rendu PIL de la police variable à hauteur d'encre égale) ; ROND = 100 partout.
 */
/** Phrases, titre, libellés, graduations (opsz 14, wdth 100, wght 425-450). */
val HealthBody = flex(wght = 440, rond = 100, opsz = 14, wdth = 100)
/** Ligne période et titres de liste (un peu plus gras que le corps). */
val HealthPeriod = flex(wght = 500, rond = 100, opsz = 16, wdth = 100)
/** Grand chiffre (« 2,504 », « 7h 45m » : les unités h/m sont de cette même police à 70 % de la taille). */
val HealthBig = flex(wght = 485, rond = 100, opsz = 24, wdth = 100)
/** Unités de texte en gras (« cal per day (avg) ») et en-têtes de liste. */
val HealthUnit = flex(wght = 620, rond = 100, opsz = 14, wdth = 95)
/** Valeur d'une rangée de liste (« 1,746 cal »). */
val HealthListValue = flex(wght = 540, rond = 100, opsz = 16, wdth = 100)
/** Axes des libellés courbes (Paint.fontVariationSettings) : haut, puis bas (un peu plus fin : leur fût mesure +6 % sinon). */
const val HEALTH_CURVED_TOP_AXES = "'wght' 725, 'ROND' 100, 'opsz' 18, 'wdth' 100"
const val HEALTH_CURVED_BOTTOM_AXES = "'wght' 690, 'ROND' 100, 'opsz' 18, 'wdth' 100"

/**
 * Typographie personnalisée PushBlock.
 * Utilise la police système par défaut avec des poids et tailles adaptés.
 */
val PushBlockTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Black,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.25).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 45.sp,
        lineHeight = 52.sp,
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
    ),
    // Phrase-résumé d'un onglet.
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 28.sp,
        lineHeight = 34.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ),
    // Titre d'onglet.
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
)

/** Styles de docs/DESIGN.md qui n'ont pas d'équivalent Material. */
object PbText {
    /** Sous-titre sous la phrase-résumé (couleur secondaire à appliquer). */
    val Subtitle = TextStyle(fontFamily = FontFamily.Default, fontSize = 16.sp, lineHeight = 23.sp)
    /** Grands chiffres (28 à 34 sp). */
    val BigNumber = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 34.sp, lineHeight = 40.sp)
    val Label = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 20.sp)
    val Badge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp)
}
