#!/usr/bin/env python3
"""
Makes the sticker pictures and the sticker list of the Dictate keyboard. Everything here is original artwork drawn by this script
(simple round characters, faces, animals and props). Nothing of another keyboard, app or sticker pack is used.

Output:
  app/src/main/assets/stickers/<id>.png     one 384 x 384 picture per sticker (transparent background, white sticker border)
  app/src/main/assets/sticker_data.txt      the sticker list: English names, categories and English search words only

Run:  python3 tools/build_stickers.py      (needs Pillow; DejaVu Sans Bold or any bold TTF font for the captions)
"""
import math
import os
import sys
from PIL import Image, ImageDraw, ImageFont, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
OUT_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "stickers")
LIST_FILE = os.path.join(ROOT, "app", "src", "main", "assets", "sticker_data.txt")

SIZE = 384
SS = 3                      # supersampling for smooth edges
W = SIZE * SS
INK = (43, 33, 38, 255)
WHITE = (255, 255, 255, 255)

FONT_CANDIDATES = [
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "/usr/share/fonts/truetype/google-fonts/Poppins-Bold.ttf",
    "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
]


def font(px):
    for p in FONT_CANDIDATES:
        if os.path.exists(p):
            return ImageFont.truetype(p, px)
    return ImageFont.load_default()


def S(v):
    """design units (0..384) to supersampled pixels"""
    return v * SS


# ------------------------------------------------------------------ colours
YELLOW = (255, 208, 64, 255)
ORANGE = (255, 159, 67, 255)
PINK = (255, 143, 171, 255)
RED = (235, 77, 75, 255)
BLUE = (99, 179, 237, 255)
GREEN = (125, 206, 130, 255)
PURPLE = (178, 139, 224, 255)
TEAL = (88, 200, 190, 255)
BROWN = (176, 124, 84, 255)
GRAY = (176, 190, 197, 255)
CREAM = (255, 244, 222, 255)
BLACKISH = (60, 52, 58, 255)
HEART = (240, 70, 100, 255)
CHEEK = (255, 120, 120, 150)


class Canvas:
    def __init__(self):
        self.im = Image.new("RGBA", (W, W), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)

    # primitives (all in design units)
    def circle(self, cx, cy, r, fill=None, outline=None, width=0):
        self.d.ellipse([S(cx - r), S(cy - r), S(cx + r), S(cy + r)], fill=fill, outline=outline, width=S(width) if width else 0)

    def ellipse(self, cx, cy, rx, ry, fill=None, outline=None, width=0):
        self.d.ellipse([S(cx - rx), S(cy - ry), S(cx + rx), S(cy + ry)], fill=fill, outline=outline, width=S(width) if width else 0)

    def rect(self, x0, y0, x1, y1, fill=None, outline=None, width=0, r=0):
        box = [S(x0), S(y0), S(x1), S(y1)]
        if r:
            self.d.rounded_rectangle(box, radius=S(r), fill=fill, outline=outline, width=S(width) if width else 0)
        else:
            self.d.rectangle(box, fill=fill, outline=outline, width=S(width) if width else 0)

    def poly(self, pts, fill=None, outline=None, width=0):
        p = [(S(x), S(y)) for x, y in pts]
        self.d.polygon(p, fill=fill)
        if outline:
            self.d.line(p + [p[0]], fill=outline, width=S(width), joint="curve")

    def line(self, pts, fill=INK, width=6):
        p = [(S(x), S(y)) for x, y in pts]
        self.d.line(p, fill=fill, width=S(width), joint="curve")
        r = S(width) / 2
        for x, y in (p[0], p[-1]):
            self.d.ellipse([x - r, y - r, x + r, y + r], fill=fill)

    def arc(self, cx, cy, rx, ry, a0, a1, fill=INK, width=6):
        pts = []
        n = 40
        for i in range(n + 1):
            a = math.radians(a0 + (a1 - a0) * i / n)
            pts.append((cx + rx * math.cos(a), cy + ry * math.sin(a)))
        self.line(pts, fill, width)

    def text(self, cx, cy, s, px, fill=INK, stroke=None):
        f = font(S(px))
        if stroke:
            self.d.text((S(cx), S(cy)), s, font=f, fill=fill, anchor="mm", stroke_width=S(3), stroke_fill=stroke)
        else:
            self.d.text((S(cx), S(cy)), s, font=f, fill=fill, anchor="mm")

    def heart(self, cx, cy, size, fill=HEART, outline=None):
        pts = []
        for i in range(0, 361, 6):
            t = math.radians(i)
            x = 16 * math.sin(t) ** 3
            y = -(13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t))
            pts.append((cx + x * size / 34, cy + y * size / 34))
        self.poly(pts, fill=fill, outline=outline, width=2 if outline else 0)

    def star(self, cx, cy, r, fill=YELLOW, outline=None, points=5):
        pts = []
        for i in range(points * 2):
            a = -math.pi / 2 + i * math.pi / points
            rr = r if i % 2 == 0 else r * 0.45
            pts.append((cx + rr * math.cos(a), cy + rr * math.sin(a)))
        self.poly(pts, fill=fill, outline=outline, width=3 if outline else 0)

    def sparkle(self, cx, cy, r, fill=WHITE):
        pts = []
        for i in range(8):
            a = -math.pi / 2 + i * math.pi / 4
            rr = r if i % 2 == 0 else r * 0.28
            pts.append((cx + rr * math.cos(a), cy + rr * math.sin(a)))
        self.poly(pts, fill=fill)

    def finish(self):
        """downscale, then add the white sticker border around everything that was drawn"""
        im = self.im.resize((SIZE, SIZE), Image.LANCZOS)
        alpha = im.split()[3]
        grow = alpha.filter(ImageFilter.GaussianBlur(7)).point(lambda v: 255 if v > 6 else 0).filter(ImageFilter.GaussianBlur(1.2))
        white = Image.new("RGBA", im.size, (255, 255, 255, 255))
        white.putalpha(grow)
        shadow = Image.new("RGBA", im.size, (0, 0, 0, 0))
        shadow.putalpha(grow.filter(ImageFilter.GaussianBlur(3)).point(lambda v: int(v * 0.22)))
        out = Image.new("RGBA", im.size, (0, 0, 0, 0))
        out.alpha_composite(shadow, (0, 3))
        out.alpha_composite(white)
        out.alpha_composite(im)
        return out


# ------------------------------------------------------------------ face parts
FC = (192, 176)       # centre of the face area
FR = 118              # face radius


def eyes(c, kind, ex=44, ey=-14, cx=None, cy=None):
    cx = FC[0] if cx is None else cx
    cy = FC[1] if cy is None else cy
    L, R = (cx - ex, cy + ey), (cx + ex, cy + ey)
    if kind == "dot":
        for x, y in (L, R):
            c.circle(x, y, 11, fill=INK)
            c.circle(x + 4, y - 4, 3.5, fill=WHITE)
    elif kind == "big":
        for x, y in (L, R):
            c.circle(x, y, 17, fill=WHITE, outline=INK, width=4)
            c.circle(x, y + 1, 9, fill=INK)
            c.circle(x + 3, y - 3, 3, fill=WHITE)
    elif kind == "happy":              # ^ ^
        for x, y in (L, R):
            c.arc(x, y + 8, 15, 15, 200, 340, width=7)
    elif kind == "closed":             # - -  (soft curve down)
        for x, y in (L, R):
            c.arc(x, y - 6, 15, 12, 20, 160, width=7)
    elif kind == "squint":             # > <
        c.line([(L[0] - 12, L[1] - 12), (L[0] + 10, L[1]), (L[0] - 12, L[1] + 12)], width=7)
        c.line([(R[0] + 12, R[1] - 12), (R[0] - 10, R[1]), (R[0] + 12, R[1] + 12)], width=7)
    elif kind == "wink":
        c.circle(L[0], L[1], 11, fill=INK)
        c.circle(L[0] + 4, L[1] - 4, 3.5, fill=WHITE)
        c.arc(R[0], R[1] + 6, 15, 14, 200, 340, width=7)
    elif kind == "hearts":
        for x, y in (L, R):
            c.heart(x, y + 2, 38, fill=HEART)
            c.circle(x - 6, y - 6, 3, fill=WHITE)
    elif kind == "stars":
        for x, y in (L, R):
            c.star(x, y, 22, fill=YELLOW, outline=INK)
    elif kind == "cry":
        for x, y in (L, R):
            c.circle(x, y, 11, fill=INK)
            c.circle(x + 4, y - 4, 3.5, fill=WHITE)
    elif kind == "x":
        for x, y in (L, R):
            c.line([(x - 12, y - 12), (x + 12, y + 12)], width=7)
            c.line([(x - 12, y + 12), (x + 12, y - 12)], width=7)
    elif kind == "angry":
        for x, y in (L, R):
            c.circle(x, y + 4, 11, fill=INK)
            c.circle(x + 3, y + 1, 3, fill=WHITE)
        c.line([(L[0] - 22, L[1] - 24), (L[0] + 16, L[1] - 8)], width=9)
        c.line([(R[0] + 22, R[1] - 24), (R[0] - 16, R[1] - 8)], width=9)
    elif kind == "sad":
        for x, y in (L, R):
            c.circle(x, y + 4, 11, fill=INK)
            c.circle(x + 4, y, 3.5, fill=WHITE)
        c.line([(L[0] - 18, L[1] - 10), (L[0] + 14, L[1] - 24)], width=7)
        c.line([(R[0] + 18, R[1] - 10), (R[0] - 14, R[1] - 24)], width=7)
    elif kind == "sleepy":
        for x, y in (L, R):
            c.line([(x - 15, y), (x + 15, y)], width=7)
    elif kind == "spiral":
        for x, y in (L, R):
            pts = []
            for i in range(60):
                a = i * 0.45
                r = 2 + i * 0.32
                pts.append((x + r * math.cos(a), y + r * math.sin(a)))
            c.line(pts, width=4)
    elif kind == "shades":
        c.rect(L[0] - 26, L[1] - 14, L[0] + 22, L[1] + 18, fill=INK, r=10)
        c.rect(R[0] - 22, R[1] - 14, R[0] + 26, R[1] + 18, fill=INK, r=10)
        c.line([(L[0] + 20, L[1] - 4), (R[0] - 20, R[1] - 4)], width=6)
        c.line([(L[0] - 18, L[1] - 6), (L[0] - 14, L[1] - 6)], fill=(255, 255, 255, 200), width=4)
        c.line([(R[0] - 18, R[1] - 6), (R[0] - 14, R[1] - 6)], fill=(255, 255, 255, 200), width=4)
    elif kind == "side":               # rolling eyes up
        for x, y in (L, R):
            c.circle(x, y, 17, fill=WHITE, outline=INK, width=4)
            c.circle(x + 5, y - 9, 8, fill=INK)
    elif kind == "tiny":               # tiny shocked eyes
        for x, y in (L, R):
            c.circle(x, y, 17, fill=WHITE, outline=INK, width=4)
            c.circle(x, y, 4, fill=INK)
    elif kind == "dollar":
        for x, y in (L, R):
            c.text(x, y, "$", 36, fill=(40, 140, 70, 255))
    elif kind == "relief":             # content, curved down
        for x, y in (L, R):
            c.arc(x, y - 2, 15, 10, 15, 165, width=7)


