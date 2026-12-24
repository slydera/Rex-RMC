"""The ores of the stone layer."""
import numpy as np

from orekit import *


def polar(uv):
    """Distance from the middle of the picture and angle."""
    x, y = uv[..., 0] - 0.5, uv[..., 1] - 0.5
    return np.hypot(x, y), np.arctan2(y, x)


def lines(uv, *strokes):
    """The distance to the nearest of some strokes, each a list of points (u, v) in uv space."""
    nearest = np.full(uv.shape[:-1], 9.0)
    for stroke in strokes:
        for a, b in zip(stroke, stroke[1:]):
            a, d = np.array(a), np.subtract(b, a)
            along = np.clip(((uv - a) @ d) / (d @ d), 0, 1)
            nearest = np.minimum(nearest, np.linalg.norm(uv - a - along[..., None] * d, axis=-1))
    return nearest


def trails(uv, t, low, high, seed):
    """Thin arcs that circle around the middle between two radii, like the trails of stars. 1 on an arc."""
    r, angle = polar(uv)
    total = np.zeros(r.shape)
    rng = np.random.default_rng(seed)
    for radius in np.linspace(low, high, 9):
        turns = rng.integers(1, 3)
        # Bright at the head, then fading along the tail
        tail = ((angle / math.tau - turns * t + rng.random()) % 1) ** 1.3
        wobble = 0.012 * np.sin(angle + rng.random() * 9)
        total = np.maximum(total, tail * smooth(np.abs(r - radius - wobble), rng.uniform(0.01, 0.024), 0.002))
    return total


def hoops(number, seed):
    """Random circles on a ball for bands(): their axis, how far from the middle they are, and when they are bright."""
    rng = np.random.default_rng(seed)
    return [(v / np.linalg.norm(v), rng.uniform(-0.3, 0.3), rng.random(), rng.uniform(0.05, 0.14)) for v in rng.normal(size=(number, 3))]


def bands(p, t, radius, circles):
    """Bright circles around a ball in the middle of the block, with light that runs along them. 1 on a line."""
    d = (p - 0.5) / radius
    total = np.zeros(d.shape[:-1])
    for axis, offset, start, width in circles:
        side = np.cross(axis, (0.3, 0.9, 0.2))
        angle = np.arctan2(d @ np.cross(axis, side), d @ side)
        run = 0.3 + 0.7 * wave(angle / math.tau + t, start)
        total = np.maximum(total, run * smooth(np.abs(d @ axis - offset), width, 0))
    return total


@ore("agate")
def agate(o):
    def paint(s):
        q = warp(s.p, 0.16, 3, seed=5) @ np.array([[1, 0.45, 0], [-0.35, 1, 0.3], [0, -0.3, 1]])
        folds = ridges(q, (6.5, 1.9, 6), 2, seed=3)
        color = ramp(folds, (0.05, "#2a2136"), (0.3, "#5c2537"), (0.55, "#863850"), (0.8, "#b27a98"), (1, "#dcb4cc"))
        return mix(color, "#c96a34", 0.85 * smooth(noise(s.p, 5.5, seed=11), 0.76, 0.86) * smooth(folds, 0.7, 0.4))
    o.cube(paint)


@ore("amber")
def amber(o):
    def shell(s):
        flow = ridges(warp(s.p, 0.25, 2, seed=4), (2, 4, 2), 2, seed=2)
        near = np.abs(s.uv - 0.5).max(-1)
        color = ramp(flow, (0.1, "#d06a1e"), (0.5, "#ee9238"), (0.9, "#ffc670"))
        return alpha(mix(color, "#ffb860", smooth(near, 0.46, 0.49) * 0.6), 0.5 + 0.35 * flow + 0.15 * smooth(near, 0.4, 0.5))

    def heart(s):
        return ramp(fbm(s.p, 4, 3, seed=8) + 0.25 * s.n[..., 1], (0.1, "#a03a08"), (0.5, "#e0701a"), (0.9, "#ffb040"))
    o.cube(shell, share="all", inside=True)
    o.mesh(rock((0.5, 0.48, 0.5), 0.46, 5, rough=0.18), heart, shade=0.4)
    o.particles("star4", ["#ffc23a", "#ffe08a"], size=(0.1, 0.24), count=3, life=(20, 36), motion="still")
    o.sound = "glass"


