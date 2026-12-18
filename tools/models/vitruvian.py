"""The chapter 5 hologram: Leonardo's Vitruvian figure, two poses on one body, for the noir desk.

Two steps (Blender 5.1, run WITHOUT --factory-startup: MPFB is a user extension):

  1. The human (asset-tools, route 2 of D:/Source/Repos/3D-ASSET-WORKFLOW.md): unclothed, no hair (an android, drawn
     as light, so no skin or clothes are needed):
     blender -b -P D:/Source/Repos/asset-tools/mpfb_human.py -- <dir>/human.glb --age 0.45 --gender 1.0
         --weight 0.45 --muscle 0.75 --height 0.6 --blend <dir>/human.blend
  2. This script:
     blender -b <dir>/human.blend -P tools/models/vitruvian.py -- <work dir> [--ratio 0.45]
  3. The inside of the mouth and throat (and the shells behind the eyes) are part of MPFB's body mesh, and the
     hologram draws every surface, so they showed through the face (owner, 18 Dec). Remove them:
     blender -b --factory-startup -P tools/models/vitruvian_hollow.py -- <glb> <glb out>

Pose A stands with the arms level and the feet together; pose B raises the arms and spreads the legs. Leonardo drew
one body with both sets of limbs, so the figure is all of pose A plus only the arms and legs of pose B (each vertex
goes with the bone that carries most of its weight). Poses are set by aiming bones (no IK), as in kevin_cloud.py.

Writes app/src/main/assets/props/vitruvian.glb: two meshes, "mind" (head and neck) and "body" (the rest), no
materials or uvs (the game draws them with the Hologram shader graph, which needs only normals). Model units: the
figure stands 0.9 tall with its soles at y = 0, facing +z; the circle's centre and radius are printed (VITRUVIAN ...)
for Exhibit.kt's frame. Also <work dir>/sheet.png, a front, side and three-quarter contact sheet: look at it first.
"""
import bpy, bmesh, sys, os, math, argparse
from mathutils import Vector, Matrix, Quaternion

ap = argparse.ArgumentParser()
ap.add_argument('work'); ap.add_argument('--ratio', type=float, default=0.45, help='decimate to this share of the faces')
A = ap.parse_args(sys.argv[sys.argv.index('--') + 1:])
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
WORK = os.path.abspath(A.work); os.makedirs(WORK, exist_ok=True)
OUT = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'props', 'vitruvian.glb')
HEIGHT = 0.9

scene = bpy.context.scene
rig = next(o for o in bpy.data.objects if o.type == 'ARMATURE')
body = bpy.data.objects['Human']
# Eyes, teeth, brows, lashes, tongue: an android of light has none.
for o in list(bpy.data.objects):
    if o.type == 'MESH' and o is not body: bpy.data.objects.remove(o, do_unlink=True)
P = lambda n: rig.pose.bones['mixamorig:' + n]
for pb in rig.pose.bones: pb.rotation_mode = 'QUATERNION'


def aim(name, d):
    """Turns bone [name] so it points along [d] (Blender world axes) by the shortest turn (kevin_cloud.py)."""
    pb = P(name)
    bpy.context.view_layer.update()
    m = pb.matrix.copy()
    cur = (m.to_3x3() @ Vector((0, 1, 0))).normalized()
    want = (rig.matrix_world.inverted().to_3x3() @ Vector(d)).normalized()
    r = cur.rotation_difference(want).to_matrix() @ m.to_3x3()
    pb.matrix = Matrix.Translation(m.translation) @ r.to_4x4()
    bpy.context.view_layer.update()