def mouth(c, kind, cx=None, cy=None):
    cx = FC[0] if cx is None else cx
    cy = FC[1] if cy is None else cy
    y = cy + 40
    if kind == "smile":
        c.arc(cx, y - 24, 40, 34, 30, 150, width=7)
    elif kind == "grin":
        c.d.pieslice([S(cx - 44), S(y - 38), S(cx + 44), S(y + 34)], 0, 180, fill=INK)
        c.d.pieslice([S(cx - 30), S(y - 6), S(cx + 30), S(y + 30)], 0, 180, fill=RED)
        c.rect(cx - 38, y - 2, cx + 38, y + 10, fill=WHITE) if False else None
        c.d.chord([S(cx - 44), S(y - 38), S(cx + 44), S(y + 34)], 10, 170, fill=INK)
        c.rect(cx - 36, y - 2, cx + 36, y + 9, fill=WHITE, r=4)
    elif kind == "open":
        c.ellipse(cx, y + 2, 38, 30, fill=INK)
        c.ellipse(cx, y + 16, 22, 11, fill=RED)
        c.rect(cx - 30, y - 24, cx + 30, y - 12, fill=WHITE, r=5)
    elif kind == "laugh":
        c.d.chord([S(cx - 52), S(y - 52), S(cx + 52), S(y + 38)], 0, 180, fill=INK)
        c.d.chord([S(cx - 32), S(y - 12), S(cx + 32), S(y + 34)], 0, 180, fill=RED)
        c.rect(cx - 46, y - 18, cx + 46, y - 6, fill=WHITE, r=5)
    elif kind == "frown":
        c.arc(cx, y + 28, 36, 28, 210, 330, width=7)
    elif kind == "small_o":
        c.ellipse(cx, y + 6, 13, 17, fill=INK)
    elif kind == "big_o":
        c.ellipse(cx, y + 10, 24, 34, fill=INK)
        c.ellipse(cx, y + 22, 14, 12, fill=RED)
    elif kind == "flat":
        c.line([(cx - 30, y + 6), (cx + 30, y + 6)], width=7)
    elif kind == "wavy":
        pts = [(cx - 40 + i * 5, y + 8 + 6 * math.sin(i * 0.9)) for i in range(17)]
        c.line(pts, width=6)
    elif kind == "tongue":
        c.d.chord([S(cx - 44), S(y - 34), S(cx + 44), S(y + 34)], 0, 180, fill=INK)
        c.rect(cx - 16, y + 6, cx + 16, y + 46, fill=PINK, outline=INK, width=4, r=14)
        c.line([(cx, y + 12), (cx, y + 34)], fill=INK, width=3)
    elif kind == "teeth":
        c.rect(cx - 46, y - 10, cx + 46, y + 28, fill=WHITE, outline=INK, width=6, r=12)
        c.line([(cx - 46, y + 9), (cx + 46, y + 9)], width=4)
        for k in (-23, 0, 23):
            c.line([(cx + k, y - 10), (cx + k, y + 28)], width=4)
    elif kind == "kiss":
        c.ellipse(cx + 4, y + 6, 12, 14, fill=HEART, outline=INK, width=4)
    elif kind == "smirk":
        c.line([(cx - 34, y + 2), (cx + 6, y + 8), (cx + 38, y - 12)], width=7)
    elif kind == "zip":
        c.rect(cx - 50, y - 2, cx + 50, y + 16, fill=GRAY, outline=INK, width=4, r=5)
        for k in range(-44, 48, 12):
            c.line([(cx + k, y), (cx + k, y + 14)], width=3)
        c.circle(cx + 54, y + 7, 8, fill=YELLOW, outline=INK, width=3)
    elif kind == "gritted":
        c.rect(cx - 40, y - 6, cx + 40, y + 24, fill=WHITE, outline=INK, width=6, r=8)
        c.line([(cx - 40, y + 9), (cx + 40, y + 9)], width=4)
        for k in (-20, 0, 20):
            c.line([(cx + k, y - 6), (cx + k, y + 24)], width=4)
    elif kind == "sweet":
        c.arc(cx, y - 14, 26, 18, 30, 150, width=7)
    elif kind == "wobble":
        c.arc(cx - 16, y + 10, 18, 10, 200, 340, width=6)
        c.arc(cx + 16, y + 10, 18, 10, 20, 160, width=6)


def cheeks(c, dx=70, dy=26):
    c.ellipse(FC[0] - dx, FC[1] + dy, 20, 12, fill=CHEEK)
    c.ellipse(FC[0] + dx, FC[1] + dy, 20, 12, fill=CHEEK)


def tear(c, x, y, big=False):
    s = 1.5 if big else 1.0
    c.poly([(x, y - 18 * s), (x + 11 * s, y + 4 * s), (x, y + 14 * s), (x - 11 * s, y + 4 * s)], fill=BLUE)
    c.circle(x, y + 5 * s, 11 * s, fill=BLUE)
    c.circle(x - 3 * s, y + 1 * s, 3 * s, fill=WHITE)


def stream(c, x, y):
    c.rect(x - 8, y, x + 8, y + 64, fill=BLUE, r=8)
    c.rect(x - 3, y + 4, x + 1, y + 40, fill=(255, 255, 255, 140), r=2)


def sweat(c, x, y):
    c.poly([(x, y - 22), (x + 12, y + 2), (x - 12, y + 2)], fill=(150, 210, 250, 255))
    c.circle(x, y + 5, 12, fill=(150, 210, 250, 255))
    c.circle(x - 4, y + 2, 3.5, fill=WHITE)


def blob(c, color, rx=FR, ry=None, cx=None, cy=None, top=None):
    cx = FC[0] if cx is None else cx
    cy = FC[1] if cy is None else cy
    ry = rx if ry is None else ry
    c.ellipse(cx, cy, rx, ry, fill=color, outline=INK, width=6)
    # soft highlight
    c.arc(cx - rx * 0.45, cy - ry * 0.5, rx * 0.35, ry * 0.3, 190, 260, fill=(255, 255, 255, 120), width=8)


def banner(c, label, color=WHITE, ink=INK, y=346):
    f = font(S(30))
    # shrink to fit
    size = 30
    while True:
        f = font(S(size))
        box = c.d.textbbox((0, 0), label, font=f)
        if (box[2] - box[0]) / SS <= 330 or size <= 14:
            break
        size -= 2
    tw = (box[2] - box[0]) / SS
    c.rect(192 - tw / 2 - 16, y - 20, 192 + tw / 2 + 16, y + 20, fill=color, outline=INK, width=4, r=20)
    c.d.text((S(192), S(y)), label, font=f, fill=ink, anchor="mm")


# ------------------------------------------------------------------ props (drawn behind or on top of the face)
def p_hearts(c, pts=((70, 90, 40), (318, 80, 30), (330, 190, 24))):
    for x, y, s in pts:
        c.heart(x, y, s, fill=HEART, outline=INK)


def p_sparkles(c, pts=((64, 86, 20), (324, 96, 24), (336, 200, 14), (52, 200, 14))):
    for x, y, r in pts:
        c.sparkle(x, y, r, fill=(255, 248, 190, 255))
        c.d.polygon([(S(x), S(y - r * 0.2)), (S(x), S(y - r * 0.2))], fill=WHITE)


def p_party_hat(c, x=192, y=62, color=PINK):
    c.poly([(x - 46, y + 52), (x, y - 40), (x + 46, y + 52)], fill=color, outline=INK, width=5)
    c.line([(x - 26, y + 22), (x + 26, y + 22)], fill=WHITE, width=6)
    c.circle(x, y - 42, 11, fill=YELLOW, outline=INK, width=4)


def p_crown(c, x=192, y=70):
    c.poly([(x - 56, y + 40), (x - 62, y - 18), (x - 30, y + 10), (x, y - 34), (x + 30, y + 10), (x + 62, y - 18), (x + 56, y + 40)],
           fill=YELLOW, outline=INK, width=5)
    for dx in (-30, 0, 30):
        c.circle(x + dx, y + 24, 6, fill=RED, outline=INK, width=2)


def p_confetti(c, seed=1):
    cols = [RED, BLUE, GREEN, YELLOW, PURPLE, ORANGE, PINK]
    pts = [(46, 64), (96, 34), (160, 24), (230, 30), (300, 40), (346, 78), (36, 150), (352, 150), (70, 250), (330, 250),
           (118, 56), (270, 62), (56, 110), (340, 112)]
    for i, (x, y) in enumerate(pts):
        col = cols[(i + seed) % len(cols)]
        if i % 3 == 0:
            c.circle(x, y, 7, fill=col)
        elif i % 3 == 1:
            c.rect(x - 8, y - 4, x + 8, y + 4, fill=col, r=2)
        else:
            c.poly([(x, y - 9), (x + 8, y + 7), (x - 8, y + 7)], fill=col)


def p_flame(c, x, y, s=1.0):
    c.poly([(x, y - 44 * s), (x + 26 * s, y - 4 * s), (x + 20 * s, y + 24 * s), (x, y + 32 * s), (x - 20 * s, y + 24 * s), (x - 28 * s, y - 6 * s),
            (x - 10 * s, y - 16 * s)], fill=ORANGE, outline=INK, width=4)
    c.poly([(x, y - 10 * s), (x + 12 * s, y + 14 * s), (x, y + 26 * s), (x - 12 * s, y + 14 * s)], fill=YELLOW)


def p_steam(c, x, y):
    for dx in (-1, 1):
        c.arc(x + dx * 36, y, 14, 18, 90, 330, fill=GRAY, width=6)


def p_zzz(c, x=312, y=82):
    c.text(x, y, "Z", 40, fill=(80, 110, 200, 255))
    c.text(x + 30, y - 30, "z", 30, fill=(80, 110, 200, 255))
    c.text(x + 52, y - 54, "z", 22, fill=(80, 110, 200, 255))


def p_cloud(c, x=192, y=70, rain=False):
    for dx, dy, r in ((-40, 6, 30), (0, -10, 38), (42, 6, 30)):
        c.circle(x + dx, y + dy, r, fill=(190, 205, 215, 255), outline=INK, width=4)
    c.rect(x - 60, y + 8, x + 70, y + 34, fill=(190, 205, 215, 255))
    if rain:
        for dx in (-34, 0, 34):
            c.line([(x + dx, y + 46), (x + dx - 8, y + 70)], fill=BLUE, width=6)


def p_flower(c, x, y, r=18, color=PINK, mid=YELLOW):
    for i in range(6):
        a = i * math.pi / 3
        c.circle(x + math.cos(a) * r, y + math.sin(a) * r, r * 0.72, fill=color, outline=INK, width=3)
    c.circle(x, y, r * 0.65, fill=mid, outline=INK, width=3)


def p_rose(c, x, y):
    c.line([(x, y + 6), (x - 4, y + 96)], fill=(70, 150, 80, 255), width=8)
    c.poly([(x - 4, y + 60), (x - 40, y + 44), (x - 22, y + 72)], fill=GREEN, outline=INK, width=3)
    c.circle(x, y - 6, 34, fill=RED, outline=INK, width=5)
    c.arc(x, y - 6, 20, 20, 40, 330, fill=INK, width=4)
    c.arc(x, y - 6, 9, 9, 100, 380, fill=INK, width=4)


def p_thumb(c, x, y, color=YELLOW, s=1.0, flip=False):
    """a thumbs-up hand (own drawing)"""
    k = -1 if flip else 1
    def X(v): return x + v * s * k
    c.rect(X(-30) if not flip else X(30), y - 10 * s, X(2) if not flip else X(-2), y + 56 * s, fill=BLUE, outline=INK, width=5, r=6) if False else None
    c.rect(min(X(-34), X(-4)), y, max(X(-34), X(-4)), y + 58 * s, fill=BLUE, outline=INK, width=5, r=6)
    pts = [(X(0), y + 6 * s), (X(8), y - 38 * s), (X(26), y - 50 * s), (X(34), y - 36 * s), (X(26), y - 10 * s), (X(60), y - 8 * s),
           (X(66), y + 12 * s), (X(60), y + 28 * s), (X(64), y + 44 * s), (X(54), y + 58 * s), (X(0), y + 58 * s)]
    c.poly(pts, fill=color, outline=INK, width=5)
    for dy in (14, 30, 46):
        c.line([(X(24), y + dy * s), (X(52), y + dy * s)], width=3)


def p_balloons(c, x=192, y=70):
    for dx, col in ((-52, RED), (0, BLUE), (52, YELLOW)):
        c.line([(x + dx, y + 36), (x + dx * 0.3, y + 108)], fill=INK, width=3)
        c.ellipse(x + dx, y, 28, 36, fill=col, outline=INK, width=5)
        c.ellipse(x + dx - 10, y - 12, 6, 9, fill=(255, 255, 255, 160))


