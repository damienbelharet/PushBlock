"""Tableau Spec / PushBlock / écart (±5 %) de l'écran de montée de niveau, à l'échelle de police ×1,0 (celle de la spec : 448 × 997 dp).
usage: python3 -I docs/ref/tools/measure_levelup.py [dossier des captures]   (défaut : app/build/docs-ref/levelup/captures)
Entrées (écrites par LevelUpCaptureTest.writeMeasurementInputs_atReferenceScale) :
  mesure_boites.json   boîtes de mise en page (dp) lues dans l'arbre sémantique, tailles de police lues dans la mise en page des textes
  mesure_final.png / mesure_lock.png / mesure_halo.png / mesure_anneau_1_0.png / mesure_anneau_1_7.png   captures Roborazzi (1344 px = 448 dp)
Tout ce qui peut l'être est mesuré sur les PIXELS (chevrons, opacité, halo, anneau, puce, bouton) ; le reste vient des boîtes de mise en page.
Les « Spec » sont les valeurs de docs/ref/levelup/SPEC_mouvement_levelup.md (code de la maquette). Aucune estimation à l'œil."""
import json, math, os, sys
import numpy as np
from PIL import Image

TOL = 5.0
D = sys.argv[1] if len(sys.argv) > 1 else "app/build/docs-ref/levelup/captures"  # les tests n'écrivent jamais dans docs/ref
J = json.load(open(os.path.join(D, "mesure_boites.json")))
DENS = J["density"]


def img(name):
    return np.asarray(Image.open(os.path.join(D, name)).convert("RGB")).astype(float)


def dp(px):
    return px / DENS


def box(name):
    x0, y0, x1, y1 = J[name]
    return x0, y0, x1, y1


def diff(a, c):
    return np.abs(a - np.array(c)).sum(-1)


rows = []


def row(label, spec, pb, unit="dp", note=""):
    err = (pb - spec) / spec * 100.0 if spec else 0.0
    ok = abs(err) <= TOL
    rows.append((label, spec, pb, unit, err, ok, note))


# ——— Titre ———
tc = box("title_center_t700"); tf = box("title_final")
row("Titre : bord haut à t = 700 (44 % de 997 dp)", 0.44 * 997, tc[1])
scale = (tf[3] - tf[1]) / (tc[3] - tc[1])
row("Titre : échelle à l'arrivée", 0.92, scale, "×")
final_top = tf[1] - (tf[3] - tf[1]) / scale * (1 - scale) / 2
row("Titre : bord haut de la boîte à l'arrivée", 150.0, final_top)
row("Titre : taille de police", 46.0, J["font_title"], "sp")

# ——— Pixels de l'état final (voile uni, aucun écran derrière) ———
F = img("mesure_final.png")
BG = F[5, 5]  # voile sur le fond de l'appli, dans un coin vide
ATH = np.array([0x6F, 0xD8, 0xE8], float)  # couleur d'Athlète

# Bandes de chevrons : encre, hauteur, largeur d'un chevron, pas, opacité
def band(y0dp):
    ys, ye = int(y0dp * DENS) - 6, int((y0dp + 26) * DENS) + 6
    m = diff(F[ys:ye], BG) > 18
    rowsany = np.flatnonzero(m.any(1))
    colsany = m.any(0)
    idx = np.flatnonzero(colsany)
    runs, s, p = [], idx[0], idx[0]
    for c in idx[1:]:
        if c - p > 2:
            runs.append((s, p + 1)); s = c
        p = c
    runs.append((s, p + 1))
    h = dp(rowsany[-1] + 1 - rowsany[0])
    top = dp(ys + rowsany[0])
    return top, h, runs, m, (ys, ye)

