"""The ores of the mantle layer."""
import numpy as np

from orekit import *


def side(s):
    """0, 1 or 2 for the direction a face of a cube looks in, to give each its own drawing."""
    return int(np.argmax(np.abs(s.n[0, 0])))


def daylight(n):
    """The game's light on each side of a block, for glowing things that should not look flat."""
    return (np.abs(n) @ (0.66, 1.0, 0.82))[..., None]


def pixel(s, size=16):
    """Column and row of the pixel of a face."""
    return np.moveaxis(np.clip(s.uv * size, 0, size - 0.01).astype(int), -1, 0)


def border(s):
    """0 in the middle of a face, 1 at its edges."""
    return 2 * np.max(np.abs(s.uv - 0.5), -1)


def stamp(s, drawing, x, y):
    """Where a drawing of rows of # has a pixel, if its top left corner is at x, y."""
    column, row = pixel(s)
    mask = np.array([[c == "#" for c in line] for line in drawing])
    inside = (column >= x) & (column < x + mask.shape[1]) & (row >= y) & (row < y + mask.shape[0])
    return inside & mask[np.clip(row - y, 0, mask.shape[0] - 1), np.clip(column - x, 0, mask.shape[1] - 1)]


@ore("molybdenum")
def molybdenum(o):
    def paint(s):
        p = warp(s.p, 0.1, 4, seed=14) @ np.array(((1, 0.35, 0), (-0.35, 1, 0.35), (0, -0.35, 1)))
        _, edge, shade = cells(p, (6, 3, 6), seed=9)
        color = ramp(shade, (0, "#0a0f1e"), (0.35, "#16233f"), (0.6, "#2c4a78"), (0.8, "#6188b4"), (1, "#b4d4ee"))
        return mix("#05070d", color, smooth(edge, 0.0, 0.14))
    o.cube(paint)
    o.sound = "metal"


@ore("holmium")
def holmium(o):
    # The middles of the curls on each side, in pixels
    curls = [((3.5, 4), (12, 3), (8, 11), (15, 13), (0, 14)), ((4, 11), (10, 5), (15, 14), (1, 1)), ((12, 11), (5, 4), (2, 14), (15, 2))]

    def paint(s):
        x, y = np.moveaxis(s.uv * 16, -1, 0)
        far = np.stack([np.hypot(x - a, (y - b) * 0.85) for a, b in curls[side(s)]])
        turn = np.stack([np.arctan2(y - b, x - a) for a, b in curls[side(s)]])
        r, angle = (np.take_along_axis(v, far.argmin(0)[None], 0)[0] for v in (far, turn))
        curl = 0.5 + 0.5 * np.sin(r * 1.75 + angle)
        color = ramp(curl * (0.65 + 0.5 * noise(s.p, 3, seed=2)), (0, "#15263c"), (0.45, "#264261"), (0.75, "#3f6b90"), (1, "#86b8d6"))
        return mix(color, "#6fb0d8", 0.35 * np.abs(s.n[..., 1]))
    o.cube(paint, crisp=0.3)
    o.sound = "metal"


HEXAGONS = (["..#..", ".#.#.", "#...#", "#...#", ".#.#.", "..#.."], [".##.", "#..#", "#..#", ".##."])


@ore("andalusite")
def andalusite(o):
    places = [((1, 1, 0), (10, 3, 0), (6, 9, 1), (1, 11, 1), (11, 10, 0)), ((2, 2, 1), (9, 1, 0), (3, 8, 0), (11, 9, 1)), ((9, 1, 1), (2, 3, 0), (9, 7, 0), (4, 11, 1))]

    def paint(s):
        thread = ridges(warp(s.p, 0.12, 3, seed=3), 4, octaves=1, seed=5)
        color = ramp(thread, (0.3, "#1c0b12"), (0.7, "#3a1420"), (0.95, "#6e2a34")) * daylight(s.n)
        for x, y, kind in places[side(s)]:
            color = mix(color, ("#ff5a26", "#d8401c")[kind], stamp(s, HEXAGONS[kind], x, y))
        return color
    o.cube(paint, glow=True, crisp=0.2)
    o.swarm("hexagon", ["#ff6a2a", "#ff4418"], "#ff2a08", count=4, size=(0.06, 0.13), life=(1.6, 2.8), motion="still", p=(0.3, 0.9))
    o.light = 3


