package com.pushblock.app.ui.screen

import android.Manifest
import android.app.Activity
import android.content.ContextWrapper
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.pushblock.app.pushup.FrontConfig
import com.pushblock.app.pushup.FrontSignal
import com.pushblock.app.pushup.ViewMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import android.content.Intent
import androidx.compose.material3.Switch
import com.pushblock.app.pushup.RepDetectionMode
import java.io.File
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pushblock.app.pushup.DetectorSnapshot
import com.pushblock.app.pushup.PoseImageAnalyzer
import com.pushblock.app.pushup.PushUpConfig
import com.pushblock.app.pushup.PushUpPhase
import com.pushblock.app.ui.components.CameraPreview
import com.pushblock.app.ui.components.SkeletonOverlay
import java.util.concurrent.Executors
import java.util.Locale

@Composable
fun DetectorTestScreen(onBack: () -> Unit, onHistory: () -> Unit, vm: DetectorTestViewModel = viewModel()) {
    val context = LocalContext.current
    var hasCamera by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCamera = it }

    if (!hasCamera) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("La caméra est nécessaire pour tester le détecteur.")
            Spacer(Modifier.padding(8.dp))
            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) { Text("Autoriser la caméra") }
            OutlinedButton(onClick = onBack) { Text("Retour") }
        }
        return
    }

    val config by vm.config.collectAsStateWithLifecycle()
    val frontConfig by vm.frontConfig.collectAsStateWithLifecycle()
    val viewMode by vm.viewMode.collectAsStateWithLifecycle()
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val useFront by vm.useFront.collectAsStateWithLifecycle()
    val isRecording by vm.isRecording.collectAsStateWithLifecycle()
    val lastRecording by vm.lastRecording.collectAsStateWithLifecycle()
    val pendingNote by vm.pendingNote.collectAsStateWithLifecycle()
    var showDebug by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val faceMode = viewMode == ViewMode.FRONT

    FullScreenEffect(portraitOnly = faceMode)

    // Objets recréés à chaque entrée dans l'écran (sortie de composition = remember perdu) ;
    // jamais réutilisés après fermeture. Fermés dans CameraPreview.onReleased (après unbind).
    val executor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember { PoseImageAnalyzer(vm.detector) { vm.onSnapshot(it) } }
    SideEffect {
        analyzer.mirror = useFront
        analyzer.detectFaces = faceMode
        analyzer.otherPersonFaceRatio = frontConfig.otherPersonFaceRatio
    }

    pendingNote?.let { file ->
        RealCountDialog(file.name) { vm.finishRecording(it) }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CameraPreview(
            useFront, analyzer, executor,
            onReleased = {
                analyzer.close() // drapeau fermé puis détecteurs
                runCatching { executor.shutdown() }
            },
            modifier = Modifier.fillMaxSize(),
        )
        SkeletonOverlay(snapshot, config.minInFrameLikelihood, Modifier.fillMaxSize())

        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp)) {
            TopBar(
                onBack = onBack,
                onHistory = onHistory,
                viewMode = viewMode,
                onViewMode = vm::setViewMode,
                onFlip = vm::toggleCamera,
                onReset = vm::resetCounter,
                debugVisible = showDebug,
                onDebug = { showDebug = !showDebug },
                onSettings = { showSettings = !showSettings },
                front = useFront,
                recording = isRecording,
                canShare = lastRecording != null && !isRecording,
                onRecord = {
                    if (isRecording) vm.stopRecording()
                    else vm.startRecording(File(context.filesDir, "sessions"))
                },
                onShare = { lastRecording?.let { shareFile(context, it) } },
            )
            CounterHeader(snapshot, faceMode)
            Spacer(Modifier.weight(1f))
            if (showDebug) {
                Surface(
                    color = Color(0xCC101018),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp),
                ) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                        if (faceMode) {
                            FrontMetrics(snapshot, frontConfig)
                            if (showSettings) {
                                Spacer(Modifier.padding(6.dp))
                                FrontSettings(frontConfig, onChange = vm::updateFrontConfig, onRecalibrate = vm::recalibrate)
                            }
                        } else {
                            Metrics(snapshot, config)
                            if (showSettings) {
                                Spacer(Modifier.padding(6.dp))
                                Settings(config, onChange = vm::updateConfig)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Plein écran (barres système masquées) ; en mode FACE l'écran est verrouillé en portrait. */
@Composable
private fun FullScreenEffect(portraitOnly: Boolean) {
    val view = LocalView.current
    DisposableEffect(portraitOnly) {
        var ctx = view.context
        while (ctx is ContextWrapper && ctx !is Activity) ctx = ctx.baseContext
        val activity = ctx as? Activity
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        activity?.requestedOrientation =
            if (portraitOnly) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
}

@Composable
private fun RealCountDialog(fileName: String, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { onDone("") },
        title = { Text("Nombre réel de pompes") },
        text = {
            Column {
                Text("Optionnel : ajouté au nom du fichier ($fileName).", fontSize = 12.sp)
                OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true,
                    label = { Text("Ex. 12") })
            }
        },
        confirmButton = { Button(onClick = { onDone(text) }) { Text("Enregistrer") } },
        dismissButton = { OutlinedButton(onClick = { onDone("") }) { Text("Passer") } },
    )
}

/** Barre sur deux lignes pour rester lisible en portrait. */
@Composable
private fun TopBar(
    onBack: () -> Unit, onHistory: () -> Unit, viewMode: ViewMode, onViewMode: (ViewMode) -> Unit,
    onFlip: () -> Unit, onReset: () -> Unit, debugVisible: Boolean, onDebug: () -> Unit,
    onSettings: () -> Unit, front: Boolean,
    recording: Boolean, canShare: Boolean, onRecord: () -> Unit, onShare: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = Color.White)
            }
            FilterChip(selected = viewMode == ViewMode.PROFILE, onClick = { onViewMode(ViewMode.PROFILE) },
                label = { Text("PROFIL") })
            Spacer(Modifier.padding(horizontal = 3.dp))
            FilterChip(selected = viewMode == ViewMode.FRONT, onClick = { onViewMode(ViewMode.FRONT) },
                label = { Text("FACE") })
            Spacer(Modifier.weight(1f))
            Button(
                onClick = onRecord,
                colors = ButtonDefaults.buttonColors(containerColor = if (recording) Color(0xFFD32F2F) else MaterialTheme.colorScheme.primary),
            ) {
                Icon(if (recording) Icons.Default.Stop else Icons.Default.FiberManualRecord, null)
                Spacer(Modifier.padding(horizontal = 2.dp))
                Text(if (recording) "Arrêter" else "Enregistrer", fontSize = 13.sp, maxLines = 1, softWrap = false)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(if (front) "Caméra avant" else "Caméra arrière", color = Color.White, fontSize = 12.sp)
            IconButton(onClick = onHistory) {
                Icon(Icons.AutoMirrored.Filled.List, "Historique", tint = Color.White)
            }
            if (canShare) {
                IconButton(onClick = onShare) { Icon(Icons.Default.Share, "Partager l'enregistrement", tint = Color.White) }
            }
            IconButton(onClick = onFlip) { Icon(Icons.Default.FlipCameraAndroid, "Changer de caméra", tint = Color.White) }
            IconButton(onClick = onReset) { Icon(Icons.Default.Refresh, "Remettre à zéro", tint = Color.White) }
            IconButton(onClick = onDebug) {
                Icon(Icons.Default.BugReport, if (debugVisible) "Masquer le debug" else "Afficher le debug",
                    tint = if (debugVisible) Color(0xFF40C4FF) else Color.White)
            }
            if (debugVisible) {
                IconButton(onClick = onSettings) { Icon(Icons.Default.Tune, "Réglages", tint = Color.White) }
            }
        }
    }
}

