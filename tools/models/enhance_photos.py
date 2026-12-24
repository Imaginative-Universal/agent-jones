"""
The pictures the chapter 2 viewer (scene/Enhance.kt) shows after its first ENHANCE: Kevin's wallet, his Tom Jones and
his keys, seen straight from above, built to the same measurements as their point clouds (scene/Outside.kt, the
`walletPts`, `bookPts` and `keyParts` blocks), so the picture lands on the points.

Run:  blender -b -P tools/models/enhance_photos.py
Out:  app/src/main/assets/enhance/{wallet,book,keys}.png, RGBA, transparent round the thing.

Frames: the app's points are x right, y up, z toward the player; the picture is from above with -z (app) at the top.
Blender is z up, so app (x, y, z) is Blender (x, -z, y). Each picture is a square [SIDE] metres across, centred on the
thing's origin, which is how Enhance.kt lays the quad.
"""
import math
import os

import bpy
import bmesh
from mathutils import Vector

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "enhance")
SIDE = {"wallet": 0.14, "book": 0.24, "keys": 0.16}
RES = 768


def A(x, y, z):
    """App coordinates to Blender's."""
    return Vector((x, -z, y))


def clear():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def mat(name, rgb, rough=0.5, metal=0.0, bump=0.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    p = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
    p.inputs["Base Color"].default_value = (*rgb, 1)
    p.inputs["Roughness"].default_value = rough
    p.inputs["Metallic"].default_value = metal
    if bump > 0:
        tex = nt.nodes.new("ShaderNodeTexNoise")
        tex.inputs["Scale"].default_value = 900.0
        tex.inputs["Detail"].default_value = 6.0
        b = nt.nodes.new("ShaderNodeBump")
        b.inputs["Strength"].default_value = bump
        b.inputs["Distance"].default_value = 0.0008
        nt.links.new(tex.outputs["Fac"], b.inputs["Height"])
        nt.links.new(b.outputs["Normal"], p.inputs["Normal"])
    return m


def box(name, centre, size, m, bevel=0.0):
    """A box at app [centre] of app [size] (x, y, z)."""
    bpy.ops.mesh.primitive_cube_add(size=1, location=A(*centre))
    o = bpy.context.active_object
    o.name = name
    o.scale = (size[0], size[2], size[1])
    bpy.ops.object.transform_apply(scale=True)
    if bevel > 0:
        md = o.modifiers.new("bevel", "BEVEL")
        md.width = bevel
        md.segments = 3
    o.data.materials.append(m)
    bpy.ops.object.shade_smooth()
    return o


def prism(name, pts, y0, y1, m, holes=()):
    """A flat slab: the app (x, z) outline [pts], from height y0 to y1; [holes] are (x, z, r) round holes."""
    bm = bmesh.new()
    vs = [bm.verts.new(A(x, y0, z)) for x, z in pts]
    f = bm.faces.new(vs)
    bmesh.ops.recalc_face_normals(bm, faces=[f])
    ext = bmesh.ops.extrude_face_region(bm, geom=[f])
    top = [v for v in ext["geom"] if isinstance(v, bmesh.types.BMVert)]
    bmesh.ops.translate(bm, verts=top, vec=Vector((0, 0, y1 - y0)))
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    o = bpy.data.objects.new(name, me)
    bpy.context.collection.objects.link(o)
    o.data.materials.append(m)
    for i, (hx, hz, r) in enumerate(holes):
        bpy.ops.mesh.primitive_cylinder_add(radius=r, depth=0.05, location=A(hx, (y0 + y1) / 2, hz))
        c = bpy.context.active_object
        md = o.modifiers.new(f"hole{i}", "BOOLEAN")
        md.object = c
        md.operation = "DIFFERENCE"
        bpy.context.view_layer.objects.active = o
        bpy.ops.object.modifier_apply(modifier=md.name)
        bpy.data.objects.remove(c)
    md = o.modifiers.new("bevel", "BEVEL")
    md.width = 0.0004
    md.segments = 2
    return o


def disc(name, x, z, r, y0, y1, m, hole=0.0):
    n = 40
    pts = [(x + r * math.cos(2 * math.pi * i / n), z + r * math.sin(2 * math.pi * i / n)) for i in range(n)]
    return prism(name, pts, y0, y1, m, holes=[(x, z, hole)] if hole > 0 else [])


def text(name, s, x, y, z, width, m):
    """Gold foil lettering on the cover, centred at app (x, z), [width] across."""
    bpy.ops.object.text_add(location=A(x, y, z))
    o = bpy.context.active_object
    o.name = name
    o.data.body = s
    o.data.align_x = "CENTER"
    o.data.align_y = "CENTER"
    o.data.extrude = 0.0002
    bpy.context.view_layer.update()
    w = o.dimensions.x or 1
    o.scale = (width / w,) * 3
    o.data.materials.append(m)
    return o


def stage(side):
    scn = bpy.context.scene
    scn.render.engine = "CYCLES"
    scn.cycles.samples = 96
    scn.cycles.use_denoising = True
    scn.render.resolution_x = scn.render.resolution_y = RES
    scn.render.film_transparent = True
    scn.render.image_settings.file_format = "PNG"
    scn.render.image_settings.color_mode = "RGBA"
    scn.view_settings.view_transform = "Standard"
    w = bpy.data.worlds.new("w")
    w.use_nodes = True
    bg = next(n for n in w.node_tree.nodes if n.type == "BACKGROUND")
    bg.inputs["Color"].default_value = (0.35, 0.37, 0.4, 1)
    bg.inputs["Strength"].default_value = 0.25
    scn.world = w
    cam = bpy.data.cameras.new("cam")
    cam.type = "ORTHO"
    cam.ortho_scale = side
    co = bpy.data.objects.new("cam", cam)
    co.location = (0, 0, 0.6)
    bpy.context.collection.objects.link(co)
    scn.camera = co
    # A desk lamp up and to the left: a soft key, and a weaker fill opposite.
    for loc, e, s in [((-0.25, 0.3, 0.45), 1.6, 0.25), ((0.3, -0.2, 0.5), 0.45, 0.4)]:
        ld = bpy.data.lights.new("l", "AREA")
        ld.energy = e
        ld.size = s
        lo = bpy.data.objects.new("l", ld)
        lo.location = loc
        lo.rotation_euler = (Vector((0, 0, 0)) - Vector(loc)).to_track_quat("-Z", "Y").to_euler()
        bpy.context.collection.objects.link(lo)


def shoot(name):
    bpy.context.scene.render.filepath = os.path.join(OUT, name + ".png")
    bpy.ops.render.render(write_still=True)
    print("enhance_photos:", name, "written")


def wallet():
    clear()
    leather = mat("leather", (0.3, 0.12, 0.045), rough=0.6, bump=0.6)
    box("wallet", (0, 0.008, 0), (0.11, 0.016, 0.09), leather, bevel=0.004)
    card = mat("card", (0.55, 0.66, 0.85), rough=0.3)
    box("card", (0.01, 0.011, -0.048), (0.08, 0.003, 0.014), card, bevel=0.0008)
    stripe = mat("stripe", (0.85, 0.72, 0.3), rough=0.25, metal=0.8)
    box("chip", (-0.015, 0.0126, -0.05), (0.012, 0.0005, 0.006), stripe)
    thread = mat("thread", (0.85, 0.68, 0.42), rough=0.7)
    # The stitches: dashes round the edge, where the points' bright row is.
    for sg in (-1, 1):
        for i in range(15):
            x = -0.047 + 0.094 * (i + 0.25) / 15
            box(f"st{sg}{i}", (x + 0.0016, 0.0165, sg * 0.037), (0.0032, 0.0006, 0.0008), thread)
        for i in range(12):
            z = -0.037 + 0.074 * (i + 0.25) / 12
            box(f"sv{sg}{i}", (sg * 0.047, 0.0165, z + 0.0016), (0.0008, 0.0006, 0.0032), thread)
    # The fold down the left edge.
    box("fold", (-0.054, 0.008, 0), (0.002, 0.0165, 0.09), mat("fold", (0.22, 0.09, 0.03), rough=0.6))
    stage(SIDE["wallet"])
    shoot("wallet")


def book():
    clear()
    cover = mat("cover", (0.05, 0.17, 0.25), rough=0.65, bump=0.3)
    box("cover", (0, 0.046, 0), (0.13, 0.002, 0.2), cover, bevel=0.0008)
    box("pages", (0.004, 0.0225, 0), (0.12, 0.04, 0.19), mat("pages", (0.86, 0.8, 0.64), rough=0.9))
    box("spine", (-0.0645, 0.0225, 0), (0.003, 0.046, 0.2), mat("spine", (0.05, 0.17, 0.25), rough=0.6), bevel=0.001)
    gold = mat("gold", (0.95, 0.7, 0.3), rough=0.3, metal=1.0)
    # The title where the points' gold bars are: two lines high on the cover, the author low.
    text("t1", "TOM JONES", 0.0, 0.0472, -0.055, 0.08, gold)
    text("t2", "A FOUNDLING", 0.0, 0.0472, -0.035, 0.056, gold)
    text("t3", "FIELDING", 0.0, 0.0472, 0.06, 0.04, gold)
    # Wear: a crease down the cover by the spine.
    box("crease", (-0.054, 0.0472, 0), (0.0012, 0.0003, 0.2), mat("crease", (0.04, 0.14, 0.2), rough=0.7))
    stage(SIDE["book"])
    shoot("book")


def keys():
    clear()
    steel = mat("steel", (0.75, 0.77, 0.8), rough=0.25, metal=1.0)
    brass = mat("brass", (0.85, 0.62, 0.28), rough=0.3, metal=1.0)
    ring_r = 0.014
    bpy.ops.mesh.primitive_torus_add(major_radius=ring_r, minor_radius=0.0009, location=A(0, 0.003, 0))
    bpy.context.active_object.data.materials.append(steel)
    bow_at, bow_r, blade_at = 0.023, 0.0095, 0.034
    teeth = [0.0022, 0.0008, 0.003, 0.0014, 0.0026, 0.001]
    for ang, ln, m in [(0.42, 0.031, steel), (-0.34, 0.026, brass)]:
        dx, dz = math.cos(ang), math.sin(ang)
        px, pz = -dz, dx

        def at(u, v):
            return (dx * u + px * v, dz * u + pz * v)

        disc("bow", *at(bow_at, 0), bow_r, 0.0009, 0.0031, m, hole=bow_r * 0.42)
        # The blade: the same outline the viewer prints (Outside.kt, the keyLines edge).
        e = [at(blade_at - 0.004, 0.00375), at(blade_at + ln - 0.003, 0.00375), at(blade_at + ln, 0.001), at(blade_at + ln - 0.002, -0.0015)]
        for i in range(9, 1, -1):
            u = blade_at + ln * i / 10
            v = -0.00375 + teeth[(i - 2) % len(teeth)]
            e += [at(u, v), at(u - ln / 20, v)]
        e += [at(blade_at + ln * 0.2, -0.00375), at(blade_at - 0.004, -0.00375)]
        prism("blade", e, 0.0009, 0.0031, m)
        # A groove down the blade.
        g = [at(blade_at + 0.002, 0.0006), at(blade_at + ln - 0.005, 0.0006), at(blade_at + ln - 0.005, 0.0013), at(blade_at + 0.002, 0.0013)]
        prism("groove", g, 0.0031, 0.0033, mat("g", (0.3, 0.3, 0.32), rough=0.4, metal=1.0))
    # The fob: a dark rounded slab, two buttons, a short link.
    plastic = mat("fob", (0.04, 0.045, 0.06), rough=0.35)
    bpy.ops.mesh.primitive_uv_sphere_add(radius=1, location=A(-0.046, 0.006, 0.004), segments=48, ring_count=24)
    f = bpy.context.active_object
    f.scale = (0.027, 0.016, 0.006)
    f.data.materials.append(plastic)
    bpy.ops.object.shade_smooth()
    for x, rgb in [(-0.055, (0.8, 0.08, 0.06)), (-0.039, (0.75, 0.78, 0.82))]:
        bpy.ops.mesh.primitive_uv_sphere_add(radius=1, location=A(x, 0.0115, 0.004))
        b = bpy.context.active_object
        b.scale = (0.0052, 0.0052, 0.0013)
        b.data.materials.append(mat("btn", rgb, rough=0.4))
        bpy.ops.object.shade_smooth()
    bpy.ops.mesh.primitive_cylinder_add(radius=0.0013, depth=0.008, location=A(-0.0165, 0.0035, 0.0015), rotation=(0, math.pi / 2, 0))
    bpy.context.active_object.data.materials.append(steel)
    stage(SIDE["keys"])
    shoot("keys")


os.makedirs(OUT, exist_ok=True)
wallet()
book()
keys()
