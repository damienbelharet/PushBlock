#!/usr/bin/env python3
"""Mesures « Maquette / PushBlock / écart » de l'onglet Parcours « voie à rail » (docs/PLAN_parcours.md §3quater.9).

usage : python3 -I docs/ref/tools/measure_parcours.py capture_pushblock.png [--heights]
        Compare la capture à docs/ref/parcours/maquette/maquette_D3_bleu.png, tout est normalisé par la LARGEUR de l'image (la maquette
        fait 351 px de large pour 412 dp, la capture du Pixel 8 Pro 1344 px pour 448 dp). Tolérance ±5 %.
        --heights : inclut les hauteurs de cartes ; à utiliser sur une capture JVM à ×1,0 (hauteurs minimales : à ×1,3 le texte réel, plus grand que
        celui de la maquette, peut dépasser le minimum, ce qui n'est pas un écart de mise en page).

Tout est détecté par couleur (composantes connectées des fonds de cartes #1E1F20 / #1A1B1C / #284777 et de l'accent #A8C7FA du rail) :
aucun nombre n'est lu à l'œil.
"""
import os
import sys
import numpy as np
from PIL import Image
from scipy import ndimage as ndi

HERE = os.path.dirname(os.path.abspath(__file__))
MOCKUP = os.path.join(HERE, "..", "parcours", "maquette", "maquette_D3_bleu.png")

ACCENT = (0xA8, 0xC7, 0xFA)
PROGRESS = (0x28, 0x47, 0x77)
REACHED = (0x1E, 0x1F, 0x20)
UPCOMING = (0x1A, 0x1B, 0x1C)

# Dimensions nominales de la maquette (dp / 412), pour choisir la bonne composante dans chaque image (fenêtre de ±15 %).
NOMINAL = {
    "level_reached": (REACHED, 316 / 412, 52 / 412),
    "level_upcoming": (UPCOMING, 316 / 412, 52 / 412),
    "progress": (PROGRESS, 316 / 412, 104 / 412),
    "reward": ((UPCOMING, REACHED), 316 / 412, 88 / 412),
    "banner": (REACHED, 380 / 412, 84 / 412),
}


def load(p):
    return np.asarray(Image.open(p).convert("RGB")).astype(int)


def near(im, c, tol=8):
    return np.abs(im - np.array(c)).sum(-1) <= tol


def components(mask, min_area=40):
    lab, n = ndi.label(mask)
    out = []
    for i, sl in enumerate(ndi.find_objects(lab)):
        if sl is None:
            continue
        h = sl[0].stop - sl[0].start
        w = sl[1].stop - sl[1].start
        area = int((lab[sl] == i + 1).sum())
        if area >= min_area:
            out.append((sl[1].start, sl[0].start, w, h, area))
    return out


def pick(im, color, wn, hn, win=0.15):
    """Composante de [color] (une couleur ou plusieurs) dont (largeur, hauteur) / largeur d'image est la plus proche de (wn, hn), dans la fenêtre ±win ; None sinon."""
    W = im.shape[1]
    best, score = None, 1e9
    for col in (color if isinstance(color[0], tuple) else (color,)):
        for x, y, w, h, area in components(near(im, col)):
            if abs(w / W - wn) > wn * win or abs(h / W - hn) > hn * win * 2:
                continue
            d = abs(w / W - wn) / wn + abs(h / W - hn) / hn
            if d < score:
                best, score = (x, y, w, h), d
    return best


def rail(im):
    """(x gauche, largeur) du remplissage du rail : colonnes d'accent les plus fournies (hors repère et forme d'en-tête)."""
    col = near(im, ACCENT).sum(axis=0)
    cols = np.flatnonzero(col >= max(col.max() * 0.6, 40))
    if not len(cols):
        return None
    runs, s, p = [], cols[0], cols[0]
    for c in cols[1:]:
        if c != p + 1:
            runs.append((s, p))
            s = c
        p = c
    runs.append((s, p))
    s, e = max(runs, key=lambda r: r[1] - r[0])
    return int(s), int(e - s + 1)


