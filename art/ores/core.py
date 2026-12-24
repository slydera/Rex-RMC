"""The ores of the core layer."""
import numpy as np

from orekit import *
from orekit import _rgba, _shrink


def side(s):
    """0, 1 or 2 for the axis that a face of a cube looks along, to give each its own pattern."""
    return int(np.argmax(np.abs(s.n.reshape(-1, 3)[0])))


def relief(height, p, light=(-0.6, 0.7, 0.4), step=0.03):
    """How much the bumps of a height function face the light: about -1 to 1."""
    return (height(p) - height(p + step * np.array(light))) / step


def facets(uv, n, seed):
    """A random number for each triangle of a crooked triangle net that ends straight at the borders of a face."""
    rng = np.random.default_rng(seed)
    corner = np.stack(np.meshgrid(np.arange(n + 1), np.arange(n + 1)), -1) / n
    corner[1:-1, 1:-1] += (rng.random((n - 1, n - 1, 2)) - 0.5) * 0.85 / n
    shade = np.zeros(uv.shape[:2])
    for i in range(n):
        for j in range(n):
            a, b, c, d = corner[i, j], corner[i, j + 1], corner[i + 1, j + 1], corner[i + 1, j]
            triangles = ((a, b, c), (a, c, d)) if rng.random() < 0.5 else ((a, b, d), (b, c, d))
            for x, y, z in triangles:
                inside = np.ones(uv.shape[:2], bool)
                for start, end in ((x, y), (y, z), (z, x)):
                    along, to = end - start, uv - start
                    inside &= along[0] * to[..., 1] - along[1] * to[..., 0] >= -1e-9
                shade[inside] = rng.random()
    return shade


def rising(x, y, t, scale=4.0, seed=0):
    """Noise that moves up by one block during the animation and meets its start again."""
    angle = np.pi * 2 * (y + t)
    return fbm(np.stack([x * scale, np.cos(angle) * scale / 6, np.sin(angle) * scale / 6], -1), 1.0, 3, seed)


def shards(count, seed, reach):
    """Flat triangles that float around the block at all angles, seen from both sides."""
    rng = np.random.default_rng(seed)
    total = []
    for _ in range(count):
        size = rng.uniform(0.05, 0.16)
        p = rng.random(3)
        axis = rng.integers(3)
        p[axis] = 0.5 + rng.choice((-1, 1)) * (0.5 + size + rng.uniform(0.02, reach))
        corners = np.array([(0, size, 0), (-size * 0.6, -size * 0.7, 0), (size * rng.uniform(0.1, 0.7), -size * 0.5, 0)])
        mesh = Mesh(np.concatenate([corners, corners]) + p, [(0, 1, 2), (5, 4, 3)])
        total.append(mesh.turn(rng.normal(size=3), rng.uniform(0, 360), p))
    return join(*total)


def on_all_faces(mesh):
    """Copies what lies on top of the block to its six faces."""
    return join(mesh, mesh.turn("x", 180), *(mesh.turn("x", 90).turn("y", a) for a in (0, 90, 180, 270)))


def globe(o, radius, paint, size=32, steps=5, frames=1, frametime=3):
    """A glowing ball made of a blown up cube. Unlike an unwrapped orb() it fills its six textures, so they stay small and sharp."""
    def swell(corners, u, v):
        u, v = (0.5 + 0.5 * np.tan((x - 0.5) * np.pi / 2)[..., None] for x in (u, v))
        q = corners[0] + u * (corners[3] - corners[0]) + v * (corners[1] - corners[0])
        return q / np.linalg.norm(q, axis=-1, keepdims=True)
    fine = (np.arange(size * 3) + 0.5) / (size * 3)
    uv = np.stack(np.meshgrid(fine, fine), -1)
    grid = np.stack(np.meshgrid(*[np.arange(steps + 1) / steps] * 2), -1)
    for corners in FACES.values():
        corners = np.array(corners, float) - 0.5
        n = swell(corners, uv[..., 0], uv[..., 1])
        images = [_shrink(_rgba(paint(Surface(0.5 + radius * n, n, uv, k / frames)), uv.shape[:2]), 3) for k in range(frames)]
        net = np.concatenate([0.5 + radius * swell(corners, grid[..., 0], grid[..., 1]), grid], -1)
        quads = [np.stack([net[j, i], net[j + 1, i], net[j + 1, i + 1], net[j, i + 1]]) for j in range(steps) for i in range(steps)]
        o._part(o._texture(images, frametime), True, quads, [None] * len(quads))


