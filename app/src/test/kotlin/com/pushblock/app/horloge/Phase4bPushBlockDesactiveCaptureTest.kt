package com.pushblock.app.horloge

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.home.GoalKind
import com.pushblock.app.progress.ObjectiveDebug
import com.pushblock.app.progress.ObjectiveScenario
import com.pushblock.app.time.TrustedDayRule
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.screen.GoalDetailScreen
import com.pushblock.app.ui.theme.PushBlockTheme
import java.io.File
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Q38 (phase 4b) : l'objectif « 7 jours sous tes limites » avec « PushBlock désactivé » (liste) et « PushBlock était désactivé » (phrase),
 * vrai écran détail ([GoalDetailScreen], scénario de debug [ObjectiveScenario.NOT_MONITORED]), aux échelles 1,0 / 1,3 / 1,5 / 2,0.
 * Écran de 448 dp de large (Pixel 8 Pro), haut de 2 000 dp pour que toute la liste soit visible à ×2,0. Mesures : chaque texte (boîte,
 * lignes, coupure, points de suspension, chevauchement) dans `app/build/horloge/phase4b/mesures.tsv` ; captures à côté. Aucun texte
 * coupé ni chevauchant (même règles que `TypographieCaptureTest`).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h2000dp-xxhdpi")
class Phase4bPushBlockDesactiveCaptureTest {
    @get:Rule val rule = createComposeRule()
    /** Jeudi 5 novembre 2026 : semaine du lundi 2 (mêmes libellés à chaque exécution). */
    @get:Rule val trustedDay = TrustedDayRule(LocalDate.of(2026, 11, 5).toEpochDay())
    private val scale = mutableFloatStateOf(1f)
    private val out = File("build/horloge/phase4b").also { it.mkdirs() }

    @After fun reset() {
        ObjectiveDebug.scenario.value = null
    }

    private fun mesurer(): List<Mesure> = MesureTextes.mesurer(rule)

    /**
     * Le scénario [sc] aux quatre échelles : captures (préfixe [prefix]), lignes du tableau de mesures, et problèmes par échelle
     * (« texte : drapeaux »). Textes vus par échelle dans [seen].
     */
    private fun run(sc: ObjectiveScenario, prefix: String, rows: MutableList<String>, seen: MutableMap<Float, List<Mesure>>): Map<Float, List<String>> {
        ObjectiveDebug.scenario.value = sc
        val problems = mutableMapOf<Float, List<String>>()
        for (s in listOf(1.0f, 1.3f, 1.5f, 2.0f)) {
            scale.floatValue = s
            rule.waitForIdle()
            rule.mainClock.advanceTimeBy(1_500, ignoreFrameDuration = true)
            rule.onRoot().captureRoboImage("${out.path}/${prefix}_x${s.toString().replace('.', '_')}.png")
            val m = mesurer()
            seen[s] = m
            m.forEach {
                rows += "$prefix\t×$s\t${it.text}\t${it.lines}\t${"%.0f".format(it.left)}\t${"%.0f".format(it.top)}\t${"%.0f".format(it.right)}\t${"%.0f".format(it.bottom)}\t${it.flags.joinToString(",")}"
            }
            problems[s] = m.filter { it.flags.isNotEmpty() }.map { "«${it.text}» : ${it.flags}" }
        }
        return problems
    }

    @Test fun objectif_de_la_semaine_pushblock_desactive_aux_quatre_echelles() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.floatValue), LocalMotionEnabled provides false) {
                PushBlockTheme { GoalDetailScreen(GoalKind.DAYS_UNDER_LIMITS, onBack = {}, onQuick = {}, onSeries = {}, onOpenDay = {}) }
            }
        }
        val rows = mutableListOf("scénario\téchelle\ttexte\tlignes\tgauche_px\thaut_px\tdroite_px\tbas_px\tdrapeaux")
        // Témoin : un état existant de la carte (mardi raté, plusieurs raisons), même écran.
        val witnessSeen = mutableMapOf<Float, List<Mesure>>()
        val witness = run(ObjectiveScenario.MISSED_CLOSED_DAY, "temoin_mardi_rate", rows, witnessSeen)
        val seen = mutableMapOf<Float, List<Mesure>>()
        val problems = run(ObjectiveScenario.NOT_MONITORED, "objectif_pushblock_desactive", rows, seen)
        File(out, "mesures.tsv").writeText(rows.joinToString("\n") + "\n")
        val q38 = { t: String -> t.startsWith("PushBlock désactivé") || t.contains("PushBlock était désactivé") }
        for ((s, m) in seen) {
            val texts = m.map { it.text }
            assertTrue("×$s : « PushBlock désactivé » affiché : $texts", texts.any { it == "PushBlock désactivé" })
            assertTrue("×$s : rangée à trois causes : $texts", texts.any { it.startsWith("PushBlock désactivé · Instagram") && it.endsWith("1 joker") })
            // « 1 joker » jamais coupé entre « 1 » et « joker » (espace insécable) : le « 1 » et le « j » sont sur la même ligne.
            val row = m.first { it.text.endsWith("1 joker") }
            val i = row.layout.layoutInput.text.text.lastIndexOf("1 joker")
            assertTrue("×$s : « 1 joker » sur deux lignes", MesureTextes.lineOf(row, i) == MesureTextes.lineOf(row, i + 2))
            File(out, "un_joker_x${s.toString().replace('.', '_')}.txt").writeText("ligne du « 1 » : ${MesureTextes.lineOf(row, i)}, ligne du « j » : ${MesureTextes.lineOf(row, i + 2)}, lignes : ${row.lines}\n")
            assertTrue("×$s : phrase « PushBlock était désactivé » : $texts", texts.any { it.startsWith("Objectif manqué : mardi, PushBlock était désactivé.") })
            val bad = m.filter { q38(it.text) && it.flags.isNotEmpty() }.map { "«${it.text}» : ${it.flags}" }
            assertTrue("×$s : textes Q38 coupés ou chevauchants : $bad", bad.isEmpty())
            // Rien de nouveau par rapport au témoin (un défaut déjà présent dans l'écran existant est signalé au rapport, pas causé ici).
            val added = problems.getValue(s) - witness.getValue(s).toSet()
            assertTrue("×$s : problèmes absents du témoin : $added", added.isEmpty())
        }
    }
}
