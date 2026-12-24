"""The ores of the stone layer."""
import numpy as np

from orekit import *


def lines(uv, *strokes):
    """The distance to the nearest of some strokes, each a list of points (u, v) in uv space."""
    nearest = np.full(uv.shape[:-1], 9.0)
    for stroke in strokes:
        for a, b in zip(stroke, stroke[1:]):
            a, d = np.array(a), np.subtract(b, a)
            along = np.clip(((uv - a) @ d) / (d @ d), 0, 1)
            nearest = np.minimum(nearest, np.linalg.norm(uv - a - along[..., None] * d, axis=-1))
    return nearest


def bevel(s, color, light=1.3, dark=0.62, width=0.07):
    """Lights the upper and left border of a face and darkens the lower and right one, as on Minecraft's blocks of metal and gems."""
    u, v = s.uv[..., 0], s.uv[..., 1]
    shade = np.where(np.minimum(u, v) < width, light, 1.0)
    shade = np.where(np.minimum(1 - u, 1 - v) < width, dark, shade)
    return np.clip(color * shade[..., None], 0, 1)


@ore("agate")
def agate(o):
    def paint(s):
        q = warp(s.p, 0.22, 2.2, seed=5) @ np.array([1.0, -0.62, 0.8])
        folds = 0.5 + 0.5 * np.sin(q * 15)
        color = ramp(folds + 0.3 * (noise(s.p, 5, seed=2) - 0.5), (0, "#33243f"), (0.3, "#52263c"), (0.65, "#7a3149"), (0.9, "#a35e7b"), (1.1, "#d3a3bb"))
        return mix(color, "#c4683a", smooth(noise(s.p, 5, seed=14), 0.8, 0.83))
    o.cube(paint, crisp=0.3)


@ore("amber")
def amber(o):
    def shell(s):
        flow = noise(warp(s.p, 0.25, 2, seed=4), (2, 4.5, 2), seed=2)
        color = bevel(s, ramp(flow, (0.2, "#d06410"), (0.5, "#f0922a"), (0.8, "#ffd070")), dark=0.75)
        return alpha(color, np.where(np.abs(s.uv - 0.5).max(-1) > 0.43, 0.9, 0.35 + 0.4 * smooth(flow, 0.45, 0.6)))

    def heart(s):
        light = 0.45 + 0.35 * s.n[..., 1] + 0.2 * s.n[..., 2] + 0.35 * (noise(s.p, 5, seed=8) - 0.5)
        return ramp(light, (0.05, "#8a2c04"), (0.4, "#d8620c"), (0.65, "#f99a22"), (0.95, "#ffdc70"))
    # Its far inside is the depth behind the heart
    o.flat(box(0.01, 0.01, 0.01, 0.99, 0.99, 0.99).flipped(), "#a84408", glow=True)
    o.mesh(rock((0.5, 0.5, 0.5), 0.47, 5, rough=0.12), heart, shade=0.3)
    o.cube(shell, share="all")
    o.flare("glow", "#ff9a20", "#ff4a00", size=0.75, p=(0.2, 0.4), strength=0.5)
    o.swarm("star", ["#ffc23a", "#ffa01e"], "#ff6a00", count=3, size=(0.28, 0.5), life=(1.4, 2.4), motion="still", p=(1.0, 0.0))
    o.swarm("spark", "#ffd060", "#ff8a10", count=3, size=(0.03, 0.05), life=(2, 4), speed=0.12)
    o.light = 4
    o.sound = "glass"


@ore("cobalt")
def cobalt(o):
    def paint(s):
        clouds = noise(s.p, (3.2, 2.4, 3.2), seed=17) + 0.35 * (noise(s.p, (13, 5, 13), seed=2) - 0.5)
        color = ramp(clouds, (0.15, "#0530a8"), (0.42, "#0a50e0"), (0.6, "#1a74ff"), (0.8, "#4fb4ff"))
        return bevel(s, color)
    o.cube(paint, glow=True)
    o.flare("aura", "#1a50ff", "#0418ff", size=1.0, p=(0.45, 0.35), strength=0.9)
    o.sides("plasma", "#2a9cff", "#0838ff", p=(0.25, 0.0), strength=0.45)
    o.swarm("glow", ["#1030ff", "#0a50ff"], count=6, size=(0.07, 0.18), life=(2, 4), speed=0.2, p=(0.8, 0.0))
    o.light = 5
    o.sound = "metal"


