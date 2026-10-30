package com.pushblock.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** D'où vient l'icône affichée dans la jauge : dans l'ordre, icône à thème, silhouette du premier plan, sablier (avec la raison du repli). */
enum class IconBranch(val label: String) {
    MONOCHROME("icône à thème (monochrome)"),
    SILHOUETTE("silhouette du premier plan"),
    HOURGLASS_NOT_ADAPTIVE("sablier : icône non adaptative"),
    HOURGLASS_TOO_BIG("sablier : masque > 55 % de la zone de sécurité"),
    HOURGLASS_EMPTY("sablier : premier plan vide"),
    HOURGLASS_MISSING("sablier : icône introuvable"),
}

/** [bitmap] : canal alpha seul, recadré sur son contenu ; [coverage] : part de la zone de sécurité couverte par le premier plan (null si non calculée). */
data class AppIconResult(val branch: IconBranch, val bitmap: ImageBitmap?, val coverage: Float? = null)

object AppIcons {
    /** Couche d'une icône adaptative : 108 dp, dont une zone de sécurité de 66 dp de diamètre ; rendue à 2 px/dp. */
    private const val LAYER_PX = 216
    private const val SAFE_DIAMETER_PX = 132
    /** Au-delà de cette part de la zone de sécurité, le premier plan est un blob presque plein (pas une silhouette lisible) : sablier. */
    const val MAX_SAFE_COVERAGE = 0.55f

    private val cache = HashMap<String, AppIconResult>()

    fun resolve(context: Context, pkg: String): AppIconResult = synchronized(cache) {
        cache.getOrPut(pkg) { compute(context, pkg) }
    }

    private fun compute(context: Context, pkg: String): AppIconResult {
        val icon = runCatching { context.packageManager.getApplicationIcon(pkg) }.getOrNull()
            ?: return AppIconResult(IconBranch.HOURGLASS_MISSING, null)
        if (icon !is AdaptiveIconDrawable) return AppIconResult(IconBranch.HOURGLASS_NOT_ADAPTIVE, null)
        // 1. Icône à thème officielle (Android 13+).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            icon.monochrome?.let { mono ->
                val bmp = render(mono)
                cropToContent(bmp)?.let { return AppIconResult(IconBranch.MONOCHROME, it.asImageBitmap()) }
            }
        }
        // 2. Silhouette du premier plan : canal alpha seul, si ce n'est pas un aplat.
        val fg = icon.foreground ?: return AppIconResult(IconBranch.HOURGLASS_EMPTY, null)
        val bmp = render(fg)
        val coverage = safeCoverage(bmp)
        if (coverage > MAX_SAFE_COVERAGE) return AppIconResult(IconBranch.HOURGLASS_TOO_BIG, null, coverage)
        val cropped = cropToContent(bmp) ?: return AppIconResult(IconBranch.HOURGLASS_EMPTY, null, coverage)
        return AppIconResult(IconBranch.SILHOUETTE, cropped.asImageBitmap(), coverage)
    }

    private fun render(d: Drawable): Bitmap {
        val bmp = Bitmap.createBitmap(LAYER_PX, LAYER_PX, Bitmap.Config.ARGB_8888)
        d.mutate().apply { setBounds(0, 0, LAYER_PX, LAYER_PX) }.draw(Canvas(bmp))
        return bmp
    }

    /** Part des pixels (alpha ≥ 50 %) du disque de sécurité (66 dp) couverts par la couche. */
    private fun safeCoverage(bmp: Bitmap): Float {
        val c = LAYER_PX / 2f; val r = SAFE_DIAMETER_PX / 2f
        var inside = 0; var covered = 0
        val px = IntArray(LAYER_PX * LAYER_PX)
        bmp.getPixels(px, 0, LAYER_PX, 0, 0, LAYER_PX, LAYER_PX)
        for (y in 0 until LAYER_PX) for (x in 0 until LAYER_PX) {
            val dx = x + 0.5f - c; val dy = y + 0.5f - c
            if (dx * dx + dy * dy > r * r) continue
            inside++
            if ((px[y * LAYER_PX + x] ushr 24) >= 128) covered++
        }
        return if (inside == 0) 0f else covered.toFloat() / inside
    }

    /** Recadre sur la boîte englobante des pixels visibles (alpha ≥ 12 %) ; null s'il n'y en a pas. */
    private fun cropToContent(bmp: Bitmap): Bitmap? {
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        var x0 = bmp.width; var y0 = bmp.height; var x1 = -1; var y1 = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            if ((px[y * bmp.width + x] ushr 24) >= 30) { if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y }
        }
        if (x1 < x0 || y1 < y0) return null
        return Bitmap.createBitmap(bmp, x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }
}

/**
 * Icône d'une appli teintée en [tint] (canal alpha seul) : icône à thème, sinon silhouette du premier plan, sinon le sablier de la tuile
 * « Appli bloquée ». Le motif est mis à l'échelle pour tenir dans 20 dp de haut au plus, comme la flamme d'energy_j (16 × 20 dp).
 */
@Composable
fun AppIcon(pkg: String, tint: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val r = remember(pkg) { AppIcons.resolve(context, pkg) }
    val bmp = r.bitmap
    if (bmp != null) {
        // Cadre de 26 × 20 dp : un logo large et fin (Amazon, BeReal.) peut occuper 26 dp de large au lieu de rester minuscule à 20 dp de haut.
        val k = minOf(26f / bmp.width, 20f / bmp.height)
        Image(bmp, null, modifier.size((bmp.width * k).dp, (bmp.height * k).dp), colorFilter = ColorFilter.tint(tint, BlendMode.SrcIn))
    } else {
        Icon(Icons.Filled.HourglassTop, null, modifier.size(24.dp), tint = tint) // glyphe de 20 dp de haut (20 / 24 du cadre)
    }
}
