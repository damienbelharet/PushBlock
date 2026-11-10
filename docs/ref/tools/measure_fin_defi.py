"""Tableau Spec / PushBlock / écart (±5 %) de l'écran de fin du défi libre (chantier Mouvement, phase 2).
usage: python3 -I docs/ref/tools/measure_fin_defi.py [dossier]   (défaut : app/build/docs-ref/mouvement/fin_defi)
Entrées (écrites par Phase2CaptureTest) : mesure_phase2.json (boîte de la barre en px, textes lus dans l'arbre sémantique, valeurs attendues de la chronologie PURE
à l'instant nominal t et aux images voisines t±16 ms) et les captures Roborazzi (448 dp × 3 = 1344 px de large).
Mesuré sur les PIXELS : longueur remplie de la barre (contre la fraction attendue) et couleur de la barre (contre la couleur du rang, copiée ICI du tableau de
docs/PLAN_mouvement.md §2). Lu dans l'interface : les textes (nombres « +N min », pompes, « +N XP », niveau, « x / y XP », nom du rang), comparés aux valeurs
de la chronologie. Limites : l'horloge de test avance par images de 16 ms (on retient la plus proche des trois images attendues, et on le dit) ; les durées sont
celles des jetons (écart nul par construction) ; les textes sont lus dans la sémantique, pas sur les pixels."""
import json, os, re, sys
import numpy as np
from PIL import Image

TOL = 5.0
D = sys.argv[1] if len(sys.argv) > 1 else "app/build/docs-ref/mouvement/fin_defi"  # les tests n'écrivent jamais dans docs/ref
J = json.load(open(os.path.join(D, "mesure_phase2.json")))
RANK = {
    "DOOMSCROLLER": (0xFF, 0xFF, 0xFF), "PNJ": (0x8F, 0xD8, 0xA0), "CIVIL": (0xA8, 0xC7, 0xFA), "ATHLETE": (0x6F, 0xD8, 0xE8),
    "MACHINE": (0xCD, 0xB4, 0xFF), "MASTER": (0xFF, 0xB2, 0xBC), "LEGENDE": (0xF6, 0xC9, 0x44),
}
TRACK = (0x33, 0x35, 0x37)  # PbColors.Track
TITLES = {"DOOMSCROLLER": "Doomscroller", "PNJ": "PNJ", "CIVIL": "Civil", "ATHLETE": "Athlète", "MACHINE": "Machine", "MASTER": "Master", "LEGENDE": "Légende", "GIGACHAD": "Gigachad"}


def lerp(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def cdiff(a, b):
    return max(abs(float(a[i]) - float(b[i])) for i in range(3)) / 255.0 * 100.0


def spec_color(f):
    if f["fromRank"] == f["rank"] or f["mix"] >= 1:
        return RANK[f["rank"]]
    if f["mix"] <= 0:
        return RANK[f["fromRank"]]
    return lerp(RANK[f["fromRank"]], RANK[f["rank"]], f["mix"])


def ints(s):
    return [int(x.replace(" ", "")) for x in re.findall(r"\d[\d ]*", s)]


rows = []


def row(label, spec, pb, unit, err, note=""):
    rows.append((label, spec, pb, unit, err, abs(err) <= TOL, note))


def fmt(v):
    return v if isinstance(v, str) else (f"{v:.1f}" if isinstance(v, float) else str(v))


for e in J:
    im = np.asarray(Image.open(os.path.join(D, e["file"])).convert("RGB")).astype(float)
    tag = f"{e['case']} ×{e['scale']} t={e['t']} ms"
    near = e["expected"]  # t-16, t, t+16
    nominal = near[1]
    l, t, r, b = e["bar"]
    w = r - l
    line = im[(t + b) // 2, l:r]
    far = np.abs(line - np.array(TRACK, float)).sum(-1) > 60
    measured = (np.nonzero(far)[0].max() + 1) / w if far.any() else 0.0
    # Longueur : la plus proche des trois images attendues.
    best = min(near, key=lambda f: abs(measured - f["fraction"]))
    row(f"barre : longueur remplie ({tag})", nominal["fraction"] * 100, measured * 100, "% piste", measured * 100 - best["fraction"] * 100,
        "comparé à l'image voisine" if best is not nominal and best["fraction"] != nominal["fraction"] else "")
    fill_px = int(measured * w)
    if fill_px >= 6:
        x = fill_px // 2
        pb = tuple(line[x])
        cand = min(near, key=lambda f: cdiff(spec_color(f), pb))
        exp = spec_color(cand)
        row(f"barre : couleur {cand['rank']} mix {cand['mix']:.2f} ({tag})", "#%02X%02X%02X" % tuple(round(c) for c in exp), "#%02X%02X%02X" % tuple(round(c) for c in pb), "RVB", cdiff(exp, pb), "écart du pire canal, % de 255")
    # Textes : valeurs lues dans l'interface contre la chronologie (même image voisine).
    tx = e["texts"]
    h = ints(tx["headline"]); s = ints(tx["summary"]); lv = ints(tx["level"])
    def pick(key, got):
        c = min(near, key=lambda f: abs(f[key] - got)); return c[key]
    if h and "min sur" in tx["headline"]:
        sp = pick("minutes", h[0]); row(f"texte : « +N min » ({tag})", nominal["minutes"], h[0], "min", (h[0] - sp) / max(sp, 1) * 100)
    row(f"texte : pompes ({tag})", nominal["pushUps"], s[0], "", (s[0] - pick("pushUps", s[0])) / max(nominal["pushUps"], 1) * 100)
    row(f"texte : « +N XP » ({tag})", nominal["xp"], s[1], "XP", (s[1] - pick("xp", s[1])) / max(nominal["xp"], 1) * 100)
    row(f"texte : niveau affiché ({tag})", nominal["level"], lv[0], "", float(lv[0] - pick("level", lv[0])) * 100.0, "tout écart de niveau est hors tolérance")
    row(f"texte : « x » de « x / y XP » ({tag})", nominal["into"], lv[1], "XP", (lv[1] - pick("into", lv[1])) / max(nominal["span"], 1) * 100, "écart en % de la portée")
    row(f"texte : « y » de « x / y XP » ({tag})", nominal["span"], lv[2], "XP", (lv[2] - pick("span", lv[2])) / max(nominal["span"], 1) * 100)
    row(f"texte : nom du rang ({tag})", TITLES[nominal["rank"]] if nominal["mix"] >= 1 or nominal["rank"] == nominal["fromRank"] else TITLES[nominal["rank"]], tx["rank"], "",
        0.0 if tx["rank"] in (TITLES[c["rank"]] for c in near) else 100.0)

out = [f"{'Mesure':<92} {'Spec':>14} {'PushBlock':>14} {'Écart':>8}  OK"]
for label, spec, pb, unit, err, ok, note in rows:
    out.append(f"{label:<92} {fmt(spec):>14} {fmt(pb):>14} {err:+7.1f}  {'oui' if ok else 'NON'} {unit} {note}")
bad = [r for r in rows if not r[5]]
out += ["", f"{len(rows)} mesures, {len(bad)} hors tolérance (±{TOL:g})."]
for r in bad:
    out.append(f"  HORS TOLÉRANCE : {r[0]} -> spec {fmt(r[1])}, mesuré {fmt(r[2])}, écart {r[4]:+.1f}")
text = "\n".join(out)
print(text)
open(os.path.join(D, "tableau_phase2.txt"), "w").write(text + "\n")
