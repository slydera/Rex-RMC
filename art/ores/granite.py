"""The ores of the granite layer."""
import numpy as np

from orekit import *


# --- tools for this layer ----------------------------------------------------------------------------------------------


def side(s):
    """0, 1 or 2 for the axis that a face of a cube looks along, to draw something else on each."""
    return int(np.argmax(np.abs(s.n[0, 0])))


def shards(uv, count, size, seed, narrow=0.35):
    """Overlapping splinters that go on over the borders: (brightness of the uppermost one, a random number for it)."""
    rng = np.random.default_rng(seed)
    light, number = np.zeros(uv.shape[:-1]), np.full(uv.shape[:-1], -1.0)
    for _ in range(count):
        middle, angle, length = rng.random(2), rng.random() * np.pi * 2, size * rng.uniform(0.6, 1.3)
        along, across = np.array((np.cos(angle), np.sin(angle))), np.array((-np.sin(angle), np.cos(angle)))
        d = (uv - middle + 0.5) % 1 - 0.5
        a, b = d @ along / length + 0.5, d @ across / (length * narrow)
        tone, lean = rng.random(), rng.uniform(-0.6, 0.6)
        within = (a > 0) & (a < 1) & (np.abs(b - lean * a * 0.5) < 0.5 * (1 - a))
        light = np.where(within, 0.45 + 0.55 * tone - 0.35 * a + 0.25 * (b > lean * a * 0.5), light)
        number = np.where(within, tone, number)
    return light, number


def lumps(p, scale, seed):
    """Chunks lit from above: (from -1 on their dark side to 1 on their lit side, distance to the border, a random number for each)."""
    d, edge, number = cells(p, scale, seed)
    light = np.array((-0.5, 0.75, 0.45))
    return np.clip((cells(p + light * 0.01, scale, seed)[0] - d) / (0.01 * np.mean(scale)), -1, 1), edge, number


def plates(s, scale, seed, slant=np.eye(3), bend=0.05):
    """Stones that meet in hard lines of a pixel, for textures of 16: (whether a pixel is on such a line, light from the upper left, a random number for each)."""
    p = warp(s.p[1::3, 1::3], bend, 4, seed) @ np.transpose(slant)
    _, _, number = cells(p, scale, seed)
    near = np.pad(number, 1, mode="edge")
    line = (near[1:-1, 2:] != number) | (near[2:, 1:-1] != number)
    wide = np.pad(line, 1, constant_values=False)
    light = 1.0 * (wide[1:-1, :-2] | wide[:-2, 1:-1]) - 1.0 * (wide[1:-1, 2:] | wide[2:, 1:-1])
    return [np.repeat(np.repeat(x, 3, 0), 3, 1) for x in (line, light, number)]


def sharp(uv):
    """The middle of each pixel of a texture of 16, so that shapes get hard edges."""
    return (np.floor(uv * 16) + 0.5) / 16


def border(s):
    """How many pixels it is to the edge of the face, starting with 0."""
    return np.floor(np.minimum(s.uv, 1 - s.uv).min(-1) * 16)


def sheet(rows):
    """A thin surface through rows of points, with a front and a back."""
    points = np.asarray(rows, float)
    n, m = points.shape[:2]
    faces = [(i * m + k, i * m + k + 1, (i + 1) * m + k + 1, (i + 1) * m + k) for i in range(n - 1) for k in range(m - 1)]
    count = n * m
    return Mesh(np.concatenate([points.reshape(-1, 3)] * 2), faces + [tuple(count + i for i in reversed(f)) for f in faces])


def leaf(around, foot, tip, width, bend, steps=5):
    """A curved leaf that starts at foot and ends at tip, both (distance from the middle, height), turned around the block."""
    foot, tip = np.array(foot, float), np.array(tip, float)
    rows = []
    for k in range(steps + 1):
        t = k / steps
        out, y = foot + (tip - foot) * t + np.array((1, -1)) * bend * np.sin(np.pi * t)
        half = 0.003 + width / 2 * np.sin(np.pi * (0.12 + 0.88 * t) ** 0.8)
        rows.append([(0.5 + out, y + half * 0.45, 0.5 - half), (0.5 + out, y, 0.5), (0.5 + out, y + half * 0.45, 0.5 + half)])
    return sheet(rows).turn("y", around)


