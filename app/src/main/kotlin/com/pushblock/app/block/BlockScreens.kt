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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.delay
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.pushup.FrontConfig
import com.pushblock.app.pushup.PoseImageAnalyzer
import com.pushblock.app.pushup.PushUpConfig
import com.pushblock.app.pushup.ViewMode
import com.pushblock.app.ui.components.CameraPreview
import com.pushblock.app.ui.components.SkeletonOverlay
import java.util.concurrent.Executors

/** Écran « Temps écoulé » : nombre de pompes requis et bouton pour démarrer le défi. */
@Composable
fun BlockScreen(appName: String?, required: Int, challengeLabel: String?, emergencyLeft: Int, onStart: () -> Unit, onEmergency: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    if (confirming) EmergencyDialog(onConfirm = { confirming = false; onEmergency() }, onDismiss = { confirming = false })
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Temps écoulé", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        appName?.let { Text(it, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp)) }
        challengeLabel?.let { Text(it, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
        Text(
            "Fais $required pompes pour continuer.",
            style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 24.dp),
        )
        Button(onClick = onStart) { Text("Commencer le défi", fontSize = 20.sp, modifier = Modifier.padding(8.dp)) }
        OutlinedButton(onClick = { confirming = true }, enabled = emergencyLeft > 0, modifier = Modifier.padding(top = 24.dp)) {
            Text("Déblocage d'urgence ($emergencyLeft restants)")
        }
    }
}

/** Confirmation du déblocage d'urgence : le bouton de confirmation n'est actif qu'après 10 s. */
@Composable
private fun EmergencyDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    var secondsLeft by remember { mutableIntStateOf(10) }
    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1000)
            secondsLeft--
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Déblocage d'urgence") },
        text = { Text("Tu auras quelques minutes sans blocage, puis le blocage reviendra. Ton temps du jour n'est pas remis à zéro.") },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = secondsLeft == 0) {
                Text(if (secondsLeft > 0) "Confirmer (${secondsLeft}s)" else "Confirmer")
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
            Text("La caméra est nécessaire pour compter les pompes.", textAlign = TextAlign.Center)
            Spacer(Modifier.padding(8.dp))
            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) { Text("Autoriser la caméra") }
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

    val count = snapshot?.state?.count ?: 0
    LaunchedEffect(count) { if (vm.consumeSuccess(count)) onSuccess() }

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

        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                FilterChip(selected = viewMode == ViewMode.PROFILE, onClick = { onModeChosen(ViewMode.PROFILE) }, label = { Text("PROFIL") })
                Spacer(Modifier.padding(horizontal = 4.dp))
                FilterChip(selected = viewMode == ViewMode.FRONT, onClick = { onModeChosen(ViewMode.FRONT) }, label = { Text("FACE") })
            }
            Text(
                "$count / ${vm.required}", color = Color.White,
                fontSize = if (faceMode) 120.sp else 90.sp, lineHeight = if (faceMode) 130.sp else 96.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 12f)),
            )
            val multi = faceMode && (snapshot?.personCount ?: 1) > 1
            (snapshot?.state?.message ?: if (snapshot == null) "Placez-vous devant la caméra" else null)?.let {
                Text(
                    it, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    modifier = Modifier.background(if (multi) Color(0xDDD32F2F) else Color(0xAA000000), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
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
