"""The ores of the marble layer."""
import numpy as np

from orekit import *

# Points times this are turned a little, for patterns that run aslant
TILT = np.array([[0.85, 0.45, 0.2], [-0.45, 0.85, 0.3], [0.05, -0.35, 0.9]])


def rainbow(hue, pale=0.0):
    """The colour of a hue from 0 to 1, which starts again at 1. pale mixes in white."""
    color = 0.5 + 0.5 * np.cos(np.pi * 2 * (np.asarray(hue, float)[..., None] - np.array([0, 1 / 3, 2 / 3])))
    return color * (1 - pale) + pale


def border(s, width):
    """1 on the edge of a cube's face, 0 further than width inside."""
    return 1 - smooth(np.minimum(s.uv, 1 - s.uv).min(-1), 0, width)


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


def sparkle(uv, size=0.45):
    """A star with four points and curved sides, 1 inside. size is from the middle to a point."""
    x, y = np.abs(uv[..., 0] - 0.5) / size, np.abs(uv[..., 1] - 0.5) / size
    return smooth(np.sqrt(x) + np.sqrt(y), 1.06, 0.94)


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


def facing(mesh, normal):
    """Turns a panel around the middle of the block, so that it looks along normal."""
    x, y, z = np.array(normal, float) / np.linalg.norm(normal)
    return mesh.turn((-y, x, 0), np.degrees(np.arccos(z)))


def rod(points, widths):
    """A square rod through points, with another width at each."""
    d = points[-1] - points[0]
    side = np.roll(d, 1) / np.linalg.norm(d)
    other = np.roll(d, 2) / np.linalg.norm(d)
    around = [side + other, other - side, -side - other, side - other]
    verts = [p + w * a for p, w in zip(points, widths) for a in around]
    faces = [(i * 4 + k, i * 4 + (k + 1) % 4, i * 4 + 4 + (k + 1) % 4, i * 4 + 4 + k) for i in range(len(points) - 1) for k in range(4)]
    return Mesh(verts, faces)


def burst(o, inner, outer, strength=0.9, reach=0.3):
    """Rays of light out of the twelve edges of the block, on the six planes that go through two edges each."""
    wide, high = np.sqrt(2) + 2 * reach, 1 + 2 * reach

    def rays(s):
        x, y = (s.uv[..., 0] - 0.5) * wide, (s.uv[..., 1] - 0.5) * high
        out = np.hypot(np.abs(x) - 0.7, np.maximum(np.abs(y) - 0.5, 0)) / reach
        angle = np.arctan2(y, x)
        around = np.stack([np.cos(angle), np.sin(angle), 0 * angle], -1) + loop(s.t, 0.04)
        ray = 0.5 * noise(around, 9, 3) + 0.5 * noise(around, 22, 4)
        length = 0.45 + 0.75 * smooth(ray, 0.3, 0.7)
        return alpha(mix(inner, outer, out), strength * (np.abs(x) > 0.7) * np.clip(1 - out / length, 0, 1) ** 1.3 * (0.4 + 0.6 * smooth(ray, 0.35, 0.6)))
    sheets = [panel(wide, high).turn("y", degrees) for degrees in (45, -45)]
    sheets += [sheet.turn(axis, 90) for sheet in sheets for axis in "xz"]
    o.picture(join(*sheets), rays, size=64, frames=8, frametime=4, glow=True)


@ore("iridium")
def iridium(o):
    def metal(s):
        x, y, z = np.moveaxis(s.p, -1, 0)
        sheen = 0.5 + 0.5 * np.sin((x + y * 1.2 - z) * 4 + 0.9)
        brushed = noise(s.p, (2, 40, 2), seed=5)
        color = ramp(0.75 * sheen + 0.25 * brushed, (0, "#5f83a0"), (0.5, "#7da3c2"), (1, "#a9cde8"))
        color = mix(color, "#cfe8fa", border(s, 0.05) * 0.55)
        return mix(color, "#486a88", (np.maximum(s.uv[..., 1], 1 - s.uv[..., 0]) > 0.965) * 0.6)
    o.cube(metal)
    o.sound = "metal"