@ore("cobalt")
def cobalt(o):
    def paint(s):
        grain = fbm(s.p, (16, 7, 16), 2, seed=2)
        clouds = smooth(fbm(s.p + loop(s.t, 0.2), (3.4, 2.6, 3.4), 2, seed=17), 0.5, 0.95)
        color = ramp(grain, (0.1, "#0540d0"), (0.5, "#0858f0"), (0.9, "#1f70ff"))
        return mix(color, "#35b0ff", clouds * 0.9)
    o.cube(paint, frames=8, frametime=6, glow=True)
    o.particles("glow", ["#1030ff", "#0a50ff"], size=(0.06, 0.18), count=2, life=(30, 60), motion="drift", speed=0.012)
    o.light = 3
    o.sound = "metal"


@ore("mica")
def mica(o):
    turned = np.array([[1, 0.6, 0.2], [-0.6, 1, 0.5], [-0.2, -0.5, 1]])

    def paint(s):
        q = warp(s.p, 0.08, 5, seed=3) @ turned
        _, edge, shade = cells(q, (2.5, 9, 4), seed=6)
        color = ramp(shade * 0.7 + 0.3 * fbm(s.p, 9, 2, seed=1), (0.05, "#5a443a"), (0.5, "#856856"), (0.85, "#a88873"), (1, "#d2b8a0"))
        return color * (0.5 + 0.5 * smooth(edge, 0.02, 0.2))[..., None]

    def flake(s):
        return ramp(noise(s.p, 2.5, seed=5) + 0.12 * s.p[..., 1], (0.25, "#8a6850"), (0.5, "#b28e72"), (0.8, "#dfc6a8"))
    o.cube(paint)
    o.mesh(join(
        plate((0.3, 1.0, 0.66), 0.27, (0.12, 1, 0.16)), plate((0.36, 1.035, 0.74), 0.17, (0.16, 1, 0.2)),
        plate((0.64, 0.62, 1.0), 0.27, (0.14, 0.12, 1)), plate((0.7, 0.55, 1.035), 0.16, (0.18, 0.1, 1)),
        plate((1.0, 0.4, 0.42), 0.26, (1, 0.16, 0.12)), plate((0.0, 0.55, 0.4), 0.27, (-1, 0.15, -0.1)), plate((0.45, 0.42, 0.0), 0.27, (0.1, 0.16, -1))),
        flake, shade=0.35, size=64)


def plate(center, radius, up, thickness=0.04):
    """A six-sided sheet of mica that looks towards up."""
    up = np.asarray(up, float) / np.linalg.norm(up)
    side = np.cross(up, (0.2, 0.9, 0.4))
    side /= np.linalg.norm(side)
    other = np.cross(up, side)
    corners = [radius * (np.cos(a) * side + np.sin(a) * other) for a in np.arange(6) * math.tau / 6]
    verts = [np.array(center) + c + up * h for h in (-thickness / 2, thickness / 2) for c in corners]
    faces = [(i, (i + 1) % 6, 6 + (i + 1) % 6, 6 + i) for i in range(6)] + [(6, 7, 8, 9), (6, 9, 10, 11), (0, 1, 2, 3), (0, 3, 4, 5)]
    return outward(Mesh(verts, faces))


