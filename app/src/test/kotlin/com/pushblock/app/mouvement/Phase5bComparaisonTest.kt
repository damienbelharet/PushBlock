package com.pushblock.app.mouvement

import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Compare pixel à pixel les captures AVANT et APRÈS migration vers `PbMotion` ([Phase5bAvantApresTest]) : 0 pixel différent, dans chaque image.
 * Ne fait rien tant que les deux dossiers n'existent pas (lancer le test de capture avec « avant », puis avec « apres »).
 * Écrit `app/build/docs-ref/mouvement/phase5b/tableau_comparaison.txt` (un tableau Élément / Instant / Pixels différents).
 */
class Phase5bComparaisonTest {
    private val base = File("build/docs-ref/mouvement/phase5b")

    @Test fun avantEtApresSontIdentiquesAuPixel() {
        val avant = File(base, "avant"); val apres = File(base, "apres")
        assumeTrue("captures « avant » et « apres » absentes", avant.isDirectory && apres.isDirectory)
        val names = avant.list { _, n -> n.endsWith(".png") }!!.sorted()
        assertTrue("aucune capture « avant »", names.isNotEmpty())
        val rows = mutableListOf<String>()
        var total = 0
        val problems = mutableListOf<String>()
        for (n in names) {
            val b = File(apres, n)
            if (!b.exists()) { problems += "$n : absente de « apres »"; continue }
            val x = ImageIO.read(File(avant, n)); val y = ImageIO.read(b)
            if (x.width != y.width || x.height != y.height) { problems += "$n : taille ${x.width}×${x.height} contre ${y.width}×${y.height}"; continue }
            var diff = 0
            for (j in 0 until x.height) for (i in 0 until x.width) if (x.getRGB(i, j) != y.getRGB(i, j)) diff++
            total += diff
            rows += "%-48s %5d × %-5d %8d".format(n.removeSuffix(".png"), x.width, x.height, diff)
        }
        val extra = apres.list { _, n -> n.endsWith(".png") }!!.toSet() - names.toSet()
        if (extra.isNotEmpty()) problems += "présentes seulement dans « apres » : $extra"
        File(base, "tableau_comparaison.txt").writeText(
            "Élément_échelle_instant                          taille        pixels différents\n" + rows.joinToString("\n") +
                "\n\n${rows.size} images comparées, $total pixels différents au total.\n",
        )
        assertTrue("comparaison impossible :\n${problems.joinToString("\n")}", problems.isEmpty())
        assertEquals("pixels différents entre avant et après migration (voir tableau_comparaison.txt)", 0, total)
    }
}
