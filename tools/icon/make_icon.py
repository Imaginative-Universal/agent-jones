"""Draws the Agent Jones launcher icon: a dark chip tile with circuit traces, a fedora over one glowing cursor eye.

Usage: python tools/icon/make_icon.py   (writes app/src/main/res/mipmap-xxxhdpi/ic_spatial_launcher.png, 1024 px)
Drawn at 4x and scaled down for smooth edges. Seeded, so every run gives the same picture.
"""
import math
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

S = 4096  # drawing size; the output is 1024
OUT = Path(__file__).resolve().parents[2] / "app/src/main/res/mipmap-xxxhdpi/ic_spatial_launcher.png"

BG_TOP = (8, 22, 32)
BG_BOTTOM = (2, 6, 10)
CYAN = (64, 242, 255)
CYAN_DIM = (30, 120, 135)
HAT = (6, 10, 14)
HAT_EDGE = (40, 200, 215)
AMBER = (255, 182, 72)


def gradient(size, top, bottom):
    img = Image.new("RGB", (size, size))
    d = ImageDraw.Draw(img)
    for y in range(size):
        t = y / (size - 1)
        d.line([(0, y), (size, y)], fill=tuple(int(a + (b - a) * t) for a, b in zip(top, bottom)))
    return img


def traces(d, rnd, colour, width, count):
    """Manhattan and 45-degree walks from the tile's edges toward the middle, each ending in a pad."""
    g = S // 64
    for _ in range(count):
        side = rnd.randrange(4)
        pos = rnd.randrange(6, 58) * g
        x, y = [(pos, 0), (S, pos), (pos, S), (0, pos)][side]
        inward = [(0, 1), (-1, 0), (0, -1), (1, 0)][side]
        pts = [(x, y)]
        d_ = inward
        for _ in range(rnd.randrange(3, 7)):
            n = rnd.randrange(2, 7)
            x += d_[0] * n * g
            y += d_[1] * n * g
            pts.append((x, y))
            # turn 45 or 90 degrees, but keep heading roughly inward
            choices = [inward, (inward[0] + inward[1], inward[1] - inward[0]), (inward[0] - inward[1], inward[1] + inward[0])]
            d_ = rnd.choice(choices)
            d_ = (max(-1, min(1, d_[0])), max(-1, min(1, d_[1])))
        # stop before the centre, where the hat is
        if math.hypot(x - S / 2, y - S / 2) < S * 0.30:
            continue
        d.line(pts, fill=colour, width=width, joint="curve")
        r = width * 1.8
        d.ellipse([x - r, y - r, x + r, y + r], fill=colour)


def main():
    rnd = random.Random(2027)
    img = gradient(S, BG_TOP, BG_BOTTOM)

    # Circuit board: a dim layer, then a bright layer blurred into a glow.
    board = Image.new("RGB", (S, S), (0, 0, 0))
    bd = ImageDraw.Draw(board)
    traces(bd, rnd, CYAN_DIM, S // 220, 60)
    lit = Image.new("RGB", (S, S), (0, 0, 0))
    ld = ImageDraw.Draw(lit)
    traces(ld, rnd, CYAN, S // 180, 14)
    glow = lit.filter(ImageFilter.GaussianBlur(S // 90))
    img = Image.composite(board, img, board.convert("L").point(lambda v: 255 if v > 8 else 0))
    img = add(img, glow, 1.0)
    img = add(img, lit, 1.0)

    d = ImageDraw.Draw(img)
    cx, cy = S / 2, S * 0.54

    # A soft halo behind the hat, so it reads against the board.
    halo = Image.new("L", (S, S), 0)
    ImageDraw.Draw(halo).ellipse([cx - S * 0.36, cy - S * 0.36, cx + S * 0.36, cy + S * 0.30], fill=255)
    halo = halo.filter(ImageFilter.GaussianBlur(S // 18))
    img = Image.composite(Image.new("RGB", (S, S), BG_BOTTOM), img, halo)
    d = ImageDraw.Draw(img)

    # The fedora: brim (a flat ellipse), crown (a rounded trapezoid with a pinch), band.
    brim = [cx - S * 0.33, cy - S * 0.035, cx + S * 0.33, cy + S * 0.075]
    crown = [
        (cx - S * 0.19, cy + S * 0.01), (cx - S * 0.17, cy - S * 0.17), (cx - S * 0.10, cy - S * 0.235),
        (cx - S * 0.02, cy - S * 0.20), (cx + S * 0.02, cy - S * 0.20), (cx + S * 0.10, cy - S * 0.235),
        (cx + S * 0.17, cy - S * 0.17), (cx + S * 0.19, cy + S * 0.01),
    ]
    edge = S // 140
    d.ellipse([b + (-edge if i < 2 else edge) for i, b in enumerate(brim)], fill=HAT_EDGE)
    d.ellipse(brim, fill=HAT)
    d.polygon(crown, fill=HAT, outline=HAT_EDGE, width=edge)
    d.rectangle([cx - S * 0.185, cy - S * 0.055, cx + S * 0.185, cy - S * 0.005], fill=AMBER)

    # Under the brim, in the shadow: one glowing text cursor, the only face Jones has.
    eye = Image.new("RGB", (S, S), (0, 0, 0))
    ed = ImageDraw.Draw(eye)
    w, h = S * 0.06, S * 0.11
    ey = cy + S * 0.13
    ed.rectangle([cx - w / 2, ey, cx + w / 2, ey + h], fill=CYAN)
    img = add(img, eye.filter(ImageFilter.GaussianBlur(S // 40)), 1.2)
    img = add(img, eye, 1.0)

    out = img.resize((1024, 1024), Image.LANCZOS)
    out.save(OUT)
    print(f"wrote {OUT}")


def add(base, layer, k):
    """Additive blend of [layer] onto [base], scaled by [k]."""
    from PIL import ImageChops
    if k != 1.0:
        layer = layer.point(lambda v: min(255, int(v * k)))
    return ImageChops.add(base, layer)


if __name__ == "__main__":
    sys.exit(main())