@ore("alabaster")
def alabaster(o):
    def stone(s):
        scratches = 0.5 * noise(s.p @ TILT, (22, 6, 14), seed=2) + 0.5 * noise(s.p @ TILT.T, (7, 20, 9), seed=3)
        color = ramp(0.7 * scratches + 0.3 * fbm(s.p, 4, seed=8), (0.25, "#443e3c"), (0.5, "#716864"), (0.75, "#a0958f"))
        cloud = puffs(warp(s.p, 0.04, 6, seed=4), (1, 0.85, 1, 0.3), (0.75, 0.58, 1, 0.17), (0.5, 0.5, 1, 0.12), (0.55, 0.25, 1, 0.19), (0.2, 0.75, 1, 0.13),
                      (1, 0.6, 0.65, 0.17), (1, 0.5, 0.4, 0.13), (1, 0.2, 0.25, 0.12), (0.8, 1, 0.65, 0.17), (0.3, 1, 0.3, 0.17), (0.45, 1, 0.45, 0.12))
        return mix(mix(color, "#d9cbc0", smooth(cloud, 0.05, 0.6)), "#fffdf8", smooth(cloud, 0.3, 0.85))
    o.cube(stone)


@ore("bismuth")
def bismuth(o):
    def stripes(s):
        x, y, z = np.moveaxis(s.p, -1, 0)
        flat = s.n[0, 0, 1] > 0.5
        across = x * 0.5 + z * 1.5 if flat else (x - z) * 1.5 + 0.12 * y
        color = ramp((across + 0.03 * noise(s.p, 4, seed=5)) % 1, (0, "#f58fd4"), (0.18, "#b99cf5"), (0.36, "#86c3fa"), (0.52, "#83f0cf"), (0.7, "#f5f08e"), (0.84, "#fbc0a0"), (1, "#f58fd4"))
        curls = np.abs(noise(warp(s.p, 0.2, 2, seed=2), 2.5, seed=9) * 5 % 1 - 0.5)
        color = mix(color, "#ffffff", 0.5 * smooth(curls, 0.08, 0.02))
        glints = [(u, v, 0.2 + wave(s.t, phase)) for u, v, phase in ((0.25, 0.3, 0), (0.68, 0.6, 0.35), (0.8, 0.2, 0.65), (0.38, 0.78, 0.8))]
        return mix(color, "#ffffff", stars(s.uv, glints, 0.2) * 1.8)
    o.cube(stripes, frames=8, frametime=6, glow=True)
    o.particles("glow", ["#7dffb0", "#ff9ad8", "#9ab4ff", "#8ff5ee", "#fff0a0"], size=(0.05, 0.14), count=2, life=(30, 60), speed=0.012)
    o.sound = "metal"


@ore("padparadscha")
def padparadscha(o):
    def crystal(s):
        q = warp(s.p, 0.05, 3, seed=2) @ TILT
        deep, edge, shade = cells(q, (7, 2.4, 7), seed=4)
        color = ramp(0.7 * shade + 0.5 * deep, (0.1, "#ff7a3c"), (0.4, "#ee4a18"), (0.75, "#cf2a0c"), (1.1, "#a31606"))
        return mix(mix(color, "#ffa065", smooth(edge, 0.08, 0) * 0.5), "#ff8a50", border(s, 0.035) * 0.7)

    def glass(s):
        _, _, shade = cells(s.p, 3.2, seed=12)
        rim = border(s, 0.05)
        return alpha(mix(ramp(shade, (0, "#b0503a"), (0.5, "#d9a06a"), (1, "#f5d49c")), "#ffe2b0", rim), 0.24 + 0.22 * shade + 0.3 * rim)
    o.cube(crystal, 0.09, 0.91, size=64, glow=True)
    o.cube(glass, inside=True)
    o.sound = "glass"


@ore("schizolite")
def schizolite(o):
    def crystal(s):
        _, edge, shade = cells(s.p @ TILT, (7, 3, 6), seed=6)
        color = ramp(0.65 * shade + 0.35 * noise(s.p, 3, seed=3), (0.1, "#a17fc0"), (0.4, "#cba0d6"), (0.65, "#ecc0e2"), (0.95, "#ffe9f6"))
        return mix(color, "#8a62a8", smooth(edge, 0.09, 0) * 0.5)
    o.cube(crystal, glow=True)
    burst(o, "#ffc8dc", "#d89a80", 0.75)
    o.particles("glow", "#e79bb8", size=1.0, count=1, life=(50, 70), motion="still", area="center")
    o.sound = "amethyst"


