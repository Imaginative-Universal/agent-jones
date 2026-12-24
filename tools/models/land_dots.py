"""Land dots for the hack's globe (scene/Atlas.kt).

Natural Earth 1:110m land (public domain, naturalearthdata.com; the copy in ne/ came from
github.com/nvkelso/natural-earth-vector) sampled at evenly spread points on the sphere (a Fibonacci lattice), keeping
those on land. Writes app/src/main/assets/cloud/land.bin: "LAND", int count, then count x (int16 lon*100, int16 lat*100),
little-endian. Run: python tools/models/land_dots.py [lattice points, default 26000]
"""
import json, math, os, struct, sys

here = os.path.dirname(os.path.abspath(__file__))
src = os.path.join(here, "ne", "ne_110m_land.geojson")
out = os.path.join(here, "..", "..", "app", "src", "main", "assets", "cloud", "land.bin")
N = int(sys.argv[1]) if len(sys.argv) > 1 else 26000

polys = []  # list of (bbox, rings)
for f in json.load(open(src, encoding="utf-8"))["features"]:
    g = f["geometry"]
    parts = g["coordinates"] if g["type"] == "MultiPolygon" else [g["coordinates"]]
    for rings in parts:
        xs = [p[0] for p in rings[0]]; ys = [p[1] for p in rings[0]]
        polys.append(((min(xs), min(ys), max(xs), max(ys)), rings))

def inside(ring, x, y):
    c = False
    j = len(ring) - 1
    for i in range(len(ring)):
        xi, yi = ring[i][0], ring[i][1]; xj, yj = ring[j][0], ring[j][1]
        if (yi > y) != (yj > y) and x < (xj - xi) * (y - yi) / (yj - yi) + xi:
            c = not c
        j = i
    return c

def land(x, y):
    for (x0, y0, x1, y1), rings in polys:
        if x0 <= x <= x1 and y0 <= y <= y1 and inside(rings[0], x, y) and not any(inside(h, x, y) for h in rings[1:]):
            return True
    return False

golden = math.pi * (3 - math.sqrt(5))
dots = []
for i in range(N):
    z = 1 - 2 * (i + 0.5) / N
    lat = math.degrees(math.asin(z))
    lon = math.degrees((i * golden) % (2 * math.pi))
    if lon > 180: lon -= 360
    if lat < -62: continue  # Antarctica would crowd the bottom of the globe
    if land(lon, lat): dots.append((lon, lat))

with open(out, "wb") as fo:
    fo.write(b"LAND"); fo.write(struct.pack("<i", len(dots)))
    for lon, lat in dots: fo.write(struct.pack("<hh", round(lon * 100), round(lat * 100)))
print(f"{len(dots)} land dots of {N} -> {os.path.normpath(out)}")