def p_trophy(c, x=192, y=210):
    c.arc(x - 52, y - 24, 22, 28, 90, 270, width=8)
    c.arc(x + 52, y - 24, 22, 28, -90, 90, width=8)
    c.poly([(x - 54, y - 58), (x + 54, y - 58), (x + 40, y + 10), (x + 14, y + 30), (x - 14, y + 30), (x - 40, y + 10)], fill=YELLOW, outline=INK, width=6)
    c.rect(x - 10, y + 28, x + 10, y + 56, fill=YELLOW, outline=INK, width=5)
    c.rect(x - 44, y + 54, x + 44, y + 78, fill=BROWN, outline=INK, width=5, r=6)
    c.star(x, y - 18, 20, fill=WHITE, outline=INK)


def p_gift(c, x=192, y=180):
    c.rect(x - 70, y - 20, x + 70, y + 80, fill=RED, outline=INK, width=6, r=8)
    c.rect(x - 76, y - 48, x + 76, y - 14, fill=PINK, outline=INK, width=6, r=8)
    c.rect(x - 12, y - 48, x + 12, y + 80, fill=YELLOW, outline=INK, width=4)
    c.arc(x - 24, y - 66, 24, 18, 0, 360, width=6)
    c.arc(x + 24, y - 66, 24, 18, 0, 360, width=6)


def p_cake(c, x=192, y=170):
    c.rect(x - 88, y + 10, x + 88, y + 96, fill=CREAM, outline=INK, width=6, r=14)
    c.rect(x - 88, y + 10, x + 88, y + 44, fill=PINK, outline=INK, width=6, r=14)
    for dx in (-56, -18, 20, 58):
        c.circle(x + dx, y + 48, 10, fill=PINK, outline=INK, width=3)
    for dx in (-44, 0, 44):
        c.rect(x + dx - 6, y - 40, x + dx + 6, y + 8, fill=BLUE, outline=INK, width=3)
        c.poly([(x + dx, y - 66), (x + dx + 9, y - 46), (x + dx - 9, y - 46)], fill=ORANGE)


def p_moon(c, x=192, y=170, r=90):
    c.circle(x, y, r, fill=YELLOW, outline=INK, width=6)
    c.circle(x + 36, y - 24, r * 0.85, fill=(0, 0, 0, 0))   # placeholder cut (re-drawn below)


# ------------------------------------------------------------------ sticker builders
def face_sticker(label, color=YELLOW, eye="dot", mouth_kind="smile", cheeks_on=False, extras=None, before=None, rx=FR, ry=None, banner_color=WHITE,
                 ey=-14):
    def build(c):
        if before:
            before(c)
        blob(c, color, rx=rx, ry=ry)
        eyes(c, eye, ey=ey)
        mouth(c, mouth_kind)
        if cheeks_on:
            cheeks(c)
        if extras:
            extras(c)
        banner(c, label, color=banner_color)
    return build


def S_(*fs):
    def f(c):
        for g in fs:
            g(c)
    return f


# face sizes: face centre is (192,176) radius 118 -> spans 58..294 vertically; banner at 346.


def tears_both(c):
    tear(c, 148, 212)
    tear(c, 236, 212)


def streams_both(c):
    stream(c, 148, 188)
    stream(c, 236, 188)


# ---- animals ----
def animal(label, color, ears="round", inner=PINK, snout=None, nose=INK, extra=None, eye="dot", mouth_kind="smile"):
    def build(c):
        fx, fy = FC
        # ears first (behind the head)
        if ears == "round":
            for dx in (-82, 82):
                c.circle(fx + dx, fy - 88, 38, fill=color, outline=INK, width=6)
                c.circle(fx + dx, fy - 88, 20, fill=inner)
        elif ears == "cat":
            for sgn in (-1, 1):
                c.poly([(fx + sgn * 104, fy - 40), (fx + sgn * 92, fy - 132), (fx + sgn * 36, fy - 96)], fill=color, outline=INK, width=6)
                c.poly([(fx + sgn * 92, fy - 56), (fx + sgn * 88, fy - 106), (fx + sgn * 54, fy - 88)], fill=inner)
        elif ears == "long":
            for sgn in (-1, 1):
                c.ellipse(fx + sgn * 52, fy - 124, 26, 66, fill=color, outline=INK, width=6)
                c.ellipse(fx + sgn * 52, fy - 120, 12, 46, fill=inner)
        elif ears == "floppy":
            for sgn in (-1, 1):
                c.ellipse(fx + sgn * 112, fy - 14, 30, 70, fill=color, outline=INK, width=6)
        elif ears == "pointy":
            for sgn in (-1, 1):
                c.poly([(fx + sgn * 108, fy - 30), (fx + sgn * 84, fy - 134), (fx + sgn * 28, fy - 100)], fill=color, outline=INK, width=6)
                c.poly([(fx + sgn * 88, fy - 58), (fx + sgn * 78, fy - 108), (fx + sgn * 48, fy - 92)], fill=BLACKISH)
        elif ears == "mane":
            for i in range(14):
                a = i * 2 * math.pi / 14
                c.circle(fx + math.cos(a) * 112, fy + math.sin(a) * 108, 34, fill=ORANGE if False else (200, 120, 50, 255), outline=INK, width=5)
        elif ears == "owl":
            for sgn in (-1, 1):
                c.poly([(fx + sgn * 108, fy - 62), (fx + sgn * 100, fy - 130), (fx + sgn * 50, fy - 100)], fill=color, outline=INK, width=6)
        elif ears == "none":
            pass
        c.ellipse(fx, fy, 118, 108, fill=color, outline=INK, width=6)
        if snout:
            c.ellipse(fx, fy + 44, 54, 40, fill=snout, outline=INK, width=4)
        if extra:
            extra(c)
        eyes(c, eye, ex=44, ey=-12)
        if label in ("Cat", "Fox", "Lion", "Bear", "Dog", "Mouse", "Rabbit", "Monkey", "Pig", "Panda"):
            pass
        # nose and mouth
        ny = fy + 30
        c.ellipse(fx, ny, 14, 10, fill=nose)
        c.line([(fx, ny + 8), (fx, ny + 22)], width=5)
        c.arc(fx - 14, ny + 18, 14, 10, 20, 160, width=5)
        c.arc(fx + 14, ny + 18, 14, 10, 20, 160, width=5)
        banner(c, label)
    return build


def cat_extra(c):
    fx, fy = FC
    for sgn in (-1, 1):
        for k in (-8, 6):
            c.line([(fx + sgn * 62, fy + 40 + k), (fx + sgn * 112, fy + 34 + k * 2)], width=3)


def dog_spot(c):
    fx, fy = FC
    c.ellipse(fx + 56, fy - 40, 34, 30, fill=BROWN)


def panda_patches(c):
    fx, fy = FC
    for sgn in (-1, 1):
        c.ellipse(fx + sgn * 44, fy - 12, 30, 36, fill=BLACKISH)


def panda(label):
    def build(c):
        fx, fy = FC
        for sgn in (-1, 1):
            c.circle(fx + sgn * 84, fy - 86, 34, fill=BLACKISH, outline=INK, width=6)
        c.ellipse(fx, fy, 118, 108, fill=WHITE, outline=INK, width=6)
        for sgn in (-1, 1):
            c.ellipse(fx + sgn * 46, fy - 12, 30, 38, fill=BLACKISH)
            c.circle(fx + sgn * 46, fy - 14, 12, fill=WHITE)
            c.circle(fx + sgn * 46, fy - 12, 7, fill=INK)
            c.circle(fx + sgn * 46 + 3, fy - 16, 2.5, fill=WHITE)
        c.ellipse(fx, fy + 30, 16, 11, fill=BLACKISH)
        c.arc(fx - 14, fy + 46, 14, 10, 20, 160, width=5)
        c.arc(fx + 14, fy + 46, 14, 10, 20, 160, width=5)
        banner(c, label)
    return build


def owl(label):
    def build(c):
        fx, fy = FC
        c.ellipse(fx, fy + 4, 112, 118, fill=BROWN, outline=INK, width=6)
        for sgn in (-1, 1):
            c.poly([(fx + sgn * 100, fy - 66), (fx + sgn * 88, fy - 128), (fx + sgn * 40, fy - 102)], fill=BROWN, outline=INK, width=6)
        c.ellipse(fx, fy + 52, 62, 52, fill=CREAM)
        for dy in (36, 58, 80):
            c.arc(fx, fy + dy, 28, 10, 20, 160, fill=BROWN, width=4)
        for sgn in (-1, 1):
            c.circle(fx + sgn * 46, fy - 22, 38, fill=WHITE, outline=INK, width=5)
            c.circle(fx + sgn * 46, fy - 20, 17, fill=INK)
            c.circle(fx + sgn * 46 + 5, fy - 26, 5, fill=WHITE)
        c.poly([(fx - 15, fy + 6), (fx + 15, fy + 6), (fx, fy + 34)], fill=ORANGE, outline=INK, width=4)
        banner(c, label)
    return build


def frog(label):
    def build(c):
        fx, fy = FC
        c.ellipse(fx, fy + 12, 120, 96, fill=GREEN, outline=INK, width=6)
        for sgn in (-1, 1):
            c.circle(fx + sgn * 66, fy - 70, 38, fill=GREEN, outline=INK, width=6)
            c.circle(fx + sgn * 66, fy - 68, 22, fill=WHITE, outline=INK, width=4)
            c.circle(fx + sgn * 66, fy - 66, 10, fill=INK)
            c.circle(fx + sgn * 66 + 3, fy - 70, 3.5, fill=WHITE)
        c.arc(fx, fy + 22, 70, 44, 20, 160, width=7)
        for sgn in (-1, 1):
            c.circle(fx + sgn * 20, fy + 8, 4, fill=INK)
        c.ellipse(fx - 76, fy + 38, 18, 11, fill=CHEEK)
        c.ellipse(fx + 76, fy + 38, 18, 11, fill=CHEEK)
        banner(c, label)
    return build


def chick(label):
    def build(c):
        fx, fy = FC
        c.circle(fx, fy + 6, 112, fill=YELLOW, outline=INK, width=6)
        for dx in (-14, 0, 14):
            c.line([(fx + dx, fy - 106), (fx + dx * 1.6, fy - 138)], width=6)
        eyes(c, "dot", ey=-8)
        c.poly([(fx - 22, fy + 18), (fx + 22, fy + 18), (fx, fy + 48)], fill=ORANGE, outline=INK, width=4)
        c.line([(fx - 22, fy + 28), (fx + 22, fy + 28)], width=3)
        cheeks(c, 76, 24)
        for sgn in (-1, 1):
            c.ellipse(fx + sgn * 118, fy + 30, 22, 36, fill=YELLOW, outline=INK, width=5)
        banner(c, label)
    return build


def penguin(label):
    def build(c):
        fx, fy = FC
        c.ellipse(fx, fy + 6, 104, 118, fill=BLACKISH, outline=INK, width=6)
        c.ellipse(fx, fy + 34, 74, 84, fill=WHITE)
        for sgn in (-1, 1):
            c.circle(fx + sgn * 40, fy - 26, 24, fill=WHITE)
            c.circle(fx + sgn * 40, fy - 24, 10, fill=INK)
            c.circle(fx + sgn * 40 + 3, fy - 28, 3.5, fill=WHITE)
        c.poly([(fx - 22, fy + 2), (fx + 22, fy + 2), (fx, fy + 32)], fill=ORANGE, outline=INK, width=4)
        for sgn in (-1, 1):
            c.ellipse(fx + sgn * 112, fy + 40, 18, 44, fill=BLACKISH, outline=INK, width=5)
        banner(c, label)
    return build


def monkey(label):
    def build(c):
        fx, fy = FC
        for sgn in (-1, 1):
            c.circle(fx + sgn * 112, fy - 6, 36, fill=BROWN, outline=INK, width=6)
            c.circle(fx + sgn * 112, fy - 6, 20, fill=PINK)
        c.ellipse(fx, fy, 112, 108, fill=BROWN, outline=INK, width=6)
        c.ellipse(fx - 30, fy - 18, 46, 42, fill=CREAM)
        c.ellipse(fx + 30, fy - 18, 46, 42, fill=CREAM)
        c.ellipse(fx, fy + 44, 64, 46, fill=CREAM, outline=INK, width=4)
        eyes(c, "dot", ex=32, ey=-14)
        c.ellipse(fx - 10, fy + 26, 4, 5, fill=INK)
        c.ellipse(fx + 10, fy + 26, 4, 5, fill=INK)
        c.arc(fx, fy + 36, 30, 20, 30, 150, width=6)
        banner(c, label)
    return build