@ore("nickel")
def nickel(o):
    def paint(s):
        brushed = noise(s.p, (2, 26, 2), seed=3) if side(s) != 1 else noise(s.p, (2, 2, 26), seed=3)
        sheen = noise(s.p, 1.6, seed=5)
        edge = np.minimum(np.minimum(s.uv, 1 - s.uv)[..., 0], np.minimum(s.uv, 1 - s.uv)[..., 1])
        lit = (s.uv.sum(-1) < 1) * 2.0 - 1
        value = 0.2 + 0.55 * sheen + 0.12 * (brushed - 0.5) + 0.25 * lit * (edge < 0.04)
        return ramp(value, (0, "#47627c"), (0.5, "#7b9cbb"), (1, "#c6dcee"))
    o.cube(paint)
    o.sound = "metal"


@ore("sulfur")
def sulfur(o):
    def paint(s):
        p = warp(s.p, 0.12, 3, seed=2)
        _, edge, shade = cells(p, (3.2, 4.2, 3.2), seed=8)
        crumbs = relief(lambda q: fbm(q, 7, 2, seed=4), s.p)
        color = ramp(0.5 + 0.2 * (shade - 0.5) + 0.04 * crumbs, (0, "#b0ae14"), (0.5, "#e2e032"), (1, "#fbf76a"))
        return color * (0.6 + 0.4 * smooth(edge, 0.0, 0.08))[..., None]
    o.cube(paint)


@ore("manganese")
def manganese(o):
    def paint(s):
        p = warp(s.p, 0.1, 4, seed=1)
        line = 1 - np.abs(noise(p, 7, seed=3) * 2 - 1)
        value = 0.3 * fbm(s.p, 8, 2, seed=6) + 0.55 * smooth(line, 0.78, 1)
        return ramp(value, (0, "#141d33"), (0.3, "#2b3b5c"), (0.7, "#6485b0"), (1, "#a9c6e4"))
    o.cube(paint)
    o.sound = "deepslate"


@ore("palladium")
def palladium(o):
    def paint(s):
        x, y = s.uv[..., 0] * 9, s.uv[..., 1] * 7
        a, b = x + y, x - y
        ia, ib = np.floor(a), np.floor(b)
        fa, fb = a - ia, b - ib
        number = np.random.default_rng(side(s)).random((40, 40))[ia.astype(int) % 16, ib.astype(int) % 16]
        across = np.where((ia + ib) % 2 == 0, fa, fb)
        gap = np.minimum(np.minimum(fa, 1 - fa), np.minimum(fb, 1 - fb))
        value = 0.25 + 0.75 * number * (1 - 0.65 * across) + 0.3 * ((ia + ib) % 2 == 0) - 0.15
        return ramp(value * smooth(gap, 0.02, 0.14), (0, "#1d0503"), (0.25, "#6b1a04"), (0.55, "#e2570a"), (0.8, "#ff9a26"), (1, "#ffd27a"))
    o.cube(paint, size=64, glow=True)
    o.particles("glow", ["#ff7a22", "#ffb648"], size=(0.05, 0.2), count=2, life=(30, 50), motion="drift", speed=0.012)
    o.light = 3
    o.sound = "metal"


@ore("simbercite")
def simbercite(o):
    def dunes(p):
        q = warp(p, 0.13, 2.5, seed=4)
        along = (q * (1, 0.55, 0.8)).sum(-1)
        return 0.055 * np.sin(along * 19) + 0.15 * noise(q, 5, seed=8)
    def paint(s):
        value = 0.5 + 0.42 * relief(dunes, s.p, (-0.7, 0.5, -0.3)) + 0.12 * (fbm(s.p, 9, 2, seed=2) - 0.5)
        return ramp(value, (0, "#6e4024"), (0.35, "#b3774c"), (0.65, "#e6b080"), (1, "#ffe0bc"))
    o.cube(paint)
    o.particles("spark", ["#ffe2b8", "#fff6e6"], size=(0.015, 0.03), count=3, life=(30, 60), motion="drift", speed=0.01)