@ore("mica")
def mica(o):
    def paint(s):
        # Thin sheets that lie on each other, a little crooked, each with a dark gap below
        q = warp(s.p, 0.1, 2.5, seed=3) @ np.array([[1, 0.3, 0.1], [-0.4, 1, 0.3], [-0.1, -0.2, 1]])
        _, edge, shade = cells(q, (1.7, 4.6, 2.2), seed=6)
        color = ramp(shade + 0.3 * (noise(s.p, 9, seed=1) - 0.5), (0, "#5a453c"), (0.4, "#775c50"), (0.75, "#957767"), (1.05, "#c4a692"))
        return color * (0.6 + 0.4 * smooth(edge, 0.03, 0.14))[..., None]
    o.cube(paint, crisp=0.3)
    o.sides("sheen", "#d8b898", "#8a6850", p=(0.5, 0.6), strength=0.4)
    o.sides("glitter", "#ffe8c8", "#ffc890", p=(0.3, 0.5), strength=0.8)


@ore("chrysoberyl")
def chrysoberyl(o):
    def paint(s):
        # Cut like a gem: a table in the middle, and facets around it that catch the light from the upper left
        u, v = s.uv[..., 0] - 0.5, s.uv[..., 1] - 0.5
        side = np.maximum(np.abs(u), np.abs(v))
        facet = np.where(np.abs(u) > np.abs(v), np.where(u < 0, 0.75, 0.2), np.where(v < 0, 0.95, 0.05))
        table = 0.5 + 0.3 * smooth(np.abs((u + v) * 2.4 % 1 - 0.5), 0.2, 0.17)
        value = np.where((side < 0.26) & (np.abs(u) + np.abs(v) < 0.43), table, facet) + 0.08 * (noise(s.p, 6, seed=7) - 0.5)
        return ramp(value, (0, "#6e5c18"), (0.35, "#94802c"), (0.65, "#b9a344"), (1, "#e6d47c"))
    o.cube(paint)
    o.flare("glow", "#c8b030", "#806808", size=1.05, p=(0.0, 0.2), strength=0.35)
    o.sides("glitter", "#ffff80", "#ffe040", p=(0.25, 0.9), strength=0.9)
    o.sides("sheen", "#e8d070", "#a08818", p=(0.3, 0.6), strength=0.4)
    o.swarm("star", "#fff27a", "#ffd820", count=8, size=(0.12, 0.26), life=(0.8, 1.8), motion="still", p=(0.8, 1.0))
    o.light = 6
    o.sound = "glass"


@ore("orpiment")
def orpiment(o):
    def paint(s):
        _, edge, shade = cells(warp(s.p, 0.08, 5, seed=2), 4.2, seed=3)
        gold = ramp(shade, (0, "#3a2004"), (0.4, "#7c4a08"), (0.75, "#b9780f"), (1, "#f5b41e"))
        silver = ramp(shade, (0, "#4c4a38"), (0.5, "#8b8a74"), (1, "#dcddc8"))
        color = np.where(s.n[..., 1:2] > 0.5, silver, gold)
        return color * (0.4 + 0.6 * smooth(edge, 0, 0.12))[..., None]
    o.cube(paint, share="three")
    rng = np.random.default_rng(9)
    gems = []
    for side in range(4):
        for i in range(8):
            x, y, tall = (i + rng.uniform(0.15, 0.85)) / 8, rng.uniform(0.15, 0.85), rng.uniform(0.18, 0.34)
            gems.append(kite(x, y, tall * 0.26, tall).turn("y", 90 * side))
    for x, z, tall in ((0.25, 0.7, 0.2), (0.55, 0.85, 0.22), (0.72, 0.4, 0.18), (0.35, 0.25, 0.2), (0.86, 0.75, 0.15)):
        gems.append(spike((x, 1.0 + tall * 0.3, z), (x, 1.0 + tall * 1.3, z), tall * 0.25))

    def fire(s):
        left = np.where(np.abs(s.n[..., 0]) > np.abs(s.n[..., 2]), s.n[..., 2], -s.n[..., 0]) * np.sign(s.n[..., 0] + s.n[..., 2])
        return ramp(0.45 + 0.4 * left + 0.4 * (noise(s.p, 5, seed=4) - 0.5) + 0.2 * s.n[..., 1], (0.1, "#d65a02"), (0.4, "#ff9a10"), (0.65, "#ffc62a"), (0.95, "#fff48c"))
    o.mesh(join(*gems), fire, glow=True)
    o.flare("smoke", "#3a1a00", "#1c0a00", size=1.1, p=(0.6, 0.5), strength=0.7)
    o.flare("aura", "#ffa020", "#ff4a00", size=1.25, p=(0.7, 0.75))
    o.sides("plasma", "#ff9a10", "#c84000", p=(0.35, 0.0), strength=0.4, grow=0.05)
    o.swarm("shard", ["#ff6a12", "#ffa01e"], "#ff4000", count=10, size=(0.05, 0.12), life=(1.2, 2.6), motion="rise", speed=0.35, spin=60, p=(0.0, 1.0))
    o.light = 10


