"""The ores of the diorite layer."""
import numpy as np

from orekit import *


# Turns points, so that a pattern does not run along the edges of the block: s.p @ TILT
TILT = np.linalg.qr(np.array([[0.8, 0.6, 0.0], [-0.6, 0.8, 0.3], [0.2, -0.3, 1.0]]))[0]


def fins(reach):
    """A sloping rim that flares from each edge of the block. With halo() as its picture it is a soft glow around the block."""
    inner, outer = unit_cube(), box(-reach, -reach, -reach, 1 + reach, 1 + reach, 1 + reach)
    quads = []
    for a in range(8):
        for bit in (1, 2, 4):
            if not a & bit:
                b = a | bit
                quads += [(a, b, b + 8, a + 8), (a + 8, b + 8, b, a)]
    return Mesh(np.concatenate([inner.verts, outer.verts]), quads)


def halo(s):
    """1 at the edge of the block, 0 at the end of its fins, and rounded at the corners."""
    away = s.p[..., 1] * (1 + 0.9 * np.abs(s.uv[..., 0] * 2 - 1) ** 4)
    return np.clip(1 - away, 0, 1) ** 1.8


def plain(s, color, a):
    """One colour with an opacity that changes."""
    return alpha(np.broadcast_to(rgb(color), s.p.shape), a)


def discs(size):
    """Panels through the middle in seven directions. With a round, soft picture they look like a ball of mist from everywhere."""
    p = panel(size, size)
    return join(p, p.turn("y", 90), p.turn("x", 90), p.turn("x", 45).turn("y", 45), p.turn("x", 45).turn("y", 135), p.turn("x", -45).turn("y", 45), p.turn("x", -45).turn("y", 135))


def six_sides(mesh):
    """Repeats what stands on the top of a block on all of its faces."""
    return join(mesh, mesh.turn("x", 180), *(mesh.turn("x", 90).turn("y", a) for a in (0, 90, 180, 270)))


def tube(points, radius, tip=None):
    """A square rope along points, that gets as thin as tip at its end."""
    points = np.asarray(points, float)
    along = np.gradient(points, axis=0)
    along /= np.linalg.norm(along, axis=1)[:, None]
    side = np.cross(along, (0.3, 0.2, 1.0))
    side /= np.linalg.norm(side, axis=1)[:, None]
    other = np.cross(along, side)
    r = np.linspace(radius, radius if tip is None else tip, len(points))[:, None]
    verts = np.stack([points + r * side, points + r * other, points - r * side, points - r * other], 1).reshape(-1, 3)
    faces = [(i * 4 + k, i * 4 + (k + 1) % 4, i * 4 + 4 + (k + 1) % 4, i * 4 + 4 + k) for i in range(len(points) - 1) for k in range(4)]
    return Mesh(verts, faces)


def curve(a, b, c, steps=8):
    """Points of a bow from a to c, that is drawn towards b."""
    t = np.linspace(0, 1, steps)[:, None]
    return (1 - t) ** 2 * np.array(a) + 2 * t * (1 - t) * np.array(b) + t ** 2 * np.array(c)


def cracks(p, scale, width, seed):
    """Ragged branching lines, as in marble. 1 on the line."""
    return smooth(np.abs(fbm(p, scale, 4, seed=seed) - 0.5), width, 0)


def border(uv):
    """Distance to the nearest edge of the face of a cube."""
    return np.minimum(uv, 1 - uv).min(-1)


@ore("gypsum")
def gypsum(o):
    def satin(s):
        fibres = fbm(s.p, (9, 1.3, 9), 2, seed=5)
        color = ramp(fibres, (0.2, "#bfcfef"), (0.5, "#cfdcf8"), (0.8, "#e4edff"))
        return mix(color, "#aabbdd", 0.7 * smooth(border(s.uv), 0.045, 0.03))
    o.cube(satin)


@ore("silver")
def silver(o):
    def metal(s):
        u, v = s.uv[..., 0], s.uv[..., 1]
        brushed = noise(s.p, (2, 26, 2), seed=1)
        sheen = np.exp(-((u + v - 0.85) / 0.16) ** 2) + 0.6 * np.exp(-((u + v - 1.3) / 0.05) ** 2)
        color = mix(ramp(brushed, (0, "#6687a3"), (1, "#83a6c4")), "#d6ecff", sheen * 0.5)
        light, dark = np.minimum(u, v) < 0.065, np.minimum(1 - u, 1 - v) < 0.065
        return np.where(light[..., None], rgb("#b4d5ef"), np.where(dark[..., None], rgb("#4c6b87"), color))
    o.cube(metal, share="all")
    o.sound = "metal"