def pose(arm_up, leg_out):
    """Arms out to the sides, raised [arm_up] degrees above level; legs [leg_out] degrees out from straight down.
    The figure faces -y, its left is +x. Fingers straight along the hand, palms down."""
    for pb in rig.pose.bones: pb.rotation_quaternion = Quaternion()
    bpy.context.view_layer.update()
    a = math.radians(arm_up); l = math.radians(leg_out)
    for side, s in (('Left', 1), ('Right', -1)):
        d = (s * math.cos(a), 0.0, math.sin(a))
        aim(side + 'Shoulder', (s, 0.0, 0.12 + 0.4 * math.sin(a)))
        for b in ('Arm', 'ForeArm', 'Hand'): aim(side + b, d)
        for f in ('Index', 'Middle', 'Ring', 'Pinky'):
            for k in '123': aim(side + 'Hand' + f + k, d)
        leg = (s * math.sin(l), 0.0, -math.cos(l))
        aim(side + 'UpLeg', leg); aim(side + 'Leg', leg)
        aim(side + 'Foot', (s * 0.25, -1.0, -0.35))
    for n in ('Spine', 'Spine1', 'Spine2', 'Neck', 'Head'): aim(n, (0, 0, 1))


def baked(name):
    """The body in the current pose, as a new mesh object with the armature applied."""
    dg = bpy.context.evaluated_depsgraph_get()
    me = bpy.data.meshes.new_from_object(body.evaluated_get(dg), preserve_all_data_layers=True, depsgraph=dg)
    o = bpy.data.objects.new(name, me); scene.collection.objects.link(o)
    o.matrix_world = body.matrix_world.copy()
    return o


def owner_of_each_vertex(o):
    """The bone (short name) holding the most weight on each vertex."""
    names = {g.index: g.name.replace('mixamorig:', '') for g in o.vertex_groups if g.name.startswith('mixamorig:')}
    out = []
    for v in o.data.vertices:
        best, w = None, 0.0
        for g in v.groups:
            if g.group in names and g.weight > w: best, w = names[g.group], g.weight
        out.append(best or '')
    return out


LIMB = ('Arm', 'ForeArm', 'Hand', 'UpLeg', 'Leg', 'Foot', 'ToeBase')
def is_limb(b): return any(b in (s + p, ) or b.startswith(s + 'Hand') for s in ('Left', 'Right') for p in LIMB)
def is_head(b): return b in ('Head', 'Neck')


def keep(o, test):
    """Deletes the vertices of [o] whose owning bone fails [test]."""
    own = owner_of_each_vertex(o)
    bm = bmesh.new(); bm.from_mesh(o.data); bm.verts.ensure_lookup_table()
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if not test(own[v.index])], context='VERTS')
    bm.to_mesh(o.data); bm.free()


# ------------------------------------------------------------------ the two poses
pose(0, 0)
a_body = baked('body'); a_mind = baked('mind')
pose(24, 22)
b_limbs = baked('limbs')
keep(a_mind, is_head)
keep(a_body, lambda b: not is_head(b))
keep(b_limbs, is_limb)
for o in (a_body, a_mind, b_limbs): o.vertex_groups.clear()
bpy.data.objects.remove(body, do_unlink=True); bpy.data.objects.remove(rig, do_unlink=True)
# One body mesh: pose A without its head, plus pose B's limbs.
bpy.ops.object.select_all(action='DESELECT')
a_body.select_set(True); b_limbs.select_set(True); bpy.context.view_layer.objects.active = a_body
bpy.ops.object.join()
# The game finds the parts by name: the glTF nodes take the object names, the meshes the data names.
a_body.name = a_body.data.name = 'body'; a_mind.name = a_mind.data.name = 'mind'

# ------------------------------------------------------------------ fewer faces, then units
for o in (a_body, a_mind):
    bpy.context.view_layer.objects.active = o
    m = o.modifiers.new('dec', 'DECIMATE'); m.ratio = A.ratio
    bpy.ops.object.modifier_apply(modifier='dec')
    for uv in list(o.data.uv_layers): o.data.uv_layers.remove(uv)
    o.data.materials.clear()
    for p in o.data.polygons: p.use_smooth = True