# --- ores --------------------------------------------------------------------------------------------------------------


@ore("variscite")
def variscite(o):
    slant = np.array([[0.75, 0.66, 0], [-0.66, 0.75, 0.2], [0, 0.35, 0.9]])
    def paint(s):
        lit, edge, number = lumps(warp(s.p, 0.08, 3, seed=1) @ slant.T, (2.2, 5, 2.8), seed=3)
        color = ramp(0.46 + 0.3 * lit + 0.42 * (number - 0.5), (0, "#125040"), (0.3, "#197056"), (0.55, "#239070"), (0.8, "#3cb08c"), (1, "#80e8c0"))
        return mix(color, "#0e4438", 0.8 * smooth(edge, 0.12, 0.03))
    o.cube(paint, colors=6, crisp=0.4)


@ore("peridot")
def peridot(o):
    def paint(s):
        light, _ = shards(sharp(s.uv), 40, 0.75, seed=14 + side(s), narrow=0.5)
        if side(s) == 1:
            return ramp(light, (0.1, "#184a34"), (0.4, "#286b48"), (0.7, "#3c8f60"), (1, "#84d49a"))
        return ramp(light, (0.1, "#1a4206"), (0.4, "#2b680c"), (0.65, "#409214"), (0.85, "#66bc26"), (1, "#a4ea4c"))
    o.cube(paint, colors=6, crisp=0)
    o.sides("glitter", "#e8ff90", "#90f040", p=(0.05, 0.6), strength=0.8)
    o.sound = "amethyst"


@ore("olivine")
def olivine(o):
    def paint(s):
        column = cells(s.p * (1, 0.3, 1), 7, seed=2)
        tone = 0.7 * column[2] + 0.5 * fbm(s.p, (9, 2, 9), 2, seed=5) - 0.05
        color = ramp(tone, (0, "#00ac28"), (0.35, "#00d630"), (0.7, "#06f83c"), (1, "#80ff90"))
        return mix(color, "#008c20", 0.7 * smooth(column[1], 0.12, 0.02))
    o.cube(paint, glow=True)
    o.flare("glow", "#18ff48", "#00c828", size=1.35, p=(0.0, 0.2), strength=0.75)
    o.swarm("glow", ["#58ff30", "#18f020"], count=4, size=(0.18, 0.4), life=(2, 4), motion="out", speed=0.16, p=(0.5, 0))
    o.swarm("spark", "#80ff50", "#20f020", count=2, size=(0.07, 0.12), life=(1.5, 3), motion="rise", speed=0.25)
    o.light = 6
    o.sound = "froglight"


@ore("tsavorite")
def tsavorite(o):
    def inner(s):
        p = warp(s.p, 0.25, 2.2, seed=4)
        folds = 0.5 + 0.5 * np.sin((p[..., 0] - p[..., 1] * 0.8 + p[..., 2]) * 13 + 4 * noise(p, 3, seed=7))
        if side(s) == 1:
            color = ramp(folds, (0, "#3cb868"), (0.5, "#66dc8c"), (1, "#c0ffc8"))
        else:
            color = ramp(folds, (0, "#3da01c"), (0.45, "#62cc30"), (0.8, "#94ee54"), (1, "#d8ff9c"))
        return mix(color, "#c8ff86", border(s) == 0)
    o.cube(inner, 0.125, 0.875, glow=True)
    def shell(s):
        across = np.floor(s.uv * 16)
        streak = np.isin(across[..., 0] + across[..., 1], (8, 9, 12)) & (border(s) > 1) & (across[..., 1] < 9)
        rim = border(s) == 0
        return alpha(mix(mix("#7cc850", "#f0ffe0", streak), "#8fdc62", rim), np.select([rim, streak], [0.84, 0.67], 0.34))
    o.cube(shell, share="all", inside=True, crisp=0)
    o.sides("sheen", "#e8ffc0", "#80ff40", p=(0.4, 0.6), strength=0.5)
    o.sides("glitter", "#f0ffd0", "#a0ff50", p=(0.05, 0.5), strength=0.6)
    o.light = 3
    o.sound = "glass"


