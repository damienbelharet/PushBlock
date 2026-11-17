package com.pushblock.app.progress

import com.pushblock.app.home.HomeLogic
import com.pushblock.app.settings.AppLabels
import com.pushblock.app.stats.StatsData
import java.time.ZoneId

/** Clés des métriques de Progrès (sauvegardables) : écran total, une appli surveillée, pompes, série. */
object ProgressMetricKey {
    const val SCREEN = "screen"
    const val PUSHUPS = "pushups"
    const val STREAK = "streak"
    const val APP_PREFIX = "app:"
    fun app(pkg: String) = APP_PREFIX + pkg
}

/** Un écran détail de Progrès : métrique, étendue (J S M 3M A) et décalage de période (en jours pour J). */
data class ProgressRoute(val key: String, val span: Span, val offset: Int, /** Ce détail a déjà été joué (on l'a quitté pour un autre détail) : au retour, tout est posé. */ val played: Boolean = false)

/** Palette (teinte) d'une métrique : celle de sa tuile de l'Accueil. */
enum class MetricPalette { SCREEN, APP, PUSHUPS, STREAK }

/** Tout ce qu'il faut pour construire les sources : statistiques (réelles ou factices en debug), réglages et état courant. */
data class MetricInputs(
    val stats: StatsData, val today: Long, val screenLimitMs: Long, val dailyGoal: Int,
    val thresholdsMs: Map<String, Long>, val anyBlocked: Boolean, val storedRecord: Int,
    /** Fuseau des heures des stats (celui de l'horloge de confiance) : pompes par heure. */
    val zone: ZoneId,
) {
    val streak: Int get() = HomeLogic.streak(stats, today, thresholdsMs, anyBlocked)
    val record: Int get() = HomeLogic.streakRecord(storedRecord, HomeLogic.bestStreak(stats, today, thresholdsMs, anyBlocked), streak)
}

data class ResolvedMetric(val key: String, val title: String, val source: DaySource, val palette: MetricPalette)

object ProgressMetrics {
    fun resolve(key: String, i: MetricInputs): ResolvedMetric = when {
        key == ProgressMetricKey.PUSHUPS -> ResolvedMetric(key, "Pompes", PushUpsSource(i.stats, i.today, i.dailyGoal, i.zone), MetricPalette.PUSHUPS)
        key == ProgressMetricKey.STREAK ->
            ResolvedMetric(key, "Série", StreakSource(i.stats, i.today, i.thresholdsMs, i.anyBlocked, i.streak, i.record), MetricPalette.STREAK)
        key.startsWith(ProgressMetricKey.APP_PREFIX) -> {
            val pkg = key.removePrefix(ProgressMetricKey.APP_PREFIX)
            val label = AppLabels.of(pkg)
            ResolvedMetric(key, label, AppSource(i.stats, pkg, label, i.today, i.thresholdsMs[pkg] ?: 0L), MetricPalette.APP)
        }
        else -> ResolvedMetric(ProgressMetricKey.SCREEN, "Temps d'écran total", ScreenTotalSource(i.stats, i.today, i.screenLimitMs), MetricPalette.SCREEN)
    }

    /** Cartes du hub, dans l'ordre : Temps d'écran (écran total puis une carte par appli surveillée), Activité (pompes, série). */
    fun screenKeys(i: MetricInputs): List<String> = listOf(ProgressMetricKey.SCREEN) + i.thresholdsMs.keys.map { ProgressMetricKey.app(it) }
    val activityKeys = listOf(ProgressMetricKey.PUSHUPS, ProgressMetricKey.STREAK)
}
