"""Generate the three logo VectorDrawables from the traced reference geometry.

Source of truth: docs/brand/contours.json (traced from easychat_logo.png,
IoU 0.9953 vs the reference PNG). Scaled to a 108x108 viewport and fit so ALL
opaque pixels sit inside the adaptive-icon safe zone (central 66dp) and inside
the circular safe-zone mask (radius 33) with margin.
"""
import json, math

SRC = 'docs/brand/contours.json'
OUT_DIR = 'app/src/main/res/drawable'
contours = json.load(open(SRC))  # [[x,y]...] in 1254px canvas
SCALE_TO_108 = 108.0 / 1254.0

def scale_pts(pts, s):
    return [[x*s, y*s] for x, y in pts]

scaled = [scale_pts(c, SCALE_TO_108) for c in contours]

# bounding box
allx = [p[0] for c in scaled for p in c]
ally = [p[1] for c in scaled for p in c]
minx, maxx = min(allx), max(allx)
miny, maxy = min(ally), max(ally)
cx = (minx+maxx)/2; cy = (miny+maxy)/2
print('unscaled108 bbox x[%0.2f,%0.2f] y[%0.2f,%0.2f] center(%0.2f,%0.2f)' % (minx,maxx,miny,maxy,cx,cy))
print('unscaled108 w=%0.2f h=%0.2f' % (maxx-minx, maxy-miny))

# enclosing circle radius about icon center (54,54)
ICX, ICY = 54.0, 54.0
maxdist = max(math.hypot(p[0]-ICX, p[1]-ICY) for c in scaled for p in c)
print('enclosing radius about (54,54): %0.2f' % maxdist)

# Fit so enclosing radius = 30 (margin inside the 33dp safe-zone circle),
# which also guarantees fit inside the 66dp safe-zone square [21,87]^2.
TARGET_R = 30.0
s2 = TARGET_R / maxdist
print('extra scale s2=%0.4f' % s2)

final = [[[p[0]*s2, p[1]*s2] for p in c] for c in scaled]
# recenter bounding-box center to (54,54)
allx = [p[0] for c in final for p in c]
ally = [p[1] for c in final for p in c]
bcx = (min(allx)+max(allx))/2; bcy = (min(ally)+max(ally))/2
dx, dy = ICX-bcx, ICY-bcy
final = [[[p[0]+dx, p[1]+dy] for p in c] for c in final]

allx = [p[0] for c in final for p in c]
ally = [p[1] for c in final for p in c]
minx, maxx = min(allx), max(allx)
miny, maxy = min(ally), max(ally)
md = max(math.hypot(p[0]-ICX, p[1]-ICY) for c in final for p in c)
print('final bbox x[%0.2f,%0.2f] y[%0.2f,%0.2f] maxdist=%0.2f' % (minx,maxx,miny,maxy,md))
print('fits safe-zone square [21,87]:', minx>=21 and maxx<=87 and miny>=21 and maxy<=87)
print('fits circle radius 33:', md<=33)

def fmt(p): return '%0.3f,%0.3f' % (p[0], p[1])
def path_d(pts):
    d = 'M ' + fmt(pts[0])
    for q in pts[1:]:
        d += ' L ' + fmt(q)
    d += ' Z'
    return d

paths = [path_d(c) for c in final]

# combine outer + inner into ONE path with fillType evenOdd (ring with hole)
mark_path = paths[0] + ' ' + paths[1]

xml_header = '<?xml version="1.0" encoding="utf-8"?>\n'
vector_open = '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="108dp"\n    android:height="108dp"\n    android:viewportWidth="108"\n    android:viewportHeight="108">\n'
vector_close = '</vector>\n'

def path_el(d, fill, name=''):
    nm = ' android:name="%s"' % name if name else ''
    return ('    <path%s\n' % nm) + '        android:pathData="%s"\n' % d + \
           '        android:fillColor="%s"\n' % fill + \
           '        android:fillType="evenOdd"/>\n'

# a) ic_logo_mark: solid tinted mark (app tints via colorPrimary on tonal surface)
mark = xml_header + vector_open + path_el(mark_path, '#FFFFFF', 'logo') + vector_close
open(f'{OUT_DIR}/ic_logo_mark.xml','w').write(mark)

# b) ic_logo_monochrome: alpha-only (same geometry; Android uses alpha as mask)
mono = xml_header + vector_open + path_el(mark_path, '#FFFFFF', 'logo_mono') + vector_close
open(f'{OUT_DIR}/ic_logo_monochrome.xml','w').write(mono)

# c) ic_stat_logo: notification glyph, same geometry (filled silhouette reads at 24dp)
stat = xml_header + vector_open + path_el(mark_path, '#FFFFFF', 'logo_stat') + vector_close
open(f'{OUT_DIR}/ic_stat_logo.xml','w').write(stat)

json.dump(paths, open('docs/brand/paths_final.json','w'))
print('wrote ic_logo_mark.xml, ic_logo_monochrome.xml, ic_stat_logo.xml')