@ore("wavellite")
def wavellite(o):
    def stone(s):
        line, light, number = plates(s, 3.6, 4)
        color = ramp(0.42 + 0.2 * light + 0.5 * (number - 0.5), (0, "#17403c"), (0.35, "#22544e"), (0.65, "#337168"), (1, "#5fa394"))
        return mix(color, "#112f2c", 0.7 * line)
    o.cube(stone, crisp=0.2)
    o.flare("smoke", "#4f9c84", "#234f45", size=1.0, p=(0.5, 0.8), strength=0.6)
    o.sides("veins", "#7affb8", "#18a868", p=(0.1, 0.25))
    o.swarm("smoke", ["#5fae92", "#7cc4a8"], count=6, size=(0.35, 0.55), life=(2.5, 4), motion="out", speed=0.1, p=(0.4, 0.4), strength=0.45)
    o.light = 4


@ore("uranium")
def uranium(o):
    def core(s):
        line, light, number = plates(s, 2.6, 3)
        color = ramp(0.6 + 0.2 * light + 0.4 * (number - 0.5) - 0.35 * line, (0, "#96ee40"), (0.4, "#c0ff70"), (0.75, "#dcffa0"), (1, "#f8ffdc"))
        return mix(mix(color, "#8af03a", border(s) == 1), "#3fc818", border(s) == 0)
    o.cube(core, glow=True, crisp=0.2)
    o.flare("smoke", "#0c5c08", "#031c04", size=1.2, p=(0.8, 0.4), strength=0.9)
    o.flare("glow", "#30ff10", "#18c800", size=1.55, p=(0.0, 0.2), strength=0.9, pulse=0.6)
    o.flare("aura", "#7dff30", "#18e800", size=1.2, p=(0.55, 0.0), strength=0.9)
    o.disc("orbit", "#a0ff50", "#20ff08", size=1.12, tilt=(48, 26), turn=-20, p=(0.75, 0.4))
    o.swarm("spark", ["#6dff30", "#a8ff70"], count=10, size=(0.05, 0.11), life=(1.5, 3), motion="out", speed=0.3)
    o.light = 11
    o.sound = "metal"


@ore("actinolite")
def actinolite(o):
    def fibres(s):
        rng, uv = np.random.default_rng(5 + side(s)), sharp(s.uv)
        tone = 0.22 * np.round(3 * smooth(noise(s.p, 3.5, seed=4), 0.25, 0.75)) / 3 + 0.12
        for _ in range(17):
            angle, d = rng.choice((0.6, 0.95, 2.1, 2.5)), (uv - rng.random(2) + 0.5) % 1 - 0.5
            along, across = d[..., 0] * np.cos(angle) + d[..., 1] * np.sin(angle), d[..., 1] * np.cos(angle) - d[..., 0] * np.sin(angle)
            tone = np.where((np.abs(across) < 0.032) & (np.abs(along) < 0.42), np.maximum(tone, rng.uniform(0.45, 0.9) - 0.6 * np.abs(along)), tone)
        return ramp(tone, (0.1, "#1a3535"), (0.35, "#345853"), (0.55, "#4c8076"), (0.75, "#78bca8"), (0.9, "#b0f0d8"))
    o.cube(fibres, crisp=0)
    o.flare("smoke", "#1c5c4c", "#06201c", size=1.2, p=(0.9, 0.5), strength=0.9)
    o.flare("rays", "#40e8a8", "#107c58", size=1.3, p=(0.5, 1.0), strength=0.8)
    o.sides("glitter", "#b8ffe4", "#30ffb0", p=(0.05, 0.6), strength=0.7)
    o.swarm("glyph", ["#7cffd0", "#b8ffe8"], "#20d090", count=5, size=(0.1, 0.17), life=(1, 2), motion="still", p=(1, 1))
    o.swarm("spark", ["#6fffc8", "#3fd8a0"], count=5, size=(0.04, 0.06), life=(0.8, 1.6), motion="out", speed=0.6, p=(0.3, 1), stretch=7)
    o.light = 5


