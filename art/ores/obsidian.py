"""The ores of the obsidian layer."""
import numpy as np

from orekit import *


# --- halos of real geometry, shared by the rarer ores ---


def strips(quads):
    """A mesh for o.picture from quads given as inner left, inner right, outer right, outer left: the picture's lower edge
    is inside. Follows the order of corners that picture expects of every second face."""
    faces = [(4 * i, 4 * i + 1, 4 * i + 2, 4 * i + 3) if i % 2 == 0 else (4 * i + 2, 4 * i + 3, 4 * i, 4 * i + 1) for i in range(len(quads))]
    return Mesh(np.array(quads, float), faces)


def fins(reach, low=0.0, high=1.0):
    """Three fins on each edge of a cube, slanting outwards, seen from both sides. The outline of a cube always consists of
    its edges, so they look like a halo from everywhere, and they hide little of the faces. The corners reach less far."""
    steps = [(k / 3, r) for k, r in enumerate((0.45, 1.0, 1.0, 0.45))]
    quads = []
    for axis in range(3):
        for i in (0, 1):
            for j in (0, 1):
                for (t0, r0), (t1, r1) in zip(steps, steps[1:]):
                    corners = []
                    for t, r in ((t0, 0), (t1, 0), (t1, r1), (t0, r0)):
                        c = np.zeros(3)
                        c[axis] = low + (high - low) * t + (2 * t - 1) * reach * r
                        c[axis - 1] = (high if i else low) + (reach if i else -reach) * r
                        c[axis - 2] = (high if j else low) + (reach if j else -reach) * r
                        corners.append(c)
                    quads += [corners, [corners[k] for k in (1, 0, 3, 2)]]
    return strips(quads)


def streaks(s, count, seed=0):
    """Light that streams outwards, for fins: 0 to 1, fading to the outer edge."""
    up = 1 - s.uv[..., 1]
    return (0.3 + 0.7 * smooth(noise(endless(s, count, 0.8), 1, seed), 0.2, 0.75)) * (1 - up) ** 1.6


def endless(s, count, height=1.0):
    """Points for noise on a fin, with count blobs along it, that go on from one picture to the next."""
    a, r = 2 * np.pi * s.uv[..., 0], count / (2 * np.pi)
    return np.stack([r * np.cos(a), (1 - s.uv[..., 1]) * height, r * np.sin(a)], -1)


def lines(edge, width):
    """Lines of the same width everywhere where a field painted on a cube, such as the border distance of cells, is 0."""
    slope = np.hypot(*np.gradient(edge, 1 / len(edge)))
    slope = np.max([np.roll(slope, (i, j), (0, 1)) for i in (-1, 0, 1) for j in (-1, 0, 1)], 0)
    return smooth(edge / np.maximum(slope, 1e-3), width * 0.75, width * 0.25)


def rim(s, width):
    """1 on the border of a cube's face."""
    return smooth(np.abs(s.uv - 0.5).max(-1), 0.5 - width * 1.3, 0.5 - width * 0.7)


def twinkles(s, count, seed):
    """Places for stars(), each growing and shrinking in its own time."""
    return [(u, v, wave(s.t, phase)) for u, v, phase in np.random.default_rng(seed).uniform(0.08, 0.92, (count, 3))]


def halo(radius):
    """A ball of which only the inside shows. It is always behind what is in the middle of the block, so it looks like a
    ring around that from everywhere."""
    return orb(radius=radius, segments=12, rings=8).flipped()


def beams(count, start, length, width, seed=0, lean=40):
    """Beams around a ball, as flowers of four leaves of which only the inner sides show. Those that point at the player
    turn their backs and disappear, so the ball stays free, and the others make a sunburst around it."""
    rng = np.random.default_rng(seed)
    k, golden = np.arange(count) + 0.5, np.pi * (1 + 5 ** 0.5)
    quads = []
    for y, turn in zip(1 - 2 * k / count, golden * k):
        d = np.array((np.sqrt(1 - y * y) * np.cos(turn), y, np.sqrt(1 - y * y) * np.sin(turn)))
        side = np.cross(d, (0, 1, 0) if abs(y) < 0.9 else (1, 0, 0))
        side = side / np.linalg.norm(side)
        first = rng.uniform(0, np.pi / 2)
        for a in first + np.arange(4) * np.pi / 2:
            t = np.cos(a) * side + np.sin(a) * np.cross(d, side)
            across = np.cross(d, t) * width / 2
            foot = 0.5 + d * start
            tip = foot + (d * np.cos(np.radians(lean)) + t * np.sin(np.radians(lean))) * length * rng.uniform(0.7, 1)
            quads.append([foot - across, foot + across, tip + across, tip - across])
    return strips(quads)


