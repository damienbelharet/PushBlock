package com.pushblock.app.block

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Lock
import androidx.compose.foundation.Image
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.pushblock.app.ui.components.BadgeKind
import com.pushblock.app.ui.components.CookieShape
import com.pushblock.app.ui.components.PbBadge
import com.pushblock.app.ui.components.PbCard
import com.pushblock.app.ui.components.PbWideButton
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbText
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.delay
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import com.pushblock.app.ui.theme.TNUM
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.pushup.FrontConfig
import com.pushblock.app.pushup.FrontStage
import com.pushblock.app.pushup.PoseImageAnalyzer
import com.pushblock.app.pushup.PushUpConfig
import com.pushblock.app.pushup.ViewMode
import com.pushblock.app.ui.components.CameraPreview
import com.pushblock.app.ui.components.SkeletonOverlay
import java.util.concurrent.Executors

/**
 * Écran « Temps écoulé » : fond sombre immersif teinté de rouge, appli bloquée en grand, nombre de pompes requis, bouton
 * principal « Faire le défi » et bouton contour « Utiliser un joker ».
 */
@Composable
fun BlockScreen(appName: String?, appPackage: String?, required: Int, challengeLabel: String?, emergencyLeft: Int, onStart: () -> Unit, onEmergency: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    if (confirming) EmergencyDialog(onConfirm = { confirming = false; onEmergency() }, onDismiss = { confirming = false })
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xFF3B1714), 0.65f to PbColors.Background, 1f to PbColors.Background)),
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                PbBadge("Temps écoulé", BadgeKind.ERROR)
                Spacer(Modifier.height(28.dp))
                AppIcon(appPackage)
                Spacer(Modifier.height(20.dp))
                Text(
                    appName ?: "Appli bloquée", style = MaterialTheme.typography.headlineMedium,
                    color = PbColors.TextPrimary, textAlign = TextAlign.Center,
                )
                Text("Limite du jour atteinte", style = PbText.Subtitle, color = PbColors.TextSecondary, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(32.dp))
                PbCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(com.pushblock.app.text.pompesCount(required), style = PbText.BigNumber, color = PbColors.TextPrimary)
                        Text("pour continuer", style = PbText.Subtitle, color = PbColors.TextSecondary)
                        challengeLabel?.let {
                            Spacer(Modifier.height(8.dp))
                            PbBadge(it, BadgeKind.NEUTRAL)
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PbWideButton("Faire le défi", onStart, icon = Icons.Filled.FitnessCenter)
                PbWideButton("Utiliser un joker ($emergencyLeft)", { confirming = true }, filled = false, enabled = emergencyLeft > 0)
            }
        }
    }
}

/** Vraie icône de l'appli bloquée (PackageManager) ; cadenas si elle est introuvable. */
@Composable
private fun AppIcon(pkg: String?) {
    val context = LocalContext.current
    val icon = remember(pkg) {
        pkg?.let { runCatching { context.packageManager.getApplicationIcon(it).toBitmap(192, 192).asImageBitmap() }.getOrNull() }
    }
    if (icon != null) {
        Image(icon, null, Modifier.size(96.dp).clip(RoundedCornerShape(24.dp)))
    } else {
        Box(Modifier.size(96.dp).clip(CookieShape()).background(PbColors.BadgeError), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Lock, null, Modifier.size(48.dp), tint = PbColors.OnBadgeError)
        }
    }
}