top_t, h_t, runs_t, m_t, (ys_t, ye_t) = band(box("lu_band_top")[1])
top_b, h_b, runs_b, m_b, _ = band(box("lu_band_bottom")[1])
row("Bande de chevrons du haut : y (encre)", 98.0, top_t)
row("Bande de chevrons du bas : y (encre)", 226.0, top_b)
row("Chevron : hauteur (encre)", 26.0, h_t)
full = [r for r in runs_t if 0 < r[0] and r[1] < F.shape[1] - 2]
row("Chevron : largeur du polygone (encre ; la boîte 30 dp compte 2 dp vides)", 28.0, dp(np.median([r[1] - r[0] for r in full])))
row("Chevrons : pas (début de chevron à début du suivant)", 40.0, dp(np.median(np.diff([r[0] for r in full]))))
sel = m_t & (diff(F[ys_t:ye_t], BG) > 18)
px = F[ys_t:ye_t][sel]
alpha = float(np.median(((px - BG) / (ATH - BG)).mean(1)))
row("Chevrons : opacité", 0.55, alpha, "")

# Voile : valeur du pixel (rgba(8,8,9,0.82) sur #131314), écart en niveaux 8 bits
exp = 0.82 * np.array([8, 8, 9]) + 0.18 * np.array([19, 19, 20])
note = "limite : quantification 8 bits (écart de 1 niveau = ±9 % sur l'alpha)"
row("Voile : composante bleue du pixel (alpha 0,82)", float(exp[2]), float(BG[2]), "niveau", note)

# ——— Badge ———
bd = box("lu_badge")
row("Badge : taille", 200.0, bd[2] - bd[0])
row("Badge : haut", 300.0, bd[1])
row("Badge : centré (centre x)", 224.0, (bd[0] + bd[2]) / 2)
row("Chiffre : taille de police", 66.0, J["font_number"], "sp")
lk = box("lock")
row("Cadenas : taille", 54.0, lk[2] - lk[0])

# Halo : profil radial depuis le badge SEUL (forme masquée) : alpha(r) = (pixel - fond) / (couleur - fond), régression linéaire
H = img("mesure_halo.png")
hbg = H[5, 5]
cx, cy = int(224 * DENS), int(400 * DENS)
rs = np.arange(10, 130, 1.0)
al = []
for r in rs:
    x = int(cx + r * DENS)
    al.append(((H[cy, x] - hbg) / (ATH - hbg)).mean())
a, b = np.polyfit(rs, al, 1)
row("Halo : alpha au centre", 0.28, b, "")
row("Halo : rayon d'extinction (62 % de la distance au coin de 340 dp)", 0.62 * 170 * math.sqrt(2), -b / a)

# Anneau : épaisseur et diamètre extérieur (badge seul, anneau seul, échelle 1 puis 1,7)
def ring(name):
    R = img(name)
    rbg = R[5, 5]
    line = R[cy]
    on = diff(line, rbg) > 60
    idx = np.flatnonzero(on)
    left = [i for i in idx if i < cx]
    thick = dp(len([i for i in left if i >= left[0] and i < left[0] + int(10 * DENS) and on[i]]))
    # épaisseur = longueur du premier bloc contigu depuis l'extérieur
    j = left[0]; n = 0
    while on[j + n]: n += 1
    return dp(n), dp(idx[-1] + 1 - idx[0])

t1, d1 = ring("mesure_anneau_1_0.png")
t17, d17 = ring("mesure_anneau_1_7.png")
row("Anneau d'entrée à l'échelle 1 : trait", 3.0, t1)
row("Anneau d'entrée à l'échelle 1 : diamètre extérieur", 200.0, d1)
row("Anneau d'entrée à l'échelle 1,7 : trait (3 dp × 1,7)", 5.1, t17)
row("Anneau d'entrée à l'échelle 1,7 : diamètre extérieur (200 × 1,7)", 340.0, d17)

