"""The ores of the marble layer.

Calcite is nearly white and light is added to the picture, so most of these start with dark fog that the light can stand out against.
"""
import numpy as np

from orekit import *

# Points times this are turned a little, for patterns that run aslant
TILT = np.array([[0.85, 0.45, 0.2], [-0.45, 0.85, 0.3], [0.05, -0.35, 0.9]])
RAINBOW = ["#ff2848", "#ff8a10", "#ffe020", "#38f048", "#20c8ff", "#5060ff", "#e030ff"]


def border(s, width):
    """1 on the edge of a cube's face, 0 further than width inside."""
    return 1 - smooth(np.minimum(s.uv, 1 - s.uv).min(-1), 0, width)


def pixel(s):
    """Which of the 16 columns and rows of a face this is, as whole numbers."""
    return np.floor(s.uv[..., 0] * 16), np.floor(s.uv[..., 1] * 16)


def bevel(s, color, light, dark, amount=0.8):
    """A bright line on the upper and left edge of a face and a dark one on the others."""
    x, y = pixel(s)
    color = mix(color, dark, ((x == 15) | (y == 15)) * amount)
    return mix(color, light, (((x == 0) | (y == 0)) & (x < 15) & (y < 15)) * amount)


def cracks(uv, count, seed):
    """Like cells, but flat in uv space, where cracks get the same width everywhere: (distance to the nearest border, random number of the cell)."""
    rng = np.random.default_rng(seed)
    sites = np.stack(np.meshgrid(*[(np.arange(count + 2) - 0.5) / count] * 2), -1).reshape(-1, 2)
    sites = sites + rng.uniform(-0.42, 0.42, sites.shape) / count
    away = np.linalg.norm(uv[..., None, :] - sites, axis=-1)
    nearest = away.argmin(-1)
    home = sites[nearest]
    between = sites - home[..., None, :]
    apart = np.linalg.norm(between, axis=-1)
    border = ((home[..., None, :] + sites) / 2 - uv[..., None, :]) * between
    border = np.where(apart > 1e-9, border.sum(-1) / np.maximum(apart, 1e-9), 9)
    return border.min(-1), rng.random(len(sites))[nearest]


def line(uv, *points):
    """The distance to a line through points in uv space."""
    nearest = np.full(uv.shape[:-1], 9.0)
    for a, b in zip(np.array(points, float), np.array(points[1:], float)):
        along = np.clip((uv - a) @ (b - a) / ((b - a) @ (b - a)), 0, 1)
        nearest = np.minimum(nearest, np.linalg.norm(uv - a - along[..., None] * (b - a), axis=-1))
    return nearest


def puffs(p, *points):
    """Soft round clouds: points are (x, y, z, radius)."""
    clear = 1.0
    for x, y, z, radius in points:
        clear = clear * (1 - np.exp(-(((p - (x, y, z)) / radius) ** 2).sum(-1)))
    return 1 - clear


def rod(points, widths):
    """A square rod through points, with another width at each."""
    d = points[-1] - points[0]
    side = np.roll(d, 1) / np.linalg.norm(d)
    other = np.roll(d, 2) / np.linalg.norm(d)
    around = [side + other, other - side, -side - other, side - other]
    verts = [p + w * a for p, w in zip(points, widths) for a in around]
    faces = [(i * 4 + k, i * 4 + (k + 1) % 4, i * 4 + 4 + (k + 1) % 4, i * 4 + 4 + k) for i in range(len(points) - 1) for k in range(4)]
    return Mesh(verts, faces)


@ore("iridium")
def iridium(o):
    def metal(s):
        x, y = pixel(s)
        rows = np.array([0.62, 0.62, 0.8, 0.8, 0.8, 0.55, 0.55, 0.4, 0.4, 0.4, 0.55, 0.3, 0.3, 0.2, 0.2, 0.2])[y.astype(int)]
        shine = np.isin(x + y, (12, 13, 14, 17)) * 0.25
        color = ramp(rows + shine, (0.2, "#5b87a8"), (0.6, "#7ba8c8"), (1.05, "#b4dbf0"))
        return bevel(s, color, "#c6e6f7", "#436c8c")
    o.cube(metal, crisp=0)
    o.sound = "metal"


