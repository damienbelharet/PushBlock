package com.pushblock.app.horloge

import com.pushblock.app.block.FreeChallenge
import com.pushblock.app.home.AppRow
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.home.HomeTiles
import com.pushblock.app.home.HomeTilesInput
import com.pushblock.app.mouvement.BonusGrowth
import com.pushblock.app.mouvement.ResultParams
import com.pushblock.app.mouvement.ResultText
import com.pushblock.app.mouvement.ResultView
import com.pushblock.app.mouvement.XpPos
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 5b (PLAN_horloge_serie.md §17.6) — parties pures : arrivée du supplément sur la barre (fonction pure du temps, jetons de PbMotion), textes de la pastille
 * (« +20 min », « +20 », « 20 minutes gagnées »), tuile d'appli, feuille, choix et écran de fin (« ajouté à ta limite d'aujourd'hui », gain réel).
 */
class Phase5bPurTest {
    private val min = 60_000L

    /** Instagram : 15 min utilisées, limite 20 min, +20 min gagnées → limite du jour 40 min. */
    private val growth = BonusGrowth(fromFraction = 0.75f, fromNumber = 5f, toFraction = 0.375f, toNumber = 25f, baseTo = BonusGrowth.baseRatio(40 * min, 20 * min), start = 1_000L)

    @Test fun base_de_la_barre_part_de_toute_la_piste_et_se_resserre_a_sa_part_de_la_limite_du_jour() {
        assertEquals(0.5f, BonusGrowth.baseRatio(40 * min, 20 * min), 0f)
        assertEquals(1f, BonusGrowth.baseRatio(0L, 0L), 0f)
        val start = growth.at(1_000L)
        assertEquals(1f, start.base, 0f)
        assertEquals(0.75f, start.fill, 0f)
        assertEquals(5f, start.number, 0f)
        assertEquals("teal dès le départ (part gagnée encore nulle)", PbColors.Bonus, start.gained)
        val mid = growth.at(1_000L + PbMotion.GaugeFill / 2)
        assertTrue("base en train de se resserrer : ${mid.base}", mid.base < 1f && mid.base > 0.5f)
        // Usage inchangé : la part consommée se resserre avec la base (même part de la limite d'avant).
        assertEquals(0.75f, mid.fill / mid.base, 1e-4f)
    }

    @Test fun teal_tenu_puis_fondu_vers_le_gris_de_la_piste() {
        val endOfGrowth = growth.at(1_000L + PbMotion.GaugeFill)
        assertEquals(0.5f, endOfGrowth.base, 1e-6f)
        assertEquals(0.375f, endOfGrowth.fill, 1e-6f)
        assertEquals(25f, endOfGrowth.number, 1e-6f)
        assertEquals(PbColors.Bonus, endOfGrowth.gained)
        assertEquals("teal tenu BonusHold ms", PbColors.Bonus, growth.at(1_000L + PbMotion.GaugeFill + PbMotion.BonusHold).gained)
        val fading = growth.at(1_000L + PbMotion.GaugeFill + PbMotion.BonusHold + PbMotion.BonusFade / 2).gained
        assertTrue("fondu en cours : $fading", fading != PbColors.Bonus && fading != PbColors.Track)
        val end = growth.at(1_000L + growth.totalMs)
        assertEquals(PbColors.Track, end.gained)
        assertTrue(end.uniform)
        assertTrue(growth.done(1_000L + growth.totalMs))
        assertFalse(growth.done(1_000L + growth.totalMs - 1))
        assertEquals(PbMotion.GaugeFill + PbMotion.BonusHold + PbMotion.BonusFade, growth.totalMs)
    }

    /** 5b bis (décision du 09/12) : la pastille suit la part teal (pleine dès le départ, même fondu BonusFade, absente à la fin). */
    @Test fun pastille_pleine_puis_meme_fondu_que_le_teal() {
        val fadeStart = 1_000L + PbMotion.GaugeFill + PbMotion.BonusHold
        assertEquals("départ", 1f, growth.at(1_000L).pill, 0f)
        assertEquals("fin de la croissance", 1f, growth.at(1_000L + PbMotion.GaugeFill).pill, 0f)
        assertEquals("début du fondu", 1f, growth.at(fadeStart).pill, 0f)
        for (k in 1..9) {
            val t = fadeStart + PbMotion.BonusFade * k / 10
            val q = PbMotion.progress(t, fadeStart, PbMotion.BonusFade, PbMotion.Standard)
            assertEquals("même fondu que le teal à ${k * 10} %", 1f - q, growth.at(t).pill, 1e-6f)
        }
        assertEquals("fin : plus de pastille", 0f, growth.at(1_000L + growth.totalMs).pill, 0f)
    }

