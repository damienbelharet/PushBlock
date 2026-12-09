package com.pushblock.app.ui.screen

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.block.BlockSettings
import com.pushblock.app.block.ChallengeKind
import com.pushblock.app.block.ChallengeScreen
import com.pushblock.app.block.ChallengeViewModel
import com.pushblock.app.block.FreeChallenge
import com.pushblock.app.block.FreeOption
import com.pushblock.app.home.HomeLogic
import androidx.compose.runtime.remember
import com.pushblock.app.mouvement.ResultParams
import com.pushblock.app.mouvement.ResultView
import com.pushblock.app.mouvement.XpPos
import com.pushblock.app.xp.XpReduction
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.settings.AppLabels
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.ui.components.PbPillButton
import com.pushblock.app.ui.components.PbProgressBar
import com.pushblock.app.ui.components.PbSheet
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbText
import com.pushblock.app.usage.UsageTracker

/** Feuille « Défi libre » de l'Accueil : trois choix en cartes (pompes -> minutes) et le crédit restant aujourd'hui. */
@Composable
fun FreeChallengeSheet(earnedTodayMs: Long, onPick: (FreeOption) -> Unit, onDismiss: () -> Unit) {
    PbSheet(onDismiss) {
        Text("Défi libre", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary)
        Text(FreeChallenge.remainingLabel(earnedTodayMs), style = PbText.Subtitle, color = PbColors.TextSecondary)
        // Option A (§17.6) : le gain monte la limite du jour de l'appli choisie.
        if (FreeChallenge.remainingMs(earnedTodayMs) > 0L) Text(FreeChallenge.DESTINATION, style = PbText.Label, color = PbColors.TextSecondary)
        FreeChallenge.OPTIONS.forEach { option ->
            val gain = FreeChallenge.gainMs(option, earnedTodayMs)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(PbColors.SurfaceHigh)
                    .clickable(role = Role.Button) { onPick(option) }.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(com.pushblock.app.text.pompesCount(option.pushUps), fontSize = 20.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary, modifier = Modifier.weight(1f))
                Text(
                    FreeChallenge.gainLabel(gain), fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    color = if (gain > 0L) PbColors.Bonus else PbColors.TextSecondary, // supplément : teal, jamais de bleu (§17.6)
                )
            }
        }
        if (FreeChallenge.remainingMs(earnedTodayMs) <= 0L) {
            Text("Les pompes comptent quand même pour ton Parcours.", style = PbText.Label, color = PbColors.TextSecondary)
        }
    }
}

/**
 * Feuille « Où mettre ton temps ? » : les applis surveillées et le temps restant de chacune (choix obligatoire). Une appli de [blocked]
 * ne peut pas recevoir le temps (Q43 (a)) : grisée, sans action, « Bloquée » à la place du temps restant (dessin définitif en 5b).
 */
