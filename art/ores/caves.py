"""The ores that are only in caves."""
import math

import numpy as np

from orekit import *


def side(s):
    """0, 1 or 2 for the axis that a face of a cube looks along, to give each its own pattern."""
    return int(np.argmax(np.abs(s.n.reshape(-1, 3)[0])))


def hoop(low, high, out):
    """A band around the four sides of the block, from low to high, that stands out a little."""
    a, b = -out, 1 + out
    return box(a, low, a, b, high, b)


def ball(radius, n=6):
    """A sphere out of the six sides of a cube, each n by n. Unlike orb it has no poles, where textures get crooked."""
    verts, faces = {}, []
    for corners in FACES.values():
        a, b, _, d = np.array(corners, float) * 2 - 1
        steps = np.tan((np.arange(n + 1) / n * 2 - 1) * math.pi / 4) / 2 + 0.5
        spot = [[tuple(np.round(p / np.linalg.norm(p) * radius + 0.5, 9)) for p in (a + v * (b - a) + u * (d - a) for u in steps)] for v in steps]
        for i, j in np.ndindex(n, n):
            faces.append([verts.setdefault(p, len(verts)) for p in (spot[i][j], spot[i + 1][j], spot[i + 1][j + 1], spot[i][j + 1])])
    return Mesh(list(verts), faces)


@ore("reflectix")
def reflectix(o):
    band = 0.555  # the middle of the thick line

    def mirror(s):
        x, y = np.floor(s.uv[..., 0] * 16), np.floor(s.uv[..., 1] * 16)
        if s.n[0, 0, 1]:
            color = ramp((x + y) / 30, (0, "#4570bc"), (0.5, "#4f82c6"), (1, "#6098d2"))
            return mix(color, "#86b8ea", ((x == 0) | (y == 0)) * 0.55)
        # Dark steel with a reflection that lies aslant on it
        shine = np.isin(x + y, (8, 9, 10, 11, 12, 15)) * 0.14
        return ramp(np.floor((15 - y) / 4) / 3 * 0.35 + shine, (0, "#273656"), (0.4, "#33476e"), (0.75, "#42598a"))
    o.cube(mirror, share="sides", colors=9, crisp=0)

    def halo(s):
        away = np.abs(np.floor(s.uv[..., 1] * 32) + 0.5 - (1 - band) * 32)
        return alpha(ramp(away, (1.5, "#ffffff"), (4, "#c4dcff"), (7, "#7aa6f0")), 0.8 * np.clip(1 - (away - 1.5) / 6.5, 0, 1) ** 2)
    o.cube(lambda s: np.zeros(s.uv.shape[:2] + (4,)) if s.n[0, 0, 1] else halo(s), -0.002, 1.002, size=32, share="sides", glow=True, colors=None)
    o.flat(join(hoop(band - 0.05, band + 0.05, 0.004), hoop(0.845, 0.872, 0.004), hoop(0.255, 0.282, 0.004)), "#ffffff", glow=True)
    a, b, c = 0.41, 0.59, 0.03
    y0, y1 = 0.99, 1.004
    o.flat(join(box(a, y0, a, b, y1, a + c), box(a, y0, b - c, b, y1, b), box(a, y0, a + c, a + c, y1, b - c), box(b - c, y0, a + c, b, y1, b - c)), "#ffffff", glow=True)

    # The thick line shines into the air, most of all at the corners
    for x, z in ((0.5, 0.5), (0.5, -0.5), (-0.5, 0.5), (-0.5, -0.5)):
        o.flare("glow", "#ffffff", "#9cc0ff", size=(0.46, 0.15), at=(x, band - 0.5, z), p=(0.25, 0.3), strength=0.75, forward=0.25, upright=True)
    o.flare("glow", "#dcebff", "#5a8cf0", size=(1.2, 0.9), p=(0.0, 0.2), strength=0.45, upright=True, behind=True)
    o.sides("sheen", "#d8e8ff", "#7fa8e8", p=(0.5, 0.6), strength=0.38, grow=0.006)
    whites = ["#ffffff", "#d4e4ff", "#b4d0ff"]
    o.swarm("spark", whites, count=9, size=(0.035, 0.055), life=(0.9, 1.8), motion="out", speed=0.55, stretch=7, p=(0.5, 0.8), strength=0.9)
    o.swarm("spark", whites, count=6, size=(0.03, 0.05), life=(1, 2), motion="drift", speed=0.5, stretch=8, p=(0.4, 0.8), strength=0.7)
    o.swarm("bubble", "#c8dcff", count=3, size=(0.06, 0.12), life=(1.5, 2.5), motion="orbit", speed=0.1, p=(0.0, 0.5), strength=0.16)
    o.light = 9
    o.sound = "metal"


