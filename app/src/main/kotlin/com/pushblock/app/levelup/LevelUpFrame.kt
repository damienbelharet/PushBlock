package com.pushblock.app.levelup

import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.xp.Rank

/**
 * Tout ce que l'écran dessine à un instant donné (pur). Positions en dp, angles en degrés, opacités 0..1. L'écran n'a aucun état d'animation :
 * il dessine `LevelUpFrames.at(timeline, t, hauteur)`, donc les tests figent l'horloge en appelant la même fonction.
 *
 * Les animations CSS de la maquette sont reproduites segment par segment, avec les jetons [PbMotion]. Écarts assumés (plan §1, Q1, Q2) :
 * chevrons sans coupure à chaque cycle ; changements de couleur en fondu de 300 ms (le halo : 400 ms) pour tous les éléments d'accent.
 */
data class LevelUpFrame(
    val scrimAlpha: Float,
    // Titre « LEVEL UP ! »
    val titleAlpha: Float,
    val titleScale: Float,
    /** Bord haut de la boîte du titre (dp depuis le haut de l'écran) : 44 % de la hauteur, puis 150 dp. */
    val titleTopDp: Float,
    // Chevrons
    val bandAlpha: Float,
    /** Décalage du motif de chevrons (dp, 0 ≤ valeur < période), dans le sens de défilement de chaque bande. */
    val chevronShiftDp: Float,
    // Badge
    val badgeScale: Float,
    val badgeAlpha: Float,
    val ringEntryScale: Float,
    val ringEntryAlpha: Float,
    val ringFlashScale: Float,
    val ringFlashAlpha: Float,
    val haloAlpha: Float,
    /** Échelle / rotation / opacité du groupe forme + chiffre + cadenas (sortie, entrée, pop de déverrouillage). */
    val shapeScale: Float,
    val shapeRotationDeg: Float,
    val shapeAlpha: Float,
    /** Opacité du remplissage de la forme seule (0,35 quand elle est verrouillée). */
    val fillAlpha: Float,
    val shapeRank: Rank,
    val numberLevel: Int,
    val numberVisible: Boolean,
    val numberScale: Float,
    // Cadenas
    val lockVisible: Boolean,
    val lockRotationDeg: Float,
    val lockOffsetYDp: Float,
    val lockScale: Float,
    val lockAlpha: Float,
    // Couleur d'accent : fondu de [colorFrom] vers [colorTo] (part [colorMix]) ; rang du texte = [colorTo]
    val colorFrom: Rank,
    val colorTo: Rank,
    val colorMix: Float,
    /** Mélange propre au halo (400 ms). */
    val haloColorMix: Float,
    // Texte de rang
    val rankTextAlpha: Float,
    val rankTextOffsetYDp: Float,
    // Bouton
    val ctaAlpha: Float,
    val ctaOffsetYDp: Float,
    /** Le bouton est utilisable (il a commencé à apparaître). */
    val ctaActive: Boolean,
    /** Animation terminée (état final). */
    val done: Boolean,
) {
    companion object {
        const val BAND_ALPHA = 0.55f
        const val TITLE_TOP_DP = 150f
        const val TITLE_START_FRACTION = 0.44f
        const val TITLE_TOP_SCALE = 0.92f
        const val HALO_ALPHA = 0.28f
        const val HALO_ALPHA_LOCKED = 0.08f
        const val FILL_ALPHA_LOCKED = 0.35f
        const val RING_FROM = 0.8f
        const val RING_TO = 1.7f
        const val RING_ALPHA = 0.9f
        const val NUMBER_BUMP = 1.28f
        const val UNLOCK_POP = 1.16f
        const val LOCK_SHAKE_DEG = 12f
        const val LOCK_FLY_DP = -30f
        const val LOCK_FLY_SCALE = 1.6f
        const val LOCK_FLY_DEG = 20f
        const val RANK_TEXT_OFFSET_DP = 14f
        const val CTA_OFFSET_DP = 20f

        /** Vitesse du défilement des chevrons : 448 dp par cycle de 1,4 s (valeur de la maquette). */
        const val CHEVRON_SPEED_DP_PER_S = 448f / 1.4f

        /** Pas du motif (chevron 30 dp + écart 10 dp) ; 4 couleurs en alternance pour Gigachad. */
        const val CHEVRON_PITCH_DP = 40f
        fun chevronPeriodDp(prism: Boolean): Float = if (prism) CHEVRON_PITCH_DP * 4 else CHEVRON_PITCH_DP
    }
}

