"""Render the 512x512 Play Store icon: white mark on indigo background."""
from PIL import Image, ImageDraw
import numpy as np, math, json

contours = json.load(open('docs/brand/contours.json'))  # 1254px canvas
SC = 512.0 / 1254.0  # map to 512 canvas
norm = [[[p[0]*SC, p[1]*SC] for p in c] for c in contours]
cx, cy = 256.0, 256.0
maxdist = max(math.hypot(p[0]-cx, p[1]-cy) for c in norm for p in c)
print('ref enclosing radius on 512 canvas', round(maxdist, 1))

target_r = 0.82 * 256  # stay inside inscribed circle with margin
s = target_r / maxdist
print('scale', round(s, 4))

img = Image.new('RGB', (512, 512), (0x4F, 0x46, 0xE5))  # indigo background
dr = ImageDraw.Draw(img)
for c in norm:
    pts = [(cx + (p[0]-cx)*s, cy + (p[1]-cy)*s) for p in c]
    if len(pts) >= 3:
        dr.polygon(pts, fill=(255, 255, 255))
img.save('docs/brand/play-store-icon-512.png')
print('saved docs/brand/play-store-icon-512.png')

arr = np.array(img.convert('L'))
ys, xs = np.where(arr > 128)
print('mark bbox on 512: x', xs.min(), xs.max(), 'y', ys.min(), ys.max())
ocx, ocy = 256.0, 256.0
md = max(math.hypot(x-ocx, y-ocy) for x, y in zip(xs, ys))
print('mark enclosing radius on 512:', round(md, 1), '(inscribed radius 256, target', round(target_r,1), ')')
