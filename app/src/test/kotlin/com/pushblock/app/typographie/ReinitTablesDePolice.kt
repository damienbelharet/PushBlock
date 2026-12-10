package com.pushblock.app.typographie

import androidx.collection.SparseArrayCompat
import androidx.compose.ui.unit.fontscaling.FontScaleConverter
import androidx.compose.ui.unit.fontscaling.FontScaleConverterFactory
import org.robolectric.pluginapi.TestEnvironmentLifecyclePlugin

/**
 * Greffon Robolectric (déclaré dans `src/test/resources/META-INF/services`), appelé avant CHAQUE test de toute la suite : remet le cache des tables
 * d'échelle de police de Compose (`FontScaleConverterFactory.sLookupTables`, statique pour toute la JVM) à ses 5 tables d'origine (×1,15 / 1,3 / 1,5 /
 * 1,8 / 2,0). Sans lui, une échelle non prédéfinie (×1,85 de la barre du bas) était interpolée entre les tables laissées par les classes précédentes :
 * captures différentes seules et dans la suite (chantier « tests indépendants de l'ordre », `TablesDePoliceOrdreTest`). Les tables d'origine ne sont
 * jamais remplacées par Compose (une clé présente est relue, pas réécrite) : on garde seulement leurs clés, relevées au premier appel dans la JVM
 * (avant tout test), sans les écrire en dur.
 */
class ReinitTablesDePolice : TestEnvironmentLifecyclePlugin {
    override fun onSetupApplicationState() {
        val tables = FontScaleConverterFactory.sLookupTables
        val cles = clesDOrigine ?: (0 until tables.size()).map { tables.keyAt(it) }.toSet().also { clesDOrigine = it }
        val origine = SparseArrayCompat<FontScaleConverter>()
        for (i in 0 until tables.size()) {
            val key = tables.keyAt(i)
            if (key in cles) origine.put(key, tables.valueAt(i))
        }
        FontScaleConverterFactory.sLookupTables = origine
    }

    private companion object {
        /** Instantané des clés présentes avant tout test (échelle × 100) ; null tant que le greffon n'a pas été appelé. */
        var clesDOrigine: Set<Int>? = null
    }
}
