"""Kevin at his desk, for "Outside" (end of chapter 2): a point-cloud flipbook and his webcam's video.

Two steps (Blender 5.1, run WITHOUT --factory-startup: MPFB is a user extension):

  1. The human (asset-tools, route 2 of D:/Source/Repos/3D-ASSET-WORKFLOW.md):
     blender -b -P D:/Source/Repos/asset-tools/mpfb_human.py -- <dir>/kevin_human.glb --age 0.62 --gender 1.0
         --weight 0.6 --muscle 0.45 --height 0.55 --skin middleage_caucasian_male
         --clothes male_casualsuit02,shoes01 --hair short02 --blend <dir>/kevin_human.blend
  2. This script:
     blender -b <dir>/kevin_human.blend -P tools/models/kevin_cloud.py -- <work dir> [--frames 120] [--points 7000] [--no-render]

It seats him, poses him at a keyboard by aiming bones (no IK), and plays a 4 s loop (fingers tapping, wrists, a slow
dip of the head toward the screen, breathing) set frame by frame in code: no keyframes (the Blender 5.1 action trap
in the workflow notes does not arise). Every third frame the same surface samples (fixed triangles and barycentrics,
chosen once, denser on the head) are read off the evaluated meshes. The desk, chair, keyboard, mug, the basil
seedlings and the monitor are scripted boxes and cylinders, sampled once.

Writes:
  app/src/main/assets/cloud/kevin.bin   the flipbook (format in write_bin) in Kevin's own frame: x his right,
                                         y up from the floor, z forward toward his screen; metres.
  app/src/main/res/raw/kevin_cam.mp4     the webcam's view, 1280x720, 30 fps, 4 s, graded like a cheap webcam.
  <work dir>/frames/, <work dir>/sheet.png  the renders and a contact sheet (look at it before using either).
"""
import bpy, bmesh, sys, os, math, random, struct, argparse, subprocess
from mathutils import Vector, Matrix, Quaternion

ap = argparse.ArgumentParser()
ap.add_argument('work'); ap.add_argument('--frames', type=int, default=120); ap.add_argument('--points', type=int, default=7000)
ap.add_argument('--no-render', action='store_true')
ap.add_argument('--check', action='store_true', help='with --no-render: still render side.png and hands.png to look at the pose')
A = ap.parse_args(sys.argv[sys.argv.index('--') + 1:])
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
WORK = os.path.abspath(A.work); os.makedirs(os.path.join(WORK, 'frames'), exist_ok=True)
FPS = 30; LOOP = A.frames / FPS; EVERY = 3
# Kevin's frame, the app's: his right is Blender -X (he faces -Y), up is Z, forward is -Y.
def app(v): return (-v.x, v.z, -v.y)
# The webcam (on the monitor), in Blender: 1.2 m in front of the seat, 1.24 m up, looking back at him.
CAM = Vector((0.0, -1.2, 1.28)); HFOV = 62.0; ASPECT = 16 / 9; TILT = 9.0

scene = bpy.context.scene
rig = next(o for o in bpy.data.objects if o.type == 'ARMATURE')
P = lambda n: rig.pose.bones['mixamorig:' + n]

# ------------------------------------------------------------------ seated pose
rig.location = Vector((0.0, 0.03, -0.44))
bpy.context.view_layer.update()

def aim(name, d):
    """Turns bone [name] so it points along [d] (Blender world axes), keeping its roll as far as a shortest turn does."""
    pb = P(name)
    bpy.context.view_layer.update()
    m = pb.matrix.copy()
    cur = (m.to_3x3() @ Vector((0, 1, 0))).normalized()
    want = (rig.matrix_world.inverted().to_3x3() @ Vector(d)).normalized()
    q = cur.rotation_difference(want)
    r = q.to_matrix() @ m.to_3x3()
    pb.matrix = Matrix.Translation(m.translation) @ r.to_4x4()
    bpy.context.view_layer.update()

