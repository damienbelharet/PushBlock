package com.pushblock.app.mouvement

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbMotion

/**
 * Image de la barre d'une appli pendant l'arrivée d'un supplément du défi libre (horloge + série, §17.6) : [fill] = part consommée (0..1 de la barre),
 * [base] = fin de la partie de base (la limite d'avant, rapportée à la nouvelle limite du jour), [gained] = couleur de la part gagnée ([base] .. 1),
 * [number] = minutes restantes affichées, [pill] = opacité de la pastille « +20 min » (5b bis, décision du 09/12 : visible SEULEMENT pendant l'animation,
 * elle apparaît avec la part teal et s'efface avec elle ; 0 = pas de pastille).
 */
data class BonusBarFrame(val fill: Float, val base: Float, val gained: Color, val number: Float, val pill: Float = 0f) {
    /** Fin du fondu : la part gagnée a la couleur de la piste, la barre est uniforme. */
    val uniform: Boolean get() = gained == PbColors.Track
}

/**
 * Arrivée d'un supplément, FONCTION PURE DU TEMPS (départ [start], jetons de [PbMotion]) : de la barre affichée avant ([fromFraction], [fromNumber], sur la limite
 * d'avant) à la barre finale ([toFraction], [toNumber], sur la nouvelle limite du jour). La partie de base se resserre de 1 à [baseTo] (= limite d'avant / limite du
 * jour) en [PbMotion.GaugeFill] ; la part consommée suit le même avancement (usage inchangé : elle se resserre avec la base, sans bouger dans la limite d'avant) ;
 * la part gagnée apparaît en teal ([PbColors.Bonus]) à droite de la base, reste [PbMotion.BonusHold] ms puis passe au gris de la piste en [PbMotion.BonusFade] ms.
 * La pastille suit la part teal : pleine dès le départ, même fondu (même instant, même durée, même courbe), absente à la fin.
 */
class BonusGrowth(
    val fromFraction: Float, val fromNumber: Float, val toFraction: Float, val toNumber: Float, val baseTo: Float, val start: Long,
) {
    private val fadeStart = start + PbMotion.GaugeFill + PbMotion.BonusHold
    val totalMs: Int = PbMotion.GaugeFill + PbMotion.BonusHold + PbMotion.BonusFade

    fun at(t: Long): BonusBarFrame {
        val q = PbMotion.progress(t, start, PbMotion.GaugeFill, PbMotion.Decelerate)
        val fade = PbMotion.progress(t, fadeStart, PbMotion.BonusFade, PbMotion.Standard)
        return BonusBarFrame(
            fill = PbMotion.lerp(fromFraction, toFraction, q),
            base = PbMotion.lerp(1f, baseTo, q),
            gained = if (fade >= 1f) PbColors.Track else lerp(PbColors.Bonus, PbColors.Track, fade),
            number = PbMotion.lerp(fromNumber, toNumber, q),
            pill = if (fade >= 1f) 0f else 1f - fade,
        )
    }

    fun done(t: Long): Boolean = t - start >= totalMs

    companion object {
        /** Part de la limite d'avant dans la nouvelle limite du jour (0..1). [dayLimitMs] = limite du jour ; [addedMs] = supplément ajouté depuis le dernier affichage. */
        fun baseRatio(dayLimitMs: Long, addedMs: Long): Float =
            if (dayLimitMs <= 0L) 1f else ((dayLimitMs - addedMs).toFloat() / dayLimitMs).coerceIn(0f, 1f)
    }
}
