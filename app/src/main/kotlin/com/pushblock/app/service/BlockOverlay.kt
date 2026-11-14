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
import androidx.core.content.res.ResourcesCompat
import com.pushblock.app.R
import com.pushblock.app.block.BlockUiState
import com.pushblock.app.usage.UsageTracker

/** Demande d'aperçu de la surcouche (bouton du panneau développeur) ; le service d'accessibilité l'écoute et l'affiche 5 s. */
object OverlayPreview {
    val requests = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    fun request() { requests.tryEmit(Unit) }
}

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

    /** Aperçu (panneau développeur) : ne touche pas à `BlockUiState` (rien n'est bloqué) et se ferme à un appui n'importe où. */
    private var preview = false

    fun show(required: Int, challengeLabel: String? = null, appName: String? = null, preview: Boolean = false) {
        if (view != null) return
        this.preview = preview
        this.required = required
        this.challengeLabel = challengeLabel
        this.appName = appName
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#FF101018"))
            setPadding(dp(32), dp(32), dp(32), dp(32))
            isClickable = true // avale les touches : rien ne passe à l'appli dessous
            if (preview) setOnClickListener { hide() }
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
            if (!preview) BlockUiState.overlayVisible = true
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
        root.addView(text("Fais ${com.pushblock.app.text.pompesCount(required)} pour continuer.", 20f).apply { setPadding(0, dp(24), 0, dp(24)) })
        root.addView(button("Commencer le défi").apply {
            setOnClickListener { onStartChallenge() }
        })
        val left = UsageTracker.state.value.emergencyLeft
        root.addView(button("Joker ($left restants)").apply {
            isEnabled = left > 0
            setOnClickListener { renderConfirm() }
        })
    }

    /** Confirmation du joker : le bouton n'est actif qu'après 10 s. */
    private fun renderConfirm() {
        val root = content ?: return
        root.removeAllViews()
        root.addView(text("Joker", 28f, bold = true))
        root.addView(text("Tu auras quelques minutes sans blocage, puis le blocage reviendra. Ton temps du jour n'est pas remis à zéro.", 18f)
            .apply { setPadding(0, dp(24), 0, dp(24)) })
        val confirm = button().apply { isEnabled = false; fontFeatureSettings = "tnum"; setOnClickListener { onEmergency() } }
        root.addView(confirm)
        root.addView(button("Annuler").apply {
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
        if (!preview) BlockUiState.overlayVisible = false
        runCatching { windowManager.removeView(v) }
    }

    private fun text(s: String, sp: Float, bold: Boolean = false) = TextView(context).apply {
        text = s
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        gravity = Gravity.CENTER
        flex(if (bold) 700 else 400)
    }

    /** Google Sans Flex embarquée (même fichier que l'appli Compose) : graisse et ROND 100 par les axes de la vue. */
    private fun TextView.flex(wght: Int) {
        ResourcesCompat.getFont(context, R.font.google_sans_flex)?.let { typeface = it }
        fontVariationSettings = "'wght' ${wght + 40}, 'ROND' 100, 'opsz' 14, 'wdth' 100"
    }

    private fun button(label: String? = null) = Button(context).apply { label?.let { text = it }; flex(500) }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()

    private companion object {
        const val TAG = "PushBlockA11y"
        const val CONFIRM_DELAY_S = 10
    }
}