def flatten(name, side, s):
    """Rolls bone [name] about its own length until the knuckles (index to little finger) run level and outward:
    the palm faces down, as on a keyboard. aim() alone leaves whatever roll the shortest turn gave (the palms stood
    on edge, thumbs up)."""
    pb = P(name)
    bpy.context.view_layer.update()
    inv = rig.matrix_world.inverted().to_3x3()
    m = pb.matrix.copy()
    axis = (m.to_3x3() @ Vector((0, 1, 0))).normalized()
    across = P(side + 'HandPinky1').head - P(side + 'HandIndex1').head
    want = inv @ Vector((s, 0, 0))
    a = (across - axis * across.dot(axis)); b = (want - axis * want.dot(axis))
    if a.length < 1e-5 or b.length < 1e-5: return
    ang = a.normalized().angle(b.normalized())
    if a.normalized().cross(b.normalized()).dot(axis) < 0: ang = -ang
    r = Quaternion(axis, ang).to_matrix() @ m.to_3x3()
    pb.matrix = Matrix.Translation(m.translation) @ r.to_4x4()
    bpy.context.view_layer.update()

for pb in rig.pose.bones: pb.rotation_mode = 'QUATERNION'; pb.rotation_quaternion = Quaternion()
for side, s in (('Left', 1), ('Right', -1)):
    aim(side + 'UpLeg', (0.03 * s, -1, -0.04))
    aim(side + 'Leg', (0.02 * s, -0.12, -1))
    aim(side + 'Foot', (0.0, -0.85, -0.5))
for n in ('Spine', 'Spine1', 'Spine2'): aim(n, (0, -0.1, 1))
aim('Neck', (0, -0.12, 1)); aim('Head', (0, -0.1, 1))
for side, s in (('Left', 1), ('Right', -1)):
    aim(side + 'Arm', (0.22 * s, -0.6, -1))
    aim(side + 'ForeArm', (-0.28 * s, -1, 0.12))
    aim(side + 'Hand', (-0.08 * s, -1, -0.12))
    # Palms down: most of the turn in the forearm (as a real one pronates), the rest at the wrist.
    flatten(side + 'ForeArm', side, s)
    aim(side + 'Hand', (-0.08 * s, -1, -0.12))
    flatten(side + 'Hand', side, s)
    for f in ('Index', 'Middle', 'Ring', 'Pinky'):
        aim(side + 'Hand' + f + '1', (-0.04 * s, -1, -0.35))
        aim(side + 'Hand' + f + '2', (-0.02 * s, -0.6, -1))
bpy.context.view_layer.update()
for side in ('Left', 'Right'):
    _ax = (P(side + 'Hand').matrix.to_3x3() @ Vector((0, 1, 0))).normalized()
    _ac = (P(side + 'HandPinky1').head - P(side + 'HandIndex1').head).normalized()
    _w = rig.matrix_world
    print('KEVIN %s hand: knuckles (%.2f, %.2f, %.2f), palm normal z %.2f, wrist y %.3f height %.3f, fingertip height %.3f' % (
        side, *(_w.to_3x3() @ _ac), (_w.to_3x3() @ _ax.cross(_ac)).z, (_w @ P(side + 'Hand').head).y, (_w @ P(side + 'Hand').head).z, (_w @ P(side + 'HandMiddle2').tail).z), flush=True)
BASE = {pb.name: pb.rotation_quaternion.copy() for pb in rig.pose.bones}

def turn(name, axis, deg):
    pb = P(name)
    pb.rotation_quaternion = BASE[pb.name] @ Quaternion(Vector(axis), math.radians(deg))

def pose_at(t):
    """The loop at [t] seconds: every motion repeats a whole number of times in LOOP, so the end meets the start."""
    w = lambda k: 2 * math.pi * k * t / LOOP
    for pb in rig.pose.bones: pb.rotation_quaternion = BASE[pb.name].copy()
    for side, ph in (('Left', 0.0), ('Right', 1.7)):
        for f, k, extra in (('Index', 9, 0.0), ('Middle', 11, 0.9), ('Ring', 7, 2.1)):
            turn(side + 'Hand' + f + '1', (1, 0, 0), 14 * max(0.0, math.sin(w(k) + ph + extra)))
        turn(side + 'Hand', (1, 0, 0), 4 * math.sin(w(3) + ph))
        turn(side + 'Hand', (0, 0, 1), 3 * math.sin(w(5) + ph))
        turn(side + 'ForeArm', (1, 0, 0), 2 * math.sin(w(2) + ph))
    # Once a loop he leans in to read something, then back.
    dip = max(0.0, math.sin(w(1))) ** 2
    turn('Head', (1, 0, 0), 9 * dip + 1.5 * math.sin(w(2)))
    turn('Neck', (1, 0, 0), 4 * dip)
    turn('Spine2', (1, 0, 0), 1.2 * math.sin(w(1) + 0.6) + 2 * dip)
    bpy.context.view_layer.update()

