"""The ores of the obsidian layer."""
import numpy as np

from orekit import *


def lines(edge, width):
    """Lines of the same width everywhere where a field painted on a cube, such as the border distance of cells, is 0."""
    slope = np.hypot(*np.gradient(edge, 1 / len(edge)))
    slope = np.max([np.roll(slope, (i, j), (0, 1)) for i in (-1, 0, 1) for j in (-1, 0, 1)], 0)
    return smooth(edge / np.maximum(slope, 1e-3), width * 0.75, width * 0.25)


def rim(s):
    """1 on the outermost pixels of a cube's face."""
    return (np.abs(s.uv - 0.5).max(-1) > 0.5 - 1 / 16).astype(float)


def bevel(color, s, light=0.3, dark=0.35):
    """A bright border on the upper left and a dark one on the lower right, like on Minecraft's blocks of gems."""
    lower = s.uv.max(-1) > 15 / 16
    upper = (s.uv.min(-1) < 1 / 16) & ~lower
    return mix(mix(color, "#ffffff", upper * light), "#000000", lower * dark)


def facets(p, scale, seed=0, step=0.04):
    """Large chunks, each lit from the upper left: (light from 0 to 1, distance to the border)."""
    _, edge, number = cells(p, scale, seed)
    towards = np.array((-0.6, 1, 0.6)) * step
    slope = (cells(p + towards, scale, seed)[0] - cells(p - towards, scale, seed)[0]) / (2 * step * scale)
    return np.clip(0.5 + 0.35 * slope + 0.35 * (number - 0.5), 0, 1), edge


# --- Common ---


@ore("iolite")
def iolite(o):
    def paint(s):
        light, _ = facets(warp(s.p, 0.06, 4, seed=5), 2.6, seed=2)
        if s.n[0, 0, 1]:
            return bevel(ramp(light, (0.15, "#3f7fd6"), (0.5, "#69aeee"), (0.85, "#b4e2ff")), s)
        return bevel(ramp(light * 0.8 + 0.2 * s.p[..., 1], (0.15, "#20268a"), (0.5, "#3a48c0"), (0.85, "#6f8cf0")), s, 0.2)
    o.cube(paint, share="sides")
    o.sound = "glass"


@ore("ruby")
def ruby(o):
    def paint(s):
        light, edge = facets(warp(s.p, 0.06, 4, seed=1), 2.2, seed=4)
        body = ramp(light, (0.15, "#8c0514"), (0.45, "#c80e24"), (0.7, "#ee2c42"), (0.95, "#ff8088"))
        return bevel(mix(body, "#4a0410", lines(edge, 0.09) * smooth(noise(s.p, 3, seed=3), 0.5, 0.55)), s, 0.2)
    o.cube(paint)
    o.sound = "glass"


# --- Uncommon ---


@ore("onyx")
def onyx(o):
    def stone(s):
        light, edge = facets(warp(s.p, 0.1, 4, seed=2), 2.4, seed=11)
        body = ramp(light, (0.1, "#0a0d10"), (0.5, "#1b2328"), (0.9, "#46555b"))
        return mix(mix(body, "#040506", lines(edge, 0.07)), "#4a585d", rim(s) * 0.7)
    o.cube(stone)
    o.sides("veins", "#f03818", "#8c1004", p=(0.3, 0.3), strength=0.55)
    o.swarm("crescent", ["#ff6a48", "#ff3c20"], "#c81c08", count=6, size=(0.08, 0.14), life=(1.6, 3), motion="drift", speed=0.08, p=(0.2, 0.8), spin=70)