@ore("zellerite")
def zellerite(o):
    def moss(s):
        line, light, number = plates(s, 3.4, 6, bend=0.1)
        color = ramp(0.4 + 0.24 * light + 0.45 * (number - 0.5), (0, "#0a2413"), (0.35, "#123a1e"), (0.65, "#1f5e30"), (1, "#3c8c48"))
        return mix(color, "#06130b", 0.85 * line)
    o.cube(moss, crisp=0.2)
    def bubbles(s):
        place = sharp(s.uv) * 16
        # A full one, a ring and a single pixel
        spots = {0: ((4, 5), (10.5, 10.5), (12.5, 3.5)), 1: ((11, 5), (4.5, 10.5), (3.5, 2.5)), 2: ((5, 11), (10.5, 5.5), (12.5, 12.5))}[side(s)]
        color, shown = np.zeros(s.p.shape), np.zeros(s.uv.shape[:-1])
        for spot, inner, outer, tone in zip(spots, (-1, 1.5, -1), (1.6, 2.3, 0.5), ("#a8f038", "#4e9c24", "#d8ff70")):
            d = np.hypot(*np.moveaxis(place - spot, -1, 0))
            within = (d > inner) & (d < outer)
            color[within], shown[within] = rgb(tone), 1
        return alpha(color, shown)
    o.cube(bubbles, -0.002, 1.002, glow=True, colors=None)
    o.flare("smoke", "#0f4a10", "#03180a", size=1.2, p=(0.8, 0.5))
    o.flare("glow", "#48d818", "#106c0c", size=1.45, p=(0.0, 0.6), strength=0.7)
    o.sides("plasma", "#6cd820", "#0a5010", p=(0.3, 0.0), strength=0.3)
    o.swarm("smoke", ["#3f8c1c", "#2a7a1c"], count=3, size=(0.3, 0.5), life=(3, 5), motion="rise", speed=0.2, area="top", p=(0.2, 0.5), strength=0.5)
    o.swarm("bubble", ["#90f030", "#5cd020"], count=6, size=(0.08, 0.2), life=(2, 3.5), motion="rise", speed=0.22, p=(0.4, 0.8))
    o.swarm("spark", ["#a8f838", "#70e020"], count=5, size=(0.07, 0.15), life=(1.5, 3), motion="rise", speed=0.3, p=(1, 0))
    o.light = 10


@ore("viridian")
def viridian(o):
    slant = np.array([[1, 0.45, 0], [0, 1, 0], [0, 0.45, 1]])
    def scales(s):
        line, light, number = plates(s, 2.3, 9, slant)
        color = ramp(0.42 + 0.16 * light + 0.5 * (number - 0.5), (0, "#0c3a20"), (0.4, "#185030"), (0.7, "#266c40"), (1, "#3c945a"))
        return mix(color, "#78d894", 0.95 * line)
    o.cube(scales, crisp=0.1)
    o.flare("smoke", "#04500e", "#011c06", size=1.5, p=(1.0, 0.2))
    o.flare("glow", "#00ff1c", "#00f818", size=1.6, p=(0.0, 0.5), strength=0.8)
    for tilt, seconds in (((20, 15), 7), ((-75, 25), -9)):
        o.flare("glow", "#10ff28", "#00f018", size=1.05, p=(0.45, 0.2), orbit=(0.78, *tilt, seconds))
    o.swarm("spark", ["#10ff30", "#08e024"], count=8, size=(0.1, 0.22), life=(2, 4), motion="orbit", speed=0.3, p=(1, 0))
    o.swarm("star", ["#30ff48", "#a0ffb0"], "#00e020", count=6, size=(0.2, 0.36), life=(1, 2), motion="out", speed=0.15, p=(0.6, 1))
    o.light = 13
    o.sound = "amethyst"


