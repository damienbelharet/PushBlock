"""Tableau Référence / PushBlock / écart (±5 %) des animations de l'Accueil (chantier Mouvement, phase 3).
usage: python3 -I docs/ref/tools/measure_accueil.py [dossier]   (défaut : app/build/docs-ref/mouvement/phase3)
Entrées (écrites par Phase3CaptureTest) : mesure_phase3.json (cadres des nœuds en px, textes de l'arbre sémantique, valeurs attendues calculées par la
chronologie PURE à l'instant t) et les captures Roborazzi (densité 3,0 px/dp).
Mesuré sur les PIXELS : arc de l'anneau (angle balayé, bouts arrondis compris), longueur du fond des tuiles, longueur des barres de « Temps restant », hauteur
des barres d'objectifs, remplissage des cercles 1-2-3, échelle du sceau (largeur relative à la capture finale de la même échelle). Lu dans l'interface : les textes
(chiffre de l'anneau, valeurs des tuiles, « N min », nombre de la flamme), comparés au texte attendu à l'image. Écart des fractions = points de pourcentage de
l'échelle complète (tolérance 5) ; textes = égalité exacte. Limites : durées et instants viennent des jetons (écart nul par construction) ; les textes sont lus dans la
sémantique, pas sur les pixels ; l'horloge est figée (pas d'images voisines)."""
import json, math, os, re, sys
import numpy as np
from PIL import Image

TOL = 5.0
D = sys.argv[1] if len(sys.argv) > 1 else "app/build/docs-ref/mouvement/phase3"  # les tests n'écrivent jamais dans docs/ref
J = json.load(open(os.path.join(D, "mesure_phase3.json")))
PX = 3.0  # px par dp (xxhdpi)
rows = []


def col(h):
    h = h.strip('"').lstrip("#")
    return np.array([int(h[2:4], 16), int(h[4:6], 16), int(h[6:8], 16)], float)


def dist(a, b):
    return float(np.abs(a - b).max())


def add(label, ref, pb, err, ok, note=""):
    rows.append((label, ref, pb, err, ok, note))


def frac_row(label, ref, pb):
    err = (pb - ref) * 100.0
    add(label, f"{ref * 100:.1f} %", f"{pb * 100:.1f} %", f"{err:+.1f} pt", abs(err) <= TOL)


def text_row(label, expected, texts):
    ok = expected in texts
    add(label, expected, expected if ok else "absent", "=" if ok else "≠", ok)


def node(e, pred):
    return [n for n in e["nodes"] if pred(n)]


def rect(n):
    return n["rect"]


def img(e):
    return np.asarray(Image.open(os.path.join(D, e["file"])).convert("RGB")).astype(float)


fin_seal = {}
for e in J:
    if e["element"] == "objectifs" and e["t"] == 3000:
        s = node(e, lambda n: n["desc"] == "Objectif atteint")
        if s:
            im = img(e)
            l, t, r, b = [int(v) for v in rect(s[0])]
            reg = im[max(0, t - 30):b + 30, max(0, l - 30):r + 30]
            m = np.abs(reg - col(e["expected"]["sealColor"])).max(axis=2) < 40
            xs = np.where(m.any(axis=0))[0]
            fin_seal[e["scale"]] = (xs.max() - xs.min() + 1) if len(xs) else 1