@Composable
private fun CounterHeader(snapshot: DetectorSnapshot?, faceMode: Boolean) {
    val state = snapshot?.state
    val phase = state?.phase ?: PushUpPhase.NOT_IN_POSITION
    val color = when (phase) {
        PushUpPhase.UP -> Color(0xFF00E676)
        PushUpPhase.DOWN -> Color(0xFF40C4FF)
        PushUpPhase.NOT_IN_POSITION -> Color(0xFFFFAB40)
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (faceMode && (snapshot?.personCount ?: 1) > 1) {
            Text(
                "Plusieurs personnes dans le cadre (${snapshot?.personCount}) : le comptage peut être faussé",
                color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().background(Color(0xDDD32F2F), RoundedCornerShape(8.dp)).padding(8.dp),
            )
        }
        // Compteur lisible à 2 m
        Text(
            "${state?.count ?: 0}", color = Color.White,
            fontSize = if (faceMode) 220.sp else 120.sp, lineHeight = if (faceMode) 230.sp else 126.sp,
            fontWeight = FontWeight.ExtraBold,
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 12f)),
        )
        Text(phase.name, color = color, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        state?.message?.let {
            Text(
                it, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp).background(Color(0xAA000000), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

private fun f1(v: Double?) = if (v == null) "—" else String.format(Locale.US, "%.1f", v)

@Composable
private fun Metrics(snapshot: DetectorSnapshot?, config: PushUpConfig) {
    val m = snapshot?.measurement
    val st = snapshot?.state
    val lines = listOf(
        "Phase            ${st?.phase?.name ?: "—"}   reps: ${st?.count ?: 0}",
        "Coude lissé      ${f1(st?.smoothedAngleDeg)}°   (brut ${f1(m?.elbowAngleDeg)}°)",
        "Côté retenu      ${m?.side?.name ?: "—"}   L=${f1(snapshot?.leftLikelihood?.toDouble())} R=${f1(snapshot?.rightLikelihood?.toDouble())}",
        "inFrameLikelihood ${f1(snapshot?.bestLikelihood?.toDouble()?.let { it })}  (seuil ${config.minInFrameLikelihood})",
        "Inclinaison corps ${f1(m?.bodyTiltDeg)}°  (max ${f1(config.maxBodyTiltDeg)}°)",
        "Alignement S-H-C  ${f1(m?.bodyAlignmentDeg)}°  (min ${f1(config.minBodyAlignmentDeg)}°)",
        "En position      ${m?.isInPushUpPosition?.let { if (it) "oui" else "NON" } ?: "—"}",
        "FPS analyse      ${f1(snapshot?.fps)}",
    )
    Text(
        lines.joinToString("\n"),
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )
}

@Composable
private fun Settings(config: PushUpConfig, onChange: (PushUpConfig) -> Unit) {
    Column {
        SettingSlider("Angle bas (downAngle)", config.downAngleDeg.toFloat(), 40f..120f, 79,
            "${config.downAngleDeg.toInt()}°") {
            onChange(config.copy(downAngleDeg = minOf(it.toDouble(), config.upAngleDeg - 5)))
        }
        SettingSlider("Angle haut (upAngle)", config.upAngleDeg.toFloat(), 130f..180f, 49,
            "${config.upAngleDeg.toInt()}°") {
            onChange(config.copy(upAngleDeg = maxOf(it.toDouble(), config.downAngleDeg + 5)))
        }
        SettingSlider("Lissage exponentiel alpha (1 = brut)", config.smoothingAlpha.toFloat(), 0.1f..1f, 17,
            String.format(Locale.US, "%.2f", config.smoothingAlpha)) {
            onChange(config.copy(smoothingAlpha = (Math.round(it * 20) / 20.0).coerceAtLeast(0.1)))
        }
        Text("Détection des reps", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RepDetectionMode.entries.forEach { mode ->
                val sel = config.detectionMode == mode
                (if (sel) Button(onClick = { onChange(config.copy(detectionMode = mode)) }) { Text(mode.name, fontSize = 11.sp) }
                else OutlinedButton(onClick = { onChange(config.copy(detectionMode = mode)) }) { Text(mode.name, fontSize = 11.sp) })
            }
        }
        SettingSlider("Amplitude relative X", config.repAmplitudeDeg.toFloat(), 20f..100f, 79,
            "${config.repAmplitudeDeg.toInt()}°") {
            onChange(config.copy(repAmplitudeDeg = it.toDouble()))
        }
        SettingSlider("Tolérance hors position", config.positionToleranceMs.toFloat(), 0f..1000f, 19,
            "${config.positionToleranceMs} ms") {
            onChange(config.copy(positionToleranceMs = Math.round(it / 50f) * 50L))
        }
        SettingSlider("Verrou du côté", config.sideLockMs.toFloat(), 0f..1500f, 29,
            "${config.sideLockMs} ms") {
            onChange(config.copy(sideLockMs = Math.round(it / 50f) * 50L))
        }
        SettingSlider("Inclinaison max du corps", config.maxBodyTiltDeg.toFloat(), 10f..60f, 49,
            "${config.maxBodyTiltDeg.toInt()}°") {
            onChange(config.copy(maxBodyTiltDeg = it.toDouble()))
        }
        SettingSlider("Alignement min (épaule-hanche-cheville)", config.minBodyAlignmentDeg.toFloat(),
            120f..180f, 59, "${config.minBodyAlignmentDeg.toInt()}°") {
            onChange(config.copy(minBodyAlignmentDeg = it.toDouble()))
        }
        SettingSlider("Seuil de confiance (inFrameLikelihood)", config.minInFrameLikelihood, 0.2f..0.95f, 14,
            String.format(Locale.US, "%.2f", config.minInFrameLikelihood)) {
            onChange(config.copy(minInFrameLikelihood = (Math.round(it * 20) / 20f)))
        }
        SettingSlider("Durée minimale d'une rep", config.minRepDurationMs.toFloat(), 100f..1000f, 17,
            "${config.minRepDurationMs} ms") {
            onChange(config.copy(minRepDurationMs = (Math.round(it / 50f) * 50L)))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { onChange(PushUpConfig()) }) { Text("Valeurs par défaut") }
        }
        SelectionContainer {
            Text(
                "down=${config.downAngleDeg.toInt()} up=${config.upAngleDeg.toInt()} " +
                    "alpha=${config.smoothingAlpha} mode=${config.detectionMode} amp=${config.repAmplitudeDeg.toInt()} " +
                    "tol=${config.positionToleranceMs} lock=${config.sideLockMs} tilt=${config.maxBodyTiltDeg.toInt()} " +
                    "align=${config.minBodyAlignmentDeg.toInt()} conf=${config.minInFrameLikelihood} " +
                    "minRep=${config.minRepDurationMs}",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = Color(0xFFB0BEC5),
            )
        }
    }
}

@Composable
private fun SettingSlider(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int,
    display: String, onChange: (Float) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(display, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        }
        Slider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range, steps = steps)
    }
}