@ore("opal")
def opal(o):
    hues = [rgb(c) for c in ("#e80c34", "#12a038", "#2222e0", "#b820d8", "#d88420", "#50b0a8")]

    def core(s):
        """Clouds in six colours, each of which drifts around in its own circle."""
        color, total = np.zeros(s.p.shape), np.full(s.p.shape[:2], 1e-6)
        for i, hue in enumerate(hues):
            cloud = noise(warp(s.p, 0.08, 4, seed=5) + loop(s.t + i / 6, 0.12), 6, 7 + 13 * i)
            weight = np.exp(9 * cloud)
            color, total = color + hue * weight[..., None], total + weight
        gaps = noise(s.p + loop(1 - s.t, 0.1), 6, seed=94)
        return mix("#06020a", color / total[..., None], 0.1 + 0.9 * smooth(gaps, 0.25, 0.58))
    o.mesh(ball(0.485, 7), core, size=112, frames=8, frametime=16, glow=True, colors=None)

    # The edge of the glass: a soft band, and thin lights that run around on it
    o.flare("bubble", "#ff90e8", "#b060ff", size=0.79, p=(0.0, 1.0), strength=0.32)
    o.flare("ring", "#ffffff", "#ffb0f0", size=0.515, p=(0.94, 0.3), spin=15)
    # Wisps
    o.flare("rays", "#c030ff", "#3820e0", size=0.98, p=(0.52, 0.35), spin=14)
    o.flare("rays", "#20d880", "#e02070", size=0.92, p=(0.54, 0.25), spin=-18, strength=0.85)
    o.disc("ring", "#b030ff", "#2840ff", size=0.72, tilt=(38, 30), turn=16, p=(0.78, 0.22), hide=0.47, strength=0.7)
    o.disc("ring", "#ff2878", "#28d880", size=0.68, tilt=(-52, 48), turn=-20, p=(0.8, 0.2), hide=0.47, strength=0.7)
    o.disc("ring", "#30b8ff", "#e050ff", size=0.75, tilt=(12, -64), turn=12, p=(0.8, 0.2), hide=0.47, strength=0.7)
    dust = ["#ffffff", "#a0ffd0", "#ffa0e0", "#a0b0ff", "#ffe0a0"]
    o.swarm("spark", dust, count=12, size=(0.015, 0.03), life=(2, 4), motion="orbit", speed=0.25, p=(0.7, 0.0))
    o.swarm("spark", dust, count=10, size=(0.015, 0.025), life=(2, 4), area="inside", speed=0.05, p=(0.7, 0.0))
    o.light = 12
    o.sound = "glass"


