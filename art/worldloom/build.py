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
sys.path.insert(0, str(HERE.parent))
import bpy
import build_prism as kit
from build_prism import Part, V, TAU, mix
from mathutils import Matrix

ASSETS = HERE.parent.parent / "src/client/resources/assets/rex"
TEXTURES = ASSETS / "textures/block/worldloom"
rng = np.random.default_rng(5)

# The colours of the six threads, the same as in the screen: clockwise from the back
THREADS = [(255, 74, 74), (255, 163, 58), (255, 226, 74), (91, 215, 91), (74, 168, 255), (180, 92, 255)]
GEMS = [(8, 2.5), (12.76, 5.25), (12.76, 10.75), (8, 13.5), (3.24, 10.75), (3.24, 5.25)]
PEGS = [6.4, 9.6, 11.2, 8.0, 4.8, 3.6]
WHITE, GOLD, GOLD_LIGHT, GOLD_DARK = (255, 255, 255), (217, 160, 58), (247, 215, 116), (138, 90, 28)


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
class Crisp(Part):
    """A part in which faces of the same direction have exactly the same shade."""
    def __init__(self, name, layer, **options):
        super().__init__(name, layer, **options)
        self.rng.uniform = lambda low, high: 0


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
    for (x, y, z), color in blocks.items():
        middle = V((x, y - .8, z)) * size
        for axis in range(3):
            for sign in (1, -1):
                out, a, b = V(), V(), V()
                out[axis], a[(axis + 1) % 3], b[(axis + 2) % 3] = sign, 1, 1
                if (x + int(out.x), y + int(out.y), z + int(out.z)) not in blocks:
                    part.face([middle + (out + a * i + b * j) * size / 2 for i, j in ((1, 1), (-1, 1), (-1, -1), (1, -1))], color, middle)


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


# ---------------------------------------------------------------- the gate: roots of the World Tree that climb into an arch
LEAF, LEAF_DARK, LEAF_LIGHT = (108, 198, 68), (52, 122, 44), (168, 236, 108)
BLOSSOM, BLOSSOM_LIGHT, BLOSSOM_DARK = (255, 172, 214), (255, 222, 239), (238, 128, 190)


def flower(part, glow, centre, size, facing, turn=0.0):
    """Five petals round a gold bud."""
    q = facing.to_track_quat("Z", "Y")
    centre = V(centre)
    for k in range(5):
        a = TAU * k / 5 + turn
        out, along = V((math.cos(a), math.sin(a), 0)), V((-math.sin(a), math.cos(a), 0))
        inner, tip = out * size * .16, out * size + V((0, 0, size * .22))
        left, right = out * size * .62 + along * size * .4 + V((0, 0, size * .16)), out * size * .62 - along * size * .4 + V((0, 0, size * .16))
        points = [centre + q @ p for p in (inner, right, tip, left)]
        for side in (1, -1):
            part.face(points, [mix(BLOSSOM_DARK, BLOSSOM, .4), BLOSSOM, BLOSSOM_LIGHT, BLOSSOM], centre - facing * side * 9)
    part.ico(size * .24, GOLD_LIGHT, centre + facing * size * .1)
    glow.ico(size * .13, (255, 240, 170), centre + facing * size * .28)


RADIUS, LEG = 1.24, 1.62
ARC = LEG + RADIUS * math.pi / 2
BARK, BARK_LIGHT, BARK_DARK = (196, 170, 128), (232, 212, 170), (128, 100, 70)


def arch(s, side):
    """A point of the arch, s blocks from the ground on that side, and the direction out of it."""
    if s <= LEG:
        return V((side * RADIUS, s, 0)), V((side, 0, 0))
    a = (s - LEG) / RADIUS
    out = V((side * math.cos(a), math.sin(a), 0))
    return V((0, LEG, 0)) + out * RADIUS, out


def grow_order(part):
    """Sorts the faces from the ground up, so that the game can let the gate grow by drawing the first ones."""
    def height(f):
        p = sum((part.v[i] for i in f), V()) / len(f)
        return LEG + math.atan2(p.y - LEG, abs(p.x)) * RADIUS if p.y > LEG else p.y
    order = sorted(range(len(part.f)), key=lambda i: height(part.f[i]))
    part.f, part.c = [part.f[i] for i in order], [part.c[i] for i in order]
    return part


