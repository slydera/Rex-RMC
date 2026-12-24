"""The ores of the basalt layer."""
import numpy as np

from orekit import *


def slanted(p, stretch=0.45, lean=0.7):
    """The point, turned a bit and stretched, so that noise makes flakes that lean to one side."""
    x, y, z = p[..., 0], p[..., 1], p[..., 2]
    along = y + lean * (x + z) * 0.7
    return np.stack([x - lean * y, along * stretch, z - lean * y], -1)


def is_top(s):
    """Whether this is the top or the bottom of a cube."""
    return abs(s.n[0, 0, 1]) > 0.5


def pixels(s):
    """The column and the row of the pixel, 0 to 15."""
    return np.floor(s.uv[..., 0] * 16), np.floor(s.uv[..., 1] * 16)


def edges(number):
    """Light and shadow of chunks, given a function (columns to the right, rows down) that tells which chunk is there:
    1 on the upper left edge of a chunk, -1 on the lower right one."""
    here = number(0, 0)
    lit = (number(-1, 0) != here) | (number(0, -1) != here)
    dark = (number(1, 0) != here) | (number(0, 1) != here)
    return np.where(dark, -1.0, np.where(lit, 1.0, 0.0))


def chunks(s, scale, seed, turn=lambda p: p):
    """Cuts a cube into chunks with sharp borders between the pixels: a random number for each, and edges()."""
    column, row = pixels(s)
    first, right, down = s.p[0, 0], s.p[0, -1] - s.p[0, 0], s.p[-1, 0] - s.p[0, 0]

    def number(x, y):
        at = first + ((column + x + 0.5) / 16)[..., None] * right + ((row + y + 0.5) / 16)[..., None] * down
        return cells(turn(at), scale, seed)[2]
    return number(0, 0), edges(number)


@ore("hemimorphite")
def hemimorphite(o):
    def flakes(s):
        number, edge = chunks(s, 4.6, 4, slanted)
        return ramp(number + 0.16 * edge, (0.05, "#14608e"), (0.3, "#1f92be"), (0.6, "#38c4e4"), (0.95, "#a4f0fc"))
    o.cube(flakes, crisp=0)


@ore("druzurite")
def druzurite(o):
    def stone(s):
        number, edge = chunks(s, 3.6, 11, lambda p: slanted(p, 0.8, -0.5))
        color = ramp(number + 0.16 * edge, (0.1, "#050a4c"), (0.5, "#0b1ca4"), (0.95, "#1a3cec"))
        flake, edge = chunks(s, 6, 5, lambda p: slanted(p, 0.6, -0.5))
        return mix(color, "#6c80d0", (flake > 0.86) * (0.8 + 0.2 * edge))
    o.cube(stone, crisp=0)
    o.sides("glitter", "#a8ccff", "#4878ff", p=(0.15, 0.4), strength=0.8)


@ore("turquenite")
def turquenite(o):
    def tiles(s):
        column, row = pixels(s)

        def tile(x, y):
            a, b = column + x, row + y
            return ((a + b) / 8, (a - b) / 8) if is_top(s) else ((2 * a + b) / 16, (a - b) / 8)
        a, b = tile(0, 0)
        dark = np.floor(a) % 2 != np.floor(b) % 2
        light = 0.55 - 0.25 * dark + 0.16 * (a % 1 < 1 / 7) - 0.12 * (a % 1 > 0.6)
        return ramp(light, (0.15, "#0c6c88"), (0.3, "#159ab2"), (0.45, "#24bccc"), (0.6, "#48e0e2"), (0.72, "#a0f6f0"))
    o.cube(tiles, crisp=0)
    o.sides("sheen", "#c0ffff", "#20d0e8", p=(0.3, 0.8), strength=0.4)
    o.swarm("spark", ["#60f0ff", "#28c8e8"], "#08a0c8", count=4, size=(0.04, 0.08), life=(1.5, 3), motion="rise", speed=0.08, p=(0.4, 0.3))
    o.sound = "glass"


@ore("yvonite")
def yvonite(o):
    def cobbles(s):
        number, edge = chunks(s, 1.8, 21)
        light = 0.35 + 0.3 * number + 0.25 * edge + 0.35 * (noise(slanted(s.p, 0.3), 7, seed=9) - 0.5)
        violet = ramp(light, (0.2, "#3f3cae"), (0.5, "#6865e6"), (0.8, "#9a96ff"))
        return mix(violet, "#242244", edge < 0)
    o.cube(cobbles, crisp=0)
    o.sides("glitter", "#a090ff", "#6a50ff", p=(0.0, 0.3), strength=0.8)
    o.swarm("spark", ["#9a80ff", "#6a58ff"], count=5, size=(0.04, 0.08), life=(2, 3.5), motion="rise", speed=0.1, p=(0.3, 0.5))
    o.sound = "deepslate"


