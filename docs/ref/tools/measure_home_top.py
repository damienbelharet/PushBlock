"""Mesure la rangée du haut de l'Accueil : référence Liftoff (06_rangee_haut.png) et captures Roborazzi de PushBlock.
usage: python3 -I measure_home_top.py ref  docs/ref/liftoff/06_rangee_haut.png
       python3 -I measure_home_top.py pb   capture.png [--scale 1.3] [--below | --right]
       python3 -I measure_home_top.py table ref.png pb_x1_0.png [--below | --right]     -> tableau Référence / PushBlock / écart (±5 %)
Tout est mesuré sur les pixels (segmentation par couleur, composantes connexes) puis ramené en dp : 1 px = 448 / largeur_image dp
(la capture Roborazzi xxhdpi fait 1344 px pour 448 dp, comme la référence Liftoff : 1 px = 1/3 dp)."""
import sys, json
import numpy as np
from PIL import Image
from scipy import ndimage as ndi

REF_DP_WIDTH = 448.0
TOL = 5.0  # % toléré
SERIE_SCALE = 1.15  # décision de design (HomeTopRowDims.SerieScale) : flamme et nombre = Liftoff × 1,15

def load(p): return np.asarray(Image.open(p).convert("RGB")).astype(int)
def dist(a, c): return np.abs(a - np.array(c)).sum(-1)
def lum(a): return 0.299 * a[..., 0] + 0.587 * a[..., 1] + 0.114 * a[..., 2]

def bbox(m):
    ys, xs = np.flatnonzero(m.any(1)), np.flatnonzero(m.any(0))
    return int(xs[0]), int(ys[0]), int(xs[-1]) + 1, int(ys[-1]) + 1  # x0, y0, x1, y1 (fin exclue)

def biggest(m, minarea=4, join=0):
    """Plus grande composante connexe de m ; join = px de dilatation pour relier des pixels séparés par un bord anti-crénelé
    (le résultat reste borné aux pixels de m)."""
    mm = ndi.binary_dilation(m, iterations=join) if join else m
    lab, k = ndi.label(mm)
    if not k: return None
    ar = ndi.sum(m, lab, range(1, k + 1))
    i = int(np.argmax(ar)) + 1
    return ((lab == i) & m) if ar[i - 1] >= minarea else None

def runs(cols, gap):
    idx = np.flatnonzero(cols)
    if not len(idx): return []
    out, s, p = [], idx[0], idx[0]
    for c in idx[1:]:
        if c - p > gap: out.append((int(s), int(p) + 1)); s = c
        p = c
    out.append((int(s), int(p) + 1)); return out