def header_shape(im):
    """Largeur de la forme du rang dans l'en-tête : composante d'accent de forme à peu près carrée la plus grande dans le haut de l'image."""
    top = near(im, ACCENT)[: int(im.shape[0] * 0.30)]
    cand = [(w, h, a) for x, y, w, h, a in components(top, 200) if 0.8 <= w / h <= 1.25 and x < im.shape[1] * 0.4]
    return max(cand, key=lambda c: c[2])[0] if cand else None


def chip_height(im):
    """Hauteur de la puce « Récompense » : composante #1E1F20 large et basse dans le haut de l'image."""
    W = im.shape[1]
    c = [h for x, y, w, h, a in components(near(im, REACHED), 200) if y < im.shape[0] * 0.25 and 0.2 * W < w < 0.7 * W and h < 0.15 * W]
    return min(c) if c else None


def measure(path):
    im = load(path)
    W = im.shape[1]
    m = {}
    r = rail(im)
    if r:
        m["rail_center"], m["rail_w"] = (r[0] + r[1] / 2) / W, r[1] / W
    for key, (color, wn, hn) in NOMINAL.items():
        c = pick(im, color, wn, hn)
        if c:
            m[key + "_h"] = c[3] / W
            m[key + "_w"] = c[2] / W
            m[key + "_x"] = c[0] / W
            m[key + "_right_margin"] = (W - c[0] - c[2]) / W
    if "rail_center" in m and "progress_x" in m:
        m["rail_to_cards"] = m["progress_x"] - m["rail_center"]
    hs = header_shape(im)
    if hs:
        m["header_shape"] = hs / W
    ch = chip_height(im)
    if ch:
        m["chip_h"] = ch / W
    return m


# Note : le PNG de la maquette est rogné d'environ 4 px à gauche (les positions absolues x ne sont donc pas comparables) ; on compare les distances
# relatives (centre du rail → bord des cartes, marge droite) et les tailles. La hauteur de la bannière du haut n'est pas comparable non plus : le
# fondu du haut du PNG (masque de 28 px) en rogne le début.
ROWS = [
    ("Rail : largeur", "rail_w", False),
    ("Centre du rail → bord gauche des cartes", "rail_to_cards", False),
    ("Marge droite des cartes", "progress_right_margin", False),
    ("Cartes : largeur (carte de progression)", "progress_w", False),
    ("Bannière de rang : largeur", "banner_w", False),
    ("Forme du rang de l'en-tête : largeur", "header_shape", False),
    ("Niveau atteint : hauteur", "level_reached_h", True),
    ("Niveau à venir : hauteur", "level_upcoming_h", True),
    ("Carte de progression : hauteur", "progress_h", True),
    ("Récompense : hauteur", "reward_h", True),
    ("Puce : hauteur", "chip_h", True),
]


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return
    cap = sys.argv[1]
    heights = "--heights" in sys.argv
    ref, pb = measure(MOCKUP), measure(cap)
    print(f"Capture PushBlock : {os.path.relpath(cap)} ; référence : maquette_D3_bleu.png (351 px) ; tout normalisé par la largeur d'image\n")
    print("| Mesure | Maquette | PushBlock | Écart | ±5 % |")
    print("|---|---|---|---|---|")
    for label, key, is_height in ROWS:
        if is_height and not heights:
            continue
        a, b = ref.get(key), pb.get(key)
        if a is None or b is None:
            print(f"| {label} | {'—' if a is None else f'{a:.4f}'} | {'—' if b is None else f'{b:.4f}'} | | non détectée |")
            continue
        d = (b - a) / a * 100
        print(f"| {label} | {a:.4f} | {b:.4f} | {d:+.1f} % | {'OK' if abs(d) <= 5 else 'HORS TOLÉRANCE'} |")


if __name__ == "__main__":
    main()