@ore("petalite")
def petalite(o):
    def stone(s):
        silk = 0.6 * noise(warp(s.p, 0.2, 2, seed=3) @ TILT, (3, 11, 3), seed=7) + 0.4 * noise(s.p, 5, seed=4)
        color = mix(ramp(silk, (0.1, "#7a8662"), (0.5, "#9ba67c"), (0.9, "#bfc99c")), "#dde9b4", border(s, 0.04) * 0.4)
        clouds = ((1, 0.7, 0.55, 0.27, 0), (1, 0.45, 0.75, 0.18, 0.3), (0.3, 0.65, 1, 0.24, 0.5), (0.5, 0.45, 1, 0.16, 0.2), (0.75, 0.12, 1, 0.17, 0.75), (0.35, 1, 0.45, 0.25, 0.4), (0.6, 1, 0.6, 0.18, 0.9))
        cloud = puffs(warp(s.p, 0.06, 5, seed=6), *[(x, y, z, r * (0.75 + 0.4 * wave(s.t, phase))) for x, y, z, r, phase in clouds])
        return mix(color, mix("#e4bfe8", "#ffffff", smooth(cloud, 0.2, 0.8)), cloud * 1.15)
    o.cube(stone, frames=12, frametime=6, glow=True)
    o.particles("streak", ["#ffffff", "#fff3a0", "#f0a8ff"], size=(0.12, 0.26), count=4, life=(20, 35), motion="fall", speed=0.015)
    o.particles("glow", ["#d9a8e0", "#f3dcf5"], size=(0.12, 0.25), count=2, life=(40, 60), speed=0.006)
    o.light = 5


@ore("ametrine")
def ametrine(o):
    def stone(s):
        uv = warp(s.p, 0.07, 5, seed=2) - s.p + np.concatenate([s.uv, 0 * s.uv[..., :1]], -1)
        crack, shade = cracks(uv[..., :2], 5, seed=4 if s.n[0, 0, 1] else 7)
        thin, _ = cracks(s.uv, 4, seed=9)
        light = 0.55 * noise(s.p + loop(s.t, 0.15), 3, seed=5) + 0.45 * wave(s.t, shade)
        color = ramp(light, (0.1, "#4a00c4"), (0.5, "#6d10ee"), (0.9, "#a93cff"))
        if s.n[0, 0, 1]:
            color = mix(color, "#efa8ff", 0.7)
        color = mix(color, "#c78bff", smooth(thin, 0.012, 0.002) * 0.5)
        return mix(color, mix("#fff0c8" if s.n[0, 0, 1] else "#eebd45", "#fff2b0", smooth(crack, 0.012, 0)), smooth(crack, 0.022, 0.012))
    o.cube(stone, size=64, frames=8, frametime=6, glow=True, share="sides")
    o.flat(frame(-0.008, 1.008, 0.024), "#ffcf4a", glow=True)
    o.particles("glow", ["#7a1cf0", "#a02bff"], size=(1.1, 1.3), count=1, life=(50, 70), motion="still", area="center")
    o.particles("spark", ["#ffd84a", "#ffb52e"], size=(0.02, 0.045), count=5, life=(40, 70), speed=0.012)
    o.light = 7
    o.sound = "amethyst"


@ore("delectium")
def delectium(o):
    bubbles = np.random.default_rng(5).random((16, 4))

    def neon(s):
        big = puffs(s.p + loop(s.t, 0.05), (0.98, 0.6, 0.98, 0.2), (0.7, 0.8, 1, 0.15), (0.4, 0.35, 1, 0.16), (1, 0.75, 0.5, 0.18), (1, 0.3, 0.35, 0.16), (0.45, 1, 0.5, 0.24))
        small = np.max([smooth(np.hypot(s.uv[..., 0] - 0.1 - 0.8 * u, s.uv[..., 1] - 0.1 - 0.8 * v), 0.05 + 0.05 * r, 0.02) * wave(s.t, phase) for u, v, r, phase in bubbles], 0)
        color = mix("#ff8fd8", "#ffb8ea", noise(s.p, 3, seed=8))
        return mix(mix(color, "#ff5aa0", border(s, 0.035) * 0.6), "#ffffff", np.maximum(big * 1.1, small * 0.9))
    o.cube(neon, 0.04, 0.96, frames=12, frametime=5, glow=True)
    # Turned inside out, so that only a rim around the cube can be seen
    o.flat(box(0.015, 0.015, 0.015, 0.985, 0.985, 0.985).flipped(), "#e01a58", glow=True)
    o.particles("glow", "#ff2f78", size=1.1, count=1, life=(50, 70), motion="still", area="center")
    o.particles("glow", ["#ff3f86", "#ff7ab8", "#c81e58"], size=(0.08, 0.2), count=5, life=(40, 70), motion="out", speed=0.008)
    o.particles("spark", "#ffe6f6", size=(0.015, 0.035), count=3, life=(30, 50), speed=0.01)
    o.light = 10
    o.sound = "froglight"


