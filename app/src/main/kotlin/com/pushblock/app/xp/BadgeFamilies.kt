package com.pushblock.app.xp

/** Famille de couleur d'une métrique (comme dans Progrès) : pompes et défis libres en teal, le reste en orange. */
enum class BadgeColor { TEAL, ORANGE }

/** Un palier : [threshold] à atteindre (dans l'unité de la famille) et [xp] rapportée, une seule fois. */
data class BadgeTier(val threshold: Int, val xp: Int)

/** Identité d'un palier obtenu : famille et rang (1-based). Clé du journal : `badge:<famille>:<n>`. */
data class TierId(val family: String, val n: Int) {
    val key: String get() = "badge:$family:$n"
}

/** Ce que lisent les compteurs : le journal et la série en cours (calculée sur les statistiques, pas sur le journal). */
class BadgeInputs(val view: XpLedgerView, val streak: Int)

/**
 * Une famille de badges = une déclaration (docs/PLAN_parcours.md §1ter) : ajouter Squats, Variantes… = ajouter une [BadgeFamily] à
 * [BadgeFamilies.all] (+ son compteur) ; le moteur, l'écran, la snackbar et TalkBack lisent la liste.
 * [icon] : identifiant d'icône Material Symbols résolu par l'écran. [limitLinked] : liée aux limites (anti-triche : appli éligible requise).
 */
class BadgeFamily(
    val id: String,
    val title: String,
    val color: BadgeColor,
    val icon: String,
    val limitLinked: Boolean,
    val unitSingular: String,
    val unitPlural: String,
    val tiers: List<BadgeTier>,
    val counter: (BadgeInputs) -> Int,
) {
    /** « 500 pompes », « 1 semaine », « 1 000 pompes » (espace fine insécable dans les milliers). */
    fun thresholdText(threshold: Int): String = "${thousands(threshold)} ${if (threshold > 1) unitPlural else unitSingular}"

    fun key(n: Int) = TierId(id, n).key

    companion object {
        fun thousands(n: Int): String = FrNumber.format(n)
    }
}

object BadgeFamilies {
    val all: List<BadgeFamily> = listOf(
        BadgeFamily(
            "pompes", "Pompes", BadgeColor.TEAL, "fitness_center", false, "pompe", "pompes",
            listOf(BadgeTier(100, 25), BadgeTier(500, 75), BadgeTier(1_000, 150), BadgeTier(5_000, 300), BadgeTier(10_000, 500)),
        ) { it.view.pushUps },
        BadgeFamily(
            "serie", "Série", BadgeColor.ORANGE, "local_fire_department", true, "jour", "jours",
            listOf(BadgeTier(7, 50), BadgeTier(30, 200), BadgeTier(100, 500), BadgeTier(365, 1_000)),
        ) { it.streak },
        BadgeFamily(
            "semaines", "Semaines réussies", BadgeColor.ORANGE, "event_available", true, "semaine", "semaines",
            listOf(BadgeTier(1, 50), BadgeTier(4, 100), BadgeTier(12, 200), BadgeTier(26, 400)),
        ) { it.view.count("week_under_limits:") },
        BadgeFamily(
            "sans_joker", "Sans joker", BadgeColor.ORANGE, "style", true, "semaine", "semaines",
            listOf(BadgeTier(1, 75), BadgeTier(4, 150), BadgeTier(12, 300)),
        ) { it.view.count("week_no_joker:") },
        BadgeFamily(
            "journees", "Journées complètes", BadgeColor.ORANGE, "task_alt", true, "journée", "journées",
            listOf(BadgeTier(7, 50), BadgeTier(30, 150), BadgeTier(100, 400)),
        ) { it.view.count("day_complete:") },
        BadgeFamily(
            "defis_libres", "Défis libres", BadgeColor.TEAL, "bolt", false, "défi", "défis",
            listOf(BadgeTier(1, 25), BadgeTier(10, 50), BadgeTier(50, 150), BadgeTier(200, 300)),
        ) { it.view.freeChallenges },
    )

    fun thousands(n: Int): String = BadgeFamily.thousands(n)

    /** Nombre total de paliers (23). */
    val totalTiers: Int get() = all.sumOf { it.tiers.size }

    fun byId(id: String): BadgeFamily? = all.firstOrNull { it.id == id }

    /** Palier d'une clé de journal `badge:<famille>:<n>` ; null pour une clé inconnue (anciens badges `badge:first_free`…). */
    fun parse(key: String): TierId? {
        val p = key.split(':')
        if (p.size != 3 || p[0] != "badge") return null
        val n = p[2].toIntOrNull() ?: return null
        val f = byId(p[1]) ?: return null
        return if (n in 1..f.tiers.size) TierId(f.id, n) else null
    }

    fun tier(id: TierId): BadgeTier = byId(id.family)!!.tiers[id.n - 1]

    /** Chiffre romain d'un rang de palier (1 à 10). */
    fun roman(n: Int): String = listOf("", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X").getOrElse(n) { "$n" }

    /** « Pompes II » (snackbar). */
    fun label(id: TierId): String = "${byId(id.family)!!.title} ${roman(id.n)}"
}

/** Avancement d'une famille : paliers obtenus, compteur, prochain palier. */
data class BadgeProgress(val family: BadgeFamily, val obtained: Map<Int, Long>, val counter: Int) {
    /** Plus haut rang de palier obtenu (0 = aucun). */
    val highest: Int get() = obtained.keys.maxOrNull() ?: 0
    val count: Int get() = obtained.size
    val complete: Boolean get() = obtained.size == family.tiers.size
    /** Prochain palier à obtenir (le plus bas non obtenu), null si complet. */
    val nextN: Int? get() = (1..family.tiers.size).firstOrNull { it !in obtained }
    val next: BadgeTier? get() = nextN?.let { family.tiers[it - 1] }
}

/**
 * Paliers déjà vus à l'écran « Badges » (persistés). Une famille avec un palier jamais vu fait un léger rebond une seule fois à la prochaine
 * ouverture. Au premier lancement de cette version ([initialized] faux), tout ce qui est déjà obtenu est marqué vu (pas de rebond en rafale).
 */
data class BadgeSeen(val seen: Set<TierId> = emptySet(), val initialized: Boolean = false) {
    fun reconciled(obtained: Set<TierId>): BadgeSeen = if (initialized) this else BadgeSeen(seen + obtained, true)

    /** Familles dont au moins un palier obtenu n'a jamais été vu. */
    fun familiesToBounce(obtained: Set<TierId>): Set<String> =
        if (!initialized) emptySet() else obtained.filter { it !in seen }.mapTo(HashSet()) { it.family }

    /** Marque comme vus tous les paliers obtenus de [family]. */
    fun withFamilySeen(family: String, obtained: Set<TierId>): BadgeSeen = copy(seen = seen + obtained.filter { it.family == family })
}
