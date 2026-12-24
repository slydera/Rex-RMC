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


def scratches(uv, count, seed, width=0.012, length=0.5):
    """Thin straight lines in all directions, 1 in the middle of a line."""
    rng = np.random.default_rng(seed)
    total = np.zeros(uv.shape[:-1])
    for _ in range(count):
        angle = rng.random() * np.pi
        d = (uv - rng.random(2) + 0.5) % 1 - 0.5
        along = d[..., 0] * np.cos(angle) + d[..., 1] * np.sin(angle)
        across = d[..., 1] * np.cos(angle) - d[..., 0] * np.sin(angle)
        reach = length * rng.uniform(0.3, 1) / 2
        total = np.maximum(total, rng.uniform(0.4, 1) * np.clip(1 - np.abs(across) / width, 0, 1) * np.clip(1.5 - 1.5 * np.abs(along) / reach, 0, 1))
    return total


def dots(uv, t, count, size, seed, rings=False):
    """Soft discs that swell and fade, each at its own time. With rings, they open into a ring first."""
    rng = np.random.default_rng(seed)
    total = np.zeros(uv.shape[:-1])
    for _ in range(count):
        middle, r, age = rng.random(2), size * rng.uniform(0.5, 1), (rng.random() + t) % 1
        d = np.hypot(*np.moveaxis((uv - middle + 0.5) % 1 - 0.5, -1, 0)) / r
        if rings:
            grown = 0.35 + 0.65 * age
            disc = smooth(d, grown, grown - 0.25) * (1 - smooth(age, 0.35, 0.5) * smooth(d, grown - 0.3, grown - 0.5))
        else:
            disc = smooth(d, 1, 0.55)
        total = np.maximum(total, disc * np.sin(np.pi * age))
    return total


def rounded(core, margin):
    """A cube from core to 1 - core that is grown by margin, with its edges and corners cut off."""
    corners = [np.array((i >> 2 & 1, i >> 1 & 1, i & 1)) for i in range(8)]
    verts = [core + c * (1 - 2 * core) + margin * (2 * c - 1) * np.eye(3)[axis] for c in corners for axis in range(3)]
    faces = [(i * 3, i * 3 + 1, i * 3 + 2) for i in range(8)]
    for axis, step in enumerate((4, 2, 1)):
        a, b = [k for k in range(3) if k != axis]
        u, v = (4, 2, 1)[a], (4, 2, 1)[b]
        faces += [tuple((base + k) * 3 + axis for k in (0, u, u + v, v)) for base in (0, step)]
        faces += [(k * 3 + a, k * 3 + b, (k + step) * 3 + b, (k + step) * 3 + a) for k in (0, u, v, u + v)]
    return outward(Mesh(verts, faces))


def halo(o, color, core, reach, opacity=0.12, steps=6):
    """A glow around a cube that fits every point of view: larger and larger hulls that only show their far sides."""
    hulls = [rounded(core, reach * ((k + 1) / steps) ** 1.4).flipped() for k in range(steps)]
    o.flat(join(*hulls), [*rgb(color), opacity], glow=True)


def sheet(rows):
    """A thin surface through rows of points, with a front and a back."""
    points = np.asarray(rows, float)
    n, m = points.shape[:2]
    faces = [(i * m + k, i * m + k + 1, (i + 1) * m + k + 1, (i + 1) * m + k) for i in range(n - 1) for k in range(m - 1)]
    count = n * m
    return Mesh(np.concatenate([points.reshape(-1, 3)] * 2), faces + [tuple(count + i for i in reversed(f)) for f in faces])


