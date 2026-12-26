#!/usr/bin/env python3
"""Models the Worldloom, the Worldknot of Natura and the gate that it opens, in Blender.

Run with no arguments:  python3 art/worldloom/build.py   (pip install bpy numpy pillow)
Writes art/worldloom/worldloom.blend, the loom's block model and textures, and the meshes in
src/client/resources/assets/rex/prism_meshes. Set PREVIEW=1 to also render to /tmp/loom_*.png.

The frame of the loom is made of boxes, so it is a plain Minecraft block model. What floats, glows or
grows is a mesh like those of the Prism of Chaos. Shapes are in Minecraft axes, see ../build_prism.py.
"""
import json, math, os, sys
from pathlib import Path

import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE), str(HERE.parent)]
import bpy
import build_prism as kit
from build_prism import Part, V, TAU, mix
from mathutils import Matrix
import gate
from shapes import GOLD, GOLD_DARK, GOLD_LIGHT, THREADS, WHITE, Crisp, voxels

ASSETS = HERE.parent.parent / "src/client/resources/assets/rex"
TEXTURES = ASSETS / "textures/block/worldloom"
rng = np.random.default_rng(5)

GEMS = [(8, 2.5), (12.76, 5.25), (12.76, 10.75), (8, 13.5), (3.24, 10.75), (3.24, 5.25)]
PEGS = [6.4, 9.6, 11.2, 8.0, 4.8, 3.6]


# ---------------------------------------------------------------- textures of the frame
def hexes(*colors):
    return np.array([[int(c[i:i + 2], 16) for i in (0, 2, 4)] for c in colors], dtype=np.uint8)


def noise(palette, weights, streak=0):
    """Pixels picked from a palette. With a streak, neighbours in a row tend to be the same, like the grain of wood."""
    pick = rng.choice(len(palette), (16, 16), p=weights)
    for _ in range(streak):
        keep = rng.random((16, 16)) < 0.55
        pick = np.where(keep, np.roll(pick, 1, axis=1), pick)
    return palette[pick]


def textures():
    TEXTURES.mkdir(parents=True, exist_ok=True)
    stone = noise(hexes("2f2f35", "393940", "45454c", "535359"), (.2, .42, .28, .1), 1)
    stone[[0, 8]] = hexes("5d5d64")[0]
    stone[[7, 15]] = hexes("232328")[0]
    stone[1:7, 5] = stone[9:15, 12] = hexes("26262b")[0]

    horn = noise(hexes("17171d", "1f1f27", "2a2a34", "3a3a46"), (.25, .4, .25, .1))
    horn[:, 0] = horn[0] = hexes("4a4a58")[0]
    horn[:, 15] = horn[15] = hexes("121217")[0]

    gold = noise(hexes("b67e28", "d9a03a", "e9bb50", "f7d774"), (.2, .45, .25, .1), 1)
    gold[::4] = hexes("f7d774")[0]
    gold[3::4] = hexes("8a5a1c")[0]

    wood = noise(hexes("3b2713", "4a3219", "553a1e", "644827"), (.2, .4, .28, .12), 3)
    wood[3::4] = hexes("2d1d0e")[0]
    side = wood.copy()
    side[0::3] = noise(hexes("d9a03a", "e9bb50", "f7d774"), (.5, .3, .2))[0::3]

    top = wood.copy()
    y, x = np.mgrid[0:16, 0:16] + 0.5
    ring = np.abs(np.hypot(x - 8, y - 8) - 5.5) < 0.62
    top[ring] = noise(hexes("b67e28", "d9a03a", "e9bb50"), (.3, .5, .2))[ring]
    middle = np.hypot(x - 8, y - 8) < 2.3
    top[middle] = noise(hexes("17171d", "1f1f27", "2a2a34"), (.4, .4, .2))[middle]
    for (gx, gz) in GEMS:
        top[int(gz - .5):int(gz - .5) + 2, int(gx - .5):int(gx - .5) + 2] = hexes("1a1009")[0]
    edge = (np.minimum(np.minimum(x, 16 - x), np.minimum(y, 16 - y)) < 1)
    top[edge] = noise(hexes("d9a03a", "e9bb50", "f7d774"), (.5, .3, .2))[edge]

    for name, pixels in dict(stone=stone, horn=horn, gold=gold, wood=wood, side=side, top=top).items():
        Image.fromarray(pixels, "RGB").save(TEXTURES / f"{name}.png")


