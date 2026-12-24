"""
Colours Kevin's points from his webcam clip, so the flat picture turns into points without changing colour.

Reads `app/src/main/assets/cloud/kevin.bin` (made by kevin_cloud.py) and the first frame of
`app/src/main/res/raw/kevin_cam.mp4`, projects frame 0's body points and the set points through the webcam, and
writes `app/src/main/assets/cloud/kevin_rgb.bin`:

    "KRGB", int n, int nSet, then n + nSet records of r, g, b, seen (bytes; body first, then set)

`seen` is 255 where the point is the nearest thing the webcam sees at that pixel, 0 where it is hidden (its back,
or behind his arm): those take the colour in front of them, darkened, in the app.

The clip was made from a render frame by an image model, which drew him larger and a little lower: the measured
fit (16 Dec 2026) is the projection scaled by ZOOM about the frame's centre and moved DX, DY pixels. Outside.kt
shows the picture with the same numbers (VIDEO_ZOOM, VIDEO_DX, VIDEO_DY); change both together.

    python tools/models/kevin_colour.py            (needs ffmpeg on PATH, Pillow, numpy)
"""
import math
import os
import struct
import subprocess
import sys
import tempfile

import numpy as np
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
BIN = os.path.join(ROOT, "app", "src", "main", "assets", "cloud", "kevin.bin")
CLIP = os.path.join(ROOT, "app", "src", "main", "res", "raw", "kevin_cam.mp4")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "cloud", "kevin_rgb.bin")
W, H = 1280, 720
ZOOM, DX, DY = 1.18, 3.0, 9.0
CELL = 6          # depth-test cell, pixels
SLACK = 0.06      # metres behind the nearest point in a cell that still count as seen


def main():
    b = open(BIN, "rb").read()
    assert b[:4] == b"KVN1", "not a Kevin file"
    o = 4
    frames, n, nset = struct.unpack_from("<iii", b, o); o += 12
    o += 4
    cx, cy, cz, hfov, aspect, tilt = struct.unpack_from("<6f", b, o); o += 24
    setp = np.array([struct.unpack_from("<3h", b, o + i * 8) for i in range(nset)], dtype=np.float64) / 1000.0
    o += nset * 8 + n
    body = np.frombuffer(b, dtype="<i2", count=n * 3, offset=o).reshape(n, 3).astype(np.float64) / 1000.0
    pts = np.vstack([body, setp])

    with tempfile.TemporaryDirectory() as tmp:
        png = os.path.join(tmp, "f0.png")
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", CLIP, "-frames:v", "1", png], check=True)
        img = np.asarray(Image.open(png).convert("RGB").resize((W, H)), dtype=np.uint8)

    t = math.radians(tilt)
    fwd = np.array([0, -math.sin(t), -math.cos(t)]); right = np.array([-1.0, 0, 0]); up = np.array([0, math.cos(t), -math.sin(t)])
    th = math.tan(math.radians(hfov / 2))
    d = pts - np.array([cx, cy, cz])
    zf = d @ fwd; xr = d @ right; yu = d @ up
    zf = np.where(zf > 1e-4, zf, np.nan)
    u = (0.5 + xr / zf / th / 2) * W
    v = (0.5 - yu / zf / (th / aspect) / 2) * H
    u = (u - W / 2) * ZOOM + W / 2 + DX
    v = (v - H / 2) * ZOOM + H / 2 + DY
    inside = np.isfinite(u) & (u >= 0) & (u < W) & (v >= 0) & (v < H)
    ui = np.clip(np.nan_to_num(u), 0, W - 1).astype(int); vi = np.clip(np.nan_to_num(v), 0, H - 1).astype(int)

    # Nearest depth per cell, from every point (body and set): the depth test.
    gw, gh = W // CELL + 1, H // CELL + 1
    near = np.full(gw * gh, np.inf)
    cell = (vi // CELL) * gw + ui // CELL
    np.minimum.at(near, cell[inside], zf[inside])
    seen = inside & (zf <= near[cell] + SLACK)

    rgb = img[vi, ui]
    out = np.zeros((len(pts), 4), dtype=np.uint8)
    out[:, :3] = np.where(inside[:, None], rgb, 0)
    out[:, 3] = np.where(seen, 255, 0)
    with open(OUT, "wb") as f:
        f.write(b"KRGB"); f.write(struct.pack("<ii", n, nset)); f.write(out.tobytes())
    print("kevin_rgb.bin: %d body points (%d seen), %d set points (%d in frame, %d seen)" % (
        n, int(seen[:n].sum()), nset, int(inside[n:].sum()), int(seen[n:].sum())))


if __name__ == "__main__":
    sys.exit(main())