def lion(label):
    return animal(label, (240, 190, 90, 255), ears="mane", inner=PINK, snout=CREAM, nose=BROWN)


def mouse(label):
    def build(c):
        fx, fy = FC
        for sgn in (-1, 1):
            c.circle(fx + sgn * 86, fy - 82, 44, fill=GRAY, outline=INK, width=6)
            c.circle(fx + sgn * 86, fy - 82, 26, fill=PINK)
        c.ellipse(fx, fy, 108, 104, fill=GRAY, outline=INK, width=6)
        eyes(c, "dot", ex=42, ey=-10)
        c.ellipse(fx, fy + 28, 12, 9, fill=PINK, outline=INK, width=3)
        c.arc(fx - 14, fy + 42, 14, 10, 20, 160, width=5)
        c.arc(fx + 14, fy + 42, 14, 10, 20, 160, width=5)
        for sgn in (-1, 1):
            for k in (-6, 8):
                c.line([(fx + sgn * 40, fy + 34 + k), (fx + sgn * 112, fy + 24 + k * 2)], width=3)
        banner(c, label)
    return build


def fox(label):
    def build(c):
        fx, fy = FC
        for sgn in (-1, 1):
            c.poly([(fx + sgn * 106, fy - 20), (fx + sgn * 94, fy - 134), (fx + sgn * 34, fy - 92)], fill=ORANGE, outline=INK, width=6)
            c.poly([(fx + sgn * 90, fy - 50), (fx + sgn * 86, fy - 108), (fx + sgn * 50, fy - 86)], fill=BLACKISH)
        c.poly([(fx - 116, fy - 60), (fx + 116, fy - 60), (fx + 112, fy + 10), (fx + 70, fy + 88), (fx, fy + 112), (fx - 70, fy + 88), (fx - 112, fy + 10)], fill=ORANGE, outline=INK, width=6)
        c.poly([(fx - 100, fy + 24), (fx - 4, fy + 108), (fx + 4, fy + 108), (fx + 100, fy + 24), (fx + 60, fy + 70), (fx, fy + 30), (fx - 60, fy + 70)],
               fill=WHITE)
        eyes(c, "dot", ex=46, ey=-10)
        c.circle(fx, fy + 94, 12, fill=INK)
        banner(c, label)
    return build


def pig(label):
    def build(c):
        fx, fy = FC
        for sgn in (-1, 1):
            c.poly([(fx + sgn * 100, fy - 50), (fx + sgn * 94, fy - 122), (fx + sgn * 46, fy - 86)], fill=PINK, outline=INK, width=6)
        c.ellipse(fx, fy, 116, 106, fill=PINK, outline=INK, width=6)
        eyes(c, "dot", ex=46, ey=-18)
        c.ellipse(fx, fy + 36, 46, 34, fill=(255, 175, 195, 255), outline=INK, width=5)
        for sgn in (-1, 1):
            c.ellipse(fx + sgn * 15, fy + 36, 7, 11, fill=INK)
        cheeks(c, 78, 20)
        banner(c, label)
    return build


# ---- scenes / props stickers (character-less or character plus prop) ----
def thumbs_face(label):
    def build(c):
        blob(c, YELLOW, rx=96, cx=150, cy=164)
        eyes(c, "happy", cx=150, cy=164, ex=36)
        mouth(c, "grin", cx=150, cy=164)
        p_thumb(c, 268, 208, s=0.95)
        banner(c, label)
    return build


def thanks_hands(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "closed")
        mouth(c, "sweet")
        cheeks(c)
        p_hearts(c, ((70, 96, 36), (326, 100, 30)))
        banner(c, label)
    return build


def sun_sticker(label, face=True):
    def build(c):
        fx, fy = FC
        for i in range(12):
            a = i * math.pi / 6
            c.poly([(fx + math.cos(a - 0.14) * 118, fy + math.sin(a - 0.14) * 118), (fx + math.cos(a) * 160, fy + math.sin(a) * 160),
                    (fx + math.cos(a + 0.14) * 118, fy + math.sin(a + 0.14) * 118)], fill=ORANGE, outline=INK, width=4)
        c.circle(fx, fy, 104, fill=YELLOW, outline=INK, width=6)
        eyes(c, "happy", ey=-12)
        mouth(c, "grin")
        cheeks(c, 62, 22)
        banner(c, label)
    return build


def moon_sticker(label):
    def build(c):
        fx, fy = FC
        c.circle(fx, fy, 112, fill=(255, 226, 120, 255), outline=INK, width=6)
        c.circle(fx + 58, fy - 34, 96, fill=(0, 0, 0, 0))
        # carve the crescent: draw the moon again with a mask
        m = Image.new("L", (W, W), 0)
        md = ImageDraw.Draw(m)
        md.ellipse([S(fx - 112), S(fy - 112), S(fx + 112), S(fy + 112)], fill=255)
        md.ellipse([S(fx + 58 - 96), S(fy - 34 - 96), S(fx + 58 + 96), S(fy - 34 + 96)], fill=0)
        c.im.paste((0, 0, 0, 0), (0, 0), Image.new("L", (W, W), 255))
        c.d = ImageDraw.Draw(c.im)
        layer = Image.new("RGBA", (W, W), (255, 226, 120, 255))
        c.im.paste(layer, (0, 0), m)
        edge = m
        ring = Image.new("L", (W, W), 0)
        ring.paste(edge, (0, 0))
        inner = m.filter(ImageFilter.GaussianBlur(S(2))).point(lambda v: 255 if v >= 250 else 0)
        ring_mask = Image.composite(Image.new("L", (W, W), 0), edge, inner)
        c.im.paste(Image.new("RGBA", (W, W), INK), (0, 0), ring_mask)
        c.d = ImageDraw.Draw(c.im)
        c.circle(fx - 36, fy + 6, 9, fill=INK)
        c.arc(fx - 36, fy + 6, 20, 14, 200, 340, width=0 or 5)
        c.arc(fx - 44, fy + 50, 26, 18, 30, 150, width=6)
        c.star(300, 80, 22, fill=YELLOW, outline=INK)
        c.star(328, 170, 14, fill=YELLOW, outline=INK)
        p_zzz(c, 296, 240)
        banner(c, label)
    return build


def sunrise_sticker(label):
    def build(c):
        fx, fy = FC
        c.d.pieslice([S(fx - 120), S(fy - 40), S(fx + 120), S(fy + 200)], 180, 360, fill=YELLOW, outline=INK, width=S(6))
        for i in range(7):
            a = math.pi + i * math.pi / 6
            c.line([(fx + math.cos(a) * 138, fy + 80 + math.sin(a) * 138), (fx + math.cos(a) * 170, fy + 80 + math.sin(a) * 170)], fill=ORANGE, width=8)
        c.rect(40, fy + 80, 344, fy + 122, fill=BLUE, outline=INK, width=5, r=12)
        c.arc(120, fy + 100, 30, 8, 0, 180, fill=WHITE, width=4)
        c.arc(260, fy + 104, 30, 8, 0, 180, fill=WHITE, width=4)
        eyes(c, "happy", cx=192, cy=190, ey=-14)
        mouth(c, "smile", cx=192, cy=170)
        banner(c, label)
    return build


def evening_sticker(label):
    def build(c):
        c.rect(36, 46, 348, 296, fill=(120, 110, 190, 255), outline=INK, width=6, r=34)
        c.circle(262, 130, 44, fill=ORANGE, outline=INK, width=5)
        c.rect(36, 214, 348, 296, fill=(80, 70, 150, 255), outline=INK, width=6, r=34)
        c.rect(40, 214, 344, 230, fill=(80, 70, 150, 255))
        c.star(90, 100, 14, fill=YELLOW)
        c.star(150, 70, 10, fill=YELLOW)
        c.star(200, 112, 12, fill=YELLOW)
        blob(c, YELLOW, rx=58, cx=116, cy=176)
        eyes(c, "closed", cx=116, cy=176, ex=22, ey=-8)
        mouth(c, "sweet", cx=116, cy=170)
        banner(c, label)
    return build


def wave_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=96, cx=150, cy=172)
        eyes(c, "happy", cx=150, cy=172, ex=34, ey=-12)
        mouth(c, "grin", cx=150, cy=172)
        cheeks_x = 150
        c.ellipse(cheeks_x - 58, 172 + 24, 16, 10, fill=CHEEK)
        c.ellipse(cheeks_x + 58, 172 + 24, 16, 10, fill=CHEEK)
        # waving hand
        c.ellipse(292, 190, 38, 48, fill=YELLOW, outline=INK, width=6)
        for i, (dx, dy) in enumerate(((-26, -60), -9 and (-10, -70), (8, -68), (24, -56))):
            c.ellipse(292 + dx, 190 + dy + 14, 11, 28, fill=YELLOW, outline=INK, width=5)
        c.ellipse(292, 190, 32, 42, fill=YELLOW)
        c.arc(340, 110, 22, 22, -60, 40, width=5)
        c.arc(340, 110, 36, 36, -60, 40, width=5)
        banner(c, label)
    return build


def peace_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=96, cx=150, cy=172)
        eyes(c, "closed", cx=150, cy=172, ex=34, ey=-10)
        mouth(c, "sweet", cx=150, cy=172)
        c.circle(292, 172, 54, fill=WHITE, outline=INK, width=6)
        c.line([(292, 118), (292, 226)], width=6)
        c.line([(292, 172), (254, 210)], width=6)
        c.line([(292, 172), (330, 210)], width=6)
        banner(c, label)
    return build


def salaam_sticker(label, arabic_free=True):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "happy")
        mouth(c, "grin")
        cheeks(c)
        # a crescent and star above the head (shape only)
        c.circle(76, 74, 30, fill=YELLOW, outline=INK, width=5)
        c.circle(88, 68, 26, fill=(255, 255, 255, 0))
        m = Image.new("L", (W, W), 0)
        c.star(320, 80, 22, fill=YELLOW, outline=INK)
        c.heart(70, 90, 38, fill=HEART, outline=INK)
        banner(c, label)
    return build


def bye_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=96, cx=150, cy=172)
        eyes(c, "dot", cx=150, cy=172, ex=34, ey=-10)
        mouth(c, "smile", cx=150, cy=172)
        c.ellipse(292, 190, 34, 44, fill=YELLOW, outline=INK, width=6)
        for dx, dy in ((-22, -52), (-4, -60), (14, -58), (28, -44)):
            c.ellipse(292 + dx, 190 + dy + 10, 10, 24, fill=YELLOW, outline=INK, width=5)
        c.ellipse(292, 190, 28, 38, fill=YELLOW)
        c.arc(338, 100, 18, 30, -50, 50, width=5)
        banner(c, label)
    return build


def welcome_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=100, cx=192, cy=170)
        eyes(c, "happy", cy=170)
        mouth(c, "grin", cy=170)
        # open arms
        c.ellipse(52, 210, 30, 22, fill=YELLOW, outline=INK, width=6)
        c.ellipse(332, 210, 30, 22, fill=YELLOW, outline=INK, width=6)
        p_flower(c, 62, 90, 14)
        p_flower(c, 322, 90, 14, color=BLUE)
        banner(c, label)
    return build


def question_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=100, cx=170, cy=176)
        eyes(c, "dot", cx=170, cy=176, ex=38, ey=-12)
        mouth(c, "smile", cx=170, cy=176)
        c.text(312, 120, "?", 110, fill=(70, 120, 210, 255), stroke=WHITE)
        banner(c, label)
    return build


def phone_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=88, cx=130, cy=176)
        eyes(c, "dot", cx=130, cy=176, ex=32, ey=-10)
        mouth(c, "grin", cx=130, cy=176)
        c.rect(236, 96, 332, 270, fill=BLACKISH, outline=INK, width=6, r=18)
        c.rect(246, 112, 322, 246, fill=(140, 210, 255, 255), r=8)
        c.circle(284, 258, 6, fill=GRAY)
        c.arc(284, 180, 22, 22, 200, 340, fill=WHITE, width=6)
        banner(c, label)
    return build