def kite(x, y, wide, tall):
    """A gem in the shape of a kite on the south side of the block. Its back is open, as nobody sees it."""
    verts = [(x, y - tall, 1.002), (x + wide, y, 1.002), (x, y + tall, 1.002), (x - wide, y, 1.002), (x, y, 1.002 + wide * 0.9)]
    return Mesh(verts, [(0, 1, 4), (1, 2, 4), (2, 3, 4), (3, 0, 4)])


@ore("phlogopite")
def phlogopite(o):
    def paint(s):
        q = warp(s.p, 0.12, 2.5, seed=8) @ np.array([[1, 0.7, 0.2], [-0.7, 1, 0.4], [-0.2, -0.4, 1]])
        fibre = 0.6 * noise(q, (13, 3.4, 7), seed=2) + 0.4 * noise(q, (4, 2.5, 4), seed=5) + 0.08 * s.n[..., 1]
        return ramp(fibre, (0.22, "#1a2048"), (0.42, "#33427c"), (0.56, "#55659f"), (0.7, "#8587b4"), (0.86, "#c3bdd6"))
    o.cube(paint, crisp=0.4)
    o.flare("smoke", "#4a78e0", "#1a2c80", size=1.25, p=(0.1, 0.8), strength=0.45)
    o.flare("aura", "#3a68f0", "#1a30b0", size=1.1, p=(0.5, 0.8), strength=0.55)
    o.sides("sheen", "#5a80e8", "#2038a0", p=(0.4, 0.7), strength=0.4)
    o.swarm("smoke", ["#8fb4ff", "#6a90f0"], "#3a58c8", count=5, size=(0.22, 0.4), life=(2.5, 4.5), motion="rise", speed=0.16, p=(0.1, 0.35), strength=0.55)
    o.swarm("spark", "#a0c8ff", "#3a70ff", count=5, size=(0.03, 0.06), life=(2, 4), motion="rise", speed=0.15)
    o.light = 5


@ore("petrified_wood")
def petrified_wood(o):
    def wood(s):
        x, z = s.p[..., 0] - 0.46, s.p[..., 2] - 0.55
        rings = 0.5 + 0.5 * np.sin((np.hypot(x, z) + 0.05 * noise(s.p, 4, seed=3)) * 38)
        around = s.p[..., 0] + s.p[..., 2]
        bark = noise(np.stack([around, s.p[..., 1] * 0.2 + 0.05 * np.sin(around * 9), around], -1), 7, seed=6)
        value = np.where(np.abs(s.n[..., 1]) > 0.5, rings, smooth(bark, 0.25, 0.7))
        color = ramp(value, (0, "#180c0a"), (0.5, "#3c241f"), (1, "#745048"))
        # The dark grain is where the light inside shows through
        return alpha(color, 0.4 + 0.55 * value)
    # Its far inside is a dark wall behind the lights
    o.flat(box(0.01, 0.01, 0.01, 0.99, 0.99, 0.99).flipped(), "#40200e", glow=True)
    o.cube(wood, share="sides")
    o.flare("glow", "#e07820", "#6a2400", size=0.8, p=(0.0, 0.5), strength=0.6)
    for at, size, color, edge, orbit in (((-0.16, 0.2, 0.18), 0.3, "#ffb030", "#d86a08", (0.14, 50, 40, 11)), ((0.2, 0.02, -0.1), 0.26, "#ff9a28", "#c05408", (0.16, -60, 20, -14)),
                                         ((-0.08, -0.2, -0.16), 0.22, "#ff5068", "#901c38", (0.2, 20, -50, 17))):
        o.flare("spark", color, edge, size=size, at=at, p=(1.0, 0.0), pulse=0.9, strength=0.6, orbit=orbit)
    o.swarm("spark", ["#ffb03a", "#ff9020", "#ffc050", "#ff9020", "#e0405a"], ["#d06a08", "#c04a10"], count=9, size=(0.12, 0.26), life=(2.5, 5), speed=0.06, area="inside", p=(1.0, 0.0), strength=0.6)
    o.swarm("spark", ["#ffc050", "#ff9020"], "#d06a08", count=5, size=(0.03, 0.06), life=(2, 4), motion="rise", speed=0.18)
    o.light = 11
    o.sound = "wood"


