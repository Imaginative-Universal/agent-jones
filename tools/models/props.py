"""
Scripted props for Agent Jones (Blender 5.1, background):

    "C:/Program Files/Blender Foundation/Blender 5.1/blender.exe" -b -P tools/models/props.py -- <out dir>

Writes robot_0..5.glb (toy tin robots, one colour per factory station), crate.glb, bench.glb (the factory's
workbench), noir_desk.glb (desk, banker's lamp, telephone, blotter) and a contact sheet props_sheet.png.

Axes: Blender is Z-up and the glTF exporter maps Blender (x, y, z) to glTF (x, z, -y), so a prop's front faces
Blender -Y (glTF +Z, toward the player in the app) and app coordinates (x, y, z) are built at Blender (x, -z, y).
Materials are PBR with bevels. Wood, painted tin and brushed metal carry small textures painted here with numpy
(wood grain, lithograph print with worn spots, brushing streaks), projected onto each part at a fixed real-world
scale (cube projection) and embedded in the GLB as JPEG. Metal parts are metallic: the rule against metallic in
3D-ASSET-WORKFLOW.md is for generated models, whose metal channel is noise; these are scripted.
"""
import math
import sys
from pathlib import Path

import tempfile

import bpy
import numpy as np
from mathutils import Vector

OUT = Path(sys.argv[sys.argv.index("--") + 1] if "--" in sys.argv else ".").resolve()
OUT.mkdir(parents=True, exist_ok=True)


def app(x, y, z):
    """App/glTF coordinates to Blender's."""
    return Vector((x, -z, y))


def clear():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    PROJECT.clear()


MATS = {}
# Texture projection size per material (metres covered by the whole texture); a material not listed has no texture.
PROJECT = {}
TEXDIR = Path(tempfile.gettempdir()) / "agentjones_props_tex"
TEXDIR.mkdir(exist_ok=True)


def noise(n, cells, rng):
    """Smooth value noise, n x n, from a cells x cells random grid, bilinear and wrapping. 0..1."""
    g = rng.random((cells, cells))
    x = np.arange(n) * cells / n
    i = np.floor(x).astype(int); f = x - i
    f = f * f * (3 - 2 * f)
    a = g[i % cells][:, i % cells]; b = g[i % cells][:, (i + 1) % cells]
    c = g[(i + 1) % cells][:, i % cells]; d = g[(i + 1) % cells][:, (i + 1) % cells]
    fx = f[None, :]; fy = f[:, None]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def to_srgb(c):
    c = np.clip(c, 0, 1)
    return np.where(c <= 0.0031308, c * 12.92, 1.055 * np.power(c, 1 / 2.4) - 0.055)


def wood_tex(rgb, seed, n=512):
    """Wood grain along u: growth rings bent by noise, fine fibres, a darker late-wood line. Linear rgb around [rgb]."""
    rng = np.random.default_rng(seed)
    v = np.linspace(0, 1, n, endpoint=False)[:, None]
    warp = noise(n, 3, rng) * 0.9 + noise(n, 16, rng) * 0.12
    rings = np.sin(2 * np.pi * (v * 24 + warp))
    late = np.clip((rings - 0.55) / 0.45, 0, 1) ** 2
    fibre = noise(n, 64, rng)
    fibre = np.repeat(fibre[:, :8].mean(axis=1, keepdims=True), n, axis=1) * 0.5 + fibre * 0.5  # streaks along u
    k = 1.0 - 0.22 * late + 0.22 * (fibre - 0.5) + 0.08 * (noise(n, 6, rng) - 0.5)
    return np.clip(np.array(rgb)[None, None, :] * k[..., None], 0, 1)


