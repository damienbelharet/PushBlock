package com.pushblock.app.typographie

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.pushblock.app.block.BlockScreen
import com.pushblock.app.block.ChallengeScreen
import com.pushblock.app.block.ChallengeViewModel
import com.pushblock.app.block.EmergencyDialog
import com.pushblock.app.block.FreeChallenge
import com.pushblock.app.home.GoalKind
import com.pushblock.app.home.ProtectionBanner
import com.pushblock.app.home.WeeklyGoal
import com.pushblock.app.permissions.OnboardingStep
import com.pushblock.app.settings.SettingsState
import com.pushblock.app.ui.components.AlertCard
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.screen.AppPickerScreen
import com.pushblock.app.ui.screen.AppPickerSheet
import com.pushblock.app.ui.screen.EditHomeScreen
import com.pushblock.app.ui.screen.FreeChallengeSheet
import com.pushblock.app.ui.screen.GoalsSection
import com.pushblock.app.ui.screen.MainShell
import com.pushblock.app.ui.screen.OnboardingScreen
import com.pushblock.app.ui.screen.PageTypeDialog
import com.pushblock.app.ui.screen.SeriesRest
import com.pushblock.app.ui.screen.SettingsViewModel
import com.pushblock.app.ui.screen.StepPage
import com.pushblock.app.ui.screen.Tab
import com.pushblock.app.ui.screen.UsageDebugPanel
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Chantier Typographie : captures de chaque écran aux échelles de police 1,0 / 1,3 / 1,5 / 2,0 (448 × 997 dp, 3 px/dp) pour les comparer avant / après.
 * Dossier de sortie : variable d'environnement TYPO_PHASE = avant | apres (défaut « apres »). Aucune assertion : ce sont des captures.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class TypographieCaptureTest {
    companion object {
        val PHASE: String = System.getenv("TYPO_PHASE") ?: "apres"
        val SCALES = listOf(1.0f, 1.3f, 1.5f, 2.0f)
        private val lines = java.util.Collections.synchronizedList(mutableListOf<String>())

        /** Inventaire de TOUS les textes rendus (écran, échelle, texte, famille réellement appliquée, chiffres, débordements, chevauchements). */
        @org.junit.AfterClass @JvmStatic fun writeInventory() {
            // Toutes les sorties vont dans `app/build/typographie` : les références `docs/ref/typographie` ne changent que sur demande explicite (jamais écrites par la suite).
            val dir = java.io.File(OUT).also { it.mkdirs() }
            java.io.File(dir, "inventaire_$PHASE.tsv").writeText("écran\téchelle\tfamille\tchiffres\tdrapeaux\ttexte\n" + lines.sorted().joinToString("\n") + "\n")
            // Contrôle : aucune ligne « chevauche » absente de l'inventaire COMMITÉ (docs/ref/typographie/inventaire_apres.tsv) : un nouveau chevauchement fait échouer.
            if (PHASE == "apres") {
                val committed = java.io.File("../docs/ref/typographie/inventaire_apres.tsv")
                if (committed.exists()) {
                    val known = committed.readLines().filter { it.contains("chevauche") }.toSet()
                    val added = lines.filter { it.contains("chevauche") && it !in known }.sorted()
                    org.junit.Assert.assertTrue("chevauchements absents de docs/ref/typographie/inventaire_apres.tsv :\n" + added.joinToString("\n"), added.isEmpty())
                }
            }
        }

        /** Dossier de sortie des captures, de l'inventaire et des planches (relatif au module `app`). */
        const val OUT = "build/typographie"
    }

    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** Échelle des fenêtres de dialogue remise à ×1,0 (configuration partagée dans la JVM). */
    @org.junit.After fun resetDialogScale() = DialogFontScale.apply(rule.activity, 1f)

    /** Jour de confiance publié (source simulée), sans charger UsageTracker. */
    @get:Rule val trustedDay = com.pushblock.app.time.TrustedDayRule()
    private val scale = mutableFloatStateOf(1f)

    private fun sx(s: Float) = s.toString().replace('.', '_')

    private fun family(f: androidx.compose.ui.text.font.FontFamily?): String = when (f) {
        null, androidx.compose.ui.text.font.FontFamily.Default -> "Roboto"
        is androidx.compose.ui.text.font.FontListFontFamily ->
            if (f.fonts.isNotEmpty() && f.fonts.all { it is androidx.compose.ui.text.font.ResourceFont && it.resId == com.pushblock.app.R.font.google_sans_flex }) "GoogleSansFlex" else "autre-liste"
        else -> "système:$f"
    }

    /** Lit chaque texte de l'écran (arbre non fusionné) : famille appliquée, `tnum`, texte coupé / rogné / hors écran, chevauchement avec un autre texte. */
    private fun analyze(name: String, s: Float) {
        val width = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().resources.displayMetrics.widthPixels
        val nodes = rule.onAllNodes(
            androidx.compose.ui.test.SemanticsMatcher("texte") { it.config.contains(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) }, useUnmergedTree = true,
        ).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
        class T(val text: String, val b: androidx.compose.ui.geometry.Rect, val flags: MutableList<String>)
        val items = nodes.map { n ->
            val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            n.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val r = results.firstOrNull()
            val text = (n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString("") { it.text } ?: r?.layoutInput?.text?.text ?: "").replace("\n", " ⏎ ").replace("\t", " ")
            val flags = mutableListOf<String>()
            val b = n.boundsInRoot
            // Les `didOverflow*` de Compose sont vrais pour ~60 % des textes (arrondis de mesure) : on mesure plutôt ce qui se voit.
            // Seuls les textes entièrement visibles comptent (le contenu défilé sous la barre du bas n'est pas « coupé »).
            val fullyVisible = b.width >= n.size.width - 1f && b.height >= n.size.height - 1f && n.size.width > 0
            if (r != null && fullyVisible) {
                val txt = r.layoutInput.text.text
                if ((0 until r.lineCount).any { r.isLineEllipsized(it) }) flags += "points-de-suspension"
                // Mot coupé au milieu : une ligne finit entre deux lettres / chiffres.
                if ((0 until r.lineCount - 1).any { i -> val e = r.getLineEnd(i, visibleEnd = false); e in 1 until txt.length && txt[e - 1].isLetterOrDigit() && txt[e].isLetterOrDigit() }) flags += "mot-coupé"
                // Ligne plus large que sa boîte (le texte dépasse, donc rogné ou déborde sur le voisin).
                if ((0 until r.lineCount).any { i -> r.getLineRight(i) - r.getLineLeft(i) > n.size.width + 1f }) flags += "plus-large-que-sa-boîte"
                // Lignes masquées par maxLines.
                if (r.lineCount > 0 && r.getLineEnd(r.lineCount - 1, visibleEnd = true) < txt.trimEnd().length) flags += "lignes-masquées"
                if (b.right > width + 1f || b.left < -1f) flags += "hors-écran"
            }
            val style = r?.layoutInput?.style
            Triple(T(text, b, flags), family(style?.fontFamily), style?.fontFeatureSettings ?: "")
        }
        // Chevauchements : deux textes dont les boîtes se recouvrent de plus de 3 px dans les deux sens.
        // Faux positifs écartés (triés à la main sur les captures, PLAN_typographie.md §9) :
        //  - deux textes de FENÊTRES différentes (boîte de dialogue / feuille et écran derrière) : leurs boîtes sont dans le repère de leur propre fenêtre,
        //    elles ne se superposent pas à l'écran ;
        //  - un texte vide (la saisie d'un champ de texte vide, sous son texte indicatif « Rechercher ») : rien à lire, rien qui se chevauche.
        val roots = nodes.map { it.root }
        for (i in items.indices) for (j in i + 1 until items.size) {
            if (roots[i] !== roots[j]) continue
            if (items[i].first.text.isBlank() || items[j].first.text.isBlank()) continue
            val a = items[i].first; val c = items[j].first
            val w = minOf(a.b.right, c.b.right) - maxOf(a.b.left, c.b.left); val h = minOf(a.b.bottom, c.b.bottom) - maxOf(a.b.top, c.b.top)
            // Chevauchement = les boîtes se recouvrent de plus de 3 px ET de plus de 25 % de la hauteur du plus petit (les interlignes qui se touchent ne comptent pas).
            if (w > 3f && h > 3f && h > 0.25f * minOf(a.b.height, c.b.height)) { a.flags += "chevauche:«${c.text.take(24)}»"; c.flags += "chevauche:«${a.text.take(24)}»" }
        }
        items.forEach { (t, fam, feat) -> lines += "$name\t×${s}\t$fam\t$feat\t${t.flags.joinToString(",")}\t${t.text}" }
        if (PHASE == "apres") {
            val bad = items.filter { it.second != "GoogleSansFlex" }.map { "${it.second} : «${it.first.text}»" }
            org.junit.Assert.assertTrue("$name ×$s : textes qui ne sont pas en Google Sans Flex : $bad", bad.isEmpty())
        }
    }

    /** Pose le contenu une fois puis capture aux 4 échelles (l'échelle est un état : pas de nouvelle composition racine). */
    private fun capture(name: String, before: () -> Unit = {}, content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.floatValue), LocalMotionEnabled provides false) {
                PushBlockTheme { content() }
            }
        }
        rule.waitForIdle()
        before()
        for (s in SCALES) {
            scale.floatValue = s
            // Feuilles et boîtes de dialogue : leur fenêtre suit aussi l'échelle (sinon capturées à ×1,0 aux 4 échelles, 5b bis).
            DialogFontScale.apply(rule.activity, s)
            rule.waitForIdle()
            rule.mainClock.advanceTimeBy(1_500, ignoreFrameDuration = true)
            captureScreenRoboImage("$OUT/$PHASE/${name}_x${sx(s)}.png")
            analyze(name, s)
        }
    }

    private val noop: () -> Unit = {}

    private fun shell(tab: Tab): @Composable () -> Unit = {
        MainShell(
            tab = tab, onTab = {}, settingsVm = SettingsViewModel(), onPermissions = noop, onDevTools = noop,
            onFreeChallenge = {}, onBlockedChallenge = {}, onEditHome = noop, onOpenGoal = {},
        )
    }

    // ——— Écrans de la première série de captures ———
    @Test fun accueil() = capture("accueil", content = shell(Tab.HOME))
    @Test fun reglages() = capture("reglages", content = shell(Tab.SETTINGS))
    @Test fun barre_du_bas_progres() = capture("barre_du_bas_progres", content = shell(Tab.PROGRESS))

    @Test fun cartes_objectifs() = capture("cartes_objectifs") {
        Box(Modifier.fillMaxSize().background(PbColors.Background)) {
            Column(Modifier.fillMaxSize()) {
                GoalsSection(
                    listOf(
                        WeeklyGoal(GoalKind.FREE_CHALLENGES, 1, 3),
                        WeeklyGoal(GoalKind.DAYS_WITHOUT_JOKER, 2, 3),
                        WeeklyGoal(GoalKind.DAYS_UNDER_LIMITS, 3, 7),
                    ),
                )
                AlertCard(ProtectionBanner.ACCESSIBILITY_OFF, {})
                AlertCard(ProtectionBanner.NOTIFICATIONS_OFF, {})
            }
        }
    }

    @Test fun defi_libre_feuille() = capture("defi_libre_feuille") { FreeChallengeSheet(earnedTodayMs = 5 * 60_000L, onPick = {}, onDismiss = {}) }
    @Test fun defi_libre_feuille_plafond() = capture("defi_libre_feuille_plafond") { FreeChallengeSheet(earnedTodayMs = FreeChallenge.DAILY_CAP_MS, onPick = {}, onDismiss = {}) }

    @Test fun blocage() = capture("blocage") { BlockScreen("Instagram", "com.instagram.android", 20, "Défi 2 sur 4", 2, {}, {}) }
    @Test fun defi_sans_camera() = capture("defi_sans_camera") { ChallengeScreen(ChallengeViewModel(), {}, {}) }
    // Pas de capture avec caméra : CameraX ne démarre pas en JVM (IllegalStateException constaté) ; l'écran se valide sur le téléphone (étape 3).

    @Test fun onboarding() = capture("onboarding_depart") { OnboardingScreen(done = false, onDone = {}, onClose = null) }
    @Test fun onboarding_reprise() = capture("onboarding_reprise") { OnboardingScreen(done = true, onDone = {}, onClose = {}) }
    @Test fun developpeur() = capture("panneau_developpeur") { UsageDebugPanel(Modifier.fillMaxSize()) }

    // ——— Écrans rendus accessibles (composables passés en `internal`) ———
    private fun page(step: OnboardingStep, camera: Boolean = false, notifications: Boolean = false, accessibility: Boolean = false): @Composable () -> Unit = {
        Column(Modifier.fillMaxSize().background(PbColors.Background).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            StepPage(step, camera, notifications, accessibility, false) {}
        }
    }

    @Test fun onboarding_accessibilite() = capture("onboarding_accessibilite", content = page(OnboardingStep.ACCESSIBILITY))
    @Test fun onboarding_camera() = capture("onboarding_camera", content = page(OnboardingStep.CAMERA))
    @Test fun onboarding_notifications() = capture("onboarding_notifications", content = page(OnboardingStep.NOTIFICATIONS))
    @Test fun onboarding_fin() = capture("onboarding_fin", content = page(OnboardingStep.FINISH, camera = true, notifications = true))

    @Test fun choix_appli_feuille() = capture("choix_appli_feuille") {
        AppPickerSheet(listOf("com.instagram.android" to 12 * 60_000L, "com.instagram.lite" to 4 * 60_000L), onPick = {})
    }

    @Test fun repos_entre_series() = capture("repos_entre_series") {
        Box(Modifier.fillMaxSize().background(PbColors.Background)) { SeriesRest(done = 1, sets = 3, onReady = {}) }
    }

    @Test fun boite_joker() = capture("boite_joker") { EmergencyDialog(onConfirm = {}, onDismiss = {}) }
    @Test fun boite_page_accueil() = capture("boite_page_accueil") { PageTypeDialog(onPick = {}, onDismiss = {}) }
    @Test fun personnalisation_accueil() = capture("personnalisation_accueil") { EditHomeScreen(onBack = {}) }

    @Test fun reglages_choix_applis() = capture("reglages_choix_applis") {
        AppPickerScreen(SettingsState(), setOf("com.instagram.android"), onToggle = { _, _ -> }, onBack = {})
    }

    @Test fun reglages_info() = capture("reglages_info", before = {
        // Action de la sémantique et non toucher simulé : `performClick` laissait sur le bouton « i » une onde de toucher qui variait d'une exécution à l'autre.
        rule.onNodeWithContentDescription("Comment fonctionnent les réglages").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.waitForIdle()
    }, content = shell(Tab.SETTINGS))
}