@ore("alexandrite")
def alexandrite(o):
    def room(s):
        if s.n[0, 0, 1]:
            return mix("#3346d4", "#5a62ea", noise(s.p, 3, seed=6))
        color = ramp(s.p[..., 1], (0.05, "#46389c"), (0.5, "#5a479f"), (0.95, "#8d7ad0"))
        return mix(color, "#b48fd6", 0.8 * puffs(s.p, (0.07, 0.75, 0.75, 0.25), (0.75, 0.75, 0.07, 0.25), (0.3, 0.3, 0.07, 0.2), (0.07, 0.3, 0.3, 0.2)))
    # From the higher to the lower corner: a room that is seen from outside
    o.cube(room, 0.92, 0.08, glow=True)
    o.cube(lambda s: alpha(mix("#2a3c9c", "#5f82f0", border(s, 0.03)), 0.12 + 0.6 * border(s, 0.03)))
    o.cube(lambda s: mix("#10173f", "#24459a", s.n[0, 0, 1] < -0.5), 0.998, 0.002)
    rng = np.random.default_rng(12)
    for color, phase in (("#ffffff", 0), ("#4deaff", 0.35), ("#ff52ee", 0.7), ("#c0a8ff", 0.5)):
        signs = []
        for place in rng.uniform(0.14, 0.86, (10, 3)):
            sign = panel(1, 1).scale(rng.uniform(0.1, 0.24)).turn("y", rng.uniform(0, 90))
            signs += [sign.move(*(place - 0.5)), sign.turn("y", 90).move(*(place - 0.5))]
        o.picture(join(*signs), lambda s: alpha(mix(color, "#ffffff", smooth(np.hypot(*np.moveaxis(s.uv - 0.5, -1, 0)), 0.12, 0) * 0.7), sparkle(s.uv, 0.32 + 0.17 * wave(s.t, phase))),
                  frames=8, frametime=5, glow=True)
    o.particles("star4", ["#ffffff", "#d8d0ff"], size=(0.06, 0.13), count=3, life=(30, 50), speed=0.01, spin=2)
    o.particles("star4", ["#e04dff", "#48ecff"], size=(0.05, 0.1), count=3, life=(30, 50), speed=0.01)
    o.light = 9
    o.sound = "glass"


@ore("theiograph")
def theiograph(o):
    white, gold = "#fbffc8", "#e6d800"

    def temple(s):
        u, v = s.uv[..., 0] - 0.5, s.uv[..., 1]
        if s.n[0, 0, 1]:
            r = np.maximum(np.abs(u), np.abs(v - 0.5))
            return mix("#ffffe6", "#fff56a", smooth(r, 0.15, 0.5) * (0.6 + 0.4 * wave(s.t)))
        fan = np.abs(u) / (v + 0.55)
        stripe = smooth(np.abs(fan * 3.6 % 1 - 0.5), 0.22, 0.26)
        shine = noise(s.p + loop(s.t, 0.1), 4, seed=2)
        color = mix(mix(white, "#e4ecae", shine), mix(gold, "#c2b400", shine), stripe)
        return mix(color, "#fffb9a", border(s, 0.045))
    o.cube(temple, size=64, frames=6, frametime=6, glow=True, share="sides")

    def cross(g, out):
        return join(box(0.46 - g, 0.2 - g, out - 0.03, 0.54 + g, 0.8 + g, out), box(0.3 - g, 0.54 - g, out - 0.03, 0.7 + g, 0.62 + g, out))
    for side in range(4):
        o.flat(cross(0.022, 1.006).turn("y", 90 * side), "#ffffd8", glow=True)
        o.flat(cross(0, 1.014).turn("y", 90 * side), "#d6c400", glow=True)
    burst(o, "#fff766", "#d8c800")
    o.particles("glow", "#ffee2a", size=1.15, count=1, life=(50, 70), motion="still", area="center")
    o.particles("glyph", ["#fff23a", "#ffe000"], size=(0.06, 0.13), count=4, life=(40, 70), motion="out", speed=0.01, spin=1)
    o.particles("star4", "#ffffd0", size=(0.05, 0.1), count=2, life=(20, 40), speed=0.01)
    o.light = 12
    o.sound = "froglight"