@ore("chrysoberyl")
def chrysoberyl(o):
    rng = np.random.default_rng(4)
    sparkles = [(*rng.uniform(0.1, 0.9, 2), rng.uniform(0.4, 1.0), rng.random()) for _ in range(14)]

    def paint(s):
        _, edge, shade = cells(warp(s.p, 0.1, 2, seed=2), (2, 2.6, 2), seed=5)
        color = ramp(shade, (0, "#b29c40"), (0.5, "#bfa84a"), (1, "#cdb757"))
        color = mix(color, "#e6d27c", smooth(edge, 0.05, 0.01) * 0.35) * (0.93 + 0.14 * fbm(s.p, (3, 9, 3), 2, seed=7))[..., None]
        light = stars(s.uv, [(u, v, size * max(0.01, np.sin(np.pi * ((s.t + start) % 1)) ** 2)) for u, v, size, start in sparkles], 0.13)
        return mix(color, "#ffffc0", smooth(light, 0.02, 0.4))
    o.cube(paint, frames=12, frametime=5, glow=True, size=48, share="sides")
    o.particles("star4", ["#fff27a", "#ffffc8"], size=(0.05, 0.13), count=4, life=(16, 34), motion="still")
    o.light = 5
    o.sound = "glass"


@ore("orpiment")
def orpiment(o):
    def paint(s):
        q = warp(s.p, 0.08, 5, seed=2) @ np.array([[1, 0.4, 0], [-0.4, 1, 0.4], [0, -0.4, 1]])
        _, edge, shade = cells(q, 6, seed=3)
        gold = ramp(shade, (0, "#3a2004"), (0.4, "#7c4a08"), (0.75, "#b9780f"), (1, "#f5b41e"))
        silver = ramp(shade, (0, "#4c4a38"), (0.5, "#8b8a74"), (1, "#cfd0bc"))
        color = np.where(s.n[..., 1:2] > 0.5, silver, gold)
        return color * (0.45 + 0.55 * smooth(edge, 0, 0.12))[..., None]
    o.cube(paint, share="three")
    rng = np.random.default_rng(9)
    gems = []
    for side in range(4):
        for i in range(10):
            x, y, tall = (i + rng.uniform(0.1, 0.9)) / 10, rng.uniform(0.12, 0.88), rng.uniform(0.16, 0.32)
            gems.append(kite(x, y, tall * 0.22, tall).turn("y", 90 * side))
    for x, z, tall in ((0.25, 0.7, 0.2), (0.55, 0.85, 0.22), (0.72, 0.4, 0.18), (0.35, 0.25, 0.2), (0.86, 0.75, 0.15)):
        gems.append(spike((x, 1.0 + tall * 0.3, z), (x, 1.0 + tall * 1.3, z), tall * 0.25))

    def fire(s):
        return ramp(noise(s.p, (9, 4, 9), seed=4) + 0.25 * np.abs(s.n[..., 0]) * (s.n[..., 2] > 0), (0.1, "#e06a04"), (0.4, "#ffa414"), (0.65, "#ffcb2a"), (0.95, "#fff890"))
    o.mesh(join(*gems), fire, glow=True)
    o.particles("shard", ["#ff6a12", "#ffa01e"], size=(0.03, 0.07), count=3, life=(20, 40), motion="rise", speed=0.012, spin=3)
    o.particles("glow", "#ffb020", size=(0.15, 0.25), count=1, life=(20, 40), motion="still")
    o.light = 7


def kite(x, y, wide, tall):
    """A gem in the shape of a kite on the south side of the block. Its back is open, as nobody sees it."""
    verts = [(x, y - tall, 1.002), (x + wide, y, 1.002), (x, y + tall, 1.002), (x - wide, y, 1.002), (x, y, 1.002 + wide * 0.9)]
    return Mesh(verts, [(0, 1, 4), (1, 2, 4), (2, 3, 4), (3, 0, 4)])


@ore("phlogopite")
def phlogopite(o):
    def paint(s):
        q = warp(s.p, 0.04, 4, seed=8) @ np.array([[1, 0.7, 0.2], [-0.7, 1, 0.4], [-0.2, -0.4, 1]])
        fibre = fbm(q, (22, 7, 13), 2, seed=2, rough=0.7)
        color = ramp(fibre, (0.05, "#1a2048"), (0.4, "#36447f"), (0.65, "#5f6da4"), (0.95, "#a5a3c8"))
        haze = smooth(noise(s.p + loop(s.t, 0.25), 2.6, seed=5), 0.5, 0.85)
        return color + haze[..., None] * rgb("#2a62d8") * 0.45
    o.cube(paint, frames=10, frametime=6)
    o.particles("wisp", ["#8fb4ff", "#b8c8f0"], size=(0.12, 0.25), count=2, life=(40, 70), motion="rise", speed=0.006)
    o.particles("glow", "#4a86ff", size=(0.12, 0.22), count=1, life=(30, 60), motion="still")
    o.light = 3


