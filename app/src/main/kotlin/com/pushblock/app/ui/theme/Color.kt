package com.pushblock.app.ui.theme

import androidx.compose.ui.graphics.Color

/** Tokens de couleur de docs/DESIGN.md : source unique pour tous les écrans (thème toujours sombre). */
object PbColors {
    val Background = Color(0xFF131314)
    val Card = Color(0xFF1E1F20)
    /** Pastilles, éléments verrouillés. */
    val SurfaceHigh = Color(0xFF282A2C)
    /** Piste des barres de progression. */
    val Track = Color(0xFF333537)
    val Outline = Color(0xFF8E918F)
    val TextPrimary = Color(0xFFE3E3E3)
    val TextSecondary = Color(0xFFC4C7C5)

    val ButtonFill = Color(0xFF004A77)
    val OnButtonFill = Color(0xFFC2E7FF)
    val FabFill = Color(0xFFC2E7FF)
    val OnFab = Color(0xFF001D35)
    /** Onglet actif, liens. */
    val AccentBlue = Color(0xFFA8C7FA)

    val BadgeSuccess = Color(0xFF0F5223)
    val OnBadgeSuccess = Color(0xFFC4EED0)
    val BadgeWarning = Color(0xFF3A3200)
    val OnBadgeWarning = Color(0xFFFDE68A)
    val BadgeError = Color(0xFF5C1A16)
    val OnBadgeError = Color(0xFFFFDAD6)

    /** Couleurs d'usage (barres de temps, par rapport à la limite). */
    val UsageGreen = Color(0xFF6DD58C)
    val UsageYellow = Color(0xFFFDD663)
    val UsageOrange = Color(0xFFFFB870)
    val UsageRed = Color(0xFFF28B82)

    /** Flamme de la série. */
    val Flame = Color(0xFFFFB870)

    // Teintes de fond par onglet (dégradé vertical en haut de l'écran) ; Accueil et Réglages : aucune.
    val TintProgress = Color(0xFF2B2540)
    val TintJourney = Color(0xFF0E3B3A)

    // Progrès : sélecteur segmenté.
    val SegmentTrack = Color(0xFF2B2930)
    val SegmentActive = Color(0xFF004A77)
    val OnSegmentActive = Color(0xFFC2E7FF)

    val ProgressSegmentActive = Color(0xFF4A4458)
    val OnProgressSegmentActive = Color(0xFFE8DEF8)
    /** Progrès : ligne pointillée de la limite, rond clair du jour courant (texte sombre), bulle d'appui long. */
    val ChartLimitLine = Color(0xB3C4C7C5)
    val TodayRing = Color(0xFFE3E3E3)
    val OnTodayRing = Color(0xFF1E1F20)

    // Parcours.
    val JourneyAccent = Color(0xFF80D5D0)
    val JourneyContainer = Color(0xFF00504E)
    val OnJourneyContainer = Color(0xFFB4F1EC)
    val JourneyDone = Color(0xFF2E7D78)
    val JourneyDoneEdge = Color(0xFF1D5552)
    val JourneyLocked = Color(0xFF2A3433)
    val JourneyLockedEdge = Color(0xFF1A2120)
    val OnJourneyLocked = Color(0xFFA3A9A8)
    val JourneyPath = Color(0xFF3A4544)
    /** Numéro sombre du niveau en cours (sur #80D5D0). */
    val OnJourneyCurrent = Color(0xFF00201F)

    // Accueil : anneau des pompes, indicateur de pages, objectifs.
    val RingTrack = Color(0xFF2C2D2F)
    val RingProgress = Color(0xFF4FD6C9)
    val PagerDotInactive = Color(0xFF5B5E61)
    val GoalSeal = Color(0xFF34A853)
    val OnGoalSeal = Color(0xFF0D1F12)
    val OnAccentBlue = Color(0xFF062E6F)
}

/** Palette d'une tuile de module (Accueil) : fond, partie claire de la jauge, pastille, icône, libellé, valeur. */
data class TilePalette(
    val background: Color, val gaugeLight: Color, val capsule: Color, val icon: Color, val label: Color, val value: Color,
)

/** Palettes des tuiles, inspirées de Google Health (violet, sarcelle, gris, ambre, bleu). */
object PbTiles {
    val Purple = TilePalette(Color(0xFF8B5AC8), Color(0xFF8B5AC8), Color(0xFFE5CCFF), Color(0xFF3E1C6E), Color(0xFFF0E2FF), Color(0xFFF6ECFF))
    val Teal = TilePalette(Color(0xFF0A4C57), Color(0xFF0E7C8B), Color(0xFF062E35), Color(0xFF7FE3F2), Color(0xFFA3EEF8), Color(0xFFE3FBFF))
    val Gray = TilePalette(Color(0xFF36373A), Color(0xFF36373A), Color(0xFF232426), Color(0xFFC4C7C5), Color(0xFFC4C7C5), Color(0xFFE3E3E3))
    val Amber = TilePalette(Color(0xFF5C4300), Color(0xFF8A6700), Color(0xFF3A2B00), Color(0xFFFFD966), Color(0xFFFFE9A8), Color(0xFFFFF3CF))
    val Blue = TilePalette(Color(0xFF0B3AA0), Color(0xFF3367D6), Color(0xFF072A75), Color(0xFFAEC6FF), Color(0xFFDCE6FF), Color(0xFFEFF3FF))
}
