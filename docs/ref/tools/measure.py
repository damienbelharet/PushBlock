"""Mesure l'anneau + tuiles d'un écran Accueil (réf. Health ou capture PushBlock).
usage: python3 -I measure.py image [--ymin F --ymax F]   -> tableau + JSON (stdout)
       python3 -I measure.py --cmp ref.json pb.json
Tout est détecté par différence au fond ; les longueurs sont en px puis relatives
au diamètre D de l'anneau (ou à la hauteur de tuile h)."""
import sys, json, numpy as np
from PIL import Image
from scipy import ndimage as ndi

def load(p): return np.asarray(Image.open(p).convert("RGB")).astype(int)
def diff(a, c): return np.abs(a - np.array(c)).sum(-1)
def runs(m):
    i = np.flatnonzero(m)
    if not len(i): return []
    o=[]; s=p=i[0]
    for k in i[1:]:
        if k!=p+1: o.append((int(s),int(p))); s=k
        p=k
    o.append((int(s),int(p))); return o
def mode(px, q=4):
    px = px.reshape(-1,3)
    k, c = np.unique(px//q*q+q//2, axis=0, return_counts=True)
    return tuple(int(v) for v in k[c.argmax()])
def bbox(m):
    ys,xs=np.flatnonzero(m.any(1)),np.flatnonzero(m.any(0)); return xs[0],ys[0],xs[-1]+1,ys[-1]+1
def biggest(m, n=1, minarea=0):
    lab,k = ndi.label(m)
    if not k: return []
    ar = ndi.sum(m,lab,range(1,k+1))
    ids = [i+1 for i in np.argsort(-ar) if ar[i]>=minarea][:n]
    return [lab==i for i in ids]
def corner_radius(mask, x0, y0):
    ins=[]
    for dy in range(0,120):
        r = np.flatnonzero(mask[y0+dy, x0:x0+200])
        if not len(r): ins.append(200); continue
        ins.append(r[0])
    best=None
    for R in np.arange(4,120,0.5):
        e=0
        for dy in range(int(R)):
            yy=R-(dy+0.5); pred=R-np.sqrt(max(R*R-yy*yy,0)); e+=(min(ins[dy],200)-pred)**2
        e/=max(int(R),1)
        if best is None or e<best[0]: best=(e,R)
    return float(best[1])

def measure(p, ymin=0.11, ymax=0.40):
    a=load(p); H,W,_=a.shape; R={"W":W,"H":H}
    y0,y1=int(H*ymin),int(H*ymax)
    bg=mode(a[y0:y1,:6]); R["bg"]=bg
    nb=ndi.binary_opening(diff(a,bg)>12, iterations=1)
    nb[:y0]=False; nb[y1:]=False
    # --- anneau : plus gros composant moitié gauche
    L=nb.copy(); L[:,W//2:]=False
    ring=biggest(L)[0]; rx0,ry0,rx1,ry1=bbox(ring)
    D=(rx1-rx0+ry1-ry0)/2; cx=(rx0+rx1)/2; cy=(ry0+ry1)/2
    R.update(ring_x0=rx0,ring_y0=ry0,ring_x1=rx1,ring_y1=ry1,D=D,cx=cx,cy=cy)
    row=ring[int(cy)]; rr=runs(row)
    # épaisseur : première et dernière portée de la ligne centrale (les chiffres sont au milieu)
    tl=rr[0][1]-rr[0][0]+1; tr=rr[-1][1]-rr[-1][0]+1
    R.update(thick_left=tl, thick_right=tr, col_left=mode(a[int(cy),rr[0][0]+tl//3:rr[0][1]-tl//3+1]),
             col_right=mode(a[int(cy),rr[-1][0]+tr//3:rr[-1][1]-tr//3+1]))
    # --- tuiles
    Rm=nb.copy(); Rm[:,:W//2]=False
    Rm=ndi.binary_fill_holes(Rm)
    tiles=sorted([bbox(m) for m in biggest(Rm,4,minarea=20000)], key=lambda b:b[1])
    R["tiles"]=[list(map(int,t)) for t in tiles]
    if tiles:
        t=tiles[0]; th=t[3]-t[1]; tw=t[2]-t[0]
        R.update(tile_h=th, tile_w=tw, tile_x0=t[0], tile_x1=t[2], col_top=t[1], col_bot=tiles[-1][3],
                 col_h=tiles[-1][3]-t[1], gap_tiles=[tiles[i+1][1]-tiles[i][3] for i in range(len(tiles)-1)],
                 margin_left=rx0, margin_right=W-t[2], gap_cols=t[0]-rx1)
        tm=ndi.binary_fill_holes(biggest(Rm,4,20000)[0]) if False else None
        # masque de la 1re tuile pour le rayon
        for m in biggest(Rm,4,20000):
            if bbox(m)[1]==t[1]: tm=m
        R["tile_radius"]=corner_radius(tm,t[0],t[1])
        # pilule (2e tuile si dispo : tuile "neutre", sinon 1re)
        for ti,tb in enumerate(tiles[:3]):
            x0,y0_,x1,y1_=tb; h=y1_-y0_
            sub=a[y0_:y1_,x0:x1]
            tc=mode(sub[h//4:3*h//4, int(.62*h):int(.62*h)+20]) if False else mode(sub[3:8, int(h*.9):int(h*1.2)])
            m=diff(sub,tc)>14; m[:, int(.52*h):]=False
            m=ndi.binary_fill_holes(m); m=ndi.binary_opening(m,iterations=2)
            bs=biggest(m)
            if not bs: continue
            px0,py0,px1,py1=bbox(bs[0])
            # texte : pixels très différents du fond de tuile, à droite de la pilule, hors bande droite
            tx=sub[:, px1+4:int(.88*(x1-x0))]
            tm2=diff(tx,tc)>150
            tm2=tm2 & True
            cols=np.flatnonzero(tm2.any(0)); rows=runs(tm2.any(1))
            ti_d=dict(pill_w=px1-px0,pill_h=py1-py0,pill_inset=px0,pill_inset_top=py0,
                      text_x=(int(cols[0])+px1+4) if len(cols) else None,
                      lines=[(a_,b_-a_+1) for a_,b_ in rows if b_-a_>=6],
                      tile_col=tc, text_col=mode(tx[tm2]) if tm2.any() else None, tile_h=h)
            R.setdefault("tile_detail",[]).append(ti_d)
    # --- chiffre central
    yy,xx=np.mgrid[:H,:W]; rad=np.hypot(xx-cx,yy-cy); ang=np.degrees(np.arctan2(xx-cx,-(yy-cy)))  # 0=12h
    lum=a.sum(-1)/3
    cm=(rad<0.2*D)&(lum>170)
    if cm.any():
        x0,y0_,x1,y1_=bbox(cm); R.update(digit_h=y1_-y0_, digit_w=x1-x0, digit_col=mode(a[cm&(lum>200)]) if (cm&(lum>200)).any() else None)
    # --- labels courbés
    rin=D/2-max(tl,tr)-2
    for name,sec in (("top",(abs(ang)<75)),("bot",(abs(abs(ang)-180)<75))):
        lm=(rad>0.22*D)&(rad<rin)&sec&(diff(a,bg)>110)
        lm&=~((np.abs(xx-cx)<0.08*D)&(rad<0.26*D)) if False else True
        if lm.sum()<30: continue
        r=rad[lm]; an=ang[lm]; an=np.where(name=="bot",np.abs(an),an) if False else an
        R[f"lab_{name}"]=dict(r_min=float(np.percentile(r,1)),r_max=float(np.percentile(r,99)),
            ang_min=float(np.percentile(an if name=="top" else (an%360),1)), ang_max=float(np.percentile(an if name=="top" else (an%360),99)),
            col=mode(a[lm][diff(a[lm],bg)>200]) if (diff(a[lm],bg)>200).any() else mode(a[lm]), n=int(lm.sum()))
    return R

def table(R):
    D=R["D"]; th=R.get("tile_h",1)
    rows=[("W x H px",f'{R["W"]}x{R["H"]}',""),
     ("diamètre D px",f"{D:.1f}",""),
     ("trait piste/arc px",f'{R["thick_left"]}/{R["thick_right"]}',f'{R["thick_left"]/D:.3f}/{R["thick_right"]/D:.3f} D')]
    for k,l in (("tile_h","h tuile"),("tile_w","w tuile"),("col_h","h colonne tuiles"),("tile_radius","rayon coin tuile"),
                ("margin_left","marge g"),("margin_right","marge d"),("gap_cols","écart colonnes"),("digit_h","chiffre central (cap)")):
        if k in R: rows.append((l+" px",f"{R[k]:.1f}",f"{R[k]/D:.3f} D"+(f" | {R[k]/th:.3f} h" if k=="tile_radius" else "")))
    rows.append(("écart tuiles px",str(R.get("gap_tiles")),""))
    rows.append(("anneau centré / colonne",f'{R["cy"]-(R["col_top"]+R["col_bot"])/2:.1f}',"(0 = centré)"))
    for i,t in enumerate(R.get("tile_detail",[])):
        rows.append((f"tuile{i+1} pilule w×h / retrait / texte x",f'{t["pill_w"]}x{t["pill_h"]} / {t["pill_inset"]} / {t["text_x"]}',
          f'{t["pill_w"]/th:.3f}h x {t["pill_h"]/th:.3f}h / {t["pill_inset"]/th:.3f}h / {(t["text_x"] or 0)/th:.3f}h'))
        rows.append((f"tuile{i+1} lignes (y,h) px",str(t["lines"]),f'tile {t["tile_col"]} text {t["text_col"]}'))
    for n in ("lab_top","lab_bot"):
        if n in R: l=R[n]; rows.append((n+" r_min..r_max px",f'{l["r_min"]:.1f}..{l["r_max"]:.1f} (h {l["r_max"]-l["r_min"]:.1f})',f'{l["r_min"]/D:.3f}..{l["r_max"]/D:.3f} D; angle {l["ang_min"]:.0f}..{l["ang_max"]:.0f}°; col {l["col"]}'))
    rows += [("couleurs bg/piste(g)/arc(d)",f'{R["bg"]} {R["col_left"]} {R["col_right"]}',""),("chiffre couleur",str(R.get("digit_col")),"")]
    for r in rows: print(f"{r[0]:42s} {r[1]:34s} {r[2]}")

def flat(R):
    D=R["D"]; th=R.get("tile_h",1); o={}
    for k in ("D","thick_left","thick_right","tile_h","tile_w","col_h","tile_radius","digit_h","margin_left","margin_right","gap_cols"):
        if k in R: o[k]=R[k]/D if k!="D" else 1.0
    if "tile_h" in R: o["tile_h/D"]=R["tile_h"]/D; o["col_h/D"]=R["col_h"]/D
    for i,t in enumerate(R.get("tile_detail",[])[:3]):
        for k in ("pill_w","pill_h","pill_inset","text_x"):
            if t[k] is not None: o[f"t{i+1}_{k}/h"]=t[k]/th
    for n in ("lab_top","lab_bot"):
        if n in R: o[n+"_h/D"]=(R[n]["r_max"]-R[n]["r_min"])/D; o[n+"_rmax/D"]=R[n]["r_max"]/D
    o["cy-colmid/D"]=(R["cy"]-(R["col_top"]+R["col_bot"])/2)/D
    return o

if __name__=="__main__":
    if sys.argv[1]=="--cmp":
        A,B=[flat(json.load(open(f))) for f in sys.argv[2:4]]
        print(f'{"mesure (relative à D)":28s} {"Réf":>8s} {"PushBlock":>10s} {"écart %":>8s}')
        for k in A:
            if k in B and k!="D": print(f"{k:28s} {A[k]:8.3f} {B[k]:10.3f} {100*(B[k]-A[k])/(abs(A[k]) or 1):8.1f}")
    else:
        ymin=float(sys.argv[sys.argv.index("--ymin")+1]) if "--ymin" in sys.argv else 0.11
        ymax=float(sys.argv[sys.argv.index("--ymax")+1]) if "--ymax" in sys.argv else 0.40
        R=measure(sys.argv[1],ymin,ymax); table(R)
        if "--out" in sys.argv: json.dump(R,open(sys.argv[sys.argv.index("--out")+1],"w"),default=int)