@ore("albite")
def albite(o):
    def facets(s):
        _, edge, shade = cells(s.p @ TILT, (5, 8, 5), seed=4)
        _, _, fine = cells(s.p, 10, seed=7)
        color = ramp(0.7 * shade + 0.3 * fine, (0.1, "#7a93ae"), (0.45, "#9db4cc"), (0.75, "#c0d2e5"), (0.95, "#f0f7ff"))
        return mix(color, "#e4f0fc", 0.6 * smooth(edge, 0.07, 0.02))
    o.cube(facets, size=64)
    o.sound = "glass"


@ore("lead")
def lead(o):
    marks = np.random.default_rng(5)
    scratches = [(marks.uniform(0.1, 0.9, 2), marks.normal(0.25, 0.45), marks.uniform(0.12, 0.35)) for _ in range(11)]

    def metal(s):
        cloud = fbm(s.p, 3, seed=2)
        color = ramp(cloud, (0, "#19212a"), (0.5, "#28353f"), (1, "#41586e"))
        color = brighten(color, 0.85 + 0.3 * noise(s.p @ TILT, (3, 24, 3), seed=4))
        for middle, angle, reach in scratches:
            d = s.uv - middle
            along, across = d @ (np.cos(angle), np.sin(angle)), d @ (-np.sin(angle), np.cos(angle))
            color = mix(color, "#b9d3e8", 0.85 * smooth(np.abs(across), 0.017, 0.004) * smooth(np.abs(along), reach, 0))
        return color
    o.cube(metal, size=64, share="all")
    o.particles("streak", ["#ffffff", "#a9c8e6"], size=(0.15, 0.32), count=2, life=(10, 20), motion="out", speed=0.02)
    o.sound = "metal"


@ore("chroma_contaris")
def chroma_contaris(o):
    def pearl(s):
        swirl = cracks(warp(s.p @ TILT, 0.2, 3, seed=1), (2, 4, 2), 0.3, seed=6)
        return ramp(swirl, (0.3, "#ffffff"), (0.75, "#f1f3f9"), (1, "#d6dbe8"))
    o.cube(pearl, size=64, glow=True)
    o.picture(fins(0.16), lambda s: plain(s, "#ffffff", 0.9 * halo(s)), glow=True)
    o.particles("star4", "#ffffff", size=(0.14, 0.26), count=2, life=(20, 40), motion="drift", speed=0.012, spin=2)
    o.light = 4
    o.sound = "froglight"


@ore("howlite")
def howlite(o):
    def marble(s):
        q = s.p @ TILT
        broad = cracks(q, (3.5, 2, 3.5), 0.05, seed=4) * smooth(fbm(s.p, 3, 2, seed=5), 0.25, 0.55)
        thin = cracks(q, (6, 4, 6), 0.05, seed=11) * smooth(fbm(s.p, 4, 2, seed=15), 0.3, 0.7)
        base = ramp(fbm(s.p, 4, seed=9), (0.2, "#93acd0"), (0.5, "#c2d3ea"), (0.8, "#f4f8ff"))
        base = mix(base, "#6f86a8", 0.55 * cracks(q, (3.5, 2, 3.5), 0.16, seed=4))
        return mix(base, "#10151f", np.maximum(0.95 * broad, 0.7 * thin))

    def light(s):
        near, _, number = cells(s.p + loop(s.t, 0.16), 2.2, seed=21)
        return plain(s, "#ffffff", 0.95 * smooth(near, 0.55, 0.05) * (number > 0.35))
    o.cube(marble, size=64)
    o.cube(light, -0.004, 1.004, frames=8, frametime=8, glow=True)
    o.particles("wisp", ["#1a1c24", "#33363f"], size=(0.12, 0.22), count=3, life=(40, 60), motion="out", speed=0.004, spin=1)