@ore("cuspidine")
def cuspidine(o):
    def paint(s):
        p = warp(s.p, 0.08, 4, seed=2)
        edge = cells(p, 2.3, seed=11)[1]
        color = ramp(fbm(s.p, 5, octaves=2, seed=1), (0.15, "#141d1c"), (0.5, "#25332f"), (0.95, "#43514a"))
        return mix(color, "#9c9468", smooth(edge, 0.075, 0.03))
    o.cube(paint, crisp=0.2)
    rng = np.random.default_rng(5)
    chips = Mesh([], [])
    for look in fan(6 * 6):
        axis = np.argmax(np.abs(look))
        at = rng.uniform(0.08, 0.92, 3)
        at[axis] = 1.006 if look[axis] > 0 else -0.006
        w, turn = rng.uniform(0.018, 0.036), rng.uniform(0, 90)
        cube = box(*(at - w), *(at + w)).turn("xyz"[axis], turn, at)
        face = cube.faces[(0, 2, 4)[axis] + (look[axis] > 0)]
        flat = cube.verts[list(face)]
        flat[:, axis] = at[axis]
        chips += Mesh(flat, [(0, 1, 2, 3)])
    o.flat(chips, "#fffbe8", glow=True)
    o.swarm("smoke", "#9a9068", "#4a5048", count=2, size=(0.4, 0.55), life=(3, 5), motion="rise", speed=0.08, p=(0.1, 0.9), strength=0.55, spin=8)
    o.swarm("square", ["#fff6d8", "#ffe9a8"], "#d8b860", count=4, size=(0.06, 0.12), life=(1, 2), motion="drift", speed=0.05, spin=40, p=(0.8, 0.9))
    o.sides("glitter", "#fff4c8", "#d8c070", p=(0.4, 0.8), strength=0.7)


@ore("ancient_bronze")
def ancient_bronze(o):
    triangles = [((4, 0), (12, 8)), ((8, 4), (0, 4)), ((4, 8), (8, 12))]

    def paint(s):
        x, y = pixel(s)
        k = side(s)
        scratch = noise(np.stack([x + y, (x - y) / 5, 0 * x + 7 * k], -1), 0.8, seed=3)
        color = ramp(scratch, (0.2, "#8a430a"), (0.5, "#b8650e"), (0.85, "#e08c1a"))
        for a, b in triangles[k]:
            u, v = (x - a) % 16, (y - b) % 16
            color = np.where(((v < 4) & (np.abs(u - 4) < 4 - v))[..., None], ramp(v, (0, "#f6e6ae"), (3, "#c0ab6a")), color)
        return mix(color, "#ffd23e", ((x + y) % 8 == 4) | ((x - y) % 8 == 4))
    o.cube(paint, crisp=0.2)
    o.swarm("smoke", "#ffb020", "#c05a04", count=3, size=(0.4, 0.6), life=(2.5, 4), motion="drift", speed=0.06, p=(0.0, 0.7), strength=0.7, spin=10)
    o.sides("sheen", "#fff0a0", "#ff9a10", p=(0.5, 0.7), strength=0.8)
    o.swarm("glow", ["#40e080", "#80f060"], "#18a050", count=3, size=(0.12, 0.2), life=(2, 3.5), motion="drift", speed=0.12, p=(0.8, 0.3))
    o.light = 3
    o.sound = "metal"


