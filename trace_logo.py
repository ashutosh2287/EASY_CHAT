"""Trace easychat_logo.png white mark into simplified vector contours,
rasterize back, compute IoU vs reference."""
from PIL import Image, ImageDraw
import numpy as np, math, json, sys, time

SRC='easychat_logo.png'
im=Image.open(SRC).convert('RGBA')
W,H=im.size
a=np.array(im)
alpha=a[:,:,3].astype(np.float32)
mask=(alpha>40).astype(np.uint8)
print('opaque px',int(mask.sum()))

# pad
p=np.pad(mask,1,constant_values=0)
ph,pw=p.shape

# marching squares edge table: case bits tl,tr,br,bl -> list of (cornerA,cornerB)
# corner coords: tl=(cx,cy), tr=(cx+1,cy), br=(cx+1,cy+1), bl=(cx,cy+1)
EDGES={
 0:[],1:[('bl','tl')],2:[('tl','br')],3:[('bl','br')],
 4:[('tr','br')],5:[('tl','tr'),('bl','br')],6:[('tr','bl')],7:[('tl','br')],
 8:[('bl','tr')],9:[('br','tl')],10:[('tl','tr'),('br','bl')],11:[('tr','bl')],
 12:[('tl','bl')],13:[('bl','tr')],14:[('tl','tr')],15:[]}
CORNERS={'tl':(0,0),'tr':(1,0),'br':(1,1),'bl':(0,1)}

# collect boundary midpoints
bounds=[]
for cy in range(ph-1):
    for cx in range(pw-1):
        tl=p[cy,cx]; tr=p[cy,cx+1]; br=p[cy+1,cx+1]; bl=p[cy+1,cx]
        case=(int(tl)<<3)|(int(tr)<<2)|(int(br)<<1)|int(bl)
        if case==0 or case==15: continue
        for a_,b_ in EDGES[case]:
            ax,ay=CORNERS[a_]; bx,by=CORNERS[b_]
            va=p[cy+ay,cx+ax]; vb=p[cy+by,cx+bx]
            t=0.5 if va==vb else (0.5-va)/(vb-va)
            t=max(0.0,min(1.0,t))
            bounds.append((cx+ax+(bx-ax)*t, cy+ay+(by-ay)*t))
print('raw boundary pts',len(bounds))

# dedupe to ~1px spacing by rounding to 0.5 grid
uniq={}
for x,y in bounds:
    k=(round(x*2)/2, round(y*2)/2)
    uniq[k]=(x,y)
pts=list(uniq.values())
print('deduped',len(pts))

# grid bucket nearest-neighbor chaining
cell=2.0
buckets={}
def bucket_of(pt):
    return (int(pt[0]/cell), int(pt[1]/cell))
for i,pt in enumerate(pts):
    buckets.setdefault(bucket_of(pt),[]).append(i)

def neighbors(pt, radius=2.5):
    bx=int(pt[0]/cell); by=int(pt[1]/cell)
    res=[]
    for dx in (-1,0,1):
        for dy in (-1,0,1):
            for i in buckets.get((bx+dx,by+dy),[]):
                q=pts[i]
                if math.hypot(pt[0]-q[0],pt[1]-q[1])<=radius:
                    res.append(i)
    return res

used=[False]*len(pts)
contours=[]
# start points: leftmost unused
order=sorted(range(len(pts)), key=lambda i:(pts[i][0],pts[i][1]))
for si in order:
    if used[si]: continue
    # build contour
    contour=[pts[si]]; used[si]=True
    cur=pts[si]
    # extend forward
    changed=True
    while changed:
        changed=False
        best=None;bestd=999
        for j in neighbors(cur,2.5):
            if used[j]: continue
            d=math.hypot(cur[0]-pts[j][0],cur[1]-pts[j][1])
            if d<bestd: bestd=d;best=j
        if best is not None:
            used[best]=True; contour.append(pts[best]); cur=pts[best]; changed=True
    # extend backward
    cur=contour[0]
    changed=True
    while changed:
        changed=False
        best=None;bestd=999
        for j in neighbors(cur,2.5):
            if used[j]: continue
            d=math.hypot(cur[0]-pts[j][0],cur[1]-pts[j][1])
            if d<bestd: bestd=d;best=j
        if best is not None:
            used[best]=True; contour.insert(0,pts[best]); cur=pts[best]; changed=True
    if len(contour)>4:
        contours.append(np.array(contour))