@ore("petrified_wood")
def petrified_wood(o):
    def wood(s):
        top = np.abs(s.n[..., 1]) > 0.5
        x, z = s.p[..., 0] - 0.46, s.p[..., 2] - 0.55
        bent = np.hypot(x, z) + 0.05 * noise(s.p, 4, seed=3)
        rings = 0.5 + 0.5 * np.sin(bent * 42)
        around = s.p[..., 0] + s.p[..., 2]
        grain = noise(np.stack([around, s.p[..., 1] * 0.13 + 0.03 * np.sin(around * 9), around], -1), 11, seed=6)
        bark = np.abs(grain * 2 - 1)
        value = np.where(top, rings, smooth(bark, 0.05, 0.6))
        mineral = noise(s.p, 3, seed=9)
        color = mix(ramp(value, (0, "#2a1410"), (0.5, "#5a322c"), (1, "#966258")), "#b06a58", smooth(mineral, 0.55, 0.8) * 0.45)
        return alpha(color, 0.72 - 0.34 * value)
    o.cube(wood, share="sides")
    # Its far inside is a dark wall behind the lights
    o.flat(box(0.01, 0.01, 0.01, 0.99, 0.99, 0.99).flipped(), "#2a140e")
    for center, radius, color in (((0.72, 0.72, 0.8), 0.08, "#ffc860"), ((0.27, 0.52, 0.8), 0.09, "#ffb640"), ((0.8, 0.36, 0.6), 0.07, "#ffa038"),
                                  ((0.78, 0.6, 0.24), 0.07, "#ffb640"), ((0.46, 0.76, 0.84), 0.045, "#ff6a80")):
        o.flat(orb(center, radius, 10, 6), color, glow=True)
        halo = panel(radius * 5, radius * 5, center)
        o.picture(join(halo.turn("y", 45, center), halo.turn("y", -45, center), halo.turn("x", 90, center)),
                  lambda s: alpha(np.broadcast_to(rgb(color), s.p.shape), 0.6 * smooth(polar(s.uv)[0], 0.5, 0.05)), size=16, glow=True)
    o.particles("glow", ["#ffb03a", "#ff9020", "#ffd070", "#ffb03a", "#e0506a"], size=(0.09, 0.2), count=6, life=(40, 80), motion="drift", speed=0.003, area="inside")
    o.light = 8
    o.sound = "wood"


@ore("enstatite")
def enstatite(o):
    def stone(s):
        _, edge, shade = cells(warp(s.p, 0.1, 4, seed=1), 5, seed=2)
        n = fbm(s.p, 11, 2, seed=2) * 0.6 + shade * 0.25 + 0.2 * smooth(s.n[..., 1], 0, 1)
        color = ramp(n, (0.1, "#141a13"), (0.45, "#2c3522"), (0.75, "#4f5533"), (1, "#8b8855"))
        return color * (0.7 + 0.3 * smooth(edge, 0, 0.1))[..., None]

    def chunk(s):
        n = fbm(s.p, 10, 3, seed=6)
        return ramp(n, (0.1, "#5f5a30"), (0.45, "#a39c62"), (0.8, "#d9d09a")) * (0.75 + 0.35 * smooth(s.n[..., 1], -0.5, 0.8))[..., None]
    o.cube(stone)
    rocks = join(
        rock((0.08, 1.07, 0.88), 0.21, 1, rough=0.25), rock((0.0, 0.84, 0.92), 0.24, 2), rock((0.26, 0.97, 0.98), 0.13, 12),
        rock((0.62, 0.68, 1.0), 0.25, 3, squash=(1, 1.4, 0.7)), rock((0.76, 1.0, 0.96), 0.14, 13), rock((0.46, 0.45, 1.0), 0.15, 15),
        rock((0.98, 0.55, 0.78), 0.22, 4, squash=(0.8, 1.2, 1)), rock((1.02, 0.34, 0.2), 0.2, 5), rock((0.98, 0.56, 0.08), 0.13, 6),
        rock((0.45, 1.0, 0.22), 0.17, 7), rock((0.0, 0.3, 0.35), 0.23, 8), rock((0.6, 0.5, 0.0), 0.24, 9), rock((0.35, 0.3, 0.02), 0.15, 10),
        rock((0.5, 0.0, 0.5), 0.2, 11))
    o.mesh(rocks, chunk, shade=0.75, near=unit_cube(), size=128)
    o.particles("smoke", ["#8a7f3c", "#5e5a2c", "#3c3220"], size=(0.12, 0.26), count=3, life=(40, 70), motion="rise", speed=0.005)
    o.particles("spark", ["#a8902c", "#6e6428"], size=(0.015, 0.035), count=4, life=(20, 40), motion="fall", speed=0.01)


