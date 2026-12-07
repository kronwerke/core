"""Builds a villager in Blender (bpy) from its description, for a closer look: ray-traced
views round the figure at rest. The quick, game-like pictures and the clips come from
fast.py; this is for a still that should look its best.

    python3 blender_view.py KIND OUT_DIR [--turn N] [--size N] [--samples N]
"""
import math
import os
import sys

import bpy
import addon_utils
from mathutils import Euler, Matrix, Vector

import anim
import villagers
from kit import rects, rgb, texels

KIND = sys.argv[1]
OUT = sys.argv[2] if len(sys.argv) > 2 else "out"
ARGS = sys.argv[3:]
VILLAGER = villagers.load(KIND)
FIGURE = VILLAGER.FIGURE
ATLAS, BONES, BOXES, PIVOT = FIGURE.ATLAS, FIGURE.BONES, FIGURE.BOXES, FIGURE.PIVOT


def arg(name, default):
    return int(ARGS[ARGS.index(name) + 1]) if name in ARGS else default


SIZE = arg("--size", 720)
SAMPLES = arg("--samples", 24)
FPS = 24


PX = 1 / 16.0


def to_bl(p):
    """Model (x right, y up, z back) to Blender (x right, y back, z up), in metres."""
    return Vector((p[0] * PX, p[2] * PX, p[1] * PX))


def turn(x=0.0, y=0.0, z=0.0):
    """Model angles in degrees as Blender's: x nods forward, y turns to her left, z leans to her left."""
    return Euler((math.radians(x), math.radians(z), math.radians(y)), 'XYZ')


def material(name, image, glow=0.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    for n in list(nt.nodes):
        nt.nodes.remove(n)
    tex = nt.nodes.new("ShaderNodeTexImage")
    tex.image = image
    tex.interpolation = 'Closest'
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    bsdf.inputs["Roughness"].default_value = 1.0
    bsdf.inputs["Specular IOR Level"].default_value = 0.0
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    nt.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
    nt.links.new(tex.outputs["Alpha"], bsdf.inputs["Alpha"])
    if glow:
        nt.links.new(tex.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = glow
    nt.links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])
    return m


def box(name, bone, corner, size, uv0, mat, parent):
    x0, y0, z0 = corner
    w, h, d = size
    x1, y1, z1 = x0 + w, y0 + h, z0 + d
    # the six faces as seen from outside, each from its top left corner clockwise
    faces = {
        'front': [(x0, y1, z0), (x1, y1, z0), (x1, y0, z0), (x0, y0, z0)],
        'back': [(x1, y1, z1), (x0, y1, z1), (x0, y0, z1), (x1, y0, z1)],
        'right': [(x0, y1, z1), (x0, y1, z0), (x0, y0, z0), (x0, y0, z1)],
        'left': [(x1, y1, z0), (x1, y1, z1), (x1, y0, z1), (x1, y0, z0)],
        'top': [(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)],
        'bottom': [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)],
    }
    rc = rects(*uv0, *texels(size))
    origin = to_bl(PIVOT[bone])
    verts, polys, uvs = [], [], []
    for face, quad in faces.items():
        base = len(verts)
        verts += [tuple(to_bl(p) - origin) for p in quad]
        polys.append((base + 3, base + 2, base + 1, base))        # counter-clockwise from outside
        rx, ry, rw, rh = rc[face]
        tl, tr, br, bl = (rx, ry), (rx + rw, ry), (rx + rw, ry + rh), (rx, ry + rh)
        uvs.append([bl, br, tr, tl])
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata(verts, [], polys)
    layer = mesh.uv_layers.new(name="uv")
    for poly, face_uv in zip(mesh.polygons, uvs):
        for k, (px, py) in enumerate(face_uv):
            layer.data[poly.loop_start + k].uv = (px / ATLAS, 1 - py / ATLAS)
    mesh.materials.append(mat)
    ob = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(ob)
    ob.parent = parent
    return ob


REST = {}


def build(atlas_path):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    addon_utils.enable('cycles')
    img = bpy.data.images.load(atlas_path)
    plain_mat, glowing = material("figure", img), material("crystal", img, 1.2)
    uv = FIGURE.layout()
    bones = {}
    for name, parent, pivot, rest in BONES:
        e = bpy.data.objects.new(name, None)
        e.empty_display_size = 0.05
        e.rotation_mode = 'XYZ'
        bpy.context.collection.objects.link(e)
        if parent:
            e.parent = bones[parent]
            e.location = to_bl(pivot) - to_bl(PIVOT[parent])
        else:
            e.location = to_bl(pivot)
        REST[name] = rest or (0, 0, 0)
        e.rotation_euler = turn(*REST[name])
        bones[name] = e
    parts = {}
    for i, (bone, name, corner, size, _, glow) in enumerate(BOXES):
        parts[name] = box(name, bone, corner, size, uv[i], glowing if glow else plain_mat, bones[bone])
        if name in FIGURE.GROUP:                       # shown only on call
            parts[name].hide_render = True
    return bones, parts, glowing




def plain(name, colour):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    bsdf = m.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Base Color"].default_value = tuple((v / 255) ** 2.2 for v in rgb(colour)[:3]) + (1,)
    bsdf.inputs["Roughness"].default_value = 1.0
    bsdf.inputs["Specular IOR Level"].default_value = 0.0
    return m