@ore("galvanite")
def galvanite(o):
    shades = np.random.default_rng(3).random((3, 4, 4, 2))
    bright = [((0, 1), (2, 2), (3, 0)), ((1, 0), (3, 1), (2, 3)), ((1, 1), (0, 3), (3, 2))]

    def paint(s):
        x, y = pixel(s)
        k, i, j, u, v = side(s), x // 4, y // 4, x % 4, y % 4
        half = np.where((i + j) % 2, u > v, u + v > 3).astype(int)
        color = ramp(0.5 * shades[k, j, i, half] + 0.5 * half, (0, "#23240f"), (0.5, "#3c3e1c"), (1, "#5c602c"))
        color = mix(color, ("#1c343a", "#4a7078")[k == 1], 0.7 * (k == 1))
        for a, b in bright[k]:
            here = (i == a) & (j == b)
            color = np.where(here[..., None], np.where(half[..., None] == 1, rgb("#e8e6ac"), rgb("#8e8e58")), color)
        return color
    o.cube(paint, crisp=0)
    o.flare("glow", "#ffe020", "#a08800", size=1.1, p=(0.0, 1.0), strength=0.35)
    o.bolts("#fffbd0", "#ffd820", count=4, reach=(0.55, 0.85), width=0.16, p=(0.6, 0.75))
    o.swarm("square", ["#f4f0a0", "#c8c860"], "#ffe030", count=5, size=(0.09, 0.14), life=(0.6, 1.4), motion="still", p=(0.4, 0.9), strength=0.8)
    o.light = 4
    o.sound = "metal"


@ore("plutonium")
def plutonium(o):
    def core(s):
        cloud = fbm(s.p, 3.5, octaves=2, seed=2)
        color = ramp(cloud, (0.25, "#f05a38"), (0.55, "#ff8660"), (0.9, "#ffc8a4"))
        return mix(color, "#e8180c", border(s) > 0.87) * (0.35 + 0.65 * daylight(s.n))
    o.cube(core, glow=True)
    o.flare("smoke", "#c01008", "#3a0202", size=1.25, p=(0.45, 1.0), strength=0.8, spin=9)
    o.flare("aura", "#ff3a20", "#e80a04", size=1.35, p=(0.5, 1.0), pulse=0.1)
    o.flare("glow", "#ff1a08", "#d00400", size=1.4, p=(0.0, 0.8), strength=0.35, pulse=0.6)
    o.bolts("#ff4a30", "#d80a04", count=8, reach=(0.55, 1.1), width=0.2, p=(0.7, 0.8), strength=0.75)
    o.disc("orbit", "#ffd0b8", "#ff3010", size=0.92, tilt=(50, 24), turn=40, p=(0.3, 0.4))
    o.light = 10


@ore("pyrite")
def pyrite(o):
    def matrix(s):
        color = ramp(fbm(s.p, 4, octaves=2, seed=3), (0.15, "#7c7a24"), (0.5, "#a8a43a"), (0.9, "#cfca62"))
        return mix(color, "#e8e4a0", border(s) > 0.87) * daylight(s.n)
    o.cube(matrix, glow=True)

    crystals = [(np.array(center), size / 2, axis, degrees) for center, size, axis, degrees in (
        ((0.42, 0.89, 0.4), 0.5, (1, 0.6, 0.3), 24), ((0.8, 0.96, 0.7), 0.24, (0.3, 1, 0.8), 40), ((0.2, 0.96, 0.82), 0.2, (1, 0, 0.6), 35),
        ((0.3, 0.6, 0.88), 0.48, (0.3, 0.4, 1), 28), ((0.78, 0.3, 0.95), 0.34, (1, 0.5, 0.7), 34), ((0.24, 0.16, 0.97), 0.24, (0.2, 1, 0.4), 42),
        ((0.88, 0.55, 0.38), 0.5, (1, 0.3, 0.4), 26), ((0.96, 0.8, 0.82), 0.24, (0.4, 1, 0.2), 38), ((0.97, 0.17, 0.74), 0.24, (1, 0.6, 0), 30),
        ((0.08, 0.6, 0.6), 0.48, (1, 0.2, 0.5), 30), ((0.05, 0.24, 0.24), 0.28, (0.6, 1, 0.2), 36),
        ((0.4, 0.4, 0.08), 0.48, (0.5, 0.2, 1), 24), ((0.78, 0.76, 0.05), 0.28, (1, 0.7, 0.2), 38), ((0.55, 0.08, 0.5), 0.48, (0.4, 1, 0.5), 30))]

    def gold(s):
        edge = np.zeros(s.p.shape[:-1], bool)
        for center, half, axis, degrees in crystals:
            axes = Mesh(np.eye(3), []).turn(axis, degrees, (0, 0, 0)).verts
            off = np.sort(half - np.abs((s.p - center) @ axes.T), -1)
            edge |= (np.abs(off[..., 0]) < 0.004) & (off[..., 1] < 0.035)
        light = s.n @ np.array((0.3, 0.85, 0.42))
        color = ramp(light, (-0.7, "#8a6204"), (-0.1, "#c89a08"), (0.35, "#eccb14"), (0.9, "#fff23c"))
        return mix(color, "#fffcb8", 0.75 * edge)
    o.mesh(join(*(box(*(c - h), *(c + h)).turn(axis, degrees, c) for c, h, axis, degrees in crystals)), gold, size=128, glow=True, crisp=0)
    o.flare("glow", "#ffb400", "#ff8a00", size=1.45, p=(0.0, 0.3), strength=0.6)
    o.flare("aura", "#ffc020", "#ff8c00", size=1.2, p=(0.7, 0.15), strength=0.7)
    o.swarm("star", "#fffbd0", "#ffd020", count=5, size=(0.25, 0.45), life=(0.8, 1.8), motion="still", p=(0.4, 1.0))
    o.swarm("square", ["#ffc81a", "#e09a10"], "#ff9a00", count=5, size=(0.05, 0.12), life=(2, 3.5), motion="drift", speed=0.14, spin=50, p=(0.5, 0.5))
    o.light = 9
    o.sound = "metal"


