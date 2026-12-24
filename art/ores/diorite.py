"""The ores of the diorite layer."""
import numpy as np

from orekit import *


# Turns points, so that a pattern does not run along the edges of the block: s.p @ TILT
TILT = np.linalg.qr(np.array([[0.8, 0.6, 0.0], [-0.6, 0.8, 0.3], [0.2, -0.3, 1.0]]))[0]
# About a pixel towards the light of the painted textures, which comes from the top left
LIT = np.array((-0.055, 0.055, 0.0))


def six_sides(mesh):
    """Repeats what stands on the top of a block on all of its faces."""
    return join(mesh, mesh.turn("x", 180), *(mesh.turn("x", 90).turn("y", a) for a in (0, 90, 180, 270)))


def chunks(place, seed, scale):
    """Angular pieces with a lit and a dark edge, as in Minecraft's mineral blocks: about 0 to 1.

    place turns or stretches the points before they are cut into pieces.
    """
    def number(p):
        return cells(place(p), scale, seed)[2]

    def shade(p):
        here = number(p)
        return 0.15 + 0.6 * here + 0.25 * (number(p + LIT) != here) - 0.2 * (number(p - LIT) != here)
    return shade


def vein(p, scale, seed):
    """Distance in blocks to the nearest of some long wavy lines, as in marble."""
    e, here = 0.02, noise(p, scale, seed)
    steep = np.sqrt(sum((noise(p + e * axis, scale, seed) - here) ** 2 for axis in np.eye(3))) / e
    return np.abs(here - 0.5) / np.maximum(steep, 0.3)


def bevel(s, color, light, dark, width=1 / 16):
    """A border that makes the face look raised."""
    u, v = s.uv[..., 0], s.uv[..., 1]
    lit, shadow = np.minimum(u, v) < width, np.minimum(1 - u, 1 - v) < width
    return np.where(lit[..., None], rgb(light), np.where(shadow[..., None], rgb(dark), color))


@ore("gypsum")
def gypsum(o):
    def satin(s):
        # Broad slanted blades, each brighter towards its upper edge
        u, v = np.floor(np.moveaxis(s.uv, -1, 0) * 16)
        along = (u + 2 * v + 3) / 9
        shade = np.array((0.45, 0.75, 0.3, 0.6, 0.85, 0.4))[np.floor(along).astype(int) % 6] + 0.25 * (along % 1 < 0.2) - 0.2 * (along % 1 > 0.85)
        return bevel(s, ramp(shade, (0.1, "#93a5c9"), (0.4, "#acbddd"), (0.7, "#c3d1ec"), (1, "#eaf1ff")), "#dfe8fb", "#8a9bc0")
    o.cube(satin, share="all", crisp=0)


@ore("silver")
def silver(o):
    def metal(s):
        u, v = s.uv[..., 0], s.uv[..., 1]
        streak = u + v
        color = ramp(v, (0, "#86a9c8"), (1, "#5f7f9b"))
        color = np.where(((np.abs(streak - 0.75) < 0.1) | (np.abs(streak - 1.05) < 0.04))[..., None], rgb("#b9d8f0"), color)
        color = np.where((np.abs(streak - 1.55) < 0.07)[..., None], rgb("#94b7d4"), color)
        return bevel(s, bevel(s, color, "#7294b1", "#7294b1", 2 / 16), "#d8eefc", "#3f5a74")
    o.cube(metal, share="all", crisp=0.2)
    o.sound = "metal"


@ore("albite")
def albite(o):
    def slivers(s):
        # Each crystal is bright on the side that looks to the light and dark on the other
        q, scale = s.p @ TILT, (3.4, 5.5, 3.4)
        here, _, number = cells(q, scale, seed=4)
        lit = (cells((s.p + 0.3 * LIT) @ TILT, scale, seed=4)[0] - here) / 0.075
        return ramp(0.5 + 0.45 * np.clip(lit, -1, 1) + 0.3 * (number - 0.5), (0.05, "#7089a5"), (0.35, "#94adc7"), (0.65, "#bccfe2"), (0.95, "#f6fbff"))
    o.cube(slivers, crisp=0.4)
    o.sound = "glass"