# ------------------------------------------------------------------ the set
def mat(name, rgb, emit=0.0):
    m = bpy.data.materials.new(name); m.use_nodes = True
    b = next(n for n in m.node_tree.nodes if n.type == 'BSDF_PRINCIPLED')
    b.inputs['Base Color'].default_value = (*rgb, 1)
    b.inputs['Roughness'].default_value = 0.6
    if emit:
        b.inputs['Emission Color'].default_value = (*rgb, 1); b.inputs['Emission Strength'].default_value = emit
    return m

SET = []
def box(name, c, size, m, flag=0):
    bpy.ops.mesh.primitive_cube_add(size=1, location=c)
    o = bpy.context.object; o.name = name; o.scale = size; o.data.materials.append(m)
    bpy.ops.object.transform_apply(scale=True)
    SET.append((o, flag)); return o
def cyl(name, c, r, h, m, flag=0, verts=16):
    bpy.ops.mesh.primitive_cylinder_add(radius=r, depth=h, location=c, vertices=verts)
    o = bpy.context.object; o.name = name; o.data.materials.append(m); SET.append((o, flag)); return o

wood = mat('wood', (0.33, 0.2, 0.11)); dark = mat('chair', (0.05, 0.05, 0.06)); grey = mat('grey', (0.12, 0.12, 0.13))
white = mat('mug', (0.8, 0.78, 0.72)); green = mat('basil', (0.12, 0.42, 0.1)); pot = mat('pot', (0.35, 0.22, 0.15))
screen = mat('screen', (0.55, 0.7, 1.0), emit=2.5)
# Chair (seat top 0.465), desk (front edge 0.45 m ahead, top 0.755), keyboard, mug, seedlings, monitor.
box('seat', (0, 0.02, 0.44), (0.46, 0.44, 0.05), dark); box('back', (0, 0.28, 0.78), (0.44, 0.04, 0.5), dark)
cyl('post', (0, 0.02, 0.23), 0.03, 0.4, grey, verts=8)
for k in range(5):
    a = k * 2 * math.pi / 5; box('foot%d' % k, (0.22 * math.cos(a), 0.02 + 0.22 * math.sin(a), 0.04), (0.05, 0.05, 0.04), grey)
box('desk', (0, -0.85, 0.74), (1.3, 0.8, 0.03), wood)
for sx in (-0.6, 0.6):
    for sy in (-0.5, -1.21): box('leg', (sx, sy, 0.37), (0.04, 0.04, 0.72), wood)