def tin_tex(rgb, seed, n=256):
    """Lithographed tin: the print colour with a fine halftone grain, two pinstripes, and worn spots of bare tin."""
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:n, 0:n] / n
    dots = 0.5 + 0.5 * np.sin(2 * np.pi * x * 48) * np.sin(2 * np.pi * y * 48)
    c = np.array(rgb)[None, None, :] * (0.93 + 0.07 * dots[..., None])
    stripe = ((np.abs(y - 0.2) < 0.012) | (np.abs(y - 0.8) < 0.012))[..., None]
    c = np.where(stripe, np.array([0.85, 0.78, 0.45]), c)
    wear = (noise(n, 14, rng) * 0.6 + noise(n, 60, rng) * 0.4) > 0.8
    return np.where(wear[..., None], np.array(TIN) * 0.9, c)


def brushed_tex(rgb, seed, n=256):
    """Brushed metal: fine streaks along u."""
    rng = np.random.default_rng(seed)
    streak = rng.random((n, 1)) * 0.6 + noise(n, 32, rng) * 0.4
    k = 0.92 + 0.16 * (streak - 0.5) + 0.04 * (noise(n, 4, rng) - 0.5)
    return np.clip(np.array(rgb)[None, None, :] * k[..., None], 0, 1)


def image(name, rgb_lin):
    """A texture from a linear-rgb array, stored as an sRGB image and saved for the exporter."""
    h, w, _ = rgb_lin.shape
    img = bpy.data.images.new(name, w, h, alpha=False)
    px = np.ones((h, w, 4), dtype=np.float32)
    px[..., :3] = to_srgb(rgb_lin)
    img.pixels.foreach_set(px.ravel())
    img.filepath_raw = str(TEXDIR / f"{name}.png")
    img.file_format = "PNG"
    img.save()
    return img