def crescent(radius, width, sweep, steps=6):
    """A blade that lies around the middle of the block, widest in its middle. Turn it with .turn()."""
    rows = []
    for k in range(steps + 1):
        angle = np.radians(sweep) * (k / steps - 0.5)
        half = 0.002 + width / 2 * np.sin(np.pi * k / steps)
        rows.append([(0.5 + r * np.cos(angle), 0.5, 0.5 + r * np.sin(angle)) for r in (radius - half * 1.6, radius + half * 0.4)])
    return sheet(rows)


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
        grain = fbm(warp(s.p, 0.1, 4, seed=1) @ slant.T, (6, 18, 9), 2, seed=3)
        cloud = fbm(s.p, 4, 2, seed=8)
        color = ramp(0.75 * grain + 0.25 * cloud, (0.2, "#10543f"), (0.42, "#1b7558"), (0.6, "#268c6c"), (0.8, "#58c49d"))
        return color * (1 - 0.4 * smooth(ridges(s.p, 4, 1, seed=12), 0.9, 1))[..., None]
    o.cube(paint)


@ore("peridot")
def peridot(o):
    def paint(s):
        light, _ = shards(s.uv, 110, 0.32, seed=11 + side(s), narrow=0.42)
        glint, _ = shards(s.uv, 5, 0.09, seed=40 + side(s), narrow=0.8)
        color = ramp(light, (0, "#235208"), (0.3, "#2f720c"), (0.7, "#55a81c"), (1, "#97dd3a"))
        return mix(color, "#f2ffb8", glint > 0)
    o.cube(paint, size=64)
    o.sound = "amethyst"


@ore("olivine")
def olivine(o):
    def paint(s):
        fibre = fbm(s.p, (15, 2, 15), 2, seed=2)
        return ramp(fibre + 0.3 * (noise(s.p, 2.5, seed=5) - 0.5), (0.1, "#00c22c"), (0.4, "#00ea3c"), (0.65, "#08ff4a"), (1, "#5cff86"))
    o.cube(paint, glow=True)
    o.particles("glow", ["#28ff50", "#0fd83a"], size=(0.06, 0.2), count=2, life=(30, 60), motion="drift", speed=0.012)
    o.light = 3
    o.sound = "froglight"


@ore("tsavorite")
def tsavorite(o):
    def inner(s):
        p = warp(s.p, 0.3, 2.2, seed=4)
        along = p[..., 0] - p[..., 1] * 0.8 + p[..., 2]
        folds = 0.5 + 0.5 * np.sin(along * 13 + 4 * noise(p, 3, seed=7))
        color = ramp(folds, (0, "#52c42c"), (0.5, "#6fe03c"), (0.85, "#a0f560"), (1, "#d6ff9c"))
        rim = np.minimum(s.uv, 1 - s.uv).min(-1) < 0.05
        return mix(color, "#b4fb6c", 0.8 * rim)
    o.cube(inner, 0.085, 0.915)
    def shell(s):
        rim = np.minimum(s.uv, 1 - s.uv).min(-1) < 0.035
        return alpha(mix("#8fdc62", "#cdf7a4", rim), np.where(rim, 0.7, 0.36))
    o.cube(shell, share="all", inside=True)
    o.sound = "glass"


@ore("wavellite")
def wavellite(o):
    def stone(s):
        return ramp(fbm(s.p, 7, 3, seed=2), (0.15, "#1d4c48"), (0.5, "#326f66"), (0.9, "#63a596"))
    def veins(s):
        p = warp(s.p, 0.16, 3, seed=6)
        _, edge, _ = cells(p, 2.5, seed=15)
        bright = smooth(edge, 0.085, 0.045)
        faint = smooth(cells(warp(s.p, 0.2, 2, seed=9), 1.9, seed=21)[1], 0.05, 0.025)
        return alpha(mix("#4fae8a", "#a4ffd4", bright), np.maximum(bright, faint * 0.8))
    o.cube(stone)
    o.cube(veins, -0.003, 1.003, size=64, glow=True)
    o.particles("smoke", ["#7fc4a8", "#a9ddc6"], size=(0.12, 0.25), count=2, life=(40, 70), motion="drift", speed=0.008)


