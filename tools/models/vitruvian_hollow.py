"""Removes the enclosed inner surfaces (mouth cavity, throat) from vitruvian.glb: a vertex is inside if rays in
nearly every direction hit the mesh again. Usage: blender -b -P hollow.py -- in.glb out.glb [--dry]"""
import bpy, bmesh, sys, math
from mathutils import Vector
from mathutils.bvhtree import BVHTree
a = sys.argv[sys.argv.index('--') + 1:]
src, dst, dry = a[0], a[1], '--dry' in a
bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.ops.import_scene.gltf(filepath=src)
dirs = []
n = 26
for i in range(n):  # Fibonacci sphere
    y = 1 - 2 * (i + 0.5) / n; r = math.sqrt(1 - y * y); t = i * math.pi * (3 - math.sqrt(5))
    dirs.append(Vector((r * math.cos(t), y, r * math.sin(t))))
for o in [o for o in bpy.data.objects if o.type == 'MESH']:
    bm = bmesh.new(); bm.from_mesh(o.data); bm.verts.ensure_lookup_table()
    tree = BVHTree.FromBMesh(bm)
    inside = []
    for v in bm.verts:
        hits = 0
        for d in dirs:
            loc, nrm, idx, dist = tree.ray_cast(v.co + d * 1e-4, d)
            if loc is not None: hits += 1
        if hits >= n - 1 and (o.name == 'mind' or (v.co.z > 0.68 and abs(v.co.x) < 0.05)): inside.append(v)
    zs = [v.co.z for v in inside] if inside else [0]
    ys = [v.co.y for v in inside] if inside else [0]
    print('HOLLOW %s: %d verts, %d enclosed (y %.3f..%.3f, z %.3f..%.3f)' % (o.name, len(bm.verts), len(inside), min(ys), max(ys), min(zs), max(zs)), flush=True)
    if not dry and inside:
        bmesh.ops.delete(bm, geom=inside, context='VERTS'); bm.to_mesh(o.data)
    bm.free()
if not dry:
    bpy.ops.export_scene.gltf(filepath=dst, export_format='GLB', export_yup=True, export_apply=True,
                              export_texcoords=False, export_normals=True, export_materials='NONE')
    print('HOLLOW wrote', dst, flush=True)