def build_gate():
    wood, crown, gold = Part("roots", "solid", seed=11), Part("crown", "solid", seed=12), Part("gold", "solid", seed=13)
    glow, shine = Part("lights", "glow"), Part("halo", "translucent")
    r = np.random.default_rng(9)
    for side in (1, -1):
        for strand in range(4):
            points, radii = [], []
            steps = 46
            for i in range(steps + 1):
                s = -.12 + (ARC + .1 + .12) * i / steps
                p, out = arch(max(s, 0), side)
                if s < 0:
                    p.y = s
                turn = TAU * strand / 4 + s * 2.1 * side
                foot = max(0, 1 - max(s, 0) / .7) ** 2
                spread = .1 + .1 * foot
                points.append(p + out * math.cos(turn) * spread + V((0, 0, 1)) * math.sin(turn) * spread * 1.25)
                radii.append((.105 - .035 * i / steps + .03 * foot) * (1 + .12 * math.sin(i * 1.7 + strand * 2)))
            shades = ((BARK, BARK_DARK), (BARK_LIGHT, BARK), (BARK, BARK_LIGHT), (BARK_DARK, BARK))[strand]
            wood.tube(points, radii, 6, lambda i, j, c=shades: c[0] if (i * 7 + j * 3) % 5 else c[1])
        # Roots that hold on to the ground
        for k, (dx, dz) in enumerate(((.2, .75), (.24, -.7), (-.22, .55), (-.18, -.6), (.26, .15))):
            start = V((side * RADIUS, .42, 0))
            end = V((side * (RADIUS + dx), -.05, dz))
            bend = start.lerp(end, .55) + V((0, .13, 0))
            curve = [start * (1 - t) ** 2 + bend * 2 * t * (1 - t) + end * t * t for t in np.linspace(0, 1, 8)]
            wood.tube(curve, [.1 - .075 * i / 7 for i in range(8)], 5, lambda i, j: BARK if (i + j) % 3 else BARK_DARK)
        # Gold bands with a gem in the colour of each thread
        for band, s in enumerate((.95, LEG + .3, LEG + 1.05)):
            p, out = arch(s, side)
            along = V((0, 1, 0)) if s <= LEG else V((-out.y * side, abs(out.x), 0))
            m = Matrix((out, along, out.cross(along))).transposed()
            gold.torus(.235, .045, 10, 5, lambda i, j: GOLD_LIGHT if j in (0, 1) else GOLD if j < 4 else GOLD_DARK, m, p)
            color = THREADS[band if side < 0 else 3 + band]
            for face in (1, -1):
                spot = p + V((0, 0, .265 * face))
                gold.gem(spot, .1, .1, 4, GOLD)
                glow.gem(spot + V((0, 0, .045 * face)), .075, .065, 6, lambda i, j, c=color: mix(c, WHITE, .45 if j % 2 else .1))
                shine.gem(spot + V((0, 0, .045 * face)), .14, .12, 6, color + (60,))
        # Leaves on the legs
        for i in range(26):
            s = .5 + (ARC - .9) * i / 26 + r.uniform(-.05, .05)
            p, out = arch(s, side)
            turn = r.uniform(0, TAU)
            away = (out * math.cos(turn) + V((0, 0, 1)) * math.sin(turn)).normalized()
            up = (V((0, 1, 0)) + away * .6 + V(tuple(r.uniform(-.3, .3, 3)))).normalized()
            across = up.cross(away).normalized()
            size = r.uniform(.1, .17)
            base = p + away * .17
            tip = base + up * size * 1.5 + away * size * .5
            mid = base + up * size * .7 + away * size * .45
            green = (LEAF, LEAF_LIGHT, LEAF_DARK)[i % 3]
            for flip in (1, -1):
                crown.face([base, mid + across * size * .45, tip, mid - across * size * .45], [mix(green, LEAF_DARK, .5), green, mix(green, LEAF_LIGHT, .6), green], base - away * flip * 9)
    # The crown of blossoms, as on the World Tree
    for i in range(64):
        a = math.radians(90 + (i - 31.5) / 31.5 * 60) + r.uniform(-.03, .03)
        high = math.cos(a - math.pi / 2) ** 2
        out = V((math.cos(a), math.sin(a), 0))
        distance = RADIUS + r.uniform(.05, .2 + .16 * high)
        p = V((0, LEG, 0)) + out * distance + V((0, 0, r.uniform(-.24, .24)))
        size = r.uniform(.085, .13) + .045 * high
        tone = (BLOSSOM, BLOSSOM_LIGHT, BLOSSOM_DARK, (216, 158, 246))[int(r.choice(4, p=(.45, .3, .15, .1)))]
        crown.ico(size, lambda p, tone=tone, size=size: mix(mix(tone, BLOSSOM_DARK, .35), BLOSSOM_LIGHT, max(0, min(1, .5 + .5 * p.y / size))), p, squash=.8)
    for i in range(9):
        a = math.radians(38 + 104 * i / 8)
        for face in (1, -1):
            out = V((math.cos(a), math.sin(a), 0))
            flower(crown, glow, V((0, LEG, 0)) + out * (RADIUS + r.uniform(0, .14)) + V((0, 0, face * r.uniform(.27, .33))), r.uniform(.1, .14), V((0, 0, face)), r.uniform(0, 1))
    # The heart of the arch hangs in the middle of the crown
    heart = V((0, LEG + RADIUS + .02, 0))
    for face in (1, -1):
        gold.gem(heart + V((0, 0, .32 * face)), .24, .17, 4, lambda i, j: GOLD_LIGHT if j % 2 else GOLD)
        glow.gem(heart + V((0, 0, .39 * face)), .17, .12, 4, lambda i, j: (150, 255, 110) if j % 2 else (226, 255, 200))
        shine.gem(heart + V((0, 0, .39 * face)), .3, .24, 4, (108, 230, 80, 60))
    return [grow_order(p) for p in (wood, crown, gold, glow, shine)]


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
    kit.export("world_gate_natura", kit.to_blender("world_gate_natura", build_gate(), (4.6, 0, 0)))
    soften("world_gate_natura", "crown")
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
    cam.location, cam.rotation_euler = (2.6, -9, 1.6), (math.pi / 2, 0, 0)
    sc.render.engine = "CYCLES"
    sc.cycles.device, sc.cycles.samples = "CPU", 24
    sc.cycles.transparent_max_bounces = 24
    sc.cycles.use_denoising = False
    bpy.context.preferences.filepaths.save_version = 0
    bpy.ops.wm.save_as_mainfile(filepath=str(HERE / "worldloom.blend"), compress=True)
    if os.environ.get("PREVIEW"):
        kit.render("/tmp/loom_block.png", (2.2, -4, 2.9), (0, 0, .75), 2.1, (640, 700))
        kit.render("/tmp/loom_knot.png", (1.9, -4, 1), (1.6, 0, .7), 1.15, (480, 480))
        kit.render("/tmp/loom_gate.png", (6.2, -6, 2.6), (4.6, 0, 1.55), 3.9, (800, 800))


if __name__ == "__main__":
    main()