@ore("divinessence")
def divinessence(o):
    def nebula(s):
        mist = noise(warp(s.p, 0.25, 3, seed=8), 3.2, seed=14)
        return alpha(ramp(mist, (0.2, "#141302"), (0.5, "#2c2a04"), (0.8, "#6a6610")), 0.45 + 0.35 * smooth(mist, 0.3, 0.7))
    # From the higher to the lower corner: the far walls are seen from inside
    o.cube(nebula, 0.998, 0.002, glow=True, colors=4, crisp=0)

    rng = np.random.default_rng(5)
    pieces, middles = [], []
    for turn in (("x", 0), ("x", 90), ("x", 180), ("x", 270), ("z", 90), ("z", 270)):
        for x in range(4):
            for z in range(4):
                angle = rng.uniform(0, math.tau)
                size = rng.uniform(0.06, 0.12)
                at = (np.array((x, z)) + 0.5 + rng.uniform(-0.22, 0.22, 2)) / 4
                points = [(at[0] + size * math.cos(angle - k), 0.996, at[1] + size * math.sin(angle - k)) for k in (0, rng.uniform(1.6, 2.2), rng.uniform(3.8, 4.6))]
                piece = Mesh(np.clip(points, 0.02, 0.996), [(0, 1, 2)]).turn(*turn)
                pieces.append(piece)
                middles.append(piece.verts.mean(0))
    middles, phases = np.array(middles), rng.random(len(middles)) * 0.4

    def shard(s):
        """Triangles in the glass that light up one after the other."""
        own = phases[((s.p[..., None, :] - middles) ** 2).sum(-1).argmin(-1)]
        return alpha(mix("#f0e868", "#fffcc8", own * 2.5), 0.9 * smooth(wave(s.t, own), 0.15, 0.7))
    o.mesh(join(*pieces), shard, size=64, frames=8, frametime=14, glow=True, colors=4)
    o.flat(frame(0.0, 1.0, 0.015), "#fff068", glow=True)

    o.flare("smoke", "#a09c18", "#3c3804", size=1.45, p=(0.5, 0.9), strength=0.5)
    o.sides("rim", "#fff26a", "#c8b800", p=(0.0, 0.3), strength=0.75)
    o.sides("plasma", "#f0e440", "#7c7408", p=(0.45, 0.0), strength=0.36)
    o.sides("veins", "#fffcb0", "#c8c020", p=(0.45, 0.3), strength=0.22)
    # The star in the middle and the arcs around it
    o.flare("rays", "#fff890", "#d8c818", size=0.95, p=(0.04, 0.9), spin=6)
    o.disc("orbit", "#fffcc0", "#e8d820", size=0.42, tilt=(62, 20), turn=35, p=(0.7, 0.2), hide=0)
    o.disc("orbit", "#fffcc0", "#e8d820", size=0.36, tilt=(-40, 40), turn=-45, p=(0.6, 0.0), hide=0)
    o.flare("star", "#ffffff", "#ffee30", size=0.62, p=(0.9, 0.25), pulse=0.4)
    for radius, x, z, seconds, size in ((0.92, 38, 14, 7, 0.44), (0.85, -30, 34, -9, 0.4), (0.36, 20, -40, 5, 0.3), (0.98, 8, -24, 11, 0.34)):
        o.flare("star", "#ffffff", "#f4e83c", size=size, p=(0.35, 0.0), orbit=(radius, x, z, seconds))
    for corner in np.ndindex(2, 2, 2):
        o.flare("star", "#fff6a0", "#e8d428", size=0.16, at=np.array(corner) * 1.03 - 0.515, p=(0.9, 0.7), pulse=0.8)
    golds = ["#fff88c", "#ffe838", "#fffcd8"]
    o.swarm("spark", golds, count=12, size=(0.025, 0.05), life=(1.5, 3), motion="out", speed=0.2, p=(0.7, 0.0))
    o.swarm("spark", golds, count=9, size=(0.022, 0.035), life=(0.8, 1.5), motion="rise", speed=0.7, stretch=6, p=(0.5, 0.7))
    o.light = 15
    o.sound = "amethyst"



def ring_of(s):
    """Which ring of pixels it is on a cube's face, counted from the border: 0 to 7."""
    return np.minimum(np.floor((0.5 - np.abs(s.uv - 0.5).max(-1)) * 16), 7)


def outline(o, grow, width, color):
    """The edges of a cube that is larger by grow, seen from inside: from outside it is a line around the shape of the block."""
    low, high = -grow, 1 + grow
    a, b = low + width, high - width
    strips, cull = [], []
    for axis, sides in enumerate((("west", "east"), ("down", "up"), ("north", "south"))):
        for at, side in zip((low, high), sides):
            for u0, v0, u1, v1 in ((low, low, high, a), (low, b, high, high), (low, a, a, b), (b, a, high, b)):
                corners = np.insert(np.array([(u0, v0), (u1, v0), (u1, v1), (u0, v1)]), axis, at, 1)
                inwards = np.cross(corners[1] - corners[0], corners[2] - corners[1])[axis] * (0.5 - at) > 0
                strips.append(Mesh(corners if inwards else corners[::-1], [(0, 1, 2, 3)]))
                cull.append(side)
    o.flat(join(*strips), color, glow=True)
    # Not where rock is beside it, as only half of the line would stick out of a wall
    o.parts[-1]["cull"] = cull


