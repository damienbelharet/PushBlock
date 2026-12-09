package com.pushblock.app.usage

import com.pushblock.app.settings.TimerSettings
import com.pushblock.app.time.ClockState
import com.pushblock.app.time.FakeClockSource
import com.pushblock.app.time.Moment
import java.time.ZoneId

/**
 * Minuteur des tests (PLAN_horloge_serie.md §15.1) : garde une ancre (le même [ClockDriver] que `UsageTracker`), avance l'horloge
 * de confiance depuis (heure murale [now], elapsed) et appelle le minuteur avec le [Moment] obtenu. Les tests gardent leur forme
 * (`h.onTick(at(30, 5, 0))`) ; seule la construction change.
 *
 * @param elapsedNow elapsedRealtime ; null = elapsed égal à l'heure murale (horloge cohérente, aucun saut possible).
 * @param publish vrai : chaque avancement est publié dans [ClockState] (jour de `ClockState.today`).
 */
class TimerHarness(
    zone: ZoneId = ZoneId.systemDefault(),
    isIgnoredPackage: (String) -> Boolean = { false },
    isForegroundCandidate: (String) -> Boolean = { true },
    activeWindowPackage: () -> String? = { null },
    onBlockRequired: (String) -> Unit = {},
    private val elapsedNow: (() -> Long)? = null,
    onLog: (String) -> Unit = {},
    onUsage: (Long, String, Long) -> Unit = { _, _, _ -> },
    onRealMidnight: () -> TimerSettings? = { null },
    val clock: FakeClockSource = FakeClockSource(zone = zone),
    private val jokerMaxMs: Long = 5 * 60_000L,
    private val publish: Boolean = false,
    /** Supplément et crédit en attente d'un jour, comme les stats les rendent au minuteur (§17.3). */
    freeStateOf: (Long) -> FreeState? = { null },
) {
    val timer = UsageTimer(isIgnoredPackage, isForegroundCandidate, activeWindowPackage, onBlockRequired, onUsage, onRealMidnight, freeStateOf)
    internal val driver = ClockDriver(onLog)

    /** Dernier avancement. */
    var last: Moment? = null
        private set

    private fun read(now: Long) = clock.apply {
        wallMs = now
        elapsedMs = elapsedNow?.invoke() ?: now
    }.read()

    /** Un avancement de l'horloge de confiance à l'heure murale [now]. */
    fun moment(now: Long): Moment {
        val r = read(now)
        val m = driver.advance(r)
        if (publish) ClockState.publish(driver.last!!, m, r)
        last = m
        return m
    }

    /** elapsedRealtime courant (base de la grâce et de [UsageState.blockTarget]). */
    val currentElapsed: Long get() = clock.elapsedMs

    fun onForegroundChanged(packageName: String?, now: Long) = timer.onForegroundChanged(packageName, moment(now))
    fun onServiceStopped(now: Long) = timer.onServiceStopped(moment(now))
    fun onScreenChanged(on: Boolean, now: Long) = timer.onScreenChanged(on, moment(now))
    fun onKeyguardChanged(locked: Boolean, now: Long) = timer.onKeyguardChanged(locked, moment(now))
    fun onSystemState(interactive: Boolean, locked: Boolean, now: Long) = timer.onSystemState(interactive, locked, moment(now))
    fun onTick(now: Long) = timer.onTick(moment(now))
    fun resetAfterChallenge(pkg: String, now: Long) = timer.resetAfterChallenge(pkg, moment(now))
    fun resetAll(now: Long) = timer.resetAll(moment(now))
    fun completeChallenge(pkg: String, now: Long) = timer.completeChallenge(pkg, moment(now))
    fun earnFreeCredit(requestedMs: Long, now: Long) = timer.earnFreeCredit(requestedMs, moment(now))
    fun applyFreeCredit(pkg: String, ms: Long, now: Long) = timer.applyFreeCredit(pkg, ms, moment(now))
    fun resetFreeCredit(now: Long) = timer.resetFreeCredit(moment(now))
    fun useEmergency(pkg: String, now: Long, graceMs: Long) = timer.useEmergency(pkg, moment(now), graceMs)
    fun reloadEmergencies(now: Long) = timer.reloadEmergencies(moment(now))
    fun setEmergencyPerDay(n: Int, now: Long) = timer.setEmergencyPerDay(n, moment(now))
    fun forceBlock(pkg: String, now: Long) = timer.forceBlock(pkg, moment(now))
    fun setThreshold(pkg: String, ms: Long, now: Long) = timer.setThreshold(pkg, ms, moment(now))
    fun refresh(now: Long) = timer.refresh(moment(now))
    fun applySettings(s: TimerSettings, now: Long) = timer.applySettings(s, moment(now))

    /** Fin de grâce en elapsedRealtime. */
    fun setGraceUntil(pkg: String, untilElapsed: Long, now: Long) = timer.setGraceUntilElapsed(pkg, untilElapsed, moment(now))
    fun simulateMidnight(now: Long) = timer.simulateMidnight(moment(now))

    /** Chargement comme `UsageTracker.ensureLoaded` : ancre sauvegardée, ou migration, puis grâce reportée. */
    fun restore(snapshot: UsageSnapshot, now: Long) {
        val r = read(now)
        val (m, s) = driver.start(snapshot, r, jokerMaxMs)
        if (publish) ClockState.publish(driver.last!!, m, r)
        last = m
        timer.restore(s!!, m)
    }

    /** Minuteur + ancre, comme l'écriture de `UsageStore.save`. */
    fun snapshot(): UsageSnapshot = timer.snapshot().copy(anchor = driver.anchor?.encode())
    fun state(serviceConnected: Boolean = false) = timer.state(serviceConnected)
}

/** Temps d'écran des tests : même horloge de confiance que [TimerHarness]. */
class ScreenTimeHarness(
    zone: ZoneId = ZoneId.systemDefault(),
    isExcluded: (String) -> Boolean = { false },
    private val elapsedNow: (() -> Long)? = null,
    onLog: (String) -> Unit = {},
    onUsage: (Long, String, Long) -> Unit = { _, _, _ -> },
    val clock: FakeClockSource = FakeClockSource(zone = zone),
) {
    val tracker = ScreenTimeTracker(isExcluded, onUsage)
    private val driver = ClockDriver(onLog)
    val counting: Boolean get() = tracker.counting

    fun sync(foreground: String?, screenOn: Boolean, locked: Boolean, now: Long) {
        clock.wallMs = now
        clock.elapsedMs = elapsedNow?.invoke() ?: now
        tracker.sync(foreground, screenOn, locked, driver.advance(clock.read()))
    }
}
