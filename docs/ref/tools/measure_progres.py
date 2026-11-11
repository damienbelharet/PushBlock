"""Tableau Référence / PushBlock / écart (±5 %) des animations du hub Progrès (chantier Mouvement, phase 4a).
usage: python3 -I docs/ref/tools/measure_progres.py [dossier]   (défaut : app/build/docs-ref/mouvement/phase4a)
Entrées (écrites par Phase4aCaptureTest) : mesure_phase4a.json (cadres des mini-graphiques et des valeurs en px, texte affiché et attendu à l'image, avancement attendu
de chaque barre calculé par la chronologie PURE) et les captures Roborazzi (densité 3,0 px/dp).
Mesuré sur les PIXELS : hauteur de chaque barre des mini-graphiques (balayage vers le haut depuis la ligne de base, colonne centrale, jusqu'au fond de la carte) contre
avancement × hauteur de la même barre dans la capture FINALE de la même échelle. Lu dans l'interface : texte affiché de la valeur de chaque carte contre le texte attendu à
l'image (durées « 1 h 58 min », espaces insécables), largeur de la valeur identique aux trois instants (mise en page calculée sur le texte final).
Écart des hauteurs = points de pourcentage de la zone du graphique (43,7 dp) ; tolérance 5. Textes = égalité exacte.
Limites : durées et instants viennent des jetons (écart nul par construction) ; les sceaux ne sont pas mesurés sur les pixels (échelle du sceau testée en pur) ; l'horloge est
figée (pas d'images voisines) ; la ligne d'objectif peut toucher le haut d'une barre (écart d'un pixel)."""
import json, os, sys
import numpy as np
from PIL import Image

TOL = 5.0
D = sys.argv[1] if len(sys.argv) > 1 else "app/build/docs-ref/mouvement/phase4a"
J = json.load(open(os.path.join(D, "mesure_phase4a.json")))
PX = 3.0
SLOT, BASE, PLOT = 22.0, 44.0, 43.7  # dp (MiniDims)
rows = []


def col(h):
    h = h.strip('"').lstrip("#")
    return np.array([int(h[2:4], 16), int(h[4:6], 16), int(h[6:8], 16)], float)


def img(e):
    return np.asarray(Image.open(os.path.join(D, e["file"])).convert("RGB")).astype(float)


def bar_height(im, rect, i, bg):
    l, t, r, b = rect
    x = int(round(l + (i + 0.5) * SLOT * PX))
    y0 = int(round(t + BASE * PX)) - 1  # première ligne au-dessus de la base
    h = 0
    y = y0
    while y >= t and np.abs(im[y, x] - bg).max() > 24:
        h += 1
        y -= 1
    return h


finals = {}
for e in J:
    if e["t"] == 3000:
        finals[e["scale"]] = e
for e in J:
    im = img(e)
    bg = col(e["card"])
    fin = finals[e["scale"]]
    fim = img(fin)
    fbg = col(fin["card"])
    tag = f"×{e['scale']} t={e['t']} ms"
    for ci, c in enumerate(e["cards"]):
        key = c["key"]
        # texte affiché
        ok = c["shown"] == c["expected"]
        rows.append((f"{tag} {key} valeur", c["expected"].replace(" ", "_"), c["shown"].replace(" ", "_"), "=" if ok else "≠", ok))
        # largeur de la valeur identique à la capture finale
        if c["value"] != "null" and fin["cards"][ci]["value"] != "null":
            w = c["value"][2] - c["value"][0]
            fw = fin["cards"][ci]["value"][2] - fin["cards"][ci]["value"][0]
            rows.append((f"{tag} {key} largeur de la valeur", f"{fw} px", f"{w} px", f"{w - fw:+d} px", w == fw))
        # barres
        if c["bars"] == "null":
            continue
        for b in range(7):
            fh = bar_height(fim, fin["cards"][ci]["bars"], b, fbg)
            if fh <= 0:
                continue
            ref = c["rise"][b] * fh
            pb = bar_height(im, c["bars"], b, bg)
            err = (pb - ref) / (PLOT * PX) * 100.0
            rows.append((f"{tag} {key} barre {b + 1}", f"{ref:.1f} px", f"{pb} px", f"{err:+.1f} pt", abs(err) <= TOL))

bad = [r for r in rows if not r[4]]
w = max(len(r[0]) for r in rows)
print(f"{'Mesure'.ljust(w)} | Référence | PushBlock | Écart")
for r in rows:
    print(f"{r[0].ljust(w)} | {r[1]} | {r[2]} | {r[3]} {'' if r[4] else '  <<< HORS TOLÉRANCE'}")
print(f"\n{len(rows)} mesures, {len(bad)} hors tolérance")
sys.exit(1 if bad else 0)