@ore("enstatite")
def enstatite(o):
    def stone(s):
        _, edge, shade = cells(warp(s.p, 0.1, 4, seed=1), 3.6, seed=2)
        color = ramp(shade + 0.25 * s.n[..., 1] + 0.3 * (noise(s.p, 8, seed=2) - 0.5), (0.1, "#151b12"), (0.45, "#2f3a22"), (0.8, "#566034"), (1.1, "#949158"))
        return color * (0.55 + 0.45 * smooth(edge, 0, 0.1))[..., None]

    def chunk(s):
        light = 0.45 + 0.35 * s.n[..., 1] + 0.2 * s.n[..., 0] + 0.5 * (noise(s.p, 9, seed=6) - 0.5)
        return ramp(light, (0.1, "#5a5526"), (0.4, "#958c4a"), (0.7, "#c9bd78"), (1, "#f2e8ae"))
    o.cube(stone)
    rocks = join(
        rock((0.08, 1.07, 0.88), 0.21, 1, rough=0.25), rock((0.0, 0.84, 0.92), 0.24, 2), rock((0.26, 0.97, 0.98), 0.13, 12),
        rock((0.62, 0.68, 1.0), 0.25, 3, squash=(1, 1.4, 0.7)), rock((0.76, 1.0, 0.96), 0.14, 13), rock((0.46, 0.45, 1.0), 0.15, 15),
        rock((0.98, 0.55, 0.78), 0.22, 4, squash=(0.8, 1.2, 1)), rock((1.02, 0.34, 0.2), 0.2, 5), rock((0.98, 0.56, 0.08), 0.13, 6),
        rock((0.45, 1.0, 0.22), 0.17, 7), rock((0.0, 0.3, 0.35), 0.23, 8), rock((0.6, 0.5, 0.0), 0.24, 9), rock((0.35, 0.3, 0.02), 0.15, 10),
        rock((0.5, 0.0, 0.5), 0.2, 11))
    o.mesh(rocks, chunk, shade=0.7, near=unit_cube(), size=64)
    o.flare("aura", "#8a7a18", "#3a3808", size=1.4, p=(1.0, 0.9), strength=0.75)
    o.swarm("smoke", ["#7a6c28", "#54491c", "#3c3018"], "#1c160c", count=4, size=(0.32, 0.48), life=(2.5, 4.5), motion="orbit", speed=0.2, p=(0.7, 0.5), strength=0.75)
    o.disc("ring", "#a89428", "#5a5010", size=1.15, tilt=(16, -12), turn=10, p=(0.72, 0.5), hide=0.75)
    o.disc("orbit", "#f0d850", "#8a7a10", size=1.0, tilt=(-14, 18), turn=-14, p=(0.5, 0.4), strength=0.9, hide=0.75)
    o.swarm("shard", ["#c9bd78", "#958c4a"], "#5a5010", count=3, size=(0.07, 0.12), life=(2, 4), motion="orbit", speed=0.25, spin=70, p=(0.9, 0.3))
    o.swarm("spark", ["#ffe060", "#c8b030"], "#8a7a10", count=7, size=(0.03, 0.06), life=(1.5, 3), motion="fall", speed=0.25)
    o.light = 4


