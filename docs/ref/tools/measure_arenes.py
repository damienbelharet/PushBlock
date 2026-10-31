"""Mesures des arènes et de la finale (phase 2a⁗) par rapport aux maquettes E1 et E2, normalisées par la largeur d'image.

Usage : python3 -I docs/ref/tools/measure_arenes.py
Mesure la plus grande tache d'une couleur donnée (forme du rang) et la compare à la maquette (dp de la maquette / 412).
Les captures JVM à ×1,0 donnent les valeurs de conception ; les captures du téléphone à ×1,3 sont attendues à ×1,15 (shapeScale).
"""
import sys
import numpy as np
from PIL import Image
from scipy import ndimage as ndi

OUT = "app/build/outputs/roborazzi/parcours/"
REF = "docs/ref/parcours/"


def blob(path, rgb, tol, ymin=0.0, ymax=1.0):
    im = np.asarray(Image.open(path).convert("RGB")).astype(int)
    h, w, _ = im.shape
    m = (np.abs(im - np.array(rgb)).sum(axis=2) <= tol)
    m[: int(h * ymin)] = False
    m[int(h * ymax):] = False
    lab, n = ndi.label(m)
    if n == 0:
        return None
    sizes = ndi.sum(m, lab, range(1, n + 1))
    k = int(np.argmax(sizes)) + 1
    ys, xs = np.where(lab == k)
    return (xs.max() - xs.min() + 1) / w, (ys.max() - ys.min() + 1) / w, (xs.min() + xs.max()) / 2 / w


def over(rgb, a, bg=(19, 19, 20)):
    return tuple(int(bg[i] + a * (rgb[i] - bg[i])) for i in range(3))


rows = []

def check(name, got, want, tol=0.05):
    if got is None:
        rows.append((name, want, None, None, "FORME NON TROUVÉE"))
        return
    e = got / want - 1
    rows.append((name, want, got, e, "OK" if abs(e) <= tol else "HORS ±5 %"))

# E1 : arène verrouillée (Athlète, 104 dp à 38 %), arène atteinte (rang actuel 104 dp, dépassé 88 dp)
b = blob(OUT + "L7_x1_0_shapes_locked.png", (60, 108, 115), 40, 0.0, 1.0)
check("E1 forme verrouillée Athlète (largeur)", b and b[0], 104 / 412)
b = blob(OUT + "L7_x1_0_shapes.png", (0xA8, 0xC7, 0xFA), 24, 0.45, 1.0)
check("E1 forme du rang actuel Civil (largeur)", b and b[0], 104 / 412)
b = blob(OUT + "arena_pnj.png", (0x8F, 0xD8, 0xA0), 24, 0.2, 1.0)
check("E1 forme d'un rang dépassé PNJ (largeur)", b and b[0], 88 / 412)
# E2 : couronne verrouillée (156 dp à 50 %, dégradé : on mesure la zone non fond autour du centre)
im = np.asarray(Image.open(OUT + "L7_x1_3_finale.png").convert("RGB")).astype(int)
h, w, _ = im.shape
m = (im.sum(axis=2) > 3 * 60)
m[: int(h * 0.15)] = False
m[int(h * 0.50):] = False
lab, n = ndi.label(m)
sizes = ndi.sum(m, lab, range(1, n + 1))
ys, xs = np.where(lab == int(np.argmax(sizes)) + 1)
check("E2 couronne verrouillée (largeur, ×1,3 : attendu ×1,15)", (xs.max() - xs.min() + 1) / w, 156 / 412 * 1.15)

print(f"{'Mesure':62s} {'Maquette':>9s} {'PushBlock':>9s} {'Écart':>8s}")
for n_, want, got, e, st in rows:
    print(f"{n_:62s} {want:9.4f} {('%9.4f' % got) if got else '       --'} {('%+7.1f%%' % (e*100)) if e is not None else '      --'}  {st}")
