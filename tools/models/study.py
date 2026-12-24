"""
The wizard's study props for chapter 4's library (Blender 5.1, background):

    "C:/Program Files/Blender Foundation/Blender 5.1/blender.exe" -b -P tools/models/study.py -- <out dir>

Writes:
- lectern_base.glb: an octagonal plinth and a turned column, origin at the floor, top of the column at y 1.0. The game
  stretches it in y to meet the desk.
- lectern_top.glb: the slanted desk, modelled upright (its face in the xy plane, facing +z, the board behind it) with
  a ledge along the bottom; origin at the face's centre. The game turns it back with the essay panel, which lies on it.
- armillary_stand.glb (origin at the floor; the rings' centre at y ARM_Y) and armillary_ring_0..2.glb (origin at the
  rings' centre, so the game turns each in place).
- candlestick.glb: a tall floor candlestick, origin at the floor; the wick at y CANDLE_TOP.
- sconce.glb: a wall sconce, origin at its back plate's centre (the plate against the bookcase, facing +z); the wick
  at SCONCE_WICK.
- study_sheet.png, a contact sheet, and study_close.png, the lectern and candles at eye height.

The helpers (materials, textures, boxes, export) are props.py's, run from its source up to its props.
"""
import math
import sys
from pathlib import Path

import bpy
import numpy as np

HERE = Path(__file__).resolve().parent
src = (HERE / "props.py").read_text(encoding="utf-8")
exec(compile(src.split("# ---------------------------------------------------------------- the props")[0], "props.py", "exec"))

ARM_Y = 1.18
CANDLE_TOP = 1.27
SCONCE_WICK = (0.0, 0.135, 0.13)

WALNUT = (0.075, 0.038, 0.018)
BRASS = (0.62, 0.42, 0.16)
WAX = (0.5, 0.4, 0.24)


def walnut(seed, size=0.6):
    return mat(f"walnut{seed}", WALNUT, 0.42, tex=lambda c: wood_tex(c, seed), size=size)


def brass():
    return mat("brass", BRASS, 0.32, metal=1.0, tex=lambda c: brushed_tex(c, 21), size=0.12)


def wax():
    return mat("wax", WAX, 0.55)


def turned(y0, profile, m, verts=32):
    """A lathe-turned part: [profile] is a list of (height above y0, radius) pairs, stacked as short cylinders."""
    for (h0, r0), (h1, r1) in zip(profile, profile[1:]):
        if h1 <= h0:
            continue
        bpy.ops.mesh.primitive_cone_add(radius1=r0, radius2=r1, depth=h1 - h0, vertices=verts, location=app(0, y0 + (h0 + h1) / 2, 0))
        finish(bpy.context.object, m)


def ring(r, minor, m, axis="Z", seg=96):
    bpy.ops.mesh.primitive_torus_add(major_radius=r, minor_radius=minor, major_segments=seg, minor_segments=10)
    o = bpy.context.object
    if axis == "X":
        o.rotation_euler = (0, math.pi / 2, 0)
    elif axis == "Y":
        o.rotation_euler = (math.pi / 2, 0, 0)
    bpy.ops.object.transform_apply(rotation=True)
    return finish(o, m)


