"""Tableau Référence / PushBlock / écart (±5 %) de l'animation de la barre du palier en cours de la feuille Badges (chantier Mouvement, phase 5a).
usage: python3 -I docs/ref/tools/measure_badges_mouvement.py [dossier]   (défaut : app/build/docs-ref/mouvement/phase5a)
Entrées (écrites par Phase5aCaptureTest) : mesure_phase5a.json (cadre de la barre en px, couleurs, fraction attendue par la chronologie PURE, texte « N / seuil »
affiché et attendu à l'image) et les captures Roborazzi (3,0 px/dp ; l'échelle de police ne change pas les dp).
Mesuré sur les PIXELS : longueur de remplissage de la barre (ligne centrale, de la gauche de la barre jusqu'au premier pixel qui n'a plus la couleur de remplissage)
contre la fraction attendue x largeur de la barre. Écart = points de pourcentage de la largeur de la barre ; tolérance 5. Textes : le texte dessiné commence par le
texte attendu à l'image (égalité exacte). Limites : durées et instants viennent des jetons (écart nul par construction) ; seule la feuille a une barre (l'écran Badges
n'a que des textes qui défilent : mesurés par texte) ; horloge figée."""
import json, os, sys
import numpy as np
from PIL import Image

TOL = 5.0
D = sys.argv[1] if len(sys.argv) > 1 else "app/build/docs-ref/mouvement/phase5a"
J = json.load(open(os.path.join(D, "mesure_phase5a.json")))
rows = []


def col(h):
    h = h.strip('"').lstrip("#")
    return np.array([int(h[2:4], 16), int(h[4:6], 16), int(h[6:8], 16)], float)


def img(e):
    return np.asarray(Image.open(os.path.join(D, e["file"])).convert("RGB")).astype(float)


for e in sorted(J, key=lambda e: (e["view"], e["scale"], e["t"])):
    tag = f"{e['view']} ×{e['scale']} t={e['t']} ms"
    ok = e["shown"] == e["expected"]
    rows.append((f"{tag} « N / seuil »", e["expected"], e["shown"], "=" if ok else "≠", ok))
    if e["view"] != "feuille" or e["bar"] == "null" or e["bar"] is None:
        continue
    im = img(e)
    l, t, r, b = e["bar"]
    y = (t + b) // 2
    fill = col(e["fill"])
    width = r - l
    # Extrémités arrondies : le pixel de gauche de la ligne centrale n'a pas encore la couleur de remplissage ; on lit donc le dernier pixel de remplissage (bord droit
    # du remplissage, à la ligne centrale où l'arrondi atteint sa pleine longueur), longueur = de la gauche de la barre à ce pixel.
    hits = [x for x in range(l, r) if np.abs(im[y, x] - fill).max() < 30]
    got = (max(hits) - l + 1) / width if hits else 0.0
    err = (got - e["fraction"]) * 100.0
    rows.append((f"{tag} barre de palier", f"{e['fraction'] * 100:.1f} %", f"{got * 100:.1f} %", f"{err:+.1f} pt", abs(err) <= TOL))

bad = [r for r in rows if not r[4]]
w = max(len(r[0]) for r in rows)
print(f"{'Mesure'.ljust(w)} | Référence | PushBlock | Écart")
for r in rows:
    print(f"{r[0].ljust(w)} | {r[1]} | {r[2]} | {r[3]} {'' if r[4] else '  <<< HORS TOLÉRANCE'}")
print(f"\n{len(rows)} mesures, {len(bad)} hors tolérance")
sys.exit(1 if bad else 0)
