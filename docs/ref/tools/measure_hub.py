"""Mesures d'une carte pleine largeur du hub (clone des cartes de Fitness) sur une capture 1344x2992 à 480 dpi (3 px = 1 dp, font_scale 1,3).
Même détection pour la référence (fitness_5 « Energy burned », fitness_6 « Steps ») et pour PushBlock.
usage: python3 -I measure_hub.py image y_haut_carte [--seal #RRGGBB]      -> mesures (px, relatives au haut de la carte)
       python3 -I measure_hub.py --cmp ref.png y_ref pb.png y_pb [--seal #ref --pbseal #pb]
Le haut de la carte est donné ; le bas est détecté (colonne x = 700, fond de carte #1E1F20)."""
import sys, numpy as np
sys.path.insert(0, __file__.rsplit('/', 1)[0])
from measure_chart import load, runs, hexc, mode, radius
from measure_detail import ink, glyphs, text_line, band_rows

CARD = np.array([30, 31, 32])


def measure(path, top, seal=None):
    a = load(path); W = a.shape[1]; R = {}
    cm = np.abs(a - CARD).sum(-1) < 6
    col = runs(cm[:, 1257]); seg = [(s, e) for s, e in col if s <= top + 3 <= e + 3 and e - s > 200]
    bot = seg[0][1] if seg else top + 460
    top = seg[0][0] if seg else top
    R["card_top"] = top; R["card_h"] = bot - top + 1
    row = runs(cm[top + 200, :]); R["card_x0"] = row[0][0]; R["card_x1"] = row[-1][1]; R["card_w"] = R["card_x1"] - R["card_x0"] + 1
    R["card_radius"] = radius(cm, R["card_x0"], top, R["card_x0"] + 200, top + 200)
    sub = a[top:bot + 1]
    # texte gauche (x < 700) : lignes
    left = text_line(a, CARD, 90, 700, top + 40, top + 120, 120)       # titre
    if left: R["title_base"] = left["base"] - top; R["title_x0"] = left["x0"] - R["card_x0"]; R["title_cap"] = left["ink_h"]
    rows = band_rows(a, CARD, 90, 700, top, bot, 120)
    R["rows_left"] = [(s - top, e - top) for s, e in rows]
    val = None
    for s, e in rows:
        if 150 < s - top < 260:
            val = text_line(a, CARD, 90, 700, s - 2, e + 4, 150)
    if val: R["value_base"] = val["base"] - top; R["value_digit_h"] = val["ink_h"]
    ctx = None
    for s, e in rows:
        if s - top > 300: ctx = text_line(a, CARD, 90, 700, s - 2, e + 4, 120)
    if ctx: R["context_base"] = ctx["base"] - top; R["context_cap"] = ctx["ink_h"]
    # graphique : colonne x >= 700
    nb = np.abs(a - CARD).sum(-1) > 40
    reg = nb[top:bot + 1, 735:W - 20]
    cols = runs(reg.any(0)); R["chart_x0"] = cols[0][0] + 735 - R["card_x0"]; R["chart_x1"] = cols[-1][1] + 735
    R["chart_w"] = cols[-1][1] - cols[0][0] + 1
    R["card_right_margin"] = R["card_x1"] - R["chart_x1"]
    # barres : balayage à la base - 8 px (on cherche la ligne de base = bas des barres)
    ys = runs(nb[top:bot + 1, 790:1245].any(1))
    # lettres : dernière bande (cap)
    let = ys[-1]; R["letters_rows"] = (let[0], let[1])
    bars_y = None
    for (s, e) in ys[:-1]:
        bars_y = (s, e)
    # base des barres : bas de la dernière bande avant les lettres
    base = ys[-2][1] if len(ys) >= 2 else None
    R["bars_base"] = base
    ybar = base - 6 if base else None
    if ybar:
        rr = [(s + 700, e + 700) for s, e in runs(nb[top + ybar, 700:W - 20]) if e - s > 8]
        R["bars_n"] = len(rr)
        if rr:
            R["bar_w"] = float(np.median([e - s + 1 for s, e in rr]))
            if len(rr) > 1: R["bar_pitch"] = float(np.median(np.diff([(s + e) / 2 for s, e in rr])))
            R["bar_x0"] = rr[0][0] - R["card_x0"]
            tops = []
            for s, e in rr:
                c = (s + e) // 2; cr = runs(nb[top:bot + 1 - 70, c]); tops.append(cr[0][0] if cr else None)
            R["bar_top_min"] = min(t for t in tops if t is not None)
            R["bar_cols"] = sorted(set(hexc(a[top + ybar, (s + e) // 2]) for s, e in rr))
            # ligne d'objectif : dans l'espace entre les deux 1res barres
            gx = (rr[0][1] + rr[1][0]) // 2
            g = runs(np.abs(a[top:bot + 1, gx] - CARD).sum(-1) > 25)
            R["goal_line"] = [(s, e - s + 1, hexc(a[top + (s + e) // 2, gx])) for s, e in g if e - s < 8 and s < base - 10]
    # disque du jour courant : gris #323636 dans la zone des lettres
    dm = np.abs(a - np.array([51, 53, 55])).sum(-1) < 14
    d = dm[top + R["letters_rows"][0] - 20: top + R["letters_rows"][1] + 20, 735:W - 20]
    if d.sum() > 300:
        yy = runs(d.any(1)); xx = runs(d.any(0))
        R["disc_d"] = max(yy[-1][1] - yy[0][0] + 1, xx[-1][1] - xx[0][0] + 1)
        R["disc_cx"] = (xx[0][0] + xx[-1][1]) / 2 + 735
        R["disc_cy"] = (yy[0][0] + yy[-1][1]) / 2 + top + R["letters_rows"][0] - 20 - top
    # sceau
    if seal:
        sc = np.array([int(seal[i:i + 2], 16) for i in (1, 3, 5)])
        m = np.abs(a[top:bot + 1, 735:W - 20] - sc).sum(-1) < 45
        from scipy import ndimage as ndi
        lab, nl = ndi.label(m)
        if nl:
            big = lab == (1 + int(np.argmax(ndi.sum(m, lab, range(1, nl + 1)))))
            m = big
        if m.sum() > 100:
            ys2 = runs(m.any(1)); xs2 = runs(m.any(0))
            R["seal_h"] = ys2[-1][1] - ys2[0][0] + 1; R["seal_w"] = xs2[-1][1] - xs2[0][0] + 1; R["seal_top"] = ys2[0][0]
    return R


if __name__ == "__main__":
    if sys.argv[1] == "--cmp":
        ref = measure(sys.argv[2], int(sys.argv[3]), sys.argv[sys.argv.index("--seal") + 1] if "--seal" in sys.argv else None)
        pb = measure(sys.argv[4], int(sys.argv[5]), sys.argv[sys.argv.index("--pbseal") + 1] if "--pbseal" in sys.argv else None)
        print(f'{"mesure":22s} {"Référence":>26s} {"PushBlock":>26s} {"écart %":>8s}')
        for k, v in ref.items():
            w = pb.get(k)
            if isinstance(v, (int, float)) and isinstance(w, (int, float)):
                d = 100 * (w - v) / (abs(v) or 1); print(f"{k:22s} {v:26.1f} {w:26.1f} {d:8.1f}{' <<' if abs(d) > 5 and abs(w - v) > 2 else ''}")
            else:
                print(f"{k:22s} {str(v)[:26]:>26s} {str(w)[:26]:>26s}")
    else:
        for k, v in measure(sys.argv[1], int(sys.argv[2]), sys.argv[sys.argv.index("--seal") + 1] if "--seal" in sys.argv else None).items(): print(k, v)