@ore("chalcedony")
def chalcedony(o):
    def gem(s):
        n = noise(warp(s.p, 0.25, 2, seed=1), 2.2, seed=5)
        base = 0.75 if is_top(s) else 0.6 * s.p[..., 1]
        color = ramp(base + 0.25 * n, (0.1, "#1430b0"), (0.45, "#2050e0"), (0.7, "#3888f4"), (1, "#5cb4ff"))
        column, row = pixels(s)
        border = (np.minimum(column, row) == 0) * 0.6 + (np.maximum(column, row) == 15) * 0.25
        return mix(color, "#70b8ff", border)
    o.cube(gem, glow=True)
    o.flare("glow", "#1c50e8", "#1838e8", size=1.15, p=(0, 0.2), strength=0.6)
    o.sides("caustic", "#70b8ff", "#1c50e8", p=(0.0, 0.1), strength=0.3)
    o.sides("glitter", "#e0f4ff", "#8cd0ff", p=(0.5, 0.45), strength=0.9)
    o.swarm("spark", ["#a8dcff", "#5a9cff"], count=6, size=(0.03, 0.07), life=(2, 3.5), motion="rise", speed=0.12, p=(0.3, 0.2))
    o.light = 6
    o.sound = "amethyst"


@ore("bluesteel")
def bluesteel(o):
    def steel(s):
        number, edge = chunks(s, 3.4, 3, lambda p: slanted(p, 0.8, 0.4))
        color = ramp(number + 0.13 * edge, (0, "#0e3044"), (0.35, "#17506a"), (0.65, "#22708c"), (1, "#4a9cb4"))
        if is_top(s):
            color = mix(color, "#2a8cc8", 0.4)
        column, row = pixels(s)
        return mix(color, "#328fb0", 0.7 * ((np.minimum(column, row) == 0) | (np.maximum(column, row) == 15)))
    o.cube(steel, crisp=0)
    o.flare("smoke", "#062c48", "#021420", size=1.0, p=(0.6, 0.5), strength=0.7)
    o.sides("rim", "#30c8ff", "#0878c8", p=(0.0, 0.7), strength=0.4)
    o.sides("sheen", "#58d0f8", "#1080d0", p=(0.5, 1), strength=0.65)
    o.swarm("star", ["#20c0ff", "#48dcff"], ["#0868d8", "#1090f0"], count=6, size=(0.3, 0.65), life=(1.4, 2.6), motion="drift", speed=0.15, p=(0.6, 1), strength=0.9)
    o.light = 5
    o.sound = "metal"


@ore("afghanite")
def afghanite(o):
    def stone(s):
        column, row = pixels(s)
        side = 40 * s.n[..., 0] + 80 * s.n[..., 1]
        # Streaks that lean to the right
        n = noise(np.stack([(column + row) * 0.45, (column - row) * 0.14, side], -1), 1, seed=6)
        if is_top(s):
            return ramp(n, (0.2, "#8f92b8"), (0.45, "#c6c8e6"), (0.65, "#f2f2ff"))
        color = ramp(n, (0.32, "#6674d8"), (0.5, "#8090f6"), (0.68, "#a4b0ff"))
        return mix(mix(color, "#4e5680", n < 0.27), "#d4dcff", n > 0.75)
    o.cube(stone, crisp=0)
    o.sides("glitter", "#c8d4ff", "#8898ff", p=(0.0, 0.3), strength=0.7)
    o.flare("star", "#8098ff", "#3048ff", size=0.36, at=(0.26, 0.26, 0.5), p=(0.6, 1), pulse=1)
    o.swarm("shard", ["#4858ff", "#7888ff"], ["#2030e0", "#3040ff"], count=8, size=(0.04, 0.09), life=(1.5, 2.8), motion="out", speed=0.25, spin=140, p=(0.4, 0.8))
    o.light = 5


def ice_shell(steps, seed):
    """A cube of flat facets that bulges out by a random amount at each corner of a grid, less at the corners of the cube."""
    rng = np.random.default_rng(seed)
    places, verts, faces = {}, [], []

    def corner(p):
        key = tuple(np.round(p, 6))
        if key not in places:
            places[key] = len(verts)
            round_ = np.abs(p - 0.5).max() / np.linalg.norm(p - 0.5)
            verts.append(0.5 + (p - 0.5) * (1.01 + rng.uniform(0.02, 0.17) * round_ ** 2))
        return places[key]
    for top_left, bottom_left, _, top_right in FACES.values():
        start, down, right = (np.array(q, float) for q in (top_left, bottom_left, top_right))
        for i in range(steps):
            for k in range(steps):
                at = [start + (right - start) * a / steps + (down - start) * b / steps for a, b in ((i, k), (i, k + 1), (i + 1, k + 1), (i + 1, k))]
                faces.append([corner(q) for q in at])
    return Mesh(verts, faces)