def ticks(r, n, m, plane="XY", size=(0.004, 0.012, 0.004), y=0.0):
    """Marks round a ring of radius [r] in an app plane: XY (facing +z) or XZ (flat)."""
    for k in range(n):
        a = 2 * math.pi * k / n
        long = k % (n // 12 if n >= 12 else 1) == 0
        s = (size[0], size[1] * (1.8 if long else 1.0), size[2])
        if plane == "XY":
            c = app(math.cos(a) * r, y + math.sin(a) * r, 0)
            bpy.ops.mesh.primitive_cube_add(size=1, location=c)
            o = bpy.context.object
            o.scale = (s[0], s[2], s[1])
            o.rotation_euler = (0, -a + math.pi / 2, 0)
        else:
            c = app(math.cos(a) * r, y, math.sin(a) * r)
            bpy.ops.mesh.primitive_cube_add(size=1, location=c)
            o = bpy.context.object
            o.scale = (s[1], s[0], s[2])
            o.rotation_euler = (0, 0, -a)
        bpy.ops.object.transform_apply(scale=True, rotation=True)
        finish(o, m, smooth=False)


# ---------------------------------------------------------------- lectern

def lectern_base():
    clear()
    MATS.clear()
    w = walnut(31)
    b = brass()
    # An octagonal plinth in two steps, on four bun feet.
    cyl(app(0, 0.06, 0), 0.25, 0.05, w, verts=8, bevel=0.006)
    cyl(app(0, 0.105, 0), 0.2, 0.04, w, verts=8, bevel=0.005)
    for k in range(4):
        a = math.pi / 4 + k * math.pi / 2
        sphere(app(math.cos(a) * 0.2, 0.025, math.sin(a) * 0.2), 0.035, w)
    # The turned column: an urn, a long shaft with collars, a capital.
    turned(0.125, [(0, 0.075), (0.03, 0.09), (0.06, 0.06), (0.2, 0.045), (0.26, 0.085), (0.34, 0.09), (0.4, 0.06),
                   (0.46, 0.04), (0.78, 0.038), (0.8, 0.06), (0.82, 0.055), (0.84, 0.04)], w)
    cyl(app(0, 0.135 + 0.05, 0), 0.093, 0.01, b, verts=32)
    cyl(app(0, 0.125 + 0.79, 0), 0.062, 0.008, b, verts=32)
    box(app(0, 0.985, 0), (0.2, 0.14, 0.03), w, 0.006)
    export("lectern_base")


def lectern_top():
    """Upright: the desk's face in the xy plane at z 0, 0.56 wide, 0.5 tall; the ledge at the bottom holds the book."""
    clear()
    MATS.clear()
    w = walnut(32, 0.8)
    edge = walnut(33, 0.4)
    b = brass()
    box(app(0, 0, -0.015), (0.56, 0.03, 0.5), w, 0.004)
    # A raised moulding round the back's edge, and a carved panel behind.
    for sx in (-1, 1):
        box(app(sx * 0.27, 0, -0.035), (0.03, 0.02, 0.5), edge, 0.005)
    box(app(0, 0.24, -0.035), (0.56, 0.02, 0.03), edge, 0.005)
    # The ledge: a lip along the bottom, deep enough for a thick book, with brass ends.
    box(app(0, -0.262, 0.03), (0.6, 0.09, 0.028), edge, 0.006)
    box(app(0, -0.24, 0.072), (0.6, 0.012, 0.03), edge, 0.004)
    for sx in (-1, 1):
        sphere(app(sx * 0.3, -0.25, 0.072), 0.014, b)
    # A bracket behind, where the column meets it.
    box(app(0, -0.1, -0.08), (0.12, 0.1, 0.24), edge, 0.008)
    export("lectern_top")


# ---------------------------------------------------------------- armillary sphere

def armillary_stand():
    clear()
    MATS.clear()
    w = walnut(41)
    b = brass()
    # Three splayed legs to a turned pillar.
    for k in range(3):
        a = k * 2 * math.pi / 3 + math.pi / 2
        rod(app(math.cos(a) * 0.26, 0.02, math.sin(a) * 0.26), app(math.cos(a) * 0.05, 0.42, math.sin(a) * 0.05), 0.018, w)
        sphere(app(math.cos(a) * 0.26, 0.02, math.sin(a) * 0.26), 0.026, b)
    turned(0.4, [(0, 0.06), (0.04, 0.07), (0.08, 0.04), (0.3, 0.03), (0.36, 0.06), (0.42, 0.035), (0.48, 0.03)], w)
    # The fixed meridian ring standing in the pillar's cup, and the earth at the middle.
    top = 0.4 + 0.48
    cyl(app(0, top + 0.01, 0), 0.06, 0.02, b, verts=32)
    rod(app(0, top, 0), app(0, ARM_Y - 0.2, 0), 0.012, b)
    ring(0.205, 0.008, b, axis="Y")  # in the xy plane, made at the origin and moved up
    bpy.context.object.location = app(0, ARM_Y, 0)
    bpy.ops.object.transform_apply(location=True)
    ticks(0.205, 72, b, "XY", size=(0.003, 0.012, 0.004), y=ARM_Y)
    # The horizon: a flat brass band, carried on the meridian.
    bpy.ops.mesh.primitive_cylinder_add(radius=0.225, depth=0.014, vertices=96, end_fill_type="NOTHING", location=app(0, ARM_Y, 0))
    hz = bpy.context.object
    sol = hz.modifiers.new("thick", "SOLIDIFY")
    sol.thickness = 0.004
    finish(hz, mat("brass_plain", BRASS, 0.32, metal=1.0))
    earth = mat("earth", (0.015, 0.035, 0.06), 0.35, tex=lambda c: earth_tex(c, 44), size=0.08)
    sphere(app(0, ARM_Y, 0), 0.04, earth, seg=32)
    rod(app(0, ARM_Y - 0.205, 0), app(0, ARM_Y + 0.205, 0), 0.003, b)
    export("armillary_stand")


def earth_tex(rgb, seed, n=256):
    rng = np.random.default_rng(seed)
    land = noise(n, 5, rng) * 0.7 + noise(n, 17, rng) * 0.3 > 0.55
    sea = np.array(rgb)[None, None, :] * (0.85 + 0.3 * noise(n, 9, rng)[..., None])
    return np.where(land[..., None], np.array([0.36, 0.22, 0.06]), sea)


def armillary_rings():
    """Three rings round the centre: the equator (with hour marks), the ecliptic (a wide band), a colure."""
    specs = [
        ("armillary_ring_0", 0.17, 0.006, "Z", 48),
        ("armillary_ring_1", 0.145, 0.0, "Z", 0),
        ("armillary_ring_2", 0.12, 0.005, "X", 0),
    ]
    for name, r, minor, axis, n in specs:
        clear()
        MATS.clear()
        b = brass()
        if minor > 0:
            ring(r, minor, b, axis=axis)
            if n:
                ticks(r, n, b, "XZ", size=(0.003, 0.01, 0.004))
        else:
            # The ecliptic: a band 2 cm wide with a dark engraved zodiac track, tipped 23.4 degrees.
            bpy.ops.mesh.primitive_cylinder_add(radius=r, depth=0.022, vertices=96, end_fill_type="NOTHING", location=(0, 0, 0))
            o = bpy.context.object
            s = o.modifiers.new("thick", "SOLIDIFY")
            s.thickness = 0.003
            band = mat("band", BRASS, 0.35, metal=1.0, tex=lambda c: zodiac_tex(c, 51), size=0.25)
            finish(o, band)
            o.rotation_euler = (math.radians(23.4), 0, 0)
            bpy.ops.object.transform_apply(rotation=True)
        export(name)


def zodiac_tex(rgb, seed, n=512):
    """Brass with twelve engraved houses: dark rules and a row of small dark marks between them."""
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:n, 0:n] / n
    c = np.array(rgb)[None, None, :] * (0.9 + 0.1 * noise(n, 20, rng)[..., None])
    rule = (np.abs(((x * 12) % 1) - 0.5) > 0.485) | (np.abs(y - 0.2) < 0.01) | (np.abs(y - 0.8) < 0.01)
    marks = ((np.abs(((x * 72) % 1) - 0.5) < 0.12) & (np.abs(y - 0.5) < 0.12))
    return np.where((rule | marks)[..., None], c * 0.25, c)