def ok_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=98, cx=150, cy=172)
        eyes(c, "happy", cx=150, cy=172, ex=34, ey=-12)
        mouth(c, "grin", cx=150, cy=172)
        c.circle(292, 190, 50, fill=GREEN, outline=INK, width=6)
        c.line([(266, 192), (286, 214), (322, 166)], fill=WHITE, width=12)
        banner(c, label)
    return build


def yes_no(label, yes=True):
    def build(c):
        blob(c, YELLOW, rx=98, cx=150, cy=172)
        eyes(c, "happy" if yes else "dot", cx=150, cy=172, ex=34, ey=-12)
        mouth(c, "grin" if yes else "frown", cx=150, cy=172)
        if yes:
            c.circle(292, 190, 50, fill=GREEN, outline=INK, width=6)
            c.line([(266, 192), (286, 214), (322, 166)], fill=WHITE, width=12)
        else:
            c.circle(292, 190, 50, fill=RED, outline=INK, width=6)
            c.line([(270, 168), (314, 212)], fill=WHITE, width=12)
            c.line([(314, 168), (270, 212)], fill=WHITE, width=12)
        banner(c, label)
    return build


def please_sticker(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "big", ey=-8)
        for x in (148, 236):
            c.circle(x - 4, 160, 7, fill=WHITE)
        mouth(c, "wobble")
        c.ellipse(120, 252, 24, 16, fill=YELLOW, outline=INK, width=5)
        c.ellipse(264, 252, 24, 16, fill=YELLOW, outline=INK, width=5)
        banner(c, label)
    return build


def busy_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=96, cx=170, cy=176)
        eyes(c, "dot", cx=170, cy=176, ex=34, ey=-12)
        mouth(c, "flat", cx=170, cy=176)
        c.rect(250, 150, 350, 260, fill=BLUE, outline=INK, width=6, r=10)
        c.rect(262, 166, 338, 176, fill=WHITE, r=3)
        c.rect(262, 186, 322, 196, fill=WHITE, r=3)
        c.rect(262, 206, 330, 216, fill=WHITE, r=3)
        sweat(c, 276, 108)
        banner(c, label)
    return build


def onmyway_sticker(label):
    def build(c):
        c.rect(56, 150, 328, 236, fill=BLUE, outline=INK, width=6, r=28)
        c.poly([(100, 150), (130, 100), (252, 100), (290, 150)], fill=BLUE, outline=INK, width=6)
        c.poly([(116, 148), (138, 112), (190, 112), (190, 148)], fill=(200, 235, 255, 255))
        c.poly([(204, 148), (204, 112), (246, 112), (274, 148)], fill=(200, 235, 255, 255))
        for x in (112, 272):
            c.circle(x, 238, 32, fill=BLACKISH, outline=INK, width=5)
            c.circle(x, 238, 12, fill=GRAY)
        c.circle(318, 188, 10, fill=YELLOW)
        for y in (160, 190, 214):
            c.line([(22, y), (52, y)], fill=GRAY, width=6)
        banner(c, label)
    return build


def wait_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=96, cx=170, cy=176)
        eyes(c, "dot", cx=170, cy=176, ex=34, ey=-12)
        mouth(c, "smile", cx=170, cy=176)
        c.ellipse(300, 160, 38, 48, fill=YELLOW, outline=INK, width=6)
        c.rect(282, 90, 318, 150, fill=YELLOW, outline=INK, width=6, r=14)
        for k, dx in enumerate((-30, 30)):
            c.rect(300 + dx - 9, 100, 300 + dx + 9, 156, fill=YELLOW, outline=INK, width=5, r=9)
        c.ellipse(300, 170, 32, 40, fill=YELLOW)
        banner(c, label)
    return build


def hungry_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=92, cx=150, cy=176)
        eyes(c, "big", cx=150, cy=176, ex=32, ey=-12)
        mouth(c, "open", cx=150, cy=176)
        c.ellipse(296, 214, 56, 20, fill=BROWN, outline=INK, width=5)
        c.ellipse(296, 188, 60, 22, fill=(255, 190, 90, 255), outline=INK, width=5)
        c.rect(244, 150, 348, 188, fill=(255, 190, 90, 255), outline=INK, width=5, r=16) if False else None
        c.d.chord([S(236), S(134), S(356), S(226)], 180, 360, fill=(255, 190, 90, 255), outline=INK, width=S(5))
        c.rect(238, 184, 354, 200, fill=GREEN, outline=INK, width=4, r=5)
        c.rect(238, 200, 354, 218, fill=BROWN, outline=INK, width=4, r=7)
        c.d.chord([S(236), S(208), S(356), S(262)], 0, 180, fill=(255, 190, 90, 255), outline=INK, width=S(5))
        banner(c, label)
    return build


def coffee_sticker(label):
    def build(c):
        c.rect(96, 120, 252, 262, fill=WHITE, outline=INK, width=6, r=26)
        c.arc(262, 188, 44, 44, -80, 80, width=10)
        c.rect(108, 132, 240, 170, fill=BROWN)
        eyes(c, "happy", cx=174, cy=206, ex=28, ey=-6)
        mouth(c, "sweet", cx=174, cy=204)
        for x in (136, 176, 216):
            c.arc(x, 90, 10, 20, 90, 330, fill=GRAY, width=6)
        c.ellipse(174, 276, 110, 18, fill=GRAY, outline=INK, width=5)
        banner(c, label)
    return build


def sleepy_sticker(label):
    def build(c):
        blob(c, (190, 205, 250, 255))
        eyes(c, "sleepy", ey=-6)
        c.ellipse(FC[0] + 4, FC[1] + 52, 14, 18, fill=INK)
        c.circle(FC[0] + 52, FC[1] + 22, 14, fill=(255, 255, 255, 200), outline=INK, width=3)
        p_zzz(c)
        banner(c, label)
    return build


def hurry_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=92, cx=140, cy=176)
        eyes(c, "big", cx=140, cy=176, ex=32, ey=-12)
        mouth(c, "big_o", cx=140, cy=176)
        c.circle(300, 170, 56, fill=WHITE, outline=INK, width=6)
        c.line([(300, 170), (300, 130)], width=6)
        c.line([(300, 170), (328, 186)], width=6)
        for a in range(0, 360, 30):
            r0, r1 = 46, 52
            c.line([(300 + r0 * math.cos(math.radians(a)), 170 + r0 * math.sin(math.radians(a))),
                    (300 + r1 * math.cos(math.radians(a)), 170 + r1 * math.sin(math.radians(a)))], width=3)
        c.line([(238, 120), (214, 108)], width=5)
        c.line([(236, 150), (206, 146)], width=5)
        banner(c, label)
    return build


def brb_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=94, cx=150, cy=176)
        eyes(c, "wink", cx=150, cy=176, ex=32, ey=-12)
        mouth(c, "grin", cx=150, cy=176)
        c.circle(300, 176, 52, fill=WHITE, outline=INK, width=6)
        c.arc(300, 176, 34, 34, -90, 190, fill=BLUE, width=9)
        c.poly([(268, 200), (254, 178), (282, 182)], fill=BLUE)
        banner(c, label)
    return build


def letter_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=88, cx=130, cy=172)
        eyes(c, "hearts", cx=130, cy=172, ex=30, ey=-10)
        mouth(c, "sweet", cx=130, cy=172)
        c.rect(222, 150, 352, 252, fill=WHITE, outline=INK, width=6, r=8)
        c.line([(222, 156), (287, 206), (352, 156)], width=6)
        c.heart(287, 214, 34, fill=HEART, outline=INK)
        banner(c, label)
    return build


def hug_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=106)
        eyes(c, "closed", ey=-8)
        mouth(c, "grin")
        cheeks(c)
        c.ellipse(70, 252, 44, 26, fill=YELLOW, outline=INK, width=6)
        c.ellipse(314, 252, 44, 26, fill=YELLOW, outline=INK, width=6)
        p_hearts(c, ((60, 90, 36), (328, 90, 36), (192, 38, 28)))
        banner(c, label)
    return build


def twohearts_sticker(label):
    def build(c):
        c.heart(144, 160, 180, fill=HEART, outline=INK)
        c.heart(250, 200, 130, fill=PINK, outline=INK)
        c.circle(116, 112, 12, fill=(255, 255, 255, 170))
        c.sparkle(300, 90, 20, fill=(255, 248, 190, 255))
        c.sparkle(70, 240, 14, fill=(255, 248, 190, 255))
        banner(c, label)
    return build


def bigheart_sticker(label):
    def build(c):
        c.heart(192, 170, 270, fill=HEART, outline=INK)
        c.ellipse(120, 112, 22, 14, fill=(255, 255, 255, 170))
        eyes(c, "dot", ey=-10, cy=176)
        mouth(c, "smile", cy=176)
        c.ellipse(120, 200, 16, 10, fill=(255, 190, 190, 200))
        c.ellipse(264, 200, 16, 10, fill=(255, 190, 190, 200))
        banner(c, label)
    return build


def iloveyou_sticker(label):
    def build(c):
        c.heart(192, 170, 270, fill=HEART, outline=INK)
        c.text(192, 160, "I", 62, fill=WHITE)
        c.heart(192, 214, 60, fill=WHITE)
        c.text(192, 120, "LOVE", 1, fill=HEART)
        banner(c, label)
    return build


def kiss_sticker(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "closed")
        mouth(c, "kiss")
        cheeks(c)
        c.heart(300, 150, 52, fill=HEART, outline=INK)
        c.heart(330, 100, 30, fill=PINK, outline=INK)
        banner(c, label)
    return build


def missing_sticker(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "sad")
        mouth(c, "frown")
        c.heart(70, 90, 40, fill=HEART, outline=INK)
        c.heart(326, 80, 28, fill=PINK, outline=INK)
        c.tear = None
        tear(c, 148, 214)
        banner(c, label)
    return build


def flower_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=92, cx=140, cy=172)
        eyes(c, "closed", cx=140, cy=172, ex=32, ey=-10)
        mouth(c, "grin", cx=140, cy=172)
        cheeks_x = 140
        c.ellipse(cheeks_x - 56, 196, 15, 9, fill=CHEEK)
        c.ellipse(cheeks_x + 56, 196, 15, 9, fill=CHEEK)
        c.line([(300, 170), (296, 290)], fill=(70, 150, 80, 255), width=9)
        c.poly([(296, 250), (262, 232), (276, 262)], fill=GREEN, outline=INK, width=3)
        p_flower(c, 300, 142, 24)
        banner(c, label)
    return build


def rose_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=88, cx=130, cy=172)
        eyes(c, "hearts", cx=130, cy=172, ex=30, ey=-10)
        mouth(c, "grin", cx=130, cy=172)
        p_rose(c, 296, 136)
        banner(c, label)
    return build


def sorry_sticker(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "sad", ey=-8)
        mouth(c, "wobble")
        sweat(c, 306, 92)
        c.ellipse(120, 268, 26, 16, fill=YELLOW, outline=INK, width=5)
        c.ellipse(264, 268, 26, 16, fill=YELLOW, outline=INK, width=5)
        banner(c, label)
    return build


def broken_heart(label):
    def build(c):
        c.heart(192, 170, 270, fill=HEART, outline=INK)
        c.poly([(192, 76), (168, 128), (208, 156), (176, 200), (204, 246)], fill=(255, 255, 255, 0))
        c.line([(192, 74), (170, 126), (210, 158), (178, 204), (200, 262)], fill=INK, width=8)
        c.tear(c, 120, 220) if False else tear(c, 120, 222)
        banner(c, label)
    return build


def rain_sticker(label):
    def build(c):
        p_cloud(c, 192, 70, rain=True)
        blob(c, (190, 205, 250, 255), rx=88, cy=200)
        eyes(c, "sad", cy=200, ex=36)
        mouth(c, "frown", cy=200)
        banner(c, label)
    return build


def lonely_sticker(label):
    def build(c):
        blob(c, (190, 205, 250, 255), rx=88, cx=120, cy=196)
        eyes(c, "dot", cx=120, cy=196, ex=32, ey=-6)
        mouth(c, "flat", cx=120, cy=196)
        c.line([(240, 120), (240, 270)], width=5)
        c.line([(240, 120), (330, 120)], width=5)
        c.line([(330, 120), (330, 270)], width=5)
        c.text(284, 176, "...", 60)
        banner(c, label)
    return build