def mat(name, rgb, rough=0.45, emit=None, metal=0.0, tex=None, size=0.5):
    """A PBR material. [tex] paints its base colour (a function of rgb), projected [size] metres to the texture."""
    if name in MATS:
        return MATS[name]
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    p = next(n for n in m.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
    p.inputs["Base Color"].default_value = (*rgb, 1)
    p.inputs["Roughness"].default_value = rough
    p.inputs["Metallic"].default_value = metal
    if emit:
        p.inputs["Emission Color"].default_value = (*emit, 1)
        p.inputs["Emission Strength"].default_value = 1.0
    if tex:
        node = m.node_tree.nodes.new("ShaderNodeTexImage")
        node.image = image(f"{name}_{len(bpy.data.images)}", tex(rgb))
        m.node_tree.links.new(node.outputs["Color"], p.inputs["Base Color"])
        PROJECT[name] = size
    MATS[name] = m
    return m


def finish(o, m, bevel=0.0, seg=2, smooth=True):
    o.data.materials.append(m)
    if m.name in PROJECT:
        # Texture at a fixed scale in metres, whatever the part's size.
        bpy.ops.object.select_all(action="DESELECT")
        o.select_set(True)
        bpy.context.view_layer.objects.active = o
        bpy.ops.object.mode_set(mode="EDIT")
        bpy.ops.mesh.select_all(action="SELECT")
        bpy.ops.uv.cube_project(cube_size=PROJECT[m.name], scale_to_bounds=False, correct_aspect=False)
        bpy.ops.object.mode_set(mode="OBJECT")
    if bevel > 0:
        b = o.modifiers.new("bevel", "BEVEL")
        b.width = bevel
        b.segments = seg
        b.limit_method = "ANGLE"
    if smooth:
        for poly in o.data.polygons:
            poly.use_smooth = True
        mod = o.modifiers.new("wn", "WEIGHTED_NORMAL")
        mod.keep_sharp = True
    return o


def box(center, size, m, bevel=0.0, seg=2):
    bpy.ops.mesh.primitive_cube_add(size=1, location=center)
    o = bpy.context.object
    o.scale = size
    bpy.ops.object.transform_apply(scale=True)
    return finish(o, m, bevel, seg)


def cyl(center, r, depth, m, axis="Z", verts=24, bevel=0.0):
    bpy.ops.mesh.primitive_cylinder_add(radius=r, depth=depth, location=center, vertices=verts)
    o = bpy.context.object
    if axis == "X":
        o.rotation_euler = (0, math.pi / 2, 0)
    elif axis == "Y":
        o.rotation_euler = (math.pi / 2, 0, 0)
    bpy.ops.object.transform_apply(rotation=True)
    return finish(o, m, bevel)


def sphere(center, r, m, seg=24):
    bpy.ops.mesh.primitive_uv_sphere_add(radius=r, location=center, segments=seg, ring_count=seg // 2)
    return finish(bpy.context.object, m)


def rod(a, b, r, m, verts=12):
    a, b = Vector(a), Vector(b)
    d = b - a
    bpy.ops.mesh.primitive_cylinder_add(radius=r, depth=d.length, location=(a + b) / 2, vertices=verts)
    o = bpy.context.object
    o.rotation_euler = d.to_track_quat("Z", "Y").to_euler()
    bpy.ops.object.transform_apply(rotation=True)
    return finish(o, m)


def export(name):
    objs = [o for o in bpy.context.scene.objects if o.type == "MESH"]
    bpy.ops.object.select_all(action="DESELECT")
    for o in objs:
        o.select_set(True)
    bpy.context.view_layer.objects.active = objs[0]
    bpy.ops.object.convert(target="MESH")  # apply modifiers
    bpy.ops.object.join()
    fmt = bpy.ops.export_scene.gltf.get_rna_type().properties["export_image_format"].enum_items.keys()
    bpy.ops.export_scene.gltf(filepath=str(OUT / f"{name}.glb"), export_format="GLB", use_selection=True,
                              export_apply=True, export_yup=True, export_image_format="JPEG" if "JPEG" in fmt else "AUTO")
    tris = sum(len(p.vertices) - 2 for p in bpy.context.object.data.polygons)
    print(f"{name}: {tris} triangles, {len(bpy.context.object.data.vertices)} vertices")


# ---------------------------------------------------------------- the props

TOY = [(0.85, 0.25, 0.2), (0.2, 0.45, 0.85), (0.25, 0.7, 0.35), (0.95, 0.75, 0.2), (0.6, 0.35, 0.8), (0.95, 0.5, 0.2)]
TIN = (0.78, 0.78, 0.76)
DARK = (0.10, 0.10, 0.11)


def robot(i):
    """A wind-up tin robot, 0.17 m to the antenna's base; the app puts its status LED on top at 0.178 m."""
    clear()
    MATS.clear()
    body = mat("body", TOY[i], 0.32, metal=0.35, tex=lambda c: tin_tex(c, 10 + i), size=0.12)
    tin = mat("tin", TIN, 0.26, metal=0.9, tex=lambda c: brushed_tex(c, 20 + i), size=0.1)
    dark = mat("dark", DARK, 0.6)
    eye = mat("eye", (1.0, 0.92, 0.55), 0.2)
    # Legs and feet.
    for sx in (-1, 1):
        box(app(sx * 0.018, 0.012, 0), (0.022, 0.03, 0.024), dark, 0.004)
        box(app(sx * 0.018, 0.004, 0.006), (0.026, 0.038, 0.008), tin, 0.003)
    # Body: a rounded drum with a chest plate and a dial.
    box(app(0, 0.052, 0), (0.072, 0.056, 0.05), body, 0.01, 3)
    box(app(0, 0.054, 0.026), (0.046, 0.003, 0.032), tin, 0.003)
    cyl(app(0, 0.058, 0.029), 0.009, 0.004, dark, axis="Y")
    rod(app(0, 0.058, 0.031), app(0.006, 0.063, 0.031), 0.0012, eye)
    for k in range(3):
        box(app(-0.012 + k * 0.012, 0.043, 0.028), (0.006, 0.002, 0.004), dark, 0.001)
    # Arms: tin tubes with pincer hands.
    for sx in (-1, 1):
        rod(app(sx * 0.038, 0.07, 0), app(sx * 0.048, 0.04, 0.012), 0.007, tin)
        sphere(app(sx * 0.049, 0.037, 0.013), 0.009, dark, 16)
    # Neck and head.
    cyl(app(0, 0.083, 0), 0.012, 0.008, dark)
    box(app(0, 0.108, 0), (0.054, 0.046, 0.042), tin, 0.009, 3)
    for sx in (-1, 1):
        cyl(app(sx * 0.012, 0.112, 0.021), 0.007, 0.004, eye, axis="Y")
        cyl(app(sx * 0.03, 0.108, 0), 0.008, 0.006, body, axis="X")  # ears
    box(app(0, 0.097, 0.021), (0.022, 0.003, 0.004), dark, 0.001)  # mouth grille
    # Antenna (the LED sits on its tip).
    rod(app(0, 0.13, 0), app(0, 0.168, 0), 0.0025, dark)
    # Wind-up key on the back.
    rod(app(0, 0.055, -0.025), app(0, 0.055, -0.038), 0.002, tin)
    for sx in (-1, 1):
        box(app(sx * 0.008, 0.055, -0.04), (0.014, 0.003, 0.01), tin, 0.002)
    export(f"robot_{i}")


def crate():
    """A 6 cm wooden crate: dark frame edges and pale slats."""
    clear()
    MATS.clear()
    slat = mat("slat", (0.66, 0.5, 0.32), 0.7, tex=lambda c: wood_tex(c, 3, 256), size=0.12)
    frame = mat("frame", (0.42, 0.29, 0.17), 0.7, tex=lambda c: wood_tex(c, 4, 256), size=0.12)
    s = 0.06
    box((0, 0, 0), (s * 0.94, s * 0.94, s * 0.94), slat, 0.002)
    e = 0.008
    for a in (-1, 1):
        for b in (-1, 1):
            box((a * (s / 2 - e / 2), b * (s / 2 - e / 2), 0), (e, e, s), frame, 0.0015)
            box((a * (s / 2 - e / 2), 0, b * (s / 2 - e / 2)), (e, s, e), frame, 0.0015)
            box((0, a * (s / 2 - e / 2), b * (s / 2 - e / 2)), (s, e, e), frame, 0.0015)
    # Slat grooves on each face.
    g = mat("groove", (0.36, 0.25, 0.15), 0.8)
    for k in (-1, 1):
        for face in range(3):
            for sgn in (-1, 1):
                off = [0, 0, 0]
                off[face] = sgn * (s * 0.47 + 0.0005)
                size = [s * 0.8, s * 0.8, s * 0.8]
                size[face] = 0.001
                other = (face + 1) % 3
                off[other] = k * s * 0.15
                size[other] = 0.0015
                box(tuple(off), tuple(size), g)
    export("crate")


def bench():
    """The factory workbench: top surface at 0.6 m, x -0.64..0.64, app z -0.6..-1.18, four legs, an apron, a shelf."""
    clear()
    MATS.clear()
    top = mat("top", (0.70, 0.55, 0.38), 0.5, tex=lambda c: wood_tex(c, 5), size=0.8)
    leg = mat("leg", (0.40, 0.29, 0.19), 0.6, tex=lambda c: wood_tex(c, 6, 256), size=0.5)
    steel = mat("steel", (0.35, 0.36, 0.38), 0.32, metal=1.0, tex=lambda c: brushed_tex(c, 7), size=0.15)
    zc = -0.89
    box(app(0, 0.58, zc), (1.28, 0.58, 0.04), top, 0.006)
    for sx in (-1, 1):
        for sz in (-1, 1):
            box(app(sx * 0.6, 0.28, zc + sz * 0.25), (0.05, 0.05, 0.56), leg, 0.004)
    box(app(0, 0.53, -0.62), (1.18, 0.02, 0.06), leg, 0.003)  # front apron
    box(app(0, 0.53, -1.16), (1.18, 0.02, 0.06), leg, 0.003)
    box(app(0, 0.1, zc), (1.18, 0.5, 0.02), leg, 0.003)  # low shelf
    # A steel vice and a row of bolts along the front edge, for the workshop look.
    box(app(-0.55, 0.615, -0.64), (0.07, 0.04, 0.03), steel, 0.004)
    for k in range(9):
        cyl(app(-0.48 + k * 0.12, 0.555, -0.6 + 0.001), 0.006, 0.004, steel, axis="Y", verts=8)
    export("bench")


def noir_desk():
    """The noir desk, origin at its top surface: top x -0.62..0.62, app z -0.4..-0.86; a banker's lamp, a phone."""
    clear()
    MATS.clear()
    wood = mat("wood", (0.07, 0.07, 0.07), 0.3, tex=lambda c: wood_tex(c, 8), size=0.9)
    edge = mat("edge", (0.025, 0.025, 0.025), 0.4, tex=lambda c: wood_tex(c, 9, 256), size=0.6)
    brass = mat("brass", (0.4, 0.4, 0.38), 0.28, metal=1.0, tex=lambda c: brushed_tex(c, 11), size=0.1)
    glass = mat("glass", (0.12, 0.12, 0.12), 0.45)
    blot = mat("blotter", (0.04, 0.04, 0.04), 0.9)
    bake = mat("bakelite", (0.05, 0.05, 0.05), 0.25)
    zc = -0.63
    box(app(0, -0.02, zc), (1.24, 0.46, 0.04), wood, 0.008)
    # Pedestals of drawers down toward the floor, with handles.
    for sx in (-1, 1):
        box(app(sx * 0.46, -0.45, zc), (0.3, 0.42, 0.82), edge, 0.006)
        for k in range(3):
            y = -0.17 - k * 0.26
            box(app(sx * 0.46, y, -0.399), (0.26, 0.006, 0.2), wood, 0.004)
            box(app(sx * 0.46, y, -0.394), (0.08, 0.008, 0.012), brass, 0.003)
    box(app(0, -0.06, -0.41), (0.62, 0.02, 0.06), edge, 0.004)  # modesty rail
    # Blotter.
    box(app(0.02, 0.002, -0.6), (0.46, 0.3, 0.004), blot, 0.002)
    # Banker's lamp: base, stem, a long half-cylinder glass shade.
    lx, lz = -0.36, -0.74
    box(app(lx, 0.012, lz), (0.2, 0.11, 0.024), brass, 0.008)
    rod(app(lx, 0.02, lz), app(lx, 0.33, lz + 0.04), 0.008, brass)
    rod(app(lx - 0.08, 0.34, lz + 0.06), app(lx + 0.08, 0.34, lz + 0.06), 0.004, brass)
    bpy.ops.mesh.primitive_cylinder_add(radius=0.055, depth=0.24, vertices=32, location=app(lx, 0.36, lz + 0.06))
    shade = bpy.context.object
    shade.rotation_euler = (0, math.pi / 2, 0)
    bpy.ops.object.transform_apply(rotation=True)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="DESELECT")
    bpy.ops.object.mode_set(mode="OBJECT")
    for v in shade.data.vertices:
        v.select = v.co.z < -0.005  # the lower half goes: an open half-shade
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.delete(type="VERT")
    bpy.ops.object.mode_set(mode="OBJECT")
    sol = shade.modifiers.new("thick", "SOLIDIFY")
    sol.thickness = 0.004
    finish(shade, glass)
    # Telephone: a rotary desk set.
    px, pz = 0.44, -0.74
    box(app(px, 0.03, pz), (0.13, 0.15, 0.06), bake, 0.02, 3)
    cyl(app(px, 0.061, pz + 0.03), 0.035, 0.006, brass, verts=32)
    rod(app(px - 0.08, 0.085, pz), app(px + 0.08, 0.085, pz), 0.012, bake)
    for sx in (-1, 1):
        sphere(app(px + sx * 0.085, 0.085, pz), 0.022, bake)
        box(app(px + sx * 0.05, 0.07, pz), (0.012, 0.012, 0.03), bake, 0.004)
    export("noir_desk")


def kraft_tex(rgb, seed, n=256):
    """Kraft card (linear rgb in, as every texture here): fibre flecks, a faint corrugation ripple, soft blotches."""
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:n, 0:n] / n
    fleck = (rng.random((n, n)) > 0.985) * (rng.random((n, n)) - 0.5) * 0.5
    ripple = 0.025 * np.sin(2 * np.pi * y * 40)
    k = 1.0 + 0.1 * (noise(n, 8, rng) - 0.5) + 0.08 * (noise(n, 48, rng) - 0.5) + fleck + ripple
    return np.clip(np.array(rgb)[None, None, :] * k[..., None], 0, 1)