@ore("lead")
def lead(o):
    scratches = [((0.32, 0.34), 0.5, 0.24), ((0.66, 0.6), -0.6, 0.26), ((0.3, 0.8), -0.15, 0.14)]

    def metal(s):
        color = ramp(fbm(s.p @ TILT, (2, 4, 2), 2, seed=2), (0.2, "#1b242e"), (0.5, "#2a3743"), (0.8, "#3d5164"))
        for middle, angle, reach in scratches:
            d = s.uv - middle
            along, across = d @ (np.cos(angle), np.sin(angle)), d @ (-np.sin(angle), np.cos(angle))
            color = mix(color, "#6f8ea9", (np.abs(across) < 0.028) * smooth(np.abs(along), reach, reach * 0.4))
        return bevel(s, color, "#56708a", "#141b23")
    o.cube(metal, share="all", crisp=0.3)
    o.sides("sheen", "#8fb8e0", "#2a4a70", p=(0.6, 0.5), strength=0.6)
    o.swarm("spark", ["#ffffff", "#bfe0ff"], ["#5a90c8"], count=6, size=(0.04, 0.07), life=(0.4, 0.9), motion="drift", speed=0.5, stretch=7, p=(0.3, 1))
    o.sound = "metal"


@ore("chroma_contaris")
def chroma_contaris(o):
    def pearl(s):
        folds = fbm(warp(s.p @ TILT, 0.25, 3, seed=1), (2, 4, 2), 2, seed=6)
        return ramp(folds, (0.2, "#c3cbe6"), (0.4, "#e4e8f6"), (0.55, "#ffffff"), (0.8, "#f3f1fb"))
    o.cube(pearl, colors=5, glow=True)
    o.flare("glow", "#ffffff", "#d0dcff", size=1.5, p=(0.0, 0.2))
    o.sides("rainbow", "#ffffff", p=(0.5, 0.8), strength=0.16)
    o.swarm("star", "#ffffff", ["#9fb4ff", "#d0b0ff"], count=6, size=(0.25, 0.45), life=(1.2, 2.4), motion="out", speed=0.12, p=(0.6, 1), spin=20)
    o.light = 7
    o.sound = "froglight"


@ore("howlite")
def howlite(o):
    def marble(s):
        q = warp(s.p @ TILT, 0.12, 4, seed=3)
        thick, thin = vein(q, (2.2, 1.3, 2.2), 4), vein(q, (3.4, 2.2, 3.4), 8)
        base = ramp(fbm(s.p, 3, 2, seed=9), (0.2, "#a6bcdc"), (0.5, "#ccdaee"), (0.8, "#f6faff"))
        base = mix(base, "#8fa6ca", np.maximum(smooth(thick, 0.14, 0.05), smooth(thin, 0.05, 0.03)))
        return mix(base, "#1a2130", smooth(thick, 0.04, 0.02))
    o.cube(marble, crisp=0.3)
    o.swarm("smoke", ["#1a1c26", "#262a38"], "#05060a", count=6, size=(0.22, 0.4), life=(2, 4), motion="out", speed=0.2, p=(1, 1), strength=0.6)
    o.sides("plasma", "#ffffff", "#7f9cd0", p=(0.05, 0.0), strength=0.55)


@ore("musgravite")
def musgravite(o):
    shade = chunks(lambda p: p @ TILT, 3, (3, 3, 3))

    def night(s):
        return bevel(s, ramp(shade(s.p), (0.05, "#211f2c"), (0.5, "#343142"), (0.95, "#4f4a66")), "#6a6588", "#1d1b27")
    o.cube(night, crisp=0.4)
    o.flare("glow", "#6a5ad8", "#3a2ca0", size=1.15, p=(0, 0.4), strength=0.6)
    o.sides("glitter", "#ffffff", "#c8bcff", p=(0.0, 0.9))
    o.sides("glitter", "#cfd4ff", "#8f80ff", p=(0.6, 0.4), strength=0.7)
    o.swarm("star", "#ffffff", "#8f80ff", count=6, size=(0.16, 0.34), life=(1, 2.2), motion="still", p=(0.6, 1))
    o.light = 5
    o.sound = "glass"