def tired_sticker(label):
    def build(c):
        blob(c, (200, 215, 225, 255))
        eyes(c, "sleepy", ey=-6)
        mouth(c, "wavy")
        c.arc(148, 188, 24, 8, 20, 160, fill=(130, 110, 150, 255), width=5)
        c.arc(236, 188, 24, 8, 20, 160, fill=(130, 110, 150, 255), width=5)
        sweat(c, 316, 96)
        banner(c, label)
    return build


def worried_sticker(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "sad", ey=-10)
        mouth(c, "wobble")
        sweat(c, 316, 96)
        banner(c, label)
    return build


def feeling_down(label):
    def build(c):
        blob(c, (190, 205, 250, 255), rx=100, ry=92, cy=190)
        eyes(c, "closed", cy=196, ey=-2)
        mouth(c, "frown", cy=196)
        p_cloud(c, 192, 56)
        banner(c, label)
    return build


def disappointed(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "relief", ey=-6)
        mouth(c, "frown")
        banner(c, label)
    return build


def congrats_sticker(label):
    def build(c):
        p_confetti(c)
        blob(c, YELLOW, rx=92, cy=190)
        eyes(c, "happy", cy=190, ey=-14, ex=36)
        mouth(c, "grin", cy=190)
        p_party_hat(c, 192, 84)
        banner(c, label)
    return build


def welldone_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=96, cx=150, cy=176)
        eyes(c, "happy", cx=150, cy=176, ex=34, ey=-12)
        mouth(c, "grin", cx=150, cy=176)
        p_thumb(c, 268, 208, s=0.95)
        c.star(300, 78, 22, fill=YELLOW, outline=INK)
        c.star(340, 120, 14, fill=YELLOW, outline=INK)
        banner(c, label)
    return build


def birthday_sticker(label):
    def build(c):
        p_cake(c, 192, 150)
        c.sparkle(60, 90, 18, fill=(255, 248, 190, 255))
        c.sparkle(330, 100, 22, fill=(255, 248, 190, 255))
        banner(c, label)
    return build


def party_sticker(label):
    def build(c):
        p_confetti(c, 3)
        blob(c, YELLOW, rx=88, cy=196)
        eyes(c, "wink", cy=196, ey=-12, ex=34)
        mouth(c, "tongue", cy=190)
        p_party_hat(c, 192, 92, color=PURPLE)
        banner(c, label)
    return build


def eid_sticker(label):
    def build(c):
        fx, fy = 192, 158
        c.circle(fx, fy, 110, fill=(255, 226, 120, 255), outline=INK, width=6)
        m = Image.new("L", (W, W), 0)
        md = ImageDraw.Draw(m)
        md.ellipse([S(fx - 110), S(fy - 110), S(fx + 110), S(fy + 110)], fill=255)
        md.ellipse([S(fx + 44 - 92), S(fy - 92 + 4), S(fx + 44 + 92), S(fy + 92 + 4)], fill=0)
        base = Image.new("RGBA", (W, W), (0, 0, 0, 0))
        c.im.paste(base, (0, 0), Image.new("L", (W, W), 255))
        c.d = ImageDraw.Draw(c.im)
        c.im.paste(Image.new("RGBA", (W, W), (255, 226, 120, 255)), (0, 0), m)
        edge = m
        inner = m.filter(ImageFilter.GaussianBlur(S(2))).point(lambda v: 255 if v >= 250 else 0)
        ring = Image.composite(Image.new("L", (W, W), 0), edge, inner)
        c.im.paste(Image.new("RGBA", (W, W), INK), (0, 0), ring)
        c.d = ImageDraw.Draw(c.im)
        c.star(276, 120, 34, fill=YELLOW, outline=INK)
        c.star(310, 210, 16, fill=YELLOW, outline=INK)
        c.star(100, 70, 14, fill=YELLOW, outline=INK)
        c.sparkle(70, 250, 16, fill=(255, 248, 190, 255))
        c.heart(300, 270, 34, fill=HEART, outline=INK)
        banner(c, label)
    return build


def wishes_sticker(label):
    def build(c):
        p_sparkles(c)
        blob(c, YELLOW, rx=96, cy=186)
        eyes(c, "closed", cy=186, ey=-10)
        mouth(c, "grin", cy=186)
        p_flower(c, 76, 250, 16)
        p_flower(c, 308, 250, 16, color=BLUE)
        banner(c, label)
    return build


def luck_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=96, cx=150, cy=176)
        eyes(c, "wink", cx=150, cy=176, ex=34, ey=-12)
        mouth(c, "grin", cx=150, cy=176)
        # four leaf clover
        for dx, dy in ((0, -26), (26, 0), (0, 26), (-26, 0)):
            c.circle(296 + dx, 170 + dy, 24, fill=GREEN, outline=INK, width=4)
        c.circle(296, 170, 14, fill=GREEN)
        c.line([(296, 196), (300, 262)], fill=(60, 140, 70, 255), width=8)
        banner(c, label)
    return build


def winner_sticker(label):
    def build(c):
        p_confetti(c, 5)
        p_trophy(c, 192, 158)
        banner(c, label)
    return build


def applause_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=96, cx=192, cy=170)
        eyes(c, "happy", cy=170, ey=-12)
        mouth(c, "grin", cy=170)
        for dx in (-1, 1):
            c.ellipse(192 + dx * 68, 262, 30, 36, fill=YELLOW, outline=INK, width=6)
        c.line([(110, 208), (88, 190)], width=5)
        c.line([(274, 208), (296, 190)], width=5)
        c.line([(192, 242), (192, 214)], width=5)
        banner(c, label)
    return build


def celebration_sticker(label):
    def build(c):
        p_balloons(c, 192, 90)
        blob(c, YELLOW, rx=84, cy=232, cx=192) if False else None
        c.circle(192, 252, 54, fill=YELLOW, outline=INK, width=6)
        eyes(c, "happy", cx=192, cy=252, ex=22, ey=-6)
        mouth(c, "grin", cx=192, cy=240)
        p_confetti(c, 2)
        banner(c, label)
    return build


def anniversary_sticker(label):
    def build(c):
        c.heart(150, 160, 150, fill=HEART, outline=INK)
        c.heart(250, 190, 110, fill=PINK, outline=INK)
        c.text(192, 90, "1", 1)
        for x, y, r in ((70, 80, 16), (320, 100, 22), (330, 260, 12)):
            c.sparkle(x, y, r, fill=(255, 248, 190, 255))
        c.rect(120, 252, 264, 270, fill=YELLOW, outline=INK, width=4, r=8)
        banner(c, label)
    return build


def mubarak_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=96, cy=186)
        eyes(c, "happy", cy=186, ey=-12)
        mouth(c, "grin", cy=186)
        cheeks_y = 186
        c.ellipse(FC[0] - 62, cheeks_y + 24, 17, 10, fill=CHEEK)
        c.ellipse(FC[0] + 62, cheeks_y + 24, 17, 10, fill=CHEEK)
        p_crown(c, 192, 70)
        p_sparkles(c, ((60, 120, 20), (332, 130, 24), (320, 250, 12)))
        banner(c, label)
    return build


# ---- angry / laughing / funny ----
def angry_red(label, eye="angry", mouth_kind="frown", extras=None, color=(240, 110, 90, 255), before=None):
    return face_sticker(label, color=color, eye=eye, mouth_kind=mouth_kind, extras=extras, before=before)


def steam_ears(c):
    for sgn in (-1, 1):
        p_steam(c, 192 + sgn * 110 + 0, 64)


def laughing(label, color=YELLOW, eye="squint", mouth_kind="laugh", extras=None, before=None):
    return face_sticker(label, color=color, eye=eye, mouth_kind=mouth_kind, extras=extras, before=before)


def rolling_sticker(label):
    def build(c):
        c.d.pieslice([S(0), S(0), S(0), S(0)], 0, 1, fill=None)
        blob(c, YELLOW, rx=106, cy=176)
        c.ellipse(192, 270, 0.1, 0.1, fill=None)
        eyes(c, "squint")
        mouth(c, "laugh")
        tear(c, 90, 150)
        tear(c, 294, 150)
        # tilt hint: motion lines
        c.arc(192, 176, 150, 150, 200, 240, fill=GRAY, width=6)
        c.arc(192, 176, 150, 150, 300, 340, fill=GRAY, width=6)
        banner(c, label)
    return build


def facepalm_sticker(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "closed", ey=-6)
        mouth(c, "flat")
        c.ellipse(192, 118, 70, 44, fill=YELLOW, outline=INK, width=6)
        for dx in (-44, -15, 15, 44):
            c.line([(192 + dx, 94), (192 + dx, 134)], fill=INK, width=3)
        banner(c, label)
    return build


def thinking_sticker(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "side", ey=-10)
        mouth(c, "flat", cx=206)
        c.ellipse(236, 248, 32, 24, fill=YELLOW, outline=INK, width=6)
        c.arc(190, 124, 32, 20, 210, 330, width=7)
        c.circle(300, 90, 9, fill=WHITE, outline=INK, width=4)
        c.circle(322, 56, 15, fill=WHITE, outline=INK, width=4)
        banner(c, label)
    return build


def nerd_sticker(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "dot", ey=-12)
        for sgn in (-1, 1):
            c.circle(192 + sgn * 44, 162, 32, outline=INK, width=6)
        c.line([(192 - 12, 160), (192 + 12, 160)], width=6)
        mouth(c, "smile")
        c.rect(192 - 40, 192 + 40, 192 - 22, 192 + 52, fill=WHITE, outline=INK, width=3) if False else None
        banner(c, label)
    return build


def ghost_sticker(label):
    def build(c):
        fx = 192
        c.d.pieslice([S(fx - 100), S(60), S(fx + 100), S(260)], 180, 360, fill=WHITE, outline=INK, width=S(6))
        c.rect(fx - 100, 160, fx + 100, 290, fill=WHITE)
        c.line([(fx - 100, 160), (fx - 100, 290)], width=6)
        c.line([(fx + 100, 160), (fx + 100, 290)], width=6)
        pts = []
        xs = [fx - 100, fx - 66, fx - 33, fx, fx + 33, fx + 66, fx + 100]
        for i, x in enumerate(xs):
            pts.append((x, 290 if i % 2 == 0 else 258))
        c.line(pts, width=6)
        eyes(c, "dot", cy=170, ey=0, ex=40)
        c.ellipse(192, 214, 14, 18, fill=INK)
        banner(c, label)
    return build


def robot_sticker(label):
    def build(c):
        c.line([(192, 56), (192, 84)], width=7)
        c.circle(192, 52, 11, fill=RED, outline=INK, width=4)
        c.rect(82, 84, 302, 282, fill=GRAY, outline=INK, width=6, r=36)
        c.rect(112, 124, 272, 224, fill=(40, 60, 80, 255), outline=INK, width=4, r=20)
        for x in (156, 228):
            c.circle(x, 164, 18, fill=(130, 240, 255, 255))
            c.circle(x + 4, 160, 5, fill=WHITE)
        c.line([(160, 200), (180, 208), (204, 208), (224, 200)], fill=(130, 240, 255, 255), width=6)
        for x in (66, 318):
            c.rect(x - 10, 140, x + 10, 210, fill=BLUE, outline=INK, width=4, r=6)
        c.circle(112, 254, 8, fill=YELLOW)
        c.circle(272, 254, 8, fill=GREEN)
        banner(c, label)
    return build


def alien_sticker(label):
    def build(c):
        fx, fy = 192, 170
        for sgn in (-1, 1):
            c.line([(fx + sgn * 40, fy - 108), (fx + sgn * 70, fy - 140)], width=6)
            c.circle(fx + sgn * 72, fy - 144, 11, fill=GREEN, outline=INK, width=4)
        c.ellipse(fx, fy, 112, 118, fill=(150, 225, 130, 255), outline=INK, width=6)
        for sgn in (-1, 1):
            c.ellipse(fx + sgn * 46, fy - 8, 30, 40, fill=INK)
            c.ellipse(fx + sgn * 46 + 6, fy - 20, 9, 12, fill=WHITE)
        c.arc(fx, fy + 54, 30, 14, 30, 150, width=6)
        banner(c, label)
    return build