@ore("obsidian_glass")
def obsidian_glass(o):
    def glass(s):
        light, _ = facets(s.p, 2.4, seed=3)
        return mix(ramp(light, (0.2, "#0c0238"), (0.8, "#280e88")), "#5030d0", rim(s) * 0.8)
    o.cube(glass)
    rng = np.random.default_rng(5)
    shards = {"#4316d8": [], "#7a22ff": [], "#a848ff": []}
    for side in range(6):
        axis, away = side % 3, side // 3
        for i in range(12):
            middle = (np.array((i % 4, i // 4)) + 0.5 + rng.uniform(-0.3, 0.3, 2)) / (4, 3) * 0.9 + 0.05
            angle, size = rng.uniform(-0.6, 0.6) + np.pi / 2 + np.pi * (rng.random() < 0.3), rng.uniform(0.07, 0.13)
            corners = np.full((3, 3), 1.003 + 0.0015 * i if away else -0.003 - 0.0015 * i)
            for corner, (a, reach) in zip(corners, ((0, 1.7), (2.3, 0.9), (4.0, 0.9))):
                across, up = np.clip(middle + size * reach * np.array((np.cos(angle + a), np.sin(angle + a))), 0.02, 0.98)
                corner[[(2, 1), (0, 2), (0, 1)][axis][0]], corner[[(2, 1), (0, 2), (0, 1)][axis][1]] = across, up
            normal = np.cross(corners[1] - corners[0], corners[2] - corners[0])
            order = (0, 1, 2) if (normal[axis] > 0) == bool(away) else (2, 1, 0)
            shards[list(shards)[rng.integers(3)]].append(Mesh(corners, [order]))
    for color, some in shards.items():
        o.flat(join(*some), color, glow=True)
    o.sides("sheen", "#a060ff", "#5020ff", p=(0.6, 0.6), strength=0.45)
    o.swarm("shard", ["#a040ff", "#6a30ff", "#d070ff"], "#6010ff", count=6, size=(0.08, 0.16), life=(1.2, 2.6), motion="drift", speed=0.05, p=(0.2, 0.9), spin=25)
    o.sound = "glass"


@ore("bloodstone")
def bloodstone(o):
    def stone(s):
        light, _ = facets(warp(s.p, 0.06, 4, seed=1), 2.2, seed=3)
        body = mix(ramp(light, (0.1, "#070506"), (0.5, "#1a1316"), (0.9, "#3a2a2e")), "#2a1216", rim(s))
        x, y = np.floor(s.uv * 16).astype(int).transpose(2, 0, 1)
        drops = np.zeros((16, 16))
        for u, v, drop in ((2, 3, 0), (9, 2, 1), (6, 7, 2), (12, 6, 0), (2, 10, 1), (9, 11, 0), (13, 12, 2)):
            shape = ("010 111 121 010", "010 121 110", "11 21")[drop].split()
            drops[v:v + len(shape), u:u + len(shape[0])] = np.array([[int(c) for c in row] for row in shape])
        return mix(mix(body, "#a00a12", drops[y, x] == 1), "#ff3a30", drops[y, x] == 2)
    o.cube(stone, share="six", colors=9)
    rng = np.random.default_rng(21)
    thorns = []
    for axis in range(3):
        for side in (0, 1):
            for spot in ((0.2, 0.25), (0.75, 0.35), (0.4, 0.8)):
                base, away = np.zeros(3), rng.uniform(-0.6, 0.6, 3)
                base[axis - 1], base[axis - 2] = np.array(spot) + rng.uniform(-0.12, 0.12, 2)
                base[axis], away[axis] = 0.02 + 0.96 * side, 2 * side - 1
                thorns.append(spike(base, base + away * rng.uniform(0.3, 0.48), 0.04, 4))
    o.mesh(join(*thorns), lambda s: ramp(np.abs(s.p - 0.5).max(-1), (0.5, "#ff2420"), (0.6, "#8c0a14"), (0.78, "#240306")), glow=True)
    o.flare("aura", "#c80408", "#780004", size=1.1, p=(0.45, 0.8), strength=0.7, pulse=0.3)
    o.swarm("spark", ["#ff1010", "#c00408"], "#900004", count=6, size=(0.05, 0.08), life=(1, 2), motion="out", speed=0.3, stretch=6, p=(0.1, 1))


# --- Rare ---


@ore("carnelian")
def carnelian(o):
    def bands(s):
        q = warp(s.p, 0.2, 2, seed=3)
        wavy = 0.5 + 0.5 * np.sin((q @ np.array((1.0, 0.7, 1.0))) * 14)
        return ramp(wavy, (0.05, "#8c3c1c"), (0.4, "#bc5c34"), (0.7, "#dc8658"), (0.95, "#ffbe98"))

    def glass(s):
        return alpha(mix("#b05428", "#e88c5c", rim(s)), 0.25 + 0.45 * rim(s))
    o.cube(bands, 0.08, 0.92, glow=True)
    o.cube(glass, glow=True, inside=True, share="all")
    o.flare("smoke", "#ff6020", "#802404", size=1.5, p=(0.3, 1.0), strength=0.6, spin=8)
    o.flare("aura", "#ff6a28", "#c03c08", size=1.2, p=(0.35, 0.8), strength=0.5)
    o.sides("glitter", "#ffc880", "#ff9c50", p=(0.1, 1.0), strength=0.6)
    o.swarm("star", ["#ffe0a0", "#ffb868"], "#ff8030", count=8, size=(0.18, 0.34), life=(0.8, 1.8), motion="still", p=(0.4, 1))
    o.light = 7
    o.sound = "glass"


@ore("painite")
def painite(o):
    def gem(s):
        light, _ = facets(warp(s.p, 0.08, 4, seed=1), 2.4, seed=2)
        if s.n[0, 0, 1]:
            return bevel(ramp(light, (0.1, "#b40a06"), (0.5, "#ec2410"), (0.9, "#ff6a40")), s, 0.2, 0.2)
        body = ramp(1 - s.p[..., 1] + (light - 0.5) * 0.35, (0.2, "#0a0103"), (0.6, "#300307"), (1, "#8c080a"))
        pixel = np.floor(s.uv * 16)
        for u, v, size, bright in ((4, 9, 2, 1), (11, 12, 2, 0.8), (11, 5, 1, 0.8), (6, 3, 1, 0.4), (3, 14, 1, 0.7)):
            # A small star with a hollow middle
            x, y = np.abs(pixel[..., 0] - u), np.abs(pixel[..., 1] - v)
            body = mix(body, "#ff3820", ((x * y == 0) & (x + y > 0) & (x + y <= size)) * bright)
        return body
    o.cube(gem, glow=True, share="sides")
    o.flare("aura", "#ff2808", "#d00000", size=1.5, p=(0.75, 0.55))
    o.flare("rays", "#ff1808", "#b00000", size=1.5, p=(0.42, 0.7))
    o.swarm("flame", ["#ff1400", "#e00800"], "#a00000", count=5, size=(0.22, 0.42), life=(0.7, 1.4), motion="out", speed=0.25, p=(0.1, 1))
    o.bolts("#d01000", "#e00000", count=3, reach=(0.6, 1.05), width=0.26, p=(0.9, 0.8), strength=0.55)
    o.swarm("star", ["#ff3018", "#ff1008"], "#e00000", count=5, size=(0.18, 0.32), life=(1, 2), motion="drift", speed=0.08, p=(0.2, 1))
    o.light = 9
    o.sound = "glass"


# --- Master ---


@ore("sugilite")
def sugilite(o):
    def core(s):
        light, _ = facets(warp(s.p, 0.1, 4, seed=6), 2.5, seed=6)
        return ramp(light, (0.1, "#140a66"), (0.5, "#2e1cac"), (0.9, "#5a40e0"))

    def shell(s):
        return alpha(mix("#4a20e0", "#8a60ff", rim(s)), 0.2 + 0.4 * rim(s))
    o.cube(core, 0.06, 0.94, glow=True)
    o.cube(shell, glow=True, inside=True, share="all")
    o.flare("smoke", "#1a0870", "#08022c", size=1.2, p=(0.7, 0.4))
    o.flare("smoke", "#5a28ff", "#2a08c0", size=1.5, p=(0.0, 0.9), spin=-7)
    o.flare("rays", "#7a50ff", "#3a10ff", size=1.55, p=(0.36, 0.8))
    o.sides("caustic", "#7a5cff", "#3010d0", p=(0.2, 0.3), strength=0.55)
    o.sides("glitter", "#ffb0ff", "#b090ff", p=(0.5, 0.4))
    o.flare("aura", "#7040ff", "#4010ff", size=1.2, p=(0.35, 0.2), strength=0.8)
    o.swarm("spark", ["#c890ff", "#7a60ff"], "#5020ff", count=14, size=(0.04, 0.08), life=(1.5, 3), motion="out", speed=0.25)
    o.light = 12
    o.sound = "amethyst"


@ore("adurite")
def adurite(o):
    def stone(s):
        light, _ = facets(warp(s.p, 0.1, 4, seed=2), 2.4, seed=13)
        return bevel(ramp(light, (0.1, "#480408"), (0.5, "#8c0c14"), (0.9, "#d42830")), s, 0.15, 0.2)
    o.cube(stone, glow=True)
    o.flare("smoke", "#600000", "#200000", size=1.3, p=(0.6, 0.3))
    o.flare("aura", "#ff0404", "#ff0000", size=1.5, p=(0.8, 0.15))
    o.flare("glow", "#ff0400", "#ff0000", size=1.4, p=(0.5, 0.3), strength=0.8, orbit=(0.5, 25, 40, 7))
    o.flare("glow", "#ff0400", "#ff0000", size=1.1, p=(0.6, 0.3), strength=0.9, orbit=(0.6, -50, 10, 11))
    o.sides("veins", "#ff8078", "#d01010", p=(0.35, 0.15), strength=0.65)
    o.swarm("glow", ["#ff1810", "#ff3028"], "#ff0000", count=9, size=(0.12, 0.3), life=(2, 4), motion="out", speed=0.18, p=(1, 0.3))
    o.swarm("star", "#ff2818", "#ff0000", count=5, size=(0.24, 0.4), life=(1.5, 3), motion="out", speed=0.15, p=(0.3, 1), spin=20)
    o.light = 13


@ore("rhodonite")
def rhodonite(o):
    def marble(s):
        q = warp(s.p, 0.35, 2.5, seed=12)
        n = 0.6 * noise(q, 3, seed=8) + 0.4 * ridges(q, 2.5, 1, seed=6)
        return bevel(ramp(n, (0.2, "#34105c"), (0.38, "#6c28a4"), (0.55, "#9a48c8"), (0.75, "#dc94f8")), s, 0.12, 0.2)
    o.cube(marble, glow=True)
    o.flare("smoke", "#d030ff", "#6010a0", size=1.6, p=(0.1, 1.0), strength=0.4, spin=-10)
    o.flare("rays", "#d840ff", "#9010d0", size=1.6, p=(0.44, 0.9))
    o.flare("aura", "#d048ff", "#8010c0", size=1.3, p=(0.5, 0.9), strength=0.9)
    o.sides("glitter", "#ffb0ff", "#f090ff", p=(0.8, 0.35))
    o.swarm("crescent", ["#ff70ff", "#e040ff"], "#c020ff", count=10, size=(0.1, 0.17), life=(1.5, 3), motion="orbit", speed=0.35, p=(0.0, 0.9), spin=90)
    o.swarm("bubble", "#d050ff", "#a020e0", count=4, size=(0.1, 0.18), life=(2, 3.5), motion="orbit", speed=0.2, p=(0.0, 0.5))
    o.light = 12
    o.sound = "amethyst"


# --- Surreal ---


@ore("purpurite")
def purpurite(o):
    def stone(s):
        light, _ = facets(warp(s.p, 0.15, 3, seed=2), 3.2, seed=6)
        # Each of the eight stones has worn, pale edges
        inner = np.abs(np.abs(s.p - 0.5) - 0.266)
        worn = smooth(np.sort(inner, -1)[..., 1], 0.185, 0.205)
        return mix(ramp(light, (0.1, "#20146c"), (0.5, "#5030b8"), (0.9, "#9a68f0")), "#c890ff", worn * 0.6)
    low, size = (0.003, 0.535), 0.462
    o.mesh(join(*(box(x, y, z, x + size, y + size, z + size) for x in low for y in low for z in low)), stone, size=96, glow=True)
    a, b, c, d = -0.045, 0.035, 0.965, 1.045
    hoop = join(box(a, 0.455, a, d, 0.545, b), box(a, 0.455, c, d, 0.545, d), box(a, 0.455, b, b, 0.545, c), box(c, 0.455, b, d, 0.545, c))
    # Slightly different sizes, so that no two bars have a face in the same place
    o.mesh(join(hoop, hoop.turn("x", 90).scale(0.996), hoop.turn("z", 90).scale(0.992)),
           lambda s: ramp(noise(s.p, 5, seed=3), (0.2, "#d080f8"), (0.5, "#e8a8ff"), (0.8, "#ffe0ff")), glow=True)
    o.flare("smoke", "#f030ff", "#7008b0", size=1.6, p=(0.1, 1), strength=0.35, spin=-8)
    o.flare("aura", "#f840ff", "#b010f0", size=1.5, p=(0.85, 0.3), strength=0.9, pulse=0.2)
    o.flare("rays", "#ff40ff", "#b010e0", size=1.6, p=(0.45, 1.0), spin=4)
    o.sides("glitter", "#ffc0ff", "#ff80ff", p=(0.5, 0.5))
    o.disc("orbit", "#ff90ff", "#d020ff", size=1.05, tilt=(12, 0), p=(0.5, 0.2), hide=0.5)
    o.disc("orbit", "#ff90ff", "#d020ff", size=1.05, tilt=(90, 30), p=(0.5, 0.2), hide=0.5)
    o.swarm("spark", ["#ff90ff", "#e050ff"], "#c010ff", count=14, size=(0.04, 0.09), life=(1.5, 3), motion="out", speed=0.25)
    o.swarm("star", "#ffa0ff", "#e030ff", count=5, size=(0.2, 0.36), life=(1, 2), motion="still", p=(0.4, 1))
    o.light = 14
    o.sound = "amethyst"


@ore("jet")
def jet(o):
    def glass(s):
        return alpha(mix("#1c1c26", "#6a6a80", rim(s)), 0.35 + 0.4 * rim(s))
    o.cube(glass, share="all")
    o.flat(orb(radius=0.47, segments=16, rings=12), "#020203", glow=True)
    o.flare("smoke", "#8c8ca8", "#262630", size=1.6, p=(0.8, 0.9), spin=14)
    o.flare("smoke", "#606078", "#0c0c12", size=1.45, p=(0.8, 1.0), spin=-22)
    o.swarm("smoke", ["#000000", "#484856", "#747488"], "#08080c", count=14, size=(0.3, 0.55), life=(2, 4), motion="orbit", speed=0.5, p=(0.9, 1))
    o.flare("smoke", "#000000", "#000000", size=1.05, p=(1.0, 0.9))
    o.flare("ring", "#8888b0", "#44445c", size=0.82, p=(0.62, 0.8), strength=0.7)
    o.disc("ring", "#c0c0e8", "#58587a", size=1.2, tilt=(20, -14), turn=10, p=(0.72, 0.5), strength=0.5, hide=0.47)
    o.swarm("star", "#d0d0ff", "#7070c0", count=5, size=(0.14, 0.26), life=(0.8, 1.6), motion="still", p=(0.4, 1))
    o.light = 5
    o.sound = "deepslate"


@ore("erythrite")
def erythrite(o):
    def core(s):
        streak = noise(s.p, (9, 1.1, 9), seed=9) + 0.25 * noise(s.p, 6, seed=2) - 0.12 * s.n[..., 1]
        return ramp(streak, (0.6, "#050102"), (0.7, "#6c081c"), (0.8, "#e0143c"), (1, "#ff5078"))
    o.cube(core, 0.08, 0.92, glow=True, share="sides")
    o.flare("smoke", "#000000", "#000000", size=1.5, p=(0.8, 1.0))
    o.flare("smoke", "#d80030", "#300008", size=1.5, p=(0.5, 1.0), strength=0.8, spin=9)
    o.sides("glitter", "#ff2050", "#ff0830", p=(1.0, 0.5), half=0.43)
    o.swarm("smoke", ["#080002", "#700018"], "#000000", count=6, size=(0.3, 0.5), life=(2, 4), motion="drift", speed=0.15, p=(0.9, 1))
    o.swarm("spark", ["#ff1c50", "#ff3060"], "#ff0030", count=14, size=(0.04, 0.065), life=(0.8, 1.8), motion="rise", speed=0.3, stretch=14, p=(0.7, 0), strength=0.8)
    for x, z in ((-0.35, 0.4), (0.42, 0.1), (0.05, -0.4)):
        o.flare("beam", "#ff2050", "#e00030", size=(0.2, 1.0), at=(x, 0.3, z), p=(0.0, 1.0), upright=True)
    o.light = 11
    o.sound = "deepslate"


# --- Mythic ---


@ore("zefendium")
def zefendium(o):
    o.mesh(orb(radius=0.4, segments=16, rings=12), lambda s: mix("#ffffff", "#ffe0ff", smooth(noise(s.p, 4, seed=3), 0.55, 0.7)), glow=True)
    o.flare("smoke", "#500030", "#200010", size=1.5, p=(0.7, 0.3))
    o.flare("glow", "#ff20c0", "#ff0040", size=1.6, p=(0.2, 0.2), pulse=0.15)
    o.flare("rays", "#ff1040", "#e00010", size=1.6, p=(0.45, 1.0), spin=3)
    o.flare("rays", "#ff0850", "#ff0020", size=1.6, p=(0.36, 0.85), spin=-6)
    o.flare("rays", "#ff20ff", "#ff0090", size=1.55, p=(0.25, 1.0), spin=-4)
    o.flare("glow", "#ff40ff", "#ff20f0", size=1.5, p=(1, 0.1))
    o.flare("rays", "#ff70ff", "#ff20ff", size=1.3, p=(0.3, 0.9), spin=8)
    o.flare("glow", "#ffb0ff", "#ff60ff", size=1.25, p=(1, 0.1))
    o.flare("rays", "#ffffff", "#ff90ff", size=1.0, p=(0.4, 0.3), spin=6)
    o.flare("rays", "#ffffff", "#ff80ff", size=1.2, p=(0.34, 1.0), spin=-9)
    o.swarm("spark", ["#ff40c0", "#ff2060"], "#ff0060", count=14, size=(0.05, 0.09), life=(0.8, 1.6), motion="out", speed=0.9, area="center", stretch=5, p=(0.3, 1))
    o.swarm("star", ["#ff2070", "#ff40b0"], "#ff0060", count=10, size=(0.3, 0.55), life=(1.5, 3), motion="out", speed=0.3, p=(0.6, 1), strength=0.55, spin=25)
    o.light = 15
    o.sound = "froglight"


@ore("viscriol")
def viscriol(o):
    def dark(s):
        q = warp(s.p, 0.2, 4, seed=3)
        vein = smooth(ridges(q, 4, 1, seed=6), 0.55, 1) * smooth(noise(s.p, 3, seed=2), 0.35, 0.55)
        return ramp(vein, (0, "#050101"), (0.5, "#a81804"), (1, "#ff6a30"))
    o.mesh(orb(radius=0.44, segments=16, rings=12), dark, size=64, glow=True)
    o.flare("smoke", "#300200", "#100000", size=1.5, p=(0.7, 0.5))
    o.flare("glow", "#ff1800", "#c00400", size=1.6, p=(0.0, 0.2))
    o.flare("smoke", "#ff2c04", "#c00400", size=1.5, p=(0, 1), spin=8)
    o.flare("smoke", "#000000", "#000000", size=1.3, p=(1, 1))
    o.flare("smoke", "#000000", "#000000", size=1.1, p=(1, 1), spin=15)
    o.flare("rays", "#ff2400", "#d00800", size=1.5, p=(0.45, 0.3), spin=6)
    o.flare("rays", "#ff1c00", "#a00000", size=1.6, p=(0.44, 1.0), spin=-5)
    o.disc("orbit", "#ff5018", "#ff1000", size=1.05, tilt=(65, 20), turn=16, p=(0.9, 0.2), hide=0.44)
    o.disc("orbit", "#ff5018", "#ff1000", size=1.2, tilt=(-70, 35), turn=-13, p=(0.9, 0.2), hide=0.44)
    o.bolts("#e02000", "#ff1000", count=4, reach=(0.08, 0.5), width=0.12, p=(0.4, 0.8), strength=0.5)
    o.swarm("smoke", ["#ff2800", "#e01000"], "#800000", count=10, size=(0.25, 0.45), life=(1, 2), motion="out", speed=0.3, p=(0.0, 1))
    o.swarm("spark", ["#ff5a20", "#ff2a08"], "#ff1000", count=14, size=(0.05, 0.09), life=(1.5, 3), motion="orbit", speed=0.7)
    o.light = 15
    o.sound = "netherite"
