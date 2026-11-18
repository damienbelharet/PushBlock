package com.pushblock.app.stats

import com.pushblock.app.time.DayCause
import com.pushblock.app.time.DayChange
import com.pushblock.app.usage.DayLimits

/** Plage de jours enjambés (inclusive), notée telle quelle (§14) : la phase 4 en tire l'état « sauté ». */
data class CrossedRange(val first: Long, val last: Long, val skipped: Boolean)

/**
 * Ce que les stats savent de l'horloge de confiance (PLAN_horloge_serie.md §15.4), écrit dans le MÊME `edit` que les lignes :
 * - [provisionalDays] : jours écrits pendant le jour provisoire d'une installation neuve (seuls jours décalés par une `CORRECTION`) ;
 * - [provisionalLimits] : limites de début de journée de chaque jour provisoire (`day_limits` n'est pas touché pendant ce temps) ;
 * - [correctionDone] : clé d'idempotence de la correction, « <from>><to> » ;
 * - [crossed] : plages de jours enjambés (écrites seulement en phase 3, Q29) ;
 * - [confirmedFrom] : premier jour confirmé (jour de confiance du premier moment non provisoire), posé une seule fois et seulement
 *   s'il y a eu un jour provisoire (PLAN_horloge_serie.md §16.2) ;
 * - [gapsKnownFrom] : premier jour où « pas de ligne » veut dire « pas surveillé » (Q42) = lendemain du premier avancement non
 *   provisoire du code de la phase 4 ; posé une seule fois, jamais reposé ni avancé.
 */
data class StatsMeta(
    val provisionalDays: Set<Long> = emptySet(),
    val provisionalLimits: Map<Long, Map<String, Long>> = emptyMap(),
    val correctionDone: String? = null,
    val crossed: List<CrossedRange> = emptyList(),
    val confirmedFrom: Long? = null,
    val gapsKnownFrom: Long? = null,
) {
    fun mergedWith(o: StatsMeta) = StatsMeta(
        provisionalDays + o.provisionalDays,
        o.provisionalLimits + provisionalLimits, // ce côté-ci d'abord
        correctionDone ?: o.correctionDone,
        (crossed + o.crossed).distinct(),
        confirmedFrom ?: o.confirmedFrom,
        gapsKnownFrom ?: o.gapsKnownFrom,
    )

    /** Calendrier du verdict d'un jour (§16.3), attaché aux stats publiées. */
    fun calendar() = DayCalendar(crossed, confirmedFrom, gapsKnownFrom)

    fun encodeProvisionalDays(): String = provisionalDays.sorted().joinToString(",")
    fun encodeProvisionalLimits(): String =
        provisionalLimits.entries.sortedBy { it.key }.joinToString(";") { (d, l) -> "$d:${DayLimits.encode(l)}" }
    fun encodeCrossed(): String = crossed.joinToString(",") { "${it.first}-${it.last}:${if (it.skipped) "sauté" else "non"}" }

    companion object {
        /** Textes illisibles ignorés (morceau par morceau). */
        fun decode(
            days: String?, limits: String?, correction: String?, crossed: String?, confirmedFrom: String? = null, gapsKnownFrom: String? = null,
        ) = StatsMeta(
            days.orEmpty().split(',').mapNotNull { it.toLongOrNull() }.toSet(),
            limits.orEmpty().split(';').mapNotNull { e ->
                val i = e.indexOf(':')
                val d = e.substring(0, maxOf(i, 0)).toLongOrNull()
                if (i <= 0 || d == null) null else d to DayLimits.decode(e.substring(i + 1))
            }.toMap(),
            correction?.takeIf { it.isNotEmpty() },
            crossed.orEmpty().split(',').mapNotNull { e ->
                // « de-à:sauté|non » ; les jours peuvent être négatifs (1970 et avant) : le « - » séparateur est le premier après un chiffre.
                val c = e.lastIndexOf(':')
                if (c <= 0) return@mapNotNull null
                val range = e.substring(0, c)
                val dash = (1 until range.length).firstOrNull { range[it] == '-' && range[it - 1].isDigit() } ?: return@mapNotNull null
                val a = range.substring(0, dash).toLongOrNull()
                val b = range.substring(dash + 1).toLongOrNull()
                if (a == null || b == null) null else CrossedRange(a, b, e.substring(c + 1) == "sauté")
            },
            confirmedFrom?.toLongOrNull(),
            gapsKnownFrom?.toLongOrNull(),
        )
    }
}