@ore("uranium")
def uranium(o):
    def core(s):
        hot = fbm(s.p + loop(s.t, 0.12), 4, 2, seed=3)
        edge = np.minimum(s.uv, 1 - s.uv).min(-1)
        return mix(ramp(hot, (0.2, "#cdff78"), (0.5, "#deffa0"), (0.9, "#f8ffd8")), "#8dff3c", 0.8 * smooth(edge, 0.05, 0.01))
    o.cube(core, 0.12, 0.88, frames=8, frametime=5, glow=True, share="all")
    halo(o, "#22ff08", 0.12, 0.13, 0.33, 5)
    arcs = [crescent(0.7, 0.05, 75).turn("y", start).turn("x", tilt) for tilt, start in ((70, 40), (-55, 170), (15, 290))]
    o.flat(join(*arcs), [*rgb("#4dff20"), 0.7], glow=True)
    o.particles("spark", ["#8dff50", "#c8ff9a"], size=(0.02, 0.05), count=4, life=(30, 60), motion="drift", speed=0.02)
    o.particles("glow", "#38ff10", size=(0.95, 1.1), count=1, life=(50, 70), motion="still", area="center")
    o.light = 7
    o.sound = "metal"


@ore("actinolite")
def actinolite(o):
    def fibres(s):
        base = ramp(fbm(s.p, 5, 2, seed=4), (0.1, "#223f3f"), (0.5, "#365f5b"), (0.9, "#4f7c74"))
        lines = scratches(s.uv, 170, seed=3 + side(s), width=0.012, length=0.6)
        return mix(base, "#8fd8bf", 0.65 * lines)
    o.cube(fibres, size=64)
    def flecks(s):
        light, number = shards(s.uv, 24, 0.11, seed=33, narrow=0.6)
        shown = smooth(wave(s.t, number * 7), 0.45, 0.75) * (light > 0)
        return alpha(ramp(light, (0.2, "#8df0cf"), (1, "#eafff6")), shown)
    o.cube(flecks, -0.003, 1.003, size=64, frames=8, frametime=5, glow=True, share="all")
    o.particles("streak", ["#6fd8b0", "#3f9f7f"], size=(0.06, 0.14), count=5, life=(20, 40), motion="out", speed=0.004, spin=3)
    o.particles("shard", ["#b8ffe4", "#7fe8c4"], size=(0.02, 0.04), count=2, life=(20, 40), motion="drift", speed=0.02, spin=6)
    o.light = 3


@ore("zellerite")
def zellerite(o):
    def moss(s):
        n = fbm(warp(s.p, 0.1, 5, seed=3), (9, 6, 9), 3, seed=6)
        return ramp(n, (0.15, "#0a1c12"), (0.45, "#123a20"), (0.7, "#1d5c2d"), (0.95, "#3a8a40"))
    o.cube(moss)
    def bubbles(s):
        shown = dots(s.uv, s.t, 13, 0.1, seed=8, rings=True)
        return alpha(mix("#79c52a", "#d9ff5e", shown), smooth(shown, 0.1, 0.7))
    o.cube(bubbles, -0.003, 1.003, size=64, frames=12, frametime=4, glow=True, share="all")
    drops = [((0.24, 0.78, 1.04), 0.08), ((0.7, 0.3, 1.03), 0.06), ((1.03, 0.66, 0.4), 0.065), ((0.35, 1.04, 0.4), 0.08), ((-0.03, 0.5, 0.5), 0.07)]
    balls = join(*[orb(place, radius, 10, 7) for place, radius in drops])
    o.mesh(balls, lambda s: ramp(s.n[..., 1] + 0.4 * (s.n[..., 0] + s.n[..., 2]), (-1, "#6fae14"), (0.3, "#b9f535"), (1.1, "#f4ffb0")), size=48, glow=True)
    o.particles("ring", ["#8fd62e", "#5c9c1e"], size=(0.05, 0.1), count=2, life=(30, 50), motion="rise", speed=0.01)
    o.particles("spark", ["#c4ff3e", "#8fe02a"], size=(0.03, 0.06), count=3, life=(30, 50), motion="rise", speed=0.014)
    o.light = 8


