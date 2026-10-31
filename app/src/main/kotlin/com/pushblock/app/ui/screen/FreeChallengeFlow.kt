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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import kotlinx.coroutines.delay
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
        FreeChallenge.OPTIONS.forEach { option ->
            val gain = FreeChallenge.gainMs(option, earnedTodayMs)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(PbColors.SurfaceHigh)
                    .clickable(role = Role.Button) { onPick(option) }.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${option.pushUps} pompes", fontSize = 20.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary, modifier = Modifier.weight(1f))
                Text(
                    FreeChallenge.gainLabel(gain), fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    color = if (gain > 0L) PbColors.AccentBlue else PbColors.TextSecondary,
                )
            }
        }
        if (FreeChallenge.remainingMs(earnedTodayMs) <= 0L) {
            Text("Les pompes comptent quand même pour ton Parcours.", style = PbText.Label, color = PbColors.TextSecondary)
        }
    }
}

/** Feuille « Où mettre ton temps ? » : les applis surveillées et le temps restant de chacune (choix obligatoire). */
@Composable
private fun AppPickerSheet(apps: List<Pair<String, Long>>, onPick: (String) -> Unit) {
    PbSheet(onDismiss = {}, dismissible = false) {
        Text("Où mettre ton temps ?", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary)
        apps.forEach { (pkg, remainingMs) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(PbColors.SurfaceHigh)
                    .clickable(role = Role.Button) { onPick(pkg) }.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(AppLabels.of(pkg), fontSize = 18.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1)
                Text("${(remainingMs + 59_999L) / 60_000L} min restantes", style = PbText.Label, color = PbColors.TextSecondary)
            }
        }
    }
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

    fun credit(pkg: String) {
        UsageTracker.applyFreeCredit(pkg, gainedMs)
        appliedPkg = pkg
        stage = STAGE_DONE
    }

    // Sortie de l'appli (hors rotation) : défi abandonné ; choix d'appli en attente : l'appli la plus utilisée reçoit le temps.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if ((context as? Activity)?.isChangingConfigurations == true) return@LifecycleEventEffect
        when (stage) {
            STAGE_RUN, STAGE_REST -> onClose()
            STAGE_PICK -> usage.usage.entries.maxByOrNull { it.value.usedMs }?.key?.let { credit(it) }
        }
    }

    when (stage) {
        STAGE_RUN -> {
            BackHandler { onClose() }
            ChallengeScreen(vm, onModeChosen = { vm.setViewMode(it) }, onSuccess = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (vm.kind == ChallengeKind.BLOCK) {
                    // Même effet qu'à l'écran de blocage : cumul de l'appli bloquée à 0, grâce, défi compté.
                    vm.targetPackage?.let { UsageTracker.completeChallenge(it, BlockSettings.config.value.graceMs, vm.required) }
                    Toast.makeText(context, "Défi réussi", Toast.LENGTH_SHORT).show()
                    onClose()
                } else if (vm.setIndex < vm.sets - 1) {
                    stage = STAGE_REST // série suivante après le repos ; rien n'est compté avant la dernière
                } else {
                    gainedMs = UsageTracker.completeFreeChallenge(vm.required * vm.sets, vm.rewardMinutes)
                    val apps = UsageTracker.state.value.usage.keys.toList()
                    when {
                        gainedMs <= 0L || apps.isEmpty() -> stage = STAGE_DONE
                        apps.size == 1 -> credit(apps[0])
                        else -> stage = STAGE_PICK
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
            Box(Modifier.fillMaxSize().background(PbColors.Background))
            AppPickerSheet(usage.usage.map { (pkg, u) -> pkg to u.remainingMs }, onPick = { credit(it) })
        }
        else -> {
            BackHandler { onClose() }
            FreeChallengeResult(gainedMs, appliedPkg, vm.required * vm.sets, onClose)
        }
    }
}

/** Repos entre deux séries : décompte indicatif de [REST_SECONDS] s, « Prêt » lance la série suivante quand tu veux. */
@Composable
private fun SeriesRest(done: Int, sets: Int, onReady: () -> Unit) {
    var left by rememberSaveable { mutableIntStateOf(REST_SECONDS) }
    LaunchedEffect(Unit) { while (left > 0) { delay(1_000L); left-- } }
    Column(
        Modifier.fillMaxSize().background(PbColors.Background).safeDrawingPadding().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Série $done sur $sets terminée", fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary, textAlign = TextAlign.Center)
        Text(
            if (left > 0) "Repos : ${HomeLogic.clock(left * 1_000L)}" else "Prêt quand tu veux", style = PbText.Subtitle,
            color = PbColors.TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp),
        )
        PbPillButton("Commencer la série ${done + 1}", onClick = onReady, modifier = Modifier.fillMaxWidth().padding(top = 40.dp))
    }
}

/** Écran de fin sobre : « +12 min sur Instagram » et les pompes ajoutées au niveau. */
@Composable
private fun FreeChallengeResult(gainedMs: Long, pkg: String?, pushUps: Int, onDone: () -> Unit) {
    val xp by XpRepository.state.collectAsStateWithLifecycle()
    val gain by XpRepository.lastGain.collectAsStateWithLifecycle()
    val level = xp.progress
    val headline = when {
        gainedMs > 0L && pkg != null -> "+${gainedMs / 60_000L} min sur ${AppLabels.of(pkg)}"
        gainedMs <= 0L && FreeChallenge.remainingMs(UsageTracker.state.value.freeCreditMs) <= 0L -> "0 min (plafond atteint)"
        else -> "Défi libre réussi"
    }
    Column(
        Modifier.fillMaxSize().background(PbColors.Background).safeDrawingPadding().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(headline, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary, textAlign = TextAlign.Center)
        Text(
            gain?.let { "$pushUps pompes · +${it.xp} XP" } ?: "$pushUps pompes", style = PbText.Subtitle, color = PbColors.TextSecondary,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp),
        )
        when (gain?.reduced) {
            XpReduction.TIER -> Text("XP réduite après 50 pompes", style = PbText.Label, color = PbColors.TextSecondary, textAlign = TextAlign.Center)
            XpReduction.CAP -> Text("Plafond du jour atteint", style = PbText.Label, color = PbColors.TextSecondary, textAlign = TextAlign.Center)
            null -> Unit
        }
        Column(Modifier.fillMaxWidth().padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Niveau ${level.level} · ${level.xpInto} / ${level.xpSpan} XP", style = PbText.Label, color = PbColors.TextPrimary)
            PbProgressBar(level.fraction, PbColors.JourneyAccent)
        }
        PbPillButton("Terminer", onClick = onDone, modifier = Modifier.fillMaxWidth().padding(top = 40.dp))
    }
}
