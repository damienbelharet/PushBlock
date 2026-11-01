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
 * Google Sans Flex (SIL OFL 1.1, docs/ref/OFL_google_sans_flex.txt), police variable EMBARQUÉE (res/font/google_sans_flex.ttf : aucune police
 * téléchargeable, donc disponible hors ligne et au premier lancement). Les axes de chaque style viennent d'un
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

/** Décalage entre la graisse demandée (FontWeight) et l'axe wght : Normal 400 -> 440 = `HealthBody`, Medium 500 -> 540 = `HealthListValue`. */
internal const val PB_WEIGHT_OFFSET = 40

/**
 * Famille de TOUTE l'appli : une `Font` par graisse (100 à 900), chacune avec son axe wght, ROND 100 et les mêmes opsz / wdth que le Parcours.
 * Sans cela, un `fontWeight = Medium / SemiBold / Bold` sur une famille à graisse fixe serait rendu en gras synthétique ou ignoré.
 */
@OptIn(ExperimentalTextApi::class)
internal fun pbFamily(opsz: Int, wdth: Int = 100, rond: Int = 100) = FontFamily(
    (1..9).map { i ->
        val weight = i * 100
        Font(
            R.font.google_sans_flex, FontWeight(weight),
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight + PB_WEIGHT_OFFSET), FontVariation.Setting("ROND", rond.toFloat()),
                FontVariation.Setting("opsz", opsz.toFloat()), FontVariation.width(wdth.toFloat()),
            ),
        )
    },
)

/** Texte courant (opsz 14, comme `HealthBody`). */
val PbFontBody = pbFamily(opsz = 14)
/** Titres et grands chiffres (opsz 24, comme `HealthBig` / `HealthDigit`). */
val PbFontDisplay = pbFamily(opsz = 24)

/** Chiffres à chasse fixe (fonctionnalité OpenType `tnum`) : tous les chiffres ont la même largeur, un nombre qui change ne fait pas bouger le texte autour. */
const val TNUM = "tnum"

/**
 * Style courant + chiffres à chasse fixe. À utiliser pour `Text(style = ...)` : un `style` passé à `Text` REMPLACE le style du thème (famille comprise),
 * il ne s'y ajoute pas ; partir de `LocalTextStyle` garde la famille, l'interligne et l'espacement de l'appli.
 */
@androidx.compose.runtime.Composable
fun tnumStyle(): TextStyle = androidx.compose.material3.LocalTextStyle.current.copy(fontFeatureSettings = TNUM)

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
/**
 * Familles de l'écran « LEVEL UP ! » (axes de la maquette, ROND 0) : créées UNE fois pour toute l'appli. Une `FontFamily` recréée à chaque composition
 * recharge une fonte variable de 3,9 Mo (mémoire native des Typeface, non rendue tant que le ramasse-miettes ne passe pas).
 */
val LevelUpTitleFont = flex(wght = 850, rond = 0, opsz = 46, wdth = 100)
val LevelUpNumberFont = flex(wght = 500, rond = 0, opsz = 48, wdth = 100)
val LevelUpChipFont = flex(wght = 700, rond = 0, opsz = 15, wdth = 100)
val LevelUpNameFont = flex(wght = 600, rond = 0, opsz = 40, wdth = 100)
val LevelUpPhraseFont = flex(wght = 400, rond = 0, opsz = 19, wdth = 100)
val LevelUpButtonFont = flex(wght = 600, rond = 0, opsz = 18, wdth = 100)
/** Axes des libellés courbes (Paint.fontVariationSettings) : haut, puis bas (un peu plus fin : leur fût mesure +6 % sinon). */
const val HEALTH_CURVED_TOP_AXES = "'wght' 725, 'ROND' 100, 'opsz' 18, 'wdth' 100"
const val HEALTH_CURVED_BOTTOM_AXES = "'wght' 690, 'ROND' 100, 'opsz' 18, 'wdth' 100"

/**
 * Typographie PushBlock : tous les styles Material en Google Sans Flex (famille embarquée, ROND 100). Tailles, interlignes et espacements
 * inchangés par rapport à l'ancienne version en Roboto.
 */
val PushBlockTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = PbFontDisplay,
        fontWeight = FontWeight.Black,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.25).sp
    ),
    displayMedium = TextStyle(
        fontFamily = PbFontDisplay,
        fontWeight = FontWeight.Bold,
        fontSize = 45.sp,
        lineHeight = 52.sp,
    ),
    displaySmall = TextStyle(
        fontFamily = PbFontDisplay,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = PbFontDisplay,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
    ),
    // Phrase-résumé d'un onglet.
    headlineMedium = TextStyle(
        fontFamily = PbFontDisplay,
        fontWeight = FontWeight.Medium,
        fontSize = 28.sp,
        lineHeight = 34.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = PbFontDisplay,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ),
    // Titre d'onglet.
    titleLarge = TextStyle(
        fontFamily = PbFontDisplay,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = PbFontBody,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    // Les trois styles que Material laissait aux valeurs par défaut (police système) : mêmes tailles qu'avant, famille de l'appli.
    titleSmall = TextStyle(
        fontFamily = PbFontBody,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodySmall = TextStyle(
        fontFamily = PbFontBody,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelMedium = TextStyle(
        fontFamily = PbFontBody,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = PbFontBody,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = PbFontBody,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp
    ),
    labelLarge = TextStyle(
        fontFamily = PbFontBody,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = PbFontBody,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
)

/** Styles de docs/DESIGN.md qui n'ont pas d'équivalent Material (même famille que Material). */
object PbText {
    /** Sous-titre sous la phrase-résumé (couleur secondaire à appliquer). */
    val Subtitle = TextStyle(fontFamily = PbFontBody, fontSize = 16.sp, lineHeight = 23.sp)
    /** Grands chiffres (28 à 34 sp). */
    val BigNumber = TextStyle(fontFamily = PbFontDisplay, fontWeight = FontWeight.Normal, fontSize = 34.sp, lineHeight = 40.sp)
    val Label = TextStyle(fontFamily = PbFontBody, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 20.sp)
    val Badge = TextStyle(fontFamily = PbFontBody, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp)
}