@ore("lazulite")
def lazulite(o):
    def paint(s):
        q = s.p @ np.array([[1, 0.5, 0], [-0.3, 0.7, 0.3], [0, 0.5, 1]])
        fine = fbm(q, (8, 4, 8), 3, seed=4)
        _, edge, shade = cells(q, (2.4, 1.7, 2.4), seed=12)
        _, _, shade2 = cells(q + 0.37, (4, 2.2, 4), seed=21)
        pulse = wave(s.t, shade)
        value = 0.4 * shade + 0.35 * shade2 + 0.35 * fine + 0.12 * pulse + 0.15 * s.n[..., 1]
        color = ramp(value, (0.15, "#04062a"), (0.45, "#070f78"), (0.75, "#0c22cc"), (1.05, "#2c68ff"))
        return mix(color, "#3f86ff", smooth(edge, 0.04, 0.01) * (0.1 + 0.35 * pulse))
    o.cube(paint, frames=8, frametime=9, glow=True, size=48)
    o.particles("spark", ["#4fa0ff", "#8cc8ff"], size=(0.02, 0.05), count=4, life=(30, 60), motion="drift", speed=0.008)
    o.particles("wisp", ["#3a70ff", "#5a9cff"], size=(0.08, 0.16), count=2, life=(30, 50), motion="still", spin=5)
    o.particles("glow", "#1a30ff", size=(0.9, 1.0), count=1, life=(50, 70), motion="still", area="center")
    o.light = 7
    o.sound = "amethyst"