# Height from the standing pose (the mind's top to the body's soles); then scale and stand the soles on 0.
pts = [o.matrix_world @ v.co for o in (a_body, a_mind) for v in o.data.vertices]
lo = min(p.z for p in pts); hi = max(p.z for p in pts); k = HEIGHT / (hi - lo)
for o in (a_body, a_mind):
    o.matrix_world = Matrix.Scale(k, 4) @ Matrix.Translation((0, 0, -lo)) @ o.matrix_world
    bpy.context.view_layer.objects.active = o; o.select_set(True)
bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
# Leonardo's circle is centred on the navel (taken as 0.6 of the height) and touches the raised hands and spread feet.
c = Vector((0, 0, 0.6 * HEIGHT))
far_hand = max((v.co - c).length for v in a_body.data.vertices if v.co.z > c.z)
far_foot = max((v.co - c).length for v in a_body.data.vertices if v.co.z < 0.1 * HEIGHT)
width = max(v.co.x for v in a_body.data.vertices) - min(v.co.x for v in a_body.data.vertices)
print('VITRUVIAN centre y %.3f, hand reach %.3f, foot reach %.3f, span %.3f, faces body %d mind %d, verts body %d mind %d' % (
    c.z, far_hand, far_foot, width, len(a_body.data.polygons), len(a_mind.data.polygons),
    len(a_body.data.vertices), len(a_mind.data.vertices)), flush=True)

# ------------------------------------------------------------------ contact sheet
w = bpy.data.worlds.new('w'); w.color = (0, 0, 0); scene.world = w
mat = bpy.data.materials.new('holo'); mat.use_nodes = True
nt = mat.node_tree; nt.nodes.clear()
em = nt.nodes.new('ShaderNodeEmission'); em.inputs['Color'].default_value = (0.3, 0.85, 1.0, 1)
lw = nt.nodes.new('ShaderNodeLayerWeight'); lw.inputs['Blend'].default_value = 0.35
mixs = nt.nodes.new('ShaderNodeMath'); mixs.operation = 'MULTIPLY_ADD'; mixs.inputs[1].default_value = 5.0; mixs.inputs[2].default_value = 0.4
nt.links.new(lw.outputs['Facing'], mixs.inputs[0]); nt.links.new(mixs.outputs[0], em.inputs['Strength'])
out = nt.nodes.new('ShaderNodeOutputMaterial'); nt.links.new(em.outputs[0], out.inputs[0])
for o in (a_body, a_mind): o.data.materials.append(mat)
scene.render.engine = 'BLENDER_EEVEE' if 'BLENDER_EEVEE' in [e.identifier for e in bpy.types.RenderSettings.bl_rna.properties['engine'].enum_items] else 'BLENDER_EEVEE_NEXT'
scene.render.resolution_x = 600; scene.render.resolution_y = 600
cam = bpy.data.objects.new('cam', bpy.data.cameras.new('cam')); scene.collection.objects.link(cam); scene.camera = cam
cam.data.type = 'ORTHO'; cam.data.ortho_scale = 1.25
shots = []
for name, ang in (('front', 0), ('three', 40), ('side', 90)):
    r = math.radians(ang)
    cam.location = Vector((3 * math.sin(r), -3 * math.cos(r), 0.5))
    cam.rotation_euler = (math.radians(90), 0, r)
    f = os.path.join(WORK, name + '.png'); scene.render.filepath = f
    bpy.ops.render.render(write_still=True); shots.append(f)
for o in (a_body, a_mind): o.data.materials.clear()

# ------------------------------------------------------------------ export
os.makedirs(os.path.dirname(OUT), exist_ok=True)
bpy.ops.object.select_all(action='DESELECT')
for o in (a_body, a_mind): o.select_set(True)
bpy.ops.export_scene.gltf(filepath=OUT, export_format='GLB', use_selection=True, export_yup=True, export_apply=True,
                          export_texcoords=False, export_normals=True, export_materials='NONE')
print('VITRUVIAN wrote', OUT, os.path.getsize(OUT), 'bytes; shots', shots, flush=True)