@ore("lazulite")
def lazulite(o):
    def paint(s):
        q = s.p @ np.array([[1, 0.5, 0], [-0.3, 0.7, 0.3], [0, 0.5, 1]])
        _, edge, shade = cells(q, (2.6, 1.8, 2.6), seed=12)
        fine = noise(q, (9, 3, 9), seed=4)
        color = ramp(shade + 0.35 * (fine - 0.5) + 0.12 * s.n[..., 1], (0.05, "#050a4a"), (0.35, "#0a18a0"), (0.65, "#1028d8"), (0.95, "#2c62f4"))
        return mix(color, "#8cc0ff", smooth(edge, 0.05, 0.03) * 0.3)
    o.cube(paint, glow=True)
    o.flare("smoke", "#040a40", "#02041c", size=1.15, p=(0.7, 0.5), strength=0.8)
    o.flare("aura", "#3a70ff", "#1020ff", size=1.1, p=(0.6, 0.4))
    o.sides("caustic", "#2a60ff", "#0818c0", p=(0.1, 0.3), strength=0.4)
    o.sides("glitter", "#90d0ff", "#4a90ff", p=(0.5, 0.7))
    o.disc("ring", "#3a80ff", "#1a2cff", size=1.05, tilt=(20, 14), turn=16, p=(0.78, 0.6), hide=0.72)
    o.swarm("crescent", ["#4a80ff", "#6ab0ff"], "#1a40ff", count=5, size=(0.06, 0.12), life=(1.5, 3), motion="drift", speed=0.1, spin=120, p=(0.1, 0.9))
    o.swarm("spark", ["#4fa0ff", "#8cc8ff"], "#1a50ff", count=9, size=(0.04, 0.08), life=(2, 4), motion="orbit", speed=0.3)
    o.light = 10
    o.sound = "amethyst"


@ore("elusium")
def elusium(o):
    def face(s):
        r = np.abs(s.uv - 0.5).max(-1)
        return ramp(r + 0.16 * (noise(s.p, 6, seed=3) - 0.5), (0.16, "#ffffff"), (0.26, "#ffb0ff"), (0.38, "#f850ff"), (0.46, "#b820f0"))
    o.cube(face, 0.14, 0.86, glow=True, share="all")
    o.flare("smoke", "#24004a", "#0c0020", size=1.3, p=(0.75, 0.4), strength=0.9)
    o.flare("glow", "#e030ff", "#6a10ff", size=1.45, p=(0.35, 0.4))
    o.flare("rays", "#d050ff", "#5a18ff", size=1.5, p=(0.32, 0.7), spin=6)
    o.flare("smoke", "#c030ff", "#4a10d0", size=1.15, p=(0.0, 0.9), strength=0.8, spin=-8)
    o.sides("light", "#ffffff", "#ff50ff", p=(0.0, 0.0), half=0.36, strength=0.6)
    # Streams of light above and below, the lower one upside down
    for tall in (0.75, -0.75):
        o.flare("beam", "#b070ff", "#6a20ff", size=(0.42, tall), at=(0, tall * 1.45, 0), p=(0.9, 0.9), upright=True, strength=0.8)
    o.swarm("spark", ["#a040ff", "#ff50ff", "#6a30ff"], ["#5a10ff", "#a010ff"], count=20, size=(0.06, 0.13), life=(1.2, 2.6), motion="out", speed=0.55, p=(0.6, 0.0))
    o.light = 15
    o.sound = "amethyst"


PINE = [(0.5, 0.1), (0.66, 0.29), (0.59, 0.29), (0.73, 0.47), (0.64, 0.47), (0.82, 0.7), (0.56, 0.7), (0.56, 0.87), (0.44, 0.87),
        (0.44, 0.7), (0.18, 0.7), (0.36, 0.47), (0.27, 0.47), (0.41, 0.29), (0.34, 0.29), (0.5, 0.1)]
OAK = [(0.56, 0.6), (0.56, 0.88), (0.44, 0.88), (0.44, 0.6), (0.3, 0.6), (0.29, 0.52), (0.21, 0.46), (0.24, 0.37), (0.2, 0.28), (0.29, 0.23), (0.34, 0.14),
       (0.44, 0.16), (0.53, 0.11), (0.61, 0.17), (0.71, 0.18), (0.73, 0.27), (0.81, 0.34), (0.76, 0.42), (0.78, 0.52), (0.69, 0.55), (0.66, 0.62), (0.56, 0.6)]