def crazy_sticker(label):
    def build(c):
        blob(c, YELLOW)
        c.circle(150, 162, 20, fill=WHITE, outline=INK, width=4)
        c.circle(150, 164, 8, fill=INK)
        eyes_spiral = [(238, 162)]
        for x, y in eyes_spiral:
            pts = []
            for i in range(60):
                a = i * 0.45
                r = 2 + i * 0.3
                pts.append((x + r * math.cos(a), y + r * math.sin(a)))
            c.line(pts, width=4)
        mouth(c, "tongue")
        banner(c, label)
    return build


def sneaky_sticker(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "side", ey=-12)
        mouth(c, "smirk")
        c.line([(130, 118), (176, 128)], width=8)
        c.line([(254, 118), (208, 128)], width=8)
        banner(c, label)
    return build


def confused_sticker(label):
    def build(c):
        blob(c, YELLOW, rx=100, cx=170, cy=176)
        eyes(c, "dot", cx=170, cy=176, ex=38, ey=-12)
        mouth(c, "wavy", cx=170, cy=176)
        c.line([(120, 134), (156, 130)], width=7)
        c.line([(188, 122), (226, 132)], width=7)
        c.text(312, 110, "?", 80, fill=(70, 120, 210, 255), stroke=WHITE)
        c.text(298, 200, "?", 50, fill=(70, 120, 210, 255), stroke=WHITE)
        banner(c, label)
    return build


def eyeroll_sticker(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "side", ey=-16)
        mouth(c, "flat")
        banner(c, label)
    return build


def secret_sticker(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "dot", ey=-12)
        mouth(c, "zip")
        banner(c, label)
    return build


def sweating_sticker(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "tiny", ey=-14)
        mouth(c, "teeth")
        sweat(c, 90, 120)
        sweat(c, 300, 110)
        banner(c, label)
    return build


def shocked_sticker(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "tiny", ey=-18)
        mouth(c, "big_o")
        for a in (-36, 0, 36):
            c.line([(192 + math.sin(math.radians(a)) * 128, 42 - math.cos(math.radians(a)) * 6),
                    (192 + math.sin(math.radians(a)) * 154, 20)], width=6) if False else None
        c.line([(192, 32), (192, 52)], width=6)
        c.line([(120, 40), (132, 58)], width=6)
        c.line([(264, 40), (252, 58)], width=6)
        banner(c, label)
    return build


def dizzy_sticker(label):
    def build(c):
        blob(c, YELLOW)
        eyes(c, "spiral", ey=-14)
        mouth(c, "wavy")
        for i, (x, y) in enumerate(((120, 54), (192, 38), (264, 54))):
            c.star(x, y, 14, fill=YELLOW, outline=INK)
        banner(c, label)
    return build


def cool_sticker(label):
    return face_sticker(label, eye="shades", mouth_kind="smirk", ey=-14)


def silly_sticker(label):
    return face_sticker(label, eye="wink", mouth_kind="tongue")


# ------------------------------------------------------------------ the list
# (id, English name, category, English search words, fallback emoji, popular, builder)
CATS = ["Happy", "Sad", "Love", "Angry", "Laughing", "Congratulations", "Greetings", "Animals", "Funny", "Everyday"]

ST = []


def add(cat, name, words, emoji, builder, pop=False):
    ident = (cat[:3] + "_" + name).lower().replace(" ", "_").replace("'", "").replace("!", "").replace(",", "")
    ST.append((ident, name, cat, words, emoji, pop, builder))