def sky(scene, dusk=True):
    """A winter dusk: deep blue overhead, a pale band at the horizon. What lights the scene is a plain cool grey."""
    world = bpy.data.worlds.new("sky")
    world.use_nodes = True
    nt = world.node_tree
    for n in list(nt.nodes):
        nt.nodes.remove(n)
    room = (0.05, 0.07, 0.2, 1)
    coord = nt.nodes.new("ShaderNodeTexCoord")
    split = nt.nodes.new("ShaderNodeSeparateXYZ")
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.0
    ramp.color_ramp.elements[0].color = (0.30, 0.42, 0.62, 1) if dusk else room
    ramp.color_ramp.elements[1].position = 0.32
    ramp.color_ramp.elements[1].color = (0.012, 0.022, 0.085, 1) if dusk else room
    mid = ramp.color_ramp.elements.new(0.09)
    mid.color = (0.08, 0.14, 0.34, 1) if dusk else room
    seen = nt.nodes.new("ShaderNodeBackground")
    light_in = nt.nodes.new("ShaderNodeBackground")
    light_in.inputs[0].default_value = (0.45, 0.55, 0.85, 1) if dusk else (0.8, 0.85, 1.0, 1)
    light_in.inputs[1].default_value = 1.1
    path = nt.nodes.new("ShaderNodeLightPath")
    mix = nt.nodes.new("ShaderNodeMixShader")
    out = nt.nodes.new("ShaderNodeOutputWorld")
    nt.links.new(coord.outputs["Generated"], split.inputs[0])
    nt.links.new(split.outputs["Z"], ramp.inputs[0])
    nt.links.new(ramp.outputs["Color"], seen.inputs[0])
    nt.links.new(path.outputs["Is Camera Ray"], mix.inputs[0])
    nt.links.new(light_in.outputs[0], mix.inputs[1])
    nt.links.new(seen.outputs[0], mix.inputs[2])
    nt.links.new(mix.outputs[0], out.inputs["Surface"])
    scene.world = world


def common(scene):
    scene.render.engine = 'CYCLES'
    scene.cycles.device = 'CPU'
    scene.cycles.samples = SAMPLES
    scene.cycles.max_bounces = 3
    scene.cycles.use_denoising = True
    scene.render.film_transparent = False
    scene.render.fps = FPS
    scene.view_settings.view_transform = 'Standard'


def light(scene, name, energy, colour, rot, shadow=True, angle=5):
    sun = bpy.data.lights.new(name, 'SUN')
    sun.energy = energy
    sun.angle = math.radians(angle)
    sun.color = colour
    sun.use_shadow = shadow
    ob = bpy.data.objects.new(name, sun)
    ob.rotation_euler = tuple(math.radians(v) for v in rot)
    scene.collection.objects.link(ob)


def camera(scene, lens):
    target = bpy.data.objects.new("look", None)
    scene.collection.objects.link(target)
    cam = bpy.data.objects.new("camera", bpy.data.cameras.new("camera"))
    cam.data.lens = lens
    scene.collection.objects.link(cam)
    scene.camera = cam
    track = cam.constraints.new('TRACK_TO')
    track.target = target
    track.track_axis = 'TRACK_NEGATIVE_Z'
    track.up_axis = 'UP_Y'
    return cam, target


def studio(angle):
    """A plain room for looking at the figure: angle 0 is from the front, 90 from her left."""
    scene = bpy.context.scene
    common(scene)
    scene.render.resolution_x, scene.render.resolution_y = SIZE * 3 // 4, SIZE
    sky(scene, dusk=False)
    a = math.radians(angle)
    light(scene, "key", 2.6, (1.0, 0.97, 0.92), (58, 0, -30 + angle), angle=12)
    light(scene, "front", 0.9, (0.9, 0.94, 1.0), (86, 0, angle), shadow=False)
    bpy.ops.mesh.primitive_plane_add(size=60, location=(0, 0, 0))
    bpy.context.active_object.data.materials.append(plain("floor", '#27315f'))
    cam, target = camera(scene, 70)
    cam.location = (10.4 * math.sin(a), -10.4 * math.cos(a), 1.75)
    target.location = (0, 0, 1.42)
    return scene

def at_rest(bones):
    """How the figure stands when nothing happens; what stays upright in the world (a staff in a fist) does so here, facing the way her body faces (anim.place)."""
    pose = VILLAGER.rest().at(0)
    for name, (x, y, z) in pose["rot"].items():
        if name in bones:
            r = REST[name]
            bones[name].rotation_euler = turn(r[0] + x, r[1] + y, r[2] + z)
    parent = {b[0]: b[1] for b in BONES}
    world = anim.place(FIGURE, pose)
    for name, lean in FIGURE.UPRIGHT.items():
        chain, up = [], parent[name]
        while parent[up] is not None:                  # every turn between the root and the bone
            chain.insert(0, bones[up].rotation_euler.to_matrix())
            up = parent[up]
        held = Matrix.Identity(3)
        for m in chain:
            held = held @ m
        trunk = parent[name]
        while trunk != "body" and parent[trunk] is not None:
            trunk = parent[trunk]
        facing = turn(0, anim.heading(world[trunk][0]), 0).to_matrix()
        bones[name].rotation_euler = (held.inverted() @ facing @ turn(*lean).to_matrix()).to_euler('XYZ')


def main():
    os.makedirs(OUT, exist_ok=True)
    atlas = os.path.join(OUT, KIND + ".png")
    n = arg("--turn", 4)
    for i in range(n):
        FIGURE.paint_atlas(FIGURE.layout(), atlas)
        bones, parts, glowing = build(atlas)
        at_rest(bones)
        scene = studio(360 * i / n)
        scene.render.filepath = os.path.join(OUT, "view_%02d.png" % i)
        bpy.ops.render.render(write_still=True)


main()
