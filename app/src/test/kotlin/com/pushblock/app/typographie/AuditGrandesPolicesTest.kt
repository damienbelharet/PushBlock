package com.pushblock.app.typographie

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.pushblock.app.mouvement.HubFixtures
import com.pushblock.app.mouvement.ResultParams
import com.pushblock.app.mouvement.ResultView
import com.pushblock.app.mouvement.XpPos
import com.pushblock.app.parcours.badgeFixture
import com.pushblock.app.parcours.xpAt
import com.pushblock.app.permissions.OnboardingStep
import com.pushblock.app.progress.FakeLimits
import com.pushblock.app.progress.ProgressDebug
import com.pushblock.app.progress.ProgressModel
import com.pushblock.app.progress.ScreenTotalSource
import com.pushblock.app.progress.Span
import com.pushblock.app.settings.SettingsState
import com.pushblock.app.time.TrustedDayRule
import com.pushblock.app.ui.components.AlertCard
import com.pushblock.app.ui.components.Appearance
import com.pushblock.app.ui.components.DetailMotion
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.MetricColors
import com.pushblock.app.ui.screen.AppPickerScreen
import com.pushblock.app.ui.screen.AppPickerSheet
import com.pushblock.app.ui.screen.BadgeFamilySheetContent
import com.pushblock.app.ui.screen.BadgesScreenContent
import com.pushblock.app.ui.screen.EditHomeScreen
import com.pushblock.app.ui.screen.FreeChallengeResultScreen
import com.pushblock.app.ui.screen.FreeChallengeSheet
import com.pushblock.app.ui.screen.GoalDetailScreen
import com.pushblock.app.ui.screen.GoalsSection
import com.pushblock.app.ui.screen.LevelUpScreen
import com.pushblock.app.ui.screen.MainShell
import com.pushblock.app.ui.screen.OnboardingScreen
import com.pushblock.app.ui.screen.PageTypeDialog
import com.pushblock.app.ui.screen.ParcoursScreenContent
import com.pushblock.app.ui.screen.ProgressDetailContent
import com.pushblock.app.ui.screen.ProgressHubBody
import com.pushblock.app.ui.screen.SeriesRest
import com.pushblock.app.ui.screen.SettingsViewModel
import com.pushblock.app.ui.screen.StepPage
import com.pushblock.app.ui.screen.Tab
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PushBlockTheme
import com.pushblock.app.xp.BadgeFamilies
import java.io.File
import java.time.ZoneOffset
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Audit « grandes polices » (nuit du 09 au 10/12, sans correction) : chaque écran à ×1,5 et ×2,0 en échelle NON linéaire, comme le téléphone
 * (`@Config(fontScale)` : configuration de l'activité, Compose en tire `Density(context)` avec le convertisseur d'Android 14+ ; aucun `LocalDensity` forcé).
 * Sorties : `app/build/docs-ref/grandes_polices/audit/` (une capture et un relevé des textes par écran et par échelle). Aucune assertion : c'est un relevé.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
abstract class AuditGrandesPolicesBase(private val scale: String) {
    companion object {
        const val OUT = "build/docs-ref/grandes_polices/audit"
    }

    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    @get:Rule val trustedDay = TrustedDayRule(HubFixtures.today)

    private val noop: () -> Unit = {}