@ore("serandite")
def serandite(o):
    def fibres(p):
        q = warp(p, 0.06, 4, seed=3)
        return 0.1 * noise(q @ np.array([(1, .4, 0), (-.4, 1, .4), (0, -.4, 1)]).T, (9, 19, 9), seed=5)
    def paint(s):
        value = 0.45 + 0.2 * relief(fibres, s.p, (0, 0.9, 0.2)) + 0.4 * (fbm(s.p, 3, 2, seed=9) - 0.5)
        return ramp(value, (0, "#5e2a1a"), (0.4, "#b0603f"), (0.7, "#dc8e66"), (1, "#ffd9bd"))
    o.cube(paint)
    o.particles("flame", ["#ffd9b0", "#ffc08a"], size=(0.04, 0.11), count=3, life=(25, 45), motion="fall", speed=0.012)


@ore("magnesium")
def magnesium(o):
    def paint(s):
        _, _, number = cells(s.p + loop(s.t, 0.04), 7, seed=2)
        flecks = smooth(noise(s.p * (1, 0.6, 1) + loop(s.t, 0.1), 11, seed=5), 0.72, 0.86)
        return mix(ramp(number, (0, "#f2dc00"), (1, "#fff31c")), "#ffff90", flecks)
    o.cube(paint, frames=8, frametime=4, glow=True, share="all")
    o.particles("glow", ["#ffd800", "#d99a00"], size=(0.25, 0.42), count=5, life=(30, 50), motion="drift", speed=0.008)
    o.particles("spark", ["#ffe600", "#ffffa0"], size=(0.02, 0.04), count=4, life=(20, 40), motion="out", speed=0.015)
    o.light = 7
    o.sound = "metal"


@ore("core_fragment")
def core_fragment(o):
    def paint(s):
        number = facets(s.uv, 7, 4 + side(s))
        return ramp(number, (0, "#b83000"), (0.3, "#ea5608"), (0.6, "#ff7f1c"), (0.85, "#ffa448"), (1, "#ffc27c"))
    o.cube(paint, size=64, glow=True)
    o.flat(shards(14, 1, 0.1), "#ff8a12", glow=True)
    o.flat(shards(8, 2, 0.12), "#ffbe1e", glow=True)
    o.flat(shards(16, 3, 0.14), "#8f1a06", glow=True)
    o.particles("shard", ["#ff8a12", "#ff5a08", "#9c1d06"], size=(0.05, 0.14), count=5, life=(30, 50), motion="out", speed=0.008, spin=5)
    o.particles("glow", "#ff4a00", size=(0.95, 1.05), count=1, life=(50, 70), motion="still", area="center")
    o.light = 7
    o.sound = "amethyst"


@ore("pyromorphite")
def pyromorphite(o):
    def paint(s):
        number = facets(s.uv, 6, 21 + side(s))
        value = 0.4 * number + 0.42 * wave(s.t, number * 3) * number + 0.12 * (fbm(s.p, 7, 2, seed=3) - 0.5)
        value = value + (0.35 if side(s) == 1 else 0.3 * smooth(s.p[..., 1], 0.6, 1))
        return ramp(value, (0, "#6b6106"), (0.3, "#b3a40c"), (0.65, "#f2e61a"), (1, "#ffffa8"))
    o.cube(paint, size=48, frames=8, frametime=5, glow=True, share="sides")
    rng = np.random.default_rng(12)
    for color, count, low, high in ((rgb("#ffff2e"), 14, 0.02, 0.055), ((1, 0.84, 0, 0.6), 8, 0.06, 0.1)):
        squares = []
        for _ in range(count):
            size = rng.uniform(low, high)
            p = np.array((rng.uniform(0.12, 0.88), 1 + 1.5 * size + rng.uniform(0, 0.16), rng.uniform(0.12, 0.88)))
            squares.append(box(*(p - size), *(p + size)).turn(rng.normal(size=3), rng.uniform(0, 90), p))
        o.flat(join(*squares), color, glow=True)
    o.particles("square", ["#ffff20", "#e0c000", "#ffe640"], size=(0.05, 0.2), count=6, life=(20, 40), motion="rise", speed=0.02, area="top", spin=4)
    o.particles("square", ["#ffff20", "#d8b800"], size=(0.02, 0.05), count=4, life=(20, 40), motion="drift", speed=0.012, spin=4)
    o.light = 7
    o.sound = "glass"