@ore("elusium")
def elusium(o):
    def face(s):
        r = np.abs(s.uv - 0.5).max(-1) * 0.25 + polar(s.uv)[0] * 0.7
        churn = noise(s.p + loop(s.t, 0.15), 7, seed=3)
        return ramp(r + 0.22 * (churn - 0.5), (0.27, "#ffffff"), (0.38, "#ffc0ff"), (0.47, "#ff5cff"), (0.56, "#d020f0"))

    def veil(s):
        r = np.abs(s.uv - 0.5).max(-1)
        return alpha(mix("#e030ff", "#a020ff", smooth(r, 0.36, 0.5)), 0.22 * smooth(r, 0.3, 0.42) + 0.04)
    o.cube(face, 0.22, 0.78, frames=12, glow=True, share="all")
    o.cube(veil, 0.17, 0.83, glow=True, share="all")

    rng = np.random.default_rng(6)
    dots = [(0.5 + rng.normal() * 0.13, rng.random(), rng.uniform(0.5, 1.3)) for _ in range(14)]

    def stream(s):
        light = np.zeros(s.uv.shape[:-1])
        # Every dot is there twice, half the way apart, so that half the way is a seamless loop
        for u, start, size in dots + [(u, start + 0.5, size) for u, start, size in dots]:
            way = (start + s.t / 2) % 1
            x = 0.5 + (u - 0.5) * (0.6 + 1.3 * way)
            d = np.hypot((s.uv[..., 0] - x) * 0.93, s.uv[..., 1] - 1 + way)
            light = np.maximum(light, smooth(d, 0.075 * size * (1.15 - 0.6 * way), 0.015) * min(1, 6 * (1 - way)))
        return alpha(mix("#7a28ff", "#ffb0ff", smooth(s.uv[..., 1], 0.1, 0.75)), light)
    up = panel(0.5, 0.54, (0.5, 1.03, 0.5))
    both = join(up, up.turn("y", 90))
    around = [both, both.turn("x", 180)] + [both.turn("z", 90).turn("y", 90 * k) for k in range(4)]
    o.picture(join(*around), stream, size=48, frames=12, frametime=2, glow=True)
    o.particles("glow", "#c020ff", size=(0.85, 0.95), count=1, life=(50, 70), motion="still", area="center")
    o.particles("spark", ["#8a30ff", "#ff50ff", "#5a20ff"], size=(0.02, 0.05), count=8, life=(25, 45), motion="out", speed=0.02, area="surface")
    o.light = 12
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
        gold = ramp(fbm(s.p, (5, 5, 5), 4, seed=3), (0.1, "#8e6a1e"), (0.5, "#c79c38"), (0.9, "#f0cf6a"))
        # A bar in relief: lit at its upper left, dark at its lower right
        lit = smooth(lines(s.uv + 0.011, *RUNES[side]), 0.022, 0.012)
        dark = smooth(lines(s.uv - 0.011, *RUNES[side]), 0.024, 0.012)
        return mix(mix(gold, "#4a2c08", dark * 0.9), "#fff0a0", lit)

    def bars(s):
        return ramp(fbm(s.p, 8, 2, seed=5), (0.1, "#cf9030"), (0.5, "#e6b048"), (0.9, "#f8d27a"))
    o.cube(face, 0.05, 0.95, size=64, share="six")
    o.mesh(frame(0.015, 0.985, 0.065), bars, shade=0.45)
    corners = [box(x, y, z, x + 0.106, y + 0.106, z + 0.106) for x in (0.003, 0.891) for y in (0.003, 0.891) for z in (0.003, 0.891)]
    o.mesh(join(*corners), bars, shade=0.3)
    o.flat(frame(0.048, 0.952, 0.045), "#ff9a28", glow=True)
    o.particles("smoke", ["#b8741c", "#8a5010"], size=(0.25, 0.42), count=3, life=(40, 70), motion="drift", speed=0.006)
    o.particles("spark", ["#ffd860", "#fff0a8"], size=(0.02, 0.045), count=5, life=(25, 50), motion="drift", speed=0.008)
    o.light = 9
    o.sound = "metal"


@ore("unobtainium")
def unobtainium(o):
    def face(s):
        r, angle = polar(s.uv)
        turned = 2 * angle - math.tau * s.t + 26 * r ** 1.2
        speckle = noise(s.p, 14, seed=2)
        arms = smooth(np.cos(turned) + 0.6 * (speckle - 0.5), -0.1, 0.9) * smooth(r, 0.4, 0.32) * smooth(r, 0.02, 0.09)
        color = mix("#f22cff", "#c40cd8", smooth(r, 0.42, 0.1))
        color = mix(color, "#fff0ff", arms)
        edge = 0.5 - np.abs(s.uv - 0.5)
        near = edge.min(-1)
        rails = np.maximum(smooth(np.abs(near - 0.02), 0.022, 0.01), smooth(np.abs(near - 0.085), 0.016, 0.006) * (0.6 + 0.4 * (np.sin(s.uv.sum(-1) * 60) > 0)))
        corner = smooth(np.abs(edge.max(-1) - 0.085), 0.016, 0.006) * (edge.max(-1) < 0.11)
        return mix(color, "#ffd0ff", np.maximum(rails, corner) * 0.9)
    o.cube(face, 0.14, 0.86, size=64, frames=12, frametime=3, glow=True, share="all")

    circles = hoops(9, seed=5)

    def aura(s):
        light = bands(s.p, s.t, 0.67, circles)
        return alpha(mix("#c010e8", "#ff8cff", light), 0.3 + 0.6 * light)
    # Only its far inside shows, as a glowing disc behind the cube from everywhere
    o.mesh(orb(radius=0.67, segments=18, rings=11).flipped(), aura, size=128, frames=4, frametime=10, glow=True)

    def swirl(s):
        light = trails(s.uv, s.t, 0.42, 0.48, seed=3)
        return alpha(mix("#d010f0", "#ffb0ff", light), light * 0.9)
    disc = panel(1.56, 1.56).turn("x", 90)
    o.picture(join(disc.turn("z", 30).turn("x", 20), disc.turn("z", -35).turn("x", 35)), swirl, size=64, frames=4, frametime=8, glow=True)
    o.particles("smoke", ["#a010c8", "#d020f0"], size=(0.3, 0.5), count=2, life=(40, 60), motion="orbit", speed=0.03)
    o.particles("glow", "#e010ff", size=(1.0, 1.2), count=1, life=(50, 70), motion="still", area="center")
    o.particles("spark", ["#ff7cff", "#ffd0ff"], size=(0.03, 0.06), count=4, motion="orbit", speed=0.05, life=(30, 50))
    o.light = 13
    o.sound = "amethyst"


