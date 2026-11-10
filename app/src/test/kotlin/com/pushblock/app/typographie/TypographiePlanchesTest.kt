package com.pushblock.app.typographie

import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Planches avant / après : une image par écran, deux rangées (AVANT en haut, APRÈS en bas) et quatre colonnes (×1,0 / ×1,3 / ×1,5 / ×2,0).
 * Lit « avant » dans `docs/ref/typographie/avant` et « après » dans `app/build/typographie/apres` (sinon dans docs/ref), écrit `app/build/typographie/planches/<écran>.png`.
 * Ne touche jamais à docs/ref. Test JVM simple (pas de Robolectric).
 */
class TypographiePlanchesTest {
    /** Références commitées (lecture seule) ; les captures « après » du run et les planches sont dans `app/build/typographie` (jamais dans docs/ref). */
    private val root = File("../docs/ref/typographie")
    private val build = File(TypographieCaptureTest.OUT)
    private val scales = listOf("1_0" to "×1,0", "1_3" to "×1,3", "1_5" to "×1,5", "2_0" to "×2,0")

    private fun dir(phase: String): File = File(build, phase).takeIf { it.listFiles()?.isNotEmpty() == true } ?: File(root, phase)

    @Test fun buildBoards() {
        val out = File(build, "planches").also { it.mkdirs() }
        val names = dir("apres").listFiles { f -> f.name.endsWith("_x1_0.png") }!!.map { it.name.removeSuffix("_x1_0.png") }.sorted()
        assertTrue("aucune capture après", names.isNotEmpty())
        for (name in names) {
            val tiles = listOf("avant", "apres").map { phase -> scales.map { (key, _) -> File(dir(phase), "${name}_x$key.png").let { if (it.exists()) ImageIO.read(it) else null } } }
            val tileW = 400
            val tileH = (tiles.flatten().filterNotNull().first().let { it.height * tileW / it.width })
            val pad = 12; val head = 34; val side = 70
            val board = BufferedImage(side + 4 * (tileW + pad) + pad, head + 2 * (tileH + pad + 22) + pad, BufferedImage.TYPE_INT_RGB)
            val g = board.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.color = Color(0x2A2A2C); g.fillRect(0, 0, board.width, board.height)
            g.color = Color.WHITE; g.font = Font("SansSerif", Font.BOLD, 20)
            g.drawString(name.replace('_', ' '), pad, 24)
            for ((row, phaseTiles) in tiles.withIndex()) {
                val y0 = head + row * (tileH + pad + 22)
                g.font = Font("SansSerif", Font.BOLD, 16); g.color = if (row == 0) Color(0xFFB4AB) else Color(0x7FE3A0)
                g.drawString(if (row == 0) "AVANT" else "APRÈS", 6, y0 + tileH / 2)
                for ((col, img) in phaseTiles.withIndex()) {
                    val x0 = side + pad + col * (tileW + pad)
                    g.color = Color.LIGHT_GRAY; g.font = Font("SansSerif", Font.PLAIN, 14)
                    g.drawString(scales[col].second, x0, y0 + 14)
                    if (img != null) g.drawImage(img.getScaledInstance(tileW, tileH, java.awt.Image.SCALE_SMOOTH), x0, y0 + 20, null)
                }
            }
            g.dispose()
            ImageIO.write(board, "png", File(out, "$name.png"))
        }
    }
}