def rubber_tex(rgb, seed, n=256):
    """Belt rubber: a fine cross-hatch and scuffs."""
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:n, 0:n] / n
    hatch = 0.5 + 0.5 * np.sin(2 * np.pi * (x + y) * 64) * np.sin(2 * np.pi * (x - y) * 64)
    k = 0.9 + 0.12 * hatch + 0.2 * (noise(n, 12, rng) - 0.5)
    return np.clip(np.array(rgb)[None, None, :] * k[..., None], 0, 1)


def mail_desk():
    """
    Chapter 2's mailroom desk, origin at the desk top, built to scene/Desk.kt's numbers (keep them in step): top x
    -0.56..0.68, app z -0.36..-0.86; the belt's top at 0.025 between x -0.5 and 0.52 round z -0.72, 0.17 wide (the
    app lays moving slats on it); the inbox hopper at its right end; four card trays 0.22 x 0.17 centred at z -0.48,
    x -0.36, -0.12, 0.12, 0.36, front walls 0.034 high and back walls 0.05. The legs are the app's (sized to the floor).
    """
    clear()
    MATS.clear()
    top = mat("top", (0.26, 0.15, 0.075), 0.55, tex=lambda c: wood_tex(c, 12), size=0.9)
    apron = mat("apron", (0.1, 0.06, 0.03), 0.6, tex=lambda c: wood_tex(c, 13, 256), size=0.6)
    rubber = mat("rubber", (0.018, 0.018, 0.02), 0.8, tex=lambda c: rubber_tex(c, 14), size=0.2)
    steel = mat("steel", (0.55, 0.56, 0.58), 0.3, metal=1.0, tex=lambda c: brushed_tex(c, 15), size=0.2)
    card = mat("card", (0.3, 0.18, 0.085), 0.85, tex=lambda c: kraft_tex(c, 16), size=0.3)
    cardIn = mat("cardIn", (0.38, 0.25, 0.13), 0.85, tex=lambda c: kraft_tex(c, 17), size=0.3)
    dark = mat("dark", (0.04, 0.035, 0.03), 0.9)
    W, R, F, B = 0.56, 0.12, -0.36, -0.86
    # The top, 3 cm thick, its surface at 0, and an apron under the front and back edges.
    box(app(R / 2, -0.015, (F + B) / 2), (W * 2 + R, abs(B - F), 0.03), top, 0.004)
    for z in (F - 0.03, B + 0.03):
        box(app(R / 2, -0.07, z), (W * 2 + R - 0.08, 0.02, 0.08), apron, 0.003)
    # The belt: a steel bed with side rails and end rollers, the rubber's top at H.
    H, BZ, BW, BL, BR = 0.025, -0.72, 0.17, -0.5, 0.52
    bx = (BL + BR) / 2; blen = BR - BL
    box(app(bx, 0.008, BZ), (blen, BW + 0.03, 0.016), steel, 0.002)
    box(app(bx, H - 0.004, BZ), (blen - 0.01, BW, 0.008), rubber, 0.002)
    for s in (-1, 1):
        box(app(bx, 0.022, BZ + s * (BW / 2 + 0.01)), (blen, 0.012, 0.03), steel, 0.002)
    for x in (BL + 0.012, BR - 0.012):
        cyl(app(x, 0.014, BZ), 0.012, BW + 0.02, steel, axis="Y", verts=20)
    # The inbox hopper: a card box with an open slot facing the belt, a letter's edge showing in it.
    x0, x1, z0, z1, y1 = BR - 0.02, W + R - 0.02, BZ + 0.1, BZ - 0.1, 0.16
    hx = (x0 + x1) / 2; hw = x1 - x0
    t = 0.006
    box(app(hx, y1 / 2, z0 - t / 2), (hw, t, y1), card, 0.002)
    box(app(hx, y1 / 2, z1 + t / 2), (hw, t, y1), card, 0.002)
    box(app(x1 - t / 2, y1 / 2, BZ), (t, 0.2, y1), card, 0.002)
    box(app(hx, y1 - t / 2, BZ), (hw, 0.2, t), card, 0.002)
    box(app(x0 + t / 2, (y1 + 0.06) / 2, BZ), (t, 0.2, y1 - 0.06), card, 0.002)  # above the slot
    for s in (-1, 1):
        box(app(x0 + t / 2, 0.03, BZ + s * 0.0875), (t, 0.025, 0.06), card, 0.002)  # beside the slot
    box(app(x0 + 0.04, 0.03, BZ), (0.08, 0.15, 0.06), dark)  # the dark inside, seen through the slot
    box(app(x0 + 0.02, 0.034, BZ), (0.05, 0.14, 0.003), mat("paper", (0.8, 0.75, 0.62), 0.8), 0.001)
    # The trays: card floor and walls, a taller back.
    TZ, TW, TD, TH, TB, TT = -0.48, 0.22, 0.17, 0.034, 0.05, 0.008
    for x in (-0.36, -0.12, 0.12, 0.36):
        box(app(x, 0.0015, TZ), (TW, TD, 0.003), cardIn, 0.001)
        box(app(x, TH / 2, TZ + TD / 2 - TT / 2), (TW, TT, TH), card, 0.002)
        box(app(x, TB / 2, TZ - TD / 2 + TT / 2), (TW, TT, TB), card, 0.002)
        for s in (-1, 1):
            # Side walls slope from the front's height to the back's.
            bpy.ops.mesh.primitive_cube_add(size=1, location=app(x + s * (TW / 2 - TT / 2), 0, TZ))
            o = bpy.context.object
            o.scale = (TT, TD, 1)
            bpy.ops.object.transform_apply(scale=True)
            for v in o.data.vertices:
                front = v.co.y < 0  # Blender -y is app +z, the front
                v.co.z = (0.0 if v.co.z < 0 else (TH if front else TB))
            finish(o, card, 0.002)
    export("mail_desk")