    private fun capture(name: String, before: () -> Unit = {}, content: @Composable () -> Unit) {
        var ratio = 0f
        rule.setContent {
            val d = LocalDensity.current
            ratio = with(d) { 20.sp.toPx() / density } / 20f // ×1,5 linéaire = 1,5 ; le convertisseur non linéaire donne moins
            CompositionLocalProvider(LocalMotionEnabled provides false) { PushBlockTheme { content() } }
        }
        rule.waitForIdle()
        before()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_500, ignoreFrameDuration = true)
        File(OUT).mkdirs()
        captureScreenRoboImage("$OUT/${name}_x$scale.png")
        val lines = analyze()
        File("$OUT/textes_${name}_x$scale.tsv").writeText("# 20 sp rendus à ×%.3f de 20 dp\ndrapeaux\ttexte\tgauche\thaut\tdroite\tbas\n".format(ratio) + lines.joinToString("\n") + "\n")
    }

    /** Même relevé que `TypographieCaptureTest.analyze` : points de suspension, mot coupé, ligne plus large que sa boîte, lignes masquées, hors écran, chevauchement. */
    private fun analyze(): List<String> {
        val width = rule.activity.resources.displayMetrics.widthPixels
        val nodes = rule.onAllNodes(SemanticsMatcher("texte") { it.config.contains(SemanticsActions.GetTextLayoutResult) }, useUnmergedTree = true)
            .fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
        class T(val text: String, val b: androidx.compose.ui.geometry.Rect, val flags: MutableList<String>)
        val items = nodes.map { n ->
            val results = mutableListOf<TextLayoutResult>()
            n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val r = results.firstOrNull()
            val text = (n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: r?.layoutInput?.text?.text ?: "").replace("\n", " ⏎ ").replace("\t", " ")
            val flags = mutableListOf<String>()
            val b = n.boundsInRoot
            val fullyVisible = b.width >= n.size.width - 1f && b.height >= n.size.height - 1f && n.size.width > 0
            if (r != null && fullyVisible) {
                val txt = r.layoutInput.text.text
                if ((0 until r.lineCount).any { r.isLineEllipsized(it) }) flags += "points-de-suspension"
                if ((0 until r.lineCount - 1).any { i -> val e = r.getLineEnd(i, visibleEnd = false); e in 1 until txt.length && txt[e - 1].isLetterOrDigit() && txt[e].isLetterOrDigit() }) flags += "mot-coupé"
                if ((0 until r.lineCount).any { i -> r.getLineRight(i) - r.getLineLeft(i) > n.size.width + 1f }) flags += "plus-large-que-sa-boîte"
                if (r.lineCount > 0 && r.getLineEnd(r.lineCount - 1, visibleEnd = true) < txt.trimEnd().length) flags += "lignes-masquées"
                if (r.size.height > n.size.height + 1f) flags += "plus-haut-que-sa-boîte"
                if (b.right > width + 1f || b.left < -1f) flags += "hors-écran"
            }
            T(text, b, flags)
        }
        val roots = nodes.map { it.root }
        for (i in items.indices) for (j in i + 1 until items.size) {
            if (roots[i] !== roots[j]) continue
            val a = items[i]; val c = items[j]
            if (a.text.isBlank() || c.text.isBlank()) continue
            val w = minOf(a.b.right, c.b.right) - maxOf(a.b.left, c.b.left); val h = minOf(a.b.bottom, c.b.bottom) - maxOf(a.b.top, c.b.top)
            if (w > 3f && h > 3f && h > 0.25f * minOf(a.b.height, c.b.height)) { a.flags += "chevauche:«${c.text.take(24)}»"; c.flags += "chevauche:«${a.text.take(24)}»" }
        }
        return items.map { "${it.flags.joinToString(",")}\t${it.text}\t${it.b.left.toInt()}\t${it.b.top.toInt()}\t${it.b.right.toInt()}\t${it.b.bottom.toInt()}" }
    }

    private fun shell(tab: Tab): @Composable () -> Unit = {
        MainShell(
            tab = tab, onTab = {}, settingsVm = SettingsViewModel(), onPermissions = noop, onDevTools = noop,
            onFreeChallenge = {}, onBlockedChallenge = {}, onEditHome = noop, onOpenGoal = {},
        )
    }

    // ——— Onglets ———
    @Test fun accueil() = capture("accueil", content = shell(Tab.HOME))
    @Test fun progres() = capture("progres") { ProgressHubBody(HubFixtures.inputs(), Appearance.Settled, { _, _ -> }, {}) }
    @Test fun parcours() = capture("parcours") { ParcoursScreenContent(xpAt(7, into = 65), onSelect = {}, Modifier.fillMaxSize()) }
    @Test fun reglages() = capture("reglages", content = shell(Tab.SETTINGS))
    @Test fun reglages_info() = capture("reglages_info", before = {
        rule.onNodeWithContentDescription("Comment fonctionnent les réglages").performSemanticsAction(SemanticsActions.OnClick) // sans onde de toucher
    }, content = shell(Tab.SETTINGS))
    @Test fun reglages_choix_applis() = capture("reglages_choix_applis") {
        AppPickerScreen(SettingsState(), setOf("com.instagram.android"), onToggle = { _, _ -> }, onBack = {})
    }
    @Test fun personnalisation_accueil() = capture("personnalisation_accueil") { EditHomeScreen(onBack = {}) }

    // ——— Détails de Progrès ———
    private fun detail(span: Span): @Composable () -> Unit = {
        val today = HubFixtures.today
        val limit = 3 * 3_600_000L
        val data = ProgressDebug.fake(today, FakeLimits(limit, emptyMap(), 150), ZoneOffset.UTC, nowMs = 0L)
        val model = ProgressModel.build(ScreenTotalSource(data, today, limit), span, 0, today)
        val motion = DetailMotion(com.pushblock.app.ui.components.Reveal.Settled, com.pushblock.app.ui.components.Reveal.Settled, 0)
        ProgressDetailContent("Temps d'écran total", model, MetricColors.Screen, { Icon(Icons.Filled.PhoneAndroid, null, tint = it) }, span, {}, {}, {}, {}, {}, motion = motion)
    }
    @Test fun progres_detail_jour() = capture("progres_detail_jour", content = detail(Span.DAY))
    @Test fun progres_detail_semaine() = capture("progres_detail_semaine", content = detail(Span.WEEK))
    @Test fun progres_detail_mois() = capture("progres_detail_mois", content = detail(Span.MONTH))
    @Test fun progres_detail_annee() = capture("progres_detail_annee", content = detail(Span.YEAR))
    @Test fun objectif_detail() = capture("objectif_detail") { GoalDetailScreen(GoalKind.DAYS_UNDER_LIMITS, onBack = {}, onQuick = {}, onSeries = {}, onOpenDay = {}) }
    @Test fun cartes_objectifs() = capture("cartes_objectifs") {
        Box(Modifier.fillMaxSize().background(PbColors.Background)) {
            Column(Modifier.fillMaxSize()) {
                GoalsSection(listOf(WeeklyGoal(GoalKind.FREE_CHALLENGES, 1, 3), WeeklyGoal(GoalKind.DAYS_WITHOUT_JOKER, 2, 3), WeeklyGoal(GoalKind.DAYS_UNDER_LIMITS, 3, 7)))
                AlertCard(ProtectionBanner.ACCESSIBILITY_OFF, {})
                AlertCard(ProtectionBanner.NOTIFICATIONS_OFF, {})
            }
        }
    }

    // ——— Badges ———
    @Test fun badges() = capture("badges") { BadgesScreenContent(badgeFixture(), emptySet(), {}, onBack = {}, modifier = Modifier.fillMaxSize()) }
    @Test fun badge_feuille() = capture("badge_feuille") {
        Box(Modifier.fillMaxSize().background(PbColors.Background)) { BadgeFamilySheetContent(badgeFixture().progressOf(BadgeFamilies.byId("pompes")!!), {}) }
    }

    // ——— Onboarding ———
    @Test fun onboarding_depart() = capture("onboarding_depart") { OnboardingScreen(done = false, onDone = {}, onClose = null) }
    @Test fun onboarding_reprise() = capture("onboarding_reprise") { OnboardingScreen(done = true, onDone = {}, onClose = {}) }
    private fun page(step: OnboardingStep, camera: Boolean = false, notifications: Boolean = false): @Composable () -> Unit = {
        Column(Modifier.fillMaxSize().background(PbColors.Background).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            StepPage(step, camera, notifications, false, false) {}
        }
    }
    @Test fun onboarding_accessibilite() = capture("onboarding_accessibilite", content = page(OnboardingStep.ACCESSIBILITY))
    @Test fun onboarding_camera() = capture("onboarding_camera", content = page(OnboardingStep.CAMERA))
    @Test fun onboarding_notifications() = capture("onboarding_notifications", content = page(OnboardingStep.NOTIFICATIONS))
    @Test fun onboarding_fin() = capture("onboarding_fin", content = page(OnboardingStep.FINISH, camera = true, notifications = true))

    // ——— Blocage et défi ———
    @Test fun blocage() = capture("blocage") { BlockScreen("Instagram", "com.instagram.android", 20, "Défi 2 sur 4", 2, {}, {}) }
    @Test fun defi_sans_camera() = capture("defi_sans_camera") { ChallengeScreen(ChallengeViewModel(), {}, {}) }
    @Test fun repos_entre_series() = capture("repos_entre_series") { Box(Modifier.fillMaxSize().background(PbColors.Background)) { SeriesRest(done = 1, sets = 3, onReady = {}) } }
    @Test fun fin_defi_libre() = capture("fin_defi_libre") {
        FreeChallengeResultScreen(ResultView(ResultParams(XpPos(9, 200), XpPos(10, 20), 12, 20, false), "Instagram", null, null), {})
    }

    // ——— Feuilles et boîtes ———
    @Test fun defi_libre_feuille() = capture("defi_libre_feuille") { FreeChallengeSheet(earnedTodayMs = 5 * 60_000L, onPick = {}, onDismiss = {}) }
    @Test fun defi_libre_feuille_plafond() = capture("defi_libre_feuille_plafond") { FreeChallengeSheet(earnedTodayMs = FreeChallenge.DAILY_CAP_MS, onPick = {}, onDismiss = {}) }
    @Test fun choix_appli_feuille() = capture("choix_appli_feuille") {
        AppPickerSheet(listOf("com.instagram.android" to 12 * 60_000L, "com.instagram.lite" to 4 * 60_000L), onPick = {})
    }
    @Test fun boite_joker() = capture("boite_joker") { EmergencyDialog(onConfirm = {}, onDismiss = {}) }
    @Test fun boite_page_accueil() = capture("boite_page_accueil") { PageTypeDialog(onPick = {}, onDismiss = {}) }

    // ——— LEVEL UP (état final, animations coupées) ———
    @Test fun levelup_niveau() = capture("levelup_niveau") { Box(Modifier.fillMaxSize().background(PbColors.Background)) { LevelUpScreen(7, 8, onContinue = {}) } }
    @Test fun levelup_rang() = capture("levelup_rang") { Box(Modifier.fillMaxSize().background(PbColors.Background)) { LevelUpScreen(9, 10, onContinue = {}) } }
}

@Config(fontScale = 1.5f)
class AuditGrandesPolicesX15Test : AuditGrandesPolicesBase("1_5")

@Config(fontScale = 2.0f)
class AuditGrandesPolicesX20Test : AuditGrandesPolicesBase("2_0")