@ore("antimony")
def antimony(o):
    def metal(s):
        n = fbm(warp(s.p, 0.14, 4, seed=1), (5, 4, 5), octaves=2, seed=3)
        color = ramp(n, (0.15, "#3e5580"), (0.45, "#6583b0"), (0.7, "#93aed0"), (0.95, "#d6e6f6"))
        return mix(color, "#ffffff", 0.45 * s.n[..., 1])
    o.cube(metal)

    corner = []
    for along, out, height, w in ((0, 0.03, 1.2, 0.033), (0.075, 0.0, 1.06, 0.03), (-0.07, 0.01, 1.02, 0.032), (0.03, 0.07, 0.86, 0.03), (-0.045, 0.08, 0.7, 0.028),
                                  (0.125, 0.0, 0.78, 0.028), (-0.125, 0.0, 0.62, 0.03), (0.08, 0.06, 0.52, 0.026), (0.0, 0.11, 0.42, 0.024)):
        corner.append(box(along - w, 0.18, out - w - 0.06, along + w, 0.12 + height, out + w - 0.06).turn("x", 14, (0, 0.2, 0)))
    corner = join(*corner)
    columns = join(*(corner.turn("y", 45 + 90 * k, (0, 0, 0)).move(x, 0, z) for k, (x, z) in enumerate(((1, 1), (1, 0), (0, 0), (0, 1)))))

    def crystal(s):
        color = ramp(s.p[..., 1], (0.1, "#4a70ac"), (0.7, "#90b6e2"), (1.2, "#f0f8ff"))
        return mix(color, "#ffffff", smooth(s.n[..., 1], 0.8, 0.95))
    o.mesh(columns, crystal, size=128, shade=0.55, near=unit_cube())
    o.flare("smoke", "#7e9cc8", "#24385c", size=1.35, at=(0, 0.1, 0), p=(0.25, 0.9), strength=0.6, spin=-5)
    o.flare("glow", "#4a86ff", "#2850d0", size=1.3, at=(0, 0.35, 0), p=(0.0, 0.3), strength=0.5)
    o.sides("sheen", "#e8f4ff", "#6aa0ff", p=(0.4, 0.6), strength=0.8)
    o.swarm("star", "#ffffff", "#7ab4ff", count=6, size=(0.14, 0.28), life=(1, 2.2), motion="still", p=(0.5, 1.0))
    o.swarm("smoke", ["#b8cce8", "#8aa4cc"], "#2c4470", count=4, size=(0.25, 0.45), life=(2.5, 4.5), motion="rise", speed=0.16, area="top", p=(0.05, 1.0), strength=0.7, spin=15)
    o.light = 5
    o.sound = "amethyst"