@ore("elvengreen")
def elvengreen(o):
    def depths(s):
        place, rng = sharp(s.uv) * 16, np.random.default_rng(21 + side(s))
        tone = noise(s.p, 3.2, seed=2) * 0.75 + noise(s.p, 8, seed=6) * 0.25
        color = ramp(tone, (0.2, "#054418"), (0.42, "#0b6826"), (0.6, "#138c34"), (0.8, "#28bc4c"))
        # Stars of five pixels, as if they were deep inside of it
        for k in range(6):
            middle = (np.array(((k % 2) * 8, k // 2 * 5)) + rng.integers(1, (8, 5)) + 0.5) % 16
            d = np.abs((place - middle + 8) % 16 - 8).sum(-1)
            color = np.where((d < 0.5)[..., None], rgb("#a0ffac"), np.where((d < 1.5)[..., None], rgb("#3ce45c"), color))
        return color
    o.cube(depths, crisp=0.2)
    o.flare("smoke", "#0a7a20", "#022c0a", size=1.45, p=(1.0, 0.4))
    o.flare("glow", "#18ff38", "#04c820", size=1.55, p=(0.0, 0.3), strength=0.8)
    o.disc("orbit", "#60ff70", "#08ff28", size=1.15, tilt=(24, 18), turn=-30, p=(0.6, 0.45))
    o.disc("orbit", "#60ff70", "#08ff28", size=1.05, tilt=(-66, 24), turn=-50, p=(0.55, 0.45))
    o.swarm("leaf", ["#18e838", "#50f868"], "#08c028", count=4, size=(0.09, 0.17), life=(2, 4), motion="orbit", speed=0.45, spin=70, p=(0.35, 0.8))
    o.swarm("crescent", ["#20f83c", "#50ff60"], "#08d028", count=4, size=(0.18, 0.32), life=(1.2, 2.2), motion="orbit", speed=0.7, spin=140, p=(0.3, 0.8))
    o.swarm("star", ["#20ff40", "#60ff78"], "#00e020", count=6, size=(0.16, 0.34), life=(1.5, 3), motion="rise", speed=0.35, area="top", p=(0.5, 1))
    o.light = 12
    o.sound = "wood"


@ore("promethium")
def promethium(o):
    def crystal(s):
        light, number = shards(sharp(s.uv), 40, 0.7, seed=17 + side(s), narrow=0.5)
        if side(s) == 1:
            return ramp(light, (0.1, "#083c58"), (0.45, "#1c749c"), (0.75, "#50b4d0"), (1, "#c8fbff"))
        color = ramp(light, (0.1, "#0c3018"), (0.45, "#285c30"), (0.75, "#64a45c"), (1, "#d0ffbc"))
        return mix(color, "#4a9cb4", 0.9 * (number > 0.86))
    o.cube(crystal, 0.08, 0.92, crisp=0)
    o.flare("smoke", "#0c5414", "#021c06", size=1.6, p=(1.0, 0.1))
    o.flare("glow", "#40ff38", "#18e020", size=1.6, p=(0.0, 0.3), strength=0.6)
    o.flare("rays", "#40ff38", "#18e020", size=1.6, p=(0.4, 0.6), spin=9)
    o.flare("rays", "#50ff40", "#18d820", size=1.6, p=(0.4, 0.3), spin=4)
    o.flare("rays", "#98ff80", "#28f030", size=1.55, p=(0.42, 1.0), spin=-6)
    o.sides("caustic", "#80ff50", "#20c818", p=(0.3, 0.35), strength=0.25, half=0.42)
    o.sides("rim", "#a0ff70", "#30ff28", p=(0.25, 0.3), strength=0.9, half=0.42)
    o.swarm("star", ["#b0ff90", "#70ff50"], "#30ff20", count=7, size=(0.3, 0.6), life=(0.8, 1.8), motion="still", p=(0.9, 0.2))
    o.swarm("spark", ["#d0ffb0", "#70ff60"], count=12, size=(0.04, 0.07), life=(0.7, 1.4), motion="out", speed=0.9, p=(0.4, 1), stretch=6)
    o.light = 15
    o.sound = "amethyst"


@ore("eluxant")
def eluxant(o):
    def lamp(s):
        steps = np.select([border(s) == 0, border(s) == 1, border(s) < 4, border(s) < 6], [0.0, 0.62, 0.36, 0.55], 0.8)
        speck = cells(s.p[1::3, 1::3], 9, seed=4)[2]
        lit = steps + 0.22 * (np.repeat(np.repeat(speck, 3, 0), 3, 1) - 0.5) * (steps > 0)
        return ramp(lit, (0, "#2cb838"), (0.3, "#54e050"), (0.5, "#74f46c"), (0.7, "#94fc88"), (0.95, "#c4ffb4"))
    o.cube(lamp, glow=True, crisp=0.1)
    o.flare("smoke", "#0c5c14", "#032008", size=1.35, p=(0.8, 0.2), strength=0.9)
    o.flare("glow", "#30ff38", "#18d028", size=1.6, p=(0.0, 0.3), strength=0.75, pulse=0.4)
    o.flare("rays", "#60ff60", "#18c828", size=1.4, p=(0.35, 0.1), strength=0.6, spin=8)
    o.flare("aura", "#70ff68", "#28f030", size=1.2, p=(0.6, 0.0), strength=0.7)
    o.swarm("glow", ["#30e840", "#60ff60"], "#40ff58", count=5, size=(0.14, 0.32), life=(3, 5), motion="orbit", speed=0.3, p=(0.2, 0.3))
    o.swarm("spark", ["#f0ffe8", "#d0ffc8"], "#60ff58", count=8, size=(0.09, 0.2), life=(1.5, 3), speed=0.1, p=(1, 0), strength=0.7)
    o.swarm("spark", ["#50ff50", "#30d838"], count=7, size=(0.08, 0.2), life=(2.5, 5), motion="out", speed=0.22, p=(1, 0), strength=0.8)
    o.light = 15
    o.sound = "froglight"


@ore("newtonium")
def newtonium(o):
    def web(s):
        line, light, number = plates(s, 3.6, 5)
        color = ramp(0.4 + 0.2 * light + 0.5 * (number - 0.5), (0, "#032410"), (0.4, "#06421a"), (0.75, "#0c6a28"), (1, "#189a40"))
        return mix(color, "#20c040", 0.8 * line)
    o.cube(web, 0.14, 0.86, crisp=0.1)
    def hoop(s):
        around = np.arctan2(s.p[..., 2] - 0.5, s.p[..., 0] - 0.5) / (2 * np.pi)
        return mix("#0ccc00", "#38ff1c", smooth(np.abs((around * 12) % 1 - 0.5), 0.36, 0.1))
    o.mesh(ring((0.5, 0.1, 0.5), 0.63, 0.15, 0.09, 24), hoop, size=48, colors=4, glow=True)
    o.flare("smoke", "#064c0a", "#011a04", size=1.6, p=(1.0, 0.2))
    o.flare("glow", "#18ff08", "#08b010", size=1.6, p=(0.0, 0.3), strength=0.8)
    o.swarm("smoke", ["#0ca01c", "#10701c"], count=3, size=(0.3, 0.45), life=(2.5, 4), motion="rise", speed=0.12, area="top", p=(0.0, 0.7), strength=0.6)
    o.sides("veins", "#50ff40", "#08b818", p=(0.6, 0.5), strength=0.8, half=0.36)
    for size, inner, turn in ((1.1, 0.6, 40), (1.0, 0.7, -25)):
        o.disc("ring", "#38ff10", "#10f000", size=size, at=(0, -0.4, 0), turn=turn, p=(inner, 1.0), hide=0.64)
    o.disc("orbit", "#50ff28", "#10f000", size=1.02, at=(0, -0.4, 0), turn=-60, p=(1.0, 0.0), hide=0.64)
    o.disc("orbit", "#70ff40", "#18ff00", size=1.35, tilt=(24, -14), p=(1.0, 0.0), hide=0.36)
    o.flare("glow", "#20ff08", "#10ff00", size=0.5, p=(1, 0.1), orbit=(1.21, 24, -14, 2.5))
    o.swarm("hexagon", ["#a0f018", "#60ff28"], "#30d010", count=9, size=(0.1, 0.19), life=(1.2, 2.4), motion="out", speed=0.06, p=(0.4, 0.8))
    o.swarm("spark", ["#2eff10", "#9cff70"], count=12, size=(0.04, 0.08), life=(1.5, 3), motion="orbit", speed=0.8, p=(0.4, 0.5))
    o.light = 14
    o.sound = "netherite"


@ore("prasiloudis")
def prasiloudis(o):
    middle = np.array((0.5, 0.5, 0.5))
    def petals(count, turned, foot, tip, width, bend, dark, light):
        def paint(s):
            off = ((-np.arctan2(s.p[..., 2] - 0.5, s.p[..., 0] - 0.5) - np.radians(turned)) * count / (2 * np.pi)) % 1
            r = np.hypot(s.p[..., 0] - 0.5, s.p[..., 2] - 0.5)
            return mix(dark, light, np.round(3 * (0.5 * (off < 0.5) + 0.5 * smooth(r, foot[0], tip[0]))) / 3)
        leaves = join(*[leaf(turned + i * 360 / count, foot, tip, width, bend, 6) for i in range(count)])
        o.mesh(leaves, paint, size=64, colors=None, glow=True)
    petals(8, 0, (0.1, 0.1), (0.8, 0.18), 0.3, 0.07, "#02380c", "#14a02a")
    petals(8, 22.5, (0.16, 0.1), (0.76, 0.5), 0.26, 0.13, "#034a14", "#20d43a")
    petals(4, 45, (0.26, 0.16), (0.62, 0.92), 0.28, 0.12, "#056418", "#50ff60")
    def heart(s):
        return ramp(1 - s.p[..., 1] + 0.3 * (noise(s.p, 5, seed=6) - 0.5), (0.2, "#066018"), (0.45, "#12a830"), (0.65, "#60ff78"), (0.78, "#f0fff0"))
    o.mesh(orb(middle, 0.29, 14, 10), heart, size=48, colors=6, glow=True)
    blades = [spike((0.5, 0.76, 0.5), (0.5, 1.4, 0.5), 0.035, 4)]
    for i in range(6):
        bow = [(0.01, 0.78), (0.05, 0.92), (0.12, 1.04), (0.24, 1.14)]
        rows = [[(0.5 + out, y, 0.5 - half), (0.5 + out, y, 0.5 + half)] for (out, y), half in zip(bow, (0.025, 0.035, 0.025, 0.004))]
        blades.append(sheet(rows).turn("y", i * 60 + 15))
    o.mesh(join(*blades), lambda s: mix("#e0ffe4", "#20f040", smooth(s.p[..., 1], 0.83, 1.02)), size=32, glow=True)
    o.flare("smoke", "#06541a", "#011c08", size=1.6, p=(1.0, 0.2))
    o.flare("glow", "#18ff38", "#04c01c", size=1.6, p=(0.0, 0.3), pulse=0.3)
    o.flare("rays", "#40ff58", "#08d020", size=1.6, p=(0.25, 0.7), strength=0.9, spin=5)
    for way in (-1, 1):
        o.disc("leaf", "#088820", "#10c830", size=0.52, at=(0.7 * way, -0.02, 0), tilt=(80, -52 * way), p=(0.9, 0.6), hide=0)
    o.flare("orb", "#0cc028", "#40ff60", size=0.46, p=(0.8, 0.45))
    o.flare("glow", "#c0ffc8", "#20ff40", size=(0.62, 0.42), at=(0, -0.24, 0), p=(1, 0.15))
    o.flare("beam", "#90ffa0", "#10ff30", size=(0.2, 0.65), at=(0, 0.9, 0), p=(0.5, 0.6), upright=True)
    o.flare("star", "#c0ffc8", "#20ff40", size=0.5, at=(0, 0.33, 0), p=(0.8, 0.3))
    o.swarm("spark", ["#3cff58", "#a0ffb0"], count=16, size=(0.04, 0.08), life=(2, 4), motion="out", speed=0.25, area="inside")
    o.swarm("leaf", ["#18e034", "#50f868"], "#08c028", count=6, size=(0.09, 0.16), life=(2, 4), motion="vortex", speed=0.5, spin=60, p=(0.3, 0.8))
    o.swarm("star", "#80ff90", "#10ff30", count=4, size=(0.18, 0.34), life=(1, 2), motion="rise", speed=0.2, p=(0.6, 1))
    o.light = 15
    o.sound = "amethyst"