LEAF = [(0.14, 0.86), (0.3, 0.7), (0.24, 0.5), (0.34, 0.52), (0.34, 0.3), (0.45, 0.36), (0.62, 0.17), (0.65, 0.3), (0.85, 0.15),
        (0.72, 0.35), (0.84, 0.38), (0.66, 0.55), (0.7, 0.66), (0.5, 0.66), (0.5, 0.77), (0.3, 0.7), (0.72, 0.28)]
RUNES = {"up": [LEAF], "south": [PINE], "east": [OAK],
         "north": [[(0.25, 0.85), (0.25, 0.15), (0.5, 0.35), (0.25, 0.5)], [(0.62, 0.15), (0.62, 0.85)], [(0.62, 0.3), (0.82, 0.15)], [(0.62, 0.5), (0.82, 0.35)]],
         "west": [[(0.42, 0.55), (0.18, 0.55), (0.2, 0.38), (0.32, 0.22), (0.5, 0.15), (0.68, 0.22), (0.8, 0.38), (0.82, 0.55), (0.42, 0.55), (0.38, 0.87), (0.62, 0.87), (0.58, 0.55)],
                  [(0.36, 0.36), (0.44, 0.36)], [(0.56, 0.28), (0.62, 0.32)], [(0.6, 0.44), (0.67, 0.44)]],
         "down": [[(0.5, 0.14), (0.84, 0.5), (0.5, 0.86), (0.16, 0.5), (0.5, 0.14)], [(0.5, 0.35), (0.65, 0.5), (0.5, 0.65), (0.35, 0.5), (0.5, 0.35)]]}


@ore("antiquite")
def antiquite(o):
    def face(s):
        side = next(name for name, n in NORMALS.items() if np.allclose(s.n[0, 0], n))
        gold = ramp(noise(s.p, 5, seed=3) + 0.3 * (noise(s.p, 11, seed=4) - 0.5), (0.15, "#a87a1c"), (0.5, "#cf9f34"), (0.85, "#efc95c"))
        # A groove: dark, with a bright lower right border
        lit = smooth(lines(s.uv - 0.03, *RUNES[side]), 0.034, 0.028)
        dark = smooth(lines(s.uv, *RUNES[side]), 0.034, 0.028)
        return mix(mix(gold, "#fff0a0", lit), "#4a2806", dark)

    def bars(s):
        return ramp(noise(s.p, 6, seed=5), (0.1, "#cf9030"), (0.5, "#ecb548"), (0.9, "#ffe08a"))
    o.cube(face, 0.05, 0.95, size=32, share="six")
    o.mesh(frame(0.015, 0.985, 0.065), bars, shade=0.45)
    corners = [box(x, y, z, x + 0.146, y + 0.146, z + 0.146) for x in (-0.01, 0.864) for y in (-0.01, 0.864) for z in (-0.01, 0.864)]
    o.mesh(join(*corners), bars, shade=0.3)
    o.flat(frame(0.048, 0.952, 0.045), "#ff9a28", glow=True)
    o.flare("smoke", "#2c1600", "#140800", size=1.3, p=(0.7, 0.6), strength=0.7)
    o.flare("aura", "#ffb030", "#c05a00", size=1.4, p=(0.8, 0.75))
    o.flare("smoke", "#c87818", "#5a2c00", size=1.4, p=(0.0, 0.9), strength=0.55, spin=5)
    o.swarm("smoke", ["#ffa828", "#e08818"], "#7a3c00", count=6, size=(0.34, 0.55), life=(3, 5), motion="orbit", speed=0.25, p=(0.1, 0.6), strength=0.9)
    o.sides("sheen", "#ffe890", "#e0a020", p=(0.5, 0.7), strength=0.7)
    o.disc("ring", "#ffc040", "#ff8a10", size=1.2, tilt=(14, 10), turn=10, p=(0.8, 0.4), strength=0.8, hide=0.72)
    o.swarm("glyph", ["#ffd860", "#ffb030"], "#ff7a00", count=5, size=(0.12, 0.19), life=(2.5, 4.5), motion="orbit", speed=0.25, p=(0.2, 1.0))
    o.swarm("spark", ["#ffd860", "#fff0a8"], "#ff9010", count=9, size=(0.03, 0.07), life=(1.5, 3.5), motion="rise", speed=0.22)
    o.light = 12
    o.sound = "metal"