@ore("incinderium")
def incinderium(o):
    def ember(s):
        value = fbm(s.p, 6, 3, seed=2)
        return ramp(value, (0, "#1c0d10"), (0.5, "#40211f"), (1, "#7d4538"))
    def veins(s):
        line = ridges(warp(s.p, 0.08, 4, seed=3), (5, 3.5, 5), 2, seed=12)
        heat = smooth(line, 0.42, 0.9) * (0.45 + 0.55 * wave(s.t, noise(s.p, 2.5, seed=4) * 2))
        return alpha(ramp(heat, (0, "#a82a08"), (0.6, "#ff6a14"), (1, "#ffc050")), heat)
    def flames(s):
        x, y = s.uv[..., 0], 1 - s.uv[..., 1]
        lick = rising(x, s.uv[..., 1] * 0.8, s.t, 7, seed=5)
        heat = (1 - (2 * x - 1) ** 2) * 1.3 + 1.1 * (lick - 0.5) - y * 1.1
        color = ramp(heat, (0.1, "#e02c00"), (0.4, "#ff7a00"), (0.75, "#ffc800"), (1.0, "#fff26a"))
        return alpha(color, smooth(heat, 0.08, 0.4) * smooth(y, 1.0, 0.85))
    o.cube(ember)
    o.cube(veins, -0.003, 1.003, frames=8, frametime=5, glow=True, share="three")
    sheets = [panel(1.0, 0.42, (0.5, 1.213, z)).turn("y", a) for a in (0, 90) for z in (0.2, 0.5, 0.8)]
    o.picture(join(*sheets), flames, frames=16, frametime=2, glow=True)
    o.flat(ring(radius=0.765, thickness=0.025, height=0.02, segments=32), "#ff5c10", glow=True)
    o.flat(ring(radius=0.742, thickness=0.012, height=0.03, segments=32), "#ffc050", glow=True)
    o.particles("glow", ["#ff3c00", "#ff5a08"], size=(1.0, 1.15), count=1, life=(50, 70), motion="still", area="center")
    o.particles("glow", ["#ffb400", "#ff7800", "#ffe040"], size=(0.18, 0.4), count=7, life=(20, 35), motion="rise", speed=0.03, area="top")
    o.particles("spark", ["#ff6a14", "#ff9a30"], size=(0.02, 0.05), count=10, life=(30, 60), motion="drift", speed=0.018)
    o.light = 10
    o.sound = "netherite"


