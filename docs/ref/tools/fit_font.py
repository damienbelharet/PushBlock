"""Cherche les axes de Google Sans Flex (wght, wdth, opsz, ROND) qui reproduisent un texte d'une capture Health.
Pour chaque texte : on mesure sur la capture la boîte d'encre (largeur, hauteur) et la « masse » d'encre (somme des couvertures),
puis on rend la même chaîne avec PIL (police variable) à la taille qui donne la même hauteur d'encre, et on balaie les axes.
Erreur = écart relatif de largeur + écart relatif de masse (la masse dépend de la graisse et de la largeur). Même méthode que pour l'Accueil.
usage: python3 -I fit_font.py image x0 y0 x1 y1 "texte" [--fg #RRGGBB] [--bg #RRGGBB]"""
import sys, itertools, numpy as np
from PIL import Image, ImageFont, ImageDraw
FONT = __file__.rsplit('/docs/', 1)[0] + '/app/src/main/res/font/google_sans_flex.ttf'


def ref_ink(path, box, fg, bg):
    a = np.asarray(Image.open(path).convert('RGB')).astype(float)[box[1]:box[3], box[0]:box[2]]
    fg = np.array(fg, float); bg = np.array(bg, float)
    cov = np.clip(((a - bg) @ (fg - bg)) / ((fg - bg) @ (fg - bg)), 0, 1)
    return cov


def stats(cov, thr=0.35):
    m = cov > thr
    ys = np.flatnonzero(m.any(1)); xs = np.flatnonzero(m.any(0))
    return dict(w=xs[-1] - xs[0] + 1, h=ys[-1] - ys[0] + 1, mass=cov.sum(), top=ys[0], bot=ys[-1])


def render(text, size, axes):
    f = ImageFont.truetype(FONT, size)
    opsz, wdth, wght, rond = axes
    f.set_variation_by_axes([opsz, wdth, wght, rond, 0])
    w = int(f.getlength(text)) + 40; h = int(size * 1.6) + 20
    im = Image.new('L', (w, h), 0); ImageDraw.Draw(im).text((20, 10), text, font=f, fill=255)
    return np.asarray(im).astype(float) / 255


def fit(path, box, text, fg, bg, grid):
    ref = stats(ref_ink(path, box, fg, bg))
    best = []
    for axes in grid:
        # taille qui donne la hauteur d'encre de la référence (1re estimation puis 1 raffinement)
        size = ref['h'] / 0.76
        for _ in range(2):
            s = stats(render(text, size, axes)); size *= ref['h'] / s['h']
        s = stats(render(text, size, axes))
        err = abs(s['w'] / ref['w'] - 1) + abs(s['mass'] / (ref['mass'] * (size / (ref['h'] / 0.76)) ** 0) - 1) * 0 + abs(s['mass'] / ref['mass'] - 1)
        best.append((err, axes, size, s['w'] / ref['w'], s['mass'] / ref['mass']))
    best.sort(key=lambda t: t[0])
    return ref, best[:6]


def hexrgb(h): return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


if __name__ == "__main__":
    path = sys.argv[1]; box = tuple(int(v) for v in sys.argv[2:6]); text = sys.argv[6]
    fg = hexrgb(sys.argv[sys.argv.index('--fg') + 1]) if '--fg' in sys.argv else (226, 226, 226)
    bg = hexrgb(sys.argv[sys.argv.index('--bg') + 1]) if '--bg' in sys.argv else (19, 19, 20)
    fine = '--fine' in sys.argv
    grid = list(itertools.product([12, 14, 16, 18, 24, 36, 48], range(85, 131, 5), range(350, 676, 25), [0, 100])) if fine else \
        list(itertools.product([14, 18, 24, 36], [90, 95, 100, 105, 110], [300, 350, 400, 450, 500, 550, 600, 700], [0, 50, 100]))
    ref, best = fit(path, box, text, fg, bg, grid)
    print("réf", ref)
    for e, ax, size, wr, mr in best:
        print(f"err {e:.3f} opsz={ax[0]} wdth={ax[1]} wght={ax[2]} ROND={ax[3]}  px={size:.1f}  largeur×{wr:.3f}  masse×{mr:.3f}")
