package com.pushblock.app.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.pushblock.app.block.BlockUiState

/**
 * Plan B : surcouche plein écran TYPE_ACCESSIBILITY_OVERLAY (fournie par le service d'accessibilité, aucune
 * permission SYSTEM_ALERT_WINDOW) avec le même message que l'écran de blocage et un bouton qui ouvre le défi.
 * Vues classiques (pas de Compose : pas de LifecycleOwner dans un service).
 */
class BlockOverlay(private val context: Context, private val onStartChallenge: () -> Unit) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var view: View? = null

    val isShown: Boolean get() = view != null

    fun show(required: Int) {
        if (view != null) return
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#FF101018"))
            setPadding(dp(32), dp(32), dp(32), dp(32))
            isClickable = true // avale les touches : rien ne passe à l'appli dessous
        }
        root.addView(text("Temps écoulé", 34f, bold = true))
        root.addView(text("Fais $required pompes pour continuer.", 20f).apply { setPadding(0, dp(24), 0, dp(24)) })
        root.addView(Button(context).apply {
            text = "Commencer le défi"
            setOnClickListener { onStartChallenge() }
        })
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        )
        try {
            windowManager.addView(root, params)
            view = root
            BlockUiState.overlayVisible = true
        } catch (e: Exception) {
            Log.e(TAG, "Surcouche impossible à afficher", e)
        }
    }

    fun hide() {
        val v = view ?: return
        view = null
        BlockUiState.overlayVisible = false
        runCatching { windowManager.removeView(v) }
    }

    private fun text(s: String, sp: Float, bold: Boolean = false) = TextView(context).apply {
        text = s
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        gravity = Gravity.CENTER
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()

    private companion object {
        const val TAG = "PushBlockA11y"
    }
}