@ore("alabaster")
def alabaster(o):
    def stone(s):
        scratches = 0.5 * noise(s.p @ TILT, (16, 4, 10), seed=2) + 0.5 * noise(s.p @ TILT.T, (5, 14, 7), seed=3)
        color = ramp(scratches, (0.25, "#4a4341"), (0.5, "#766c68"), (0.75, "#9b908b"))
        cloud = puffs(warp(s.p, 0.06, 5, seed=4), (1, 0.8, 1, 0.3), (0.62, 0.55, 1, 0.2), (0.5, 0.25, 1, 0.15), (0.2, 0.75, 1, 0.15),
                      (1, 0.55, 0.6, 0.2), (1, 0.25, 0.3, 0.15), (0.75, 1, 0.65, 0.22), (0.3, 1, 0.3, 0.2))
        return mix(mix(color, "#d2c3b6", smooth(cloud, 0.15, 0.45)), "#fffaf0", smooth(cloud, 0.45, 0.75))
    o.cube(stone)
    o.sides("plasma", "#fff0dc", "#9a8676", p=(0.05, 0.0), strength=0.45)


@ore("bismuth")
def bismuth(o):
    colors = np.array([rgb(c) for c in ("#f468c8", "#a47cf6", "#62a8fc", "#50e8bc", "#f4ec5c", "#fca070")])

    def terraces(s):
        x, y = pixel(s)
        if s.n[0, 0, 1]:
            x, y = y, x
        # The stripes jump aside now and then, like the steps of a real bismuth crystal
        across = (x + (y > 4) + 2 * (y > 10)).astype(int) + 8
        return mix(colors[across // 3 % 6], "#ffffff", np.array([0.7, 0.35, 0.15])[across % 3])
    o.cube(terraces, colors=18, crisp=0)
    o.sides("glitter", "#ffffff", "#ffffff", p=(0.0, 1.0))
    o.sides("sheen", "#ffffff", "#ff80e0", p=(0.4, 0.7), strength=0.5)
    beads = ["#20e880", "#ff50c0", "#6080ff", "#ffb020"]
    o.swarm("glow", beads, count=6, size=(0.08, 0.22), life=(2, 4), speed=0.12, p=(0.9, 0))
    o.light = 3
    o.sound = "metal"


@ore("padparadscha")
def padparadscha(o):
    def crystal(s):
        _, edge, shade = cells(s.p @ TILT, (4, 1.6, 4), seed=4)
        color = ramp(shade, (0.1, "#a81c08"), (0.35, "#cc2e0c"), (0.65, "#ee4c16"), (0.95, "#ff7a30"))
        return mix(color, "#ffac60", smooth(edge, 0.1, 0.04) * 0.7)

    def glass(s):
        _, _, shade = cells(s.p, 3.2, seed=12)
        rim = border(s, 0.13) > 0.4
        return alpha(mix(ramp(shade, (0, "#c0583a"), (1, "#ffc890")), "#e8b070", rim), 0.17 + 0.5 * rim)
    o.cube(crystal, 0.1, 0.9, glow=True)
    o.cube(glass, inside=True)
    o.sides("glitter", "#ffe0a0", "#ffb060", p=(0.05, 0.8))
    o.sides("sheen", "#ffb870", "#ff6020", p=(0.5, 0.6), strength=0.6)
    o.light = 4
    o.sound = "glass"


@ore("schizolite")
def schizolite(o):
    def crystal(s):
        _, edge, shade = cells(s.p @ TILT, (4, 1.8, 4), seed=6)
        color = ramp(shade, (0.1, "#c8a0dc"), (0.4, "#dab8e6"), (0.65, "#e8caec"), (0.95, "#f8e2f6"))
        return mix(color, "#9868b4", smooth(edge, 0.12, 0.04) * 0.8)
    o.cube(crystal, glow=True)
    o.flare("smoke", "#8c2c5c", "#4c1038", size=1.6, p=(0.95, 0.5), strength=0.75)
    o.flare("rays", "#ffb090", "#ff5088", size=1.55, p=(0.42, 0.9), pulse=0.3)
    o.sides("light", "#d8b8f0", "#c088d8", p=(0.6, 0.0), strength=0.55)
    o.light = 6
    o.sound = "amethyst"


@ore("petalite")
def petalite(o):
    def stone(s):
        silk = 0.6 * noise(warp(s.p, 0.2, 2, seed=3) @ TILT, (3, 9, 3), seed=7) + 0.4 * noise(s.p, 5, seed=4)
        return bevel(s, ramp(silk, (0.2, "#66783e"), (0.5, "#8ea45e"), (0.8, "#b6cc80")), "#dceca4", "#566840", 0.7)
    o.cube(stone, glow=True)
    o.flare("smoke", "#8a40a0", "#4a1c64", size=1.4, p=(0.9, 0.5), strength=0.5)
    o.sides("plasma", "#fff0ff", "#b860c8", p=(0.0, 0.0), strength=0.42)
    o.sides("glitter", "#ffffff", "#ffd8ff", p=(0.0, 0.6))
    o.swarm("smoke", ["#c868e0", "#a050d0"], count=2, size=(0.3, 0.45), life=(2.5, 4), motion="rise", speed=0.12, p=(0.5, 0.2), strength=0.8)
    o.swarm("spark", ["#ffffff", "#fff080", "#f0a0ff"], count=8, size=(0.05, 0.08), life=(1, 1.8), motion="fall", speed=0.6, stretch=6, p=(0.8, 1.0))
    o.light = 7


@ore("ametrine")
def ametrine(o):
    def stone(s):
        top = s.n[0, 0, 1] > 0
        crack, shade = cracks(s.uv + 0.05 * (np.stack([noise(s.p, 6, seed=k) for k in (5, 6)], -1) - 0.5), 4, seed=4 if top else 7)
        color = ramp(0.6 * shade + 0.4 * noise(s.p, 4, seed=5), (0.2, "#4006b0"), (0.5, "#5c10d8"), (0.8, "#8a30ff"))
        return mix(mix(color, "#d088ff", 0.6 * top), "#ffcc48", crack < 0.021)
    o.cube(stone, size=32, glow=True, share="sides", crisp=0.2, colors=9)
    o.flat(frame(-0.008, 1.008, 0.03), "#ffd040", glow=True)
    o.flare("smoke", "#6a14e8", "#2c0484", size=1.6, p=(0.95, 0.8), strength=0.7)
    o.flare("aura", "#a040ff", "#5010f0", size=1.3, p=(0.6, 0.8), strength=0.8)
    o.sides("rim", "#ffc020", "#ff7000", p=(0.3, 0.7), strength=0.5)
    o.sides("glitter", "#ffe880", "#ffc030", p=(0.0, 0.9))
    o.swarm("spark", ["#ffd030", "#ffb020"], count=10, size=(0.05, 0.1), life=(2, 3.5), motion="orbit", speed=0.35, p=(0.6, 0.0))
    o.light = 10
    o.sound = "amethyst"


@ore("delectium")
def delectium(o):
    def candy(s):
        cloud = noise(warp(s.p, 0.2, 3, seed=2), 3.5, seed=8)
        color = np.select([cloud[..., None] < k for k in (0.35, 0.5, 0.65)], [rgb(c) for c in ("#e8409c", "#f860b4", "#ff88cc")], rgb("#ffb4e4"))
        return mix(color, "#d8145c", border(s, 0.12) > 0.4)
    o.cube(candy, glow=True)
    o.flare("smoke", "#b80c50", "#5c0430", size=1.6, p=(0.9, 1.0), strength=0.8)
    o.flare("aura", "#ff3080", "#e00850", size=1.3, p=(0.7, 0.5))
    o.sides("light", "#ff60b8", "#ff2080", p=(0.2, 0.3), strength=0.9)
    o.sides("plasma", "#ffffff", "#ff50b0", p=(0.12, 0.0), strength=0.9)
    pinks = ["#ff2070", "#ff50a0", "#d01050"]
    o.swarm("glow", pinks, count=6, size=(0.12, 0.31), life=(2.5, 4.5), motion="out", speed=0.16, p=(0.9, 0))
    o.swarm("spark", ["#ffb0e0", "#ff60a0"], count=8, size=(0.05, 0.1), life=(1.5, 3), motion="rise", speed=0.2, p=(0.5, 0.0))
    o.light = 13
    o.sound = "froglight"


@ore("alexandrite")
def alexandrite(o):
    def room(s):
        if s.n[0, 0, 1]:
            return mix("#2434b8", "#4854e0", noise(s.p, 3, seed=6))
        color = ramp(s.p[..., 1], (0.05, "#2c2478"), (0.5, "#40348c"), (0.95, "#6a58b8"))
        return mix(color, "#a078d0", 0.8 * puffs(s.p, (0.07, 0.75, 0.75, 0.25), (0.75, 0.75, 0.07, 0.25), (0.3, 0.3, 0.07, 0.2), (0.07, 0.3, 0.3, 0.2)))
    # From the higher to the lower corner: a room that is seen from outside
    o.cube(room, 0.92, 0.08, glow=True)
    o.cube(lambda s: alpha(mix("#2a3c9c", "#6f92ff", border(s, 0.07) > 0.3), 0.17 + 0.6 * (border(s, 0.07) > 0.3)), glow=True)
    o.cube(lambda s: mix("#10173f", "#24459a", s.n[0, 0, 1] < -0.5), 0.998, 0.002)
    o.flare("smoke", "#3428b0", "#140858", size=1.6, p=(0.95, 1.0), strength=0.75)
    o.sides("light", "#5048e0", "#2c30c0", p=(0.0, 0.0), strength=0.5)
    o.sides("glitter", "#ffffff", "#30e8ff", p=(0.35, 1.0))
    o.sides("glitter", "#ff40f0", "#a080ff", p=(0.5, 0.8))
    o.flare("star", "#ffffff", "#a090ff", size=0.6, p=(1.0, 0.6), orbit=(0.85, 25, -20, 9), pulse=0.6)
    o.swarm("star", ["#ffffff", "#e050ff", "#40e0ff"], ["#c0a0ff", "#a020ff", "#2080ff"], count=12, size=(0.12, 0.26), life=(1.5, 3), speed=0.1, p=(0.6, 1.0))
    o.light = 11
    o.sound = "glass"


@ore("theiograph")
def theiograph(o):
    def temple(s):
        x, y = pixel(s)
        aside = np.abs(x - 7.5)
        if s.n[0, 0, 1]:
            r = np.maximum(aside, np.abs(y - 7.5))
            return np.select([r[..., None] < k for k in (3, 5, 7)], [rgb(c) for c in ("#fffff0", "#fdf9a8", "#f4e640")], rgb("#c8b000"))
        # Two beams on each side that lean outwards
        lean = np.floor(y / 5)
        beams = (np.abs(aside - 3 - lean) < 1) | (aside > 6 + lean)
        color = mix("#f2f4c0", "#c4b800", beams)
        return mix(color, "#fff25a", (aside > 7) | (y == 0) | (y == 15))
    o.cube(temple, glow=True, share="sides", crisp=0.2)

    def cross(g, out):
        return join(box(0.46 - g, 0.2 - g, out - 0.03, 0.54 + g, 0.8 + g, out), box(0.3 - g, 0.54 - g, out - 0.03, 0.7 + g, 0.62 + g, out))
    for side in range(4):
        o.flat(cross(0.035, 1.006).turn("y", 90 * side), "#fffff0", glow=True)
        o.flat(cross(0, 1.014).turn("y", 90 * side), "#c8a800", glow=True)
    o.flare("smoke", "#6c5c00", "#302400", size=1.6, p=(1.0, 0.7), strength=0.75)
    o.flare("rays", "#fff040", "#ffd800", size=1.6, p=(0.42, 1.0), spin=4)
    o.flare("rays", "#ffe820", "#d8b000", size=1.5, p=(0.45, 0.3), spin=-7, strength=0.8)
    o.flare("aura", "#ffee30", "#d8b800", size=1.1, p=(0.25, 0.7), strength=0.8)
    o.sides("light", "#f0e460", "#c0b000", p=(0.4, 0.0), strength=0.55)
    o.sides("glitter", "#ffffff", "#fff080", p=(0.05, 1.0))
    o.swarm("glyph", ["#fff23a", "#ffe000"], "#ffb000", count=10, size=(0.1, 0.22), life=(2, 4), motion="out", speed=0.22, spin=25, p=(0.8, 0.8))
    o.swarm("spark", ["#fff8a0", "#ffe020"], count=10, size=(0.04, 0.07), life=(1, 2), motion="out", speed=0.4, stretch=4, p=(0.5, 1.0))
    o.light = 15
    o.sound = "froglight"


@ore("rainbonite")
def rainbonite(o):
    def jewel(s):
        _, edge, shade = cells(s.p, 2.6, seed=6)
        hue = s.t + 0.25 * shade + 0.1 * s.p[..., 1]
        color = ramp(hue % 1, *zip(np.linspace(0, 1, 8), RAINBOW + RAINBOW[:1]))
        color = brighten(color, 0.45 + 0.45 * np.floor(shade * 37 % 1 * 4) / 3)
        return mix(color, "#ffffff", 0.5 * (edge < 0.1))
    # A palette would have to do for the colours of all frames at once
    o.cube(jewel, frames=8, frametime=30, glow=True, colors=None, share="sides")
    o.flare("smoke", "#40206c", "#180838", size=1.6, p=(1.0, 0.5), strength=0.7)
    for i, color in enumerate(("#ff1838", "#18e840", "#2050ff")):
        o.flare("glow", color, color, size=1.0, p=(0.0, 0.2), strength=0.75, orbit=(0.7, 70, 20 * i, (7, -9, 11)[i]))
    o.sides("rainbow", "#ffffff", p=(0.0, 0.0), strength=0.5)
    o.disc("ring", "#ffe040", "#ff30a0", size=1.15, tilt=(20, 12), turn=10, p=(0.7, 0.6))
    o.swarm("glow", RAINBOW, count=10, size=(0.11, 0.32), life=(2.5, 5), motion="out", speed=0.15, p=(0.9, 0))
    o.swarm("spark", RAINBOW, count=10, size=(0.05, 0.1), life=(2, 3.5), motion="orbit", speed=0.5, p=(0.6, 0.3))
    o.light = 14
    o.sound = "amethyst"


@ore("prismatica")
def prismatica(o):
    def fog(s):
        mist = fbm(warp(s.p, 0.25, 3, seed=2), 2.6, 3, seed=5)
        return ramp(mist, (0.25, "#0e1018"), (0.5, "#1e2230"), (0.75, "#3c4256"), (0.95, "#6a7288"))
    # From the higher to the lower corner: the walls are seen from inside
    o.cube(fog, 0.985, 0.015, glow=True)

    rng = np.random.default_rng(3)
    rods = []
    for axis in range(3):
        for a in (0.02, 0.98):
            for b in (0.02, 0.98):
                points = np.insert(np.array([[a, b]] * 7) + rng.normal(0, 0.01, (7, 2)), axis, np.linspace(0.02, 0.98, 7), axis=1)
                points[[0, -1]] = points[[0, -1]].round() * 0.96 + 0.02
                rods.append(rod(points, rng.uniform(0.008, 0.018, 7)))
    o.flat(join(*rods), "#ffffff", glow=True)

    def core(s):
        hue = s.t + 0.25 * s.p[..., 1] / 0.2 + 0.2 * noise(s.p, 9, seed=4)
        return ramp(hue % 1, *zip(np.linspace(0, 1, 8), RAINBOW + RAINBOW[:1]))
    o.mesh(orb(radius=0.2, segments=16, rings=10), core, size=32, frames=8, frametime=20, glow=True, colors=None)
    o.flare("smoke", "#4c5474", "#181c30", size=1.5, p=(0.8, 0.8), strength=0.65)
    o.flare("rays", "#ff40c0", "#20c0ff", size=1.3, p=(0.18, 0.4), spin=10, strength=0.8)
    o.flare("glow", "#ff30a0", "#3060ff", size=0.75, p=(0.0, 0.4), strength=0.7)
    o.flare("orb", "#202020", "#ffffff", size=0.27, p=(0.7, 0.0), strength=0.5)
    o.disc("ring", "#40ffd0", "#ff50d0", size=0.46, tilt=(24, 14), turn=20, p=(0.72, 0.7), hide=0.2)
    o.flare("star", "#c0ffe0", "#20ffa0", size=0.2, p=(0.7, 1.0), orbit=(0.36, 12, 8, 4))
    o.flare("star", "#f0c0ff", "#c030ff", size=0.2, p=(0.7, 1.0), orbit=(0.36, -14, 20, -5))
    o.swarm("smoke", ["#8c98bc", "#646e94"], count=5, size=(0.25, 0.45), life=(2.5, 4), motion="rise", speed=0.2, area="top", p=(0.9, 0.7), strength=0.8)
    o.swarm("spark", ["#ffffff", *RAINBOW], count=12, size=(0.03, 0.06), life=(1.5, 3), speed=0.15, p=(0.6, 0.0))
    o.light = 13
    o.sound = "glass"


@ore("seraphrite")
def seraphrite(o):
    def stone(s):
        swirl = ridges(warp(s.p, 0.25, 3, seed=4), (4, 2.5, 4), seed=2)
        return ramp(0.6 * swirl + 0.4 * fbm(s.p, 4, seed=9), (0.1, "#3e4e6c"), (0.4, "#5e7494"), (0.65, "#8198b8"), (0.9, "#b4c6de"))
    o.cube(stone)

    def lightning(s):
        q = s.uv
        if s.n[0, 0, 1]:
            d = np.minimum(line(q, (0.05, 0.6), (0.3, 0.45), (0.5, 0.55), (0.95, 0.35)), line(q, (0.35, 0.05), (0.5, 0.55), (0.6, 0.95)))
        elif s.n[0, 0, 2]:
            d = np.minimum(line(q, (0.0, 0.1), (0.2, 0.26), (0.32, 0.2), (0.45, 0.4), (0.7, 0.46)), line(q, (0.0, 0.92), (0.14, 0.72), (0.34, 0.64)))
            d = np.minimum(d, line(q, (0.6, 0.98), (0.74, 0.8), (1.0, 0.72)))
        else:
            d = np.minimum(line(q, (0.16, 1.0), (0.33, 0.7), (0.42, 0.62), (0.52, 0.36)), line(q, (0.7, 0.32), (0.84, 0.2), (1.0, 0.1)))
            d = np.minimum(d, line(q, (0.72, 0.58), (0.86, 0.72), (1.0, 0.76)))
        return alpha(mix("#ffa814", "#fff8b8", smooth(d, 0.04, 0.02)), np.maximum(d < 0.04, 0.5 * (d < 0.08)) * (1 - 0.35 * wave(s.t)))
    o.cube(lightning, -0.003, 1.003, size=32, frames=2, frametime=12, glow=True, crisp=0.2, colors=5)

    crystals = []
    for base, tip, radius in (
            ((0.72, 0.97, 0.62), (0.78, 1.36, 0.6), 0.13), ((0.2, 0.97, 0.3), (0.16, 1.3, 0.24), 0.14), ((0.42, 0.97, 0.16), (0.42, 1.24, 0.08), 0.1),
            ((0.08, 0.97, 0.62), (0.02, 1.17, 0.66), 0.09), ((0.8, 0.97, 0.2), (0.88, 1.2, 0.12), 0.1), ((0.93, 0.97, 0.45), (1.0, 1.13, 0.45), 0.07),
            ((0.9, 0.93, 0.93), (1.05, 1.12, 1.08), 0.12), ((0.72, 0.95, 0.95), (0.7, 1.13, 1.08), 0.09), ((0.95, 0.75, 0.9), (1.2, 0.72, 1.1), 0.12),
            ((0.35, 0.68, 0.96), (0.3, 0.8, 1.26), 0.15), ((0.48, 0.6, 0.97), (0.55, 0.55, 1.18), 0.1), ((0.1, 0.62, 0.95), (-0.08, 0.62, 1.17), 0.11),
            ((0.97, 0.75, 0.35), (1.2, 0.86, 0.3), 0.12), ((0.97, 0.62, 0.25), (1.15, 0.55, 0.18), 0.09), ((0.03, 0.8, 0.3), (-0.2, 0.9, 0.25), 0.12),
            ((0.03, 0.35, 0.7), (-0.18, 0.3, 0.78), 0.11), ((0.7, 0.7, 0.03), (0.75, 0.8, -0.22), 0.12), ((0.3, 0.4, 0.03), (0.22, 0.38, -0.18), 0.11)):
        crystals.append(spike(base, tip, radius, sides=4, waist=0.35, twist=radius * 7))

    def pale(s):
        return ramp(0.5 + 0.5 * s.n[..., 1] + 0.3 * s.n[..., 0], (0, "#7484ac"), (0.5, "#bcc8e4"), (1, "#ffffff"))
    o.mesh(join(*crystals), pale, shade=0.3, near=unit_cube())
    o.flare("smoke", "#24305c", "#0c1230", size=1.6, p=(1.0, 0.8), strength=0.65)
    o.sides("light", "#4c6490", "#344870", p=(0.4, 0.0), strength=0.5, grow=0.012)
    o.flare("rays", "#ffc830", "#ff8c00", size=1.6, p=(0.42, 0.8), spin=5)
    o.flare("aura", "#ffd850", "#ff9800", size=1.35, p=(0.45, 0.7), strength=0.85)
    for x, z in ((0.25, 0.2), (-0.3, 0.3), (0.0, -0.3)):
        o.flare("beam", "#fff0a0", "#ffb000", size=(0.3, 0.45), at=(x, 0.93, z), p=(0.6, 0.7), upright=True, strength=0.8)
    o.disc("ring", "#ffe060", "#ffa010", size=1.15, tilt=(10, 8), turn=12, p=(0.78, 0.4), strength=0.8)
    o.bolts("#fffbd0", "#ffb000", count=2, reach=(0.55, 1.05), width=0.22, p=(0.7, 0.6))
    o.flare("star", "#fffbd8", "#ffc020", size=0.5, at=(0.28, 0.86, 0.1), p=(0.7, 0.3), pulse=0.6)
    o.swarm("spark", ["#ffd23a", "#fff0a0"], count=14, size=(0.04, 0.07), life=(1, 2), motion="rise", speed=0.6, stretch=4, area="top", p=(0.5, 1.0))
    o.swarm("star", "#ffffff", "#ffd040", count=10, size=(0.1, 0.2), life=(1, 2.5), speed=0.12, p=(0.6, 1.0))
    o.light = 15
    o.sound = "amethyst"


@ore("chromatite")
def chromatite(o):
    def star(s):
        return mix("#ffffff", "#d4d0ea", np.round(noise(s.p, 5, seed=3) * 3) / 3 * (1 - border(s, 0.1)))
    o.cube(star, 0.25, 0.75, glow=True)

    def veil(s):
        rim = border(s, 0.14) > 0.4
        return alpha(mix("#d8c8f4", "#ffffff", rim), 0.17 + 0.5 * rim)
    o.cube(veil, 0.18, 0.82, glow=True, share="all")
    o.flare("smoke", "#34185c", "#100428", size=1.6, p=(1.0, 1.0), strength=0.95, behind=True)
    o.flare("rays", "#40ff90", "#2080ff", size=1.6, p=(0.42, 0.1), spin=20, strength=0.8)
    o.flare("rays", "#ff9030", "#ff20c0", size=1.6, p=(0.42, 0.8), spin=-15, strength=0.8)
    # Rings of three colours that nearly match, so that they are white with coloured edges
    for i, color in enumerate(("#c04080", "#8c8430", "#4a48b0")):
        aside = np.array(((0.05, 0, -0.03), (-0.04, 0.04, 0.03), (0, -0.05, 0))[i])
        o.flare("bubble", color, color, size=1.45, at=aside, p=(0.45, 1.0), pulse=0.15)
        if i:
            o.flare("bubble", color, color, size=0.9, at=-aside * 0.6, p=(0.45, 1.0), pulse=0.2)
    o.sides("light", "#ffffff", "#f0e4ff", p=(0.5, 0.0), half=0.32)
    o.flare("star", "#ffffff", "#ffa0f0", size=0.55, at=(-0.3, 0.05, 0.3), p=(0.8, 0.5), pulse=0.5)
    beads = ["#ffe818", "#40ff50", "#ff5030", "#30a0ff"]
    o.swarm("glow", beads, count=14, size=(0.08, 0.2), life=(2, 4), motion="orbit", speed=0.5, p=(0.9, 0))
    o.swarm("spark", ["#ffffff", *RAINBOW], count=12, size=(0.04, 0.08), life=(1.5, 3), motion="orbit", speed=0.8, p=(0.6, 0.3))
    o.light = 15
    o.sound = "froglight"