object LevelUpFrames {
    /** Cadre à l'instant [t] (ms) pour un écran de [heightDp] de haut. */
    fun at(tl: LevelUpTimeline, t: Long, heightDp: Float, animateChevrons: Boolean = true): LevelUpFrame {
        val ease = PbMotion.Ease
        val lerp = PbMotion::lerp
        fun p(start: Long, dur: Int, e: androidx.compose.animation.core.Easing = ease) = PbMotion.progress(t, start, dur, e)
        fun a(x: Float) = x.coerceIn(0f, 1f)

        // Voile, titre
        val scrim = p(0, PbMotion.Scrim)
        val titleAlpha = p(LevelUpTimeline.TITLE_CENTER_AT, PbMotion.Fade)
        val titleScale = if (t < LevelUpTimeline.TITLE_TOP_AT)
            lerp(0.5f, 1f, p(LevelUpTimeline.TITLE_CENTER_AT, PbMotion.PopTitle, PbMotion.PopSoft))
        else lerp(1f, LevelUpFrame.TITLE_TOP_SCALE, p(LevelUpTimeline.TITLE_TOP_AT, PbMotion.PopTitle, PbMotion.PopSoft))
        val titleTop = lerp(heightDp * LevelUpFrame.TITLE_START_FRACTION, LevelUpFrame.TITLE_TOP_DP, p(LevelUpTimeline.TITLE_TOP_AT, PbMotion.PopTitle, PbMotion.Glide))

        // Chevrons
        val bandAlpha = LevelUpFrame.BAND_ALPHA * p(LevelUpTimeline.TITLE_TOP_AT, PbMotion.Color)
        val prism = tl.colorRankAt(t).isPrism
        val period = LevelUpFrame.chevronPeriodDp(prism)
        val shift = if (animateChevrons && t >= LevelUpTimeline.TITLE_TOP_AT)
            ((t - LevelUpTimeline.TITLE_TOP_AT) / 1000f * LevelUpFrame.CHEVRON_SPEED_DP_PER_S) % period
        else 0f

        // Badge
        val badgeScale = lerp(0f, 1f, p(LevelUpTimeline.TITLE_TOP_AT, PbMotion.PopBadge, PbMotion.Pop))
        val badgeAlpha = p(LevelUpTimeline.TITLE_TOP_AT, PbMotion.Fade)
        val ringP = p(LevelUpTimeline.TITLE_TOP_AT, PbMotion.RingEntry, PbMotion.Out)
        val ringEntryAlpha = if (t < LevelUpTimeline.TITLE_TOP_AT || t >= LevelUpTimeline.TITLE_TOP_AT + PbMotion.RingEntry) 0f else lerp(LevelUpFrame.RING_ALPHA, 0f, ringP)

        // Changement de rang
        val rs = tl.rankStart
        var shapeScale = 1f
        var rotation = 0f
        var shapeAlpha = 1f
        var fillAlpha = 1f
        var lockVisible = false
        var lockRot = 0f
        var lockY = 0f
        var lockScale = 1f
        var lockAlpha = 1f
        var flashScale = LevelUpFrame.RING_FROM
        var flashAlpha = 0f
        var numberVisible = true
        if (rs != null && t >= rs) {
            val lock = rs + LevelUpTimeline.LOCK_AT
            val unlock = rs + LevelUpTimeline.UNLOCK_AT
            val text = rs + LevelUpTimeline.TEXT_AT
            when {
                t < lock -> { // ancienne forme qui part (ease-in 360 ms)
                    val q = p(rs, PbMotion.Exit, PbMotion.In)
                    shapeScale = lerp(1f, 0.3f, q); rotation = lerp(0f, -30f, q); shapeAlpha = lerp(1f, 0f, q)
                }
                t < unlock -> { // nouvelle forme verrouillée : entrée, cadenas qui tremble
                    val q = p(lock, PbMotion.PopBadge, PbMotion.PopSoft)
                    shapeScale = lerp(0.3f, 1f, q); shapeAlpha = a(lerp(0f, 1f, q))
                    numberVisible = false
                }
                else -> { // déverrouillage : pop 1 → 1,16 → 1
                    shapeScale = unlockPop(t - unlock)
                }
            }
            // Remplissage : 0,35 à partir de +380 (450 ms), 1 à partir de +1150 (450 ms).
            fillAlpha = when {
                t < lock -> 1f
                t < unlock -> lerp(1f, LevelUpFrame.FILL_ALPHA_LOCKED, p(lock, PbMotion.ShapeFade))
                else -> lerp(LevelUpFrame.FILL_ALPHA_LOCKED, 1f, p(unlock, PbMotion.ShapeFade))
            }
            if (t in lock until text) {
                lockVisible = true
                if (t < unlock) {
                    lockRot = shake((t - lock) % PbMotion.Shake)
                } else {
                    val q = p(unlock, PbMotion.LockGone, PbMotion.Out)
                    lockY = lerp(0f, LevelUpFrame.LOCK_FLY_DP, q); lockScale = lerp(1f, LevelUpFrame.LOCK_FLY_SCALE, q)
                    lockRot = lerp(0f, LevelUpFrame.LOCK_FLY_DEG, q); lockAlpha = lerp(1f, 0f, q)
                }
            }
            if (t >= unlock) {
                val q = p(unlock, PbMotion.RingFlash, PbMotion.Out)
                if (q < 1f) { flashScale = lerp(LevelUpFrame.RING_FROM, LevelUpFrame.RING_TO, q); flashAlpha = lerp(LevelUpFrame.RING_ALPHA, 0f, q) }
            }
        }
        val haloAlpha = if (rs != null && t >= rs + LevelUpTimeline.LOCK_AT) {
            val lock = rs + LevelUpTimeline.LOCK_AT
            val unlock = rs + LevelUpTimeline.UNLOCK_AT
            if (t < unlock) lerp(LevelUpFrame.HALO_ALPHA, LevelUpFrame.HALO_ALPHA_LOCKED, p(lock, PbMotion.Halo))
            else lerp(LevelUpFrame.HALO_ALPHA_LOCKED, LevelUpFrame.HALO_ALPHA, p(unlock, PbMotion.Halo))
        } else LevelUpFrame.HALO_ALPHA

        // Couleur d'accent
        val changed = tl.colorChangedAt(t)
        val colorMix = if (changed == 0L) 1f else PbMotion.progress(t, changed, PbMotion.Color, ease)
        val haloMix = if (changed == 0L) 1f else PbMotion.progress(t, changed, PbMotion.Halo, ease)

        // Chiffre : rebond du dernier pas (chaque segment du rebond passe dans Pop, comme les keyframes CSS)
        val bumpAt = tl.bumpTimes.lastOrNull { it <= t }
        val numberScale = if (bumpAt == null) 1f else bounce(t - bumpAt)

        // Texte de rang, bouton
        val textOn = tl.rankTextOnAt()
        val textP = if (textOn == null) 0f else p(textOn, PbMotion.RankText)
        val ctaP = p(tl.ctaAtMs, PbMotion.Cta)

        return LevelUpFrame(
            scrimAlpha = scrim,
            titleAlpha = titleAlpha, titleScale = titleScale, titleTopDp = titleTop,
            bandAlpha = bandAlpha, chevronShiftDp = shift,
            badgeScale = badgeScale, badgeAlpha = badgeAlpha,
            ringEntryScale = lerp(LevelUpFrame.RING_FROM, LevelUpFrame.RING_TO, ringP), ringEntryAlpha = ringEntryAlpha,
            ringFlashScale = flashScale, ringFlashAlpha = flashAlpha,
            haloAlpha = haloAlpha,
            shapeScale = shapeScale, shapeRotationDeg = rotation, shapeAlpha = shapeAlpha, fillAlpha = fillAlpha,
            shapeRank = tl.shapeRankAt(t),
            numberLevel = tl.levelAt(t), numberVisible = numberVisible, numberScale = numberScale,
            lockVisible = lockVisible, lockRotationDeg = lockRot, lockOffsetYDp = lockY, lockScale = lockScale, lockAlpha = lockAlpha,
            colorFrom = tl.previousColorRankAt(t), colorTo = tl.colorRankAt(t), colorMix = colorMix, haloColorMix = haloMix,
            rankTextAlpha = textP, rankTextOffsetYDp = lerp(LevelUpFrame.RANK_TEXT_OFFSET_DP, 0f, textP),
            ctaAlpha = ctaP, ctaOffsetYDp = lerp(LevelUpFrame.CTA_OFFSET_DP, 0f, ctaP), ctaActive = t >= tl.ctaAtMs,
            done = t >= tl.endMs,
        )
    }

