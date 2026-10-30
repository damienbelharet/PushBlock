"""Mesures d'un écran détail (clone d'Energy Burned) sur une capture 1344x2992 à 480 dpi (3 px = 1 dp, font_scale 1,3).
Même détection pour la référence Health et pour PushBlock, puis tableau Référence / PushBlock / écart.
usage: python3 -I measure_detail.py ref.png [--seal #RRGGBB] [--light #RRGGBB]   -> JSON des mesures (px)
       python3 -I measure_detail.py --cmp ref.png pb.png [--pbseal #RRGGBB] [--pblight #RRGGBB]  -> tableau
Les hauteurs de texte sont « haut d'encre → ligne de base » (médiane sur les glyphes pour les minuscules)."""
import sys, json, numpy as np
sys.path.insert(0, __file__.rsplit('/', 1)[0])
from measure_chart import load, runs, hexc, mode, radius

CARD = np.array([30, 31, 32])
BG_DEFAULT = None


def ink(a, bg, x0, x1, y0, y1, thr=120):
    return np.abs(a[y0:y1, x0:x1] - bg).sum(-1) > thr


def glyphs(m, x0, y0):
    out = []
    for s, e in runs(m.any(0)):
        r = runs(m[:, s:e + 1].any(1))
        out.append((x0 + s, x0 + e, y0 + r[0][0], y0 + r[-1][1]))
    return out


def text_line(a, bg, x0, x1, y0, y1, thr=120, gap=14):
    """Glyphes d'une ligne : (x0,x1,top,bottom) ; baseline = mode des bas ; haut = min des hauts."""
    m = ink(a, bg, x0, x1, y0, y1, thr)
    g = glyphs(m, x0, y0)
    if not g:
        return None
    bots = np.array([b for _, _, _, b in g]); tops = np.array([t for _, _, t, _ in g])
    base = int(np.bincount(bots - bots.min()).argmax() + bots.min())
    heights = np.array([base - t + 1 for t in tops])
    return dict(x0=g[0][0], x1=g[-1][1], top=int(tops.min()), base=base, ink_h=int(base - tops.min() + 1),
                med_h=float(np.median(heights)), n=len(g))


def band_rows(a, bg, x0, x1, y0, y1, thr=120):
    return [(s + y0, e + y0) for s, e in runs(ink(a, bg, x0, x1, y0, y1, thr).any(1))]