@ore("musgravite")
def musgravite(o):
    rng = np.random.default_rng(3)
    groups = [[(*rng.uniform(0.08, 0.92, 2), rng.uniform(0.35, 1) ** 2) for _ in range(9)] for _ in range(3)]
    dust = [(*rng.uniform(0.04, 0.96, 2), 1) for _ in range(9)]

    def night(s):
        color = ramp(fbm(s.p, 2.5, 2, seed=1), (0.2, "#34313f"), (0.5, "#444054"), (0.8, "#5c5774"))
        return mix(color, "#5d5976", 0.6 * smooth(border(s.uv), 0.04, 0.02))

    def sparkles(s):
        total = 0.7 * np.minimum(1, 3 * stars(s.uv, dust, 0.022, 0))
        for k, points in enumerate(groups):
            lit = max(0, np.cos(2 * np.pi * (s.t - k / 3))) ** 0.7
            total = np.maximum(total, (0.15 + 0.85 * lit) * np.minimum(1, 1.8 * stars(s.uv, points, 0.13)))
        return plain(s, "#ffffff", total)
    o.cube(night)
    o.cube(sparkles, -0.004, 1.004, size=96, frames=8, frametime=8, glow=True, share="all")
    o.particles("star4", ["#ffffff", "#d8d0ff"], size=(0.05, 0.12), count=5, life=(20, 40), motion="still", speed=0)
    o.light = 2
    o.sound = "glass"