@ore("rainbonite")
def rainbonite(o):
    def jewel(hue):
        return ramp(hue % 1, *zip(np.linspace(0, 1, 9), ("#ee3350", "#f5872c", "#efc02e", "#93d42e", "#28c794", "#3a9bf5", "#7c5cf5", "#dc4fcc", "#ee3350")))

    def marble(s):
        flecks = fbm(warp(s.p, 0.1, 6, seed=2) + loop(s.t, 0.02), (9, 7, 9), 3, seed=6)
        hue = s.t + 0.2 * s.p[..., 1] + 0.12 * noise(s.p, 2, seed=11)
        color = brighten(jewel(hue), 0.72 + 0.36 * fbm(s.p, 5, seed=3))
        return mix(color, jewel(hue + 0.05) * 0.6 + 0.4, smooth(flecks, 0.52, 0.85))
    o.cube(marble, size=64, frames=12, frametime=12, glow=True, share="sides")
    colors = ["#ff3048", "#ff9a20", "#ffe030", "#50ff50", "#30e0ff", "#5070ff", "#e050ff"]
    o.particles("glow", colors, size=(0.1, 0.24), count=5, life=(40, 70), motion="out", speed=0.01)
    o.particles("spark", colors + ["#ffffff"], size=(0.02, 0.05), count=6, life=(40, 70), speed=0.015)
    o.particles("wisp", colors, size=(0.12, 0.2), count=1, life=(40, 60), speed=0.01)
    o.light = 11
    o.sound = "amethyst"


@ore("prismatica")
def prismatica(o):
    def fog(s):
        smoke = smooth(ridges(warp(s.p, 0.25, 3, seed=2) + loop(s.t, 0.06), 2.2, 3, seed=5), 0.3, 0.9)
        return alpha(mix("#aab4c8", "#ffffff", smoke), 0.06 + 0.22 * smoke)
    o.cube(fog, 0.02, 0.98, size=64, frames=8, frametime=8, glow=True, share="all", inside=True)

    rng = np.random.default_rng(3)
    rods = []
    for axis in range(3):
        for a in (0.02, 0.98):
            for b in (0.02, 0.98):
                points = np.insert(np.array([[a, b]] * 7) + rng.normal(0, 0.007, (7, 2)), axis, np.linspace(0.02, 0.98, 7), axis=1)
                points[[0, -1]] = points[[0, -1]].round() * 0.96 + 0.02
                rods.append(rod(points, rng.uniform(0.003, 0.009, 7)))
    o.flat(join(*rods), "#ffffff", glow=True)
    puff = panel(0.16, 0.16)
    o.picture(join(*[puff.turn("y", degrees).move(x, y, z) for x in (-0.56, 0.56) for y in (-0.56, 0.56) for z in (-0.56, 0.56) for degrees in (45, -45)]),
              lambda s: alpha(rgb("#e8ecf6") * np.ones(s.p.shape), 0.7 * smooth(np.linalg.norm(s.uv - 0.5, axis=-1), 0.48, 0.1)), size=16, glow=True)

    def core(s):
        d = (s.p - 0.5) / 0.16
        hue = s.t + 0.3 * noise(d + loop(s.t, 0.3), 1.2, seed=4) + 0.12 * d[..., 1]
        return mix(rainbow(hue, 0.25), "#ffffff", smooth(ridges(d + loop(s.t, 0.4), 1.6, 2, seed=8), 0.55, 0.95) * 0.75)
    o.mesh(orb(radius=0.15, segments=12, rings=8), core, frames=16, frametime=5, glow=True)
    aura = orb(radius=0.19, segments=10, rings=6)
    o.mesh(aura, lambda s: alpha(rainbow(s.t + 0.35 + 0.2 * s.p[..., 1], 0.2), 0.3), size=16, frames=16, frametime=5, glow=True)
    signs = [panel(0.12, 0.12).turn("y", degrees).move(*place) for place in ((0.24, 0.03, -0.12), (-0.2, 0, 0.2)) for degrees in (0, 90)]
    o.picture(join(*signs), lambda s: alpha(rainbow(np.full(s.uv.shape[:2], s.t + 0.6), 0.4), sparkle(s.uv)), size=16, frames=16, frametime=5, glow=True)
    o.particles("smoke", "#c8d0e0", size=(0.15, 0.3), count=2, life=(40, 70), motion="rise", speed=0.008, area="top")
    o.particles("spark", "#ffffff", size=(0.012, 0.03), count=3, life=(30, 60), speed=0.012)
    o.light = 11
    o.sound = "glass"