@Composable
internal fun AppPickerSheet(
    apps: List<Pair<String, Long>>, onPick: (String) -> Unit, blocked: Set<String> = emptySet(), gainMs: Long = 0L, dayLimits: Map<String, Long> = emptyMap(),
) {
    PbSheet(onDismiss = {}, dismissible = false) {
        Text("Où mettre ton temps ?", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary)
        // Gain réel en attente et où il va (option A, §17.6).
        if (gainMs > 0L) Text(FreeChallenge.pickerSubtitle(gainMs), style = PbText.Subtitle, color = PbColors.TextSecondary)
        apps.forEach { (pkg, remainingMs) ->
            val off = pkg in blocked
            val limit = dayLimits[pkg]
            // Colonne de gauche (nom, et aperçu de la limite du jour après le gain) et « N min restantes » à droite, à 12 dp d'écart au moins ; s'ils ne
            // tiennent pas côte à côte (grandes polices), « N min restantes » passe SOUS la colonne (avant : colonne écrasée, nom coupé, aperçu sur 4 lignes).
            androidx.compose.ui.layout.Layout(
                content = {
                    Column {
                        // Nom d'appli : points de suspension acceptés (DESIGN.md), nom complet pour TalkBack.
                        Text(AppLabels.of(pkg), fontSize = 18.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (gainMs > 0L && limit != null && !off) Text(FreeChallenge.limitPreview(limit, gainMs), style = PbText.Label, color = PbColors.TextSecondary)
                    }
                    Text(
                        if (off) "Bloquée" else "${com.pushblock.app.home.HomeLogic.durationLabel((remainingMs + 59_999L) / 60_000L * 60_000L)} restantes",
                        style = PbText.Label, color = PbColors.TextSecondary,
                    )
                },
                modifier = Modifier.fillMaxWidth().alpha(if (off) 0.38f else 1f).clip(RoundedCornerShape(20.dp)).background(PbColors.SurfaceHigh)
                    .clickable(enabled = !off, role = Role.Button) { onPick(pkg) }.padding(horizontal = 20.dp, vertical = 18.dp).testTag("choix_ligne"),
            ) { measurables, constraints ->
                val w = constraints.maxWidth
                val gap = 12.dp.roundToPx()
                val free = constraints.copy(minWidth = 0, minHeight = 0)
                val right = measurables[1].measure(free)
                val sideBySide = measurables[0].maxIntrinsicWidth(Int.MAX_VALUE / 2) + gap + right.width <= w
                val left = measurables[0].measure(free.copy(maxWidth = if (sideBySide) w - gap - right.width else w))
                val below = 4.dp.roundToPx()
                val h = if (sideBySide) maxOf(left.height, right.height) else left.height + below + right.height
                layout(w, h) {
                    if (sideBySide) {
                        left.placeRelative(0, (h - left.height) / 2)
                        right.placeRelative(w - right.width, (h - right.height) / 2)
                    } else {
                        left.placeRelative(0, 0)
                        right.placeRelative(0, left.height + below)
                    }
                }
            }
        }
    }
}

/**
 * Q44 (§17.2) : crédit du défi libre en attente au retour dans PushBlock (processus tué, appli quittée sur le choix) → « Où mettre ton
 * temps ? » réaffichée dès qu'une appli peut le recevoir ; toutes bloquées : rien (il expire à minuit, Q45).
 */
@Composable
fun PendingFreeCreditSheet() {
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    if (!usage.freePickerDue) return
    val scope = rememberCoroutineScope()
    var sent by remember(usage.freePendingMs) { mutableStateOf(false) }
    if (sent) return
    AppPickerSheet(usage.usage.map { (pkg, u) -> pkg to u.remainingMs }, blocked = usage.blocked, gainMs = usage.freePendingMs, dayLimits = usage.usage.mapValues { it.value.dayLimitMs }, onPick = { pkg ->
        sent = true // un seul envoi par affichage ; la garde du minuteur tient de toute façon (P8 D)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { withContext(NonCancellable) { UsageTracker.applyFreeCredit(pkg) } }
    })
}

private const val STAGE_RUN = 0
private const val STAGE_PICK = 1
private const val STAGE_DONE = 2
private const val STAGE_REST = 3
/** Repos indicatif entre deux séries (le bouton « Prêt » reste disponible). */
private const val REST_SECONDS = 60

/**
 * Défi lancé depuis l'Accueil, avec l'écran de défi EXISTANT (caméra, détecteur, bip, libération de la caméra). Deux origines :
 * - défi de blocage (bouton « Défi » quand une appli est bloquée) : même effet qu'à l'écran de blocage, retour à l'Accueil ;
 * - défi libre : choix de l'appli (si plusieurs), puis écran de fin « +12 min sur Instagram ».
 * Abandon (retour, ou sortie de l'appli pendant le défi) : rien n'est crédité ni compté.
 */
@Composable
fun ChallengeFlowScreen(vm: ChallengeViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    var stage by rememberSaveable { mutableIntStateOf(STAGE_RUN) }
    var gainedMs by rememberSaveable { mutableLongStateOf(0L) }
    var appliedPkg by rememberSaveable { mutableStateOf<String?>(null) }
    var xpBeforeLevel by rememberSaveable { mutableIntStateOf(-1) }
    var xpBeforeInto by rememberSaveable { mutableIntStateOf(0) }

    // Défis et crédit attendent la fin du chargement du minuteur (jamais ignorés) : lancés hors composition, sans annulation
    // (un défi réussi n'est jamais perdu), et exécutés tout de suite une fois chargé (UNDISPATCHED).
    val creditScope = rememberCoroutineScope()

    // Garde « déjà crédité » côté écran (P8 D) : un seul appui pris en compte, tant que l'étape est le choix.
    var picking by remember { mutableStateOf(false) }

    /** Tout le crédit en attente à [pkg] ; l'écran de fin affiche ce qui a réellement été attribué. */
    fun credit(pkg: String) {
        if (stage != STAGE_PICK || picking) return
        picking = true
        FreeChallengeTiming.mark("choix")
        creditScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val given = withContext(NonCancellable) { UsageTracker.applyFreeCredit(pkg) }
            gainedMs = given
            appliedPkg = pkg.takeIf { given > 0L }
            stage = STAGE_DONE
        }
    }

    // Sortie de l'appli (hors rotation) : défi abandonné. Sur le choix d'appli : rien n'est attribué (Q44) ; le crédit reste en attente
    // sur le disque et « Où mettre ton temps ? » est réaffichée au retour.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if ((context as? Activity)?.isChangingConfigurations == true) return@LifecycleEventEffect
        when (stage) {
            STAGE_RUN, STAGE_REST -> onClose()
        }
    }

    when (stage) {
        STAGE_RUN -> {
            BackHandler { onClose() }
            ChallengeScreen(vm, onModeChosen = { vm.setViewMode(it) }, onSuccess = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (vm.kind == ChallengeKind.BLOCK) {
                    // Même effet qu'à l'écran de blocage : cumul de l'appli bloquée à 0, grâce, défi compté.
                    vm.targetPackage?.let { pkg ->
                        val grace = BlockSettings.config.value.graceMs
                        val required = vm.required
                        val startDay = vm.startDay // P14
                        creditScope.launch(start = CoroutineStart.UNDISPATCHED) {
                            withContext(NonCancellable) { UsageTracker.completeChallenge(pkg, grace, required, startDay) }
                        }
                    }
                    Toast.makeText(context, "Défi réussi", Toast.LENGTH_SHORT).show()
                    onClose()
                } else if (vm.setIndex < vm.sets - 1) {
                    stage = STAGE_REST // série suivante après le repos ; rien n'est compté avant la dernière
                } else {
                    FreeChallengeTiming.mark("succès")
                    // XP d'AVANT le défi : départ de la barre et des « +N XP » de l'écran de fin (lue juste avant le crédit).
                    XpPos.of(XpRepository.state.value).let { xpBeforeLevel = it.level; xpBeforeInto = it.into }
                    val pushUps = vm.required * vm.sets
                    val reward = vm.rewardMinutes
                    creditScope.launch(start = CoroutineStart.UNDISPATCHED) {
                        val out = withContext(NonCancellable) { UsageTracker.completeFreeChallengeDetailed(pushUps, reward) }
                        FreeChallengeTiming.mark("crédité")
                        // Une seule appli pouvait le recevoir : déjà attribué (même mutation). Sinon choix, s'il y a une appli pour le
                        // recevoir ; toutes bloquées : le crédit attend (feuille au déblocage, ou expiré à minuit).
                        gainedMs = if (out.appliedPkg != null) out.appliedMs else out.gainedMs
                        appliedPkg = out.appliedPkg
                        stage = if (out.pendingMs > 0L && UsageTracker.state.value.freeTargets.isNotEmpty()) STAGE_PICK else STAGE_DONE
                    }
                }
            })
        }
        STAGE_REST -> {
            BackHandler { onClose() }
            SeriesRest(done = vm.setIndex + 1, sets = vm.sets, onReady = { vm.nextSet(); stage = STAGE_RUN })
        }
        STAGE_PICK -> {
            BackHandler { } // le choix est obligatoire : le temps gagné ne se perd pas
            LaunchedEffect(Unit) { FreeChallengeTiming.mark("choix affiché") }
            Box(Modifier.fillMaxSize().background(PbColors.Background))
            AppPickerSheet(
                usage.usage.map { (pkg, u) -> pkg to u.remainingMs }, onPick = { credit(it) }, blocked = usage.blocked,
                gainMs = usage.freePendingMs, dayLimits = usage.usage.mapValues { it.value.dayLimitMs },
            )
        }
        else -> {
            BackHandler { onClose() }
            // L'XP est publiée APRÈS son écriture (P9) : l'écran de fin attend qu'elle le soit, sinon il figerait l'XP d'avant le défi.
            var xpWritten by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                FreeChallengeTiming.mark("attente XP")
                XpRepository.flush()
                FreeChallengeTiming.mark("XP écrite")
                xpWritten = true
            }
            if (xpWritten) {
                FreeChallengeResult(gainedMs, appliedPkg, vm.required * vm.sets, if (xpBeforeLevel >= 1) XpPos(xpBeforeLevel, xpBeforeInto) else null, onClose)
            } else {
                Box(Modifier.fillMaxSize().background(PbColors.Background))
            }
        }
    }
}

