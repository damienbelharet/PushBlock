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
 * jamais remplacées par Compose (une clé présente est relue, pas réécrite) : on garde seulement leurs clés.
 */
class ReinitTablesDePolice : TestEnvironmentLifecyclePlugin {
    override fun onSetupApplicationState() {
        val tables = FontScaleConverterFactory.sLookupTables
        val origine = SparseArrayCompat<FontScaleConverter>()
        for (i in 0 until tables.size()) {
            val key = tables.keyAt(i)
            if (key in CLES_D_ORIGINE) origine.put(key, tables.valueAt(i))
        }
        FontScaleConverterFactory.sLookupTables = origine
    }

    companion object {
        /** Clés des tables prédéfinies de Compose 1.10 (échelle × 100). */
        val CLES_D_ORIGINE = setOf(115, 130, 150, 180, 200)
    }
}