/** Confirmation du déblocage d'urgence : le bouton de confirmation n'est actif qu'après 10 s. */
@Composable
internal fun EmergencyDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    var secondsLeft by remember { mutableIntStateOf(10) }
    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1000)
            secondsLeft--
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Joker") },
        text = { Text("Tu auras quelques minutes sans blocage, puis le blocage reviendra. Ton temps du jour n'est pas remis à zéro.") },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = secondsLeft == 0) {
                Text(if (secondsLeft > 0) "Confirmer (${secondsLeft}s)" else "Confirmer", style = com.pushblock.app.ui.theme.tnumStyle())
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

/** Écran caméra du défi : même détecteur que l'écran de test, compteur en grand, message d'état. */
@Composable
fun ChallengeScreen(vm: ChallengeViewModel, onModeChosen: (ViewMode) -> Unit, onSuccess: () -> Unit) {
    val context = LocalContext.current
    var hasCamera by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCamera = it }
    if (!hasCamera) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("La caméra est nécessaire pour compter les pompes.", style = PbText.Subtitle, color = PbColors.TextPrimary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            PbWideButton("Autoriser la caméra", { launcher.launch(Manifest.permission.CAMERA) })
        }
        return
    }

    val viewMode by vm.viewMode.collectAsStateWithLifecycle()
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val faceMode = viewMode == ViewMode.FRONT
    PortraitLockEffect(portraitOnly = faceMode)

    // Recréés à chaque entrée dans le défi, jamais réutilisés après fermeture (même schéma que l'écran de test) :
    // CameraPreview.onReleased arrive après clearAnalyzer + unbind.
    val executor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember { PoseImageAnalyzer(vm.detector) { vm.onSnapshot(it) } }
    SideEffect {
        analyzer.mirror = true
        analyzer.detectFaces = faceMode
        analyzer.otherPersonFaceRatio = FrontConfig().otherPersonFaceRatio
    }

    // Compteur réel (succès) et compteur affiché : pendant la calibration, chaque pompe s'affiche tout de suite.
    val realCount = snapshot?.state?.count ?: 0
    val count = snapshot?.front?.displayCount ?: realCount
    LaunchedEffect(realCount) { if (vm.consumeSuccess(realCount)) onSuccess() }

    // Bip à chaque pompe comptée (calibration comprise), au moment où le compteur augmente ; aucun son de victoire.
    val beeper = remember { if (vm.beepEnabled) PushUpBeeper() else null }
    DisposableEffect(beeper) { onDispose { beeper?.release() } }
    var lastBeepCount by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(count) {
        val added = count - lastBeepCount
        lastBeepCount = count
        // Les pompes de calibration arrivent d'un coup : un bip par pompe, légèrement espacés.
        if (beeper != null && added > 0) repeat(added) { beeper.beep(); delay(PushUpBeeper.GAP_MS) }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CameraPreview(
            useFront = true, analyzer = analyzer, analysisExecutor = executor,
            onReleased = {
                analyzer.close() // drapeau fermé puis détecteurs
                runCatching { executor.shutdown() }
            },
            modifier = Modifier.fillMaxSize(),
        )
        SkeletonOverlay(snapshot, PushUpConfig().minInFrameLikelihood, Modifier.fillMaxSize())

        // Anneau de progression + compteur géant au centre : lisible de loin pendant l'effort.
        ChallengeRing(count, vm.required, faceMode, Modifier.align(Alignment.Center))

        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ModeSelector(viewMode, onModeChosen)
            Spacer(Modifier.weight(1f))
            val multi = faceMode && (snapshot?.personCount ?: 1) > 1
            // Calibration invisible : pendant ses 2 pompes, aucun message (le compteur s'incrémente comme une série normale).
            val calibrating = snapshot?.front?.stage == FrontStage.CALIBRATING
            (if (calibrating) null else snapshot?.state?.message ?: if (snapshot == null) "Placez-vous devant la caméra" else null)?.let {
                Text(
                    it, color = if (multi) PbColors.OnBadgeError else PbColors.TextPrimary, style = PbText.Subtitle.copy(fontSize = 20.sp, lineHeight = 26.sp),
                    fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                    modifier = Modifier.background(if (multi) PbColors.BadgeError else Color(0xCC131314), RoundedCornerShape(24.dp))
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }
    }
}

/** Anneau (départ en haut, sens horaire) sur un disque translucide, compteur géant « n » au centre et « sur N » dessous. */
@Composable
private fun ChallengeRing(count: Int, required: Int, faceMode: Boolean, modifier: Modifier = Modifier) {
    val target = if (required <= 0) 0f else (count.toFloat() / required).coerceIn(0f, 1f)
    val fraction by animateFloatAsState(target, tween(250), label = "challengeRing")
    val done = count >= required
    val size = if (faceMode) 280.dp else 240.dp
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 20.dp.toPx()
            val topLeft = Offset(stroke / 2, stroke / 2)
            val arc = Size(this.size.width - stroke, this.size.height - stroke)
            drawCircle(Color(0x66131314))
            drawArc(Color(0x55FFFFFF), 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
            if (fraction > 0f) {
                drawArc(
                    if (done) PbColors.UsageGreen else PbColors.RingProgress, -90f, 360f * fraction, false, topLeft, arc,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "$count", color = Color.White, fontSize = 128.sp, lineHeight = 128.sp, fontWeight = FontWeight.Bold,
                style = PbText.BigNumber.copy(shadow = Shadow(Color.Black, blurRadius = 16f), fontFeatureSettings = TNUM),
            )
            Text("sur $required", color = PbColors.TextSecondary, style = PbText.Subtitle.copy(fontSize = 20.sp, fontFeatureSettings = TNUM), fontWeight = FontWeight.Medium)
        }
    }
}

/** Sélecteur FACE / PROFIL en pilule, aux couleurs du thème, par-dessus la caméra. */
@Composable
private fun ModeSelector(mode: ViewMode, onChosen: (ViewMode) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xCC131314)).padding(4.dp)) {
        listOf(ViewMode.FRONT to "FACE", ViewMode.PROFILE to "PROFIL").forEach { (m, label) ->
            val active = mode == m
            Text(
                label, style = PbText.Label, fontWeight = FontWeight.Medium,
                color = if (active) PbColors.OnButtonFill else PbColors.TextSecondary,
                modifier = Modifier.clip(RoundedCornerShape(20.dp))
                    .background(if (active) PbColors.ButtonFill else Color.Transparent)
                    .clickable { onChosen(m) }.padding(horizontal = 22.dp, vertical = 10.dp),
            )
        }
    }
}

/** En mode FACE l'écran est verrouillé en portrait (comme l'écran de test). */
@Composable
private fun PortraitLockEffect(portraitOnly: Boolean) {
    val activity = LocalContext.current as? android.app.Activity
    DisposableEffect(portraitOnly) {
        activity?.requestedOrientation =
            if (portraitOnly) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
}