def build_list():
    # ---------------- Happy
    add("Happy", "Happy Face", "happy smile glad cheerful joy", "\U0001F60A", face_sticker("Happy Face", eye="happy", mouth_kind="smile", cheeks_on=True), True)
    add("Happy", "Big Smile", "smile grin wide teeth happy", "\U0001F600", face_sticker("Big Smile", eye="dot", mouth_kind="grin"), True)
    add("Happy", "Sunshine Smile", "sun sunny bright warm day happy", "\U0001F31E", sun_sticker("Sunshine Smile"))
    add("Happy", "Super Excited", "excited thrilled stars wow amazing", "\U0001F929", face_sticker("Super Excited", eye="stars", mouth_kind="grin", extras=lambda c: p_sparkles(c)))
    add("Happy", "Thumbs Up", "thumb like good approve yes great", "\U0001F44D", thumbs_face("Thumbs Up"), True)
    add("Happy", "Feeling Great", "great awesome fantastic wonderful good", "\U0001F604", face_sticker("Feeling Great", eye="happy", mouth_kind="laugh", cheeks_on=True))
    add("Happy", "Cool Sunglasses", "cool sunglasses shades swag chill", "\U0001F60E", cool_sticker("Cool Sunglasses"))
    add("Happy", "Peaceful", "peaceful calm relaxed serene content", "\U0001F60C", face_sticker("Peaceful", eye="closed", mouth_kind="sweet", cheeks_on=True))
    add("Happy", "Proud", "proud satisfied pleased achievement", "\U0001F60C", face_sticker("Proud", eye="closed", mouth_kind="smile", cheeks_on=True, extras=lambda c: p_sparkles(c)))
    add("Happy", "Good Vibes", "vibes positive energy flowers nice", "\u2728", face_sticker("Good Vibes", eye="happy", mouth_kind="smile", extras=lambda c: S_(lambda cc: p_flower(cc, 60, 90, 16), lambda cc: p_flower(cc, 326, 90, 16, color=BLUE))(c)))
    add("Happy", "Thank You Smile", "thanks thank grateful appreciate", "\U0001F64F", thanks_hands("Thank You Smile"))
    add("Happy", "Joyful Wow", "joy wow delighted amazed surprise happy", "\U0001F604", face_sticker("Joyful Wow", eye="big", mouth_kind="open", extras=lambda c: p_sparkles(c)))

    # ---------------- Sad
    add("Sad", "Sad Face", "sad unhappy down upset blue", "\U0001F61E", face_sticker("Sad Face", eye="sad", mouth_kind="frown"), True)
    add("Sad", "Crying", "cry crying tears weep sob", "\U0001F622", face_sticker("Crying", eye="cry", mouth_kind="frown", extras=tears_both), True)
    add("Sad", "Loud Crying", "bawl sobbing streaming tears cry loud", "\U0001F62D", face_sticker("Loud Crying", eye="squint", mouth_kind="big_o", extras=streams_both))
    add("Sad", "Broken Heart", "broken heart heartbreak hurt pain", "\U0001F494", broken_heart("Broken Heart"))
    add("Sad", "Disappointed", "disappointed letdown unhappy sigh", "\U0001F61E", disappointed("Disappointed"))
    add("Sad", "Lonely", "lonely alone wall empty isolated", "\U0001F614", lonely_sticker("Lonely"))
    add("Sad", "Rainy Mood", "rain rainy cloud gloomy mood", "\U0001F327\uFE0F", rain_sticker("Rainy Mood"))
    add("Sad", "Tired", "tired exhausted weary drained", "\U0001F62B", tired_sticker("Tired"))
    add("Sad", "Worried", "worried anxious nervous concern", "\U0001F61F", worried_sticker("Worried"))
    add("Sad", "Feeling Down", "down low depressed gloomy cloud", "\U0001F614", feeling_down("Feeling Down"))
    add("Sad", "Missing You", "miss missing you longing heart", "\U0001F622", missing_sticker("Missing You"))
    add("Sad", "So Sorry", "sorry apology apologize forgive regret", "\U0001F97A", sorry_sticker("So Sorry"))

    # ---------------- Love
    add("Love", "Love Eyes", "love eyes hearts adore crush", "\U0001F60D", face_sticker("Love Eyes", eye="hearts", mouth_kind="grin", cheeks_on=True), True)
    add("Love", "Blowing Kiss", "kiss blow love mwah", "\U0001F618", kiss_sticker("Blowing Kiss"), True)
    add("Love", "Big Heart", "heart love big red", "\u2764\uFE0F", bigheart_sticker("Big Heart"))
    add("Love", "Warm Hug", "hug hugging embrace cuddle", "\U0001F917", hug_sticker("Warm Hug"))
    add("Love", "Blushing", "blush shy bashful cute pink", "\U0001F633", face_sticker("Blushing", eye="closed", mouth_kind="sweet", cheeks_on=True, extras=lambda c: p_hearts(c, ((70, 96, 30), (324, 100, 26)))))
    add("Love", "Love Letter", "letter mail envelope romantic note", "\U0001F48C", letter_sticker("Love Letter"))
    add("Love", "Flower For You", "flower gift present bloom", "\U0001F337", flower_sticker("Flower For You"))
    add("Love", "Two Hearts", "two hearts couple pair together", "\U0001F495", twohearts_sticker("Two Hearts"))
    add("Love", "I Love You", "love you romantic heart ily", "\u2764\uFE0F", iloveyou_sticker("I Love You"))
    add("Love", "Missing You Love", "miss you longing hearts apart", "\U0001F495", missing_sticker("Missing You Love"))
    add("Love", "Sweet Dreams Kiss", "sweet kiss night love dreams", "\U0001F48B", kiss_sticker("Sweet Dreams Kiss"))
    add("Love", "Red Rose", "rose red flower romance", "\U0001F339", rose_sticker("Red Rose"))

    # ---------------- Angry
    add("Angry", "Angry Face", "angry mad cross upset furious", "\U0001F620", angry_red("Angry Face"), True)
    add("Angry", "Furious", "furious rage enraged livid fire", "\U0001F621", angry_red("Furious", mouth_kind="gritted", color=(235, 80, 70, 255), extras=lambda c: p_flame(c, 192, 52, 0.9)))
    add("Angry", "Grumpy", "grumpy grouchy moody irritated", "\U0001F612", angry_red("Grumpy", eye="angry", mouth_kind="flat", color=(245, 150, 110, 255)))
    add("Angry", "Steaming Mad", "steam smoke mad fuming nose", "\U0001F624", angry_red("Steaming Mad", mouth_kind="gritted", extras=steam_ears))
    add("Angry", "Annoyed", "annoyed irritated bothered fed up", "\U0001F612", angry_red("Annoyed", eye="side", mouth_kind="flat", color=(250, 190, 100, 255)))
    add("Angry", "Fire Anger", "fire burning flames angry heat", "\U0001F525", angry_red("Fire Anger", mouth_kind="gritted", color=(240, 100, 80, 255), extras=lambda c: S_(lambda cc: p_flame(cc, 90, 70, 0.8), lambda cc: p_flame(cc, 294, 70, 0.8))(c)))
    add("Angry", "Frustrated", "frustrated stressed fed pull hair", "\U0001F623", angry_red("Frustrated", eye="squint", mouth_kind="wobble", color=(245, 150, 110, 255)))
    add("Angry", "No Way", "no way refuse never nope stop", "\U0001F645", angry_red("No Way", mouth_kind="frown", extras=lambda c: S_(lambda cc: cc.circle(318, 90, 40, outline=RED, width=9), lambda cc: cc.line([(290, 62), (346, 118)], fill=RED, width=9))(c)))
    add("Angry", "Screaming Mad", "scream shout yell loud angry", "\U0001F92C", angry_red("Screaming Mad", mouth_kind="big_o", color=(235, 80, 70, 255)))
    add("Angry", "Stop Right There", "stop halt hand warning enough", "\u270B", angry_red("Stop Right There", mouth_kind="flat", extras=lambda c: S_(lambda cc: cc.poly([(300, 40), (344, 66), (344, 110), (300, 136), (256, 110), (256, 66)], fill=RED, outline=INK, width=5), lambda cc: cc.text(300, 88, "!", 56, fill=WHITE))(c)))

    # ---------------- Laughing
    add("Laughing", "Laughing Out Loud", "lol laugh laughing funny haha", "\U0001F602", laughing("Laughing Out Loud", extras=lambda c: S_(lambda cc: tear(cc, 92, 150), lambda cc: tear(cc, 292, 150))(c)), True)
    add("Laughing", "Rolling Laughter", "rofl rolling floor laugh hilarious", "\U0001F923", rolling_sticker("Rolling Laughter"), True)
    add("Laughing", "Giggle", "giggle chuckle cute laugh little", "\U0001F606", face_sticker("Giggle", eye="happy", mouth_kind="smile", cheeks_on=True))
    add("Laughing", "Tears Of Joy", "tears joy laugh cry happy", "\U0001F602", laughing("Tears Of Joy", eye="happy", extras=lambda c: S_(lambda cc: tear(cc, 100, 168), lambda cc: tear(cc, 284, 168))(c)))
    add("Laughing", "Hahaha", "haha laugh ha funny hilarious", "\U0001F606", laughing("Hahaha", extras=lambda c: S_(lambda cc: cc.text(70, 80, "ha", 34), lambda cc: cc.text(324, 80, "ha", 34))(c)))
    add("Laughing", "Smirk", "smirk sly smug grin", "\U0001F60F", face_sticker("Smirk", eye="side", mouth_kind="smirk"))
    add("Laughing", "Silly Tongue", "silly tongue playful goofy fun", "\U0001F61B", silly_sticker("Silly Tongue"))
    add("Laughing", "Wink", "wink playful flirt joking", "\U0001F609", face_sticker("Wink", eye="wink", mouth_kind="smile"))
    add("Laughing", "Chuckle", "chuckle snicker laugh quiet", "\U0001F604", face_sticker("Chuckle", eye="closed", mouth_kind="grin", cheeks_on=True))
    add("Laughing", "Cannot Stop Laughing", "cant stop laughing hysterical crack up", "\U0001F923", laughing("Cannot Stop Laughing", color=(255, 190, 80, 255), extras=lambda c: S_(lambda cc: tear(cc, 92, 150), lambda cc: tear(cc, 292, 150))(c)))
    add("Laughing", "Big Laugh", "big laugh loud open mouth funny", "\U0001F603", face_sticker("Big Laugh", eye="happy", mouth_kind="laugh"))
    add("Laughing", "Joking Around", "joke joking kidding prank", "\U0001F61C", face_sticker("Joking Around", eye="wink", mouth_kind="tongue", cheeks_on=True))

    # ---------------- Congratulations
    add("Congratulations", "Congratulations", "congrats congratulations well done party hat", "\U0001F389", congrats_sticker("Congratulations"), True)
    add("Congratulations", "Well Done", "well done great job good work", "\U0001F44F", welldone_sticker("Well Done"), True)
    add("Congratulations", "Happy Birthday", "birthday cake candles bday", "\U0001F382", birthday_sticker("Happy Birthday"), True)
    add("Congratulations", "Party Time", "party time celebrate fun confetti", "\U0001F973", party_sticker("Party Time"))
    add("Congratulations", "Eid Mubarak", "eid mubarak festival moon star blessings", "\U0001F319", eid_sticker("Eid Mubarak"), True)
    add("Congratulations", "Best Wishes", "best wishes regards hopes flowers", "\U0001F490", wishes_sticker("Best Wishes"))
    add("Congratulations", "Good Luck", "luck lucky clover fortune", "\U0001F340", luck_sticker("Good Luck"))
    add("Congratulations", "Winner Trophy", "winner trophy champion cup victory", "\U0001F3C6", winner_sticker("Winner Trophy"))
    add("Congratulations", "Applause", "applause clap clapping bravo cheer", "\U0001F44F", applause_sticker("Applause"))
    add("Congratulations", "Celebration", "celebration balloons festive joy", "\U0001F388", celebration_sticker("Celebration"))
    add("Congratulations", "Mubarak", "mubarak blessed crown royal congratulations", "\U0001F451", mubarak_sticker("Mubarak"))
    add("Congratulations", "Happy Anniversary", "anniversary years love couple hearts", "\U0001F495", anniversary_sticker("Happy Anniversary"))

    # ---------------- Greetings
    add("Greetings", "Salaam", "salaam salam peace hello islamic greeting", "\U0001F44B", salaam_sticker("Salaam"), True)
    add("Greetings", "Assalamu Alaikum", "assalamu alaikum alaykum peace be upon you greeting", "\U0001F54C", salaam_sticker("Assalamu Alaikum"), True)
    add("Greetings", "Hello", "hello hi hey greeting wave", "\U0001F44B", wave_sticker("Hello"), True)
    add("Greetings", "Hi There", "hi there hey wave friendly", "\U0001F44B", wave_sticker("Hi There"))
    add("Greetings", "Good Morning", "good morning sunrise early day", "\U0001F305", sunrise_sticker("Good Morning"), True)
    add("Greetings", "Good Night", "good night sleep moon stars bed", "\U0001F319", moon_sticker("Good Night"), True)
    add("Greetings", "Good Evening", "good evening sunset dusk night", "\U0001F307", evening_sticker("Good Evening"))
    add("Greetings", "Goodbye", "goodbye bye farewell wave leaving", "\U0001F44B", bye_sticker("Goodbye"))
    add("Greetings", "Welcome", "welcome greet arrive open arms", "\U0001F917", welcome_sticker("Welcome"))
    add("Greetings", "How Are You", "how are you question ask well", "\u2753", question_sticker("How Are You"))
    add("Greetings", "See You Soon", "see you soon later bye meet", "\U0001F44B", bye_sticker("See You Soon"))
    add("Greetings", "Peace", "peace calm sign harmony", "\u270C\uFE0F", peace_sticker("Peace"))

    # ---------------- Animals
    add("Animals", "Cat", "cat kitten kitty meow pet", "\U0001F431", animal("Cat", (250, 190, 120, 255), ears="cat", inner=PINK, extra=cat_extra, nose=PINK), True)
    add("Animals", "Dog", "dog puppy pet woof", "\U0001F436", animal("Dog", (225, 190, 140, 255), ears="floppy", snout=CREAM, extra=dog_spot), True)
    add("Animals", "Rabbit", "rabbit bunny hare ears", "\U0001F430", animal("Rabbit", WHITE, ears="long", inner=PINK, nose=PINK))
    add("Animals", "Bear", "bear teddy brown cub", "\U0001F43B", animal("Bear", BROWN, ears="round", inner=(220, 170, 130, 255), snout=(225, 190, 150, 255)))
    add("Animals", "Panda", "panda bamboo china bear", "\U0001F43C", panda("Panda"))
    add("Animals", "Owl", "owl bird night wise", "\U0001F989", owl("Owl"))
    add("Animals", "Lion", "lion king mane roar", "\U0001F981", lion("Lion"))
    add("Animals", "Monkey", "monkey ape banana jungle", "\U0001F435", monkey("Monkey"))
    add("Animals", "Fox", "fox red clever forest", "\U0001F98A", fox("Fox"))
    add("Animals", "Pig", "pig piggy farm oink", "\U0001F437", pig("Pig"))
    add("Animals", "Frog", "frog toad green pond", "\U0001F438", frog("Frog"))
    add("Animals", "Chick", "chick bird baby yellow chicken", "\U0001F424", chick("Chick"))
    add("Animals", "Penguin", "penguin bird ice cold", "\U0001F427", penguin("Penguin"))
    add("Animals", "Mouse", "mouse mice small cheese", "\U0001F42D", mouse("Mouse"))

    # ---------------- Funny
    add("Funny", "Shocked", "shocked surprised gasp omg astonished", "\U0001F631", shocked_sticker("Shocked"), True)
    add("Funny", "Facepalm", "facepalm oops embarrassed ugh", "\U0001F926", facepalm_sticker("Facepalm"))
    add("Funny", "Thinking", "thinking hmm wonder ponder idea", "\U0001F914", thinking_sticker("Thinking"), True)
    add("Funny", "Crazy", "crazy wild mad silly weird", "\U0001F92A", crazy_sticker("Crazy"))
    add("Funny", "Dizzy", "dizzy spin confused stars woozy", "\U0001F635", dizzy_sticker("Dizzy"))
    add("Funny", "Nerd", "nerd glasses smart geek study", "\U0001F913", nerd_sticker("Nerd"))
    add("Funny", "Ghost", "ghost boo spooky halloween", "\U0001F47B", ghost_sticker("Ghost"))
    add("Funny", "Robot", "robot machine bot metal tech", "\U0001F916", robot_sticker("Robot"))
    add("Funny", "Alien", "alien space ufo green", "\U0001F47D", alien_sticker("Alien"))
    add("Funny", "Sneaky", "sneaky sly plotting scheme", "\U0001F60F", sneaky_sticker("Sneaky"))
    add("Funny", "Confused", "confused puzzled question lost huh", "\U0001F615", confused_sticker("Confused"))
    add("Funny", "Eye Roll", "eye roll whatever bored annoyed", "\U0001F644", eyeroll_sticker("Eye Roll"))
    add("Funny", "Secret", "secret zip lips quiet hush", "\U0001F910", secret_sticker("Secret"))
    add("Funny", "Nervous Sweat", "sweat nervous awkward uh oh", "\U0001F605", sweating_sticker("Nervous Sweat"))

    # ---------------- Everyday
    add("Everyday", "OK", "ok okay fine alright sure", "\U0001F44C", ok_sticker("OK"), True)
    add("Everyday", "Yes", "yes agree correct right sure", "\u2705", yes_no("Yes", True), True)
    add("Everyday", "No", "no disagree wrong never nope", "\u274C", yes_no("No", False))
    add("Everyday", "Please", "please beg request kindly", "\U0001F97A", please_sticker("Please"))
    add("Everyday", "Thanks", "thanks thank you grateful", "\U0001F64F", thanks_hands("Thanks"), True)
    add("Everyday", "Busy", "busy working occupied work", "\U0001F4BC", busy_sticker("Busy"))
    add("Everyday", "On My Way", "on my way coming car driving", "\U0001F697", onmyway_sticker("On My Way"), True)
    add("Everyday", "Call Me", "call me phone ring talk", "\U0001F4DE", phone_sticker("Call Me"))
    add("Everyday", "Wait", "wait hold on moment pause", "\u270B", wait_sticker("Wait"))
    add("Everyday", "Hungry", "hungry food burger eat meal", "\U0001F354", hungry_sticker("Hungry"))
    add("Everyday", "Coffee Time", "coffee tea cup break drink", "\u2615", coffee_sticker("Coffee Time"))
    add("Everyday", "Sleepy", "sleepy sleep nap zzz bed", "\U0001F634", sleepy_sticker("Sleepy"))
    add("Everyday", "Hurry Up", "hurry up fast quick late clock", "\u23F0", hurry_sticker("Hurry Up"))
    add("Everyday", "Be Right Back", "be right back brb later wait", "\U0001F551", brb_sticker("Be Right Back"))


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    build_list()
    seen = set()
    for ident, name, cat, words, emoji, pop, fn in ST:
        assert ident not in seen, ident
        seen.add(ident)
    only = set(sys.argv[1:])
    for ident, name, cat, words, emoji, pop, fn in ST:
        if only and ident not in only and name not in only and cat not in only:
            continue
        c = Canvas()
        fn(c)
        img = c.finish()
        img.save(os.path.join(OUT_DIR, ident + ".png"), optimize=True)
    # the list (English only)
    with open(LIST_FILE, "w", encoding="utf-8") as f:
        f.write("# Dictate keyboard - sticker list. Own file of the app (assets/sticker_data.txt); the pictures are assets/stickers/<id>.png.\n")
        f.write("# English only: no Urdu, Hindi or Arabic names or search words. Made by tools/build_stickers.py.\n")
        f.write("# Line format:   id | Name | search words | fallback emoji | popular(1 or 0)\n")
        f.write("# A line \"## Category\" starts a category (a tab of the sticker panel). Lines that start with \"# \" are comments.\n")
        f.write("# The fallback emoji is written as text only when the open app does not accept sticker pictures.\n")
        for cat in CATS:
            f.write("\n## %s\n" % cat)
            for ident, name, c2, words, emoji, pop, fn in ST:
                if c2 == cat:
                    f.write("%s | %s | %s | %s | %d\n" % (ident, name, words, emoji, 1 if pop else 0))
    print("stickers:", len(ST))


if __name__ == "__main__":
    main()