/** Repos entre deux séries : décompte indicatif de [REST_SECONDS] s, « Prêt » lance la série suivante quand tu veux. */
@Composable
internal fun SeriesRest(done: Int, sets: Int, onReady: () -> Unit) {
    var left by rememberSaveable { mutableIntStateOf(REST_SECONDS) }
    LaunchedEffect(Unit) { while (left > 0) { delay(1_000L); left-- } }
    Column(
        Modifier.fillMaxSize().background(PbColors.Background).safeDrawingPadding().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Série $done sur $sets terminée", fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary, textAlign = TextAlign.Center)
        Text(
            if (left > 0) "Repos : ${HomeLogic.clock(left * 1_000L)}" else "Prêt quand tu veux", style = PbText.Subtitle.copy(fontFeatureSettings = com.pushblock.app.ui.theme.TNUM),
            color = PbColors.TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp),
        )
        PbPillButton("Commencer la série ${done + 1}", onClick = onReady, modifier = Modifier.fillMaxWidth().padding(top = 40.dp))
    }
}

/** Écran de fin sobre : « +12 min sur Instagram » et les pompes ajoutées au niveau. */
@Composable
private fun FreeChallengeResult(gainedMs: Long, pkg: String?, pushUps: Int, xpBefore: XpPos?, onDone: () -> Unit) {
    val xp by XpRepository.state.collectAsStateWithLifecycle()
    val gain by XpRepository.lastGain.collectAsStateWithLifecycle()
    val headline = when {
        gainedMs > 0L && pkg != null -> "+${com.pushblock.app.home.HomeLogic.durationLabel(gainedMs)} sur ${AppLabels.of(pkg)}"
        gainedMs <= 0L && FreeChallenge.remainingMs(UsageTracker.state.value.freeCreditMs) <= 0L -> FreeChallenge.gainLabel(0L)
        else -> "Défi libre réussi"
    }
    // Position d'XP d'arrivée figée à la première composition de l'écran ; départ = XP d'AVANT le défi (lue juste avant le crédit), sinon aucun défilement.
    val to = remember { XpPos.of(xp) }
    val from = xpBefore?.takeIf { it <= to } ?: to
    val minutes = if (gainedMs > 0L && pkg != null) (gainedMs / 60_000L).toInt() else null
    val view = ResultView(
        ResultParams(from, to, minutes, pushUps, gain?.reduced != null), pkg?.let { AppLabels.of(it) }, headline, gain?.reduced,
    )
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        FreeChallengeTiming.mark("écran de fin", end = true)
    }
    FreeChallengeResultScreen(view, onDone)
}
