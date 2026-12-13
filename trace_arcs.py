"""Trace easychat_logo.png into arc-based vector contours, re-verify IoU."""
from PIL import Image, ImageDraw
import numpy as np, math, json, re

W,H=1254,1254
im=Image.open('easychat_logo.png').convert('RGBA')
a=np.array(im); alpha=a[:,:,3].astype(np.float32)
mask=(alpha>40).astype(np.uint8)

simp=json.load(open('docs/brand/contours.json'))
simp=[np.array(c,dtype=float) for c in simp]

def fit_circle(p1,p2,p3):
    x1,y1=p1; x2,y2=p2; x3,y3=p3
    d=2*(x1*(y2-y3)+x2*(y3-y1)+x3*(y1-y2))
    if abs(d)<1e-6: return None
    ux=((x1*x1+y1*y1)*(y2-y3)+(x2*x2+y2*y2)*(y3-y1)+(x3*x3+y3*y3)*(y1-y2))/d
    uy=((x1*x1+y1*y1)*(x3-x2)+(x2*x2+y2*y2)*(x1-x3)+(x3*x3+y3*y3)*(x2-x1))/d
    r=math.hypot(x1-ux,y1-uy)
    return (ux,uy,r)

def try_arc(seg):
    if len(seg)<3: return None
    circ=fit_circle(seg[0],seg[len(seg)//2],seg[-1])
    if circ is None: return None
    cx,cy,r=circ
    if r<2 or r>3000: return None
    for p in seg:
        if abs(math.hypot(p[0]-cx,p[1]-cy)-r)>max(1.5,0.015*r):
            return None
    a1=math.degrees(math.atan2(seg[0][1]-cy,seg[0][0]-cx))%360
    a2=math.degrees(math.atan2(seg[-1][1]-cy,seg[-1][0]-cx))%360
    am=math.degrees(math.atan2(seg[len(seg)//2][1]-cy,seg[len(seg)//2][0]-cx))%360
    sweep_ccw=(a2-a1)%360
    sweep_cw=(a1-a2)%360
    def insweep(am,a1,sweep,ccw):
        return ((am-a1)%360 <= sweep) if ccw else ((a1-am)%360 <= sweep)
    if insweep(am,a1,sweep_ccw,True):
        return (cx,cy,r,a1,a2,sweep_ccw)
    if insweep(am,a1,sweep_cw,False):
        return (cx,cy,r,a1,a2,-sweep_cw)
    return None

def build_prims(pts):
    """Return list of primitives: ('line',x,y), ('arc',cx,cy,r,a1,a2,sweep), ('close',)."""
    pts=pts.tolist()
    if len(pts)>1 and math.hypot(pts[0][0]-pts[-1][0],pts[0][1]-pts[-1][1])<0.5:
        pts=pts[:-1]
    n=len(pts)
    if n<3: return []
    ext=pts+pts[:2]
    prims=[('start',pts[0][0],pts[0][1])]
    i=0
    while i<n:
        best=None
        for length in range(min(n-i,80),2,-1):
            arc=try_arc(ext[i:i+length])
            if arc is not None:
                best=(length,arc); break
        if best is not None:
            length,arc=best
            prims.append(('arc',)+arc)
            i+=length
        else:
            prims.append(('line',ext[i+1][0],ext[i+1][1]))
            i+=1
    prims.append(('close',))
    return prims

def prims_to_path(prims):
    d=f"M {prims[0][1]:.2f},{prims[0][2]:.2f}"
    for pr in prims[1:]:
        if pr[0]=='line': d+=f" L {pr[1]:.2f},{pr[2]:.2f}"
        elif pr[0]=='arc':
            _,cx,cy,r,a1,a2,sweep=pr
            large=1 if abs(sweep)>180 else 0
            sf=1 if sweep>0 else 0
            # compute endpoint from a2
            ex=cx+r*math.cos(math.radians(a2)); ey=cy+r*math.sin(math.radians(a2))
            d+=f" A {r:.2f},{r:.2f} 0 {large},{sf} {ex:.2f},{ey:.2f}"
        elif pr[0]=='close': d+=" Z"
    return d

def rasterize_prims(prims):
    img=Image.new('L',(W,H),0)
    dr=ImageDraw.Draw(img)
    cur=None; poly=[]
    for pr in prims:
        if pr[0]=='start': cur=(pr[1],pr[2]); poly=[cur]
        elif pr[0]=='line': poly.append((pr[1],pr[2]))
        elif pr[0]=='arc':
            _,cx,cy,r,a1,a2,sweep=pr
            # sample arc finely, append to poly
            steps=max(8,int(abs(sweep)/360*60)+4)
            for s in range(steps+1):
                frac=s/steps
                ang=a1+(a2-a1)*frac if sweep>0 else a1-(a1-a2)*frac
                poly.append((cx+r*math.cos(math.radians(ang)), cy+r*math.sin(math.radians(ang))))
            cur=poly[-1]
        elif pr[0]=='close':
            if len(poly)>=3:
                dr.polygon(poly,fill=255)
            cur=None; poly=[]
    return img

all_prims=[build_prims(c) for c in simp]
paths=[prims_to_path(pr) for pr in all_prims]
for k,p in enumerate(paths):
    narc=sum(1 for x in all_prims[k] if x[0]=='arc')
    nline=sum(1 for x in all_prims[k] if x[0]=='line')
    print(f'contour {k}: arcs={narc} lines={nline} path_len={len(p)}')

svg=f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}">\n'
for d in paths: svg+=f'  <path d="{d}" fill="white" fill-rule="evenodd"/>\n'
svg+='</svg>'
open('docs/brand/traced_arc.svg','w').write(svg)

# rasterize with evenOdd
vec=Image.new('L',(W,H),0); drv=ImageDraw.Draw(vec)
for ci,prs in enumerate(all_prims):
    img=rasterize_prims(prs)
    # composite: contour0 adds, contour1 subtracts
    if ci==0:
        vec=Image.eval(vec, lambda v,i=img: max(v,i.getpixel((0,0)))) if False else None
# simpler: draw contour0 white onto vec, contour1 black onto vec
vec=Image.new('L',(W,H),0)
dr0=ImageDraw.Draw(vec)
# redraw contour0
cur=None; poly=[]
for pr in all_prims[0]:
    if pr[0]=='start': cur=(pr[1],pr[2]); poly=[cur]
    elif pr[0]=='line': poly.append((pr[1],pr[2]))
    elif pr[0]=='arc':
        _,cx,cy,r,a1,a2,sweep=pr
        steps=max(8,int(abs(sweep)/360*60)+4)
        for s in range(steps+1):
            frac=s/steps
            ang=a1+(a2-a1)*frac if sweep>0 else a1-(a1-a2)*frac
            poly.append((cx+r*math.cos(math.radians(ang)),cy+r*math.sin(math.radians(ang))))
    elif pr[0]=='close':
        if len(poly)>=3: dr0.polygon(poly,fill=255)
        cur=None;poly=[]
# contour1 cut hole
dr1=ImageDraw.Draw(vec)
cur=None;poly=[]
for pr in all_prims[1]:
    if pr[0]=='start': cur=(pr[1],pr[2]); poly=[cur]
    elif pr[0]=='line': poly.append((pr[1],pr[2]))
    elif pr[0]=='arc':
        _,cx,cy,r,a1,a2,sweep=pr
        steps=max(8,int(abs(sweep)/360*60)+4)
        for s in range(steps+1):
            frac=s/steps
            ang=a1+(a2-a1)*frac if sweep>0 else a1-(a1-a2)*frac
            poly.append((cx+r*math.cos(math.radians(ang)),cy+r*math.sin(math.radians(ang))))
    elif pr[0]=='close':
        if len(poly)>=3: dr1.polygon(poly,fill=0)
        cur=None;poly=[]
arr=np.array(vec)
vecmask=(arr>128).astype(np.uint8)
inter=int(((mask==1)&(vecmask==1)).sum()); union=int(((mask==1)|(vecmask==1)).sum())
iou=inter/union
print(f'arc-path IOU={iou:.4f} mark_px={int(mask.sum())} vec_px={int(vecmask.sum())}')

diff=np.zeros((H,W,3),dtype=np.uint8)
diff[mask==1]=[0,255,0]; diff[vecmask==1]=[255,0,0]
Image.fromarray(diff).save('docs/brand/logo_diff.png')
ref_rgb=np.stack([mask*255]*3,axis=-1)
side=np.concatenate([ref_rgb, np.stack([arr*255]*3,axis=-1), diff],axis=1)
Image.fromarray(side).save('docs/brand/logo-comparison.png')
print('saved traced_arc.svg + logo-comparison.png + logo_diff.png')