# --- Common ---


@ore("iolite")
def iolite(o):
    def paint(s):
        top = s.n[0, 0, 1] != 0
        q = warp(s.p, 0.08, 3, seed=5)
        ripple = fbm(q, (5, 5, 11) if top else (4, 7, 4), 3, seed=2)
        if top:
            return ramp(ripple, (0.1, "#4a86dc"), (0.55, "#69a8ec"), (0.95, "#a6d8ff"))
        return ramp(ripple * 0.75 + 0.3 * s.p[..., 1], (0.1, "#2b319a"), (0.6, "#4351c8"), (0.95, "#6c84ec"))
    o.cube(paint, share="sides")
    o.sound = "glass"


@ore("ruby")
def ruby(o):
    def paint(s):
        _, edge, shade = cells(warp(s.p, 0.12, 5, seed=1), 3, seed=4)
        body = ramp(0.45 * shade + 0.55 * fbm(s.p, 5, seed=7), (0.1, "#c00a1c"), (0.9, "#f02842"))
        crack = lines(edge, 0.034) * smooth(noise(s.p, 5, seed=3), 0.42, 0.6)
        glint = lines(np.abs(edge - 0.2), 0.03) * smooth(noise(s.p, 5, seed=6), 0.5, 0.65)
        return mix(mix(body, "#ff8a9a", glint * 0.6), "#5a0612", crack)
    o.cube(paint)
    o.sound = "glass"


# --- Uncommon ---


@ore("onyx")
def onyx(o):
    def stone(s):
        n = fbm(s.p, 5, seed=3)
        return mix(ramp(n, (0.1, "#0b0f12"), (0.6, "#1d2529"), (1, "#3c4a4d")), "#66757a", rim(s, 0.035))

    def fire(s):
        _, edge, _ = cells(warp(s.p, 0.1, 4, seed=2), 2.6, seed=11)
        heat = smooth(wave(s.t, noise(s.p, 3, seed=8) * 2.5), 0.5, 1)
        return alpha(mix("#c4301c", "#ff7a4a", heat), lines(edge, 0.04) * (0.6 + 0.4 * heat))
    o.cube(stone)
    o.cube(fire, -0.002, 1.002, frames=8, frametime=5, glow=True)
    o.particles("wisp", ["#ff6a48", "#e8452a"], size=(0.05, 0.1), count=2, life=(20, 36), motion="still", spin=5)