def measure(path, seal=None, light=None):
    a = load(path); H, W, _ = a.shape; bg = a[1200, 5]; R = {"bg": hexc(bg)}
    # --- sélecteur : segments sur la ligne y = 415
    segs = [(s, e) for s, e in runs(np.abs(a[415] - bg).sum(-1) > 12) if e - s > 60]
    R["sel_n"] = len(segs)
    if len(segs) == 5:
        col = a[:, segs[2][0] + 20]; ys = runs(np.abs(col[300:520] - bg).sum(-1) > 12)
        R["sel_top"] = ys[0][0] + 300; R["sel_h"] = ys[-1][1] - ys[0][0] + 1
        R["sel_seg_w"] = float(np.mean([e - s + 1 for s, e in segs])); R["sel_gap"] = float(np.mean([segs[i + 1][0] - segs[i][1] - 1 for i in range(4)]))
        R["sel_x0"] = segs[0][0]; R["sel_x1"] = segs[-1][1]
        cols = [a[R["sel_top"] + R["sel_h"] // 2, s + 8] for s, e in segs]
        act = max(range(5), key=lambda i: int(cols[i].sum())); R["sel_active_col"] = hexc(cols[act]); R["sel_inactive_col"] = hexc(cols[2 if act != 2 else 1])
        m_in = np.abs(a - cols[2 if act != 2 else 1]).sum(-1) < 6
        i = 2 if act != 2 else 1
        R["sel_inner_radius"] = radius(m_in, segs[i][0], R["sel_top"], segs[i][0] + 120, R["sel_top"] + 120)
        m_act = np.abs(a - cols[act]).sum(-1) < 6
        R["sel_active_radius"] = radius(m_act, segs[act][0], R["sel_top"], segs[act][0] + 120, R["sel_top"] + 120)
        # libellé du segment « M » (3e) : cap
        s2 = segs[2]; sub = np.abs(a[R["sel_top"] + 8:R["sel_top"] + R["sel_h"] - 8, s2[0] + 40:s2[1] - 40] - cols[2]).sum(-1) > 150
        r = runs(sub.any(1)); R["sel_label_cap"] = r[-1][1] - r[0][0] + 1 if r else None
    # --- en-tête : titre (x > 150) et flèche
    t = text_line(a, bg, 150, 700, 150, 330)
    if t: R["title_top"] = t["top"]; R["title_base"] = t["base"]; R["title_cap"] = t["ink_h"]; R["title_x0"] = t["x0"]
    ar = band_rows(a, bg, 40, 130, 150, 330, 200)
    if ar: R["arrow_top"] = ar[0][0]; R["arrow_h"] = ar[-1][1] - ar[0][0] + 1
    # --- boutons ‹ › ↺
    bx = [(s + 850, e + 850) for s, e in runs((np.abs(a[540:600, 850:] - bg).sum(-1) > 12).any(0)) if e - s > 40]
    R["nav_n"] = len(bx)
    if len(bx) == 3:
        yy = runs(np.abs(a[480:700, bx[0][0] + 40] - bg).sum(-1) > 12)
        R["nav_top"] = yy[0][0] + 480; R["nav_h"] = yy[-1][1] - yy[0][0] + 1
        R["nav_w"] = bx[0][1] - bx[0][0] + 1; R["nav_gap"] = bx[1][0] - bx[0][1] - 1; R["nav_x1"] = bx[2][1]
        m_nav = np.abs(a - CARD).sum(-1) < 6
        R["nav_radius"] = radius(m_nav, bx[0][0], R["nav_top"], bx[0][0] + 96, R["nav_top"] + 120)
    # --- ligne période : texte à gauche
    p = text_line(a, bg, 60, 700, 520, 650)
    if p: R["period_base"] = p["base"]; R["period_ink"] = p["ink_h"]; R["period_x0"] = p["x0"]
    # --- grand chiffre (y 700..870) : on prend la ligne contenant les grands chiffres
    big = text_line(a, bg, 60, 700, 700, 870)
    if big: R["big_base"] = big["base"]; R["big_ink"] = big["ink_h"]
    return R, a, bg


def chart_and_list(a, bg, R, seal=None, light=None):
    H, W, _ = a.shape
    # axe Y : étiquettes dans x >= 1150
    # les graduations sont en gris #C6C6C6 (ou ton clair pour l'objectif) : masque par couleur pour ne pas confondre avec la dernière barre
    gray = np.abs(a - np.array([198, 198, 198])).sum(-1) < 90
    rows = [(s_ + 1050, e_ + 1050) for s_, e_ in runs(gray[1050:1618, 1168:1335].any(1))]
    rows = [r for r in rows if r[1] - r[0] > 12]
    ax = []
    for s, e in rows:
        sub = ink(a, bg, 1175, 1335, s, e + 1, 150); xs = runs(sub.any(0))
        r = text_line(a, bg, 1175, 1335, s - 2, e + 3, 150)
        g1 = glyphs(ink(a, bg, 1175, 1335, s - 2, e + 3, 150), 1175, s - 2)[0]
        ax.append(dict(y0=s, y1=e, cx=(r["top"] + r["base"]) / 2 if r else (s + e) / 2, h=r["ink_h"] if r else e - s + 1, x0=xs[0][0] + 1175, x1=xs[-1][1] + 1175,
                       base=r["base"] if r else e, g1=g1[3] - g1[2] + 1, col=hexc(mode(a[s:e + 1, 1175:1335][sub]))))
    R["axis_n"] = len(ax)
    if ax:
        R["axis_x0"] = ax[0]["x0"]; R["axis_right"] = max(x["x1"] for x in ax); R["axis_first_glyph_h"] = ax[0]["g1"]
        R["axis_top_cy"] = ax[0]["cx"]; R["axis_zero_cy"] = (rows[-1][0] + rows[-1][1]) / 2  # « 0 » / « 0h » : pas de jambage
        R["plot_h"] = (rows[-1][0] + rows[-1][1]) / 2 - ax[0]["cx"]
        R["axis_colors"] = [x["col"] for x in ax]
    if len(ax) >= 2:
        z = ax[-1]; zc = int(z["cx"]); gz = glyphs(ink(a, bg, 1175, 1335, zc - 22, zc + 22, 150), 1175, zc - 22)[0]
        R["axis_zero_glyph_h"] = gz[3] - gz[2] + 1
    # barres : balayage à (base - 70) ; base = centre de la graduation 0 + ~0
    base = int(round(R.get("axis_zero_cy", 1595)))
    nb = np.abs(a - bg).sum(-1) > 60
    y = base - 70
    rr = [(s + 40, e + 40, e - s + 1) for s, e in runs(nb[y, 40:1190])]
    rr = [r for r in rr if r[2] > 6]
    R["bars_n"] = len(rr)
    if rr:
        R["bar_w"] = float(np.median([w for _, _, w in rr]))
        if len(rr) > 1: R["bar_pitch"] = float(np.median(np.diff([(s + e) / 2 for s, e, _ in rr])))
        R["bar_x0"] = rr[0][0]
        tops = []
        for s, e, _ in rr:
            c = (s + e) // 2; col = runs(nb[1000:base + 10, c]); tops.append(col[0][0] + 1000 if col else None)
        R["bar_top_min"] = min(t for t in tops if t)
        R["bar_cols"] = sorted(set(hexc(a[y, (s + e) // 2]) for s, e, _ in rr))
    # ligne d'objectif : dans un espace entre deux barres
    if len(rr) > 1:
        gx = (rr[0][1] + rr[1][0]) // 2
        y0g = int(R.get('axis_top_cy', 1100)) - 10
        col = a[y0g:base - 5, gx]; segs = runs(np.abs(col - bg).sum(-1) > 25)
        R["goal_line"] = [(s + y0g, e - s + 1, hexc(col[(s + e) // 2])) for s, e in segs]
        if len(segs) == 1: R["goal_line_y"] = segs[0][0] + y0g + (segs[0][1] - segs[0][0] + 1) / 2; R["goal_line_t"] = segs[0][1] - segs[0][0] + 1
    # graduations X (traits) et libellés : sous la base
    lab = text_line(a, bg, 60, 1190, base + 30, base + 100, 120)
    if lab: R["xlabel_base"] = lab["base"]; R["xlabel_h"] = lab["ink_h"]; R["xlabel_med"] = lab["med_h"]
    tk = band_rows(a, bg, 60, 1190, base + 10, base + 40, 60)
    if tk: R["tick_y0"] = tk[0][0]; R["tick_len"] = tk[0][1] - tk[0][0] + 1
    # sceau
    if seal:
        sc = np.array([int(seal[i:i + 2], 16) for i in (1, 3, 5)])
        m = np.abs(a[900:base] - sc).sum(-1) < 40
        for s, e, _ in rr:
            sub = m[:, s:e + 1]
            if sub.sum() > 300:
                ys = runs(sub.any(1)); xs = runs(sub.any(0))
                R["seal_d"] = max(ys[-1][1] - ys[0][0] + 1, xs[-1][1] - xs[0][0] + 1)
                tt = runs(nb[900:base + 10, (s + e) // 2])[0][0] + 900
                R["seal_inset_top"] = ys[0][0] + 900 - tt; R["bar_minus_seal"] = (e - s + 1) - R["seal_d"]; break
    # liste : lignes (fond carte) à x = 700 sous le graphique
    col = a[:, 700]; isc = np.abs(col - CARD).sum(-1) < 6
    rws = [(s, e) for s, e in runs(isc) if e - s > 150 and s > base + 40]
    R["rows"] = [(s, e - s + 1) for s, e in rws][:8]
    if rws:
        R["row_h"] = float(np.median([e - s + 1 for s, e in rws[1:-1]])) if len(rws) > 2 else rws[0][1] - rws[0][0] + 1
        R["row_gap"] = rws[1][0] - rws[0][1] - 1 if len(rws) > 1 else None
        m = np.abs(a - CARD).sum(-1) < 6
        R["row1_top_radius"] = radius(m, 48, rws[0][0], 400, rws[0][0] + 240)
        if len(rws) > 2:
            R["row2_top_radius"] = radius(m, 48, rws[1][0], 400, rws[1][0] + 200)
        r1 = text_line(a, CARD, 110, 520, rws[0][0] + 5, rws[0][1] - 5, 200)
        if r1: R["row_label_ink"] = r1["ink_h"]; R["row_label_x0"] = r1["x0"]
        v1 = text_line(a, CARD, 900, 1262, rws[0][0] + 5, rws[0][1] - 5, 200)
        if v1: R["row_value_ink"] = v1["ink_h"]; R["row_value_x1"] = v1["x1"]
        R["list_first_row_top"] = rws[0][0]
    return R


def full(path, seal=None, light=None):
    R, a, bg = measure(path)
    return chart_and_list(a, bg, R, seal, light)


if __name__ == "__main__":
    if sys.argv[1] == "--cmp":
        ref = full(sys.argv[2], sys.argv[sys.argv.index("--seal") + 1] if "--seal" in sys.argv else None)
        pb = full(sys.argv[3], sys.argv[sys.argv.index("--pbseal") + 1] if "--pbseal" in sys.argv else None)
        print(f'{"mesure":24s} {"Référence":>22s} {"PushBlock":>22s} {"écart %":>8s}')
        for k, v in ref.items():
            w = pb.get(k)
            if isinstance(v, (int, float)) and isinstance(w, (int, float)):
                d = 100 * (w - v) / (abs(v) or 1); flag = " <<" if abs(d) > 5 and abs(w - v) > 2 else ""
                print(f"{k:24s} {v:22.1f} {w:22.1f} {d:8.1f}{flag}")
            else:
                print(f"{k:24s} {str(v)[:22]:>22s} {str(w)[:22]:>22s}")
    else:
        print(json.dumps(full(sys.argv[1], sys.argv[sys.argv.index("--seal") + 1] if "--seal" in sys.argv else None), default=str, indent=1))