    @Test fun meme_instant_meme_image() {
        for (t in listOf(0L, 1_000L, 1_400L, 2_100L, 2_500L, 9_999L)) assertEquals(growth.at(t), growth.at(t))
    }

    @Test fun textes_de_la_pastille() {
        // Espaces insécables (format unique des durées).
        assertEquals("+20${HomeLogic.NBSP}min", HomeLogic.bonusLabel(20 * min))
        assertEquals("+1${HomeLogic.NBSP}h${HomeLogic.NBSP}05${HomeLogic.NBSP}min", HomeLogic.bonusLabel(65 * min))
        assertEquals("+20", HomeLogic.bonusShortLabel(20 * min))
        assertEquals("20 minutes gagnées", HomeLogic.bonusSpoken(20 * min))
        assertEquals("1 minute gagnée", HomeLogic.bonusSpoken(1 * min))
        assertEquals("1 heure gagnée", HomeLogic.bonusSpoken(60 * min))
        assertEquals("2 heures gagnées", HomeLogic.bonusSpoken(120 * min))
        assertEquals("1 heure 5 minutes gagnées", HomeLogic.bonusSpoken(65 * min))
    }

    private fun input(app: AppRow) = HomeTilesInput(
        screenTodayMs = 0L, screenLimitMs = 0L, minuteOfDay = 600, apps = listOf(app), challengesToday = 0,
        jokersLeft = 0, jokersTotal = 0, weekJokersUsed = 0, weekAverageScreenMs = 0L,
    )

    @Test fun tuile_d_appli_valeur_sur_la_limite_du_jour_et_pastille() {
        val withBonus = HomeTiles.blockedApp(input(AppRow("com.instagram.android", "Instagram", 15 * min, 40 * min, false, bonusMs = 20 * min)))
        assertEquals("25 min", withBonus.value.replace(HomeLogic.NBSP, ' '))
        assertEquals("+20", withBonus.bonus)
        assertEquals("20 minutes gagnées", withBonus.bonusSpoken)
        val without = HomeTiles.blockedApp(input(AppRow("com.instagram.android", "Instagram", 15 * min, 20 * min, false)))
        assertNull(without.bonus)
        // Bloquée : « Bloquée », pas de pastille sur la tuile.
        assertNull(HomeTiles.blockedApp(input(AppRow("com.instagram.android", "Instagram", 40 * min, 40 * min, true, bonusMs = 20 * min))).bonus)
    }

    @Test fun feuille_choix_et_ecran_de_fin_disent_ou_va_le_temps() {
        assertEquals("Ajouté à ta limite d'aujourd'hui", FreeChallenge.DESTINATION)
        assertEquals("+20 min à ajouter à ta limite d'aujourd'hui", FreeChallenge.pickerSubtitle(20 * min).replace(HomeLogic.NBSP, ' '))
        assertEquals("Limite du jour : 40 min → 1 h", FreeChallenge.limitPreview(40 * min, 20 * min).replace(HomeLogic.NBSP, ' '))
        val given = ResultView(ResultParams(XpPos(3, 10), XpPos(3, 30), 18, 30, false), "Instagram", null, null)
        assertEquals("Ajouté à ta limite d'aujourd'hui", ResultText.destination(given))
        // Gain réel (plafond partiel : 18 min sur les 20 du barème) dans le titre.
        assertEquals("+18 min sur Instagram", ResultText.headline(given, 18).replace(HomeLogic.NBSP, ' '))
        val capped = ResultView(ResultParams(XpPos(3, 10), XpPos(3, 30), null, 10, false), null, FreeChallenge.gainLabel(0L), null)
        assertNull("rien attribué : pas de « ajouté à ta limite »", ResultText.destination(capped))
    }
}