# ---------------------------------------------------------------- candles

def candle(y0, h, m, r=0.022):
    """A wax candle standing at y0, with a few runs of wax and a black wick."""
    cyl(app(0, y0 + h / 2, 0), r, h, m, verts=24)
    rng = np.random.default_rng(int(y0 * 1000))
    for k in range(4):
        a = rng.random() * 2 * math.pi
        l = 0.02 + rng.random() * 0.05
        rod(app(math.cos(a) * r, y0 + h - 0.004, math.sin(a) * r), app(math.cos(a) * r * 1.05, y0 + h - l, math.sin(a) * r * 1.05), 0.005, m, verts=8)
    wick = mat("wick", (0.02, 0.018, 0.015), 0.9)
    rod(app(0, y0 + h - 0.002, 0), app(0.002, y0 + h + 0.012, 0), 0.0015, wick, verts=6)


def candlestick():
    clear()
    MATS.clear()
    b = brass()
    w = wax()
    # A heavy dished foot, a tall knopped stem, a drip pan.
    turned(0.0, [(0, 0.16), (0.02, 0.16), (0.04, 0.12), (0.07, 0.05), (0.1, 0.035), (0.14, 0.05), (0.17, 0.03),
                 (0.9, 0.022), (0.93, 0.045), (0.96, 0.025), (1.03, 0.02), (1.06, 0.035), (1.08, 0.03)], b)
    cyl(app(0, 1.085, 0), 0.075, 0.01, b, verts=48)
    cyl(app(0, 1.1, 0), 0.03, 0.03, b, verts=32)
    candle(1.115, CANDLE_TOP - 0.012 - 1.115, w, r=0.024)
    export("candlestick")


