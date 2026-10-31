#!/usr/bin/env python3
"""Simulation du barème d'XP (docs/PLAN_parcours.md §1, §1bis et §1ter) sur des profils types, pour régler le rythme et lire les badges à paliers.

Aucune dépendance. Usage : python3 -I docs/ref/tools/simulate_xp.py [jours]  (défaut 400)

Règles simulées (voir XpRules / XpEngine) :
- XP brute d'un jour = 2 par pompe (blocage + libre, toutes confondues) ; XP nette = dégressif global : brute 0–100 à 100 %, 100–200 à 50 %,
  au-delà 25 % ; plafond 250 XP nettes par jour (atteint à 300 pompes) ; cumul en quarts d'XP, arrondi inférieur ;
- objectif de pompes du jour (50) : +20 dès qu'il est atteint (seuil >= 10) ;
- jour validé (aucun défi de blocage, aucun joker) ET au moins une appli éligible : +30 à minuit ; si en plus l'objectif du jour est atteint : +20 (journée complète) ;
- semaine close sans défaillance avec au moins 5 jours validés éligibles : +75 (objectif 7 jours) ;
- badges À PALIERS (familles ci-dessous) : un palier est crédité une fois, à l'atteinte de son seuil ; les familles liées aux limites (Série,
  Semaines réussies, Sans joker, Journées complètes) exigent une appli éligible.
Départ propre un lundi (jour 0). La série compte le jour courant s'il est « bon » (comme HomeLogic.streak). Défis libres comptés : 1 par jour
avec pompes libres, 2 au-delà de 50 pompes libres. « Sans joker » : semaine Lun–Dim close sans aucun joker, avec au moins 5 jours de données
(ici toujours 7) et une appli éligible.
"""
import sys
from collections import defaultdict
from dataclasses import dataclass

DAILY_GOAL = 50
CAP = 250
DAY_VALID, DAY_COMPLETE, DAY_GOAL, WEEK_OBJ = 30, 20, 20, 75
MIN_WEEK_DAYS = 5

# famille -> (nom, [(seuil, XP)], liée aux limites)
FAMILIES = {
    "pompes": ("Pompes", [(100, 25), (500, 75), (1000, 150), (5000, 300), (10000, 500)], False),
    "serie": ("Série", [(7, 50), (30, 200), (100, 500), (365, 1000)], True),
    "semaines": ("Semaines réussies", [(1, 50), (4, 100), (12, 200), (26, 400)], True),
    "sansjoker": ("Sans joker", [(1, 75), (4, 150), (12, 300)], True),
    "completes": ("Journées complètes", [(7, 50), (30, 150), (100, 400)], True),
    "libres": ("Défis libres", [(1, 25), (10, 50), (50, 150), (200, 300)], False),
}
ROMAN = ["I", "II", "III", "IV", "V"]


def xp_for_level(n):
    return 25 * n * (n - 1) // 2


def level_of(xp):
    n = 1
    while xp_for_level(n + 1) <= xp:
        n += 1
    return n


