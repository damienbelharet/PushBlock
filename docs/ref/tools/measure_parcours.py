#!/usr/bin/env python3
"""Tableau de mesures « Référence / PushBlock / écart » de l'onglet Parcours (docs/PLAN_parcours.md §3.7).

usage : python3 -I docs/ref/tools/measure_parcours.py [capture_pushblock.png] [measures.json] [x0,x1,y0,y1 du libellé du niveau courant]
        (défaut : captures et mesures JVM de app/build/outputs/roborazzi/parcours/, à ×1,3)

Références : docs/ref/liftoff/02_carte_levels.jpeg (forme de niveau de l'en-tête, ±5 % de la largeur d'écran) et
docs/ref/parcours/01-03 (défauts de l'ancien écran, mesurés sur les captures du téléphone). Le côté PushBlock vient d'une capture JVM
(Robolectric, 1344 px de large, 3 px/dp, ×1,3) tant qu'aucune capture du téléphone n'est fournie : l'argument 1 la remplace.
Aucun nombre n'est lu à l'œil : tout est détecté par couleur ou par profil de pixels.
"""
import json
import os
import sys
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
REF = os.path.join(HERE, "..")
OUT = os.path.join(HERE, "..", "..", "..", "app", "build", "outputs", "roborazzi", "parcours")


def load(p):
    return np.asarray(Image.open(p).convert("RGB")).astype(int)


def bbox(mask):
    ys, xs = np.nonzero(mask)
    return int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1


def bands(mask_rows, gap=8):
    """Nombre de groupes de lignes (texte) séparés par au moins `gap` lignes vides."""
    idx = np.flatnonzero(mask_rows)
    if not len(idx):
        return 0
    return 1 + int(np.sum(np.diff(idx) > gap))


def liftoff_hexagon_ratio():
    im = load(os.path.join(REF, "liftoff", "02_carte_levels.jpeg"))
    r, g, b = im[..., 0], im[..., 1], im[..., 2]
    blue = (b > 200) & (r < 130) & (g > 130) & (g < 210)  # contour bleu de l'hexagone « 39 »
    x0, y0, x1, y1 = bbox(blue[1100:1350, :220])
    w = x1 - x0
    return w / im.shape[1], w, im.shape[1]


def pushblock_header_shape_ratio(path):
    im = load(path)
    r, g, b = im[..., 0], im[..., 1], im[..., 2]
    teal = (abs(r - 0x43) < 14) & (abs(g - 0xDC) < 14) & (abs(b - 0xD0) < 14)  # cookie teal de l'en-tête (haut gauche)
    x0, y0, x1, y1 = bbox(teal[:460, :280])  # à gauche de la barre d'XP (qui commence après) ; assez haut pour la barre d'état du téléphone
    w = x1 - x0
    return w / im.shape[1], w, im.shape[1]


def ref_label_lines():
    """Lignes du libellé « Niveau 3 / 170 / 250 / pompes » de docs/ref/parcours/01 (zone à gauche du nœud courant)."""
    im = load(os.path.join(REF, "parcours", "01_niveau_courant.jpeg"))
    s = im.shape[1] / 897.0  # coordonnées relevées sur la capture affichée à 897 px de large
    gray = im.sum(-1) / 3
    x0, x1, y0, y1 = int(270 * s), int(455 * s), int(1520 * s), int(1715 * s)
    return bands((gray[y0:y1, x0:x1] > 150).any(axis=1)), im.shape[1]


def ref_text_beside_validated():
    """Pixels de texte à droite des deux nœuds validés (coches) de docs/ref/parcours/02 : le libellé qu'ils n'ont pas."""
    im = load(os.path.join(REF, "parcours", "02_bas_valides.jpeg"))
    s = im.shape[1] / 897.0
    gray = im.sum(-1) / 3
    total = 0
    for cy in (1015, 1540):  # ordonnées (affichées) des deux nœuds validés
        zone = gray[int((cy - 40) * s):int((cy + 40) * s), int(360 * s):int(700 * s)]
        total += int((zone > 150).sum())
    return total


