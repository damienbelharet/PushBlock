package com.pushblock.app.progress

import com.pushblock.app.BuildConfig
import com.pushblock.app.home.HomeLogic
import com.pushblock.app.stats.ChallengeEntry
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.StatsData
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow

/** Limites et objectif en vigueur (réels) : les jours factices sont clos avec ces valeurs, comme les vrais jours le sont à leur clôture. */
data class FakeLimits(val screenLimitMs: Long, val appLimitsMs: Map<String, Long>, val dailyGoal: Int)

/**
 * Données factices des écrans Progrès, pour voir S / M / 3M / A avec un historique complet. Debug uniquement : l'interrupteur n'a
 * d'effet que si `BuildConfig.DEBUG`, la source est générée en mémoire et ne touche JAMAIS les vraies stats ni la série.
 * Les jours passent par le **même code que les vrais** : les statistiques brutes (temps, défis) sont fabriquées, puis clôturées par
 * [StatsData.freezeBefore] avec [HomeLogic.dayValid] (jour validé de la série), exactement comme [com.pushblock.app.stats.StatsRepository.freezeBefore].
 */
object ProgressDebug {
    val enabled = MutableStateFlow(false)

    /** Les statistiques que montrent les écrans Progrès : factices si l'interrupteur debug est activé, réelles sinon. */
    fun effective(real: StatsData, today: Long, on: Boolean, limits: FakeLimits): StatsData =
        if (BuildConfig.DEBUG && on) fake(today, limits) else real

    private const val H = 3_600_000L
    private const val INSTAGRAM = "com.instagram.android"
    private const val LITE = "com.instagram.lite"

    /** 420 jours déterministes (graine fixe) : 1-5 h d'écran par jour, Instagram ≈ le tiers, pompes autour de 150, quelques défis de blocage. */
    fun fake(today: Long, limits: FakeLimits, zone: ZoneId = ZoneId.systemDefault(), nowMs: Long = System.currentTimeMillis()): StatsData {
        val days = HashMap<Long, DayStats>()
        val nowHour = Instant.ofEpochMilli(nowMs).atZone(zone).hour
        for (d in today - 420..today) {
            val rnd = Random(d * -7046029254386353131L) // graine dispersée : des jours consécutifs ne doivent pas donner des tirages corrélés
            val lastHour = if (d == today) nowHour else 23
            val weights = (0..lastHour).map { hr -> if (hr < 7) 0.1 else 0.4 + rnd.nextDouble() * (if (hr in 12..22) 1.6 else 0.8) }
            val target = (1.2 * H + rnd.nextDouble() * 3.8 * H) * (if (d == today) lastHour / 23.0 else 1.0)
            val sum = weights.sum()
            val hours = weights.mapIndexed { hr, w -> hr to (target * w / sum).toLong() }.filter { it.second > 0 }.toMap()
            val igHours = hours.mapValues { it.value / 3 }
            val liteHour = rnd.nextInt(8, 22).coerceAtMost(lastHour)
            val liteMs = if (rnd.nextInt(3) == 0) rnd.nextLong(60_000L, 10 * 60_000L) else 0L
            val perApp = mapOf(INSTAGRAM to igHours.values.sum()) + (if (liteMs > 0) mapOf(LITE to liteMs) else emptyMap())
            val appHours = mapOf(INSTAGRAM to igHours) + (if (liteMs > 0) mapOf(LITE to mapOf(liteHour to liteMs)) else emptyMap())
            // Pompes : défis libres (2 par jour de 60 à 190 pompes en tout) ; ~1 jour sur 6, un défi de blocage (jour non validé).
            val reps = if (d == today) 0 else 60 + rnd.nextInt(130)
            fun at(h: Int, m: Int) = LocalDate.ofEpochDay(d).atTime(h, m).atZone(zone).toInstant().toEpochMilli()
            val free = if (reps == 0) emptyList() else listOf(ChallengeEntry(at(8 + rnd.nextInt(4), rnd.nextInt(60)), reps / 2), ChallengeEntry(at(18 + rnd.nextInt(4), rnd.nextInt(60)), reps - reps / 2))
            val blocking = d != today && rnd.nextInt(6) == 0
            val log = if (blocking) free + ChallengeEntry(at(14, 5), 10) else free
            days[d] = DayStats(
                usageMs = perApp.values.sum(), challenges = if (blocking) 1 else 0, pushUps = reps + if (blocking) 10 else 0,
                perApp = perApp, screenPerApp = mapOf(INSTAGRAM to hours.values.sum()), screenHours = hours, appHours = appHours,
                freeChallenges = free.size, freePushUps = reps, challengeLog = log.sortedBy { it.atMs },
            )
        }
        // Clôture : même code que les vrais jours (limites actuelles figées, jour validé de la série).
        return StatsData(days).freezeBefore(today, limits.screenLimitMs, limits.appLimitsMs, limits.dailyGoal, validate = HomeLogic::dayValid)
    }
}