# ---------------------------------------------------------------- the frame, in pixels
def mirrored(a, b):
    return (16 - b[0], a[1], a[2]), (16 - a[0], b[1], b[2])


def frame():
    boxes = []

    def box(a, b, material, **faces):
        boxes.append((a, b, {f: faces.get(f, material) for f in ("up", "down", "north", "south", "west", "east")}))

    for x in (0, 12):
        for z in (0, 12):
            box((x, 0, z), (x + 4, 2, z + 4), "gold")
    box((1, 1, 1), (15, 3, 15), "stone")
    box((4, 3, 4), (12, 7, 12), "stone")
    box((3, 6, 3), (13, 7, 13), "gold")
    box((0, 7, 0), (16, 10, 16), "side", up="top", down="wood")
    for a, b, m in (((0.5, 10, 6), (4, 14, 10), "horn"), ((-0.5, 13, 6.25), (2.75, 18, 9.75), "horn"), ((0.25, 17, 6.75), (3.25, 21.5, 9.25), "horn"),
                    ((2, 20.5, 7), (4.25, 24, 9), "gold"), ((3.75, 23, 7.5), (5, 25, 8.5), "gold"), ((0.25, 10, 5.75), (4.25, 11, 10.25), "gold")):
        box(a, b, m)
        box(*mirrored(a, b), m)
    box((3, 20, 7.25), (13, 21.5, 8.75), "gold")
    return boxes


def crop(lo, hi):
    """The part of a texture for this stretch of the block, moved so that it doesn't run over the edge."""
    size = hi - lo
    start = min(max(lo % 16, 0), 16 - size)
    return start, start + size


def face_uv(face, a, b):
    """u0, v0, u1, v1 in the picture, whose origin is at the top left."""
    if face in ("up", "down"):
        (u0, u1), (v0, v1) = crop(a[0], b[0]), crop(a[2], b[2])
    else:
        axis = 0 if face in ("north", "south") else 2
        u0, u1 = crop(a[axis], b[axis])
        v0, v1 = crop(16 - b[1] if b[1] <= 16 else 32 - b[1], (16 if b[1] <= 16 else 32) - a[1])
    if a[1] == 7 and b[1] == 10 and face not in ("up", "down"):
        v0, v1 = 0, 3
    return [round(x, 3) for x in (u0, v0, u1, v1)]


