"""Tableau Spec / PushBlock / écart (±5 %) du chantier Mouvement, phase 1 (barres d'XP en couleur de rang, remplissage, rail).
usage: python3 -I docs/ref/tools/measure_mouvement.py [dossier des captures]   (défaut : app/build/docs-ref/mouvement/phase1)
Entrées (écrites par Phase1CaptureTest) : mesure_phase1.json (boîtes de mise en page en px, fraction / rangs attendus par la chronologie PURE à
l'instant figé t) et les captures Roborazzi (1344 px = 448 dp à ×3). Aucune estimation à l'œil : tout est lu sur les PIXELS.
« Spec » : les couleurs sont celles du tableau des rangs de docs/PLAN_mouvement.md §2 (copiées ICI, pas relues du code de l'appli) ; la longueur
de remplissage attendue est la fraction de la chronologie à l'instant t.
Écarts : couleur = plus grand écart d'un canal RVB, en % de 255 ; longueur = écart de remplissage en points de % de la longueur de la piste ;
rail = couleur du tronçon (même règle que la couleur). Tolérance ±5. Limite : l'horloge Compose avance par images de 16 ms, d'où ~1 % de
jeu sur la longueur à mi-course (la tolérance le couvre) ; seuls les rangs à couleur unie sont comparés sur le rail (le prisme n'est mesuré
qu'en tête de barre)."""
import json, os, sys
import numpy as np
from PIL import Image

TOL = 5.0
D = sys.argv[1] if len(sys.argv) > 1 else "app/build/docs-ref/mouvement/phase1"  # les tests n'écrivent jamais dans docs/ref
J = json.load(open(os.path.join(D, "mesure_phase1.json")))

RANK = {  # PLAN_mouvement §2 (Doomscroller : blanc, option A)
    "DOOMSCROLLER": (0xFF, 0xFF, 0xFF), "PNJ": (0x8F, 0xD8, 0xA0), "CIVIL": (0xA8, 0xC7, 0xFA), "ATHLETE": (0x6F, 0xD8, 0xE8),
    "MACHINE": (0xCD, 0xB4, 0xFF), "MASTER": (0xFF, 0xB2, 0xBC), "LEGENDE": (0xF6, 0xC9, 0x44),
}
PRISM = [(0xA8, 0xC7, 0xFA), (0xCD, 0xB4, 0xFF), (0xFF, 0xB2, 0xBC), (0xF6, 0xC9, 0x44)]
HEADER_TRACK = (0x2A, 0x2B, 0x2C)
RAIL_TRACK = (0x26, 0x27, 0x28)