    /** État final : tout est en place, aucun mouvement (chevrons figés), texte de rang présent si le rang a changé. */
    fun final(tl: LevelUpTimeline, heightDp: Float): LevelUpFrame = at(tl, FINAL_MS, heightDp, animateChevrons = false)

    /** Instant « infini » qui donne toujours l'état final (appui pour passer, « Supprimer les animations »). */
    const val FINAL_MS = Long.MAX_VALUE / 4

    /** Rebond du chiffre : 1 → 1,28 (40 %) → 1 sur 380 ms, chaque segment avec la courbe Pop. */
    fun bounce(dt: Long): Float {
        val q = (dt.toFloat() / PbMotion.Bounce).coerceIn(0f, 1f)
        return if (q < 0.4f) PbMotion.lerp(1f, LevelUpFrame.NUMBER_BUMP, PbMotion.Pop.transform(q / 0.4f))
        else PbMotion.lerp(LevelUpFrame.NUMBER_BUMP, 1f, PbMotion.Pop.transform((q - 0.4f) / 0.6f))
    }

    /** Pop de déverrouillage : 1 → 1,16 (45 %) → 1 sur 520 ms. */
    fun unlockPop(dt: Long): Float {
        val q = (dt.toFloat() / PbMotion.PopUnlock).coerceIn(0f, 1f)
        return if (q < 0.45f) PbMotion.lerp(1f, LevelUpFrame.UNLOCK_POP, PbMotion.Pop.transform(q / 0.45f))
        else PbMotion.lerp(LevelUpFrame.UNLOCK_POP, 1f, PbMotion.Pop.transform((q - 0.45f) / 0.55f))
    }

    /** Tremblement du cadenas : 0 → −12° (25 %) → +12° (75 %) → 0, ease-in-out par segment, sur 420 ms. */
    fun shake(dt: Long): Float {
        val q = (dt.toFloat() / PbMotion.Shake).coerceIn(0f, 1f)
        val d = LevelUpFrame.LOCK_SHAKE_DEG
        val io = PbMotion.InOut
        return when {
            q < 0.25f -> PbMotion.lerp(0f, -d, io.transform(q / 0.25f))
            q < 0.75f -> PbMotion.lerp(-d, d, io.transform((q - 0.25f) / 0.5f))
            else -> PbMotion.lerp(d, 0f, io.transform((q - 0.75f) / 0.25f))
        }
    }
}