@ore("glaucodot")
def glaucodot(o):
    def stone(s):
        p = warp(s.p, 0.1, 6, seed=2) @ np.array(((1, 0.5, 0), (-0.5, 1, 0.5), (0, -0.5, 1)))
        n = fbm(p, (8, 4, 8), octaves=2, seed=4) + 0.15 * s.n[..., 1]
        return ramp(n, (0.2, "#1a2636"), (0.42, "#43586f"), (0.65, "#7d97b2"), (0.95, "#e6f0fa"))

    def chunk(s):
        return ramp(fbm(s.p, 7, octaves=2, seed=7), (0.15, "#20262f"), (0.5, "#555f6e"), (0.9, "#b4c0cc"))
    o.cube(stone)
    lumps = (((0.98, 0.98, 0.26), 0.25), ((0.74, 1.04, 0.2), 0.17), ((0.68, 0.0, 0.98), 0.25), ((0.94, 0.04, 0.84), 0.22), ((0.03, 0.72, 0.96), 0.17),
             ((0.0, 0.3, 0.1), 0.27), ((0.22, 0.14, 0.0), 0.2), ((0.55, 0.92, 0.0), 0.16))
    rocks = join(*(rock(center, size, i + 1, rough=0.22) for i, (center, size) in enumerate(lumps)))
    o.mesh(rocks, chunk, size=64, shade=0.75, near=unit_cube())
    o.flare("smoke", "#4a5a70", "#0c1118", size=1.3, p=(0.75, 0.8), strength=0.7, spin=4)
    o.sides("glitter", "#e0f0ff", "#6ab0ff", p=(0.8, 0.5))
    o.sides("sheen", "#c0dcff", "#4a80c0", p=(0.7, 0.4), strength=0.5)
    o.swarm("smoke", ["#5a6a80", "#38465a"], "#10161f", count=4, size=(0.25, 0.4), life=(3, 5), motion="orbit", speed=0.25, p=(0.5, 0.9), strength=0.7)
    o.swarm("spark", ["#e8f4ff", "#9ac8ff"], "#4a90e0", count=9, size=(0.025, 0.05), life=(2, 4), motion="orbit", speed=0.35, p=(0.3, 0.3))
    o.sound = "deepslate"