def lerp(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def spec_color(rank_from, rank, mix, u):
    """Couleur attendue à la position u (0..1 de la piste) : mélange de deux couleurs unies, prisme ou bascule à la moitié."""
    def one(r):
        if r == "GIGACHAD":
            f = u * (len(PRISM) - 1)
            i = min(int(f), len(PRISM) - 2)
            return lerp(PRISM[i], PRISM[i + 1], f - i)
        return RANK[r]
    if rank_from == rank or mix >= 1:
        return one(rank)
    if mix <= 0:
        return one(rank_from)
    if "GIGACHAD" in (rank_from, rank):
        return one(rank_from if mix < 0.5 else rank)
    return lerp(one(rank_from), one(rank), mix)


def cdiff(a, b):
    return max(abs(float(a[i]) - float(b[i])) for i in range(3)) / 255.0 * 100.0


rows = []


def row(label, spec, pb, unit, err, note=""):
    rows.append((label, spec, pb, unit, err, abs(err) <= TOL, note))


def fmt(v):
    return v if isinstance(v, str) else f"{v:.1f}"


for e in J:
    im = np.asarray(Image.open(os.path.join(D, e["file"])).convert("RGB")).astype(float)
    tag = f"{e['scenario']} ×{e['scale']} t={e['t']} ms"
    for b in e["bars"]:
        l, t, r, bt = b["rect"]
        w = r - l
        ymid = (t + bt) // 2
        line = im[ymid, l:r]
        track = np.array(HEADER_TRACK, float) if b["id"] in ("home", "header") else line[-3]
        frac = b["fraction"]
        # Longueur : dernière colonne dont la couleur s'écarte nettement de la piste (écart RVB cumulé > 90).
        far = np.abs(line - track).sum(-1) > 90
        measured = (np.nonzero(far)[0].max() + 1) / w if far.any() else 0.0
        if frac < 0.93 or b["id"] in ("home", "header"):
            row(f"{b['id']} : longueur remplie ({tag})", frac * 100, measured * 100, "% piste", measured * 100 - frac * 100)
        # Couleur : au milieu de la partie remplie (≥ 6 px).
        fill_px = int(measured * w)
        if fill_px >= 6:
            x = fill_px // 2
            pb = tuple(line[x])
            # Instant nominal, ou l'une des images voisines (-32, -16, +16 ms : jeu de l'horloge d'images) : on retient la plus proche et on le dit.
            cands = [(b["fromRank"], b["rank"], b["mix"], "t")] + [(n["fromRank"], n["rank"], n["mix"], "voisin") for n in b.get("near", [])]
            best = min(cands, key=lambda c: cdiff(spec_color(c[0], c[1], c[2], (x + 0.5) / w), pb))
            exp = spec_color(best[0], best[1], best[2], (x + 0.5) / w)
            row(f"{b['id']} : couleur de barre {b['rank']} mix {b['mix']:.2f} ({tag})", "#%02X%02X%02X" % tuple(round(c) for c in exp),
                "#%02X%02X%02X" % tuple(round(c) for c in pb), "RVB", cdiff(exp, pb),
                "écart du pire canal, % de 255" + (f" ; comparé à l'image voisine (mix {best[2]:.2f})" if best[3] == "voisin" and best[2] != b["mix"] else ""))
    rail = e.get("rail")
    if rail:
        x = int(round(rail["x"]))
        rank_at = {it["index"]: it["rank"] for it in rail["rows"]}
        for it in rail["rows"]:
            if it.get("partial") or it["rank"] == "GIGACHAD":
                continue
            # Les lignes voisines d'une frontière de rang portent un dégradé de 20 dp : elles sont mesurées à part (« frontière »).
            if any(rank_at.get(it["index"] + d, it["rank"]) != it["rank"] for d in (-1, 1)):
                continue
            rl, rt, rr, rb = it["rect"]
            y = int(rt + 0.15 * (rb - rt))
            if y < rail["listTop"] + rail["fade"]:
                continue  # sous le fondu du haut de la liste : couleur assombrie par l'estompage, pas mesurable
            exp = RANK[it["rank"]] if it["filled"] else RAIL_TRACK
            pb = tuple(im[y, x])
            row(f"rail {it['key']} {'rempli' if it['filled'] else 'piste'} ({tag})", "#%02X%02X%02X" % exp, "#%02X%02X%02X" % tuple(round(c) for c in pb), "RVB", cdiff(exp, pb))

    fr = e.get("frontier")
    if fr:
        dens = e["density"]
        x = int(round(fr["x"])); yb = fr["y"]
        if not fr["ok"] or yb - 60 * dens < fr["listTop"] + fr["fade"]:
            rows.append((f"frontière {fr['above']}/{fr['below']} ({tag})", "mesurable", "hors écran / sous le fondu", "", 0.0, True, "non mesurée"))
            continue
        ca = np.array(RANK[fr["above"]], float); cb = np.array(RANK[fr["below"]], float)
        ys = np.arange(int(yb - 60 * dens), int(yb + 60 * dens))
        col = im[ys, x]
        u = ((col - ca) @ (cb - ca)) / float(((cb - ca) ** 2).sum())
        ydp = (ys - yb) / dens
        sel = (u > 0.1) & (u < 0.9) & (np.abs(ydp) <= 25)  # hors points et ombres éventuels loin de la frontière
        slope, icpt = np.polyfit(ydp[sel], u[sel], 1)
        width = 1.0 / slope            # largeur du dégradé complet (0 → 1), en dp
        center = (0.5 - icpt) / slope  # position du milieu par rapport à la frontière, en dp
        spec_w = fr["blendDp"]
        profile = " ".join(f"{d:+d}:{float(np.interp(d, ydp, u)):.2f}" for d in range(-30, 31, 5))
        row(f"frontière {fr['above']}/{fr['below']} : largeur du dégradé ({tag})", spec_w, width, "dp", (width - spec_w) / spec_w * 100.0, "profil u(dp) " + profile)
        row(f"frontière {fr['above']}/{fr['below']} : centre du dégradé / frontière ({tag})", 0.0, center, "dp", center / spec_w * 100.0, "écart en % de la largeur du dégradé")
        for side, yy, cexp in (("au-dessus (−30 dp)", yb - 30 * dens, ca), ("au-dessous (+30 dp)", yb + 30 * dens, cb)):
            pb = tuple(im[int(yy), x])
            row(f"frontière {fr['above']}/{fr['below']} : couleur pure {side} ({tag})", "#%02X%02X%02X" % tuple(int(c) for c in cexp), "#%02X%02X%02X" % tuple(round(c) for c in pb), "RVB", cdiff(cexp, pb))

out = []
out.append(f"{'Mesure':<86} {'Spec':>16} {'PushBlock':>16} {'Écart':>8}  OK")
for label, spec, pb, unit, err, ok, note in rows:
    out.append(f"{label:<86} {fmt(spec):>16} {fmt(pb):>16} {err:+7.1f}  {'oui' if ok else 'NON'} {unit} {note}")
bad = [r for r in rows if not r[5]]
out.append("")
out.append(f"{len(rows)} mesures, {len(bad)} hors tolérance (±{TOL:g}).")
for r in bad:
    out.append(f"  HORS TOLÉRANCE : {r[0]} -> spec {fmt(r[1])}, mesuré {fmt(r[2])}, écart {r[4]:+.1f}")
text = "\n".join(out)
print(text)
open(os.path.join(D, "tableau_phase1.txt"), "w").write(text + "\n")
