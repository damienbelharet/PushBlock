#!/usr/bin/env python3
"""Simulation du barème d'XP (docs/PLAN_parcours.md §1) sur trois profils types, pour placer les badges sur le chemin.

Aucune dépendance. Usage : python3 -I docs/ref/tools/simulate_xp.py [jours]  (défaut 400)

Modèle (déterministe, pas d'aléa) :
- le départ est un lundi (jour 0) ; une semaine = lundi..dimanche ;
- un jour « validé » = aucun défi de blocage et aucun joker (règle de la série) ; il rapporte +15 à minuit ;
- objectif du jour (50 pompes, réglage par défaut) : +20 dès qu'il est atteint (pompes de blocage ET libres) ;
- pompes : 2 XP ; défi libre : cumul en demi-XP sur la journée (1–50 : 2 XP, 51–100 : 1 XP, au-delà 0,5 XP),
  plafond 200 XP/jour, arrondi inférieur sur le cumul ;
- semaine close avec 7 jours validés : +75 ; badges : voir BADGES ;
- la série compte le jour courant s'il est validé (comme HomeLogic.streak) ; « semaine sans joker » = 7 jours d'affilée sans joker.
"""
import sys
from dataclasses import dataclass

DAILY_GOAL = 50
FREE_CAP = 200
DAY_VALID = 15
DAY_GOAL = 20
WEEK_OBJ = 75
PUSHUP_XP = 2


def xp_for_level(n):
    return 25 * n * (n - 1) // 2


def level_of(xp):
    n = 1
    while xp_for_level(n + 1) <= xp:
        n += 1
    return n


def free_half_xp(n):
    """Demi-XP cumulés des n premières pompes libres du jour."""
    a = min(n, 50) * 4
    b = max(0, min(n, 100) - 50) * 2
    c = max(0, n - 100) * 1
    return a + b + c


@dataclass
class Day:
    free: int = 0      # pompes en défi libre
    block: int = 0     # pompes en défis de blocage
    joker: int = 0
    # valide si aucun défi de blocage ni joker
    @property
    def valid(self):
        return self.block == 0 and self.joker == 0


# Profils : fonction (indice de jour, indice de semaine, jour de semaine 0=lundi) -> Day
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


PROFILES = {
    "léger": (light, "10 pompes libres 4 j/sem, 1 jour de blocage (20 pompes) par semaine, joker 1 semaine sur 3"),
    "moyen": (medium, "30–50 pompes libres 6 j/sem, un jour de blocage (20 pompes) par semaine, joker 1 semaine sur 2"),
    "assidu": (keen, "60 pompes libres tous les jours, jamais de blocage ni de joker"),
}

BADGES = [  # id, titre, XP
    ("first_free", "Premier défi libre", 25),
    ("pushups_100", "100 pompes", 25),
    ("week_no_joker", "Semaine sans joker", 75),
    ("streak_7", "Série de 7 jours", 50),
    ("pushups_500", "500 pompes", 75),
    ("pushups_1000", "1 000 pompes", 150),
    ("streak_30", "Série de 30 jours", 200),
    ("streak_100", "Série de 100 jours", 500),
]


def simulate(profile, days):
    xp = 0
    reps = 0
    streak = 0
    no_joker = 0
    valid_in_week = 0
    got = {}
    level_day = {}
    snapshots = {}

    def credit(n):
        nonlocal xp
        xp += n
        lv = level_of(xp)
        for L in range(1, lv + 1):
            level_day.setdefault(L, cur_day)

    for d in range(days):
        cur_day = d
        wd = d % 7
        w = d // 7
        day = profile(d, w, wd)
        # XP du jour (défi de blocage puis libre, ordre sans importance pour le total)
        free_xp = min(free_half_xp(day.free) // 2, FREE_CAP)
        credit(day.block * PUSHUP_XP + free_xp)
        reps += day.block + day.free
        if day.block + day.free >= DAILY_GOAL:
            credit(DAY_GOAL)
        # série / sans joker, comptés avec le jour courant
        streak = streak + 1 if day.valid else 0
        no_joker = no_joker + 1 if day.joker == 0 else 0
        # badges (évalués après les pompes du jour, avant le crédit du jour validé : ordre sans effet sur les niveaux de placement)
        cond = {
            "first_free": day.free > 0 or ("first_free" in got),
            "pushups_100": reps >= 100,
            "pushups_500": reps >= 500,
            "pushups_1000": reps >= 1000,
            "streak_7": streak >= 7,
            "streak_30": streak >= 30,
            "streak_100": streak >= 100,
            "week_no_joker": no_joker >= 7,
        }
        for bid, title, bxp in BADGES:
            if bid not in got and cond[bid]:
                got[bid] = (d + 1, level_of(xp), xp)
                credit(bxp)
        # clôture du jour
        if day.valid:
            credit(DAY_VALID)
            valid_in_week += 1
        if wd == 6:
            if valid_in_week >= 7:
                credit(WEEK_OBJ)
            valid_in_week = 0
        for mark in (30, 100, 365):
            if d + 1 == mark:
                snapshots[mark] = (xp, level_of(xp))
    return got, level_day, snapshots, xp


def main():
    days = int(sys.argv[1]) if len(sys.argv) > 1 else 400
    print("# Simulation d'XP (%d jours, objectif du jour %d pompes, plafond libre %d XP)\n" % (days, DAILY_GOAL, FREE_CAP))
    results = {}
    for name, (fn, desc) in PROFILES.items():
        results[name] = simulate(fn, days)
        print("- **%s** : %s" % (name, desc))
    print("\n## Niveau auquel chaque badge tombe (jour d'obtention, niveau juste avant l'XP du badge)\n")
    names = list(PROFILES)
    print("| Badge | XP | " + " | ".join(names) + " | Placement proposé |")
    print("|---|---|" + "---|" * (len(names) + 1))
    placements = {}
    for bid, title, bxp in BADGES:
        cells = []
        lv = []
        for n in names:
            g = results[n][0].get(bid)
            if g:
                cells.append("j%d · niv. %d" % (g[0], g[1]))
                lv.append(g[1])
            else:
                cells.append("jamais")
        placements[bid] = (min(lv), max(lv)) if lv else None
        print("| %s | +%d | %s | %s |" % (title, bxp, " | ".join(cells), "_voir ci-dessous_"))
    print("\n## Jour où chaque niveau est atteint\n")
    marks = [2, 5, 10, 15, 20, 30, 40, 50]
    print("| Niveau | XP total | " + " | ".join(names) + " |")
    print("|---|---|" + "---|" * len(names))
    for L in marks:
        row = []
        for n in names:
            d = results[n][1].get(L)
            row.append("j%d" % (d + 1) if d is not None else "jamais (≤ %d j)" % days)
        print("| %d | %d | %s |" % (L, xp_for_level(L), " | ".join(row)))
    print("\n## XP et niveau à 30 / 100 / 365 jours\n")
    print("| Profil | j30 | j100 | j365 |")
    print("|---|---|---|---|")
    for n in names:
        s = results[n][2]
        print("| %s | %s | %s | %s |" % (n, *(("%d XP · niv. %d" % s[m]) if m in s else "-" for m in (30, 100, 365))))
    print("\n## Placement : niveau où le badge tombe, par profil (min – max)\n")
    for bid, title, bxp in BADGES:
        p = placements[bid]
        print("- %s : %s" % (title, ("niveau %d – %d" % p) if p else "aucun profil ne l'obtient"))


if __name__ == "__main__":
    main()