/**
 * Lignes de stats + ce qu'elles savent de l'horloge (§15.4) : un seul objet, donc une seule écriture. Pur et immuable.
 * Toute écriture se fait sous le jour de confiance passé par l'appelant ; pendant le jour provisoire, rien n'est purgé ni clos.
 */
data class StatsBook(val data: StatsData = StatsData(), val meta: StatsMeta = StatsMeta()) {

    /**
     * Écrit [f] sur le jour [day]. [provisional] : le jour est noté dans [StatsMeta.provisionalDays] et **rien n'est purgé** (un jour
     * provisoire très en avance effacerait l'historique, P17) ; sinon la purge de [StatsData] s'applique sous le jour écrit.
     */
    fun write(day: Long, provisional: Boolean, f: (StatsData) -> StatsData): StatsBook {
        if (!provisional) return copy(data = f(data))
        val next = f(data)
        // La purge de StatsData ne retire que des jours ; on les remet (le jour écrit vient de [next]).
        return StatsBook(StatsData(data.days + next.days), meta.copy(provisionalDays = meta.provisionalDays + day))
    }

    /** Q42 : [day] devient `gaps_known_from` s'il n'est pas déjà posé (jamais reposé ni avancé). */
    fun noteGapsKnownFrom(day: Long): StatsBook =
        if (meta.gapsKnownFrom != null) this else copy(meta = meta.copy(gapsKnownFrom = day))

    /** Limites de début de journée d'un jour provisoire, mémorisées au premier passage de ce jour. */
    fun noteProvisionalLimits(day: Long, limits: Map<String, Long>): StatsBook =
        if (limits.isEmpty() || day in meta.provisionalLimits) this
        else copy(meta = meta.copy(provisionalLimits = meta.provisionalLimits + (day to limits)))

    /** Plage de jours enjambés de [change] notée une fois (rejouée après un processus tué : pas de doublon). */
    fun noteCrossed(change: DayChange): StatsBook {
        val c = change.crossed
        if (c.isEmpty()) return this
        val r = CrossedRange(c.first, c.last, change.crossedSkipped)
        return if (r in meta.crossed) this else copy(meta = meta.copy(crossed = meta.crossed + r))
    }

    /**
     * Fin du jour provisoire (premier avancement confirmé). Une `CORRECTION` de [from] vers [to] décale les jours de
     * [StatsMeta.provisionalDays] de `to − from`, calculés depuis une COPIE prise avant (une passe, pas de cascade J → J+1 → J+2) ;
     * une cible existante est fusionnée ([StatsData.mergedWith]), jamais écrasée ; un jour clos n'est jamais déplacé ([onClosedDay]).
     * Les limites provisoires sont décalées de même. Clé [StatsMeta.correctionDone] : rejouée, la correction ne décale rien deux fois.
     * Sans correction (REBOOT en avant, Q22 révisée) : les lignes restent sur leur jour. Dans tous les cas, [StatsMeta.provisionalDays]
     * est vidé dans le même objet.
     */
    fun endProvisional(correction: DayChange?, confirmedDay: Long? = correction?.to, onClosedDay: (Long) -> Unit = {}): StatsBook {
        // Premier jour confirmé (§16.2, [confirmedDay] = jour du premier moment non provisoire) : posé une seule fois, jamais réécrit.
        val confirmed = meta.confirmedFrom ?: confirmedDay
        if (correction == null || correction.cause != DayCause.CORRECTION) {
            return if (meta.provisionalDays.isEmpty() && meta.confirmedFrom == confirmed) this
            else copy(meta = meta.copy(provisionalDays = emptySet(), confirmedFrom = confirmed))
        }
        val key = "${correction.from}>${correction.to}"
        if (meta.correctionDone == key || meta.provisionalDays.isEmpty()) {
            return copy(meta = meta.copy(provisionalDays = emptySet(), correctionDone = meta.correctionDone ?: key, confirmedFrom = confirmed))
        }
        val delta = correction.to - correction.from
        val copy = data.days // copie prise avant : tout est calculé depuis elle
        val moved = meta.provisionalDays.filter { d ->
            val s = copy[d] ?: return@filter false
            if (s.frozen != null) { onClosedDay(d); false } else true
        }.toSet()
        val kept = StatsData(copy - moved)
        val shifted = StatsData(moved.associate { d -> d + delta to copy.getValue(d) })
        val limits = meta.provisionalLimits.entries.fold(emptyMap<Long, Map<String, Long>>()) { acc, (d, l) ->
            val t = d + delta
            acc + (t to (acc[t]?.let { DayLimits.effective(it, l) } ?: l))
        }
        return StatsBook(
            kept.mergedWith(shifted),
            meta.copy(provisionalDays = emptySet(), provisionalLimits = limits, correctionDone = key, confirmedFrom = confirmed),
        )
    }