@ore("viridian")
def viridian(o):
    slant = np.array([[1, 0.45, 0], [0, 1, 0], [0, 0.45, 1]])
    def scales(s):
        _, edge, number = cells(warp(s.p, 0.06, 5, seed=2) @ slant.T, (5, 5.4, 5), seed=6)
        color = ramp(number, (0, "#14702f"), (1, "#2a9f4a")) * (0.8 + 0.4 * smooth(edge, 0.1, 0.5))[..., None]
        return mix(color, "#9cecb0", 0.85 * smooth(edge, 0.1, 0.03))
    o.cube(scales, 0.1, 0.9, size=64)
    def cloud(s):
        thick = smooth(noise(s.p + loop(s.t, 0.25), 2.2, seed=9), 0.42, 0.85)
        return alpha(mix("#00d820", "#8dffa0", thick ** 3), 0.8 * thick)
    o.cube(cloud, 0.095, 0.905, frames=12, frametime=4, glow=True)
    halo(o, "#00ff1e", 0.1, 0.26, 0.17, 8)
    o.particles("glow", "#00f020", size=(1.0, 1.3), count=1, life=(50, 70), motion="still", area="center")
    o.particles("star4", ["#5cff70", "#c9ffd2"], size=(0.08, 0.16), count=2, life=(25, 45), motion="drift", speed=0.012)
    o.particles("glow", ["#20ff3c", "#10c82a"], size=(0.05, 0.12), count=3, life=(30, 60), motion="drift", speed=0.02)
    o.light = 10
    o.sound = "amethyst"


@ore("elvengreen")
def elvengreen(o):
    def depths(s):
        n = fbm(s.p, 4, 3, seed=2)
        light, _ = shards(s.uv, 16, 0.12, seed=5 + side(s), narrow=0.8)
        return mix(ramp(n, (0.1, "#0c7a24"), (0.5, "#129a30"), (0.9, "#2bb848")), "#4df068", 0.75 * (light > 0.3))
    o.cube(depths, 0.06, 0.94, size=64)
    def roots(s):
        p = warp(s.p, 0.25, 2.5, seed=7)
        near = noise(s.p + loop(s.t, 0.18), 2.4, seed=12)
        strand = smooth(ridges(p, (6, 2.5, 6), 2, seed=3), 0.5, 0.75) * smooth(near, 0.35, 0.55)
        blob = 0.8 * smooth(fbm(s.p - loop(s.t, 0.1), 5, 2, seed=20), 0.5, 0.85)
        lit = np.maximum(strand, blob)
        return alpha(mix("#0ce02c", "#8dff9a", lit ** 2 * 0.8), 0.9 * lit)
    o.cube(roots, 0.055, 0.945, size=64, frames=12, frametime=4, glow=True, share="all")
    halo(o, "#0aff30", 0.06, 0.1, 0.25, 3)
    blades = join(*[crescent(0.71 + 0.04 * (i % 3), 0.055, 34 + 8 * (i % 2)).turn("y", i * 67).turn("x", (25, -38, 72, 8, -80)[i % 5]).turn("z", i * 31) for i in range(13)])
    o.flat(blades, "#18f53c", glow=True)
    o.particles("star4", ["#2eff4c", "#8dff9a"], size=(0.06, 0.15), count=5, life=(30, 60), motion="rise", speed=0.014, area="top", spin=2)
    o.particles("glow", "#0cd42a", size=(0.9, 1.0), count=1, life=(50, 70), motion="still", area="center")
    o.light = 9
    o.sound = "wood"