@ore("seraphrite")
def seraphrite(o):
    def stone(s):
        swirl = ridges(warp(s.p, 0.25, 3, seed=4), (7, 4, 7), seed=2)
        color = ramp(0.6 * swirl + 0.4 * fbm(s.p, 5, seed=9), (0.1, "#546684"), (0.45, "#7d92b0"), (0.85, "#b9c8dc"))
        return mix(color, "#8d8478", smooth(noise(s.p, 2.5, seed=13), 0.6, 0.85) * 0.5)
    o.cube(stone, size=64)

    def lightning(s):
        q = s.uv + 0.05 * (np.stack([noise(s.p, 11, seed=k) for k in (5, 6)], -1) - 0.5)
        if s.n[0, 0, 1]:
            d = np.minimum(line(q, (0.05, 0.6), (0.3, 0.45), (0.5, 0.55), (0.95, 0.35)), line(q, (0.35, 0.05), (0.5, 0.55), (0.6, 0.95)))
            d = np.minimum(d, 0.35 * np.linalg.norm(q - 0.5, axis=-1))
        elif s.n[0, 0, 2]:
            d = np.minimum(line(q, (0.03, 0.12), (0.2, 0.24), (0.3, 0.2), (0.45, 0.36), (0.68, 0.44)), line(q, (0.0, 0.8), (0.12, 0.7), (0.3, 0.62)))
        else:
            d = np.minimum(line(q, (0.2, 0.97), (0.33, 0.7), (0.42, 0.62), (0.52, 0.38)), line(q, (0.72, 0.3), (0.84, 0.2), (0.98, 0.1)))
            d = np.minimum(d, line(q, (0.74, 0.62), (0.86, 0.72), (0.99, 0.76)))
        power = 0.7 + 0.3 * wave(s.t, noise(s.p, 4, seed=7))
        color = ramp(d, (0.012, "#fffbd8"), (0.03, "#ffdc4a"), (0.09, "#ffae18"))
        return alpha(color, np.maximum(smooth(d, 0.035, 0.02), 0.55 * smooth(d, 0.13, 0.02)) * power)
    o.cube(lightning, -0.003, 1.003, size=64, frames=8, frametime=3, glow=True)

    crystals = []
    for base, tip, radius in (
            ((0.72, 0.97, 0.62), (0.78, 1.3, 0.6), 0.12), ((0.2, 0.97, 0.3), (0.16, 1.27, 0.24), 0.13), ((0.42, 0.97, 0.16), (0.42, 1.24, 0.08), 0.1),
            ((0.08, 0.97, 0.62), (0.02, 1.17, 0.66), 0.09), ((0.8, 0.97, 0.2), (0.88, 1.2, 0.12), 0.1), ((0.93, 0.97, 0.45), (1.0, 1.13, 0.45), 0.07),
            ((0.9, 0.93, 0.93), (1.05, 1.12, 1.08), 0.12), ((0.72, 0.95, 0.95), (0.7, 1.13, 1.08), 0.09), ((0.95, 0.75, 0.9), (1.2, 0.72, 1.1), 0.12),
            ((0.35, 0.68, 0.96), (0.3, 0.8, 1.22), 0.13), ((0.48, 0.6, 0.97), (0.55, 0.55, 1.18), 0.1), ((0.1, 0.62, 0.95), (-0.08, 0.62, 1.17), 0.11),
            ((0.97, 0.75, 0.35), (1.2, 0.86, 0.3), 0.12), ((0.97, 0.62, 0.25), (1.15, 0.55, 0.18), 0.09), ((0.03, 0.8, 0.3), (-0.2, 0.9, 0.25), 0.12),
            ((0.03, 0.35, 0.7), (-0.18, 0.3, 0.78), 0.11), ((0.7, 0.7, 0.03), (0.75, 0.8, -0.22), 0.12), ((0.3, 0.4, 0.03), (0.22, 0.38, -0.18), 0.11)):
        crystals.append(spike(base, tip, radius, sides=4, waist=0.35, twist=radius * 7))

    def pale(s):
        return ramp(0.5 + 0.5 * s.n[..., 1] + 0.25 * s.n[..., 0] + 0.2 * noise(s.p, 6, seed=3), (0, "#8593b4"), (0.5, "#bcc6de"), (1, "#f2f5ff"))
    o.mesh(join(*crystals), pale, shade=0.3, near=unit_cube())

    def light(s):
        beam = smooth(noise(s.p * (1, 0, 0) + loop(s.t, 0.06), 16, seed=4), 0.35, 0.75)
        return alpha(mix("#ffb61e", "#fff3a0", beam), beam * s.uv[..., 1] ** 1.5 * 0.85)
    curtain = panel(0.94, 0.24, (0.5, 1.123, 0.97))
    o.picture(join(*[curtain.turn("y", 90 * i) for i in range(4)]), light, frames=8, frametime=4, glow=True)
    o.particles("glow", "#ffb01e", size=1.1, count=1, life=(50, 70), motion="still", area="center")
    o.particles("streak", ["#ffd23a", "#fff0a0"], size=(0.12, 0.25), count=4, life=(20, 40), motion="rise", speed=0.01, area="top")
    o.particles("star4", ["#ffffff", "#ffe88a"], size=(0.03, 0.07), count=4, life=(20, 45), speed=0.01)
    o.light = 14
    o.sound = "amethyst"