# ---------------------------------------------------------------- référence Liftoff
def measure_ref(path):
    im = load(path); h, w, _ = im.shape
    k = REF_DP_WIDTH / w
    bg = im[160, w // 2]                      # fond uni sous la barre d'état
    band = np.zeros(im.shape[:2], bool); band[180:330] = True
    m = (dist(im, bg) > 60) & band
    r = runs(m.any(0), 12)                    # [avatar+barre, flamme, nombre, monde, nombre, cloche]
    (a0, a1), (f0, f1), (n0, n1) = r[0], r[1], r[2]
    def vb(x0, x1):
        sub = m[:, x0:x1]; ys = np.flatnonzero(sub.any(1)); return int(ys[0]), int(ys[-1]) + 1
    fy = vb(f0, f1); ny = vb(n0, n1); ay = vb(a0, a1)
    return {
        "image_px": [w, h], "dp_par_px": k,
        "badge_fin_px": a1, "flamme_gauche_px": f0,
        "espace_badge_flamme_dp": (f0 - a1) * k,
        "flamme_larg_dp": (f1 - f0) * k, "flamme_haut_dp": (fy[1] - fy[0]) * k,
        "flamme_nombre_dp": (n0 - f1) * k,
        "nombre_larg_dp": (n1 - n0) * k, "nombre_haut_dp": (ny[1] - ny[0]) * k,
        "avatar_haut_dp": (ay[1] - ay[0]) * k,
    }

# ---------------------------------------------------------------- captures PushBlock
BG = (19, 19, 20)           # PbColors.Background
BAR_TRACK = (0x2A, 0x2B, 0x2C)
BAR_FILL = (0xA8, 0xC7, 0xFA)

def measure_pb(path, y_max_px=400):
    im = load(path)[:y_max_px]; h, w, _ = im.shape
    k = REF_DP_WIDTH / w
    bar_m = (dist(im, BAR_TRACK) < 14) | (dist(im, BAR_FILL) < 14)
    bar = biggest(bar_m, 20, join=3)
    flame_m = (im[..., 0] > 200) & (im[..., 1] > 120) & (im[..., 1] < 205) & (im[..., 2] < 150)
    flame = biggest(flame_m, 20)
    fx0, fy0, fx1, fy1 = bbox(flame)
    white = (lum(im) > 170) & (np.abs(im[..., 0] - im[..., 2]) < 40)
    # nombre de la série : blanc, à droite de la flamme et à moins de ~60 dp
    num_m = white.copy(); num_m[:, :fx1] = False; num_m[:, fx1 + int(60 / k):] = False
    first = runs(num_m.any(0), int(4 / k))[0]       # 1re plage de colonnes : le nombre, pas le début du titre
    num_m[:, :first[0]] = False; num_m[:, first[1]:] = False
    nx0, ny0, nx1, ny1 = bbox(num_m)
    # titre : première colonne blanche après le nombre (encre de la lettre « P »)
    after = white.copy(); after[:, :nx1 + int(4 / k)] = False
    title_x0 = int(np.flatnonzero(after.any(0))[0])
    # forme du niveau : tout ce qui n'est ni fond, ni barre, ni flamme, ni blanc, à gauche de la flamme
    shape_m = (dist(im, BG) > 40) & ~bar_m & ~flame_m & ~white
    shape_m[:, fx0 - 2:] = False
    shape_m = ndi.binary_fill_holes(shape_m)
    shape_m = biggest(shape_m, 100)
    sx0, sy0, sx1, sy1 = bbox(shape_m)
    bx0, by0, bx1, by1 = bbox(bar)
    # encre du numéro dans la forme : intérieur de la forme érodé de 2 px (bord anti-crénelé), encre = pixels nettement plus sombres que le
    # remplissage (seuil à mi-chemin entre la luminance médiane et la plus sombre) ; même algorithme que LevelBadgeTest.inkMarginPercent
    interior = ndi.binary_erosion(shape_m, iterations=2)
    L = lum(im)
    med, dark = float(np.median(L[interior])), float(L[interior].min())
    ink = interior & (L < dark + 0.5 * (med - dark))
    ix0, iy0, ix1, iy1 = bbox(ink)
    ink_margin = min(ix0 - sx0, sx1 - ix1, iy0 - sy0, sy1 - iy1) / (sx1 - sx0) * 100.0
    # fin visuelle du badge = max(forme, barre)
    vis_right = max(sx1, bx1)
    return {
        "image_px": [w, h], "dp_par_px": k,
        "forme_larg_dp": (sx1 - sx0) * k, "forme_haut_dp": (sy1 - sy0) * k,
        "barre_larg_dp": (bx1 - bx0) * k, "barre_haut_dp": (by1 - by0) * k,
        "numero_marge_encre_pct": ink_margin,
        "barre_sous_la_forme": bool(by0 >= sy1 - 1),
        "badge_fin_px": vis_right, "flamme_gauche_px": fx0,
        "espace_badge_flamme_dp": (fx0 - vis_right) * k,
        "espace_nombre_titre_dp": (title_x0 - nx1) * k,
        "flamme_larg_dp": (fx1 - fx0) * k, "flamme_haut_dp": (fy1 - fy0) * k,
        "flamme_nombre_dp": (nx0 - fx1) * k,
        "nombre_larg_dp": (nx1 - nx0) * k, "nombre_haut_dp": (ny1 - ny0) * k,
    }

def ecart(ref, pb): return (pb - ref) / ref * 100.0

def table(ref_png, pb_png, below, scale_note="×1,3", vs_ref=True, font_scale=1.0):
    r, p = measure_ref(ref_png), measure_pb(pb_png)
    rows = []
    def cmp(name, key, k=1.0):
        want = r[key] * k   # k = 1,15 pour la flamme et le nombre (décision SerieScale) ; 1,0 pour les autres lignes
        e = ecart(want, p[key]); label = f"{want:.1f}" + (f" (Liftoff {r[key]:.1f} × {k:.2f})" if k != 1.0 else "")
        rows.append((name, label, f"{p[key]:.1f}", f"{e:+.1f} %", "OK" if abs(e) <= TOL else "HORS ±5 %"))
    # Liftoff (06_rangee_haut.png) a été prise à ×1,3 : comparée à la capture ×1,3 de PushBlock seulement. L'espace badge → flamme n'est plus
    # comparé à Liftoff : règle de design (flamme centrée entre le badge et le titre), vérifiée plus bas.
    if vs_ref:
        cmp("Flamme : hauteur d'encre (dp)", "flamme_haut_dp", SERIE_SCALE)
        cmp("Flamme : largeur d'encre (dp)", "flamme_larg_dp", SERIE_SCALE)
        cmp("Nombre : hauteur du chiffre (dp)", "nombre_haut_dp", SERIE_SCALE)
        cmp("Flamme → nombre (dp)", "flamme_nombre_dp", SERIE_SCALE)
    else:
        for n, key in (("Flamme : hauteur d'encre (dp)", "flamme_haut_dp"), ("Nombre : hauteur du chiffre (dp)", "nombre_haut_dp")):
            rows.append((n, "(×1,3 seulement)", f"{p[key]:.1f}", "—", "info"))
    # règle de design : espace égal de chaque côté de la flamme, ≥ 16 dp avant le titre
    gl, gr = p["espace_badge_flamme_dp"], p["espace_nombre_titre_dp"]
    eq = abs(gl - gr) <= max(1.0, TOL / 100 * max(gl, gr))
    rows.append(("Règle : espace badge → flamme / nombre → titre égaux (dp)", f"égaux ±1 dp", f"{gl:.1f} / {gr:.1f}", f"{gr - gl:+.1f} dp", "OK" if eq else "HORS RÈGLE"))
    rows.append(("Règle : nombre → titre ≥ 16 dp", "≥ 16.0", f"{gr:.1f}", f"{gr - 16:+.1f} dp", "OK" if gr >= 15.5 else "HORS RÈGLE"))
    # grandeurs vérifiées contre la spec (pas comparées à Liftoff)
    def spec(name, val, want, tol, unit="dp"):
        ok = abs(val - want) <= tol; rows.append((name, f"spec {want:.1f}", f"{val:.1f}", f"{val - want:+.1f} {unit}", "OK" if ok else "HORS SPEC"))
    spec("Barre : épaisseur (dp)", p["barre_haut_dp"], 4.0, 0.4)
    if below: spec("Barre dessous : longueur = largeur de la forme (dp)", p["barre_larg_dp"], p["forme_larg_dp"], 0.05 * p["forme_larg_dp"])
    else: spec("Barre à droite : longueur (dp)", p["barre_larg_dp"], 36.0, 0.7)
    rows.append(("Numéro : marge d'encre minimale (% de la forme, ≥ 6)", "≥ 6.0", f"{p['numero_marge_encre_pct']:.1f}", f"{p['numero_marge_encre_pct'] - 6:+.1f}", "OK" if p["numero_marge_encre_pct"] >= 6 else "HORS SPEC"))
    shape_want = 32.0 * min(1.4, max(1.0, 1 + (font_scale - 1) * 0.5))   # LevelBadgeDims.Shape × shapeScale(fontScale)
    spec(f"Forme : taille d'encre (dp, 32 × shapeScale = {shape_want:.1f})", p["forme_larg_dp"], shape_want, 0.05 * shape_want)   # l'encre de la forme est un peu plus petite que son cadre : ±5 %
    w = max(len(c[0]) for c in rows)
    print(f"Mesures {scale_note} — {pb_png}  (tolérance ±{TOL:.0f} %) — flamme et nombre : référence = Liftoff × {SERIE_SCALE:.2f} (décision SerieScale)")
    print(f"{'Grandeur'.ljust(w)} | Référence Liftoff | PushBlock | Écart | Verdict")
    for c in rows: print(f"{c[0].ljust(w)} | {c[1]:>17} | {c[2]:>9} | {c[3]:>8} | {c[4]}")
    return rows

if __name__ == "__main__":
    a = sys.argv[1:]
    if not a: print(__doc__); sys.exit(1)
    if a[0] == "ref": print(json.dumps(measure_ref(a[1]), indent=1))
    elif a[0] == "pb": print(json.dumps(measure_pb(a[1]), indent=1))
    elif a[0] == "table":
        sc = a[a.index("--scale") + 1] if "--scale" in a else "1.0"
        table(a[1], a[2], "--right" not in a, "×" + sc.replace(".", ","), vs_ref=(sc == "1.3"), font_scale=float(sc))