@ore("promethium")
def promethium(o):
    def crystal(s):
        light, number = shards(s.uv, 60, 0.4, seed=17 + side(s), narrow=0.55)
        if side(s) == 1:
            return ramp(light, (0, "#1f6a88"), (0.5, "#4aa3bb"), (1, "#c8f4f4"))
        color = ramp(light, (0, "#3f8f3a"), (0.4, "#6fc25a"), (0.8, "#b2ec98"), (1, "#ecffdc"))
        return mix(color, "#8fd0d8", 0.85 * (number > 0.9))
    o.cube(crystal, 0.19, 0.81, size=64)
    def web(s):
        line = smooth(ridges(s.p + loop(s.t, 0.06), 6, 2, seed=8), 0.5, 0.85)
        hot = smooth(np.minimum(s.uv, 1 - s.uv).min(-1), 0.09, 0) * 0.8
        lit = np.maximum(line, hot)
        return alpha(mix("#7dff3e", "#fbffe6", lit), 0.95 * lit)
    o.cube(web, 0.186, 0.814, size=64, frames=8, frametime=5, glow=True, share="all")
    def beam(s):
        u, up = np.abs(s.uv[..., 0] - 0.5) * 2, 1 - s.uv[..., 1]
        streak = 0.55 + 0.45 * noise(np.stack([s.uv[..., 0] * 7, up * 0.6, np.full(u.shape, 0.5)], -1), 1, seed=4)
        shine = (1 - up) ** 0.8 * np.clip(1.15 - u / (1.05 - 0.6 * up), 0, 1) * streak * (0.85 + 0.15 * wave(s.t))
        return alpha(mix("#4df04a", "#f2ffe8", shine * 1.5), np.clip(1.35 * shine, 0, 0.95))
    beams = []
    for i in range(62):
        polar, around = np.arccos(1 - 2 * (i + 0.5) / 62), i * 137.5
        way = np.abs((np.sin(polar) * np.cos(np.radians(around)), np.cos(polar), np.sin(polar) * np.sin(np.radians(around))))
        reach = min(0.73 / way.max(), 1.0)
        for roll in (0, 90):
            card = panel(0.3, reach - 0.25, (0.5, 0.75 + (reach - 0.25) / 2, 0.5)).turn("y", roll + i * 23)
            beams.append(card.turn("z", np.degrees(polar)).turn("y", around))
    o.picture(join(*beams), beam, frames=4, frametime=8, glow=True)
    o.flat(join(orb(radius=0.58, rings=7).flipped(), orb(radius=0.68, rings=7).flipped()), [*rgb("#7dff70"), 0.16], glow=True)
    rng = np.random.default_rng(3)
    thorns = []
    for a, b in ((0.19, 0.19), (0.19, 0.81), (0.81, 0.19), (0.81, 0.81)):
        for axis in range(3):
            for along in (0.2, 0.55):
                place = np.insert(np.array((a, b)), axis, along + rng.uniform(-0.05, 0.15))
                away = place - 0.5
                thorns.append(spike(place - away * 0.1, place + away * rng.uniform(0.15, 0.35) + rng.normal(size=3) * 0.04, 0.016, 3))
    o.flat(join(*thorns), "#e4ffc8", glow=True)
    o.particles("glow", "#7dff70", size=(1.2, 1.5), count=1, life=(50, 70), motion="still", area="center")
    o.particles("star6", ["#e4ffd8", "#a4ff90"], size=(0.12, 0.25), count=3, life=(15, 30), motion="out", speed=0.01)
    o.light = 12
    o.sound = "amethyst"


@ore("eluxant")
def eluxant(o):
    def far(s):
        r = np.linalg.norm(s.uv - 0.5, axis=-1)
        return ramp(r, (0, "#a6ffa0"), (0.7, "#62e85c"))
    o.cube(far, 0.06, 0.94, glow=True, share="all")
    def bokeh(s):
        return alpha(rgb("#f0ffe8") + np.zeros(s.p.shape), 0.85 * dots(s.uv, s.t, 14, 0.085, seed=4))
    o.cube(bokeh, 0.055, 0.945, size=64, frames=12, frametime=5, glow=True, share="all")
    halo(o, "#4dff4a", 0.06, 0.24, 0.12, 7)
    o.particles("glow", "#58f05a", size=(0.95, 1.2), count=1, life=(50, 70), motion="still", area="center")
    o.particles("spark", ["#5fd860", "#9cff98"], size=(0.03, 0.09), count=5, life=(40, 80), motion="drift", speed=0.016)
    o.light = 12
    o.sound = "froglight"


