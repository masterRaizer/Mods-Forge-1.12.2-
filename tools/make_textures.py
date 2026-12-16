"""Draws the boombox textures (32x32, used on a 16-unit model)."""
import math
import sys
from PIL import Image, ImageDraw

out = sys.argv[1]
S = 32

BODY = (34, 36, 40, 255)
BODY_HI = (54, 57, 63, 255)
BODY_LO = (22, 23, 26, 255)
GRILLE = (16, 16, 18, 255)
CHROME = (170, 176, 184, 255)
ACCENT = (29, 185, 84, 255)


def bevel(img, box):
    d = ImageDraw.Draw(img)
    x0, y0, x1, y1 = box
    d.rectangle(box, fill=BODY)
    d.line([(x0, y0), (x1, y0)], fill=BODY_HI)
    d.line([(x0, y0), (x0, y1)], fill=BODY_HI)
    d.line([(x0, y1), (x1, y1)], fill=BODY_LO)
    d.line([(x1, y0), (x1, y1)], fill=BODY_LO)


def speaker(img, cx, cy, r):
    px = img.load()
    for y in range(S):
        for x in range(S):
            dx, dy = x + 0.5 - cx, y + 0.5 - cy
            d = math.hypot(dx, dy)
            if d <= r:
                if d > r - 1.0:
                    px[x, y] = CHROME
                elif d > r - 1.8:
                    px[x, y] = (60, 62, 66, 255)
                else:
                    # grille dots
                    px[x, y] = (40, 42, 46, 255) if (x + y) % 2 == 0 else GRILLE


front = Image.new("RGBA", (S, S), BODY)
bevel(front, (0, 0, S - 1, S - 1))
d = ImageDraw.Draw(front)
# face area used by the model: u 1..15, v 7..16  -> px x 2..30, y 14..32
d.rectangle((2, 14, 29, 15), fill=BODY_HI)                 # top trim
speaker(front, 8, 23, 5.4)
speaker(front, 24, 23, 5.4)
d.rectangle((13, 17, 18, 22), fill=(12, 12, 14, 255))      # cassette window
d.rectangle((14, 18, 17, 21), fill=(70, 60, 50, 255))
d.point((15, 19), fill=CHROME)
d.point((16, 20), fill=CHROME)
for i, c in enumerate([ACCENT, CHROME, CHROME, CHROME]):  # buttons
    d.rectangle((13 + i * 1 + i // 2, 25, 13 + i * 1 + i // 2, 26), fill=c)
d.rectangle((13, 28, 18, 29), fill=(20, 60, 36, 255))     # small display
d.point((14, 28), fill=ACCENT)
d.point((16, 28), fill=ACCENT)
front.save(f"{out}/boombox_front.png")

side = Image.new("RGBA", (S, S), BODY)
bevel(side, (0, 0, S - 1, S - 1))
d = ImageDraw.Draw(side)
for y in range(17, 30, 3):
    d.line([(4, y), (S - 5, y)], fill=BODY_LO)
side.save(f"{out}/boombox_side.png")

top = Image.new("RGBA", (S, S), BODY)
bevel(top, (0, 0, S - 1, S - 1))
d = ImageDraw.Draw(top)
for x in range(4, S - 4, 4):
    d.rectangle((x, 12, x + 1, 19), fill=BODY_LO)
d.rectangle((26, 9, 28, 10), fill=ACCENT)
top.save(f"{out}/boombox_top.png")

handle = Image.new("RGBA", (S, S), CHROME)
d = ImageDraw.Draw(handle)
for y in range(0, S, 4):
    d.line([(0, y), (S - 1, y)], fill=(120, 126, 134, 255))
handle.save(f"{out}/boombox_handle.png")

cone = Image.new("RGBA", (S, S), (0, 0, 0, 0))
px = cone.load()
c = S / 2
for y in range(S):
    for x in range(S):
        dd = math.hypot(x + 0.5 - c, y + 0.5 - c) / (S / 2)
        if dd <= 1:
            if dd > 0.9:
                px[x, y] = (190, 196, 204, 255)
            elif dd < 0.22:
                px[x, y] = (29, 185, 84, 255)
            else:
                ring = int(dd * 10) % 2
                v = 46 + ring * 14
                px[x, y] = (v, v + 2, v + 6, 235)
cone.save(f"{out}/speaker_cone.png")
print("ok")