box('keyboard', (0, -0.55, 0.765), (0.44, 0.15, 0.02), grey)
cyl('mug', (-0.42, -0.62, 0.805), 0.04, 0.1, white)
box('tray', (0.45, -0.8, 0.78), (0.3, 0.2, 0.05), pot)
for k in range(6):
    bpy.ops.mesh.primitive_uv_sphere_add(radius=0.04, location=(0.35 + 0.1 * (k % 3), -0.74 - 0.1 * (k // 3), 0.84), segments=8, ring_count=6)
    o = bpy.context.object; o.data.materials.append(green); SET.append((o, 0))
box('monitor', (0, -1.2, 1.02), (0.6, 0.03, 0.36), grey, flag=1)
box('panel', (0, -1.185, 1.02), (0.56, 0.005, 0.32), screen, flag=1)
box('stand', (0, -1.22, 0.8), (0.06, 0.06, 0.1), grey, flag=1)

# Only in the picture: his spare room behind him, a wall and a door (Jones: "A wall behind him. A door."), a shelf.
plaster = mat('plaster', (0.42, 0.4, 0.37)); doorm = mat('door', (0.25, 0.17, 0.1))
BACK = []
for o in (box('wall', (0, 1.6, 1.3), (5, 0.05, 2.6), plaster), box('door', (-1.0, 1.57, 1.0), (0.82, 0.04, 2.0), doorm),
          box('frame', (-1.0, 1.575, 1.0), (0.92, 0.03, 2.08), mat('frame', (0.6, 0.58, 0.54))),
          box('shelf', (0.9, 1.45, 1.5), (0.9, 0.25, 0.03), wood), box('floor', (0, 0, -0.01), (5, 5, 0.02), mat('floorm', (0.2, 0.15, 0.1))),
          box('sidewall', (2.2, 0, 1.3), (0.05, 5, 2.6), plaster)):
    SET.pop(); BACK.append(o)
for k in range(5): box('book%d' % k, (0.6 + 0.1 * k, 1.45, 1.62), (0.04, 0.18, 0.2 + 0.03 * (k % 2)), mat('book%d' % k, [(0.5, 0.1, 0.1), (0.1, 0.2, 0.45), (0.5, 0.45, 0.2)][k % 3])); SET.pop()

# ------------------------------------------------------------------ no maker's mark on his shirt
def scrub_logo():
    """The MakeHuman T-shirt carries the MakeHuman mark (orange figure, grey lettering to its left). Real names stay out of
    the game, so the mark's patch of the texture is filled with the shirt's own colour round it."""
    import numpy as np
    for o in bpy.data.objects:
        if o.type != 'MESH' or 'casualsuit' not in o.name: continue
        for slot in o.material_slots:
            img = image_of(slot.material)
            if img is None: continue
            w, h = img.size
            px = np.array(img.pixels[:], dtype=np.float32).reshape(h, w, 4)
            r, g, bl = px[..., 0], px[..., 1], px[..., 2]
            orange = (r > 0.45) & (r - bl > 0.28) & (r > g * 1.15)
            ys, xs = np.nonzero(orange)
            if len(xs) < 20: print('KEVIN no mark found on', img.name); continue
            x0, x1, y0, y1 = xs.min(), xs.max(), ys.min(), ys.max()
            bw, bh = x1 - x0 + 1, y1 - y0 + 1
            # The lettering runs to the left of the figure (in the texture, either way: take both sides).
            X0 = max(0, int(x0 - 2.6 * bw)); X1 = min(w, int(x1 + 2.6 * bw)); Y0 = max(0, int(y0 - 0.35 * bh)); Y1 = min(h, int(y1 + 0.35 * bh))
            m = 12
            ring = np.concatenate([px[max(0, Y0 - m):Y0, X0:X1].reshape(-1, 4), px[Y1:min(h, Y1 + m), X0:X1].reshape(-1, 4)])
            fill = np.median(ring, axis=0) if len(ring) else np.array([0.7, 0.7, 0.7, 1.0])
            px[Y0:Y1, X0:X1] = fill
            img.pixels[:] = px.reshape(-1)
            img.update()
            print('KEVIN mark painted out of', img.name, 'box', (X0, Y0, X1, Y1), flush=True)

# ------------------------------------------------------------------ samples on the figure
FIG = [o for o in bpy.data.objects if o.type == 'MESH' and o.parent == rig and not any(k in o.name for k in ('teeth', 'tongue'))]

def image_of(material):
    if not material or not material.use_nodes: return None
    for n in material.node_tree.nodes:
        if n.type == 'TEX_IMAGE' and n.image and 'normal' not in n.image.name.lower() and 'bump' not in n.image.name.lower(): return n.image
    return None
PIX = {}
def shade_at(material, uv):
    """Luminance of the material's colour texture at [uv], 0..1 (0.6 when there is none)."""
    img = image_of(material)
    if img is None: return 0.6
    if img.name not in PIX:
        w, h = img.size; PIX[img.name] = (w, h, list(img.pixels[:]))
    w, h, px = PIX[img.name]
    if w == 0: return 0.6
    x = int((uv[0] % 1) * (w - 1)); y = int((uv[1] % 1) * (h - 1)); i = (y * w + x) * 4
    return 0.2126 * px[i] + 0.7152 * px[i + 1] + 0.0722 * px[i + 2]

scrub_logo()
pose_at(0.0)
deps = bpy.context.evaluated_depsgraph_get()
rnd = random.Random(7)
cands = []   # (object, triangle index, weight)
for o in FIG:
    me = o.evaluated_get(deps).to_mesh(); me.calc_loop_triangles()
    mw = o.matrix_world
    for t in me.loop_triangles:
        a, b, c = (mw @ me.vertices[v].co for v in t.vertices)
        area = ((b - a).cross(c - a)).length / 2
        # The face and hair carry who he is: three times as dense above the shoulders.
        k = 3.0 if (a.z + b.z + c.z) / 3 > 1.02 else 1.0
        cands.append((o, t.index, area * k))
    o.evaluated_get(deps).to_mesh_clear()
total = sum(w for _, _, w in cands)
acc = []; s = 0.0
for c in cands: s += c[2]; acc.append(s)
import bisect
SAMPLES = []  # (object, triangle, u, v)
for _ in range(A.points):
    i = bisect.bisect_left(acc, rnd.random() * total)
    u, v = rnd.random(), rnd.random()
    if u + v > 1: u, v = 1 - u, 1 - v
    SAMPLES.append((cands[i][0], cands[i][1], u, v))

def read_points():
    deps = bpy.context.evaluated_depsgraph_get()
    meshes = {}
    for o in FIG:
        me = o.evaluated_get(deps).to_mesh(); me.calc_loop_triangles(); meshes[o.name] = (me, o.matrix_world.copy())
    out = []; shades = []
    for o, ti, u, v in SAMPLES:
        me, mw = meshes[o.name]
        t = me.loop_triangles[ti]
        a, b, c = (mw @ me.vertices[k].co for k in t.vertices)
        out.append(a + (b - a) * u + (c - a) * v)
        if len(shades) < len(SAMPLES) and not SHADES:
            uvl = me.uv_layers.active
            if uvl:
                ua, ub, uc = (uvl.data[l].uv for l in t.loops)
                uv = (ua[0] + (ub[0] - ua[0]) * u + (uc[0] - ua[0]) * v, ua[1] + (ub[1] - ua[1]) * u + (uc[1] - ua[1]) * v)
            else: uv = (0, 0)
            shades.append(shade_at(o.material_slots[me.polygons[t.polygon_index].material_index].material if o.material_slots else None, uv))
    for o in FIG: o.evaluated_get(deps).to_mesh_clear()
    if not SHADES: SHADES.extend(shades)
    return out
SHADES = []

# The set's points, sampled once.
STATIC = []
set_tris = []
for o, flag in SET:
    me = o.data; me.calc_loop_triangles()
    m = o.material_slots[0].material
    col = next(n for n in m.node_tree.nodes if n.type == 'BSDF_PRINCIPLED').inputs['Base Color'].default_value
    lum = 0.2126 * col[0] + 0.7152 * col[1] + 0.0722 * col[2]
    for t in me.loop_triangles:
        a, b, c = (o.matrix_world @ me.vertices[k].co for k in t.vertices)
        set_tris.append((a, b, c, ((b - a).cross(c - a)).length / 2, lum, flag))
st = sum(t[3] for t in set_tris); acc2 = []; s = 0.0
for t in set_tris: s += t[3]; acc2.append(s)
for _ in range(4500):
    a, b, c, _, lum, flag = set_tris[bisect.bisect_left(acc2, rnd.random() * st)]
    u, v = rnd.random(), rnd.random()
    if u + v > 1: u, v = 1 - u, 1 - v
    STATIC.append((a + (b - a) * u + (c - a) * v, lum, flag))

# ------------------------------------------------------------------ camera, lights, render settings
cam_data = bpy.data.cameras.new('webcam'); cam_data.sensor_fit = 'HORIZONTAL'; cam_data.angle = math.radians(HFOV)
cam = bpy.data.objects.new('webcam', cam_data); scene.collection.objects.link(cam)
cam.location = CAM; cam.rotation_euler = (math.radians(90 - TILT), 0, 0)
scene.camera = cam
def light(name, kind, loc, rot, energy, rgb, size=0.5):
    d = bpy.data.lights.new(name, kind); d.energy = energy; d.color = rgb
    if kind == 'AREA': d.size = size
    o = bpy.data.objects.new(name, d); o.location = loc; o.rotation_euler = rot; scene.collection.objects.link(o)
# The monitor's glow on his face, a warm desk lamp off to his left, a little light on the wall behind.
light('monitor', 'AREA', (0, -1.1, 1.05), (math.radians(-90), 0, 0), 60, (0.7, 0.8, 1.0), 0.6)
light('lamp', 'POINT', (0.9, -0.6, 1.35), (0, 0, 0), 60, (1.0, 0.75, 0.5))
light('room', 'AREA', (0, -0.5, 2.5), (0, 0, 0), 40, (1.0, 0.9, 0.8), 3.0)
world = bpy.data.worlds.new('w'); scene.world = world; world.use_nodes = True
bg = next(n for n in world.node_tree.nodes if n.type == 'BACKGROUND'); bg.inputs['Color'].default_value = (0.01, 0.01, 0.012, 1); bg.inputs['Strength'].default_value = 1
for eng in ('BLENDER_EEVEE_NEXT', 'BLENDER_EEVEE'):
    try: scene.render.engine = eng; break
    except TypeError: pass
scene.render.resolution_x = 1280; scene.render.resolution_y = 720; scene.render.resolution_percentage = 100
scene.render.image_settings.file_format = 'PNG'
try: scene.eevee.taa_render_samples = 16
except Exception: pass
try: scene.view_settings.view_transform = 'Standard'
except Exception: pass

# ------------------------------------------------------------------ the loop
FRAMES = []
for f in range(A.frames):
    pose_at(f / FPS)
    if f % EVERY == 0: FRAMES.append(read_points())
    if not A.no_render:
        scene.render.filepath = os.path.join(WORK, 'frames', 'f%04d.png' % f)
        bpy.ops.render.render(write_still=True)
    if f % 10 == 0: print('KEVIN frame', f, flush=True)

# Stills to check the pose by: the hands from above and in front, and the whole figure from the side.
if not A.no_render or A.check:
    pose_at(0.0)
    hc = bpy.data.objects.new('hands', bpy.data.cameras.new('hands')); scene.collection.objects.link(hc)
    hc.location = Vector((-0.75, -1.05, 1.25))
    hc.rotation_euler = (Vector((0, -0.5, 0.8)) - hc.location).to_track_quat('-Z', 'Y').to_euler(); scene.camera = hc
    scene.render.filepath = os.path.join(WORK, 'hands.png'); bpy.ops.render.render(write_still=True)
    side = bpy.data.objects.new('side', bpy.data.cameras.new('side')); scene.collection.objects.link(side)
    side.location = Vector((-2.2, -2.0, 1.7))
    side.rotation_euler = (Vector((0, -0.45, 0.8)) - side.location).to_track_quat('-Z', 'Y').to_euler(); scene.camera = side
    for o in BACK: o.hide_render = o.name not in ('floor',)
    scene.render.filepath = os.path.join(WORK, 'side.png'); bpy.ops.render.render(write_still=True)

# ------------------------------------------------------------------ outputs
def write_bin(path):
    """'KVN1', frames, body points, set points (int32), fps, webcam right/up/forward (m), horizontal fov (deg), aspect,
    downward tilt (deg) (float32); the set: x, y, z (int16 mm), shade (uint8), flag (uint8: 1 the monitor); the body: shade (uint8) each,
    then every frame's x, y, z (int16 mm). All in Kevin's frame (app()), little-endian."""
    mm = lambda x: max(-32767, min(32767, int(round(x * 1000))))
    with open(path, 'wb') as fh:
        fh.write(b'KVN1'); fh.write(struct.pack('<iiif', len(FRAMES), len(SAMPLES), len(STATIC), FPS / EVERY))
        fh.write(struct.pack('<6f', *app(CAM), HFOV, ASPECT, TILT))
        for p, lum, flag in STATIC: fh.write(struct.pack('<3hBB', *(mm(c) for c in app(p)), int(min(1, lum * 1.6) * 255), flag))
        fh.write(bytes(int(min(1.0, s) * 255) for s in SHADES))
        for fr in FRAMES:
            fh.write(b''.join(struct.pack('<3h', *(mm(c) for c in app(p))) for p in fr))
out = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'cloud'); os.makedirs(out, exist_ok=True)
write_bin(os.path.join(out, 'kevin.bin'))
print('KEVIN bin', len(FRAMES), 'frames of', len(SAMPLES), 'points,', len(STATIC), 'set points', flush=True)

if not A.no_render:
    raw = os.path.join(ROOT, 'app', 'src', 'main', 'res', 'raw'); os.makedirs(raw, exist_ok=True)
    # A cheap webcam: a little grain, flatter colour, a soft vignette, a modest bitrate.
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-framerate', str(FPS), '-i', os.path.join(WORK, 'frames', 'f%04d.png'),
                    '-vf', 'noise=alls=7:allf=t,eq=saturation=0.85:contrast=1.04:brightness=0.01,vignette=PI/5',
                    '-c:v', 'libx264', '-profile:v', 'high', '-pix_fmt', 'yuv420p', '-b:v', '2500k', '-movflags', '+faststart',
                    os.path.join(raw, 'kevin_cam.mp4')], check=True)
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', os.path.join(WORK, 'frames', 'f%04d.png'), '-i', os.path.join(WORK, 'side.png'),
                    '-filter_complex', '[0:v]select=not(mod(n\\,40)),scale=640:-1,tile=3x1[a];[1:v]scale=640:-1[b];[a][b]hstack=inputs=2',
                    '-frames:v', '1', os.path.join(WORK, 'sheet.png')], check=False)
    print('KEVIN video and sheet written', flush=True)