@ore("obsidian_glass")
def obsidian_glass(o):
    def glass(s):
        return mix(ramp(fbm(s.p, 4, seed=3), (0, "#120050"), (1, "#2a0a90")), "#4a28c8", rim(s, 0.03))

    def shards(s):
        rng = np.random.default_rng(12)
        color, opacity = np.zeros(s.p.shape), np.zeros(s.p.shape[:2])
        for i in range(20):
            middle = (np.array((i % 5, i // 5)) + 0.5 + rng.uniform(-0.3, 0.3, 2)) / (5, 4)
            angle, size = rng.uniform(-0.6, 0.6) - np.pi / 2 + np.pi * (rng.random() < 0.3), rng.uniform(0.06, 0.12)
            corners = [middle + size * reach * np.array((np.cos(angle + a), np.sin(angle + a))) for a, reach in ((0, 1.5), (2.2, 0.9), (4.1, 0.9))]
            distance = np.min([(s.uv - a) @ np.array((a[1] - b[1], b[0] - a[0])) / np.linalg.norm(b - a) for a, b in zip(corners, corners[1:] + corners[:1])], 0)
            inside = smooth(distance, -0.004, 0.004)
            tint = mix("#4418f0", "#b03cff", np.full(opacity.shape, rng.random()))
            tint = mix(tint, "#e8a8ff", smooth((s.uv - middle) @ (corners[0] - middle) / size ** 2, -0.8, 2.2) * 0.6)
            color = mix(color, tint, inside)
            opacity = np.maximum(opacity * (1 - inside), inside * (0.35 + 0.65 * wave(s.t, rng.random())))
        return alpha(color, opacity)
    o.cube(glass)
    o.cube(shards, -0.002, 1.002, size=64, frames=8, frametime=6, glow=True, share="all")
    o.particles("shard", ["#a23cff", "#5a28ff"], size=(0.04, 0.08), count=2, life=(24, 44), motion="drift", speed=0.008, spin=3)
    o.sound = "glass"


@ore("bloodstone")
def bloodstone(o):
    def stone(s):
        return mix(ramp(fbm(s.p, 6, seed=1), (0, "#0a0707"), (1, "#2a191b")), "#6a141c", rim(s, 0.03))

    def drops(s):
        near, _, number = cells(warp(s.p, 0.14, 7, seed=4), 5, seed=9)
        drop = smooth(near, 0.36, 0.22) * (number > 0.2)
        _, edge, _ = cells(warp(s.p, 0.14, 5, seed=2), 4, seed=5)
        thread = lines(edge, 0.018) * smooth(noise(s.p, 4, seed=7), 0.5, 0.7) * 0.6
        return alpha(mix("#b80e18", "#ff4c48", smooth(near, 0.3, 0.05)), np.maximum(drop, thread))
    o.cube(stone, size=64)
    o.cube(drops, -0.002, 1.002, size=64, glow=True)
    rng = np.random.default_rng(21)
    thorns = []
    for axis in range(3):
        for side in (0, 1):
            for spot in ((0.2, 0.25), (0.75, 0.35), (0.4, 0.8)):
                base, away = np.zeros(3), rng.uniform(-0.55, 0.55, 3)
                base[axis - 1], base[axis - 2] = np.array(spot) + rng.uniform(-0.12, 0.12, 2)
                base[axis], away[axis] = 0.02 + 0.96 * side, 2 * side - 1
                thorns.append(spike(base, base + away * rng.uniform(0.28, 0.34), 0.028, 3))
    o.mesh(join(*thorns), lambda s: ramp(np.abs(s.p - 0.5).max(-1), (0.48, "#e0222a"), (0.58, "#98101a"), (0.8, "#4c080e")), glow=True)


# --- Rare ---


@ore("carnelian")
def carnelian(o):
    def bands(s):
        q = warp(s.p, 0.22, 2.5, seed=3)
        wavy = 0.5 + 0.5 * np.sin((q @ np.array((1.0, 0.6, 1.0))) * 17)
        body = ramp(wavy * 0.55 + fbm(q, 4, seed=5) * 0.45, (0.1, "#a24c28"), (0.5, "#d47a4a"), (0.9, "#ffc49a"))
        return mix(body, "#fffbe8", stars(s.uv, twinkles(s, 9, 2), 0.13) * 2.5)

    def glass(s):
        return alpha(mix("#b85c30", "#ffac78", rim(s, 0.04)), 0.3 + 0.35 * rim(s, 0.04))
    o.cube(bands, 0.08, 0.92, size=64, frames=12, frametime=4, glow=True, share="all")
    o.cube(glass, glow=True, inside=True, share="all")
    o.particles("star4", ["#fff2d0", "#ffd29a"], size=(0.07, 0.14), count=3, life=(16, 30), motion="still", spin=2)
    o.particles("smoke", ["#b0532a", "#8c3d1c"], size=(0.14, 0.26), count=2, life=(40, 70), motion="drift", speed=0.008)
    o.light = 5
    o.sound = "glass"


@ore("painite")
def painite(o):
    def gem(s):
        haze = fbm(warp(s.p + loop(s.t, 0.05), 0.2, 4, seed=1), 4, seed=2)
        if s.n[0, 0, 1]:
            body = ramp(haze, (0.1, "#c40c08"), (0.9, "#ff3a20"))
        else:
            body = ramp(1 - s.p[..., 1] + (haze - 0.5) * 0.7, (0.1, "#260206"), (0.5, "#6a060a"), (1, "#d0140e"))
        rng = np.random.default_rng(3)
        star = np.zeros(s.p.shape[:2])
        for i in range(9):
            u, v = (np.array((i % 3, i // 3)) + rng.uniform(0.25, 0.75, 2)) / 3
            size = rng.uniform(0.05, 0.12) + 0.05 * wave(s.t, rng.random())
            # An astroid: a star with four hollow sides
            reach = (np.sqrt(np.abs(s.uv[..., 0] - u)) + np.sqrt(np.abs(s.uv[..., 1] - v))) ** 2 / size
            star = np.maximum(star, smooth(reach, 1.15, 0.95) * smooth(reach, 0.3, 0.6))
        return mix(body, "#ff5a3c", star)

    def flame(s):
        up = 1 - s.uv[..., 1]
        q = warp(endless(s, 1.1, 0.55) + loop(s.t, 0.15), 0.35, 3, seed=3)
        tongue = 0.6 * ridges(q, 3, 2, seed=7) + 0.4 * noise(q, 2, seed=9)
        return alpha(ramp(tongue - up * 0.2, (0.2, "#a00404"), (0.6, "#f8180c"), (0.8, "#ff6a3c")), smooth(tongue - up * 0.62, 0.1, 0.45))
    o.cube(gem, size=64, frames=10, frametime=5, glow=True, share="sides")
    o.picture(fins(0.28), flame, frames=12, glow=True)
    o.particles("flame", ["#ff1e10", "#c80808"], size=(0.1, 0.2), count=3, life=(16, 32), motion="out", speed=0.008)
    o.particles("star4", "#ff4a34", size=(0.05, 0.1), count=2, life=(16, 30), motion="still")
    o.light = 6
    o.sound = "glass"


# --- Master ---


@ore("sugilite")
def sugilite(o):
    def core(s):
        q = warp(s.p + loop(s.t, 0.05), 0.12, 4, seed=6)
        web = np.maximum(lines(cells(q, 4, seed=6)[1], 0.028), 0.5 * lines(cells(q, 6, seed=8)[1], 0.02))
        haze = fbm(q, 3, seed=3)
        body = ramp(haze, (0.1, "#1a1084"), (0.5, "#3a26c8"), (0.95, "#6a50f0"))
        return mix(mix(body, "#a896ff", web * (0.35 + 0.65 * haze)), "#ffe8ff", stars(s.uv, twinkles(s, 14, 7), 0.045) * 2.5)

    def shell(s):
        return alpha(mix("#5024e4", "#8c5cff", rim(s, 0.03)), 0.3 + 0.3 * rim(s, 0.03))
    o.cube(core, 0.05, 0.95, size=64, frames=16, frametime=4, glow=True, share="all")
    o.cube(shell, glow=True, inside=True, share="all")
    o.picture(fins(0.28), lambda s: alpha(ramp(1 - s.uv[..., 1], (0, "#7a55ff"), (1, "#3a14d8")), streaks(s, 5, seed=4) * 0.75), glow=True)
    o.particles("glow", "#4422ff", size=(0.9, 1.05), count=1, life=(50, 70), motion="still", area="center")
    o.particles("spark", ["#d8b8ff", "#8a6cff"], size=(0.025, 0.05), count=4, life=(24, 44), motion="out", speed=0.006)
    o.light = 9
    o.sound = "amethyst"


@ore("adurite")
def adurite(o):
    def stone(s):
        _, edge, number = cells(warp(s.p, 0.1, 6, seed=2), 3.4, seed=13)
        smoke = fbm(s.p + loop(s.t, 0.12), 2.2, 3, seed=5)
        body = ramp(smoke + (number - 0.5) * 0.18, (0.15, "#780c14"), (0.5, "#d0141c"), (0.85, "#ff3a38"))
        return mix(body, "#ff9c94", lines(edge, 0.024) * (0.2 + 0.6 * smoke))
    o.cube(stone, size=64, frames=16, frametime=5, glow=True, share="all")
    o.picture(fins(0.3), lambda s: alpha(rgb("#ff0c08") * np.ones(s.p.shape), smooth(s.uv[..., 1], 0, 1) * 0.8), size=16, glow=True)
    o.particles("glow", "#ff0a0a", size=(0.55, 0.9), count=3, life=(40, 70), motion="drift", speed=0.012, area="inside")
    o.particles("spark", ["#ff3030", "#ff6a60"], size=(0.04, 0.1), count=4, life=(30, 60), motion="out", speed=0.012)
    o.particles("star4", "#ff2a20", size=(0.08, 0.16), count=1, life=(24, 44), motion="out", speed=0.01, spin=2)
    o.light = 10


@ore("rhodonite")
def rhodonite(o):
    def marble(s):
        q = warp(warp(s.p + loop(s.t, 0.04), 0.35, 2.2, seed=1), 0.16, 6, seed=4)
        n = 0.75 * fbm(q, 3.5, 4, seed=8, rough=0.6) + 0.25 * ridges(q, 5, 2, seed=5)
        body = ramp(n, (0.15, "#3a145c"), (0.38, "#7a2ca0"), (0.6, "#b04cd0"), (0.85, "#f4a4ff"))
        return mix(body, "#ffe4ff", stars(s.uv, twinkles(s, 18, 9), 0.035) * 2.5)
    o.cube(marble, size=64, frames=16, frametime=5, glow=True, share="all")
    o.picture(fins(0.3), lambda s: alpha(ramp(1 - s.uv[..., 1], (0, "#e060ff"), (1, "#8a18b0")), streaks(s, 5, seed=2) * 0.85), glow=True)
    o.particles("glow", "#a020d0", size=(0.85, 1.0), count=1, life=(50, 70), motion="still", area="center")
    o.particles("wisp", ["#ffc8ff", "#f08cff"], size=(0.08, 0.15), count=5, life=(24, 44), motion="orbit", speed=0.03, spin=4)
    o.particles("spark", "#f0a0ff", size=(0.02, 0.04), count=3, life=(24, 44), motion="out", speed=0.008)
    o.light = 9
    o.sound = "amethyst"


# --- Surreal ---


@ore("purpurite")
def purpurite(o):
    def stone(s):
        n = fbm(warp(s.p, 0.25, 3, seed=2), 4, 4, seed=6)
        # Each of the eight stones has worn, pale edges
        inner = np.abs(np.abs(s.p - 0.5) - 0.2525)
        worn = smooth(np.sort(inner, -1)[..., 1], 0.18, 0.215)
        return mix(ramp(n, (0.1, "#34207c"), (0.5, "#7c46d0"), (0.9, "#d09aff")), "#eab4ff", worn * 0.7)

    def lattice(s):
        n = fbm(s.p + loop(s.t, 0.1), 4, 2, seed=3)
        return ramp(n, (0.1, "#dfa8fa"), (0.5, "#f6ccff"), (0.9, "#fff4ff"))
    low, size = (0.03, 0.535), 0.435
    o.mesh(join(*(box(x, y, z, x + size, y + size, z + size) for x in low for y in low for z in low)), stone, size=128, glow=True)
    a, b, c, d = -0.045, 0.035, 0.965, 1.045
    hoop = join(box(a, 0.455, a, d, 0.545, b), box(a, 0.455, c, d, 0.545, d), box(a, 0.455, b, b, 0.545, c), box(c, 0.455, b, d, 0.545, c))
    # Slightly different sizes, so that no two bars have a face in the same place
    o.mesh(join(hoop, hoop.turn("x", 90).scale(0.996), hoop.turn("z", 90).scale(0.992)), lattice, frames=8, frametime=5, glow=True)
    o.picture(fins(0.28, 0.04, 0.96), lambda s: alpha(ramp(1 - s.uv[..., 1], (0, "#f070ff"), (1, "#9018b8")), streaks(s, 5, seed=6) * 0.85), glow=True)
    o.particles("glow", "#c030f0", size=(0.95, 1.15), count=1, life=(50, 70), motion="still", area="center")
    o.particles("spark", ["#ffb0ff", "#ffffff"], size=(0.02, 0.05), count=6, life=(24, 50), motion="out", speed=0.007)
    o.light = 12
    o.sound = "amethyst"


@ore("jet")
def jet(o):
    def fog(s):
        x, y = s.uv[..., 0] - 0.5, s.uv[..., 1] - 0.5
        r = np.hypot(x, y)
        turn = np.arctan2(y, x) + 5 * r
        # The noise turns with the spiral. Two copies fade into each other, so that the end meets the start
        clouds = 0
        for step, weight in ((s.t, 1 - s.t), (s.t - 1, s.t)):
            a = turn - step * np.pi / 2
            clouds = clouds + weight * fbm(np.stack([1.6 * np.cos(a), 1.6 * np.sin(a), r * 9], -1), 1.6, 3, seed=4)
        grey = ramp(clouds, (0.2, "#141418"), (0.5, "#36363e"), (0.8, "#7c7c8a"))
        edge = rim(s, 0.02)
        return alpha(mix(grey, "#9a9aaa", edge * 0.7), np.maximum(smooth(r, 0.1, 0.42) * (0.5 + 0.45 * smooth(clouds, 0.2, 0.7)), 0.8 * edge))

    def smoke(s):
        up = 1 - s.uv[..., 1]
        wisp = fbm(warp(endless(s, 1.2, 0.8), 0.4, 2, seed=4), 2.5, 4, seed=6)
        return alpha(ramp(wisp, (0.2, "#0a0a0e"), (0.9, "#5e5e6a")), smooth(wisp - up * 0.7, 0.05, 0.5) * 0.7)
    o.cube(fog, size=64, frames=12, frametime=6, inside=True, share="all")
    o.flat(orb(radius=0.47, segments=16, rings=12), "#020203", glow=True)
    o.picture(fins(0.28), smoke, size=64)
    o.particles("smoke", ["#0c0c10", "#24242a", "#4a4a54"], size=(0.2, 0.4), count=7, life=(40, 70), motion="orbit", speed=0.02, spin=2)
    o.particles("star4", "#e8e8ff", size=(0.05, 0.1), count=2, life=(14, 26), motion="still")
    o.light = 3
    o.sound = "deepslate"


@ore("erythrite")
def erythrite(o):
    def core(s):
        fog = fbm(s.p + loop(s.t, 0.1), 4, 5, seed=4, rough=0.7)
        streak = smooth(noise(s.p, (15, 1.5, 15), seed=9), 0.66, 0.8) * smooth(noise(s.p + loop(s.t, 0.2), 3, seed=6), 0.25, 0.55)
        return mix(ramp(fog, (0.42, "#040102"), (0.6, "#780c26"), (0.85, "#f01c4c")), "#ff3060", streak)

    def beam(s):
        across = 1 - np.abs(s.uv[..., 0] * 2 - 1)
        ends = smooth(np.abs(s.uv[..., 1] - 0.5), 0.5, 0.15)
        return alpha(mix("#d00a38", "#ff4a70", smooth(across, 0.5, 1)), smooth(across, 0, 0.7) * ends)

    def cloud(s):
        up = 1 - s.uv[..., 1]
        n = fbm(endless(s, 1.1, 0.7), 2.5, 5, seed=5, rough=0.7)
        speck = smooth(noise(endless(s, 14, 5), 1, seed=8), 0.76, 0.86)
        return alpha(mix("#040102", "#e01848", speck), smooth(n - up * 0.75, 0.0, 0.2) * 0.9)
    o.cube(core, 0.1, 0.9, size=64, frames=8, frametime=5, glow=True, share="sides")
    rng = np.random.default_rng(4)
    quads = []
    for i in range(52):
        spot, side = rng.uniform(0, 1, 2), i % 4
        spot[side % 2] = rng.uniform(-0.12, 0.08) if side < 2 else rng.uniform(0.92, 1.12)
        x, z = spot
        bottom = rng.uniform(-0.25, 0.5)
        top, w = min(1.3, bottom + rng.uniform(0.5, 1.1)), rng.uniform(0.012, 0.028)
        for dx, dz in ((w, 0), (0, w)):
            corners = [np.array(c) for c in ((x - dx, bottom, z - dz), (x + dx, bottom, z + dz), (x + dx, top, z + dz), (x - dx, top, z - dz))]
            quads += [corners, [corners[k] for k in (1, 0, 3, 2)]]
    o.picture(strips(quads), beam, glow=True)
    o.picture(fins(0.28, 0.1, 0.9), cloud, size=64, glow=True)
    o.particles("smoke", ["#050203", "#1c060c"], size=(0.2, 0.36), count=6, life=(40, 70), motion="drift", speed=0.008)
    o.particles("streak", ["#ff1c50", "#ff5078"], size=(0.2, 0.4), count=4, life=(14, 30), motion="rise", speed=0.015)
    o.particles("spark", "#f0184a", size=(0.015, 0.035), count=6, life=(24, 50), motion="drift", speed=0.012)
    o.light = 9
    o.sound = "deepslate"


# --- Mythic ---


@ore("zefendium")
def zefendium(o):
    def sun(s):
        return mix("#ffffff", "#fff0ff", smooth(noise(s.p + loop(s.t, 0.15), 4, seed=3), 0.55, 0.9))

    def beam(s):
        up = 1 - s.uv[..., 1]
        color = ramp(up, (0.05, "#ffffff"), (0.25, "#ffb4ff"), (0.45, "#ff3cf4"), (0.65, "#ff1480"), (0.85, "#e80c38"))
        needles = np.max([(1 - up / tall) - np.abs(s.uv[..., 0] - u) * 5 for u, tall in ((0.2, 0.75), (0.5, 1.0), (0.8, 0.65))], 0)
        return alpha(color, smooth(needles, -0.2, 0.3) * smooth(up, 1, 0.65))
    o.mesh(orb(radius=0.43, segments=14, rings=10), sun, frames=8, glow=True)
    for radius, color in ((0.47, (1, 0.85, 1, 0.85)), (0.51, (1, 0.55, 1, 0.75)), (0.56, (1, 0.25, 0.95, 0.55)), (0.62, (1, 0.08, 0.7, 0.3))):
        o.flat(halo(radius), color, glow=True)
    o.picture(beams(62, 0.43, 0.48, 0.16, seed=2), beam, glow=True)
    o.particles("glow", ["#ff28e0", "#ff1060"], size=(1.0, 1.2), count=1, life=(40, 60), motion="still", area="center")
    o.particles("star4", ["#ff2a70", "#ff70c0"], size=(0.07, 0.15), count=4, life=(24, 44), motion="out", speed=0.014, spin=2)
    o.light = 15
    o.sound = "froglight"


@ore("viscriol")
def viscriol(o):
    def dark(s):
        q = warp(s.p + loop(s.t, 0.05), 0.2, 4, seed=3)
        vein = smooth(ridges(q, 4.5, 1, seed=6), 0.5, 1) * smooth(noise(s.p + loop(s.t, 0.2), 3, seed=2), 0.35, 0.55)
        return ramp(vein, (0, "#050101"), (0.5, "#a81804"), (1, "#ff6a30"))

    def fire(s):
        n = fbm(warp(s.p + loop(s.t, 0.12), 0.25, 4, seed=1), 4, 4, seed=4, rough=0.6)
        return ramp(n, (0.15, "#7a0800"), (0.45, "#dc1c02"), (0.7, "#ff3a0c"), (0.95, "#ff8038"))

    def soot(s):
        across, up = 1 - np.abs(s.uv[..., 0] * 2 - 1), 1 - s.uv[..., 1]
        ragged = fbm(np.stack([s.uv[..., 0], up, up * 0], -1), 5, 3, seed=2)
        return alpha(mix("#050101", "#4a0800", smooth(up, 0.7, 1)), smooth(across * 1.3 + ragged * 0.9 - up * 1.6, 0.05, 0.12))

    def flame(s):
        across, up = 1 - np.abs(s.uv[..., 0] * 2 - 1), 1 - s.uv[..., 1]
        n = noise(np.stack([s.uv[..., 0] * 3, up * 2.5, up * 0], -1) + loop(s.t, 0.4), 1, seed=5)
        return alpha(ramp(up, (0, "#ff4a14"), (0.4, "#f02004"), (1, "#7a0800")), smooth(across * 0.6 + n * 0.8 - up * 1.1, 0.0, 0.5) * 0.85)
    o.mesh(orb(radius=0.4, segments=14, rings=10), dark, size=128, frames=4, frametime=12, glow=True)
    o.picture(beams(44, 0.4, 0.2, 0.2, seed=5, lean=30), soot, glow=True)
    o.mesh(halo(0.57), fire, frames=8, frametime=5, glow=True)
    o.flat(halo(0.63), (0.8, 0.1, 0, 0.35), glow=True)
    o.picture(beams(62, 0.52, 0.34, 0.2, seed=3), flame, frames=8, frametime=4, glow=True)
    for radius, axis, degrees in ((0.7, "x", 70), (0.75, "z", 35)):
        arc = ring(radius=radius, thickness=0.012, segments=20)
        # Only the flat sides: nobody sees the thin ones
        arc.faces = arc.faces[0::4] + arc.faces[2::4]
        o.flat(arc.turn(axis, degrees), (0.95, 0.22, 0.06, 0.8), glow=True)
    o.particles("glow", "#ff2404", size=(0.9, 1.1), count=1, life=(40, 60), motion="still", area="center")
    o.particles("flame", ["#ff2a08", "#c81402"], size=(0.1, 0.22), count=5, life=(16, 32), motion="out", speed=0.01)
    o.particles("spark", ["#ff5a28", "#ff2a08"], size=(0.02, 0.05), count=4, life=(24, 44), motion="orbit", speed=0.04)
    o.light = 14
    o.sound = "netherite"
