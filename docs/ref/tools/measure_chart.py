"""Mesures des écrans détail / hub Health (captures 1344x2992, 480 dpi => 3 px/dp, font_scale 1,3).
usage: python3 -I measure_chart.py detail image.png   -> sélecteur, période, chiffre, graphique (barres), liste
       python3 -I measure_chart.py card image.png y0 y1 -> barres d'une carte du hub entre y0 et y1 (px)
Les longueurs sont données en px et en dp (px/3)."""
import sys, numpy as np
from PIL import Image
from scipy import ndimage as ndi
PX=3.0
def load(p): return np.asarray(Image.open(p).convert("RGB")).astype(int)
def runs(m):
    i=np.flatnonzero(m)
    if not len(i): return []
    o=[];s=p=i[0]
    for k in i[1:]:
        if k!=p+1:o.append((int(s),int(p)));s=k
        p=k
    o.append((int(s),int(p)));return o
def dp(v): return f"{v:.0f}px={v/PX:.1f}dp"
def hexc(c): return "#%02X%02X%02X"%tuple(int(v) for v in c)
def mode(px):
    px=px.reshape(-1,3); k,c=np.unique(px//4*4+2,axis=0,return_counts=True); return k[c.argmax()]
def radius(mask,x0,y0,x1,y1):
    """rayon du coin haut-gauche d'un masque rectangulaire arrondi (ajustement quadratique)."""
    h=y1-y0; best=None
    ins=[]
    for dy in range(min(h,160)):
        r=np.flatnonzero(mask[y0+dy,x0:x1]); ins.append(r[0] if len(r) else 999)
    for R in np.arange(2,min(h//2+1,150),0.5):
        e=0;n=int(R)
        for dy in range(n):
            yy=R-(dy+.5); e+=(min(ins[dy],200)-(R-np.sqrt(max(R*R-yy*yy,0))))**2
        e/=max(n,1)
        if best is None or e<best[0]:best=(e,R)
    return best[1]
def detail(p):
    a=load(p);H,W,_=a.shape;bg=a[1200,5];print("fond",hexc(bg))
    d=lambda c:np.abs(a-np.array(c)).sum(-1)
    # sélecteur
    y=415; row=a[y]; ch=[x for x in range(1,W) if np.abs(row[x]-row[x-1]).sum()>25]
    seg=runs(np.abs(a[y]-bg).sum(-1)>12)
    print("sélecteur segments x:",[(s,e,e-s+1) for s,e in seg if e-s>60])
    col=a[:,60]; ys=runs(np.abs(col[300:520]-bg).sum(-1)>12); print("sélecteur y:",[(s+300,e+300,e-s+1) for s,e in ys])
    inact=a[415,60]; act=a[415,200+ (0)]
    # trouve le segment actif = couleur la plus claire parmi les 5
    cols=[(s,e,a[(355+475)//2,s+8]) for s,e in seg if e-s>60]
    for s,e,c in cols: print("  segment",s,e,hexc(c))
    for s,e,c in cols:
        m=d(c)<8; x0=s; y0=355
        print("  rayon coin",hexc(c),radius(m,x0,y0,x0+120,y0+120),"px")
def card(p,y0,y1):
    a=load(p);bg=mode(a[y0:y1,2:8]);print("fond carte",hexc(bg))
    reg=a[y0:y1];m=np.abs(reg-bg).sum(-1)>40
    cols=runs(m.any(0));print("colonnes non-fond (x0,x1,w):",[(s,e,e-s+1) for s,e in cols if e-s>6])
if __name__=="__main__":
    if sys.argv[1]=="detail": detail(sys.argv[2])
    else: card(sys.argv[2],int(sys.argv[3]),int(sys.argv[4]))