@ore("unobtainium")
def unobtainium(o):
    def face(s):
        near = 0.5 - np.abs(s.uv - 0.5).max(-1)
        color = mix("#c410dc", "#ff4cff", smooth(near, 0.4, 0.1))
        return mix(color, "#ffc8ff", np.maximum(near < 0.032, (near > 0.0945) & (near < 0.125)) * 0.85)
    o.cube(face, 0.12, 0.88, size=32, glow=True, share="all")
    o.flare("smoke", "#3a0048", "#180020", size=1.3, p=(0.75, 0.4), strength=0.9)
    o.flare("glow", "#e020ff", "#a000e0", size=1.4, p=(0.1, 0.2), strength=0.8)
    o.sides("swirl", "#fff0ff", "#ff40ff", p=(0.3, 0.45), half=0.38)
    o.sides("rim", "#ffc0ff", "#ff30ff", p=(0.3, 0.3), half=0.38)
    o.flare("ring", "#ff40ff", "#c010ff", size=1.08, p=(0.66, 0.55))
    o.flare("ring", "#ff90ff", "#ff20ff", size=0.98, p=(0.74, 0.35), spin=-20)
    o.flare("smoke", "#d818f0", "#6a00a0", size=1.45, p=(0.0, 0.9), strength=0.8, spin=14)
    o.disc("ring", "#e030ff", "#a010ff", size=1.4, tilt=(24, -16), turn=12, p=(0.75, 0.6), hide=0)
    o.disc("orbit", "#ffd0ff", "#ff30ff", size=1.25, tilt=(60, 24), turn=16, p=(0.8, 0.4), hide=0)
    o.swarm("glow", ["#e010ff", "#ff40ff"], count=8, size=(0.08, 0.16), life=(2, 4), motion="orbit", speed=0.5, p=(0.8, 0.0))
    o.swarm("spark", ["#ff7cff", "#ffd0ff"], "#e020ff", count=16, size=(0.03, 0.07), life=(1.5, 3), motion="vortex", speed=0.6)
    o.light = 15
    o.sound = "amethyst"


@ore("aesthetium")
def aesthetium(o):
    def bulk(s):
        light = noise(s.p, 5, seed=2) * 0.6 + 0.4 * s.p[..., 1]
        return ramp(light, (0.2, "#3a1c8c"), (0.5, "#6a3cd0"), (0.8, "#a578ff"))
    o.mesh(orb(radius=0.4, segments=20, rings=12), bulk, size=64, glow=True)
    o.flare("glow", "#7a30ff", "#5a20ff", size=1.5, p=(0.0, 0.3), strength=0.9)
    o.flare("smoke", "#6a2cd8", "#2a0c80", size=1.0, p=(0.1, 0.5), strength=0.7, spin=6)
    o.disc("ring", "#ffe24a", "#a060ff", size=1.12, tilt=(16, -9), turn=8, p=(0.42, 1.0), hide=0)
    o.disc("ring", "#ffe24a", "#e0a818", size=0.9, tilt=(-24, 14), turn=-12, p=(0.6, 0.5), strength=0.8, hide=0)
    o.disc("ring", "#5a28ff", "#9a6cff", size=1.04, tilt=(80, 28), turn=14, p=(0.8, 0.7), strength=0.9, hide=0)
    o.disc("orbit", "#c8a0ff", "#5a20ff", size=1.1, tilt=(76, 36), turn=14, p=(0.7, 0.2), hide=0)
    o.disc("orbit", "#fff6a0", "#e8c020", size=0.7, tilt=(40, 20), turn=-25, p=(0.8, 0.2), strength=0.8, hide=0)
    o.flare("orb", "#8a3cff", "#ffd83a", size=0.62, p=(1.0, 0.85))
    for y, size in ((0.8, 0.55), (-0.7, 0.45)):
        o.flare("star", "#fffbd0", "#ffd820", size=size, at=(0, y, 0), p=(0.55, 0.0), pulse=0.5)
    o.swarm("spark", ["#c8a0ff", "#fff27a", "#8a60ff"], count=10, size=(0.025, 0.06), life=(1.5, 3), motion="orbit", speed=0.8, p=(0.4, 0.5))
    o.light = 14
    o.sound = "amethyst"
