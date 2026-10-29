package com.pushblock.app.ui.components

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

private class UseCaseHolder {
    var provider: ProcessCameraProvider? = null
    var preview: Preview? = null
    var analysis: ImageAnalysis? = null
}

private suspend fun Context.awaitCameraProvider(): ProcessCameraProvider = suspendCoroutine { cont ->
    val future = ProcessCameraProvider.getInstance(this)
    future.addListener({ cont.resume(future.get()) }, ContextCompat.getMainExecutor(this))
}

/**
 * Aperçu CameraX (FIT_CENTER, 4:3) + ImageAnalysis branchée sur [analyzer].
 * Rebind automatiquement quand [useFront] change ; suit la rotation de l'écran.
 */
@Composable
fun CameraPreview(
    useFront: Boolean,
    analyzer: ImageAnalysis.Analyzer,
    analysisExecutor: Executor,
    onReleased: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val holder = remember { UseCaseHolder() }
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
    }

    AndroidView(factory = { previewView }, modifier = modifier)

    LaunchedEffect(useFront, analyzer) {
        val provider = context.awaitCameraProvider()
        ensureActive() // écran déjà quitté : ne rien lier (l'exécuteur peut être arrêté)
        holder.provider = provider
        val selector = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
        val resolution = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()

        val preview = Preview.Builder()
            .setResolutionSelector(resolution)
            .setTargetRotation(rotation)
            .build()
            .also { it.surfaceProvider = previewView.surfaceProvider }
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(resolution)
            .setTargetRotation(rotation)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .also { it.setAnalyzer(analysisExecutor, analyzer) }
        holder.preview = preview
        holder.analysis = analysis

        try {
            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
            awaitCancellation()
        } finally {
            runCatching { analysis.clearAnalyzer() }
            runCatching { provider.unbind(preview, analysis) }
            holder.preview = null
            holder.analysis = null
        }
    }

    // Rotation 180° (paysage <-> paysage inversé) : pas de recréation d'activité, on met à jour à la main.
    DisposableEffect(Unit) {
        val dm = context.getSystemService(DisplayManager::class.java)
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayChanged(displayId: Int) {
                val rot = previewView.display?.rotation ?: return
                holder.preview?.targetRotation = rot
                holder.analysis?.targetRotation = rot
            }

            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
        }
        dm.registerDisplayListener(listener, null)
        onDispose { dm.unregisterDisplayListener(listener) }
    }
    // Sortie de l'écran : ordre sûr = clearAnalyzer, unbind, puis callback (drapeau fermé, détecteurs, exécuteur).
    DisposableEffect(Unit) {
        onDispose {
            runCatching { holder.analysis?.clearAnalyzer() }
            runCatching {
                val p = holder.preview
                val a = holder.analysis
                if (p != null && a != null) holder.provider?.unbind(p, a)
            }
            holder.preview = null
            holder.analysis = null
            onReleased()
        }
    }
}