    /**
     * Moment provisoire : son jour est noté dans [StatsMeta.provisionalDays] même sans écriture (sinon un jour provisoire sans aucune
     * donnée ne laisserait pas de trace, et [StatsMeta.confirmedFrom] ne serait jamais posé). Une ligne absente n'est jamais décalée.
     */
    fun markProvisional(day: Long): StatsBook =
        if (day in meta.provisionalDays) this else copy(meta = meta.copy(provisionalDays = meta.provisionalDays + day))

    /**
     * Clôture des jours < [today] avec les limites de CHAQUE jour ([appLimitsFor]) ; les limites provisoires des jours clos sont
     * ensuite oubliées (celles d'aujourd'hui restent jusqu'à sa propre clôture). À ne jamais appeler pendant le jour provisoire.
     */
    fun freezeBefore(
        today: Long, screenLimitMs: Long, appLimitsFor: (Long) -> Map<String, Long>, pushGoal: Int, eligibleApps: Set<String>?,
        validate: (DayStats, Map<String, Long>) -> Boolean,
    ): StatsBook = freezeBeforeEach(today, screenLimitMs, appLimitsFor, pushGoal, { eligibleApps }, validate)

    /** Comme [freezeBefore], avec les applis éligibles de CHAQUE jour clos ([eligibleFor], P16). */
    fun freezeBeforeEach(
        today: Long, screenLimitMs: Long, appLimitsFor: (Long) -> Map<String, Long>, pushGoal: Int, eligibleFor: (Long) -> Set<String>?,
        validate: (DayStats, Map<String, Long>) -> Boolean,
    ): StatsBook {
        val frozen = data.freezeBeforeEach(today, screenLimitMs, appLimitsFor, pushGoal, eligibleFor, validate)
        val limits = meta.provisionalLimits.filterKeys { it >= today }
        if (frozen === data && limits.size == meta.provisionalLimits.size) return this
        return StatsBook(frozen, meta.copy(provisionalLimits = limits))
    }

    /** Dernier instant de défi enregistré (relu dans les stats au chargement), [Long.MIN_VALUE] s'il n'y en a aucun. */
    fun lastChallengeAtMs(): Long = data.days.values.maxOfOrNull { d -> d.challengeLog.maxOfOrNull { it.atMs } ?: Long.MIN_VALUE } ?: Long.MIN_VALUE

    /** Instant d'un nouveau défi : strictement croissant, même quand l'heure de confiance stagne (clé d'XP `pushups:<instant>`, §15.9). */
    fun nextChallengeAtMs(nowMs: Long): Long {
        val last = lastChallengeAtMs()
        return if (last == Long.MIN_VALUE) nowMs else maxOf(nowMs, last + 1)
    }

    fun mergedWith(o: StatsBook) = StatsBook(data.mergedWith(o.data), meta.mergedWith(o.meta))
}
