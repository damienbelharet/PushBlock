package com.pushblock.app.horloge

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.pushblock.app.home.AppRow
import com.pushblock.app.home.HomeTiles
import com.pushblock.app.home.HomeTilesInput
import com.pushblock.app.ui.components.HomeTile
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.GaugeMemory
import com.pushblock.app.ui.components.GaugeShown
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.ProvideAppearance
import com.pushblock.app.ui.screen.TimeLeftCard
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.ui.theme.PushBlockTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 5b (PLAN_horloge_serie.md §17.5 / §17.6) — barre de la carte « Temps restant » à l'arrivée d'un supplément du défi libre, à HORLOGE FIGÉE : départ
 * (barre d'avant), teal (base resserrée à sa part de la limite du jour, part gagnée teal), fin grise (barre uniforme), retenue sous « LEVEL UP ! », pas rejouée,
 * jamais pendant la cascade, « Supprimer les animations » = état final directement ; TalkBack : la pastille se lit « 20 minutes gagnées ».
 * Même harnais que `HomeSessionUiTest` (apparition et mémoire de session fournies à la main, carte 2 déclarée visible).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class Phase5bAccueilTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val min = 60_000L

    private class Memory : GaugeMemory {
        val values = HashMap<String, GaugeShown>()
        override fun last(key: String) = values[key]
        override fun put(key: String, value: GaugeShown) { values[key] = value }
    }

    /** Instagram, 15 min utilisées ; limite 20 min, + [bonusMin] gagnées. */
    private fun instagram(bonusMin: Long) = AppRow("com.instagram.android", "Instagram", 15 * min, (20 + bonusMin) * min, false, bonusMs = bonusMin * min)

    private class Harness(app: AppRow, val tile: Boolean = false) {
        val appearance = Appearance.session()
        val memory = Memory()
        var screen by mutableStateOf(0)
        var hold by mutableStateOf(false)
        var motion by mutableStateOf(true)
        var app by mutableStateOf(app)
    }

    @Composable private fun Home(h: Harness) {
        // Police ×1,3 (celle du téléphone de Damien) : les images de l'animation sont comparables aux captures du Pixel.
        val d = androidx.compose.ui.platform.LocalDensity.current
        CompositionLocalProvider(LocalMotionEnabled provides h.motion, androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 1.3f)) {
            PushBlockTheme {
                ProvideAppearance(h.appearance, h.memory, h.hold) { a ->
                    LaunchedEffect(a) { a.tracker.reportCard(2, 2, true, a.now) }
                    Column(androidx.compose.ui.Modifier.background(PbColors.Background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        // Tuile d'appli du carrousel (posée, sans mémoire de jauge) : sa pastille suit l'animation de la barre de la carte.
                        if (h.tile) {
                            val input = HomeTilesInput(0L, 0L, 600, listOf(h.app), 0, 0, 0, 0, 0L)
                            HomeTile(HomeTiles.blockedApp(input), androidx.compose.ui.Modifier.width(190.dp).height(64.dp).testTag("tuile_appli"))
                        }
                        TimeLeftCard(listOf(h.app))
                    }
                }
            }
        }
    }

    private fun start(h: Harness) {
        rule.mainClock.autoAdvance = false
        rule.setContent { if (h.screen == 0) Home(h) else Box { Text("défi libre") } }
    }

    private fun step(ms: Long) {
        Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(ms)
    }

    /** Quitte l'Accueil (défi libre), applique [change], revient : une image. */
    private fun freeChallenge(h: Harness, change: () -> Unit) {
        h.screen = 1
        step(50)
        change()
        h.screen = 0
        step(16)
    }

    private fun width(tag: String): Float = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().size.width.toFloat()
    private fun fill(): Float = width("progress_bar_fill") / width("progress_bar")
    private fun gainedShown(): Boolean = rule.onAllNodesWithTagCount("progress_bar_gained") > 0 && width("progress_bar_gained") > 0f
    private fun gainedPart(): Float = if (rule.onAllNodesWithTagCount("progress_bar_gained") == 0) 0f else width("progress_bar_gained") / width("progress_bar")

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTagCount(tag: String) =
        onAllNodes(androidx.compose.ui.test.hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().size

    /** Image de la fenêtre dessinée tout de suite (sans attendre d'image : l'horloge est figée), écrite dans `app/build/horloge/phase5b/` si [name]. */
    private fun window(name: String? = null): android.graphics.Bitmap {
        val view = rule.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        if (name != null) {
            val dir = java.io.File("build/horloge/phase5b_bis").also { it.mkdirs() }
            java.io.FileOutputStream(java.io.File(dir, "$name.png")).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        return bmp
    }

    /** Couleur au centre de la part gagnée (fenêtre dessinée à l'instant figé). */
    private fun gainedColor(name: String? = null): Color {
        val b = rule.onNodeWithTag("progress_bar_gained", useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
        return Color(window(name).getPixel(b.center.x.toInt(), b.center.y.toInt()))
    }

    private fun near(a: Color, b: Color) = abs(a.red - b.red) < 0.02f && abs(a.green - b.green) < 0.02f && abs(a.blue - b.blue) < 0.02f

    private fun settledWithoutBonus(): Harness {
        val h = Harness(instagram(0))
        start(h)
        step(3_000) // cascade jouée
        assertEquals(0.75f, fill(), 0.01f)
        return h
    }

    @Test fun debut_teal_puis_fin_grise() {
        val h = settledWithoutBonus()
        freeChallenge(h) { h.app = instagram(20) }
        // Départ : la barre d'avant (15 sur 20), part gagnée nulle.
        assertEquals("départ", 0.75f, fill(), 0.01f)
        assertTrue("part gagnée nulle au départ : ${gainedPart()}", gainedPart() < 0.01f)
        window("anim_1_debut_x1_3")
        step(PbMotion.GaugeFill.toLong() / 3)
        window("anim_2_base_qui_se_resserre_x1_3")
        step(PbMotion.GaugeFill.toLong() * 2 / 3 + 50)
        // Base resserrée à 20 / 40, part gagnée teal à droite, part consommée 15 / 40.
        assertEquals("part gagnée", 0.5f, gainedPart(), 0.01f)
        assertEquals("part consommée", 0.375f, fill(), 0.01f)
        val teal = gainedColor("anim_3_teal_x1_3")
        assertTrue("teal : $teal", near(teal, PbColors.Bonus))
        step(PbMotion.BonusHold + PbMotion.BonusFade / 2L)
        val fading = gainedColor("anim_4_fondu_x1_3")
        assertTrue("fondu entre teal et piste : $fading", !near(fading, PbColors.Bonus) && !near(fading, PbColors.Track))
        step(PbMotion.BonusFade / 2L + 100L)
        // Fin : barre uniforme (plus de part gagnée dessinée), 15 sur 40.
        assertTrue("fin grise", !gainedShown())
        assertEquals(0.375f, fill(), 0.01f)
        val b = rule.onNodeWithTag("progress_bar", useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
        val end = Color(window("anim_5_fin_grise_x1_3").getPixel((b.left + b.width * 0.75f).toInt(), b.center.y.toInt()))
        assertTrue("piste grise à la place de la part gagnée : $end", near(end, PbColors.Track))
    }

    /** Minutes affichées (texte qui défile de la ligne). */
    private fun shownMinutes(): Int = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(com.pushblock.app.ui.components.ShownText), useUnmergedTree = true)
        .fetchSemanticsNodes().single().config[com.pushblock.app.ui.components.ShownText].filter { it.isDigit() }.toInt()

    /**
     * Cas vu sur le téléphone le 21/11 : usage nul (barre vide qui ne bouge pas), +5 min. Le chiffre affiché ne doit jamais montrer la valeur finale avant de
     * défiler (« 20 → 25 → 20 → 23 » avant la correction) : il ne fait que monter, de 20 à 25.
     */
    @Test fun usage_nul_le_chiffre_ne_saute_pas_a_la_valeur_finale() {
        val h = Harness(AppRow("com.instagram.android", "Instagram", 0L, 20 * min, false))
        start(h)
        step(3_000)
        assertEquals(20, shownMinutes())
        h.screen = 1
        step(50)
        // Comme sur le téléphone : l'Accueil revient d'abord avec l'état d'avant, le nouvel état arrive une image plus tard.
        h.screen = 0
        step(16)
        h.app = AppRow("com.instagram.android", "Instagram", 0L, 25 * min, false, bonusMs = 5 * min)
        val seen = mutableListOf<Int>()
        repeat(150) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeByFrame(); seen += shownMinutes() }
        assertEquals("départ", 20, seen.first())
        assertEquals("arrivée", 25, seen.last())
        assertTrue("le chiffre redescend ou saute : $seen", seen.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test fun pas_rejouee_au_retour_suivant() {
        val h = settledWithoutBonus()
        freeChallenge(h) { h.app = instagram(20) }
        step(3_000)
        freeChallenge(h) {} // aller-retour d'onglet, même supplément
        repeat(10) { step(100); assertTrue("rejouée à ${it * 100} ms", !gainedShown()) }
        assertEquals(0.375f, fill(), 0.01f)
    }

    @Test fun quitter_pendant_l_animation_ne_la_rejoue_pas() {
        val h = settledWithoutBonus()
        freeChallenge(h) { h.app = instagram(20) }
        step(300)
        freeChallenge(h) {}
        repeat(10) { step(100); assertTrue("rejouée", !gainedShown()) }
    }

    @Test fun retenue_sous_level_up() {
        val h = settledWithoutBonus()
        freeChallenge(h) { h.hold = true; h.app = instagram(20) }
        step(2_000)
        assertEquals("barre d'avant tant que le voile est ouvert", 0.75f, fill(), 0.01f)
        assertTrue(!gainedShown())
        h.hold = false // voile fermé
        step(16)
        step(PbMotion.GaugeFill.toLong() + 50)
        assertEquals(0.5f, gainedPart(), 0.01f)
        assertTrue(near(gainedColor(), PbColors.Bonus))
        step(PbMotion.BonusHold + PbMotion.BonusFade + 100L)
        assertTrue(!gainedShown())
    }

    @Test fun jamais_pendant_la_cascade() {
        // Première apparition de la session avec un supplément déjà là : la barre part de 0 sur la limite du jour, sans teal.
        val h = Harness(instagram(20))
        start(h)
        repeat(30) { step(100); assertTrue("teal pendant la cascade", !gainedShown()) }
        assertEquals(0.375f, fill(), 0.01f)
    }

    @Test fun supprimer_les_animations_etat_final_gris_directement() {
        val h = Harness(instagram(0)).also { it.motion = false }
        start(h)
        step(16)
        assertEquals(0.75f, fill(), 0.01f)
        freeChallenge(h) { h.app = instagram(20) }
        assertEquals("état final dès la première image", 0.375f, fill(), 0.01f)
        repeat(20) { step(100); assertTrue("teal sans animation", !gainedShown()) }
    }

    @Test fun supplement_qui_baisse_pas_de_teal() {
        val h = Harness(instagram(20))
        start(h)
        step(3_000)
        freeChallenge(h) { h.app = instagram(0) } // nouveau jour
        repeat(20) { step(100); assertTrue(!gainedShown()) }
    }

    // ——— 5b bis (décisions de Damien du 09/12, relecture Antigravity) ———

    private fun pills(): Int = rule.onAllNodesWithTagCount("bonus_pill")

    /** Pastilles dans la tuile d'appli (arbre non fusionné, sous le nœud de la tuile). */
    private fun tilePills(): Int = rule.onAllNodes(androidx.compose.ui.test.hasTestTag("bonus_pill") and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag("tuile_appli")), useUnmergedTree = true)
        .fetchSemanticsNodes().size

    /** Phrases TalkBack contenant « gagnées » (arbre fusionné = ce que TalkBack lit), une entrée par occurrence. */
    private fun spokenGains(): List<String> = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("lu") { true }).fetchSemanticsNodes()
        .flatMap { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        .flatMap { d -> Regex("\\d+ minutes gagnées").findAll(d).map { it.value }.toList() }

    /** Décision 2 : la pastille n'est visible QUE pendant l'animation (carte et tuile), avec la part teal ; ensuite, plus rien. */
    @Test fun pastille_seulement_pendant_l_animation_carte_et_tuile() {
        val h = Harness(instagram(0), tile = true)
        start(h)
        step(3_000)
        assertEquals("aucune pastille sans supplément", 0, pills())
        freeChallenge(h) { h.app = instagram(20) }
        assertEquals("départ (barre d'avant, part teal nulle) : pas encore de pastille", 0, pills())
        window("bis_1_depart_x1_3")
        step(PbMotion.GaugeFill.toLong() + 50)
        assertTrue(gainedShown())
        assertEquals("pendant : pastille sur la carte ET la tuile", 2, pills())
        assertEquals(1, tilePills())
        window("bis_2_pendant_teal_x1_3")
        step(PbMotion.BonusHold + PbMotion.BonusFade / 2L)
        assertEquals("pendant le fondu : pastilles encore là", 2, pills())
        window("bis_3_pendant_fondu_x1_3")
        step(PbMotion.BonusFade / 2L + 100L)
        assertTrue("fin grise", !gainedShown())
        assertEquals("après : plus de pastille, ni carte ni tuile", 0, pills())
        window("bis_4_apres_x1_3")
        freeChallenge(h) {}
        repeat(5) { step(100); assertEquals("retour suivant : pas de pastille", 0, pills()) }
    }

    /** Décision 2 : sans animation (supplément déjà là à la première apparition, « Supprimer les animations ») : pas de pastille du tout. */
    @Test fun sans_animation_pas_de_pastille() {
        val cascade = Harness(instagram(20), tile = true)
        start(cascade)
        repeat(30) { step(100); assertEquals("cascade : pas de pastille", 0, pills()) }
    }

    @Test fun animations_coupees_pas_de_pastille() {
        val h = Harness(instagram(0), tile = true).also { it.motion = false }
        start(h)
        step(16)
        freeChallenge(h) { h.app = instagram(20) }
        repeat(20) { step(100); assertEquals(0, pills()) }
        assertTrue("TalkBack suit l'affichage : ${spokenGains()}", spokenGains().isEmpty())
    }

    /** Décision 1 : appli bloquée = badge « Bloquée — défi requis » seul (comme la tuile), pas de pastille, aucune animation. */
    @Test fun ligne_bloquee_badge_seul_sans_animation() {
        val blocked = AppRow("com.instagram.android", "Instagram", 20 * min, 20 * min, true)
        val h = Harness(blocked)
        start(h)
        step(3_000)
        freeChallenge(h) { h.app = blocked.copy(thresholdMs = 25 * min, bonusMs = 5 * min) }
        repeat(25) { step(100); assertEquals("pastille sur une ligne bloquée", 0, pills()); assertTrue("animation lancée", !gainedShown()) }
        rule.onNode(androidx.compose.ui.test.hasText("Bloquée — défi requis"), useUnmergedTree = true).fetchSemanticsNode()
        window("bis_5_ligne_bloquee_x1_3")
        assertEquals("supplément noté vu (rien à rejouer au déblocage)", 5f * min, h.memory.values["bonus:com.instagram.android"]!!.number, 1f)
    }

    /** TalkBack : pendant l'animation, le supplément est lu UNE fois sur la tuile (avant : nœud fusionné + pastille = deux fois) et une fois sur la carte. */
    @Test fun talkback_supplement_lu_une_fois() {
        val h = Harness(instagram(0), tile = true)
        start(h)
        step(3_000)
        freeChallenge(h) { h.app = instagram(20) }
        step(PbMotion.GaugeFill.toLong() + 50)
        // Nœud fusionné de la tuile (celui que TalkBack lit) : « Instagram : 25 min… ».
        val tile = rule.onNode(hasContentDescription("Instagram :", substring = true)).fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" | ")
        assertEquals("tuile : « $tile »", 1, Regex("minutes gagnées").findAll(tile).count())
        assertEquals("carte + tuile : ${spokenGains()}", listOf("20 minutes gagnées", "20 minutes gagnées"), spokenGains())
        // Valeur lue = « restant / limite du jour ».
        val texts = rule.onAllNodes(androidx.compose.ui.test.hasText("min", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
            .mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { t -> t.text }?.replace(com.pushblock.app.home.HomeLogic.NBSP, ' ') }
        assertTrue("/ 40 min : $texts", texts.contains(" / 40 min"))
        step(PbMotion.BonusHold + PbMotion.BonusFade + 100L)
        assertTrue("après l'animation, plus rien n'est lu : ${spokenGains()}", spokenGains().isEmpty())
    }

    /** Rejeu : supplément arrivé animations coupées, puis animations réactivées dans la même session → rien n'est rejoué (mémoire mise à jour quand même). */
    @Test fun pas_de_rejeu_apres_reactivation_des_animations() {
        val h = settledWithoutBonus()
        h.motion = false
        step(100)
        freeChallenge(h) { h.app = instagram(20) }
        step(500)
        h.motion = true
        step(16)
        repeat(25) { step(100); assertTrue("rejouée après réactivation", !gainedShown()); assertEquals(0, pills()) }
        freeChallenge(h) {}
        repeat(10) { step(100); assertTrue("rejouée au retour", !gainedShown()) }
    }
}