@ore("intoxium")
def intoxium(o):
    def paint(s):
        edge = ring_of(s) == 0
        value = 0.6 * fbm(warp(s.p, 0.12, 4, seed=4), 5, 2, seed=11) + (0.42 if s.n[0, 0, 1] > 0.5 else 0.12)
        color = ramp(value, (0.15, "#a80a78"), (0.4, "#d41a9e"), (0.65, "#f23cc4"), (0.95, "#ff74e2"))
        return alpha(mix(color, "#ff70dc", 0.55 * edge), np.where(edge, 0.84, 0.67))
    o.cube(paint, glow=True, inside=True, crisp=0.3, colors=6)
    # A round haze that turns slowly
    o.flare("glow", "#f00054", "#e80050", size=2.1, p=(0.4, 0.1), behind=True)
    o.flare("smoke", "#ff005c", "#a00038", size=1.4, p=(0.0, 0.9), spin=14, behind=True)
    # Four arms, in step with the shader's swirl, which turns by 31.5 degrees a second. Each cloud of smoke is two of them
    o.flare("swirl", "#ff10ec", "#c000a8", size=2.0, p=(0.8, 0.0), angle=45, strength=0.6, behind=True)
    for angle in (0, 90):
        o.flare("smoke", "#f818e0", "#a000a0", size=(0.46, 2.2), p=(0.2, 1.0), spin=31.51, angle=angle + 77, strength=0.85)
    o.swarm("smoke", ["#ff18ec", "#f000d4"], "#d000bc", count=13, size=(0.28, 0.55), life=(1.3, 2.2), motion="out", speed=0.7, area="surface", p=(0.2, 0.35), strength=0.65)
    # The block shines through what is in front of it
    o.sides("plasma", "#ff30d0", "#c81488", p=(0.5, 0.5), strength=0.55)
    o.swarm("glow", ["#ff28ee", "#ff10dc"], "#d800c0", count=10, size=(0.07, 0.17), life=(1.4, 2.4), motion="out", speed=0.8, area="surface", p=(0.2, 0.0), strength=0.8)
    o.swarm("square", ["#ff2cb4", "#ff58d8", "#d80070"], "#ff0090", count=12, size=(0.05, 0.14), life=(1.2, 2.6), motion="rise", speed=0.4, area="surface", spin=70, p=(0.4, 0.4), strength=0.85)
    o.light = 11
    o.sound = "glass"


@ore("cryotic")
def cryotic(o):
    def ice(s):
        edge = ring_of(s)
        cloud = fbm(warp(s.p, 0.2, 3, seed=7), 2.6, 2, seed=2)
        crack = ridges(warp(s.p, 0.15, 3, seed=5), 2.6, 1, seed=9)
        color = ramp(cloud - 0.5 * smooth(crack, 0.6, 0.9), (0.0, "#041c98"), (0.3, "#0c4cf0"), (0.55, "#1870ff"), (0.85, "#50b4ff"))
        color = mix(color, "#3c94ff", 0.6 * (edge == 0))
        return alpha(color, np.where(edge == 0, 0.84, 0.67))
    o.cube(ice, glow=True, crisp=0.2)
    outline(o, 0.035, 0.14, "#020a38")
    outline(o, 0.065, 0.12, "#2478ff")
    # Mist and light around it
    o.flare("glow", "#0c50ff", "#0428c0", size=1.6, p=(0.0, 0.1), strength=0.45, behind=True)
    o.flare("smoke", "#1c68f0", "#0828a0", size=1.6, p=(0.2, 1.0), behind=True)
    o.swarm("smoke", ["#2070f0", "#1450d0"], "#0828a0", count=5, size=(0.4, 0.75), life=(2.5, 4), motion="fall", speed=0.25, area="surface", p=(0.1, 0.8), strength=0.8)
    o.sides("plasma", "#38b8ff", "#0838ff", p=(0.35, 0.0), strength=0.28)
    o.sides("glitter", "#e0fcff", "#58d0ff", p=(0.1, 0.45), strength=0.8)
    o.sides("rim", "#70ccff", "#1c78ff", p=(0.12, 0.3), strength=0.45)
    # The star inside. Three of its rays are longer than the others
    o.flare("glow", "#50d0ff", "#1470ff", size=0.8, p=(0.2, 0.1), pulse=0.2, strength=0.85)
    o.flare("rays", "#c8f8ff", "#38b0ff", size=0.85, p=(0.0, 0.1), spin=5, strength=0.8)
    for angle, length, width in ((0, 1.1, 0.1), (66, 1.0, 0.15), (-62, 1.05, 0.14), (28, 0.6, 0.08)):
        o.flare("glow", "#f0ffff", "#48c0ff", size=(width, length), p=(1.0, 0.0), pulse=0.7, angle=angle)
    o.flare("star", "#ffffff", "#80dcff", size=0.75, p=(1.0, 0.0), pulse=0.25)
    # Splinters
    o.swarm("shard", ["#2c9cff", "#40bcff", "#2084ff"], "#1060ff", count=14, size=(0.026, 0.056), life=(1.0, 1.8), motion="out", speed=1.2, area="center", stretch=10, p=(0.2, 0.5))
    o.swarm("shard", ["#3ca8ff", "#80e0ff"], "#1060ff", count=5, size=(0.015, 0.028), life=(2, 4), motion="orbit", speed=0.25, stretch=7, p=(0.3, 0.5))
    o.swarm("snowflake", "#c8f4ff", "#40a8ff", count=4, size=(0.05, 0.09), life=(2, 3.5), motion="fall", speed=0.2, spin=50, p=(0.6, 0.5))
    o.light = 14
    o.sound = "glass"
