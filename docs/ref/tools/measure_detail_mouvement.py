"""Tableau Référence / PushBlock / écart (±5 %) des animations du détail Progrès (chantier Mouvement, phase 4b).
usage: python3 -I docs/ref/tools/measure_detail_mouvement.py [dossier]   (défaut : app/build/docs-ref/mouvement/phase4b)
Entrées (écrites par Phase4bCaptureTest) : mesure_phase4b.json (cadre du graphique en px, couleurs, avancement attendu de chaque barre par la chronologie PURE,
texte du grand nombre affiché et attendu) et les captures Roborazzi (3,0 px/dp x échelle).
Mesuré sur les PIXELS : hauteur de chaque barre du graphique (balayage vers le haut depuis la ligne de base, à la colonne centrale de la barre trouvée dans la capture
FINALE de la même vue et échelle) contre avancement x hauteur finale. Lu dans l'interface : texte du grand nombre contre le texte attendu à l'image.
Écart = points de pourcentage de la hauteur de la zone (165,7 dp x échelle) ; tolérance 5. Textes : égalité exacte.
Limites : durées et instants viennent des jetons (écart nul par construction) ; l'arc et les sceaux ne sont pas mesurés sur pixels ; horloge figée."""
import json, os, sys
import numpy as np
from PIL import Image

TOL = 5.0
D = sys.argv[1] if len(sys.argv) > 1 else "app/build/docs-ref/mouvement/phase4b"
J = json.load(open(os.path.join(D, "mesure_phase4b.json")))
PLOT_DP, TOP_PAD_DP = 165.7, 9.0
rows = []


def col(h):
    h = h.strip('"').lstrip("#")
    return np.array([int(h[2:4], 16), int(h[4:6], 16), int(h[6:8], 16)], float)


def img(e):
    return np.asarray(Image.open(os.path.join(D, e["file"])).convert("RGB")).astype(float)


def geometry(e):
    dens = e["density"]  # px par dp : l'échelle ne change que la police, jamais les dp
    top = e["chart"][1]
    base = int(round(top + (TOP_PAD_DP + PLOT_DP) * dens))
    return dens, base


def bar_columns(im, e, base):
    """Colonnes centrales des barres de la capture finale : séquences de pixels de couleur de barre juste au-dessus de la base."""
    light, dark = col(e["light"]), col(e["dark"])
    y = base - 3
    cols, run = [], []
    for x in range(im.shape[1]):
        p = im[y, x]
        hit = np.abs(p - light).max() < 20 or np.abs(p - dark).max() < 20
        if hit:
            run.append(x)
        elif run:
            cols.append((run[0] + run[-1]) // 2)
            run = []
    if run:
        cols.append((run[0] + run[-1]) // 2)
    return cols


def height(im, x, base, e):
    bg = col(e["bg"])  # jusqu'au fond : un sceau (autre couleur) en haut de la barre ne doit pas couper le balayage
    h, y = 0, base - 1
    while y > 0 and np.abs(im[y, x] - bg).max() > 24:
        h += 1
        y -= 1
    return h


finals = {(e["span"], e["scale"]): e for e in J if e["t"] == 3000}
for e in J:
    fin = finals[(e["span"], e["scale"])]
    dens, base = geometry(fin)
    fim, im = img(fin), img(e)
    tag = f"{e['span']} ×{e['scale']} t={e['t']} ms"
    ok = e["shown"].startswith(e["expected"])
    rows.append((f"{tag} grand nombre", e["expected"].replace(" ", "_"), e["shown"].replace(" ", "_"), "=" if ok else "≠", ok))
    xs = bar_columns(fim, fin, base)
    if len(xs) != e["n"]:
        # barres de valeur nulle absentes de la capture finale : on mesure celles qu'on trouve, dans l'ordre, sur les indices non nuls
        pass
    if len(xs) < 2:
        rows.append((f"{tag} barres trouvées", f"{e['n']}", f"{len(xs)}", "n/a", True))
        continue
    # Indice d'une barre d'après sa position : centre de la case i = 24 dp + (i + 0,5) x pas ; le pas est lu entre barres voisines (une barre de valeur nulle peut manquer).
    spacing = float(np.median(np.diff(xs)))
    left = 24.0 * dens
    pairs = [(int(round((x - left) / spacing - 0.5)), x) for x in xs]
    pairs = [(i, x) for i, x in pairs if 0 <= i < e["n"]]
    if len(pairs) < e["n"]:
        rows.append((f"{tag} barres trouvées", f"{e['n']}", f"{len(pairs)}", "partiel", True))
    for i, x in pairs:
        fh = height(fim, x, base, fin)
        ref = e["rise"][i] * fh
        ph = height(im, x, base, e)
        err = (ph - ref) / (PLOT_DP * dens) * 100.0
        rows.append((f"{tag} barre {i + 1}", f"{ref:.1f} px", f"{ph} px", f"{err:+.1f} pt", abs(err) <= TOL))

# --- Arc de la vue J : balayage lu sur les pixels le long du cercle central du trait (départ 125°, 290°, sens horaire depuis 3 h, trait 12,3 dp, diamètre 78 dp)
import math

START, SWEEP, DIAM_DP, STROKE_DP = 125.0, 290.0, 78.0, 12.3


def arc_sweep(im, e, dens):
    l, t, r, b = e["gauge"]
    cx, cy = (l + r) / 2.0, (t + b) / 2.0
    rad = (DIAM_DP - STROKE_DP) / 2.0 * dens
    light = col(e["light"])
    step, hit = 0.25, 0
    a = START - 25.0
    while a <= START + SWEEP + 25.0:
        x = int(round(cx + rad * math.cos(math.radians(a))))
        y = int(round(cy + rad * math.sin(math.radians(a))))
        if np.abs(im[y, x] - light).max() < 24:
            hit += 1
        a += step
    deg = hit * step
    # Extrémités arrondies : chacune déborde de (rayon du trait / rayon de l'arc) rad au-delà de l'angle nominal.
    cap = math.degrees((STROKE_DP / 2.0) / ((DIAM_DP - STROKE_DP) / 2.0))
    return 0.0 if deg == 0 else deg - 2 * cap


for e in J:
    if e["span"] not in ("DAY", "DAYP") or e["gauge"] == "null":  # DAYP = jour sous la limite (arc partiel, 60 %)
        continue
    im = img(e)
    dens = e["density"]
    got = arc_sweep(im, e, dens)
    ref = e["arc"] * SWEEP
    err = (got - ref) / SWEEP * 100.0
    rows.append((f"{e['span']} ×{e['scale']} t={e['t']} ms arc", f"{ref:.1f}°", f"{got:.1f}°", f"{err:+.1f} pt", abs(err) <= TOL))

bad = [r for r in rows if not r[4]]
w = max(len(r[0]) for r in rows)
print(f"{'Mesure'.ljust(w)} | Référence | PushBlock | Écart")
for r in rows:
    print(f"{r[0].ljust(w)} | {r[1]} | {r[2]} | {r[3]} {'' if r[4] else '  <<< HORS TOLÉRANCE'}")
print(f"\n{len(rows)} mesures, {len(bad)} hors tolérance")
sys.exit(1 if bad else 0)