def sheet():
    """Renders every exported prop side by side for a look before shipping."""
    clear()
    for i, name in enumerate(["robot_0", "robot_3", "crate", "bench", "noir_desk", "mail_desk"]):
        bpy.ops.import_scene.gltf(filepath=str(OUT / f"{name}.glb"))
        o = bpy.context.selected_objects[0]
        size = max(o.dimensions)
        o.scale = (1 / size,) * 3
        o.location = (i * 1.3, 0, 0)
        o.rotation_euler = (0, 0, math.radians(25))
    bpy.ops.object.camera_add(location=(3.25, -7.5, 2.9), rotation=(math.radians(70), 0, 0))
    bpy.context.scene.camera = bpy.context.object
    bpy.context.object.data.lens = 40
    bpy.ops.object.light_add(type="SUN", location=(0, 0, 5), rotation=(math.radians(40), 0, math.radians(30)))
    bpy.context.object.data.energy = 3
    world = bpy.data.worlds.new("w")
    world.use_nodes = True
    world.node_tree.nodes["Background"].inputs["Color"].default_value = (0.35, 0.35, 0.38, 1)
    bpy.context.scene.world = world
    sc = bpy.context.scene
    engines = [e.identifier for e in bpy.types.RenderSettings.bl_rna.properties["engine"].enum_items]
    sc.render.engine = next((e for e in ("BLENDER_EEVEE_NEXT", "BLENDER_EEVEE") if e in engines), engines[0])
    sc.render.resolution_x, sc.render.resolution_y = 1900, 600
    sc.render.filepath = str(OUT / "props_sheet.png")
    bpy.ops.render.render(write_still=True)


for i in range(len(TOY)):
    robot(i)
crate()
bench()
noir_desk()
mail_desk()
sheet()
print("done")