@ore("aesthetium")
def aesthetium(o):
    circles = hoops(24, seed=12)

    def threads(s):
        light = bands(s.p, s.t, 0.375, circles)
        return alpha(mix("#a070ff", "#fff8d8", light), 0.08 + 0.85 * light)

    def bulk(s):
        return ramp(noise(s.p, 5, seed=2) * 0.6 + 0.4 * s.p[..., 1], (0.2, "#4a24a8"), (0.5, "#6a3cd0"), (0.8, "#9060f0"))
    # Only the far insides of these two show, so the gold one is a rim around the ball from everywhere
    o.flat(orb(radius=0.41, segments=18, rings=10).flipped(), "#f4e65a", glow=True)
    o.mesh(orb(radius=0.385, segments=18, rings=10).flipped(), bulk, glow=True)
    for radius, color in ((0.2, (0.85, 0.6, 1, 0.3)), (0.155, (1, 0.9, 1, 0.5)), (0.12, "#ffffff")):
        o.flat(orb(radius=radius, segments=8, rings=6), color, glow=True)
    o.mesh(orb(radius=0.375, segments=16, rings=9), threads, size=128, frames=4, frametime=10, glow=True)

    def disc(s):
        light = trails(s.uv, s.t, 0.31, 0.48, seed=8)
        gold = noise(np.stack([polar(s.uv)[0]] * 3, -1), 22, seed=3)
        return alpha(mix("#8a50ff", "#fff27a", smooth(gold, 0.25, 0.4)), light)

    def orbit(s):
        light = trails(s.uv, s.t, 0.44, 0.48, seed=5)
        return alpha(mix("#5a2cf0", "#b08cff", light), light)
    o.picture(panel(1.45, 1.45).turn("x", 90).turn("z", -8).turn("x", 8), disc, frames=8, frametime=5, size=64, glow=True)
    o.picture(panel(1.2, 1.2).turn("y", 35).move(0, 0.07, 0), orbit, frames=6, frametime=6, size=48, glow=True)

    def star(s):
        r, angle = polar(s.uv)
        rays = 0.16 + 0.34 * np.abs(np.cos(angle * 4)) ** 8 + 0.12 * np.abs(np.cos(angle * 4 + 0.8)) ** 10
        light = smooth(r, rays, rays * 0.2)
        return alpha(mix("#f4e040", "#fffff0", smooth(r, 0.22, 0.1)), light)
    for y, size in ((1.12, 0.38), (-0.07, 0.36)):
        flare = panel(size, size, (0.5, y, 0.5))
        o.picture(join(flare.turn("y", 40), flare.turn("y", -50), flare.turn("x", 90, (0.5, y, 0.5))), star, glow=True)
        o.flat(orb((0.5, y, 0.5), size * 0.13, 6, 4), "#fffff0", glow=True)
    o.particles("spark", ["#8a60ff", "#c0a0ff", "#fff27a"], size=(0.02, 0.05), count=5, motion="orbit", speed=0.04, life=(30, 50))
    o.light = 14
    o.sound = "amethyst"
