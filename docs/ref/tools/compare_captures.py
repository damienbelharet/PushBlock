"""Comparaison PIXEL À PIXEL des captures de la suite de tests avec une copie de référence et avec docs/ref (chantier horloge + série, 3b).
usage: python3 -I docs/ref/tools/compare_captures.py <copie de référence> <horodatage epoch s : début de la suite> [rapport.txt]
  - captures de la suite : PNG écrits par les tests APRÈS l'horodatage, sous app/build/{outputs/roborazzi, docs-ref, typographie, tmp/*_identite} ;
  - « copie » : même chemin relatif sous <copie de référence> (copie prise avant toute modification du code) ;
  - « docs/ref » : app/build/docs-ref/<x> -> docs/ref/<x> ; app/build/typographie/<x> -> docs/ref/typographie/<x> ; sinon, nom de fichier
    unique dans docs/ref (aucun ou plusieurs : « pas de référence »).
Identique = même taille ET mêmes valeurs RGBA sur tous les pixels (aucune tolérance). Le build force roborazzi.test.record=true : un test
« vert » ne prouve rien sur l'image, d'où ce script. Les tests n'écrivent jamais dans docs/ref ; ce script ne fait que lire."""
import os, sys
import numpy as np
from PIL import Image

ROOT = os.getcwd()
BUILD = os.path.join(ROOT, "app", "build")
OUT_DIRS = ["outputs/roborazzi", "docs-ref", "typographie"]
REF = os.path.abspath(sys.argv[1])
SINCE = float(sys.argv[2])
REPORT = sys.argv[3] if len(sys.argv) > 3 else None
DOCS = os.path.join(ROOT, "docs", "ref")


def produced():
    dirs = [os.path.join(BUILD, d) for d in OUT_DIRS]
    tmp = os.path.join(BUILD, "tmp")
    if os.path.isdir(tmp):
        dirs += [os.path.join(tmp, d) for d in sorted(os.listdir(tmp)) if d.endswith("_identite")]
    out = []
    for d in dirs:
        for base, _, files in os.walk(d):
            for f in files:
                p = os.path.join(base, f)
                if f.endswith(".png") and os.path.getmtime(p) >= SINCE:
                    out.append(os.path.relpath(p, BUILD))
    return sorted(out)


def pixels(path):
    with Image.open(path) as im:
        return np.asarray(im.convert("RGBA"))


def diff(a, b):
    """None = identique ; sinon la raison (taille, ou nombre de pixels différents et écart maximal d'un canal)."""
    pa, pb = pixels(a), pixels(b)
    if pa.shape != pb.shape:
        return f"taille {pa.shape[1]}x{pa.shape[0]} au lieu de {pb.shape[1]}x{pb.shape[0]}"
    d = np.abs(pa.astype(np.int16) - pb.astype(np.int16))
    n = int(np.count_nonzero(d.max(axis=2)))
    return None if n == 0 else f"{n} pixels différents (écart max {int(d.max())}/255)"


by_name = {}
for base, _, files in os.walk(DOCS):
    for f in files:
        if f.endswith(".png"):
            by_name.setdefault(f, []).append(os.path.join(base, f))


def docs_ref(rel):
    if rel.startswith("docs-ref/"):
        p = os.path.join(DOCS, rel[len("docs-ref/"):])
        if os.path.exists(p):
            return p
    if rel.startswith("typographie/"):
        p = os.path.join(DOCS, rel)
        if os.path.exists(p):
            return p
    c = by_name.get(os.path.basename(rel), [])
    return c[0] if len(c) == 1 else None


files = produced()
lines, same_copy, diff_copy, no_copy, same_docs, diff_docs, no_docs = [], 0, [], [], 0, [], []
for rel in files:
    cur = os.path.join(BUILD, rel)
    ref = os.path.join(REF, rel)
    if os.path.exists(ref):
        r = diff(cur, ref)
        if r is None:
            same_copy += 1
        else:
            diff_copy.append((rel, r))
    else:
        no_copy.append(rel)
    dref = docs_ref(rel)
    if dref is None:
        no_docs.append(rel)
    else:
        r = diff(cur, dref)
        if r is None:
            same_docs += 1
        else:
            diff_docs.append((rel, os.path.relpath(dref, ROOT), r))

lines.append(f"Captures de la suite (écrites après {SINCE:.0f}) : {len(files)}")
lines.append(f"Copie de référence : {same_copy} identiques sur {same_copy + len(diff_copy)} comparées ; {len(no_copy)} sans copie")
for rel, r in diff_copy:
    lines.append(f"  DIFFÈRE  {rel} : {r}")
for rel in no_copy:
    lines.append(f"  SANS COPIE  {rel}")
lines.append(f"docs/ref : {same_docs} identiques sur {same_docs + len(diff_docs)} comparées ; {len(no_docs)} sans référence dans docs/ref")
for rel, d, r in diff_docs:
    lines.append(f"  DIFFÈRE  {rel} <> {d} : {r}")
text = "\n".join(lines)
print(text)
if REPORT:
    with open(REPORT, "w") as f:
        f.write(text + "\n" + "\n".join(f"  SANS RÉFÉRENCE docs/ref  {r}" for r in no_docs) + "\n")
