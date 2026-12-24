"""The ores of the core layer."""
import numpy as np

from orekit import *


def side(s):
    """0, 1 or 2 for the axis that a face of a cube looks along, to give each its own pattern."""
    return int(np.argmax(np.abs(s.n.reshape(-1, 3)[0])))


def tone(s):
    """Glowing cubes get no shadows from the game, so their sides are painted a little darker than their top."""
    return (0.78, 1.0, 0.9)[side(s)]


def grid(s):
    """The column and the row of each pixel, 0 to 15."""
    return np.floor(s.uv[..., 0] * 16).astype(int), np.floor(s.uv[..., 1] * 16).astype(int)


def snapped(s):
    """The same surface with each pixel painted by its middle, for edges without colours in between."""
    k = s.uv.shape[0] // 16
    return Surface(*(a[k // 2::k, k // 2::k].repeat(k, 0).repeat(k, 1) for a in (s.p, s.n, s.uv)), s.t)


def border(s):
    """1 on the pixels of the upper and left edge of a face, -1 on those of the lower and right one."""
    x, y = grid(s)
    return np.where((x == 15) | (y == 15), -1.0, np.where((x == 0) | (y == 0), 1.0, 0.0))


def relief(height, p, light=(-0.6, 0.7, 0.4), step=0.03):
    """How much the bumps of a height function face the light: about -1 to 1."""
    return (height(p) - height(p + step * np.array(light))) / step


def chunks(p, scale, seed):
    """Angular lumps, lit from one side: (0 in the cracks to 1, how much it faces the light, a random number for each lump)."""
    _, edge, number = cells(p, scale, seed)
    lit = relief(lambda q: -cells(q, scale, seed)[0], p, step=0.05) / np.mean(scale)
    return smooth(edge, 0.04, 0.16), lit, number


def plates(s, count, seed):
    """Lumps with cracks of one pixel between them: (where the cracks are, which upper left edges catch the light, a random number for each lump)."""
    rng = np.random.default_rng(seed + side(s))
    middle = rng.random((count, 2)) * 16
    apart = np.abs(np.stack(np.meshgrid(np.arange(16), np.arange(16)), -1)[:, :, None] + 0.5 - middle)
    owner = np.hypot(*np.moveaxis(np.minimum(apart, 16 - apart), -1, 0)).argmin(-1)
    crack = (owner != np.roll(owner, -1, 0)) | (owner != np.roll(owner, -1, 1))
    lit = ~crack & (np.roll(crack, 1, 0) | np.roll(crack, 1, 1))
    x, y = grid(s)
    return crack[y, x], lit[y, x], rng.random(count)[owner][y, x]


def facets(s, n, seed, crooked=0.0):
    """A random number for each triangle of a net that ends straight at the borders of a face."""
    uv = snapped(s).uv
    rng = np.random.default_rng(seed + side(s))
    corner = np.stack(np.meshgrid(np.arange(n + 1), np.arange(n + 1)), -1) / n
    corner[1:-1, 1:-1] += (rng.random((n - 1, n - 1, 2)) - 0.5) * crooked / n
    shade = np.zeros(uv.shape[:2])
    for i in range(n):
        for j in range(n):
            a, b, c, d = corner[i, j], corner[i, j + 1], corner[i + 1, j + 1], corner[i + 1, j]
            triangles = ((a, b, c), (a, c, d)) if rng.random() < 0.5 else ((a, b, d), (b, c, d))
            for x, y, z in triangles:
                inside = np.ones(uv.shape[:2], bool)
                for start, end in ((x, y), (y, z), (z, x)):
                    along, to = end - start, uv - start
                    inside &= along[0] * to[..., 1] - along[1] * to[..., 0] >= -1e-9
                shade[inside] = rng.random()
    return shade


def shards(count, seed, reach):
    """Flat triangles that float around the block at all angles, seen from both sides."""
    rng = np.random.default_rng(seed)
    total = []
    for _ in range(count):
        size = rng.uniform(0.05, 0.2)
        p = rng.random(3)
        axis = rng.integers(3)
        p[axis] = 0.5 + rng.choice((-1, 1)) * (0.5 + size + rng.uniform(0.02, reach))
        corners = np.array([(0, size, 0), (-size * 0.6, -size * 0.7, 0), (size * rng.uniform(0.1, 0.7), -size * 0.5, 0)])
        mesh = Mesh(np.concatenate([corners, corners]) + p, [(0, 1, 2), (5, 4, 3)])
        total.append(mesh.turn(rng.normal(size=3), rng.uniform(0, 360), p))
    return join(*total)


def on_all_faces(mesh):
    """Copies what lies on top of the block to its six faces."""
    return join(mesh, mesh.turn("x", 180), *(mesh.turn("x", 90).turn("y", a) for a in (0, 90, 180, 270)))


@ore("nickel")
def nickel(o):
    def paint(s):
        x, y = grid(s)
        band = np.array((0, 2, 2, 1, 3, 3, 0, 2, 2, 1, 3, 3, 1, 2, 0, 0))[y] * 0.13
        streak = np.random.default_rng(side(s) + 5).random((16, 8))[y, (x + 3 * y) // 4 % 8]
        shine = np.isin((x + y) % 16, (4, 5, 6, 8))
        value = 0.24 + band + 0.2 * (streak - 0.5) + 0.2 * shine
        value = np.where(border(s) > 0, 0.95, np.where(border(s) < 0, 0.0, np.clip(value, 0.12, 0.85)))
        return ramp(value, (0, "#3c566f"), (0.3, "#5a7c9a"), (0.6, "#7fa3c2"), (1, "#c9e0f2"))
    o.cube(paint, colors=6, crisp=0)
    o.sound = "metal"


@ore("sulfur")
def sulfur(o):
    def paint(s):
        crack, lit, number = plates(s, 6, 8)
        value = np.where(crack, 0.1, np.where(lit, 0.95, 0.5 + 0.25 * number + 0.4 * (noise(snapped(s).p, 7, seed=4) - 0.5)))
        return ramp(value, (0, "#8f921e"), (0.35, "#bcbc2c"), (0.7, "#e0de4a"), (1, "#f8f690"))
    o.cube(paint, colors=6, crisp=0)


def worms(count, seed):
    """Short crooked lines on a face of 16 pixels, which go on at the opposite side: 1 on them, -1 on the shadow below."""
    rng = np.random.default_rng(seed)
    field = np.zeros((16, 16))
    for _ in range(count):
        x, y = rng.integers(16, size=2)
        dx, dy = ((1, 0), (0, 1), (1, 1), (1, -1))[rng.integers(4)]
        for _ in range(rng.integers(4, 8)):
            field[y % 16, x % 16] = 1
            if field[(y + 1) % 16, x % 16] == 0:
                field[(y + 1) % 16, x % 16] = -1
            bend = rng.integers(4)
            x, y = x + (dx if bend != 1 else 0), y + (dy if bend != 2 else 0)
            if bend == 0:
                y += 1 if dy == 0 else 0
                x += 1 if dx == 0 else 0
    return field


@ore("manganese")
def manganese(o):
    def paint(s):
        x, y = grid(s)
        line = worms(13, 4 + side(s))[y, x]
        patch = noise(snapped(s).p, 4, seed=6)
        value = 0.36 + 0.3 * (patch - 0.5) + np.where(line > 0, 0.22 + 0.5 * noise(snapped(s).p, 5, seed=9), line * 0.2)
        return ramp(value, (0.08, "#141c32"), (0.36, "#2b3c60"), (0.7, "#5d7eb0"), (0.95, "#a8c8ea"))
    o.cube(paint, colors=6, crisp=0)
    o.sound = "deepslate"


def tumbling_blocks(s, seed):
    """Small cubes seen from their corner that fill a face: (which of their sides: 0 left, 1 top, 2 right, a random number for each side)."""
    x, y = np.moveaxis(snapped(s).uv, -1, 0) * 16
    face, number = np.zeros(x.shape, int), np.zeros(x.shape)
    kinds = np.random.default_rng(seed).random((4, 4, 3))
    for row in range(-1, 5):
        for column in range(-1, 5):
            across, down = x - 4 * column - 2 * (row % 2), y - 4 * row
            here = np.abs(across) < 2
            top = here & (np.abs(across) + 2 * np.abs(down - 1) < 2)
            wall = here & ~top & (down > 1) & (down < 5 - np.abs(across) / 2)
            for k, mask in ((1, top), (0, wall & (across < 0)), (2, wall & (across > 0))):
                face[mask], number[mask] = k, kinds[row % 4, column % 4, k]
    return face, number


@ore("palladium")
def palladium(o):
    def paint(s):
        face, number = tumbling_blocks(s, 3 + side(s))
        value = np.array((0.48, 0.8, 0.1))[face] + 0.5 * (number - 0.5)
        return ramp(value, (0, "#3a0a04"), (0.25, "#7c2204"), (0.5, "#d6540a"), (0.75, "#ff9a26"), (1, "#ffd878")) * tone(s)
    o.cube(paint, glow=True, crisp=0)
    o.flare("aura", "#ff8a20", "#e03a00", size=1.2, p=(0.3, 0.0), strength=0.7)
    o.swarm("glow", ["#ffb020", "#ff7a10"], "#ff3c00", count=3, size=(0.3, 0.55), life=(2, 4), motion="orbit", speed=0.25, p=(1.0, 0.3))
    o.swarm("spark", "#ffb050", "#ff4a08", count=3, size=(0.06, 0.12), life=(1.5, 3), motion="drift", speed=0.3, p=(0.6, 0))
    o.light = 6
    o.sound = "metal"


@ore("simbercite")
def simbercite(o):
    def dunes(p):
        q = warp(p, 0.16, 2.5, seed=4)
        return 0.1 * np.sin((q * (1, 0.6, 0.8)).sum(-1) * 13) + 0.12 * noise(q, 4, seed=8)
    def paint(s):
        value = 0.5 + 0.36 * relief(dunes, s.p, (-0.7, 0.5, -0.3), 0.05)
        return ramp(value, (0, "#6b4024"), (0.3, "#a86f45"), (0.6, "#dba878"), (1, "#ffe6c6"))
    o.cube(paint)
    o.sides("sheen", "#ffd9a0", "#c07a40", p=(0.7, 0.4), strength=0.45)
    o.swarm("spark", ["#ffd9a0", "#fff0d8"], "#d89050", count=6, size=(0.03, 0.055), life=(2, 4), motion="drift", speed=0.14, p=(0.8, 0))


@ore("serandite")
def serandite(o):
    def fibres(p):
        q = warp(p, 0.06, 4, seed=3)
        return 0.13 * noise(q @ np.array([(1, .5, 0), (-.5, 1, .5), (0, -.5, 1)]).T, (3.5, 11, 3.5), seed=5)
    def paint(s):
        value = 0.45 + 0.35 * relief(fibres, s.p, (0, 0.9, 0.2), 0.05) + 0.35 * (noise(s.p, 3, seed=9) - 0.5)
        return ramp(value, (0, "#4e1e14"), (0.3, "#91472f"), (0.6, "#c9764f"), (1, "#ffc79c"))
    o.cube(paint)
    o.swarm("leaf", "#ffd49c", "#ff8a48", count=4, size=(0.08, 0.15), life=(2, 3.5), motion="fall", speed=0.14, spin=15, p=(0.3, 1.0), strength=0.8)
    o.swarm("glow", "#ffb070", "#ff7838", count=2, size=(0.12, 0.2), life=(2, 3.5), motion="fall", speed=0.1, p=(0.6, 0.2), strength=0.7)


@ore("magnesium")
def magnesium(o):
    def paint(s):
        rim, lit, number = chunks(snapped(s).p, 2.5, 2)
        value = (0.62 + 0.22 * lit + 0.24 * (number - 0.5)) * (0.55 + 0.45 * rim)
        return ramp(value, (0.2, "#cc8800"), (0.4, "#ecb400"), (0.6, "#ffd814"), (0.85, "#fff24a")) * tone(s)
    o.cube(paint, glow=True, colors=6)
    o.swarm("glow", ["#ffc400", "#ffa000"], "#c86a00", count=4, size=(0.45, 0.8), life=(3, 5), motion="orbit", speed=0.15, p=(0.4, 0.4))
    o.swarm("glow", ["#ffcc00", "#ffa800"], "#c86a00", count=3, size=(0.4, 0.65), life=(2, 4), motion="rise", speed=0.18, area="top", p=(0.4, 0.4))
    o.flare("aura", "#ffd800", "#e08000", size=1.2, p=(0.25, 0.0), strength=0.8)
    o.swarm("spark", "#fff27a", "#ffc400", count=3, size=(0.06, 0.12), life=(1, 2.5), motion="out", speed=0.35, stretch=2, p=(0.5, 1))
    o.sides("glitter", "#fff890", "#ffe640", p=(0.1, 0.9), strength=0.8)
    o.light = 11
    o.sound = "metal"


@ore("core_fragment")
def core_fragment(o):
    def paint(s):
        number = facets(s, 4, 4)
        return ramp(number, (0, "#a82800"), (0.3, "#e04c04"), (0.6, "#ff7a18"), (0.85, "#ff9c38"), (1, "#ffbe6c")) * tone(s)
    o.cube(paint, glow=True, crisp=0)
    for seed, color in ((1, "#ff8a12"), (2, "#ffbe1e"), (3, "#a02408")):
        o.flat(shards(10, seed, 0.2), color, glow=True)
    o.flare("glow", "#ff5a10", "#c01c00", size=1.4, p=(0.0, 0.2), strength=0.6)
    o.flare("aura", "#ff7a20", "#ff2a00", size=1.2, p=(0.25, 0.0))
    o.swarm("shard", ["#8a1a04", "#b83008"], "#ff2a00", count=4, size=(0.18, 0.32), life=(2, 4), motion="orbit", speed=0.15, spin=60, p=(0.5, 0.4), strength=0.9)
    o.swarm("shard", ["#ff7a10", "#ffa820", "#ff5208"], "#ff4a00", count=6, size=(0.1, 0.24), life=(1.5, 3), motion="drift", speed=0.4, spin=140, p=(0.8, 0.6))
    o.sides("rim", "#ff9a30", "#ff3a00", p=(0.3, 0.6), strength=0.8)
    o.light = 10
    o.sound = "amethyst"


@ore("pyromorphite")
def pyromorphite(o):
    def paint(s):
        number = facets(s, 4, 21, 0.6)
        value = 0.8 * number + (0.3 if side(s) == 1 else 0.3 * smooth(s.p[..., 1], 0.5, 1))
        return ramp(value, (0, "#514a04"), (0.3, "#8f820a"), (0.6, "#d8c814"), (0.85, "#fff02a"), (1.05, "#ffffb0")) * tone(s)
    o.cube(paint, glow=True, crisp=0)
    rng = np.random.default_rng(12)
    squares = []
    for size in np.linspace(0.03, 0.085, 9):
        p = np.array((rng.uniform(0.12, 0.88), 1 + 1.5 * size + rng.uniform(0, 0.16), rng.uniform(0.12, 0.88)))
        squares.append(box(*(p - size), *(p + size)).turn(rng.normal(size=3), rng.uniform(0, 90), p))
    o.flat(join(*squares), "#ffee20", glow=True)
    o.flare("glow", "#fff020", "#c8a000", size=(1.0, 0.8), at=(0, 0.6, 0), p=(0.5, 0.3), pulse=0.4)
    o.flare("aura", "#fff020", "#c09000", size=1.2, p=(0.2, 0.3), strength=0.7)
    o.swarm("square", ["#e0b000", "#ffd820"], "#ffc000", count=4, size=(0.18, 0.34), life=(1.5, 3), motion="rise", speed=0.35, area="top", spin=40, p=(0.3, 0.6), strength=0.6)
    o.swarm("square", ["#fff030", "#ffe000"], "#ffd000", count=6, size=(0.05, 0.12), life=(1.2, 2.6), motion="rise", speed=0.45, area="surface", spin=90, p=(0.6, 0.9))
    o.sides("glitter", "#ffffb0", "#ffe020", p=(0.3, 0.9))
    o.light = 11
    o.sound = "glass"


@ore("incinderium")
def incinderium(o):
    def paint(s):
        rim, lit, number = chunks(warp(snapped(s).p, 0.08, 4, seed=3), (2.7, 2.4, 2.7), 12)
        value = 0.45 + 0.35 * lit + 0.4 * (number - 0.5)
        return ramp(value * (0.3 + 0.7 * rim), (0, "#160a0e"), (0.45, "#3d2022"), (0.75, "#6e4038"), (1, "#96604c"))
    o.cube(paint)
    o.flare("aura", "#ff4a08", "#e01800", size=1.3, p=(0.75, 0.0))
    o.sides("veins", "#ff7a18", "#d82400", p=(0.15, 0.35), strength=0.75)
    o.flare("glow", "#ffa000", "#ff3000", size=(1.1, 1.0), at=(0, 1.0, 0), p=(0.8, 0.6))
    o.swarm("glow", ["#ffc800", "#ff9000"], "#ff5000", count=7, size=(0.4, 0.7), life=(0.9, 1.8), motion="rise", speed=0.6, area="top", p=(0.8, 0.8))
    o.flare("flame", "#ffd820", "#ff5a00", size=(1.0, 0.9), at=(0, 1.2, 0), p=(0.35, 0.8), upright=True)
    o.disc("ring", "#ff8a30", "#ff4a08", size=1.0, p=(0.93, 0.4))
    o.swarm("spark", ["#ff9a30", "#ff5a10"], "#ff2a00", count=7, size=(0.05, 0.12), life=(1.5, 3.5), motion="drift", speed=0.35, p=(0.8, 0))
    o.light = 14
    o.sound = "netherite"


def sun_disc(radius, height, sides=12):
    """The rim and the top of a coin that lies on the block."""
    a = np.pi * 2 * np.arange(sides) / sides
    rim = np.stack([0.5 + radius * np.cos(a), np.ones(sides), 0.5 - radius * np.sin(a)], -1)
    verts = np.concatenate([rim, rim + (0, height, 0)])
    n = [(i + 1) % sides for i in range(sides)]
    walls = [(i, n[i], sides + n[i], sides + i) for i in range(sides)]
    top = [(sides + i, sides + i + 1, 2 * sides - 2 - i, 2 * sides - 1 - i) for i in range(sides // 2 - 1)]
    return Mesh(verts, walls), Mesh(verts, top)


def sun_rays(near, far, width, height, count=8):
    """The walls and the tops of triangles around that coin."""
    flat = np.array([(0.5 + near, 1, 0.5 + width / 2), (0.5 + far, 1, 0.5), (0.5 + near, 1, 0.5 - width / 2)])
    verts = np.concatenate([flat, flat + (0, height, 0)])
    walls = Mesh(verts, [(0, 1, 4, 3), (1, 2, 5, 4), (2, 0, 3, 5)])
    turns = [360 * (i + 0.5) / count for i in range(count)]
    return join(*(walls.turn("y", a) for a in turns)), join(*(Mesh(verts, [(3, 4, 5)]).turn("y", a) for a in turns))


@ore("sunstone")
def sunstone(o):
    def paint(s):
        x, y = np.abs(np.stack(grid(s)) - 7.5)
        corner = x + y
        gold = ramp(noise(s.p, 5, seed=4), (0.2, "#7c6a12"), (0.5, "#a8902a"), (0.8, "#d2ba42"))
        frame = ramp(s.p[..., 1], (0, "#ffb01a"), (1, "#e07c08"))
        color = np.where(((corner < 10) & (np.maximum(x, y) < 7))[..., None], gold, frame)
        line = (corner == 10) & (np.maximum(x, y) < 7) | (corner < 10) & (np.maximum(x, y) == 6.5)
        return mix(color, "#fff23c", line * 1.0) * tone(s)
    o.cube(paint, glow=True, crisp=0, colors=8)
    height = 0.05
    disc_wall, disc_top = sun_disc(0.17, height)
    ray_walls, ray_tops = sun_rays(0.225, 0.36, 0.12, height)
    o.flat(on_all_faces(join(disc_wall, ray_walls)), "#fff04a", glow=True)
    o.flat(on_all_faces(disc_top), "#ff9a10", glow=True)
    o.flat(on_all_faces(ray_tops), "#e0480a", glow=True)
    o.flare("smoke", "#4a1e00", "#1c0800", size=1.4, p=(0.8, 0.4), strength=0.45)
    o.flare("glow", "#ff9a10", "#d85000", size=1.5, p=(0.0, 0.2), strength=0.4)
    o.flare("rays", "#ffb020", "#ff6a00", size=1.55, p=(0.42, 0.7), pulse=0.15)
    o.flare("rays", "#ffe040", "#ff9000", size=1.2, p=(0.5, 1.0), spin=6, strength=0.8)
    o.sides("sheen", "#fff6a0", "#ffb020", p=(0.3, 0.6), strength=0.45)
    o.swarm("star", ["#ffe620", "#ffd000"], "#ffa800", count=6, size=(0.3, 0.55), life=(2, 4), motion="orbit", speed=0.2, spin=30, p=(1.0, 0), strength=0.85)
    o.swarm("star", "#ff5010", "#ff2000", count=5, size=(0.3, 0.55), life=(2, 4), motion="orbit", speed=0.3, spin=30, p=(1.0, 0), strength=0.85)
    o.light = 14
    o.sound = "metal"


@ore("heliostra")
def heliostra(o):
    corner = 0.04
    def cage(s):
        near = np.abs(s.p - 0.5).sum(-1)
        return ramp(near + 0.3 * (noise(s.p, 9, seed=8) - 0.5), (0.85, "#6e2002"), (1.1, "#b84408"), (1.3, "#f0801a"), (1.45, "#ffcf60"))
    bars, knots = [], []
    for x in (corner, 1 - corner):
        for y in (corner, 1 - corner):
            for z in (corner, 1 - corner):
                knots.append(orb((x, y, z), 0.075, 4, 2))
                for axis in range(3):
                    # Each bar bends in a little on its way to the middle of the edge
                    tip = 0.5 + (np.array((x, y, z)) - 0.5) * 0.92
                    tip[axis] = 0.5
                    bars.append(spike((x, y, z), tip, 0.06, sides=4))
    o.mesh(join(*bars, *knots), cage, glow=True)
    # The ball hangs in the middle of the cage, so that the bars pass in front of it
    o.flare("smoke", "#3a1200", "#120400", size=1.0, p=(1.0, 1.0), forward=0)
    o.flare("orb", "#ff7a00", "#e07000", size=0.52, p=(0.35, 0.95), forward=0)
    o.flare("smoke", "#ffb020", "#b83c00", size=0.6, p=(0.7, 1.0), spin=10, forward=0, strength=0.8)
    o.flare("glow", "#ffe820", "#ff7000", size=0.55, p=(1.0, 0.4), pulse=0.3, forward=0)
    o.flare("glow", "#ff7a10", "#c83c00", size=1.4, p=(0.0, 0.3), strength=0.7)
    o.sides("rim", "#ffb040", "#ff5a00", p=(0.1, 0.4), strength=0.45)
    o.disc("orbit", "#ffd070", "#ff6a00", size=1.05, tilt=(70, 25), turn=14, p=(0.8, 0.0), hide=0.3)
    o.disc("ring", "#ff9a30", "#c84800", size=0.95, tilt=(-30, 50), turn=-18, p=(0.85, 0.35), hide=0.3, strength=0.8)
    o.swarm("spark", ["#ffd060", "#ff9a20"], "#ff6000", count=12, size=(0.025, 0.06), life=(1.5, 3), motion="orbit", speed=0.6, p=(0.5, 0.5))
    o.light = 14
    o.sound = "amethyst"


@ore("solarite")
def solarite(o):
    def surface(s):
        grain = ridges(warp(s.p, 0.1, 4, seed=2), 4, 2, seed=5)
        return ramp(grain, (0.1, "#b84800"), (0.4, "#e88000"), (0.65, "#ffb800"), (0.9, "#ffe830"))
    o.mesh(orb(radius=0.44, segments=20, rings=12), surface, size=64, glow=True, colors=None)
    o.flare("smoke", "#6a2800", "#200800", size=1.6, p=(1.0, 1.0), spin=3)
    o.swarm("smoke", ["#ff8000", "#d85c00"], "#6a2000", count=7, size=(0.7, 1.1), life=(3, 6), motion="out", speed=0.22, area="center", p=(0.2, 0.7))
    o.flare("glow", "#ffb000", "#ff6a00", size=1.6, p=(0.0, 0.2), strength=0.85)
    o.flare("rays", "#ffd000", "#ff7a00", size=1.3, p=(0.35, 0.4), spin=4)
    o.flare("rays", "#ffe860", "#ffa000", size=0.95, p=(0.46, 1.0), spin=-8)
    o.disc("ring", "#ffc020", "#ff6a00", size=1.25, tilt=(18, -14), turn=10, p=(0.75, 0.5), hide=0.44, strength=0.8)
    # Darker clouds that wander over the sun
    o.flare("smoke", "#ffa000", "#d84c00", size=0.5, p=(1.0, 1.0), strength=0.6, spin=8)
    o.flare("orb", "#ff5a00", "#ffd000", size=0.58, p=(0.0, 0.0), strength=0.8)
    o.flare("star", "#fff8a0", "#ffd000", size=0.75, p=(0.0, 1.0), pulse=0.3)
    o.disc("orbit", "#fff6a0", "#ffa000", size=1.0, tilt=(-60, 30), turn=-20, p=(0.7, 0.4), hide=0.44)
    o.swarm("spark", ["#ffe040", "#ffb020"], "#ff8a00", count=18, size=(0.05, 0.11), life=(2, 4), motion="orbit", speed=0.5, p=(0.9, 0))
    o.light = 15
    o.sound = "froglight"