def sconce():
    clear()
    MATS.clear()
    b = brass()
    w = wax()
    # A back plate on the bookcase, an S-curved arm out to a cup and pan.
    # The back plate is wood: a flat brass one mirrored the room and read as a blank card (emulator, 17 Dec).
    box(app(0, 0, 0.004), (0.06, 0.008, 0.13), walnut(61, 0.3), 0.004)
    cyl(app(0, -0.03, 0.01), 0.018, 0.006, b, axis="Y", verts=24)
    sphere(app(0, 0.07, 0.01), 0.01, b)
    pts = [(0, -0.03, 0.01), (0, -0.04, 0.05), (0, -0.02, 0.09), (0, 0.02, 0.115), (0, 0.04, 0.13)]
    for p, q in zip(pts, pts[1:]):
        rod(app(*p), app(*q), 0.006, b, verts=10)
    cyl(app(0, 0.045, 0.13), 0.04, 0.006, b, verts=40)
    cyl(app(0, 0.055, 0.13), 0.017, 0.016, b, verts=24)
    bpy.ops.object.select_all(action="DESELECT")
    candle(0.06, SCONCE_WICK[1] - 0.012 - 0.06, w, r=0.016)
    # The candle was made on the y axis: move it out onto the cup.
    for o in bpy.context.scene.objects:
        if o.type == "MESH" and o.data.materials and o.data.materials[0].name in ("wax", "wick"):
            o.location = o.location + app(0, 0, 0.13)
    export("sconce")


# ---------------------------------------------------------------- review renders

def render(path, names, cam, look_at, lens, res):
    clear()
    for i, (name, at) in enumerate(names):
        bpy.ops.import_scene.gltf(filepath=str(OUT / f"{name}.glb"))
        for o in bpy.context.selected_objects:
            o.location = o.location + app(*at)
    bpy.ops.object.camera_add(location=app(*cam))
    c = bpy.context.object
    d = app(*look_at) - app(*cam)
    c.rotation_euler = d.to_track_quat("-Z", "Y").to_euler()
    c.data.lens = lens
    bpy.context.scene.camera = c
    bpy.ops.object.light_add(type="POINT", location=app(0.3, 1.9, 0.6))
    bpy.context.object.data.energy = 250
    bpy.context.object.data.color = (1.0, 0.78, 0.5)
    bpy.ops.object.light_add(type="SUN", location=(0, 0, 5), rotation=(math.radians(50), 0, math.radians(-30)))
    bpy.context.object.data.energy = 1.2
    world = bpy.data.worlds.new("w")
    world.use_nodes = True
    world.node_tree.nodes["Background"].inputs["Color"].default_value = (0.03, 0.025, 0.02, 1)
    bpy.context.scene.world = world
    sc = bpy.context.scene
    engines = [e.identifier for e in bpy.types.RenderSettings.bl_rna.properties["engine"].enum_items]
    sc.render.engine = next((e for e in ("BLENDER_EEVEE_NEXT", "BLENDER_EEVEE") if e in engines), engines[0])
    sc.render.resolution_x, sc.render.resolution_y = res
    sc.render.filepath = str(path)
    bpy.ops.render.render(write_still=True)


lectern_base()
lectern_top()
armillary_stand()
armillary_rings()
candlestick()
sconce()
# The sheet: everything stood as in the game (the desk tipped back on its column by code there, upright here).
render(OUT / "study_sheet.png", [("lectern_base", (-0.9, 0, 0)), ("lectern_top", (-0.9, 1.3, 0)),
                                  ("armillary_stand", (0, 0, 0)), ("armillary_ring_0", (0, ARM_Y, 0)),
                                  ("armillary_ring_1", (0, ARM_Y, 0)), ("armillary_ring_2", (0, ARM_Y, 0)),
                                  ("candlestick", (0.6, 0, 0)), ("sconce", (1.0, 1.1, 0))],
       cam=(0.0, 1.2, 3.2), look_at=(0.0, 0.9, 0), lens=35, res=(1600, 1000))
render(OUT / "study_close.png", [("armillary_stand", (0, 0, 0)), ("armillary_ring_0", (0, ARM_Y, 0)),
                                  ("armillary_ring_1", (0, ARM_Y, 0)), ("armillary_ring_2", (0, ARM_Y, 0)),
                                  ("candlestick", (0.35, 0, 0.1)), ("sconce", (-0.35, 1.25, 0))],
       cam=(0.1, 1.6, 0.95), look_at=(0.0, 1.15, 0), lens=30, res=(1200, 900))
print("done")