@ore("solid_bromine")
def solid_bromine(o):
    def rim(s, size):
        """How many pixels it is to the closest edge of a piece of glass, and whether it lies on a slanted shine."""
        x, y = np.array(pixel(s, size)) % 16
        return np.min((x, 15 - x, y, 15 - y), 0), np.isin(x + y, (9, 10, 11, 14))

    def outer(s):
        edge, shine = rim(s, 48)
        color = mix(mix("#7a3218", "#b45a34", shine), "#e8875a", edge == 1)
        color = mix(color, "#d88a78", 0.45 * np.abs(s.n[..., 1])) * (0.4 + 0.6 * daylight(s.n))
        return alpha(color, np.choose(np.minimum(edge, 2), (0, 0.85, 0.6)))

    def inner(s):
        edge, _ = rim(s, 16)
        return alpha(mix("#a04a1a", "#f08a40", edge < 1), np.where(edge < 1, 0.35, 0.08))
    panes = Mesh([], [])
    for k in range(27):
        cell = np.array((k // 9, k // 3 % 3, k % 3))
        cube = box(*(cell / 3 + 0.014), *(cell / 3 + 0.319))
        for f in cube.faces:
            face = Mesh(cube.verts[list(f)], [(0, 1, 2, 3)])
            if (cell != 1).any() and np.abs(face.verts.mean(0) - 0.5).max() < 0.48:
                panes += face
    o.mesh(orb(radius=0.13, segments=12, rings=8), lambda s: ramp(noise(s.p, 12, seed=2), (0.2, "#ffb820"), (0.8, "#ffee80")), size=32, glow=True)
    o.picture(panes, inner, size=16, glow=True)
    o.cube(outer, 0.005, 0.995, size=48, glow=True, crisp=0)
    o.flare("glow", "#ff9a20", "#e05004", size=1.15, p=(0.0, 0.3), strength=0.7)
    o.flare("smoke", "#ffa830", "#a03c04", size=0.7, p=(0.0, 0.8), spin=14)
    o.flare("rays", "#ffc040", "#ff8010", size=0.95, p=(0.1, 0.3), spin=-6, strength=0.7)
    o.flare("glow", "#ffd428", "#ff9a08", size=0.6, p=(1.0, 0.2), pulse=0.5)
    o.swarm("glow", ["#ffb830", "#ff9a20", "#ffd050"], "#ff7a08", count=14, size=(0.14, 0.28), life=(2.5, 4.5), motion="drift", speed=0.06, area="inside", p=(0.8, 0.4))
    o.light = 12
    o.sound = "glass"


def slab(low, high, size, seed, rough):
    """A square plate with broken edges. The corners stay sharp when rough is small."""
    rng = np.random.default_rng(seed)
    edge = [(-1, -1), (-0.4, -1), (0.3, -1), (1, -1), (1, -0.3), (1, 0.4), (1, 1), (0.4, 1), (-0.3, 1), (-1, 1), (-1, 0.4), (-1, -0.4)]
    verts = []
    for y in (low, high):
        for x, z in edge:
            r = size / 2 * (1 - rough * rng.random())
            verts.append((0.5 + x * r, y + (rng.random() - 0.5) * rough * 0.12, 0.5 + z * r))
    n = len(edge)
    verts += [(0.5, low, 0.5), (0.5, high, 0.5)]
    faces = [((i + 1) % n, i, n + i, n + (i + 1) % n) for i in range(n)]
    faces += [(i, (i + 1) % n, 2 * n) for i in range(n)] + [(n + (i + 1) % n, n + i, 2 * n + 1) for i in range(n)]
    return outward(Mesh(verts, faces))


@ore("rusticog")
def rusticog(o):
    slabs = join(
        slab(0.81, 1.0, 1.0, 1, 0.03), slab(0.6, 0.74, 1.12, 2, 0.2).turn("y", 13), slab(0.41, 0.6, 0.98, 3, 0.08).turn("y", -6),
        slab(0.2, 0.33, 1.12, 4, 0.22).turn("y", 18), slab(0.0, 0.13, 0.94, 5, 0.08).turn("y", -4))

    def rust(s):
        n = fbm(warp(s.p, 0.08, 5, seed=1), 5, octaves=2, seed=3)
        color = ramp(n, (0.15, "#b8482a"), (0.4, "#e07c4c"), (0.62, "#fcab78"), (0.9, "#ffdcb4"))
        return mix(color, "#7a2214", 0.9 * smooth(fbm(s.p, 6, octaves=2, seed=9), 0.57, 0.64))
    o.mesh(slabs, rust, size=96, shade=0.4)
    o.flat(box(0.09, 0.04, 0.09, 0.91, 0.95, 0.91), "#c01c06", glow=True)
    o.sides("plasma", "#ffb040", "#ff2a04", half=0.42, p=(0.5, 0.0))
    o.flare("smoke", "#4a0c02", "#140201", size=1.5, at=(0, 0.25, 0), p=(0.7, 0.8), strength=0.6, spin=5)
    o.flare("glow", "#ff3a08", "#c01002", size=1.6, at=(0, 0.2, 0), p=(0.0, 0.6), strength=0.4)
    o.flare("aura", "#ff6a18", "#e01c02", size=1.3, p=(0.55, 1.0))
    o.swarm("smoke", ["#ff5a14", "#e02c06"], "#7a0c02", count=6, size=(0.35, 0.65), life=(1.8, 3.2), motion="rise", speed=0.3, area="top", p=(0.0, 1.0), spin=25)
    o.swarm("flame", ["#ffa030", "#ff7a18"], "#e01c02", count=4, size=(0.35, 0.65), life=(1.2, 2.4), motion="rise", speed=0.1, area="top", p=(0.2, 0.8))
    o.swarm("spark", ["#ffb050", "#ff6a20"], "#ff2a04", count=10, size=(0.04, 0.08), life=(1.5, 3), motion="rise", speed=0.4, p=(0.4, 0.4))
    o.light = 13
    o.sound = "netherite"


@ore("vanadinite")
def vanadinite(o):
    def glass(s):
        x, y = pixel(s)
        edge = np.min((x, 15 - x, y, 15 - y), 0)
        color = mix(mix("#c0060a", "#8a0206", np.clip(edge / 5, 0, 1)), "#ff3428", edge == 0) * daylight(s.n)
        return alpha(color, np.where(edge == 0, 0.85, np.where(edge < 3, 0.5, 0.34)))
    o.mesh(orb(radius=0.1, segments=12, rings=8), lambda s: mix("#ff2a1c", "#ff8a6c", noise(s.p, 14)), size=32, glow=True)
    # After what is inside, which it would hide otherwise. A little smaller than the block, so that its far sides don't flicker with the rock behind them
    o.cube(glass, 0.003, 0.997, glow=True, inside=True)
    o.flare("smoke", "#7a0204", "#1c0002", size=1.35, p=(0.5, 0.8), strength=0.7, spin=6)
    o.flare("rays", "#ff1410", "#a00004", size=1.6, p=(0.35, 0.7), pulse=0.15)
    o.flare("orb", "#b00206", "#ff2018", size=0.56, p=(1.0, 0.25))
    o.disc("ring", "#ff2a1c", "#ff5a3c", size=0.5, tilt=(74, 22), turn=30, p=(0.8, 0.7), hide=0)
    o.disc("orbit", "#ff8a6a", "#ff1408", size=0.8, tilt=(28, -20), turn=-35, p=(0.5, 0.3), hide=0)
    o.flare("star", "#ff9a7a", "#ff1008", size=0.7, p=(0.8, 0.0), pulse=0.5)
    o.bolts("#ff5a40", "#ff0c08", count=3, reach=(0.35, 1.0), width=0.2, p=(0.5, 0.5), strength=0.8)
    o.swarm("spark", ["#ff4a34", "#ff1c14"], "#ff0804", count=12, size=(0.05, 0.09), life=(0.7, 1.4), motion="out", speed=0.9, area="center", p=(0.4, 1.0), stretch=5)
    o.swarm("square", ["#d80a0c", "#ff241c"], "#ff0804", count=8, size=(0.04, 0.1), life=(2, 3.5), motion="out", speed=0.18, spin=50, p=(0.5, 0.6))
    o.light = 14
    o.sound = "glass"


@ore("alternium")
def alternium(o):
    points = np.concatenate([0.48 * np.concatenate([np.eye(3), -np.eye(3)]), 0.42 / 3 ** 0.5 * np.array([(x, y, z) for x in (-1, 1) for y in (-1, 1) for z in (-1, 1)])])

    def star(s):
        light = 0.5 + 0.5 * s.n @ np.array((0.3, 0.85, 0.42)) - 0.5 * np.linalg.norm(s.p - 0.5, axis=-1)
        return ramp(light, (0, "#8a08d8"), (0.3, "#d020f8"), (0.55, "#ff58ff"), (0.8, "#ffc0ff"))
    o.mesh(join(*(spike((0.5, 0.5, 0.5), 0.5 + d, 0.17, 4) for d in points)), star, size=64, glow=True)

    def shell(s):
        x, y = pixel(s)
        edge = np.min((x, 15 - x, y, 15 - y), 0)
        color = mix("#5010f0", mix("#8a18f8", "#a838ff", (x + y) % 11 < 3), edge > 1)
        return alpha(mix(color, "#5a48ff", edge == 0) * (0.5 + 0.5 * daylight(s.n)), np.where(edge == 0, 1, np.where(edge == 1, 0.85, 0.67)))
    o.cube(shell, glow=True, share="all", crisp=0)
    o.flare("smoke", "#8a0a50", "#200020", size=1.6, p=(0.6, 0.4), strength=0.75, spin=4)
    o.flare("glow", "#3a10ff", "#2404e0", size=1.6, p=(0.0, 0.2), pulse=0.2)
    o.flare("rays", "#5a30ff", "#2a08ff", size=1.6, p=(0.42, 0.75), spin=4)
    o.flare("rays", "#8a30ff", "#3008ff", size=1.35, p=(0.45, 0.4), spin=-7, pulse=0.4)
    o.flare("aura", "#7a40ff", "#3a08ff", size=1.1, p=(0.4, 0.4), strength=0.8)
    o.flare("star", "#ff80ff", "#d010ff", size=0.75, p=(0.6, 0.0), pulse=0.5, strength=0.7)
    o.sides("glitter", "#ff80ff", "#7a60ff", p=(0.1, 0.5), strength=0.6)
    o.disc("orbit", "#ff90ff", "#6a20ff", size=1.15, tilt=(24, -16), turn=16, p=(0.6, 0.4))
    o.disc("orbit", "#a0a0ff", "#3a10ff", size=1.0, tilt=(70, 30), turn=-22, p=(0.7, 0.2))
    o.swarm("star", ["#ff9aff", "#b0a0ff"], "#6a20ff", count=8, size=(0.16, 0.32), life=(1, 2.2), motion="out", speed=0.25, p=(0.4, 1.0))
    o.swarm("spark", ["#c890ff", "#ff70ff"], "#4a10ff", count=14, size=(0.03, 0.06), life=(1.5, 3), motion="orbit", speed=0.7, p=(0.4, 0.5))
    o.light = 15
    o.sound = "amethyst"


def fan(count):
    """Directions spread evenly over a sphere."""
    k = np.arange(count) + 0.5
    y, a = 1 - 2 * k / count, k * 2.39996
    r = np.sqrt(1 - y * y)
    return np.stack([r * np.cos(a), y, r * np.sin(a)], -1)


@ore("viverra")
def viverra(o):
    # The tail lies in a plane that leans a little, so that it isn't only a line from any side of the block
    ball, lean = np.array((0.08, -0.08, 0.0)), np.radians((72, 45))
    tail = np.array((-np.sin(lean[0]) * np.sin(lean[1]), np.sin(lean[0]) * np.cos(lean[1]), -np.cos(lean[0])))

    def shell(s):
        return ramp(ridges(s.p, 3, octaves=1, seed=4), (0.5, "#0c0805"), (0.8, "#2a1a0a"), (0.95, "#a06414"))
    o.mesh(orb(ball + 0.5, 0.38, 20, 12), shell, size=64, glow=True)
    o.flare("smoke", "#1a120c", "#040302", size=1.4, p=(1.0, 0.7), spin=5)
    o.swarm("smoke", ["#1a120a", "#5a380c"], "#040302", count=10, size=(0.25, 0.45), life=(2, 4), motion="drift", speed=0.2, p=(1.0, 1.0), spin=20)
    o.flare("smoke", "#4a2c08", "#050302", size=0.65, at=ball + 0.7 * tail, p=(1.0, 0.9))
    for look, hot, cold, p in (("flame", "#2a1808", "#040201", (1.0, 1.0)), ("beam", "#f09a20", "#7a3e04", (0.7, 0.35)), ("flame", "#ffb838", "#5a3006", (0.3, 1.0))):
        o.disc(look, hot, cold, size=0.88, at=ball + 1.2 * tail, tilt=np.degrees(lean), p=p, hide=0)
    o.flare("orb", "#3a2004", "#e09418", size=0.55, at=ball, p=(1.0, 0.95))
    o.flare("smoke", "#ffc030", "#d07a0c", size=0.38, at=ball, p=(1.0, 1.0), spin=-15, pulse=0.4)
    o.flare("smoke", "#e8961c", "#0a0502", size=0.4, at=ball + 0.5 * tail, p=(1.0, 1.0), spin=12)
    o.flare("smoke", "#050301", "#000000", size=0.23, at=ball, p=(1.0, 1.0), spin=30)
    o.disc("orbit", "#ffd060", "#a06008", size=0.9, at=ball, tilt=(50, -25), turn=-20, p=(0.5, 0.3), hide=0)
    o.swarm("spark", ["#ffc850", "#ffa020"], "#a05008", count=16, size=(0.03, 0.06), life=(1.5, 3), motion="orbit", speed=0.6, p=(0.4, 0.5))
    o.light = 11
    o.sound = "netherite"