def write_model():
    elements = []
    for a, b, faces in frame():
        entry = {"from": list(a), "to": list(b), "faces": {}}
        for face, material in faces.items():
            entry["faces"][face] = {"uv": face_uv(face, a, b), "texture": "#" + material}
        elements.append(entry)
    model = {"parent": "minecraft:block/block",
             "textures": {"particle": "rex:block/worldloom/side", **{m: f"rex:block/worldloom/{m}" for m in ("stone", "horn", "gold", "wood", "side", "top")}},
             "elements": elements,
             # It is taller than a block, so it is smaller in the hand and in slots
             "display": {"gui": {"rotation": [28, 225, 0], "translation": [0, -2.2, 0], "scale": [.5, .5, .5]},
                         "ground": {"translation": [0, 3, 0], "scale": [.25, .25, .25]},
                         "fixed": {"translation": [0, -2, 0], "scale": [.45, .45, .45]},
                         "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [.33, .33, .33]},
                         "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, -1, 0], "scale": [.36, .36, .36]},
                         "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, -1, 0], "scale": [.36, .36, .36]}}}
    path = ASSETS / "models/block/worldloom.json"
    path.write_text(json.dumps(model, separators=(",", ":")) + "\n")
    print(f"worldloom: {len(elements)} boxes")


def frame_to_blender(offset):
    coll = bpy.data.collections.new("worldloom_frame")
    bpy.context.scene.collection.children.link(coll)
    materials = {}
    for name in ("stone", "horn", "gold", "wood", "side", "top"):
        m = bpy.data.materials.new("Loom_" + name)
        m.use_nodes = True
        nodes, link = m.node_tree.nodes, m.node_tree.links.new
        picture = nodes.new("ShaderNodeTexImage")
        picture.image = bpy.data.images.load(str(TEXTURES / f"{name}.png"))
        picture.image.pack()
        picture.interpolation = "Closest"
        link(picture.outputs["Color"], nodes["Principled BSDF"].inputs["Base Color"])
        nodes["Principled BSDF"].inputs["Roughness"].default_value = .35 if name == "gold" else .8
        nodes["Principled BSDF"].inputs["Metallic"].default_value = .3 if name == "gold" else 0
        materials[name] = m
    for n, (a, b, faces) in enumerate(frame()):
        (x0, y0, z0), (x1, y1, z1) = [[c / 16 for c in p] for p in (a, b)]
        corners = {"up": ((x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)), "down": ((x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)),
                   "north": ((x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)), "south": ((x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)),
                   "west": ((x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)), "east": ((x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0))}
        me = bpy.data.meshes.new(f"loom_box_{n}")
        verts = [(p[0] - .5, -(p[2] - .5), p[1]) for f in faces for p in corners[f]]
        me.from_pydata(verts, [], [tuple(range(i, i + 4)) for i in range(0, 24, 4)])
        uv = me.uv_layers.new()
        used = sorted(set(faces.values()))
        for m in used:
            me.materials.append(materials[m])
        for i, (face, material) in enumerate(faces.items()):
            u0, v0, u1, v1 = face_uv(face, a, b)
            for j, (u, v) in enumerate(((u0, v0), (u0, v1), (u1, v1), (u1, v0))):
                uv.data[i * 4 + j].uv = (u / 16, 1 - v / 16)
            me.polygons[i].material_index = used.index(material)
        o = bpy.data.objects.new(me.name, me)
        o.location = offset
        coll.objects.link(o)


# ---------------------------------------------------------------- what floats and glows. The origin is the middle of the block's floor
def at(x, y, z):
    return V((x / 16 - .5, y / 16, z / 16 - .5))


CORE_Y, CORE_H, CORE_R = 15.2, 3.2, 2.3


def thread(part, a, b, color, r=.011):
    part.tube([a, a.lerp(b, .5), b], r, 4, color)


def build_core():
    """The crystal, around its own middle, as the game turns and bobs it."""
    solid, glow, glass = Part("crystal", "solid", seed=2), Part("edges", "glow"), Part("shine", "translucent")
    h, r = CORE_H / 16, CORE_R / 16
    solid.gem((0, 0, 0), h * .97, r * .97, 6, lambda i, j: (186, 160, 255) if (i + j) % 2 else (232, 222, 255))
    corners = [V((r * math.cos(TAU * (j + .5) / 6), 0, r * math.sin(TAU * (j + .5) / 6))) for j in range(6)]
    for j, c in enumerate(corners):
        glow.tube([c, corners[(j + 1) % 6]], .007, 4, WHITE)
        for tip in (V((0, h, 0)), V((0, -h, 0))):
            glow.tube([c, tip], .006, 4, WHITE)
    glass.gem((0, 0, 0), h * 1.35, r * 1.4, 6, (150, 110, 255, 60))
    # A ring of small shards that floats around it
    for j in range(6):
        a = TAU * j / 6
        glow.gem((math.cos(a) * .235, 0, math.sin(a) * .235), .03, .014, 4, THREADS[j])
    return [solid, glow, glass]


def build_threads():
    gems, glow, shine = Part("gems", "solid", seed=4), Part("threads", "glow"), Part("halo", "translucent")
    for (x, z), color, peg in zip(GEMS, THREADS, PEGS):
        gems.gem(at(x, 10.7, z), .075, .058, 6, lambda i, j, c=color: mix(c, WHITE, .35 if j % 2 else 0))
        glow.gem(at(x, 10.7, z), .045, .062, 6, mix(color, WHITE, .3))
        shine.gem(at(x, 10.7, z), .13, .1, 6, color + (70,))
        thread(glow, at(x, 11.2, z), at(8, CORE_Y - CORE_H * .8, 8), color)
        thread(glow, at(8, CORE_Y + CORE_H * .8, 8), at(peg, 20.2, 8), color)
    # A knot of light on each side of the foot
    runes = Part("runes", "glow", tinted=True)
    for quarter in range(4):
        m = Matrix.Rotation(TAU * quarter / 4, 3, "Y")
        loop = []
        for i in range(25):
            t = TAU * i / 24
            loop.append(m @ V((.15 * math.sin(t), 4.6 / 16 + .055 * math.sin(2 * t), .253)))
        runes.tube(loop, .009, 4, WHITE)
    return [gems, glow, shine, runes]


# ---------------------------------------------------------------- the knot
INLAY, LIGHT = (24, 92, 60), (150, 255, 120)


def knot_path(size, lean, depth, steps=40, cut=.1):
    """A knot of three pointed loops. Each arc between two tips goes over the next one and under the one after it."""
    arcs = []
    for k in range(3):
        a, b = math.radians(90 + 120 * k), math.radians(210 + 120 * k)
        middle = (a + b) / 2
        centre = V((math.cos(middle) * lean, math.sin(middle) * lean, 0))
        tip = V((math.cos(a), math.sin(a), 0)) - centre
        # Past the middle of the knot, on the far side of the arc's own centre
        turn = (middle + math.pi - math.atan2(tip.y, tip.x) + math.pi) % TAU - math.pi
        start = middle + math.pi - turn
        arcs.append(lambda u, c=centre, r=tip.length, s=start, t=turn:
                    c + V((math.cos(s + 2 * t * u) * r, math.sin(s + 2 * t * u) * r, depth * math.sin(TAU * u))))
    points = []
    for k in range(3):
        here, after = arcs[k], arcs[(k + 1) % 3]
        points += [here(cut + (1 - 2 * cut) * i / steps) for i in range(steps + 1)]
        # Round the tip in a tight bend
        p, q = here(1 - cut), after(cut)
        reach = (p - q).length * 1.05
        p1, q1 = p + (p - here(1 - cut - .01)).normalized() * reach, q + (q - after(cut + .01)).normalized() * reach
        points += [p * (1 - t) ** 3 + p1 * 3 * t * (1 - t) ** 2 + q1 * 3 * t * t * (1 - t) + q * t ** 3 for t in (i / 14 for i in range(1, 14))]
    return [p * size for p in points]


def band(gold, inlay, glow, points, width, thick):
    """A flat gold band along a closed path, with a dark channel on both sides in which light runs."""
    n, rim, bevel = len(points), width * .26, width * .11
    sides = []
    for i in range(n):
        along = (points[(i + 1) % n] - points[i - 1]).normalized()
        across = along.cross(V((0, 0, 1))).normalized()
        sides.append((across, across.cross(along)))

    def at(i, x, z):
        return points[i % n] + sides[i % n][0] * x + sides[i % n][1] * z

    for i in range(n):
        middle = (points[i] + points[(i + 1) % n]) / 2

        def strip(part, x0, z0, x1, z1, color):
            part.face([at(i, x0, z0), at(i, x1, z1), at(i + 1, x1, z1), at(i + 1, x0, z0)], color, middle)

        for e in (1, -1):
            edge = e * width / 2
            strip(gold, edge, -thick * .28, edge, thick * .28, GOLD)
            for f in (1, -1):
                strip(gold, edge, f * thick * .28, edge - e * bevel, f * thick / 2, GOLD_LIGHT)
                strip(gold, edge - e * bevel, f * thick / 2, edge - e * rim, f * thick / 2, GOLD)
                strip(gold, edge - e * rim, f * thick / 2, edge - e * rim, f * thick * .3, GOLD_DARK)
        for f in (1, -1):
            strip(inlay, rim - width / 2, f * thick * .3, width / 2 - rim, f * thick * .3, INLAY)
            strip(glow, -width * .085, f * thick * .36, width * .085, f * thick * .36, LIGHT)


def small_natura(part, size):
    """The island of World 1 in small blocks: the World Tree, grass, and the layers of the mine below."""
    r, blocks = np.random.default_rng(4), {}
    layers = [(4.6, (104, 190, 72), (126, 208, 84), (88, 170, 62)), (4.4, (140, 98, 62), (124, 86, 54)), (3.7, (134, 134, 142), (118, 118, 126)),
              (3.1, (168, 104, 76), (150, 92, 68)), (2.4, (226, 226, 232), (206, 206, 214)), (1.6, (62, 62, 74), (76, 76, 90)), (.9, (196, 64, 52))]
    for down, (radius, *colors) in enumerate(layers):
        for x in range(-5, 6):
            for z in range(-5, 6):
                if math.hypot(x, z) <= radius + r.uniform(-.25, .25):
                    blocks[x, -down, z] = colors[r.integers(len(colors))]
    for y in range(1, 5):
        blocks[0, y, 0] = (232, 214, 176)
    for x, z in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        blocks[x, 1, z] = (214, 190, 150)
    pinks = [(255, 150, 204), (255, 178, 220), (255, 206, 234), (238, 122, 186)]
    for x in range(-4, 5):
        for y in range(4, 9):
            for z in range(-4, 5):
                if (x / 3.7) ** 2 + ((y - 5.6) / 2.3) ** 2 + (z / 3.7) ** 2 <= 1 + r.uniform(-.18, .12):
                    blocks[x, y, z] = pinks[int(r.choice(4, p=(.35, .35, .2, .1)))]
    voxels(part, blocks, size, (0, -.8 * size, 0))


def build_knot():
    """A gold knot tied round a small world that turns in it, and a gem for each of the six threads."""
    gold, inlay, light = Crisp("gold", "solid"), Crisp("inlay", "solid"), Crisp("light", "glow")
    world, shine = Crisp("world", "solid", spin=(0, 24, 0)), Crisp("shine", "translucent")
    band(gold, inlay, light, knot_path(.45, .33, .13), .105, .085)
    small_natura(world, .0335)
    for j, color in enumerate(THREADS):
        # On the three tips and in the gaps between them, clockwise from the top as in the loom
        a = math.radians(90 - 60 * j)
        on_tip = j % 2 == 0
        p = V((math.cos(a), math.sin(a), 0)) * (.455 if on_tip else .405)
        size = .052 if on_tip else .04
        if on_tip:
            gold.gem(p, .078, .078, 4, lambda i, k: GOLD_LIGHT if k % 2 else GOLD)
            for side in (1, -1):
                light.gem(p + V((0, 0, .045 * side)), size, size * .8, 6, lambda i, k, c=color: mix(c, WHITE, .45 if k % 2 else .1))
        else:
            light.gem(p, size, size * .72, 6, lambda i, k, c=color: mix(c, WHITE, .45 if k % 2 else .1))
        shine.gem(p, size * 1.8, size * 1.5, 6, color + (60,))
    return [gold, inlay, light, world, shine]


def soften(mesh, part):
    """Turns the normals of a part mostly up, as games do with leaves, so that the light doesn't make its sides grey."""
    path = Path(kit.OUT) / f"{mesh}.json"
    data = json.loads(path.read_text())
    for quad in next(p for p in data["parts"] if p["name"] == part)["quads"]:
        for i in range(0, len(quad), 10):
            quad[i + 3:i + 6] = [round(c, 5) for c in (V(quad[i + 3:i + 6]) * .4 + V((0, 1, 0))).normalized()]
    path.write_text(json.dumps(data, separators=(",", ":")))


# ---------------------------------------------------------------- everything together
def main():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    textures()
    write_model()
    frame_to_blender((0, 0, 0))
    kit.export("worldloom_core", kit.to_blender("worldloom_core", build_core(), (0, 0, CORE_Y / 16)))
    kit.export("worldloom_threads", kit.to_blender("worldloom_threads", build_threads(), (0, 0, 0)))
    kit.export("worldknot_natura", kit.to_blender("worldknot_natura", build_knot(), (1.6, 0, .7)))
    for name, parts in gate.build().items():
        kit.export(name, kit.to_blender(name, parts, (6, 0, 0)))
    for name, part in gate.SOFT:
        soften(name, part)
    sc = bpy.context.scene
    sc.name = "Worldloom"
    sc.world = bpy.data.worlds.new("World")
    sc.world.use_nodes = True
    sc.world.node_tree.nodes["Background"].inputs[0].default_value = (.2, .22, .27, 1)
    sc.view_settings.view_transform = "Standard"
    for loc, e in (((3, -4, 5), 3.0), ((-4, -2, 1), 1.0)):
        light = bpy.data.lights.new("Sun", "SUN")
        light.energy = e
        o = bpy.data.objects.new("Sun", light)
        o.rotation_euler = (-V(loc)).to_track_quat("-Z", "Y").to_euler()
        sc.collection.objects.link(o)
    cam = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
    sc.collection.objects.link(cam)
    sc.camera = cam
    cam.location, cam.rotation_euler = (3.4, -14, 2.2), (math.pi / 2, 0, 0)
    sc.render.engine = "CYCLES"
    sc.cycles.device, sc.cycles.samples = "CPU", 24
    sc.cycles.transparent_max_bounces = 24
    sc.cycles.use_denoising = False
    bpy.context.preferences.filepaths.save_version = 0
    bpy.ops.wm.save_as_mainfile(filepath=str(HERE / "worldloom.blend"), compress=True)
    if os.environ.get("PREVIEW"):
        kit.render("/tmp/loom_block.png", (2.2, -4, 2.9), (0, 0, .75), 2.1, (640, 700))
        kit.render("/tmp/loom_knot.png", (1.9, -4, 1), (1.6, 0, .7), 1.15, (480, 480))
        kit.render("/tmp/loom_gate.png", (7.6, -9, 3.6), (6, 0, 2.3), 6.4, (900, 800))


if __name__ == "__main__":
    main()