private fun shareFile(context: android.content.Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Partager l'enregistrement"))
}

private fun f2(v: Double?) = if (v == null) "—" else String.format(Locale.US, "%.3f", v)

@Composable
private fun FrontMetrics(snapshot: DetectorSnapshot?, config: FrontConfig) {
    val sig = snapshot?.frontSignals
    val fr = snapshot?.front
    fun mark(s: FrontSignal) = if (config.signal == s) "◀ pilote" else ""
    val lines = listOf(
        "Étape ${fr?.stage?.name ?: "—"}  calib ${fr?.calibrationRepsDone ?: 0}/${config.calibrationReps}",
        "Phase ${fr?.phase?.name ?: "—"}   reps: ${fr?.count ?: 0}",
        "── signaux candidats (brut) ──",
        "a) poignets/épaules ${f2(sig?.wristRatio)} ${mark(FrontSignal.WRIST_RATIO)}",
        "b) nez/épaules      ${f2(sig?.noseRatio)} ${mark(FrontSignal.NOSE_RATIO)}",
        "c) coude 3D (z)     ${f1(sig?.elbow3dDeg)}° ${mark(FrontSignal.ELBOW_3D)}",
        "d) coude 2D         ${f1(sig?.elbow2dDeg)}° ${mark(FrontSignal.ELBOW_2D)}",
        "── signal piloté ──",
        "filtré ${f2(fr?.filtered)}  haut ${f2(fr?.topValue)}  bas ${f2(fr?.bottomValue)}",
        "position calibrée ${f2(fr?.position)}  (${config.detectionMode.name}: X ${Math.round(config.repAmplitudeFraction * 100)} %, " +
            "fixes haut ≥ ${config.upFraction}, bas ≤ ${config.downFraction})",
        "── garde-fou ──",
        "épaules ${f1(sig?.shoulderTiltDeg)}° ${sig?.shouldersOk?.let { if (it) "ok" else "NON" } ?: "—"}  " +
            "poignets ${sig?.wristsOk?.let { if (it) "ok" else "NON" } ?: "—"}  largeur ${f1(sig?.shoulderWidth)} px",
        "personnes ${snapshot?.personCount ?: "—"}   ${if (snapshot?.isPortrait == true) "portrait" else "paysage"} " +
            "rot ${snapshot?.rotationDegrees ?: "—"}°   FPS ${f1(snapshot?.fps)}",
    )
    Text(lines.joinToString("\n"), fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp)
}

