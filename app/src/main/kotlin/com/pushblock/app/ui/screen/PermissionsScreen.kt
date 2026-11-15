package com.pushblock.app.ui.screen

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import com.pushblock.app.ui.theme.PbMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.pushblock.app.permissions.OnboardingLogic
import com.pushblock.app.permissions.OnboardingStep
import com.pushblock.app.permissions.PermissionChecker
import com.pushblock.app.ui.components.BadgeKind
import com.pushblock.app.ui.components.PageIndicator
import com.pushblock.app.ui.components.PbBadge
import com.pushblock.app.ui.components.PbCard
import com.pushblock.app.ui.components.PbWideButton
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbText

val StatusGreen = PbColors.UsageGreen
val StatusRed = PbColors.UsageRed

/**
 * Onboarding : explication du concept puis une page par permission vitale (accessibilité, caméra, notifications), enfin un
 * récapitulatif. Aussi utilisé quand une permission vitale manque après coup : [done] vrai = pas d'introduction, départ sur la
 * première page en attente, croix de fermeture si [onClose] est fourni. Le statut est relu à chaque retour sur l'écran.
 * La surcouche du blocage utilise une fenêtre du service d'accessibilité : aucune permission « superposition » n'est demandée.
 */
@SuppressLint("BatteryLife")
@Composable
fun OnboardingScreen(done: Boolean, onDone: () -> Unit, onClose: (() -> Unit)?) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(PermissionChecker.read(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { status = PermissionChecker.read(context) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { status = PermissionChecker.read(context) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { status = PermissionChecker.read(context) }

    val steps = remember(done) { OnboardingLogic.steps(done) }
    var index by rememberSaveable { mutableIntStateOf(OnboardingLogic.startIndex(done, PermissionChecker.read(context))) }
    var previous by remember { mutableIntStateOf(index) }
    val step = steps[index]
    val granted = OnboardingLogic.isGranted(step, status)

    fun go(to: Int) { previous = index; index = to.coerceIn(0, steps.lastIndex) }

    Column(Modifier.fillMaxSize().background(PbColors.Background).safeDrawingPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (onClose != null) {
                    Icon(
                        Icons.Filled.Close, "Fermer", tint = PbColors.TextSecondary,
                        modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClose).padding(8.dp),
                    )
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { PageIndicator(steps.size, index) }
            Spacer(Modifier.size(48.dp))
        }

        AnimatedContent(
            targetState = index,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = { onboardingTransition(previous) },
            label = "onboarding",
        ) { i ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                StepPage(steps[i], status.camera, status.notifications, status.accessibility, status.batteryExempt) {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
        }

        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (step) {
                OnboardingStep.WELCOME -> PbWideButton("C'est parti", { go(index + 1) })
                OnboardingStep.ACCESSIBILITY -> PbWideButton(
                    if (granted) "Continuer" else "Ouvrir les réglages",
                    { if (granted) go(index + 1) else context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                )
                OnboardingStep.CAMERA -> PbWideButton(
                    if (granted) "Continuer" else "Autoriser la caméra",
                    { if (granted) go(index + 1) else cameraLauncher.launch(Manifest.permission.CAMERA) },
                )
                OnboardingStep.NOTIFICATIONS -> PbWideButton(
                    if (granted) "Continuer" else "Autoriser les notifications",
                    { if (granted) go(index + 1) else notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                )
                OnboardingStep.FINISH -> {
                    if (!status.batteryExempt) {
                        PbWideButton(
                            "Exemption de batterie (recommandé)", filled = false,
                            onClick = {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")),
                                )
                            },
                        )
                    }
                    PbWideButton("Terminer", onDone, enabled = status.canFinish)
                    if (!status.canFinish) {
                        Text(
                            "Manque : ${status.missing.joinToString(", ")}", color = StatusRed, style = PbText.Badge,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            if (index > 0) {
                Text(
                    "Retour", color = PbColors.AccentBlue, style = PbText.Label, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(CircleShape).clickable { go(index - 1) }.padding(vertical = 10.dp),
                )
            }
        }
    }
}

/** Transition entre étapes de l'onboarding : glissement d'1/4 de la largeur dans le sens du parcours ([previous] = étape quittée), avec fondu. */
internal fun AnimatedContentTransitionScope<Int>.onboardingTransition(previous: Int): ContentTransform {
    val dir = if (targetState >= previous) 1 else -1
    return (slideInHorizontally(PbMotion.SlideSpring) { it / 4 * dir } + fadeIn(PbMotion.FadeSpring)) togetherWith
        (slideOutHorizontally(PbMotion.SlideSpring) { -it / 4 * dir } + fadeOut(PbMotion.FadeSpring)) using PbSizeTransform
}

@Composable
internal fun StepPage(
    step: OnboardingStep, camera: Boolean, notifications: Boolean, accessibility: Boolean, battery: Boolean,
    onRestrictedHelp: () -> Unit,
) {
    when (step) {
        OnboardingStep.WELCOME -> {
            Hero(Icons.Filled.FitnessCenter, "Gagne ton temps d'écran")
            Subtitle("PushBlock bloque tes applis quand tu atteins ta limite du jour. Pour continuer, il faut faire des pompes : la caméra les compte pour toi.")
            PbCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Point("1", "Tu choisis les applis et leur limite.")
                    Point("2", "Le temps passé est compté en arrière-plan.")
                    Point("3", "Limite atteinte : un défi de pompes débloque l'appli.")
                }
            }
        }
        OnboardingStep.ACCESSIBILITY -> {
            Hero(Icons.Filled.Accessibility, "Service d'accessibilité", ok = accessibility)
            Subtitle("Il sert à savoir quelle appli est ouverte, pour compter le temps et afficher le blocage. Aucun texte ni contenu n'est lu ni envoyé.")
            Status(accessibility)
            if (!accessibility) {
                PbCard(Modifier.fillMaxWidth()) {
                    Text("Option grisée ? « Paramètres restreints »", style = PbText.Label, color = PbColors.TextPrimary, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Android bloque l'accessibilité des applis installées à la main. Réglages > Applis > PushBlock > ⋮ (en haut à droite) > " +
                            "Autoriser les paramètres restreints. Reviens ensuite activer PushBlock dans l'accessibilité.",
                        style = PbText.Badge, color = PbColors.TextSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    PbWideButton("Ouvrir l'accessibilité", onRestrictedHelp, filled = false)
                }
            }
        }
        OnboardingStep.CAMERA -> {
            Hero(Icons.Filled.Videocam, "Caméra", ok = camera)
            Subtitle("La caméra avant compte tes pompes en direct. L'image reste sur ton téléphone : rien n'est enregistré ni envoyé.")
            Status(camera)
        }
        OnboardingStep.NOTIFICATIONS -> {
            Hero(Icons.Filled.Notifications, "Notifications", ok = notifications)
            Subtitle("Une notification discrète affiche le temps restant et t'alerte si la protection est coupée.")
            Status(notifications)
        }
        OnboardingStep.FINISH -> {
            Hero(Icons.Filled.Shield, "Tout est prêt", ok = camera && notifications && accessibility)
            Subtitle("PushBlock protège maintenant ton temps d'écran.")
            PbCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    SummaryRow("Service d'accessibilité", accessibility)
                    SummaryRow("Caméra", camera)
                    SummaryRow("Notifications", notifications)
                    SummaryRow("Exemption de batterie (recommandé)", battery, optional = true)
                }
            }
        }
    }
}

@Composable
private fun Hero(icon: ImageVector, title: String, ok: Boolean = false) {
    Spacer(Modifier.height(12.dp))
    Box(
        Modifier.size(88.dp).clip(CircleShape).background(if (ok) PbColors.BadgeSuccess else PbColors.ButtonFill),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (ok) Icons.Filled.CheckCircle else icon, null, Modifier.size(44.dp),
            tint = if (ok) PbColors.OnBadgeSuccess else PbColors.OnButtonFill,
        )
    }
    Text(title, style = androidx.compose.material3.MaterialTheme.typography.headlineMedium, color = PbColors.TextPrimary)
}

@Composable
private fun Subtitle(text: String) = Text(text, style = PbText.Subtitle, color = PbColors.TextSecondary)

@Composable
private fun Status(ok: Boolean) {
    if (ok) PbBadge("Accordé", BadgeKind.SUCCESS) else PbBadge("Pas encore autorisé", BadgeKind.ERROR)
}

@Composable
private fun Point(number: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(PbColors.SurfaceHigh), contentAlignment = Alignment.Center) {
            Text(number, style = PbText.Label, color = PbColors.AccentBlue, fontWeight = FontWeight.Medium)
        }
        Text(text, style = PbText.Label, color = PbColors.TextPrimary, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SummaryRow(label: String, ok: Boolean, optional: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = PbText.Label, color = PbColors.TextPrimary, modifier = Modifier.weight(1f))
        when {
            ok -> PbBadge("Accordé", BadgeKind.SUCCESS)
            optional -> PbBadge("Facultatif", BadgeKind.NEUTRAL)
            else -> PbBadge("Manquant", BadgeKind.ERROR)
        }
    }
}
