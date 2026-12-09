package com.pushblock.app.typographie

import android.app.Activity
import android.content.res.Configuration
import android.view.View

/**
 * Échelle de police des FENÊTRES À PART (boîtes de dialogue, `ModalBottomSheet`) dans les tests de capture (5b bis, relecture Antigravity du 09/12).
 *
 * Les tests de capture posent l'échelle par `LocalDensity` (état de composition) ; une fenêtre `Dialog` a sa propre vue Compose racine, qui reprend la densité
 * du SYSTÈME : sans ceci, une feuille était capturée à ×1,0 aux 4 échelles (PNG identiques octet pour octet). On change donc aussi la configuration de
 * l'activité et on la transmet aux seules fenêtres qui ne sont pas celle de l'activité (la vue principale garde son `LocalDensity` de test, inchangée).
 * La fenêtre de dialogue calcule alors sa densité comme sur le téléphone (`Density(context)` : échelle NON linéaire d'Android 14+ au-delà de ×1,0).
 */
object DialogFontScale {
    fun apply(activity: Activity, scale: Float) {
        val res = activity.resources
        val config = Configuration(res.configuration).apply { fontScale = scale }
        @Suppress("DEPRECATION")
        res.updateConfiguration(config, res.displayMetrics)
        val main = activity.window.decorView
        rootViews().filter { it !== main }.forEach { it.dispatchConfigurationChanged(config) }
    }

    /** Fenêtres ouvertes (vues racines du gestionnaire de fenêtres). */
    fun rootViews(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        val field = global.getDeclaredField("mViews").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        return ArrayList(field.get(instance) as List<View>)
    }
}