@ore("newtonium")
def newtonium(o):
    def web(s):
        line = ridges(warp(s.p, 0.1, 5, seed=2), 7, 2, seed=5)
        color = ramp(line, (0.25, "#052a0e"), (0.5, "#0a5a1b"), (0.75, "#14a030"), (1, "#4dff64"))
        return color * (1.3 if side(s) == 1 else 1)
    low, high = np.array((0.17, 0.14, 0.17)), np.array((0.83, 0.8, 0.83))
    o.cube(web, low, high, size=64)
    def comb(s):
        return alpha(rgb("#b4f01c") + np.zeros(s.p.shape), 0.9 * hexagons(s.uv, s.t, 20))
    o.cube(comb, low - 0.004, high + 0.004, size=48, frames=8, frametime=6, glow=True, share="all")
    def flow(s):
        x, z = s.p[..., 0] - 0.5, s.p[..., 2] - 0.5
        swirl = 0.5 + 0.5 * np.sin(6 * np.arctan2(z, x) + 22 * np.hypot(x, z) - 2 * np.pi * s.t)
        return ramp(swirl, (0, "#10e800"), (0.6, "#1fff04"), (1, "#6cff48"))
    o.mesh(ring((0.5, 0.14, 0.5), 0.655, 0.17, 0.05, 24), flow, size=48, frames=8, frametime=4, glow=True)
    o.flat(scalloped(0.655, 0.25, 0.018, 0.14), [*rgb("#18ff00"), 0.5], glow=True)
    orbit(o)
    o.particles("smoke", ["#0fae1c", "#0a7a14"], size=(0.15, 0.3), count=2, life=(40, 70), motion="rise", speed=0.006, area="top")
    o.particles("spark", ["#2eff10", "#9cff70"], size=(0.02, 0.04), count=3, life=(30, 50), motion="orbit", speed=0.05)
    o.particles("glow", "#12e000", size=(0.9, 1.1), count=1, life=(50, 70), motion="still", area="center")
    o.light = 13
    o.sound = "netherite"


def hexagons(uv, t, seed):
    """Outlines of hexagons that come and go, each at its own time. 1 on a line."""
    rng = np.random.default_rng(seed)
    total = np.zeros(uv.shape[:-1])
    for _ in range(6):
        d = uv - rng.uniform(0.12, 0.88, 2)
        size, age = rng.uniform(0.09, 0.14), (rng.random() + t) % 1
        angle = np.arctan2(d[..., 1], d[..., 0])
        reach = np.hypot(d[..., 0], d[..., 1]) * np.cos((angle + np.pi / 6) % (np.pi / 3) - np.pi / 6)
        total = np.maximum(total, smooth(np.abs(reach - size), 0.022, 0.008) * np.sin(np.pi * age))
    return total


def scalloped(radius, thickness, wobble, y, segments=28):
    """A flat ring with a wavy outside."""
    rows = []
    for k in range(segments + 1):
        a, outer = 2 * np.pi * k / segments, radius + thickness / 2 + wobble * (1 - 2 * (k % 2))
        rows.append([(0.5 + r * np.cos(a), y, 0.5 + r * np.sin(a)) for r in (radius - thickness / 2, outer)])
    return sheet(rows)


def orbit(o, balls=14, radius=0.68, tilt=28, rise=0.12):
    """A ball with a tail that really goes around: a circle of balls of which the texture shows one after the other."""
    def age(p):
        flat = Mesh(p.reshape(-1, 3), []).move(0, -rise, 0).turn("x", -tilt).verts.reshape(p.shape) - 0.5
        return np.arctan2(flat[..., 2], flat[..., 0]) / (2 * np.pi) * balls
    angles = np.arange(balls) * 2 * np.pi / balls
    circle = join(*[orb((0.5 + radius * np.cos(a), 0.5, 0.5 + radius * np.sin(a)), 0.1, 8, 6) for a in angles])
    tail = sheet([[(0.5 + r * np.cos(a), 0.5, 0.5 + r * np.sin(a)) for r in (radius - 0.02, radius + 0.02)] for a in np.linspace(0, 2 * np.pi, 25)])
    def ball(s):
        behind = (s.t * balls - np.round(age(s.p))) % balls
        return alpha(rgb("#3dff1c") + np.zeros(s.p.shape), smooth(np.minimum(behind, balls - behind), 1, 0))
    def trail(s):
        behind = (s.t * balls - age(s.p)) % balls
        return alpha(rgb("#22ff08") + np.zeros(s.p.shape), np.clip(1 - behind / (balls * 0.45), 0, 1))
    o.mesh(circle.turn("x", tilt).move(0, rise, 0), ball, frames=balls, frametime=3, glow=True)
    o.mesh(tail.turn("x", tilt).move(0, rise, 0), trail, size=32, frames=balls, frametime=3, glow=True)


