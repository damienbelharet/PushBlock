package com.pushblock.app.service

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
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
import com.pushblock.app.usage.UsageTracker

/**
 * Plan B : surcouche plein écran TYPE_ACCESSIBILITY_OVERLAY (fournie par le service d'accessibilité, aucune
 * permission SYSTEM_ALERT_WINDOW) avec le même message que l'écran de blocage et un bouton qui ouvre le défi.
 * Vues classiques (pas de Compose : pas de LifecycleOwner dans un service).
 */
class BlockOverlay(
    private val context: Context,
    private val onStartChallenge: () -> Unit,
    private val onEmergency: () -> Unit,
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var view: View? = null
    private var content: LinearLayout? = null
    private var required = 0
    private var challengeLabel: String? = null
    private var appName: String? = null
    private val handler = Handler(Looper.getMainLooper())

    val isShown: Boolean get() = view != null

    fun show(required: Int, challengeLabel: String? = null, appName: String? = null) {
        if (view != null) return
        this.required = required
        this.challengeLabel = challengeLabel
        this.appName = appName
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#FF101018"))
            setPadding(dp(32), dp(32), dp(32), dp(32))
            isClickable = true // avale les touches : rien ne passe à l'appli dessous
        }
        content = root
        renderMain()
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

    private fun renderMain() {
        val root = content ?: return
        handler.removeCallbacksAndMessages(null)
        root.removeAllViews()
        root.addView(text("Temps écoulé", 34f, bold = true))
        appName?.let { root.addView(text(it, 22f).apply { setPadding(0, dp(8), 0, 0) }) }
        challengeLabel?.let { root.addView(text(it, 18f).apply { setPadding(0, dp(8), 0, 0) }) }
        root.addView(text("Fais $required pompes pour continuer.", 20f).apply { setPadding(0, dp(24), 0, dp(24)) })
        root.addView(Button(context).apply {
            text = "Commencer le défi"
            setOnClickListener { onStartChallenge() }
        })
        val left = UsageTracker.state.value.emergencyLeft
        root.addView(Button(context).apply {
            text = "Déblocage d'urgence ($left restants)"
            isEnabled = left > 0
            setOnClickListener { renderConfirm() }
        })
    }

    /** Confirmation du déblocage d'urgence : le bouton n'est actif qu'après 10 s. */
    private fun renderConfirm() {
        val root = content ?: return
        root.removeAllViews()
        root.addView(text("Déblocage d'urgence", 28f, bold = true))
        root.addView(text("Tu auras quelques minutes sans blocage, puis le blocage reviendra. Ton temps du jour n'est pas remis à zéro.", 18f)
            .apply { setPadding(0, dp(24), 0, dp(24)) })
        val confirm = Button(context).apply { isEnabled = false; setOnClickListener { onEmergency() } }
        root.addView(confirm)
        root.addView(Button(context).apply {
            text = "Annuler"
            setOnClickListener { renderMain() }
        })
        var remaining = CONFIRM_DELAY_S
        val tick = object : Runnable {
            override fun run() {
                if (remaining > 0) {
                    confirm.text = "Confirmer (${remaining}s)"
                    remaining--
                    handler.postDelayed(this, 1000)
                } else {
                    confirm.text = "Confirmer le déblocage"
                    confirm.isEnabled = true
                }
            }
        }
        tick.run()
    }

    fun hide() {
        handler.removeCallbacksAndMessages(null)
        content = null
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
        const val CONFIRM_DELAY_S = 10
    }
}