print('contours',len(contours),[len(c) for c in contours])

# Douglas-Peucker
def dp(points, eps):
    if len(points)<3: return points.copy()
    def perp(p,p1,p2):
        if np.array_equal(p1,p2): return float(np.linalg.norm(p-p1))
        return abs(float((p2[0]-p1[0])*(p[1]-p1[1])-(p2[1]-p1[1])*(p[0]-p1[0]))/np.linalg.norm(p2-p1))
    dmax=0.0;idx=1
    for i in range(1,len(points)-1):
        d=perp(points[i],points[0],points[-1])
        if d>dmax: dmax=d;idx=i
    if dmax>eps:
        L=dp(points[:idx+1],eps); R=dp(points[idx:],eps)
        return np.vstack([L[:-1],R])
    return np.vstack([points[0],points[-1]])

simp=[dp(c,1.2) for c in contours]
print('simplified',[len(c) for c in simp])

def pt_str(pp): return f"{pp[0]:.2f},{pp[1]:.2f}"
def path_for(contour):
    pts=[tuple(q-1.0) for q in contour]  # remove padding
    d=f"M {pt_str(pts[0])}"
    for q in pts[1:]: d+=f" L {pt_str(q)}"
    d+=" Z"
    return d

paths=[path_for(c) for c in simp]

svg=f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}">\n'
for d in paths: svg+=f'  <path d="{d}" fill="white" fill-rule="evenodd"/>\n'
svg+='</svg>'
open('docs/brand/traced.svg','w').write(svg)
json.dump([[ [float(x),float(y)] for x,y in c] for c in simp], open('docs/brand/contours.json','w'))
print('wrote traced.svg paths=',len(paths))

# ---------- rasterize back & IoU ----------
vecimg=Image.new('L',(W,H),0)
dr=ImageDraw.Draw(vecimg)
for ci,d in enumerate(paths):
    import re
    toks=re.findall(r'[MLZ]|-?\d+\.?\d*',d)
    i=0; poly=[]; cur=None
    while i<len(toks):
        t=toks[i]
        if t=='M':
            cur=(float(toks[i+1]),float(toks[i+2])); poly=[cur]; i+=3
        elif t=='L':
            poly.append((float(toks[i+1]),float(toks[i+2]))); i+=3
        elif t=='Z':
            if len(poly)>=3:
                dr.polygon(poly,fill=255 if ci==0 else 0)
            i+=1
        else: i+=1
vec=np.array(vecimg)
vecmask=(vec>128).astype(np.uint8)
inter=int(((mask==1)&(vecmask==1)).sum())
union=int(((mask==1)|(vecmask==1)).sum())
iou=inter/union
print(f'IOU={iou:.4f}  mark_px={int(mask.sum())} vec_px={int(vecmask.sum())}')

# difference image
diff=np.zeros((H,W,3),dtype=np.uint8)
diff[mask==1]=[0,255,0]      # ref only -> green
diff[vecmask==1]=[255,0,0]   # vec only -> red
Image.fromarray(diff).save('docs/brand/logo_diff.png')
print('saved logo_diff.png (green=ref-only, red=vec-only)')
# side by side
ref_rgb=np.stack([mask*255]*3,axis=-1)
side=np.concatenate([ref_rgb, np.stack([vec*255]*3,axis=-1), diff],axis=1)
Image.fromarray(side).save('docs/brand/logo-comparison.png')
print('saved logo-comparison.png')
