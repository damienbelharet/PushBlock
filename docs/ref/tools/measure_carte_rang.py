"""Contraste WCAG des textes de la carte de progression du Parcours, variante actuelle et variante teintée par le rang (docs/ref/mouvement/carte_rang/).
usage: python3 -I docs/ref/tools/measure_carte_rang.py [dossier]   (défaut : app/build/docs-ref/mouvement/carte_rang)
Entrées (écrites par CarteRangCaptureTest) : mesure_carte.json (boîtes des textes, en px, par capture) et les captures Roborazzi.
Mesure sur les PIXELS : pour chaque texte, le fond est lu juste au-dessus de la boîte du texte (même colonne : le fond teinté du prisme varie
horizontalement), la couleur du texte = le pixel de la boîte le plus éloigné du fond en luminance (un pixel entièrement couvert par un trait).
Exigence : contraste >= 4,5:1 pour la variante teintée (la variante actuelle est donnée pour comparaison)."""
import json, os, sys
import numpy as np
from PIL import Image

D = sys.argv[1] if len(sys.argv) > 1 else "app/build/docs-ref/mouvement/carte_rang"  # les tests n'écrivent jamais dans docs/ref
J = json.load(open(os.path.join(D, "mesure_carte.json")))
MIN = 4.5


def lin(c):
    c = c / 255.0
    return np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)


def lum(rgb):
    r, g, b = lin(np.asarray(rgb, float))
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast(a, b):
    la, lb = lum(a), lum(b)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)


lines = [f"{'Capture':<30} {'Variante':<9} {'Rang':<13} {'Texte':<12} {'Fond':>8} {'Texte':>8} {'Contraste':>10}  OK"]
bad = []
worst = {}
for e in J:
    im = np.asarray(Image.open(os.path.join(D, e["file"])).convert("RGB")).astype(float)
    for it in e["items"]:
        l, t, r, b = it["rect"]
        y_bg = max(t - 3, 0)
        best, best_c, best_bg = None, -1.0, None
        for x in range(l, r):
            bg = im[y_bg, x]
            for y in range(t, b):
                c = contrast(bg, im[y, x])
                if c > best_c:
                    best, best_c, best_bg = im[y, x], c, bg
        if best is None:
            lines.append(f"{e['file']:<30} {it['variant']:<9} {it['rank']:<13} {it['text']:<12} RECTANGLE VIDE OU HORS IMAGE {it['rect']} (image {im.shape[1]}x{im.shape[0]})")
            bad.append(lines[-1])
            continue
        ok = best_c >= MIN
        lines.append(f"{e['file']:<30} {it['variant']:<9} {it['rank']:<13} {it['text']:<12} #{int(best_bg[0]):02X}{int(best_bg[1]):02X}{int(best_bg[2]):02X}  #{int(best[0]):02X}{int(best[1]):02X}{int(best[2]):02X} {best_c:9.2f}  {'oui' if ok else 'NON'}")
        if it["variant"] == "teintée" and not ok:
            bad.append(lines[-1])
        key = (it["variant"], it["rank"])
        worst[key] = min(worst.get(key, 99.0), best_c)
lines.append("")
lines.append("Pire contraste par rang (toutes captures confondues) :")
for (variant, rank), c in sorted(worst.items()):
    lines.append(f"  {variant:<9} {rank:<13} {c:5.2f}:1 {'(>= 4,5)' if c >= MIN else '(< 4,5 !)'}")
lines.append("")
lines.append(f"Variante teintée : {len(bad)} texte(s) sous {MIN}:1.")
text = "\n".join(lines)
print(text)
open(os.path.join(D, "contrastes.txt"), "w").write(text + "\n")