@ore("aegirine")
def aegirine(o):
    def silk(s):
        q = warp(warp(s.p @ TILT, 0.2, 2.5, seed=2), 0.05, 9, seed=5)
        folds = ridges(q, (6, 1.8, 6), 2, seed=3)
        color = ramp(folds, (0.05, "#191e28"), (0.4, "#2a3548"), (0.75, "#46597a"), (1, "#8199be"))
        return brighten(color, 0.8 + 0.4 * noise(s.p, 22, seed=7))
    o.cube(silk, size=64)
    rng = np.random.default_rng(8)
    needles = []
    for face in range(6):
        for _ in range(4):
            middle = rng.uniform(0.2, 0.8, 3)
            middle[face // 2] = 1.025 if face % 2 else -0.025
            way = rng.normal(size=3)
            way[face // 2] *= 0.3
            reach = rng.uniform(0.12, 0.3)
            way *= reach / np.linalg.norm(way)
            needles.append(spike(middle - way, middle + way, 0.012 + 0.05 * reach, 3, waist=0.5))
    o.mesh(join(*needles), lambda s: ramp(s.n @ np.array((0.3, 0.8, 0.5)), (-1, "#020203"), (0.5, "#07090d"), (1, "#1f2937")), shade=0)
    o.particles("smoke", ["#1b1e26", "#3a4152"], size=(0.15, 0.3), count=2, life=(40, 60), motion="drift", speed=0.006)
    o.particles("shard", ["#06070a", "#101827"], size=(0.04, 0.07), count=2, life=(30, 50), motion="drift", speed=0.01, spin=4)


@ore("osmium")
def osmium(o):
    def cloud(s):
        q = s.p + loop(s.t, 0.1)
        frost = fbm(s.p, (4, 4, 4), seed=3) * 0.6 + 0.4 * smooth(border(s.uv), 0.3, 0.0)
        color = ramp(frost, (0.35, "#ffffff"), (0.6, "#e2eaf8"), (0.9, "#a5b7d6"))
        near, _, number = cells(q, 4.2, seed=12)
        return mix(color, "#1f2634", 0.9 * smooth(near, 0.36, 0.08) * (number > 0.45))
    o.cube(cloud, size=64, frames=12, frametime=6, glow=True, share="all")
    o.picture(fins(0.25), lambda s: plain(s, "#ffffff", halo(s) * (0.6 + 0.4 * fbm(s.p, 4, 3, seed=2))), glow=True)
    o.particles("glow", ["#ffffff", "#e3ecff"], size=(0.2, 0.4), count=3, life=(40, 60), motion="out", speed=0.006)
    o.particles("spark", ["#1f2634"], size=(0.03, 0.06), count=2, life=(30, 50), motion="drift", speed=0.008)
    o.light = 7
    o.sound = "metal"


@ore("black_diamond")
def black_diamond(o):
    def stone(s):
        _, edge, shade = cells(warp(s.p, 0.08, 5, seed=2), 10, seed=5)
        return mix(ramp(shade, (0, "#07080c"), (0.55, "#1b1f2a"), (0.8, "#3b4356"), (1, "#8d99b0")), "#020204", smooth(edge, 0.08, 0.0) * 0.6)

    def facets(s):
        _, _, number = cells(np.round(s.n, 2), 5, seed=6)
        _, _, fine = cells(s.p, 8, seed=9)
        return ramp(0.85 * number + 0.15 * fine, (0.1, "#070b18"), (0.4, "#15233f"), (0.65, "#2c4876"), (0.82, "#7d95c0"), (0.95, "#f2f7ff"))
    o.cube(stone, size=64)
    angles = np.arange(8) * np.pi / 4
    girdle = [(0.5 + 0.43 * np.cos(a), 0.997, 0.5 + 0.43 * np.sin(a)) for a in angles]
    table = [(0.5 + 0.26 * np.cos(a + np.pi / 8), 1.07, 0.5 + 0.26 * np.sin(a + np.pi / 8)) for a in angles]
    sides = [(i, 8 + i, (i + 1) % 8) for i in range(8)] + [((i + 1) % 8, 8 + i, 8 + (i + 1) % 8) for i in range(8)]
    top = [(11, 10, 9, 8), (15, 12, 11, 8), (15, 14, 13, 12)]
    o.mesh(six_sides(Mesh(girdle + table, sides + top)), facets, size=256, shade=0.25)
    o.particles("star4", "#ffffff", size=(0.08, 0.2), count=4, life=(15, 35), motion="still", speed=0, spin=1)
    o.particles("shard", ["#ffffff", "#8fa8d8"], size=(0.012, 0.03), count=4, life=(30, 50), motion="drift", speed=0.012, spin=6)
    o.light = 4
    o.sound = "amethyst"


@ore("quenselite")
def quenselite(o):
    def stone(s):
        q = warp(s.p, 0.08, 5, seed=2)
        _, edge, shade = cells(q, (9, 3.2, 9), seed=4)
        _, _, fine = cells(q, (18, 9, 18), seed=7)
        return mix(ramp(0.65 * shade + 0.35 * fine, (0.1, "#121a17"), (0.5, "#33403b"), (0.75, "#66746d"), (0.95, "#c3cec7")), "#060a08", smooth(edge, 0.1, 0) * 0.6)
    rng = np.random.default_rng(6)
    splinters = [(*rng.uniform(0.06, 0.94, 2), rng.uniform(0, 3.14), rng.random()) for _ in range(18)]

    def fog(s):
        r = np.linalg.norm(s.uv - 0.5, axis=-1)
        mist = fbm(s.p + loop(s.t, 0.07), 5, 3, seed=8)
        color, a = ramp(mist, (0.2, "#388062"), (0.8, "#9ff5cf")), (0.55 + 0.35 * mist) * (0.8 + 0.2 * wave(s.t)) * smooth(r, 0.6, 0.0)
        for u, v, angle, phase in splinters:
            along, across = (s.uv - (u, v)) @ (np.cos(angle), np.sin(angle)), (s.uv - (u, v)) @ (-np.sin(angle), np.cos(angle))
            lit = (np.abs(along) / 0.026 + np.abs(across) / 0.013 < 1) * wave(s.t, phase)
            color, a = mix(color, "#f2fffa", lit), np.maximum(a, lit)
        return alpha(color, a)
    o.cube(stone, size=64)
    o.cube(fog, -0.004, 1.004, size=64, frames=12, frametime=5, glow=True, share="all")
    o.particles("glow", "#3fae82", size=0.95, count=1, life=(50, 70), motion="still", area="center")
    o.particles("shard", ["#ffffff", "#c9ffe9"], size=(0.02, 0.04), count=6, life=(30, 50), motion="drift", speed=0.012, spin=6)
    o.light = 8


@ore("patronite")
def patronite(o):
    def black(s):
        fibre = fbm(warp(s.p, 0.1, 4, seed=2), (14, 4, 14), 3, seed=3)
        return ramp(fibre, (0.2, "#040507"), (0.55, "#0c1118"), (0.8, "#172230"), (1, "#34495e"))

    def soot(s):
        return plain(s, "#020203", halo(s) ** 0.6 * smooth(fbm(s.p, (6, 4, 1), seed=6), 0.25, 0.6))
    o.cube(black, size=64)
    o.picture(fins(0.3), soot, size=48)
    rng = np.random.default_rng(4)
    beads = []
    for k in range(15):
        at = rng.uniform(0.1, 0.9, 3)
        at[k % 3] = 1.005 if k % 6 < 3 else -0.005
        beads.append(orb(at, rng.choice((0.012, 0.018, 0.026)), 6, 4))
    o.flat(join(*beads[:10]), "#ffffff", glow=True)
    o.flat(join(*(b.scale(1.02) for b in beads[10:])), "#000000", glow=True)
    o.particles("smoke", ["#000000", "#08090c"], size=(0.25, 0.45), count=4, life=(40, 70), motion="out", speed=0.005)
    o.particles("spark", "#ffffff", size=(0.02, 0.05), count=3, life=(20, 40), motion="drift", speed=0.01)
    o.particles("glow", "#000000", size=(0.07, 0.13), count=3, life=(30, 50), motion="out", speed=0.01)
    o.light = 3
    o.sound = "deepslate"


@ore("spatializine")
def spatializine(o):
    def dark(s):
        grain = fbm(s.p, 14, 3, seed=3, rough=0.8)
        top = ramp(grain, (0.2, "#0d3f86"), (0.5, "#1f66b4"), (0.9, "#6db4ee"))
        side = ramp(grain, (0.1, "#121419"), (0.5, "#23262d"), (0.9, "#434854"))
        return np.where((np.abs(s.n[..., 1]) > 0.5)[..., None], top, side)

    def corona(s):
        return alpha(mix("#c4d0ff", "#ffffff", halo(s)), halo(s) * (0.85 + 0.15 * wave(s.t)))
    o.cube(dark, size=64)
    o.picture(fins(0.3), corona, frames=8, frametime=5, glow=True)
    o.particles("glow", "#e8ecff", size=1.2, count=1, life=(50, 70), motion="still", area="center")
    o.particles("star4", ["#ffffff", "#c8d0ff"], size=(0.15, 0.35), count=4, life=(30, 50), motion="out", speed=0.012, spin=1)
    o.particles("spark", "#dfe6ff", size=(0.015, 0.035), count=4, life=(40, 60), motion="orbit", speed=0.02)
    o.light = 11
    o.sound = "amethyst"


@ore("eluryan")
def eluryan(o):
    rng = np.random.default_rng(9)
    flakes = [(*rng.uniform(0.04, 0.96, 2), rng.choice((0.02, 0.03, 0.05)), rng.random()) for _ in range(34)]

    def snow(s):
        mist = fbm(warp(s.p, 0.2, 3, seed=2) + loop(s.t, 0.08), 3, 2, seed=5)
        color = ramp(mist, (0.15, "#b7bce4"), (0.5, "#cfd3ef"), (0.9, "#f2f3ff"))
        for u, v, size, phase in flakes:
            spot = smooth(np.hypot(s.uv[..., 0] - u, s.uv[..., 1] - v), size, size * 0.4)
            color = mix(color, "#ffffff", spot * (0.3 + 0.7 * wave(s.t, phase)))
        return color

    def glass(s):
        color = mix("#8f94cc", "#7a7fb8", s.uv[..., 1])
        return alpha(mix(color, "#c9ccf5", smooth(border(s.uv), 0.03, 0.01)), 0.32)
    o.cube(snow, 0.08, 0.92, size=64, frames=12, frametime=6, glow=True, share="all")
    o.flat(box(0.002, 0.002, 0.002, 0.998, 0.998, 0.998).flipped(), "#878cc2", glow=True)
    o.cube(glass, glow=True, share="all")
    o.picture(fins(0.15), lambda s: plain(s, "#d5d9ff", 0.45 * halo(s)), glow=True)
    o.particles("glow", "#dfe2ff", size=(0.25, 0.45), count=2, life=(40, 60), motion="out", speed=0.006)
    o.particles("spark", ["#ffffff", "#c9ceff"], size=(0.015, 0.045), count=7, life=(40, 70), motion="out", speed=0.008)
    o.light = 12
    o.sound = "glass"


@ore("lanthanite")
def lanthanite(o):
    green, pale = "#7fa468", "#f6ffee"

    def core(s):
        return ramp(fbm(s.p + loop(s.t, 0.1), 5, 3, seed=2), (0.1, "#dcf5c8"), (0.4, pale), (0.8, "#ffffff"))

    def nebula(s):
        cloud = fbm(warp(s.p + loop(s.t, 0.08), 0.12, 5, seed=4), 5, 4, seed=4, rough=0.65)
        return alpha(ramp(cloud, (0.15, green), (0.5, "#bcdba4"), (0.85, pale)), 0.1 + 0.6 * smooth(cloud, 0.3, 0.8))
    o.mesh(orb(radius=0.22, segments=14, rings=10), core, frames=8, frametime=5, glow=True)
    o.mesh(orb(radius=0.35, segments=16, rings=12), nebula, frames=12, frametime=4, glow=True)

    def band(s):
        r = np.linalg.norm(s.uv - 0.5, axis=-1) * 2
        soft = np.clip(1 - np.abs(r - 0.86) / 0.13, 0, 1) * (0.7 + 0.3 * fbm(s.p, 6, 2, seed=4))
        return alpha(mix("#a9cb8d", pale, 1.2 * soft), np.clip(1.6 * soft, 0, 1))
    # Tilted as in the picture when seen from the south-east, where the inventory shows it from
    seen_from = (1.25, 1.0, 1.8)
    o.picture(panel(1.4, 1.4).turn("x", 90).turn(seen_from, -32), band, size=96, glow=True)
    o.picture(panel(0.9, 0.9).turn("x", 90).turn(seen_from, 75), band, size=96, glow=True)

    def mist(s):
        r = np.linalg.norm(s.uv - 0.5, axis=-1) * 2
        ragged = r + 0.55 * (fbm(s.p, 6, 4, seed=8, rough=0.7) - 0.5)
        return alpha(mix("#e9f9da", green, smooth(ragged, 0.3, 0.8)), 0.8 * smooth(ragged, 0.85, 0.35) * smooth(r, 1, 0.85))
    o.picture(discs(1.5), mist, size=96, glow=True)
    o.particles("glow", "#f0ffe0", size=0.6, count=1, life=(50, 70), motion="still", area="center")
    o.particles("smoke", ["#9cc282", "#dcf2ca"], size=(0.2, 0.4), count=4, life=(40, 70), motion="out", speed=0.005)
    o.light = 13
    o.sound = "amethyst"


@ore("animyl")
def animyl(o):
    white, blue = "#ffffff", "#93a5ee"

    def lines(s):
        return ridges(warp(s.p, 0.08, 6, seed=1) + loop(s.t, 0.06), 5, 3, seed=5)

    def back(s):
        return ramp(lines(s), (0.1, "#6c7fd6"), (0.45, "#95a7f2"), (0.8, "#dfe6ff"))
    o.flat(orb(radius=0.23, segments=14, rings=10), white, glow=True)
    o.flat(orb(radius=0.27, segments=12, rings=8), (1, 1, 1, 0.55), glow=True)
    o.mesh(orb(radius=0.37, segments=16, rings=10), lambda s: plain(s, "#e6ebff", 0.12 + 0.6 * smooth(lines(s), 0.3, 0.8)), frames=12, frametime=4, glow=True)
    # Only the far side of the shell, so that it is a rim and a background for the star
    o.mesh(orb(radius=0.42, segments=16, rings=12).flipped(), back, glow=True)

    def beam(s):
        flow = wave(s.t, 3 * s.p[..., 1] + noise(s.p, 5, seed=2))
        return alpha(mix(blue, white, flow), 0.75 + 0.25 * flow)
    high, low = (0.2, 1.13, 0.4), (0.84, -0.12, 0.72)
    o.mesh(join(
        tube(curve((0.5, 0.6, 0.5), (0.34, 0.9, 0.3), high, 6), 0.03, 0.014), tube(curve(high, (0.0, 1.32, 0.5), (0.02, 0.98, 0.72)), 0.02, 0.004),
        tube(curve((0.5, 0.4, 0.5), (0.62, 0.0, 0.6), low, 6), 0.03, 0.014), tube(curve(low, (1.15, -0.2, 0.8), (1.12, 0.55, 0.62)), 0.02, 0.004)),
        beam, frames=12, frametime=2, glow=True)
    for at, size in ((high, 0.07), (low, 0.09)):
        o.flat(orb(at, size, 10, 8), white, glow=True)

    def rays(s):
        x, y = s.uv[..., 0] - 0.5, s.uv[..., 1] - 0.5
        r, a = np.hypot(x, y) * 2, np.arctan2(y, x)
        shine = noise(np.stack([np.cos(a), np.sin(a), 0 * a], -1), 6, seed=4)
        return alpha(mix("#a9b8ff", "#4a5cc0", r), smooth(r, 1.0, 0.55) * smooth(r, 0.53, 0.7) * (0.12 + 0.38 * smooth(shine, 0.4, 0.8)))
    o.picture(discs(1.55), rays, size=64, glow=True)
    o.particles("glow", "#8095f5", size=0.95, count=1, life=(50, 70), motion="still", area="center")
    o.particles("spark", [white, "#b5c3ff"], size=(0.015, 0.04), count=5, life=(40, 60), motion="out", speed=0.01)
    o.light = 15
    o.sound = "amethyst"