def sun_disc(radius, height, sides=12):
    """The rim and the top of a coin that lies on the block."""
    a = np.pi * 2 * np.arange(sides) / sides
    rim = np.stack([0.5 + radius * np.cos(a), np.ones(sides), 0.5 - radius * np.sin(a)], -1)
    verts = np.concatenate([rim, rim + (0, height, 0)])
    n = [(i + 1) % sides for i in range(sides)]
    walls = [(i, n[i], sides + n[i], sides + i) for i in range(sides)]
    top = [(sides + i, sides + i + 1, 2 * sides - 2 - i, 2 * sides - 1 - i) for i in range(sides // 2 - 1)]
    return Mesh(verts, walls), Mesh(verts, top)


def sun_rays(near, far, width, height, count=8):
    """The walls and the tops of triangles around that coin."""
    flat = np.array([(0.5 + near, 1, 0.5 + width / 2), (0.5 + far, 1, 0.5), (0.5 + near, 1, 0.5 - width / 2)])
    verts = np.concatenate([flat, flat + (0, height, 0)])
    walls = Mesh(verts, [(0, 1, 4, 3), (1, 2, 5, 4), (2, 0, 3, 5)])
    turns = [360 * (i + 0.5) / count for i in range(count)]
    return join(*(walls.turn("y", a) for a in turns)), join(*(Mesh(verts, [(3, 4, 5)]).turn("y", a) for a in turns))


@ore("sunstone")
def sunstone(o):
    def paint(s):
        x, y = np.abs(s.uv[..., 0] - 0.5), np.abs(s.uv[..., 1] - 0.5)
        octagon = np.maximum(np.maximum(x, y) - 0.45, (x + y - 0.66) / 1.41)
        light = (0.88, 1.0, 0.94)[side(s)]
        gold = ramp(fbm(s.p, 5, 3, seed=4), (0, "#8d7a16"), (0.5, "#b59d24"), (1, "#e0cc4a"))
        rim = ramp(s.p[..., 1], (0, "#ffb70f"), (0.6, "#ee930a"), (1, "#d97806"))
        color = np.where((octagon < 0)[..., None], gold, rim)
        color = mix(color, "#fff23c", 1 - smooth(np.abs(octagon + 0.012), 0.008, 0.018))
        return mix(color * light, "#fff23c", 1 - smooth(np.abs(np.hypot(x, y) - 0.19), 0.006, 0.016))
    o.cube(paint, size=64, glow=True)
    def rays(s):
        x, y = s.uv[..., 0] - 0.5, 1 - s.uv[..., 1]
        fan = x / (1 + 0.6 * y)
        beam = noise(np.stack([fan * 17, x * 0, y * 0], -1) + 3 * loop(s.t, 0.12), 1, seed=6)
        reach = 0.5 + 0.7 * noise(np.stack([fan * 9, x * 0, y * 0], -1) + 3 * loop(s.t, 0.1), 1, seed=9)
        return alpha(mix("#ffd23c", "#ff8a0a", y), smooth(beam, 0.35, 0.75) * smooth(y / reach, 1, 0.1) * smooth(np.abs(x), 0.5, 0.4))
    height = 0.035
    disc_wall, disc_top = sun_disc(0.17, height)
    ray_walls, ray_tops = sun_rays(0.225, 0.36, 0.12, height)
    o.flat(on_all_faces(join(disc_wall, ray_walls)), "#fff04a", glow=True)
    o.flat(on_all_faces(disc_top), "#f08c0a", glow=True)
    o.flat(on_all_faces(ray_tops), "#e0560a", glow=True)
    blade = panel(1.0, 0.34, (0.5, 0.5 + 0.7 + 0.17, 0.5))
    around = [blade.turn("x", a) for a in (45, 135, 225, 315)]
    o.picture(join(*around, *(b.turn("y", 90) for b in around), *(b.turn("z", 90) for b in around)), rays, frames=12, frametime=4, glow=True)
    o.particles("glow", "#ff9a14", size=1.05, count=1, life=(50, 70), motion="still", area="center")
    o.particles("star6", ["#ffee30", "#ff5418"], size=(0.06, 0.16), count=5, life=(25, 45), motion="out", speed=0.012, spin=2)
    o.light = 10
    o.sound = "metal"


@ore("heliostra")
def heliostra(o):
    corner = 0.03
    def plasma(s):
        thread = ridges(warp(s.p + loop(s.t, 0.07), 0.1, 5, seed=3), 10, 2, seed=4)
        heat = 0.05 + 0.95 * thread + 0.65 * smooth(noise(s.p + loop(s.t, 0.12), 3.5, seed=6), 0.35, 0.8)
        return ramp(heat, (0.15, "#8a2c00"), (0.45, "#e06a04"), (0.8, "#ffb21c"), (1.1, "#fff04a"), (1.4, "#ffffd8"))
    def veil(s):
        thread = ridges(warp(s.p + loop(s.t, 0.1), 0.12, 5, seed=7), 7, 2, seed=8)
        return alpha(ramp(thread, (0.3, "#d05a00"), (0.9, "#ffc850")), 0.75 * smooth(thread, 0.4, 0.8))
    def cage(s):
        thread = ridges(s.p, 9, 2, seed=8)
        return mix(ramp(thread, (0, "#8a3004"), (0.8, "#e0680e")), "#ffb648", smooth(np.abs(s.p - 0.5).sum(-1), 1.2, 1.5) * 0.8)
    def orbit(s):
        x, y = s.uv[..., 0] - 0.5, s.uv[..., 1] - 0.5
        behind = (np.arctan2(y, x) / np.pi / 2 - s.t) % 1
        r = np.hypot(x, y) - 0.47
        line = np.maximum(1 - np.abs(r) * 42, 0.7 * (1 - np.abs(r + 0.05 * behind) * 42))
        return alpha(mix("#c04800", "#ffc040", behind), np.clip(line, 0, 1) * smooth(behind, 0.3, 1.0))
    globe(o, 0.33, plasma, frames=8, frametime=5)
    o.mesh(orb(radius=0.375, segments=14, rings=10), veil, size=48, frames=12, frametime=4, glow=True)
    bars, knots = [], []
    for x in (corner, 1 - corner):
        for y in (corner, 1 - corner):
            for z in (corner, 1 - corner):
                knots.append(orb((x, y, z), 0.075, 4, 2))
                for axis in range(3):
                    # Each bar bends in a little on its way to the middle of the edge
                    tip = 0.5 + (np.array((x, y, z)) - 0.5) * 0.92
                    tip[axis] = 0.5
                    bars.append(spike((x, y, z), tip, 0.06, sides=3))
    o.mesh(join(*bars, *knots), cage, glow=True)
    o.picture(panel(1.45, 1.45).turn("y", 25).turn("x", 20), orbit, size=64, frames=8, frametime=4, glow=True)
    o.particles("glow", ["#ff8a10", "#ff7000"], size=(0.75, 0.9), count=2, life=(50, 70), motion="still", area="center")
    o.particles("spark", ["#ffb040", "#ffe080"], size=(0.015, 0.03), count=4, life=(30, 60), motion="drift", speed=0.015)
    o.particles("wisp", ["#ff9020", "#c85000"], size=(0.12, 0.25), count=1, life=(30, 50), motion="orbit", speed=0.05)
    o.light = 12
    o.sound = "amethyst"


@ore("solarite")
def solarite(o):
    def surface(s):
        # A star on each of the six sides, so that one always looks at the player
        a = np.sort(np.abs(s.n), -1)[..., :2]
        r = np.hypot(a[..., 0], a[..., 1])
        star = np.sqrt(a[..., 0]) + np.sqrt(a[..., 1])
        grain = ridges(warp(s.p + loop(s.t, 0.05), 0.1, 4, seed=2), 5, 2, seed=5)
        color = ramp(grain, (0.1, "#ffe000"), (0.5, "#fff200"), (0.9, "#ffff50"))
        color = mix(color, "#ffbe00", 0.9 * smooth(r, 0.5, 0.38))
        return mix(color, "#fffff0", smooth(star, 0.7, 0.58))
    def corona(s):
        fire = fbm(warp(s.p + loop(s.t, 0.1), 0.15, 3, seed=7), 5, 3, seed=8)
        return alpha(ramp(fire, (0.4, "#ff6a00"), (0.8, "#ffc000")), 0.45 * smooth(fire, 0.5, 0.85))
    globe(o, 0.42, surface, steps=6, frames=8, frametime=5)
    globe(o, 0.48, corona, steps=6, frames=12, frametime=4)
    o.particles("glow", ["#ffc400", "#ff9000"], size=(0.95, 1.2), count=2, life=(50, 70), motion="still", area="center")
    o.particles("smoke", ["#b84c00", "#8a3600", "#e07000"], size=(0.4, 0.75), count=4, life=(50, 80), motion="out", speed=0.007)
    o.particles("spark", ["#ffd040", "#ffa020"], size=(0.02, 0.045), count=6, life=(30, 60), motion="orbit", speed=0.03)
    o.light = 15
    o.sound = "froglight"