@ore("aegirine")
def aegirine(o):
    def silk(s):
        folds = ridges(warp(s.p @ TILT, 0.2, 2.5, seed=2), (4, 1.5, 4), 2, seed=3)
        return ramp(folds, (0.05, "#10151f"), (0.35, "#1c2740"), (0.65, "#33507f"), (0.95, "#7f9fd0"))
    o.cube(silk)
    rng = np.random.default_rng(8)
    needles = []
    for face in range(6):
        for _ in range(4):
            middle = rng.uniform(0.2, 0.8, 3)
            middle[face // 2] = 1.025 if face % 2 else -0.025
            way = rng.normal(size=3)
            way[face // 2] *= 0.3
            reach = rng.uniform(0.18, 0.36)
            way *= reach / np.linalg.norm(way)
            keep = np.arange(3) != face // 2
            middle[keep] = np.clip(middle, np.abs(way) + 0.03, 0.97 - np.abs(way))[keep]
            needles.append(spike(middle - way, middle + way, 0.02 + 0.06 * reach, 3, waist=0.5))
    o.mesh(join(*needles), lambda s: ramp(s.n @ np.array((0.3, 0.8, 0.5)), (-1, "#020203"), (0.5, "#090c13"), (1, "#2b3a55")), shade=0)
    o.flare("smoke", "#1c2740", "#05070d", size=1.05, p=(0.8, 0.7), strength=0.6)
    o.sides("caustic", "#7fb0ff", "#16337a", p=(0.0, 0.15), strength=0.55)
    o.swarm("smoke", ["#1a2236", "#0b0e17"], "#040508", count=5, size=(0.2, 0.4), life=(2, 4), motion="rise", speed=0.12, p=(1, 0.8), strength=0.8)
    o.swarm("spark", ["#a8c8ff"], "#3a6ae0", count=5, size=(0.03, 0.05), life=(1.5, 3), motion="orbit", speed=0.4, p=(0.4, 0))


@ore("osmium")
def osmium(o):
    def frost(s):
        cloud = fbm(s.p, 3, 2, seed=3)
        return ramp(cloud, (0.2, "#8399c4"), (0.4, "#b6c6e4"), (0.6, "#e6edfb"), (0.8, "#ffffff"))
    o.cube(frost, glow=True, share="all")
    o.flare("smoke", "#2a3a60", "#101830", size=1.25, p=(1, 0.3), strength=0.6)
    o.flare("glow", "#dfe8ff", "#7f9ce8", size=1.6, p=(0.0, 0.3), strength=0.4)
    o.flare("smoke", "#c0d0ff", "#5f80d8", size=1.5, p=(0, 0.6), strength=0.35, spin=10)
    o.swarm("smoke", "#dfe8ff", "#8fa8e8", count=5, size=(0.32, 0.5), life=(2.5, 4), motion="out", speed=0.15, p=(0, 0), strength=0.6)
    o.swarm("glow", "#06080e", count=8, size=(0.12, 0.28), life=(2, 4), motion="still", p=(0, 0))
    o.light = 11
    o.sound = "metal"


@ore("black_diamond")
def black_diamond(o):
    shade = chunks(lambda p: p, 5, (6, 6, 6))
    o.cube(lambda s: ramp(shade(s.p), (0.1, "#050608"), (0.5, "#161a24"), (0.75, "#333b4d"), (0.97, "#8492ab")))

    def facets(s):
        _, _, number = cells(np.round(s.n, 1), 5, seed=6)
        color = ramp(number, (0.1, "#0a0d16"), (0.4, "#1b2233"), (0.65, "#364158"), (0.85, "#6d7c99"), (0.97, "#c8d6f0"))
        return np.where((np.abs(s.n).max(-1) > 0.99)[..., None], rgb("#04050a"), color)
    angles = np.arange(8) * np.pi / 4
    girdle = [(0.5 + 0.46 * np.cos(a), 0.997, 0.5 + 0.46 * np.sin(a)) for a in angles]
    table = [(0.5 + 0.27 * np.cos(a + np.pi / 8), 1.03, 0.5 + 0.27 * np.sin(a + np.pi / 8)) for a in angles]
    sides = [(i, 8 + i, (i + 1) % 8) for i in range(8)] + [((i + 1) % 8, 8 + i, 8 + (i + 1) % 8) for i in range(8)]
    top = [(11, 10, 9, 8), (15, 12, 11, 8), (15, 14, 13, 12)]
    o.mesh(six_sides(Mesh(girdle + table, sides + top)), facets, size=128, shade=0.25)
    o.flare("smoke", "#0c1430", "#020308", size=1.2, p=(1, 0.6), strength=0.6)
    o.flare("glow", "#2a50d0", "#1838a0", size=1.3, p=(0, 0.3), strength=0.35)
    o.sides("sheen", "#c8dcff", "#2a50c0", p=(0.1, 0.9), strength=0.7, grow=0.033)
    o.sides("glitter", "#ffffff", "#8fb4ff", p=(0.3, 0.5), grow=0.034)
    o.swarm("star", "#ffffff", ["#7fa4ff", "#c0a0ff"], count=6, size=(0.25, 0.5), life=(0.8, 1.8), motion="still", p=(0.8, 1), forward=1.1)
    o.swarm("shard", ["#ffffff", "#a8c0f0"], "#5a80e0", count=8, size=(0.025, 0.05), life=(1.5, 3), motion="drift", speed=0.3, spin=160, p=(0.6, 0.6))
    o.light = 6
    o.sound = "amethyst"


@ore("quenselite")
def quenselite(o):
    shade = chunks(lambda p: warp(p, 0.06, 5, seed=2), 4, (6, 2.6, 6))
    o.cube(lambda s: ramp(shade(s.p), (0.05, "#0b0e0d"), (0.4, "#252b29"), (0.7, "#525c58"), (0.97, "#c4cec9")))
    o.flare("smoke", "#0c2a1e", "#030d08", size=1.2, p=(1, 0.6), strength=0.65)
    o.sides("plasma", "#6fc8a2", "#1a5a40", p=(0.1, 0.0), strength=0.2)
    o.flare("glow", "#7ae8b8", "#1f7a55", size=0.95, p=(0.1, 0.6), pulse=0.7, strength=0.55)
    o.flare("smoke", "#4ab888", "#0f4a32", size=1.35, p=(0.0, 1), strength=0.4, spin=8)
    o.sides("glitter", "#ffffff", "#a0ffd8", p=(0.35, 0.3))
    o.swarm("leaf", ["#ffffff", "#d8fff0"], "#40f0a0", count=9, size=(0.035, 0.07), life=(1.2, 2.6), motion="drift", speed=0.22, spin=160, p=(1, 0.9))
    o.swarm("spark", ["#d8fff0"], "#20d880", count=5, size=(0.04, 0.07), life=(1.5, 3), motion="rise", speed=0.25, p=(0.3, 0))
    o.light = 10


@ore("patronite")
def patronite(o):
    def black(s):
        fibre = fbm(s.p, (8, 2, 8), 2, seed=3)
        return ramp(fibre, (0.2, "#030406"), (0.5, "#0b1018"), (0.75, "#1a2738"), (0.95, "#38536e"))
    o.cube(black)
    o.flare("smoke", "#0a0c12", "#000000", size=1.6, p=(1, 0.7), spin=4)
    o.flare("smoke", "#10131c", "#000000", size=1.3, p=(1, 1), strength=0.9, spin=-9)
    o.sides("plasma", "#3a64a0", "#0a1630", p=(0.4, 0.0), strength=0.45)
    o.swarm("smoke", ["#000000", "#0a0d14"], "#000000", count=5, size=(0.35, 0.55), life=(2, 4), motion="out", speed=0.2, p=(1, 0.8))
    o.swarm("glow", "#05060a", count=6, size=(0.1, 0.24), life=(2, 4), motion="orbit", speed=0.45, p=(0, 0))
    o.swarm("spark", "#ffffff", "#8fa8d0", count=5, size=(0.05, 0.1), life=(1, 2.5), motion="still", p=(1, 0))
    o.light = 3
    o.sound = "deepslate"


@ore("spatializine")
def spatializine(o):
    shade = chunks(lambda p: p @ TILT, 3, (5, 5, 5))

    def dark(s):
        n = shade(s.p)
        top = ramp(n, (0.1, "#0b2f6a"), (0.5, "#1b5aa6"), (0.95, "#5aa4e6"))
        side = ramp(n, (0.1, "#06070b"), (0.5, "#14161e"), (0.95, "#343a4c"))
        return np.where((np.abs(s.n[..., 1]) > 0.5)[..., None], top, side)
    o.cube(dark)
    o.flare("smoke", "#0a0d1c", "#020309", size=1.6, p=(1, 0.4), strength=0.95)
    o.flare("glow", "#dfe6ff", "#5a74f0", size=1.6, p=(0.5, 0.2))
    o.flare("rays", "#cfdcff", "#4a64e0", size=1.6, p=(0.3, 0.6), strength=0.9)
    # Paints the block dark again, so that it stands before the light like the moon before the sun
    o.sides("plasma", "#2c3c80", "#06070e", p=(0.35, 0.9))
    o.flare("aura", "#ffffff", "#a8bcff", size=1.4, p=(0.45, 0.3))
    o.sides("glitter", "#ffffff", "#8fa8ff", p=(0.3, 0.3), strength=0.8)
    o.swarm("star", "#ffffff", ["#9fb4ff", "#c8d0ff"], count=9, size=(0.2, 0.5), life=(1.5, 3), motion="out", speed=0.3, p=(0.6, 1), spin=25)
    o.swarm("spark", ["#ffffff", "#cfdcff"], "#5a78ff", count=9, size=(0.03, 0.06), life=(2, 4), motion="orbit", speed=0.4, p=(0.4, 0))
    o.light = 14
    o.sound = "amethyst"


@ore("eluryan")
def eluryan(o):
    def snow(s):
        mist = fbm(warp(s.p, 0.2, 3, seed=2), 3, 2, seed=5)
        return bevel(s, ramp(mist, (0.2, "#7a84c8"), (0.5, "#9da6de"), (0.8, "#ccd2f8")), "#e8ebff", "#747cc0")

    def glass(s):
        edge = 0.5 - np.sort(np.abs(s.p - 0.5), -1)[..., 1]
        return mix("#5a62b0", "#9098e4", edge < 0.07)
    o.mesh(box(0.001, 0.001, 0.001, 0.999, 0.999, 0.999).flipped(), glass, size=64, glow=True)
    o.cube(snow, 0.1, 0.9, glow=True, share="all")
    o.flare("smoke", "#2a3070", "#0c1034", size=1.4, p=(1, 0.5), strength=0.5)
    o.flare("glow", "#98a6ff", "#5a6cf0", size=1.5, p=(0.0, 0.2), strength=0.55)
    o.sides("plasma", "#ffffff", "#7f8cf0", p=(0.0, 0.0), half=0.4, strength=0.2)
    o.sides("glitter", "#ffffff", "#c0ccff", p=(0.9, 0.3), half=0.4)
    o.sides("rim", "#e8ecff", "#6a78f0", p=(0.1, 0.2), strength=0.8)
    o.swarm("smoke", ["#ffffff", "#c8d0ff"], "#6a78e0", count=4, size=(0.3, 0.5), life=(3, 5), motion="out", speed=0.12, p=(0, 0.2), strength=0.7)
    o.swarm("snowflake", "#ffffff", "#8a9cff", count=5, size=(0.08, 0.14), life=(2.5, 4.5), motion="drift", speed=0.15, spin=40, p=(0, 0.6))
    o.swarm("spark", ["#ffffff", "#d0d8ff"], "#7f90ff", count=11, size=(0.03, 0.08), life=(2, 4), motion="drift", speed=0.2, p=(0.7, 0))
    o.light = 14
    o.sound = "glass"


@ore("lanthanite")
def lanthanite(o):
    def core(s):
        return ramp(fbm(s.p, 5, 2, seed=2), (0.2, "#587a46"), (0.5, "#86aa72"), (0.8, "#c4e4b0"))
    o.mesh(orb(radius=0.3, segments=16, rings=10), core, glow=True)
    o.flare("smoke", "#16240f", "#060d04", size=1.5, p=(1, 0.4), strength=0.95)
    o.flare("smoke", "#a8cc90", "#55783f", size=1.35, p=(0.3, 1), spin=7)
    o.flare("smoke", "#b4d8a0", "#5f8548", size=1.15, p=(0.5, 1), strength=0.7, spin=-12)
    o.disc("bubble", "#a8c898", "#7a9c68", size=1.2, tilt=(24, -20), turn=22, p=(0, 0.8), strength=0.22, hide=0.3)
    o.disc("ring", "#d4f0c0", "#a0c888", size=0.83, tilt=(24, -20), turn=22, p=(0.78, 0.9), hide=0.3)
    o.disc("bubble", "#a8c898", "#7a9c68", size=0.95, tilt=(66, 20), turn=-30, p=(0, 0.8), strength=0.22, hide=0.3)
    o.disc("ring", "#d4f0c0", "#a0c888", size=0.66, tilt=(66, 20), turn=-30, p=(0.76, 0.8), hide=0.3)
    o.flare("glow", "#f0ffe4", "#9cc488", size=0.5, p=(0.5, 0.2), pulse=0.3, strength=0.35)
    o.swarm("smoke", ["#a0c08c", "#7a9c68"], "#3c5a2c", count=8, size=(0.3, 0.5), life=(2.5, 4.5), motion="out", speed=0.2, p=(0, 1), area="center")
    o.swarm("spark", ["#ffffff", "#d8ffb0"], "#90d868", count=14, size=(0.03, 0.07), life=(1.5, 3), motion="orbit", speed=0.7, p=(0.4, 0.5))
    o.light = 15
    o.sound = "amethyst"


@ore("animyl")
def animyl(o):
    def star(s):
        lines = ridges(warp(s.p, 0.08, 6, seed=1), 4, 2, seed=5)
        return ramp(lines, (0.1, "#5a6cdc"), (0.4, "#8a9cf4"), (0.75, "#d0daff"), (1, "#ffffff"))
    o.mesh(orb(radius=0.4, segments=18, rings=12), star, glow=True)
    o.flare("smoke", "#0c1440", "#03051a", size=1.6, p=(1, 0.4), strength=0.9)
    o.flare("glow", "#4a68ff", "#2038d8", size=1.6, p=(0, 0.3), strength=0.6)
    o.flare("rays", "#8fa8ff", "#2a44e0", size=1.6, p=(0.36, 0.9), strength=0.9)
    o.flare("orb", "#5a78ff", "#a0b4ff", size=0.6, p=(0.3, 0.2))
    o.flare("bubble", "#7f98ff", "#3a58ff", size=0.92, p=(0, 0.4), strength=0.4)
    o.flare("glow", "#ffffff", "#a8b8ff", size=0.72, p=(1, 0.4), pulse=0.3)
    # Two small stars that run around on threads of light, as fast as the bright spot of the look "orbit"
    for tilt, radius in (((68, 24), 1.1), ((-58, 38), 0.92)):
        o.disc("orbit", "#ffffff", "#6f8cff", size=radius / 0.9, tilt=tilt, p=(1, 0), hide=0.4)
        o.flare("star", "#ffffff", "#7f98ff", size=0.6, p=(0.4, 0), orbit=(radius, *tilt, 2.5))
    o.disc("ring", "#e8eeff", "#6f8cff", size=1.18, tilt=(68, 24), p=(0.84, 0.15), strength=0.7, hide=0.4)
    o.swarm("spark", ["#ffffff", "#b5c3ff"], "#4a68ff", count=16, size=(0.03, 0.06), life=(2, 4), motion="out", speed=0.25, p=(0.4, 0))
    o.light = 15
    o.sound = "amethyst"