@ore("prasiloudis")
def prasiloudis(o):
    middle = np.array((0.5, 0.5, 0.5))
    def petals(count, turned, foot, tip, width, bend, dark, light):
        def paint(s):
            x, z = s.p[..., 0] - 0.5, s.p[..., 2] - 0.5
            off = ((-np.arctan2(z, x) - np.radians(turned)) * count / (2 * np.pi) + 0.5) % 1 - 0.5
            r = np.hypot(x, z)
            across = off * 2 * np.pi / count * r
            color = mix(dark, light, 0.35 + 0.35 * (across > 0) + 0.5 * smooth(r, 0.4, 0.15))
            return mix(color, "#d8ffdc", smooth(np.abs(across), 0.016, 0.004) * 0.35 + smooth(r, 0.3, 0.1) * 0.6)
        leaves = join(*[leaf(turned + i * 360 / count, foot, tip, width, bend, 4) for i in range(count)])
        o.mesh(leaves, paint, glow=True)
    petals(6, 10, (0.06, 0.12), (0.72, 0.2), 0.24, 0.06, "#067a20", "#22d044")
    petals(5, 40, (0.1, 0.14), (0.78, 0.46), 0.2, 0.14, "#0a9428", "#38e85a")
    petals(4, 0, (0.14, 0.16), (0.66, 0.86), 0.2, 0.17, "#0b8a26", "#2fe04e")
    o.flat(orb(middle, 0.32, 14, 10).flipped(), "#0a9436", glow=True)
    o.flat(join(orb(middle, 0.355, 12, 7).flipped(), orb(middle, 0.41, 12, 7).flipped()), [*rgb("#4dff6a"), 0.3], glow=True)
    o.flat(orb(middle, 0.09, 8, 6), "#ffffff", glow=True)
    o.flat(orb(middle, 0.14, 8, 6), [*rgb("#9cffac"), 0.5], glow=True)
    def shell(s):
        d = s.p - middle
        cloud = fbm(s.p + loop(s.t, 0.12), 5, 3, seed=6)
        bottom = smooth(d[..., 1] + 0.15 * (cloud - 0.5), 0.08, -0.13)
        veins = smooth(np.abs((np.arctan2(d[..., 2], d[..., 0]) * 6 / (2 * np.pi) + 0.6 * d[..., 1]) % 1 - 0.5), 0.11, 0.03)
        lit = np.maximum.reduce([smooth(cloud, 0.45, 0.85) * 0.75, bottom, veins * 0.8])
        return alpha(mix("#18e040", "#f4fff4", lit), 0.25 + 0.72 * lit)
    o.mesh(orb(middle, 0.33, 14, 10), shell, frames=12, frametime=4, glow=True)
    blades = [spike((0.5, 0.81, 0.5), (0.5, 1.32, 0.5), 0.022, 4)]
    for i in range(6):
        bow = [(0.01, 0.82), (0.04, 0.92), (0.09, 1.02), (0.18, 1.12)]
        rows = [[(0.5 + out, y, 0.5 - half), (0.5 + out, y, 0.5 + half)] for (out, y), half in zip(bow, (0.012, 0.016, 0.012, 0.002))]
        blades.append(sheet(rows).turn("y", i * 60 + 15))
    def spire(s):
        return mix("#f0fff2", "#2cf050", smooth(s.p[..., 1], 0.83, 1.02))
    o.mesh(join(*blades), spire, size=32, glow=True)
    o.particles("spark", ["#5cff78", "#b8ffc4"], size=(0.015, 0.04), count=6, life=(40, 80), motion="drift", speed=0.02)
    o.particles("star4", "#d0ffd8", size=(0.1, 0.18), count=1, life=(20, 35), motion="rise", speed=0.01, area="top")
    o.light = 15
    o.sound = "amethyst"
