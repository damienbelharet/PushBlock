package com.pushblock.app.typographie

import androidx.compose.ui.unit.fontscaling.FontScaleConverterFactory
import org.junit.Assert.assertEquals
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Chantier « tests indépendants de l'ordre » (nuit du 09 au 10/12) : Compose garde dans un cache statique de la JVM les tables interpolées des échelles
 * de police non prédéfinies (×1,85 de la barre du bas…), et interpole une NOUVELLE échelle entre les voisines déjà en cache. Une capture à ×1,85
 * dépendait donc des échelles demandées par les classes précédentes (libellés de la barre du bas plus larges dans la suite que seuls).
 * `ReinitTablesDePolice` remet le cache aux 5 tables d'origine avant chaque test : (b) voit le cache d'origine même après (a).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class TablesDePoliceOrdreTest {
    private fun keys(): List<Int> { val t = FontScaleConverterFactory.sLookupTables; return (0 until t.size()).map { t.keyAt(it) } }

    @Test fun a_une_echelle_interpolee_entre_dans_le_cache() {
        FontScaleConverterFactory.forScale(1.92f)
        assertEquals(true, 192 in keys())
        // Comme `TabLabelCapMeasureTest` : échelles de 1,0 à 2,0 par pas de 0,05 (flottants cumulés : 1,8499994…, clé 184).
        var s = 1.0f
        while (s <= 2.001f) { FontScaleConverterFactory.forScale(s); s += 0.05f }
    }

    @Test fun b_le_test_suivant_part_du_cache_d_origine() {
        assertEquals(listOf(115, 130, 150, 180, 200), keys())
    }

    /** ×1,85 interpolé entre les tables d'origine ×1,8 et ×2,0 (ce que fait un processus neuf, donc le téléphone) : 12 sp → valeur fixe. */
    @Test fun c_valeur_de_reference_a_1_85() {
        val v = FontScaleConverterFactory.forScale(1.85f)!!.convertSpToDp(12f)
        val lo = FontScaleConverterFactory.forScale(1.8f)!!.convertSpToDp(12f)
        val hi = FontScaleConverterFactory.forScale(2.0f)!!.convertSpToDp(12f)
        assertEquals(lo + (hi - lo) * 0.25f, v, 0.001f)
    }

    /**
     * Constat de la nuit du 09/12 : `Density(densité, échelle)`, posé par `LocalDensity` dans les tests de capture, n'est PAS linéaire (Compose 1.10 passe
     * par la même fabrique que `Density(context)`) : les captures des écrans principaux étaient donc déjà à l'échelle non linéaire du téléphone.
     */
    @Test fun d_density_des_tests_est_non_lineaire() {
        val d = androidx.compose.ui.unit.Density(3f, 2.0f)
        val dp = with(d) { 20f.let { androidx.compose.ui.unit.TextUnit(it, androidx.compose.ui.unit.TextUnitType.Sp).toDp().value } }
        assertEquals(FontScaleConverterFactory.forScale(2.0f)!!.convertSpToDp(20f), dp, 0.001f)
        assertEquals(true, dp < 40f)
    }
}