def ref_cut_transition():
    """Longueur (px) de la transition où le chemin apparaît sous le sous-titre dans docs/ref/parcours/02 : coupe franche si <= 2 px."""
    im = load(os.path.join(REF, "parcours", "02_bas_valides.jpeg"))
    s = im.shape[1] / 897.0
    r, g, b = im[..., 0], im[..., 1], im[..., 2]
    teal = (g > 190) & (b > 180) & (r < 160)  # trait plein teal
    zone = teal[int(330 * s):int(420 * s), int(400 * s):int(720 * s)].sum(axis=1).astype(float)
    if zone.max() == 0:
        return None
    nz = zone[zone > 0]
    lo, hi = np.median(nz) * 0.1, np.median(nz) * 0.9
    first = int(np.argmax(zone > lo))
    full = int(np.argmax(zone > hi))
    return max(full - first, 0)


def label_lines(path, box):
    """Lignes de texte du libellé du niveau courant sur la capture PushBlock, dans la zone « x0,x1,y0,y1 » (px) : compte des bandes de texte clair."""
    x0, x1, y0, y1 = (int(v) for v in box.split(","))
    gray = load(path).sum(-1) / 3
    return bands((gray[y0:y1, x0:x1] > 150).any(axis=1))


def row(label, ref, pb, delta, verdict):
    return f"| {label} | {ref} | {pb} | {delta} | {verdict} |"


def pct(a, b):
    return f"{(b - a) / a * 100:+.1f} %"


def main():
    cap = sys.argv[1] if len(sys.argv) > 1 else os.path.join(OUT, "L3_x1_3.png")
    mj = sys.argv[2] if len(sys.argv) > 2 else os.path.join(OUT, "measures_x1_3.json")
    m = json.load(open(mj))
    print(f"Capture PushBlock : {os.path.relpath(cap)} ({'téléphone' if 'roborazzi' not in cap else 'JVM'}) · mesures : {os.path.relpath(mj)}\n")
    print("| Mesure | Référence | PushBlock | Écart | ±5 % |")
    print("|---|---|---|---|---|")

    rr, rw, rW = liftoff_hexagon_ratio()
    pr, pw, pW = pushblock_header_shape_ratio(cap)
    d = (pr - rr) / rr * 100
    print(row("Forme de niveau de l'en-tête / largeur d'écran (Liftoff 02)", f"{rr:.4f} ({rw} / {rW} px)", f"{pr:.4f} ({pw} / {pW} px)", f"{d:+.1f} %", "OK" if abs(d) <= 5 else "HORS TOLÉRANCE"))

    lines, _ = ref_label_lines()
    ours = label_lines(cap, sys.argv[3]) if len(sys.argv) > 3 else m["currentTitleLines"] + m["currentLineLines"]
    print(row("Lignes du libellé du niveau courant à ×1,3 (parcours 01)", f"{lines}", f"{ours}", f"{ours - lines:+d}", "défaut corrigé" if ours < lines else "pas corrigé"))

    ref_w = 150 * 3  # NODE_TEXT_WIDTH = 150 dp de l'ancien code, à 3 px/dp
    print(row("Largeur de la colonne de libellé / largeur d'écran (parcours 01)", f"{ref_w / 1344:.3f} (150 dp fixes)", f"{m['minLabelWidthPx'] / m['widthPx']:.3f} (min), {m['maxLabelWidthPx'] / m['widthPx']:.3f} (max)", pct(ref_w / 1344, m["minLabelWidthPx"] / m["widthPx"]), "espace réellement disponible"))

    px = ref_text_beside_validated()
    print(row("Libellés des nœuds validés (parcours 02)", f"0 / 2 ({px} px de texte à côté des coches)", f"{m['obtainedRowsWithLabel']} / {m['obtainedRows']}", "", "défaut corrigé" if m["obtainedRowsWithLabel"] == m["obtainedRows"] and px < 50 else "pas corrigé"))

    cut = ref_cut_transition()
    print(row("Fondu sous l'en-tête (parcours 02, 03)", f"{cut} px (coupe franche)" if cut is not None else "n/a", f"{m['fadePx']} px", "", "défaut corrigé" if cut is not None and cut <= 2 and m["fadePx"] > 24 else "à vérifier"))

    gap = m["listTopPx"] - m["headerBottomPx"]
    print(row("Écart en-tête / début de la liste (parcours 02)", "0 px (liste sous le sous-titre)", f"{gap} px", "", "séparation nette"))


if __name__ == "__main__":
    main()
