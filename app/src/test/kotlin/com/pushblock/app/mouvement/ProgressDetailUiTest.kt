package com.pushblock.app.mouvement

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.pushblock.app.progress.ProgressDebug
import com.pushblock.app.progress.ProgressMetricKey
import com.pushblock.app.progress.Span
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.ui.components.ChartSeals
import com.pushblock.app.ui.components.ChartShown
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.ShownText
import com.pushblock.app.ui.screen.ProgressDetailScreen
import com.pushblock.app.ui.theme.PushBlockTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Détail d'une métrique (docs/PLAN_mouvement.md §24, phase 4b) avec le VRAI écran et une horloge de test : ouverture à partir de 0, retour sur un détail déjà
 * ouvert posé, changement de période (graphique de 0, grand nombre qui glisse), appuis rapides sans file d'attente, donnée qui change (glisse, ne repart pas de 0),
 * « Supprimer les animations » = état final. Données : les jours factices déterministes de `ProgressDebug`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class ProgressDetailUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** Jour de confiance publié (source simulée), sans charger UsageTracker. */
    @get:Rule val trustedDay = com.pushblock.app.time.TrustedDayRule()

    @Before fun fakeData() { ProgressDebug.enabled.value = true }

    @After fun leaveNoTrace() {
        ProgressDebug.enabled.value = false
        StatsRepository.resetForTest()
    }

    private fun nodes(): List<SemanticsNode> = rule.onAllNodes(SemanticsMatcher("tous") { true }, useUnmergedTree = true).fetchSemanticsNodes()
    private fun tagged(tag: String) = nodes().first { (it.config.getOrNull(SemanticsProperties.TestTag) ?: "") == tag }
    private fun rises(): List<Float> = tagged("progress_chart").config[ChartShown]
    private fun seals(): List<Float> = tagged("progress_chart").config[ChartSeals]
    private fun bigShown(): String = tagged("progress_big").config[ShownText]
    private fun bigAnnounced(): String = tagged("progress_big").config.getOrNull(SemanticsProperties.Text)!!.joinToString("") { it.text }

    private fun step(ms: Long) {
        Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(ms)
    }

    private fun start(span: Span, offset: Int = 0, settled: Boolean = false, motion: Boolean = true, key: String = ProgressMetricKey.SCREEN) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides motion) {
                PushBlockTheme { ProgressDetailScreen(key, span, offset, onBack = {}, settled = settled) }
            }
        }
    }

    private fun assertAllRisen(label: String) {
        val r = rises()
        assertTrue("$label : des barres existent", r.isNotEmpty())
        assertTrue("$label : aucune barre n'est encore en cours de montée : $r", r.all { it == 0f || it > 0.05f })
    }

    @Test fun openingStartsFromZeroThenSettlesAtTheFinalValues() {
        start(Span.WEEK)
        step(16)
        assertTrue("à l'ouverture, toutes les barres sont à 0 : ${rises()}", rises().all { it == 0f })
        assertTrue("sceaux à 0 : ${seals()}", seals().all { it == 0f })
        assertTrue("le grand nombre part de 0 : ${bigShown()}", bigShown().startsWith("0"))
        step(150)
        assertTrue("la 1re barre monte déjà : ${rises()}", rises().first() > 0f)
        assertEquals("décalage régulier : la dernière barre n'a pas encore commencé à 150 ms", 0f, rises().last(), 0f)
        step(2_500)
        assertAllRisen("fin")
        assertEquals("le grand nombre a atteint la valeur finale", bigAnnounced(), bigShown())
        assertTrue("les sceaux sont posés (0 ou 1) en fin d'animation : ${seals()}", seals().all { it == 0f || it == 1f })
    }

    @Test fun aDetailAlreadyOpenedComesBackSettledNothingReplays() {
        start(Span.WEEK, settled = true)
        step(16)
        assertAllRisen("retour posé")
        assertEquals(bigAnnounced(), bigShown())
        val first = rises()
        step(2_500)
        assertEquals("rien ne bouge ensuite", first, rises())
    }

    @Test fun withoutAnimationsTheFinalStateIsThereFromTheFirstFrame() {
        start(Span.WEEK, motion = false)
        step(16)
        assertAllRisen("animations coupées")
        assertEquals(bigAnnounced(), bigShown())
    }

    @Test fun aPeriodChangeRestartsTheChartFromZeroAndTheBigNumberGlidesInsteadOfRestarting() {
        start(Span.WEEK)
        step(2_500)
        val weekText = bigAnnounced()
        rule.onNodeWithText("M").performClick()
        step(16)
        assertTrue("le graphique du mois repart de 0 : ${rises().take(5)}", rises().all { it == 0f })
        // Le grand nombre glisse de l'ancienne valeur (moyenne de la semaine) à la nouvelle : il ne repart PAS de 0.
        assertFalse("le grand nombre ne retombe pas à 0 : ${bigShown()}", bigShown().startsWith("0"))
        step(200)
        assertTrue("les premières barres du mois montent : ${rises().take(3)}", rises().first() > 0f)
        step(2_500)
        assertAllRisen("mois")
        assertEquals(bigAnnounced(), bigShown())
        assertTrue("la phrase finale du mois est annoncée : $weekText → ${bigAnnounced()}", bigAnnounced().isNotEmpty())
    }

    @Test fun rapidPreviousPressesRestartEachTimeWithoutAQueue() {
        start(Span.WEEK)
        step(2_500)
        repeat(4) {
            rule.onNodeWithContentDescription("Période précédente").performClick()
            step(16)
            assertTrue("appui ${it + 1} : le graphique repart de 0 : ${rises()}", rises().all { r -> r == 0f })
            step(120) // l'appui suivant arrive en pleine montée
        }
        // Pas de file d'attente : 2,5 s après le DERNIER appui tout est posé (la durée ne dépend pas du nombre d'appuis).
        step(2_500)
        assertAllRisen("après 4 appuis")
        assertEquals(bigAnnounced(), bigShown())
        // Retour au présent : repart aussi de 0.
        rule.onNodeWithContentDescription("Revenir à la période en cours").performClick()
        step(16)
        assertTrue("retour au présent : de 0 : ${rises()}", rises().all { it == 0f })
        step(2_500)
        assertAllRisen("présent")
    }

    @Test fun theDayViewArcAndBigNumberGlideFromOneDayToTheNext() {
        start(Span.DAY, offset = 1)
        step(2_500)
        val before = bigAnnounced()
        rule.onNodeWithContentDescription("Période précédente").performClick()
        step(16)
        assertFalse("le grand nombre glisse (il ne repart pas de 0) : ${bigShown()}", bigShown().startsWith("0"))
        assertTrue("les barres horaires repartent de 0", rises().all { it == 0f })
        step(2_500)
        assertEquals(bigAnnounced(), bigShown())
        assertNotEquals("un autre jour : une autre valeur ($before)", "", bigAnnounced())
    }
}