def net_cumulative(raw):
    a = min(raw, 100)
    b = max(0, min(raw, 200) - 100)
    c = max(0, raw - 200)
    return min((a * 4 + b * 2 + c) // 4, CAP)


@dataclass
class Day:
    free: int = 0
    block: int = 0
    joker: int = 0

    @property
    def valid(self):
        return self.block == 0 and self.joker == 0

    @property
    def free_challenges(self):
        return 0 if self.free == 0 else (1 if self.free <= 50 else 2)


def light(d, w, wd):
    if wd == 6 and w % 3 == 0:
        return Day(block=20, joker=1)
    return [Day(free=10), Day(), Day(block=20), Day(free=10), Day(), Day(free=10), Day(free=10)][wd]


def medium(d, w, wd):
    if wd == 3:
        return Day(block=20, joker=1 if w % 2 == 0 else 0)
    return [Day(free=30), Day(free=30), Day(free=50), None, Day(free=30), Day(free=50), Day(free=30)][wd]


def keen(d, w, wd):
    return Day(free=60)


# (nom, fonction, appli éligible, description)
PROFILES = [
    ("léger", light, True, "10 pompes libres 4 j/sem, un jour de blocage (20 pompes) par semaine, joker 1 semaine sur 3"),
    ("moyen", medium, True, "30–50 pompes libres 6 j/sem, un jour de blocage (20 pompes) par semaine, joker 1 semaine sur 2"),
    ("assidu", keen, True, "60 pompes libres tous les jours, jamais de blocage ni de joker"),
    ("moyen*", medium, False, "comme « moyen », mais aucune appli surveillée éligible"),
    ("assidu*", keen, False, "comme « assidu », mais aucune appli surveillée éligible"),
]


def simulate(profile, eligible, days):
    xp = 0
    counters = defaultdict(int)  # pompes, serie, semaines, sansjoker, completes, libres
    streak = 0
    valid_in_week = 0
    jokers_in_week = 0
    failed_in_week = False
    got = {}  # (famille, indice) -> (jour, niveau avant l'XP du palier)
    level_day = {}
    by_source = defaultdict(int)
    snap = {}

    def credit(source, n, day):
        nonlocal xp
        xp += n
        by_source[source] += n
        for L in range(1, level_of(xp) + 1):
            level_day.setdefault(L, day)

    def tiers(day):
        for fam, (name, steps, limits) in FAMILIES.items():
            if limits and not eligible:
                continue
            for i, (threshold, bxp) in enumerate(steps):
                if (fam, i) not in got and counters[fam] >= threshold:
                    got[(fam, i)] = (day + 1, level_of(xp))
                    credit("badges", bxp, day)

    for d in range(days):
        wd, w = d % 7, d // 7
        day = profile(d, w, wd)
        n = day.free + day.block
        credit("pompes", net_cumulative(n * 2), d)
        counters["pompes"] += n
        counters["libres"] += day.free_challenges
        goal = n >= DAILY_GOAL
        if goal:
            credit("objectif du jour", DAY_GOAL, d)
        streak = streak + 1 if day.valid else 0
        counters["serie"] = max(counters["serie"], streak)
        tiers(d)
        # clôture du jour
        if day.valid and eligible:
            credit("jour validé", DAY_VALID, d)
            valid_in_week += 1
            if goal:
                credit("journée complète", DAY_COMPLETE, d)
                counters["completes"] += 1
        if not day.valid:
            failed_in_week = True
        jokers_in_week += day.joker
        if wd == 6:
            if not failed_in_week and valid_in_week >= MIN_WEEK_DAYS and eligible:
                credit("objectif 7 jours", WEEK_OBJ, d)
                counters["semaines"] += 1
            if jokers_in_week == 0 and eligible:
                counters["sansjoker"] += 1
            valid_in_week = 0
            jokers_in_week = 0
            failed_in_week = False
        tiers(d)
        for mark in (30, 100, 365):
            if d + 1 == mark:
                snap[mark] = (xp, level_of(xp))
    return got, level_day, snap, xp, by_source, counters


def main():
    days = int(sys.argv[1]) if len(sys.argv) > 1 else 400
    print("# Simulation d'XP, badges à paliers (%d jours, objectif du jour %d pompes, plafond %d XP/jour)\n" % (days, DAILY_GOAL, CAP))
    res = {}
    for name, fn, elig, desc in PROFILES:
        res[name] = simulate(fn, elig, days)
        print("- **%s** : %s" % (name, desc))
    names = [p[0] for p in PROFILES]

    print("\n## Jours pour atteindre les niveaux 10, 20, 30 et 50\n")
    print("| Niveau | XP total | " + " | ".join(names) + " |")
    print("|---|---|" + "---|" * len(names))
    for L in (10, 20, 30, 50):
        row = []
        for n in names:
            d = res[n][1].get(L)
            row.append("j%d" % (d + 1) if d is not None else "> %d j" % days)
        print("| %d | %d | %s |" % (L, xp_for_level(L), " | ".join(row)))
    moyen50 = res["moyen"][1].get(50)
    print("\nNiveau 50 du profil « moyen » : %s (objectif : sous 365 jours)" % (
        ("jour %d — %s" % (moyen50 + 1, "OK" if moyen50 + 1 < 365 else "TROP LONG")) if moyen50 is not None else "non atteint"))

    print("\n## XP moyenne par jour et par source (sur les 365 premiers jours)\n")
    sources = ["pompes", "objectif du jour", "jour validé", "journée complète", "objectif 7 jours", "badges"]
    print("| Source | " + " | ".join(names) + " |")
    print("|---|" + "---|" * len(names))
    avg = {n: simulate(fn, el, 365)[4] for n, fn, el, _ in PROFILES}
    for s in sources:
        print("| %s | %s |" % (s, " | ".join("%.1f" % (avg[n].get(s, 0) / 365) for n in names)))
    print("| **total** | %s |" % " | ".join("**%.1f**" % (sum(avg[n].values()) / 365) for n in names))

    print("\n## Paliers obtenus : jour · niveau juste avant l'XP du palier (« — » = jamais en %d jours)\n" % days)
    print("| Famille et palier | Seuil | XP | " + " | ".join(names) + " |")
    print("|---|---|---|" + "---|" * len(names))
    for fam, (name, steps, limits) in FAMILIES.items():
        for i, (threshold, bxp) in enumerate(steps):
            cells = []
            for n in names:
                g = res[n][0].get((fam, i))
                cells.append("j%d · niv. %d" % g if g else "—")
            print("| %s %s%s | %d | +%d | %s |" % (name, ROMAN[i], " (limites)" if limits else "", threshold, bxp, " | ".join(cells)))

    print("\n## Paliers obtenus à 365 jours, par profil (sur %d)\n" % sum(len(s) for _, s, _ in FAMILIES.values()))
    print("| Profil | " + " | ".join(f[0] for f in FAMILIES.values()) + " | Total |")
    print("|---|" + "---|" * (len(FAMILIES) + 1))
    for n in names:
        got = simulate(next(p[1] for p in PROFILES if p[0] == n), next(p[2] for p in PROFILES if p[0] == n), 365)[0]
        per = [sum(1 for (f, _) in got if f == fam) for fam in FAMILIES]
        print("| %s | %s | %d / %d |" % (n, " | ".join("%d / %d" % (c, len(s[1])) for c, s in zip(per, FAMILIES.values())), sum(per), sum(len(s[1]) for s in FAMILIES.values())))

    print("\n## XP et niveau à 30 / 100 / 365 jours\n")
    print("| Profil | j30 | j100 | j365 |")
    print("|---|---|---|---|")
    for n in names:
        s = res[n][2]
        print("| %s | %s |" % (n, " | ".join(("%d XP · niv. %d" % s[m]) if m in s else "-" for m in (30, 100, 365))))


if __name__ == "__main__":
    main()