for e in J:
    im = img(e)
    ex = e["expected"]
    tag = f"{e['element']} ×{e['scale']} t={e['t']} ms"
    if e["element"] == "module":
        ring = node(e, lambda n: "pompes sur" in n["desc"])[0]
        l, t, r, b = rect(ring)
        d = r - l
        cx, cy = (l + r) / 2, (t + b) / 2
        stroke = 0.157 * d
        rad = d / 2 - stroke / 2
        acc, trk = col(ex["ring"]["color"]), col(ex["ring"]["track"])
        n_acc = 0
        N = 720
        for k in range(N):
            a = math.radians(90 + k * 360.0 / N)
            px = im[int(round(cy + rad * math.sin(a))), int(round(cx + rad * math.cos(a)))]
            if dist(px, acc) < dist(px, trk):
                n_acc += 1
        measured = n_acc / N * 360.0
        sweep = ex["ring"]["fraction"] * 360.0
        cap = math.degrees((stroke / 2) / rad)
        ref = 0.0 if sweep < 0.05 else min(360.0, sweep + 2 * cap)
        err = (measured - ref) / 360.0 * 100.0
        add(f"{tag} · anneau, arc balayé (bouts arrondis compris)", f"{ref:.1f}°", f"{measured:.1f}°", f"{err:+.1f} pt", abs(err) <= TOL)
        text_row(f"{tag} · anneau, chiffre", ex["ring"]["text"], e["texts"])
        tiles = sorted(node(e, lambda n: " : " in n["desc"] and n["tag"] == ""), key=lambda n: rect(n)[1])
        for i, (tn, tx) in enumerate(zip(tiles, ex["tiles"])):
            l, t, r, b = [int(v) for v in rect(tn)]
            h, w = b - t, r - l
            y = int(t + 0.93 * h)
            light, bg = col(tx["light"]), col(tx["bg"])
            x = int(l + 0.5 * h)
            boundary = None
            first = True
            while x < r:
                px = im[y, x]
                if dist(px, bg) < 12 and dist(px, light) > 12:
                    boundary = l if first else x  # fond dès le départ : rien de rempli
                    break
                if px.min() > 230:
                    break  # hors de la tuile (coin arrondi, fond blanc du test) : la clarté va jusqu'au bord
                if dist(px, bg) > 12 and dist(px, light) > 12:
                    # pixel de bord (anti-crénelage entre clair et foncé) : la frontière est ici
                    boundary = x
                    break
                first = False
                x += 1
            measured = 1.0 if boundary is None else (boundary - l) / w
            frac_row(f"{tag} · tuile {i + 1}, fond", tx["fill"], measured)
            text_row(f"{tag} · tuile {i + 1}, valeur", tx["text"], e["texts"])
    elif e["element"] == "temps_restant":
        bars = sorted(node(e, lambda n: n["tag"] == "progress_bar"), key=lambda n: rect(n)[1])
        for i, (bn, rw) in enumerate(zip(bars, ex["rows"])):
            l, t, r, b = [int(v) for v in rect(bn)]
            y = (t + b) // 2
            c, trk = col(rw["color"]), col(rw["track"])
            last = l - 1
            for x in range(l, r):
                if dist(im[y, x], c) < 12:
                    last = x
            frac_row(f"{tag} · barre {i + 1}", rw["fraction"], (last + 1 - l) / (r - l))
            text_row(f"{tag} · « N min » {i + 1}", rw["text"], e["texts"])
    elif e["element"] == "objectifs":
        bars_node = node(e, lambda n: n["desc"].startswith("lundi : "))[0]
        l, t, r, b = [int(v) for v in rect(bars_node)]
        blue, red, trk = col(ex["blue"]), col(ex["red"]), col(ex["track"])
        for i, st in enumerate(ex["states"]):
            if st not in "VF":
                continue
            x = int(l + (i * 17 + 6) * PX)
            c = blue if st == "V" else red
            hh = int(round(38 * PX))
            n = sum(1 for y in range(t, t + hh) if dist(im[y, x], c) < 12)
            frac_row(f"{tag} · barre jour {i + 1}, hauteur", ex["bars"][i], n / hh)
        circ = node(e, lambda n: n["tag"] == "goal_circles")[0]
        l, t, r, b = [int(v) for v in rect(circ)]
        for i in range(2):
            cx = int(l + (i * 46 + 19) * PX - 12 * PX)
            cy = (t + b) // 2
            px = im[cy, cx]
            v = (px - trk) @ (blue - trk) / ((blue - trk) @ (blue - trk))
            frac_row(f"{tag} · cercle {i + 1}, remplissage", ex["circles"][i], float(np.clip(v, 0, 1)))
        s = node(e, lambda n: n["desc"] == "Objectif atteint")
        if s:
            l, t, r, b = [int(v) for v in rect(s[0])]
            reg = im[max(0, t - 30):b + 30, max(0, l - 30):r + 30]
            m = np.abs(reg - col(ex["sealColor"])).max(axis=2) < 40
            xs = np.where(m.any(axis=0))[0]
            w = (xs.max() - xs.min() + 1) if len(xs) else 0
            ref_w = fin_seal.get(e["scale"], 1)
            # La courbe Pop dépasse 1 : on compare à l'échelle attendue (largeur à t / largeur finale), bornée à la précision du pixel.
            frac_row(f"{tag} · sceau, échelle", min(ex["seal"], 1.5) / 1.5, (w / ref_w) / 1.5)
    elif e["element"] == "rangee_haut":
        text_row(f"{tag} · nombre de la flamme", ex["flame"]["text"], e["texts"])

print(f"{'Mesure':<86} {'Référence':>12} {'PushBlock':>12} {'Écart':>10}  OK")
bad = 0
for label, ref, pb, err, ok, note in rows:
    bad += 0 if ok else 1
    print(f"{label:<86} {ref:>12} {pb:>12} {err:>10}  {'oui' if ok else 'NON'}")
print(f"\n{len(rows)} mesures, {bad} hors tolérance (±{TOL:.0f} pt ; textes exacts).")
