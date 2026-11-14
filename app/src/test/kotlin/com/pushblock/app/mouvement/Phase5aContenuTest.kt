package com.pushblock.app.mouvement

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.text.style.TextAlign
import com.pushblock.app.block.FreeChallenge
import com.pushblock.app.home.DayFailure
import com.pushblock.app.journey.BadgeText
import com.pushblock.app.parcours.badgeFixture
import com.pushblock.app.progress.DurationText
import com.pushblock.app.progress.WeekObjective
import com.pushblock.app.text.Plural
import com.pushblock.app.text.pompes
import com.pushblock.app.text.pompesCount
import com.pushblock.app.ui.components.StableCount
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.xp.BadgeFamilies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Phase 5a : contenu (pluriel, durées restantes, règle « atteint / dépassé ») et règles pures des badges (docs/PLAN_mouvement.md §25). */
class Phase5aContenuTest {
    private val nb = ' '

    // ——— pompe(s) : singulier pour 0 et 1 ———

    @Test fun pompesIsSingularForZeroAndOne() {
        assertEquals("pompe", pompes(0))
        assertEquals("pompe", pompes(1))
        assertEquals("pompes", pompes(2))
        assertEquals("pompes", pompes(1_200L))
        assertEquals("0 pompe", pompesCount(0))
        assertEquals("1 pompe", pompesCount(1))
        assertEquals("10 pompes", pompesCount(10))
        assertEquals("1${nb}200 pompes", pompesCount(1_200))
        assertEquals("a", Plural.word(0, "a", "b"))
        assertEquals("b", Plural.word(2, "a", "b"))
    }

    // ——— Durées restantes : un seul format (espaces insécables) ———

    @Test fun freeChallengeLabelsUseTheSingleDurationFormat() {
        assertEquals("+12${nb}min", FreeChallenge.gainLabel(12 * 60_000L))
        assertEquals("0${nb}min (plafond atteint)", FreeChallenge.gainLabel(0L))
        assertEquals("Encore 25${nb}min à gagner aujourd'hui", FreeChallenge.remainingLabel(5 * 60_000L))
        assertEquals("Plafond atteint pour aujourd'hui", FreeChallenge.remainingLabel(FreeChallenge.DAILY_CAP_MS))
        assertEquals("+30${nb}min", FreeChallenge.gainLabel(30 * 60_000L))
    }

    @Test fun resultHeadlineUsesTheDurationFormat() {
        val view = ResultView(ResultParams(XpPos(11, 20), XpPos(11, 40), 5, 10, false), "Instagram", null, null)
        assertEquals("+5${nb}min sur Instagram", ResultText.headline(view, 5))
        assertEquals("+0${nb}min sur Instagram", ResultText.headline(view, 0))
        assertEquals("1 pompe · +20 XP", ResultText.summary(1, 20))
        assertEquals("0 pompe · +0 XP", ResultText.summary(0, 0))
        assertEquals("10 pompes · +20 XP", ResultText.summary(10, 20))
    }

    // ——— WeekObjective : la règle de overLimit ———

    @Test fun overLimitRuleIsSharedByTheShortCauseAndTheSentence() {
        assertEquals("limite atteinte", DurationText.overLimitShort(0L))
        assertEquals("limite atteinte", DurationText.overLimitShort(1L)) // 1 ms : rien à afficher
        assertEquals("limite atteinte", DurationText.overLimitShort(59_999L))
        assertEquals("+1${nb}min", DurationText.overLimitShort(60_000L))
        assertEquals("+12${nb}min", DurationText.overLimitShort(12 * 60_000L + 30_000L)) // arrondi à la minute inférieure, comme overLimit
        assertEquals("Limite atteinte", DurationText.overLimit(59_999L))
        assertEquals("Limite dépassée de 12${nb}min", DurationText.overLimit(12 * 60_000L + 30_000L))
        val limit = 15 * 60_000L
        fun short(used: Long) = WeekObjective.short(DayFailure.AppOverLimit("com.instagram.android", used, limit))
        fun sentence(used: Long) = WeekObjective.sentence(DayFailure.AppOverLimit("com.instagram.android", used, limit))
        assertEquals("Instagram limite atteinte", short(limit))
        assertEquals("Instagram limite atteinte", short(limit + 1L))
        assertEquals("Instagram +2${nb}min", short(limit + 2 * 60_000L))
        assertEquals("Instagram a atteint sa limite", sentence(limit))
        assertEquals("Instagram a atteint sa limite", sentence(limit + 59_999L))
        assertEquals("Instagram a dépassé sa limite", sentence(limit + 60_000L))
    }

    // ——— Badges : textes pour un nombre donné (à chaque image) ———

    @Test fun badgeTextsForAGivenNumber() {
        assertEquals("0 palier sur 23", BadgeText.summary(0))
        assertEquals("1 palier sur 23", BadgeText.summary(1))
        assertEquals("7 paliers sur 23", BadgeText.summary(7))
        assertEquals("+0 XP gagnés avec les badges", BadgeText.xpEarned(0))
        assertEquals("+1${nb}250 XP gagnés avec les badges", BadgeText.xpEarned(1_250))
        val xp = badgeFixture()
        val p = xp.progressOf(BadgeFamilies.byId("pompes")!!)
        assertEquals(750, BadgeText.finalCounter(p))
        assertEquals("0 / 1${nb}000", BadgeText.progressLine(p, 0))
        assertEquals("750 / 1${nb}000", BadgeText.progressLine(p, 750))
        assertEquals(BadgeText.progressLine(p), BadgeText.progressLine(p, BadgeText.finalCounter(p)))
        val done = xp.progressOf(BadgeFamilies.byId("journees")!!)
        assertEquals("Complet", BadgeText.progressLine(done, 0))
        assertEquals("Complet · 3 paliers", BadgeText.sheetCount(done, 0))
        assertEquals("2 sur 5 paliers", BadgeText.sheetCount(p, 2))
    }

    // ——— Texte dessiné d'un chiffre qui défile sur plusieurs lignes : mêmes coupures que le texte final ———

    @Test fun drawnTextKeepsTheLineBreaksOfTheFinalText() {
        val final = "+825 XP gagnés avec les badges"
        val rest = "les badges" // ligne 1 finale : « +825 XP gagnés avec » ; la suite commence après l'espace
        assertEquals("+7 XP gagnés avec \nles badges", StableCount.drawnText("+7 XP gagnés avec les badges", final, 2, rest, true))
        assertEquals(final, StableCount.drawnText(final, final, 2, rest, true))
        assertEquals("+7 XP gagnés avec les badges", StableCount.drawnText("+7 XP gagnés avec les badges", final, 1, "", true))
        assertEquals(final, StableCount.drawnText("+7 XP gagnés avec les badges", final, 2, rest, false)) // centré / à droite sur plusieurs lignes : posé
        assertEquals(final, StableCount.drawnText("autre", final, 2, rest, true)) // fin différente : posé
        assertNotEquals(TextAlign.Start, TextAlign.Center)
    }

    // ——— Jeton du rebond des médailles : valeurs identiques à l'ancien code ———

    @Test fun badgeBounceSpringKeepsTheOriginalValues() {
        assertEquals(spring<Float>(dampingRatio = 0.35f, stiffness = Spring.StiffnessLow), PbMotion.BadgeBounceSpring)
        assertEquals(0.82f, PbMotion.BadgeBounceFrom)
    }
}