@ore("chromatite")
def chromatite(o):
    def star(s):
        cloud = smooth(fbm(s.p + loop(s.t, 0.1), 4, 2, seed=3), 0.5, 0.95)
        return mix("#ffffff", rainbow(s.p.sum(-1) + s.t, 0.72), cloud * 0.6)
    o.cube(star, 0.25, 0.75, frames=8, frametime=5, glow=True)

    def veil(s):
        rim = border(s, 0.1)
        return alpha(mix(rainbow(s.uv.sum(-1) * 0.5 + s.t, 0.75), "#ffffff", rim), 0.25 + 0.5 * rim)
    o.cube(veil, 0.2, 0.8, frames=8, frametime=5, glow=True, share="all")

    def halo(s):
        x, y = np.moveaxis((s.uv - 0.5) * 1.7, -1, 0)
        r, turn = np.hypot(x, y), np.arctan2(y, x) / (2 * np.pi)
        outer, inner = smooth(np.abs(r - 0.73), 0.12, 0.08), smooth(np.abs(r - 0.51), 0.07, 0.04)
        color = np.where((r > 0.61)[..., None], rainbow(turn + s.t, 0.5), rainbow(0.45 - turn + s.t, 0.5))
        between = smooth(r, 0.45, 0.5) * smooth(r, 0.74, 0.7)
        bright = np.maximum(outer, inner)
        return alpha(mix(rainbow(turn + 0.5 + s.t) * 0.45, color, bright), np.maximum(bright * 0.92, between * 0.5))
    disc = panel(1.7, 1.7)
    o.picture(join(*[facing(disc, normal) for normal in ((1, 1, 1), (-1, 1, -1))]), halo, size=64, frames=8, frametime=5, glow=True)
    o.particles("glow", ["#ffd8f4", "#fff4c0", "#d8d8ff"], size=1.2, count=1, life=(50, 70), motion="still", area="center")
    o.particles("spark", ["#fff04a", "#5cff6a", "#ff6a4a", "#5ab4ff"], size=(0.03, 0.07), count=6, life=(30, 60), motion="orbit", speed=0.02)
    o.particles("ring", ["#ffd9f2", "#fff0c4", "#dcd6ff", "#dcffd8"], size=(1.05, 1.2), count=1, life=(50, 70), motion="still", area="center")
    o.light = 15
    o.sound = "froglight"