@ore("cryoclase")
def cryoclase(o):
    def core(s):
        number, edge = chunks(s, 2.8, 4)
        color = ramp(0.7 * number + 0.3 * s.p[..., 1] + 0.12 * edge, (0.1, "#0c14a8"), (0.45, "#1526d4"), (0.75, "#2448f0"), (1.1, "#5c8cff"))
        return mix(color, "#3f94ff", 0.5 * is_top(s) * np.ones_like(edge))
    o.cube(core, 0.005, 0.995, glow=True, crisp=0)
    shell = ice_shell(4, seed=3)
    facets = np.random.default_rng(1).permutation(len(shell.faces))
    for part, color in ((facets[:9], (0.7, 0.88, 1, 0.5)), (facets[9:36], (0.45, 0.7, 1, 0.24)), (facets[36:], (0.35, 0.55, 1, 0.1))):
        o.flat(Mesh(shell.verts, [shell.faces[i] for i in part]), color, glow=True)
    o.flare("smoke", "#0a14a0", "#040838", size=1.3, p=(0.7, 0.8))
    o.flare("smoke", "#2838ff", "#1018d0", size=1.4, p=(0, 1), spin=6, strength=0.55)
    o.sides("glitter", "#b8d4ff", "#7098ff", p=(0.05, 0.5), half=0.535)
    o.swarm("snowflake", ["#b0d4ff", "#6c9cff"], ["#3060ff", "#4080ff"], count=8, size=(0.05, 0.12), life=(2.5, 4.5), motion="drift", speed=0.14, spin=40, p=(0.2, 0.9))
    o.swarm("smoke", ["#3a48ff", "#2030e0"], "#1010a0", count=3, size=(0.35, 0.55), life=(2.5, 4), motion="out", speed=0.12, p=(0, 1))
    o.swarm("glow", ["#a0c0ff", "#6080ff"], "#3050ff", count=3, size=(0.08, 0.14), life=(2, 3.5), motion="rise", speed=0.1, p=(1, 0.5))
    o.flare("star", "#90c0ff", "#3868ff", size=0.36, at=(0.3, 0.46, 0.5), p=(0.8, 1), pulse=1)
    o.light = 9
    o.sound = "glass"


@ore("coldfirium")
def coldfirium(o):
    def stone(s):
        number, edge = chunks(s, 3.6, 7, lambda p: slanted(p, 0.9, 0.3))
        color = ramp(number + 0.2 * edge, (-0.1, "#070c2a"), (0.3, "#101d54"), (0.7, "#1f3784"), (1.05, "#4474dc"))
        if is_top(s):
            color = mix(color, "#48b8ff", 0.75 * smooth(np.linalg.norm(s.uv - 0.5, axis=-1) + 0.3 * number, 0.7, 0.3))
        return color
    o.cube(stone, crisp=0)
    o.flare("smoke", "#0824d8", "#020c70", size=1.6, p=(0.3, 0.4))
    o.flare("rays", "#0a48ff", "#0420e0", size=1.6, p=(0.42, 0.0), strength=0.9)
    o.disc("ring", "#40b8ff", "#1060ff", size=0.95, tilt=(12, -16), turn=20, p=(0.72, 0.8))
    o.flare("flame", "#20b0ff", "#0830ff", size=(1.0, 0.75), at=(0, 1.02, 0), p=(0.2, 0.8), upright=True)
    o.flare("flame", "#40f0ff", "#0898ff", size=(0.85, 0.5), at=(0, 0.84, 0), p=(0.2, 0.4), upright=True)
    o.swarm("snowflake", ["#80d8ff", "#50a8ff"], "#1050ff", count=8, size=(0.05, 0.1), life=(2, 4), motion="orbit", speed=0.45, spin=60, p=(0.4, 0.6))
    o.swarm("glow", ["#50e0ff", "#20a0ff"], "#0860ff", count=6, size=(0.09, 0.2), life=(1.2, 2.2), motion="rise", speed=0.65, area="top", p=(0.8, 0.5))
    o.light = 13
    o.sound = "deepslate"


