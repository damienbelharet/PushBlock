#!/usr/bin/env python3
"""Simulation du barème d'XP (docs/PLAN_parcours.md §1 et « Anti-triche ») sur des profils types, pour placer les badges et régler le rythme.

Aucune dépendance. Usage : python3 -I docs/ref/tools/simulate_xp.py [jours]  (défaut 400)

Règles simulées (voir XpRules / XpEngine) :
- XP brute d'un jour = 2 par pompe (blocage + libre, toutes confondues) ; XP nette = dégressif global : brute 0–100 à 100 %, 100–200 à 50 %,
  au-delà 25 % ; plafond 250 XP nettes par jour (atteint à 300 pompes) ; cumul en quarts d'XP, arrondi inférieur ;
- objectif de pompes du jour (50) : +20 dès qu'il est atteint (seuil >= 10) ;
- jour validé (aucun défi de blocage, aucun joker) ET au moins une appli éligible : +30 à minuit ; si en plus l'objectif du jour est atteint : +20 (journée complète) ;
- semaine close sans défaillance avec au moins 5 jours validés éligibles : +75 ;
- badges : voir BADGES ; les badges de série et de « semaine sans joker » exigent une appli éligible.
Départ propre un lundi (jour 0). La série compte le jour courant s'il est « bon » (comme HomeLogic.streak).
"""
import sys
from collections import defaultdict
from dataclasses import dataclass

DAILY_GOAL = 50
CAP = 250
DAY_VALID, DAY_COMPLETE, DAY_GOAL, WEEK_OBJ = 30, 20, 20, 75
MIN_WEEK_DAYS = 5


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

BADGES = [  # id, titre, XP, lié aux limites (exige une appli éligible)
    ("first_free", "Premier défi libre", 25, False),
    ("pushups_100", "100 pompes", 25, False),
    ("week_no_joker", "Semaine sans joker", 75, True),
    ("streak_7", "Série de 7 jours", 50, True),
    ("pushups_500", "500 pompes", 75, False),
    ("pushups_1000", "1 000 pompes", 150, False),
    ("streak_30", "Série de 30 jours", 200, True),
    ("streak_100", "Série de 100 jours", 500, True),
]


def simulate(profile, eligible, days):
    xp = 0
    reps = 0
    streak = 0
    no_joker = 0
    eligible_valid_in_week = 0
    failed_in_week = False
    got = {}
    level_day = {}
    by_source = defaultdict(int)
    snap = {}

    def credit(source, n, day):
        nonlocal xp
        xp += n
        by_source[source] += n
        for L in range(1, level_of(xp) + 1):
            level_day.setdefault(L, day)

    for d in range(days):
        wd, w = d % 7, d // 7
        day = profile(d, w, wd)
        n = day.free + day.block
        # pompes : XP nette cumulée du jour, toutes répétitions confondues
        credit("pompes", net_cumulative(n * 2), d)
        reps += n
        goal = n >= DAILY_GOAL
        if goal:
            credit("objectif du jour", DAY_GOAL, d)
        streak = streak + 1 if day.valid else 0
        no_joker = no_joker + 1 if day.joker == 0 else 0
        cond = {
            "first_free": day.free > 0 or "first_free" in got,
            "pushups_100": reps >= 100,
            "pushups_500": reps >= 500,
            "pushups_1000": reps >= 1000,
            "streak_7": streak >= 7,
            "streak_30": streak >= 30,
            "streak_100": streak >= 100,
            "week_no_joker": no_joker >= 7,
        }
        for bid, title, bxp, limits in BADGES:
            if bid in got or not cond[bid] or (limits and not eligible):
                continue
            got[bid] = (d + 1, level_of(xp))
            credit("badges", bxp, d)
        if day.valid and eligible:
            credit("jour validé", DAY_VALID, d)
            if goal:
                credit("journée complète", DAY_COMPLETE, d)
            eligible_valid_in_week += 1
        if not day.valid:
            failed_in_week = True
        if wd == 6:
            if not failed_in_week and eligible_valid_in_week >= MIN_WEEK_DAYS:
                credit("objectif 7 jours", WEEK_OBJ, d)
            eligible_valid_in_week = 0
            failed_in_week = False
        for mark in (30, 100, 365):
            if d + 1 == mark:
                snap[mark] = (xp, level_of(xp))
    return got, level_day, snap, xp, by_source


def main():
    days = int(sys.argv[1]) if len(sys.argv) > 1 else 400
    print("# Simulation d'XP (%d jours, objectif du jour %d pompes, plafond %d XP/jour)\n" % (days, DAILY_GOAL, CAP))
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
    # recalcule sur 365 jours exactement pour les moyennes
    avg = {n: simulate(fn, el, 365)[4] for n, fn, el, _ in PROFILES}
    for s in sources:
        print("| %s | %s |" % (s, " | ".join("%.1f" % (avg[n].get(s, 0) / 365) for n in names)))
    print("| **total** | %s |" % " | ".join("**%.1f**" % (sum(avg[n].values()) / 365) for n in names))

    print("\n## Badges : jour d'obtention · niveau juste avant l'XP du badge\n")
    print("| Badge | XP | " + " | ".join(names) + " |")
    print("|---|---|" + "---|" * len(names))
    place = {}
    for bid, title, bxp, limits in BADGES:
        cells, lv = [], []
        for n in names:
            g = res[n][0].get(bid)
            cells.append("j%d · niv. %d" % g if g else "jamais")
            if g and n in ("léger", "moyen", "assidu"):
                lv.append(g[1])
        place[bid] = (min(lv), max(lv)) if lv else None
        print("| %s%s | +%d | %s |" % (title, " (limites)" if limits else "", bxp, " | ".join(cells)))

    print("\n## Placement : niveau où le badge tombe (profils éligibles léger / moyen / assidu, min – max)\n")
    for bid, title, bxp, limits in BADGES:
        p = place[bid]
        print("- %s : %s" % (title, ("niveau %d – %d" % p) if p else "aucun de ces profils ne l'obtient"))

    print("\n## XP et niveau à 30 / 100 / 365 jours\n")
    print("| Profil | j30 | j100 | j365 |")
    print("|---|---|---|---|")
    for n in names:
        s = res[n][2]
        print("| %s | %s |" % (n, " | ".join(("%d XP · niv. %d" % s[m]) if m in s else "-" for m in (30, 100, 365))))


if __name__ == "__main__":
    main()
