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
    /** Fond de la snackbar (texte = [Background]). */
    val SnackbarContainer = Color(0xFFE2E2E2)
    val TextSecondary = Color(0xFFC4C7C5)
    /** Changement de réglage en attente pour demain (texte + icône horloge) : jamais de rouge, réservé à « Blocage en cours… ». */
    val PendingText = Color(0xFFC2E7FF)

    val ButtonFill = Color(0xFF004A77)
    val OnButtonFill = Color(0xFFC2E7FF)
    val FabFill = Color(0xFFC2E7FF)
    val OnFab = Color(0xFF001D35)
    /** Onglet actif, liens. */
    val AccentBlue = Color(0xFFA8C7FA)
    /**
     * Supplément du défi libre (horloge + série, §17.6, maquette du 19/11) : pastille « +20 min » (fond [Bonus], texte [OnBonus]) et part gagnée de la barre.
     * Jamais de bleu (réservé aux réglages en attente) ni de rouge pour le supplément.
     */
    val Bonus = Color(0xFF43DCD0)
    val OnBonus = Color(0xFF003733)
    /** Boutons « − » / « + » de l'écran « Modifier l'accueil ». */
    /** Rond teal des défis suggérés (détail d'un objectif). */
    val SuggestionCircle = Color(0xFF1A2626)
    val SuggestionIcon = Color(0xFF68FFEC)
    val EditButton = Color(0xFF0842A0)
    val OnEditButton = Color(0xFFD3E3FD)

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

    // Parcours « voie à rail » (docs/PLAN_parcours.md §3quater, maquette D3 bleu) : fond neutre, surfaces tonales, XP en « bleu Google ».
    val XpAccent = Color(0xFFA8C7FA)
    val OnXpAccent = Color(0xFF062E6F)
    val XpContainer = Color(0xFF284777)
    val OnXpContainer = Color(0xFFD3E3FD)
    val RankLockedShape = Color(0xFF2E3031)
    val RailTrack = Color(0xFF262728)
    val RailDotUpcoming = Color(0xFF3A3B3C)
    val CardReached = Color(0xFF1E1F20)
    val CardUpcoming = Color(0xFF1A1B1C)
    val CheckGreen = Color(0xFF82DA8A)
    /** Série de l'Accueil : flamme orange (grise à 0) et nombre. */
    val StreakFlame = Color(0xFFFFAD5C)
    val StreakFlameOff = Color(0xFF8A9190)
    val StreakText = Color(0xFFE2E2E2)
    val HeaderBarTrack = Color(0xFF2A2B2C)
    val ParcoursTextMuted = Color(0xFFA9B1B0)
    val ParcoursTextFaint = Color(0xFF8A9190)
    val ParcoursIconMuted = Color(0xFFA3A9A8)
    val ParcoursTitleMuted = Color(0xFFC6C6C6)
    val ParcoursTileLocked = Color(0xFF262728)

    // Accueil : anneau des pompes, indicateur de pages, objectifs.
    // Couleurs échantillonnées sur docs/ref/health_today*.png|jpeg (script docs/ref/tools/measure.py).
    val RingTrack = Color(0xFF343537)
    val RingProgress = Color(0xFF42DCD0)
    val RingLabelDaily = Color(0xFF8DF1E7)
    val RingProgressWeekly = Color(0xFF8FBAFF)
    val RingLabelTop = Color(0xFFC7C8CA)
    val RingDigit = Color(0xFFE3E4E6)
    val PagerDotInactive = Color(0xFF5B5E61)
    val GoalSeal = Color(0xFF34A853)
    val OnGoalSeal = Color(0xFF0D1F12)
    val OnAccentBlue = Color(0xFF062E6F)

    // Progrès, écrans détail (clone d'Energy Burned) : couleurs échantillonnées sur docs/ref/progress/health_energy_*.png.
    val HealthTabActive = Color(0xFF7FCFFF)
    val OnHealthTabActive = Color(0xFF023256)
    /** Texte secondaire de Health (phrases, graduations, segments inactifs). */
    val HealthTextSecondary = Color(0xFFC6C6C6)
    val HealthIconDisabled = Color(0xFF5E5E5E)
    /** Pastille « objectif atteint » des listes. */
    val ListSeal = Color(0xFF82DA8A)
    /** Coche du sceau vert (mesurée : #023A22 sur health_energy_s). */
    val ListSealCheck = Color(0xFF023A22)
}

/** Palette d'une tuile de module (Accueil) : fond, partie claire de la jauge, pastille, icône, libellé, valeur. */
data class TilePalette(
    val background: Color, val gaugeLight: Color, val capsule: Color, val icon: Color, val label: Color, val value: Color,
)

/** Palettes des tuiles : [TilePalette.background] = reste (foncé), [TilePalette.gaugeLight] = progression (claire). */
object PbTiles {
    val Purple = TilePalette(Color(0xFF5A3191), Color(0xFF845ABC), Color(0xFF421379), Color(0xFFF0DAFF), Color(0xFFF0DAFF), Color(0xFFF0DAFF))
    val Green = TilePalette(Color(0xFF173F29), Color(0xFF2E7D4F), Color(0xFF0B2416), Color(0xFF9BE5B3), Color(0xFFB5F0C8), Color(0xFFE6FFEE))
    val Amber = TilePalette(Color(0xFF4A3700), Color(0xFF8A6700), Color(0xFF2D2100), Color(0xFFFFD966), Color(0xFFFFE9A8), Color(0xFFFFF3CF))
    val Red = TilePalette(Color(0xFF5A1A15), Color(0xFFB3392F), Color(0xFF330D0A), Color(0xFFFFB4AB), Color(0xFFFFC9C2), Color(0xFFFFEDEA))
    val Blue = TilePalette(Color(0xFF1A2F66), Color(0xFF3367D6), Color(0xFF0E1B40), Color(0xFFAEC6FF), Color(0xFFDCE6FF), Color(0xFFEFF3FF))
    val Teal = TilePalette(Color(0xFF0F4A45), Color(0xFF1F8F86), Color(0xFF07302C), Color(0xFF4FD6C9), Color(0xFF9FEAE3), Color(0xFFE0FBF8))
    /** Bleu clair de l'anneau hebdomadaire. */
    val Sky = TilePalette(Color(0xFF1E3A63), Color(0xFF4A7BC2), Color(0xFF0F2342), Color(0xFF8FBAFF), Color(0xFFBBD5FF), Color(0xFFEAF2FF))
    val Orange = TilePalette(Color(0xFF5A2A00), Color(0xFF9A4A00), Color(0xFF361500), Color(0xFFFFB870), Color(0xFFFFCFA0), Color(0xFFFFE8D2))
    val AmberDark = TilePalette(Color(0xFF3A2A00), Color(0xFF5E4600), Color(0xFF221800), Color(0xFFE8BE5A), Color(0xFFEBCB7E), Color(0xFFFFF0C4))
    val Gray = TilePalette(Color(0xFF343537), Color(0xFF45464A), Color(0xFF1B1B1B), Color(0xFFC5C6C8), Color(0xFFC5C6C8), Color(0xFFC5C6C8))
}