@ore("lavendulan")
def lavendulan(o):
    def silk(s):
        if is_top(s):
            grain = noise(s.p, (16, 1, 2.5), seed=5)
            return ramp(grain, (0.25, "#2460b4"), (0.5, "#3c86d4"), (0.75, "#6cb4f4"))
        grain = noise(s.p, (16, 1.2, 16), seed=5)
        color = ramp(grain, (0.2, "#0f1534"), (0.4, "#212e62"), (0.6, "#344884"), (0.85, "#5268ac"))
        return brighten(color, 1.25 - 0.45 * s.uv[..., 1])
    o.cube(silk)
    o.flare("smoke", "#0c2480", "#040a30", size=1.3, p=(0.6, 0.9), strength=0.7)
    o.flare("smoke", "#1c58ff", "#0a28c0", size=0.95, at=(0, -0.72, 0), p=(0, 1), spin=8, strength=0.65)
    o.flare("smoke", "#2868ff", "#0a28c0", size=0.95, at=(0, 0.7, 0), p=(0, 1), spin=-10, strength=0.5)
    o.swarm("spark", ["#58c4ff", "#90e4ff"], "#2070ff", count=9, size=(0.08, 0.13), life=(1, 1.8), motion="fall", speed=0.32, p=(0.35, 1), stretch=4)
    o.flare("beam", "#60c0ff", "#1c60f0", size=(0.45, 0.4), at=(0, 0.87, 0), p=(1, 0.6), upright=True, strength=0.9)
    o.swarm("smoke", ["#2468ff", "#1c50d8"], "#0c30b0", count=5, size=(0.35, 0.6), life=(2, 3.5), motion="drift", speed=0.25, p=(0, 1), strength=0.8)
    o.light = 9
    o.sound = "amethyst"


@ore("tanzanite")
def tanzanite(o):
    def glass(s):
        column, row = pixels(s)
        slope = column + row
        shine = np.isin(slope, (9, 10, 12)) & (np.abs(column - row) < 7) | np.isin(slope, (21, 23)) & (np.abs(column - row) < 4)
        color = ramp(noise(s.p, 3.5, seed=4), (0.2, "#050c44"), (0.8, "#0c30a0"))
        return alpha(mix(color, "#2870e0", 0.6 * shine), 0.55)
    o.flat(frame(0.0, 1.0, 0.045), "#12a4ff", glow=True)
    o.cube(glass, 0.02, 0.98, glow=True, inside=True, crisp=0)
    o.flare("smoke", "#041468", "#020834", size=1.25, p=(0.7, 0.5), strength=0.8)
    o.flare("glow", "#1058ff", "#0830ff", size=1.5, p=(0.1, 0.3), strength=0.65)
    o.sides("plasma", "#1a78ff", "#0a28d0", p=(0.0, 0.2), strength=0.9, half=0.48)
    o.disc("ring", "#28b8ff", "#4060ff", size=0.5, tilt=(20, -14), turn=-20, p=(0.15, 1), hide=0)
    o.flare("star", "#80e4ff", "#1090ff", size=0.45, p=(0.6, 0), pulse=0.5)
    o.sides("glitter", "#a0ecff", "#40b0ff", p=(0.65, 0.5), half=0.48)
    o.sides("rim", "#30c0ff", "#0860ff", p=(0.1, 0.35), strength=0.8)
    o.swarm("spark", ["#70e8ff", "#30a0ff"], count=12, size=(0.03, 0.06), life=(2, 4), motion="drift", speed=0.1, area="inside", p=(0.4, 0.2))
    o.sides("sheen", "#60c0ff", "#1060e0", p=(0.5, 0.4), strength=0.5)
    o.light = 12
    o.sound = "glass"


@ore("elysian")
def elysian(o):
    def neon(s):
        middle = np.linalg.norm(s.uv - 0.5, axis=-1) * 1.5
        color = ramp(middle + (noise(s.p, 5, seed=3) - 0.5) * 0.45, (0.3, "#00bcf0"), (0.55, "#009cf0"), (0.8, "#0478ec"), (1.0, "#0450d8"))
        column, row = pixels(s)
        return mix(color, "#0850e0", 0.6 * ((np.minimum(column, row) == 0) | (np.maximum(column, row) == 15)))
    o.cube(neon, glow=True)
    o.flare("smoke", "#021c70", "#010a38", size=1.45, p=(0.8, 0.6))
    o.flare("glow", "#0070ff", "#0038ff", size=1.6, p=(0, 0.2), strength=0.4)
    o.flare("rays", "#0090ff", "#0038ff", size=1.6, p=(0.38, 0.0), spin=4)
    o.sides("caustic", "#00f0ff", "#0070ff", p=(0.2, 0.6), strength=0.45)
    o.swarm("glow", ["#0880ff", "#00a0ff"], "#0048ff", count=8, size=(0.25, 0.45), life=(2, 3.5), motion="out", speed=0.25, p=(0.5, 0.2), strength=0.8)
    o.swarm("spark", ["#20c0ff", "#40e8ff"], "#0070ff", count=12, size=(0.06, 0.13), life=(1.5, 3), motion="out", speed=0.4, p=(0.8, 0))
    o.light = 15
    o.sound = "froglight"