# ——— Texte de rang ———
rk = box("lu_rank"); chip = box("lu_chip"); name = box("lu_name"); phr = box("lu_phrase")
row("Texte de rang : haut de la pile", 560.0, rk[1])
# puce : boîte réelle (fond à 14 %) lue sur les pixels autour de la zone du texte de la puce
ys, ye = int(chip[1] * DENS) - 40, int(chip[3] * DENS) + 40
region = F[ys:ye]
mchip = diff(region, BG) > 8
# on ne garde que le fond de la puce (pas le texte clair) : composante contenant le coin haut-gauche présumé
rows_any = np.flatnonzero(mchip[:, int(224 * DENS - 250):int(224 * DENS + 250)].any(1))
colsm = np.flatnonzero(mchip.any(0))
chip_h = dp(rows_any[-1] + 1 - rows_any[0]); chip_w = dp(colsm[-1] + 1 - colsm[0])
chip_top = dp(ys + rows_any[0]); chip_left_px = colsm[0]
row("Puce : largeur de la boîte (texte + 2 × 16 dp)", J["chip_text_width"] + 32.0, chip_w)
row("Puce : hauteur de la boîte (texte + 2 × 8 dp)", J["chip_text_height"] + 16.0, chip_h)
row("Puce : marge horizontale (boîte → texte)", 16.0, chip[0] - dp(chip_left_px))
row("Puce : marge verticale (boîte → texte)", 8.0, chip[1] - chip_top)
# rayon : première colonne remplie de la rangée du haut (cercle de rayon r à 0,5 px du bord)
top_row = np.flatnonzero(mchip[rows_any[0]])
x0 = (top_row[0] - chip_left_px) / DENS  # dp
def solve_r(x0v):
    lo, hi = 1.0, 40.0
    for _ in range(60):
        r = (lo + hi) / 2
        v = r - math.sqrt(max(r * (1 / DENS) - (1 / DENS / 2) ** 2, 0))  # v = r - sqrt(2 r e - e²), e = demi-pixel en dp
        if v < x0v: lo = r
        else: hi = r
    return (lo + hi) / 2
row("Puce : rayon des coins", 12.0, solve_r(x0), "dp", "déduit de la 1re colonne remplie de la rangée du haut")
row("Puce : taille de police", 15.0, J["font_chip"], "sp")
row("Pile : écart puce → nom", 12.0, name[1] - (chip[3] + 8.0))
row("Nom du rang : taille de police", 40.0, J["font_name"], "sp")
row("Pile : écart nom → phrase", 12.0, phr[1] - name[3])
row("Phrase : taille de police", 19.0, J["font_phrase"], "sp")

# ——— Bouton ———
cta = box("lu_cta")
yb, ye2 = int(cta[1] * DENS) - 30, int(cta[3] * DENS) + 30
mb = diff(F[yb:ye2], BG) > 60
rws = np.flatnonzero(mb.any(1)); cls = np.flatnonzero(mb.any(0))
row("Bouton : hauteur", 56.0, dp(rws[-1] + 1 - rws[0]))
row("Bouton : marge gauche", 24.0, dp(cls[0]))
row("Bouton : marge droite", 24.0, 448.0 - dp(cls[-1] + 1))
row("Bouton : distance au bas de l'écran", 40.0, 997.0 - dp(yb + rws[-1] + 1))
row("Bouton : taille de police", 18.0, J["font_cta"], "sp")

# ——— Sortie ———
out = ["Spec / PushBlock / écart (±%.0f %%), échelle de police ×1,0, écran 448 × 997 dp" % TOL, ""]
out.append("%-78s %10s %10s %9s  %s" % ("Élément", "Spec", "PushBlock", "Écart", "État"))
bad = 0
for label, spec, pb, unit, err, ok, note in rows:
    if not ok: bad += 1
    out.append("%-78s %10.2f %10.2f %8.1f %%  %s %s" % (label, spec, pb, err, "OK" if ok else "HORS TOLÉRANCE", ("(" + note + ")") if note else ""))
out.append("")
out.append("%d lignes, %d hors tolérance" % (len(rows), bad))
text = "\n".join(out)
print(text)
open(os.path.join(D, "tableau_mesures.txt"), "w").write(text + "\n")