@Composable
private fun FrontSettings(config: FrontConfig, onChange: (FrontConfig) -> Unit, onRecalibrate: () -> Unit) {
    Column {
        Text("Signal qui pilote le compteur", style = MaterialTheme.typography.bodySmall)
        FrontSignal.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { sgn ->
                    val sel = config.signal == sgn
                    if (sel) Button(onClick = { onChange(config.copy(signal = sgn)) }) { Text(sgn.label, fontSize = 11.sp) }
                    else OutlinedButton(onClick = { onChange(config.copy(signal = sgn)) }) { Text(sgn.label, fontSize = 11.sp) }
                }
            }
        }
        Text("Détection des reps", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RepDetectionMode.entries.forEach { mode ->
                val sel = config.detectionMode == mode
                (if (sel) Button(onClick = { onChange(config.copy(detectionMode = mode)) }) { Text(mode.name, fontSize = 11.sp) }
                else OutlinedButton(onClick = { onChange(config.copy(detectionMode = mode)) }) { Text(mode.name, fontSize = 11.sp) })
            }
        }
        SettingSlider("Amplitude relative X (% de la plage)", config.repAmplitudeFraction.toFloat(), 0.2f..0.8f, 11,
            "${Math.round(config.repAmplitudeFraction * 100)} %") {
            onChange(config.copy(repAmplitudeFraction = (Math.round(it * 20) / 20.0).coerceIn(0.2, 0.8)))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = config.adaptRange, onCheckedChange = { onChange(config.copy(adaptRange = it)) })
            Text("Plage adaptée au rythme (médiane des ${config.adaptReps} dernières reps)", fontSize = 12.sp)
        }
        SettingSlider("Seuil haut (fraction de la plage)", config.upFraction.toFloat(), 0.5f..0.95f, 8,
            String.format(Locale.US, "%.2f", config.upFraction)) {
            onChange(config.copy(upFraction = (Math.round(it * 20) / 20.0).coerceAtLeast(config.downFraction + 0.1)))
        }
        SettingSlider("Seuil bas (fraction de la plage)", config.downFraction.toFloat(), 0.05f..0.5f, 8,
            String.format(Locale.US, "%.2f", config.downFraction)) {
            onChange(config.copy(downFraction = (Math.round(it * 20) / 20.0).coerceAtMost(config.upFraction - 0.1)))
        }
        SettingSlider("Lissage exponentiel alpha", config.smoothingAlpha.toFloat(), 0.1f..1f, 17,
            String.format(Locale.US, "%.2f", config.smoothingAlpha)) {
            onChange(config.copy(smoothingAlpha = (Math.round(it * 20) / 20.0).coerceAtLeast(0.1)))
        }
        SettingSlider("Durée minimale d'une rep", config.minRepDurationMs.toFloat(), 100f..1000f, 17,
            "${config.minRepDurationMs} ms") {
            onChange(config.copy(minRepDurationMs = Math.round(it / 50f) * 50L))
        }
        SettingSlider("Tolérance hors position", config.positionToleranceMs.toFloat(), 0f..1000f, 19,
            "${config.positionToleranceMs} ms") {
            onChange(config.copy(positionToleranceMs = Math.round(it / 50f) * 50L))
        }
        SettingSlider("Déplacement latéral max (largeurs d'épaules)", config.maxLateralShiftWidths.toFloat(), 0.2f..3f, 27,
            String.format(Locale.US, "%.1f", config.maxLateralShiftWidths)) {
            onChange(config.copy(maxLateralShiftWidths = (Math.round(it * 10) / 10.0)))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onRecalibrate) { Text("Recalibrer") }
            OutlinedButton(onClick = { onChange(FrontConfig()) }) { Text("Valeurs par défaut") }
        }
    }
}