@ore("nocturnite")
def nocturnite(o):
    def night(s):
        return ramp(noise(s.p, 5, seed=3), (0.3, "#01031c"), (0.5, "#030b44"), (0.7, "#071a70"))
    o.mesh(orb(radius=0.35, segments=16, rings=12), night, size=64, glow=True)
    # Turned inside out, so that only the far side shows: bright rings around the night from wherever you look
    for radius, color in ((0.42, "#30f4ff"), (0.46, "#00d0ff"), (0.5, "#0098ff")):
        o.flat(orb(radius=radius, segments=20, rings=12).flipped(), color, glow=True)
    o.flare("smoke", "#04145c", "#020828", size=1.55, p=(0.8, 0.5))
    o.flare("smoke", "#0838d0", "#041478", size=1.6, p=(0, 0.9), spin=5, strength=0.5)
    o.flare("rays", "#0098ff", "#0040ff", size=1.55, p=(0.3, 0.9))
    o.flare("rays", "#00d8ff", "#0080ff", size=1.1, p=(0.42, 0.3), spin=-6, strength=0.8)
    o.flare("bubble", "#20a0ff", "#0070ff", size=0.77, p=(0, 0.7), strength=0.7)
    # Mirrored, so that the lit side is on the right and below
    o.flare("crescent", "#10e8ff", "#0070ff", size=(-0.4, 0.4), p=(0.2, 0.35))
    o.disc("orbit", "#80f8ff", "#0080ff", size=1.05, tilt=(24, -18), p=(0.7, 0.2), hide=0.45)
    o.swarm("star", ["#40d8ff", "#80f0ff"], "#0070ff", count=10, size=(0.16, 0.36), life=(1.5, 3), motion="out", speed=0.2, p=(0.5, 1))
    o.swarm("spark", ["#20c0ff", "#60f0ff"], "#0060ff", count=12, size=(0.03, 0.07), life=(1.5, 3), motion="orbit", speed=0.5, p=(0.4, 0.3))
    o.light = 15
    o.sound = "amethyst"


@ore("nuummite")
def nuummite(o):
    def sky(s):
        return ramp(noise(s.p, 4, seed=5), (0.3, "#010118"), (0.5, "#030650"), (0.75, "#0a16a8"))

    o.mesh(orb(radius=0.37, segments=16, rings=12).flipped(), sky, glow=True)
    o.flare("smoke", "#02023c", "#010118", size=1.3, p=(1, 0.3))
    o.flare("glow", "#1830ff", "#0810ff", size=0.95, p=(0, 0.2), strength=0.7)
    o.flare("smoke", "#2050ff", "#0818ff", size=0.52, p=(0, 0.8), strength=0.8, spin=10)
    o.flare("bubble", "#2050ff", "#0818ff", size=0.64, p=(0, 1), strength=0.7)
    for size, angle in (((0.35, 1.5), 0), ((1.1, 0.28), 30), ((1.1, 0.28), -30)):
        o.flare("star", "#5088ff", "#1838ff", size=size, angle=angle, p=(1, 1))
    o.flare("bubble", "#0410e0", "#0408ff", size=1.25, p=(0.7, 1), strength=0.9)
    o.flare("ring", "#2060ff", "#5080ff", size=0.84, p=(0.84, 1), spin=-10)
    o.flare("orbit", "#90b0ff", "#1830ff", size=0.84, p=(0.8, 0.2))
    o.swarm("square", ["#2040ff", "#4878ff"], "#0810ff", count=13, size=(0.012, 0.026), life=(2, 3.5), motion="orbit", speed=0.5, p=(0.2, 1), stretch=3.5)
    o.swarm("spark", ["#80a8ff", "#3058ff"], "#0810ff", count=10, size=(0.04, 0.07), life=(1.5, 3), motion="drift", speed=0.15, area="inside", p=(0.4, 0.8), stretch=2.5)
    o.swarm("smoke", ["#1020e0", "#0818ff"], "#040880", count=3, size=(0.3, 0.5), life=(2.5, 4), motion="orbit", speed=0.2, p=(0, 1), strength=0.5)
    o.light = 13
    o.sound = "deepslate"
