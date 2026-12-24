"""The ores of the mantle layer."""
import numpy as np

from orekit import *


def side(s):
    """0, 1 or 2 for the direction a face of a cube looks in, to give each its own drawing."""
    return int(np.argmax(np.abs(s.n[0, 0])))


def daylight(n):
    """The game's light on each side of a block, for glowing things that should not look flat."""
    return (np.abs(n) @ (0.66, 1.0, 0.82))[..., None]


def path_tube(points, radii, segments=8):
    """A tube through points, open at both ends."""
    points, verts = np.asarray(points, float), []
    ahead = np.gradient(points, axis=0)
    for at, d, r in zip(points, ahead, radii):
        a = np.cross(d, (0.3, 0.2, 1.0))
        a /= np.linalg.norm(a)
        b = np.cross(d / np.linalg.norm(d), a)
        verts += [at + r * (np.cos(t) * a + np.sin(t) * b) for t in np.arange(segments) * 2 * np.pi / segments]
    faces = [(k * segments + i, k * segments + (i + 1) % segments, (k + 1) * segments + (i + 1) % segments, (k + 1) * segments + i)
             for k in range(len(points) - 1) for i in range(segments)]
    return Mesh(verts, faces)


@ore("molybdenum")
def molybdenum(o):
    def paint(s):
        p = warp(s.p, 0.14, 5, seed=14)
        shard = fbm(p, (10, 5, 10), octaves=2, seed=21)
        facet = cells(p, (9, 5, 9), seed=2)[2]
        metal = smooth(shard + 0.7 * (facet - 0.5), 0.58, 0.68)
        return mix(ramp(facet, (0, "#070a12"), (1, "#1a2740")), ramp(facet, (0, "#2f4d78"), (0.6, "#5a86ba"), (1, "#a9cdf0")), metal)
    o.cube(paint)
    o.sound = "metal"


@ore("holmium")
def holmium(o):
    def paint(s):
        p = warp(warp(s.p, 0.28, 3.5, seed=1), 0.1, 8, seed=9)
        curl = ridges(p, (6, 9, 7), octaves=2, seed=5)
        body = ramp(fbm(p, 5, seed=3), (0.1, "#1f3550"), (0.9, "#477299"))
        body = mix(body, "#16263b", 0.7 * smooth(ridges(p, 5, octaves=2, seed=15), 0.6, 0.9))
        return mix(body, "#a4cfef", 0.85 * smooth(curl, 0.62, 0.9))
    o.cube(paint, size=64)
    o.sound = "metal"


@ore("andalusite")
def andalusite(o):
    spots = [[(0.2, 0.22, 0.1), (0.62, 0.14, 0.06), (0.5, 0.48, 0.07), (0.83, 0.42, 0.11), (0.16, 0.66, 0.06), (0.4, 0.82, 0.1), (0.8, 0.8, 0.06)],
             [(0.28, 0.16, 0.06), (0.74, 0.22, 0.11), (0.16, 0.46, 0.1), (0.5, 0.5, 0.06), (0.8, 0.6, 0.07), (0.3, 0.8, 0.07), (0.66, 0.86, 0.09)],
             [(0.2, 0.18, 0.07), (0.56, 0.26, 0.1), (0.85, 0.16, 0.06), (0.24, 0.52, 0.1), (0.62, 0.6, 0.06), (0.84, 0.74, 0.1), (0.3, 0.86, 0.06)]]

    def paint(s):
        thread = ridges(warp(s.p, 0.12, 5, seed=3), (7, 7, 7), seed=5)
        color = ramp(thread, (0.3, "#1a0c11"), (0.6, "#3e161c"), (0.95, "#96403a")) * daylight(s.n)
        for u, v, r in spots[side(s)]:
            x, y = np.abs(s.uv[..., 0] - u), np.abs(s.uv[..., 1] - v)
            off = np.abs(np.maximum(x, x * 0.5 + y * 0.866) - r)
            color = mix(color, "#8c2412", 0.6 * smooth(off, 0.05, 0.01))
            color = mix(color, "#ff6e38", smooth(off, 0.022, 0.012))
        return color
    o.cube(paint, size=64, glow=True)


@ore("cuspidine")
def cuspidine(o):
    def paint(s):
        p = warp(s.p, 0.1, 5, seed=2)
        edge = cells(p, 4, seed=7)[1]
        color = ramp(fbm(s.p, 8, seed=1), (0.1, "#18211f"), (0.6, "#36443f"), (1, "#66705c"))
        return mix(color, "#c9bb88", smooth(edge, 0.14, 0.01) * (0.3 + 0.7 * smooth(noise(s.p, 4, seed=5), 0.3, 0.7)))
    o.cube(paint)
    rng = np.random.default_rng(5)
    chips = Mesh([], [])
    for look in fan(6 * 9):
        axis = np.argmax(np.abs(look))
        at = rng.uniform(0.05, 0.95, 3)
        at[axis] = 1.006 if look[axis] > 0 else -0.006
        w, turn = rng.uniform(0.012, 0.03), rng.uniform(0, 90)
        cube = box(*(at - w), *(at + w)).turn("xyz"[axis], turn, at)
        face = cube.faces[(0, 2, 4)[axis] + (look[axis] > 0)]
        flat = cube.verts[list(face)]
        flat[:, axis] = at[axis]
        chips += Mesh(flat, [(0, 1, 2, 3)])
    o.flat(chips, "#fffbe8", glow=True)
    o.particles("square", ["#fffbe8", "#e8dcb0"], size=(0.015, 0.035), count=4, life=(30, 50), motion="drift", speed=0.012)


@ore("ancient_bronze")
def ancient_bronze(o):
    def paint(s):
        across = np.stack([3 * s.uv[..., 0] + 2 * s.uv[..., 1], 3 * s.uv[..., 0] - 2 * s.uv[..., 1]], -1) + 0.17 * side(s)
        scratch = np.maximum(noise(across @ ((1, 1), (1, -1)) @ ((1, 0, 0), (0, 1, 0)), (2.5, 14, 1), seed=3), fbm(s.p, 9, seed=4))
        color = ramp(scratch, (0.35, "#96500c"), (0.65, "#cf7c14"), (0.95, "#f7b02e"))
        tile = np.concatenate([np.floor(across), np.zeros(across.shape[:-1] + (1,)) + side(s)], -1)
        inside = across % 1
        bright = (noise(tile + 0.5, 1, seed=12) > 0.6) & (inside.sum(-1) < 0.8)
        color = mix(color, "#dcc584", 0.85 * bright)
        line = np.min(np.abs((across + 0.5) % 1 - 0.5), -1)
        thin = np.min(np.abs((across @ ((1, 0.4), (0.5, -1)) + 0.3) % 1 - 0.5), -1)
        return mix(mix(color, "#f5b836", 0.6 * smooth(thin, 0.05, 0.02)), "#ffd451", smooth(line, 0.07, 0.03))
    o.cube(paint, size=64)
    o.particles("glow", ["#ffa51e", "#ffc040", "#7fd6a0"], size=(0.06, 0.16), count=3, life=(30, 50), motion="drift", speed=0.008)
    o.sound = "metal"


def bolt(rng, at, ahead, steps):
    """A crooked line that keeps going one way."""
    points = [np.array(at)]
    for _ in range(steps):
        points.append(np.clip(points[-1] + np.array(ahead) + rng.uniform(-0.07, 0.07, 2), 0.05, 0.95))
    return list(zip(points[:-1], points[1:]))


@ore("galvanite")
def galvanite(o):
    shades = np.random.default_rng(3).random((3, 10, 10, 2))
    squares = [[(1, 1), (6, 2), (3, 5), (8, 7), (5, 8), (2, 8)], [(2, 2), (7, 1), (5, 4), (8, 5), (1, 6), (4, 8)], [(1, 3), (4, 1), (8, 2), (6, 5), (2, 7), (7, 8)]]

    def paint(s):
        q = np.clip(s.uv * 10, 0, 9.999)
        i, j = np.moveaxis(q.astype(int), -1, 0)
        u, v = np.moveaxis(q % 1, -1, 0)
        half = (u + np.where((i + j) % 2, v, 1 - v) > 1).astype(int)
        color = ramp(0.65 * shades[side(s), j, i, half] + 0.35 * half, (0, "#34351d"), (0.6, "#52542f"), (1, "#6d7042"))
        for a, b in squares[side(s)]:
            color = np.where(((i == a) & (j == b))[..., None], mix("#96976c", "#e2e0b4", u + v > 1), color)
        return color
    o.cube(paint, size=64)

    rng = np.random.default_rng(12)
    bolts = [bolt(rng, (0.3, 0.1), (0.05, 0.08), 6) + bolt(rng, (0.5, 0.42), (0.1, 0.03), 3),
             bolt(rng, (0.9, 0.55), (-0.09, 0.03), 5) + bolt(rng, (0.6, 0.62), (-0.03, 0.09), 3)]

    def lightning(s):
        k = int(round(s.t * 8))
        near = np.full(s.uv.shape[:-1], 9.0)
        for a, b in bolts[k // 4]:
            along = np.clip((s.uv - a) @ (b - a) / ((b - a) @ (b - a)), 0, 1)
            near = np.minimum(near, np.linalg.norm(s.uv - a - along[..., None] * (b - a), axis=-1))
        return alpha(mix("#e8e070", "#ffffff", smooth(near, 0.03, 0.008)), smooth(near, 0.035, 0.008) * (1, 0.6, 1, 0)[k % 4])
    o.cube(lightning, -0.012, 1.012, size=48, frames=8, frametime=4, glow=True, share="all")
    o.particles("spark", "#fff6b0", size=(0.02, 0.04), count=3, life=(10, 20), motion="out", speed=0.02)
    o.sound = "metal"


@ore("plutonium")
def plutonium(o):
    def core(s):
        cloud = fbm(s.p + loop(s.t, 0.08), 3.5, seed=2)
        rim = np.max(np.abs(s.uv - 0.5), -1)
        color = ramp(cloud, (0.2, "#ff6238"), (0.6, "#ff8a62"), (0.95, "#ffd2ac"))
        return mix(color, "#ff2a1a", 0.9 * smooth(rim, 0.43, 0.5)) * (0.4 + 0.6 * daylight(s.n))
    o.cube(core, frames=12, frametime=4, glow=True)

    def plasma(s):
        line = ridges(warp(s.p + loop(s.t, 0.1), 0.12, 6, seed=3), 5, octaves=2, seed=8)
        rim = 2 * np.max(np.abs(s.uv - 0.5), -1)
        strength = smooth(rim, 0.6, 0.75) * smooth(rim + 0.3 * noise(s.p, 6, seed=4), 1.12, 0.88)
        return alpha(mix("#d81008", "#ff6a50", smooth(line, 0.8, 1)), strength * smooth(line, 0.5, 0.85))
    o.cube(plasma, -0.16, 1.16, size=64, frames=12, frametime=3, glow=True, share="all", inside=True)
    o.particles("glow", "#ff1a10", size=(1.0, 1.15), count=2, life=(50, 70), motion="still", area="center")
    o.particles("wisp", ["#ff2a18", "#c00c08"], size=(0.1, 0.2), count=5, life=(25, 45), motion="rise", speed=0.008, spin=3)
    o.light = 7


@ore("pyrite")
def pyrite(o):
    def matrix(s):
        color = ramp(fbm(s.p, 4, seed=3), (0.1, "#94922e"), (0.5, "#bdb948"), (0.9, "#e2de84"))
        return mix(color, "#efecbe", 0.8 * smooth(np.max(np.abs(s.uv - 0.5), -1), 0.43, 0.49)) * daylight(s.n)
    o.cube(matrix, glow=True)

    def crystal(s):
        light = 0.62 + 0.38 * smooth(s.n @ np.array((0.3, 0.85, 0.42)), -0.6, 0.9)
        return ramp(fbm(s.p, 5, seed=5), (0, "#efd80c"), (0.6, "#fff22c"), (1, "#fffcaa")) * light[..., None]
    cubes = []
    for center, size, axis, degrees in (
            ((0.42, 0.89, 0.4), 0.5, (1, 0.6, 0.3), 24), ((0.8, 0.96, 0.7), 0.24, (0.3, 1, 0.8), 40), ((0.2, 0.96, 0.82), 0.2, (1, 0, 0.6), 35),
            ((0.3, 0.6, 0.88), 0.48, (0.3, 0.4, 1), 28), ((0.78, 0.3, 0.95), 0.34, (1, 0.5, 0.7), 34), ((0.24, 0.16, 0.97), 0.24, (0.2, 1, 0.4), 42),
            ((0.88, 0.55, 0.38), 0.5, (1, 0.3, 0.4), 26), ((0.96, 0.8, 0.82), 0.24, (0.4, 1, 0.2), 38), ((0.97, 0.17, 0.74), 0.24, (1, 0.6, 0), 30),
            ((0.08, 0.6, 0.6), 0.48, (1, 0.2, 0.5), 30), ((0.05, 0.24, 0.24), 0.28, (0.6, 1, 0.2), 36),
            ((0.4, 0.4, 0.08), 0.48, (0.5, 0.2, 1), 24), ((0.78, 0.76, 0.05), 0.28, (1, 0.7, 0.2), 38), ((0.55, 0.08, 0.5), 0.48, (0.4, 1, 0.5), 30)):
        half = np.full(3, size / 2)
        cubes.append(box(*(center - half), *(center + half)).turn(axis, degrees, center))
    o.mesh(join(*cubes), crystal, size=128, glow=True)
    o.particles("glow", "#ffc61a", size=(1.0, 1.15), count=2, life=(50, 70), motion="still", area="center")
    o.particles("star4", ["#fffbd0", "#ffe860"], size=(0.08, 0.16), count=6, life=(20, 40), motion="drift", speed=0.004)
    o.light = 6
    o.sound = "metal"


@ore("antimony")
def antimony(o):
    def metal(s):
        n = fbm(warp(s.p, 0.14, 6, seed=1), (9, 7, 9), seed=3)
        color = ramp(n, (0.1, "#485f86"), (0.45, "#7b95ba"), (0.7, "#a5bcd8"), (0.95, "#eef5fd"))
        return mix(color, "#ffffff", 0.45 * s.n[..., 1])
    o.cube(metal)

    corner = []
    for along, out, height, w in ((0, 0.03, 1.2, 0.033), (0.075, 0.0, 1.06, 0.03), (-0.07, 0.01, 1.02, 0.032), (0.03, 0.07, 0.86, 0.03), (-0.045, 0.08, 0.7, 0.028),
                                  (0.125, 0.0, 0.78, 0.028), (-0.125, 0.0, 0.62, 0.03), (0.08, 0.06, 0.52, 0.026), (0.0, 0.11, 0.42, 0.024)):
        corner.append(box(along - w, 0.18, out - w - 0.06, along + w, 0.12 + height, out + w - 0.06).turn("x", 14, (0, 0.2, 0)))
    corner = join(*corner)
    columns = join(*(corner.turn("y", 45 + 90 * k, (0, 0, 0)).move(x, 0, z) for k, (x, z) in enumerate(((1, 1), (1, 0), (0, 0), (0, 1)))))

    def crystal(s):
        color = ramp(s.p[..., 1], (0.1, "#7d9ac2"), (0.7, "#b4cae2"), (1.3, "#ecf6ff"))
        return mix(color, "#ffffff", smooth(s.n[..., 1], 0.8, 0.95))
    o.mesh(columns, crystal, size=128, shade=0.45, near=unit_cube())
    o.particles("star4", ["#ffffff", "#cfe4ff"], size=(0.05, 0.12), count=5, life=(20, 40), motion="drift", speed=0.004)
    o.particles("smoke", ["#aab4c4", "#7c8798"], size=(0.15, 0.3), count=2, life=(40, 70), motion="drift", speed=0.006)
    o.light = 3
    o.sound = "amethyst"


@ore("glaucodot")
def glaucodot(o):
    def stone(s):
        p = warp(s.p, 0.1, 6, seed=2) @ np.array(((1, 0.5, 0), (-0.5, 1, 0.5), (0, -0.5, 1)))
        n = fbm(p, (12, 6, 12), octaves=3, seed=4) + 0.18 * s.n[..., 1]
        return ramp(n, (0.2, "#1c2632"), (0.42, "#50637a"), (0.65, "#8ea4bb"), (0.95, "#ecf3fa"))

    def chunk(s):
        n = fbm(s.p, 11, seed=7)
        return ramp(n, (0.15, "#262d38"), (0.5, "#5f6a7a"), (0.9, "#c3ccd6"))
    o.cube(stone)
    lumps = (((0.98, 0.98, 0.26), 0.25), ((0.74, 1.04, 0.2), 0.17), ((0.68, 0.0, 0.98), 0.25), ((0.94, 0.04, 0.84), 0.22), ((0.03, 0.72, 0.96), 0.17),
             ((0.0, 0.3, 0.1), 0.27), ((0.22, 0.14, 0.0), 0.2), ((0.55, 0.92, 0.0), 0.16))
    rocks = join(*(rock(center, size, i + 1, rough=0.22) for i, (center, size) in enumerate(lumps)))
    o.mesh(rocks, chunk, size=128, shade=0.75, near=unit_cube())
    o.particles("smoke", ["#7d8a99", "#4d5866"], size=(0.15, 0.3), count=2, life=(40, 70), motion="drift", speed=0.006)
    o.particles("spark", "#dfeaf5", size=(0.012, 0.025), count=5, life=(30, 60), motion="drift", speed=0.008)
    o.sound = "deepslate"


@ore("solid_bromine")
def solid_bromine(o):
    def outer(s):
        rim = np.max(np.abs(s.uv * 3 % 1 - 0.5), -1)
        r = np.linalg.norm(s.uv - 0.5, axis=-1)
        edge = smooth(rim, 0.4, 0.43)
        color = mix(mix("#96441a", "#ffb43c", smooth(r, 0.42, 0.05)), "#ffb68c", edge) * (0.4 + 0.6 * daylight(s.n))
        return alpha(color, (0.46 - 0.24 * smooth(r, 0.32, 0.08) + 0.5 * edge) * smooth(rim, 0.475, 0.455))
    o.cube(outer, 0.005, 0.995, size=64, glow=True)

    def inner(s):
        edge = smooth(np.max(np.abs(s.uv - 0.5), -1), 0.42, 0.46)
        return alpha(mix("#b4561f", "#e8823e", edge), 0.03 + 0.35 * edge)
    panes = Mesh([], [])
    for k in range(27):
        cell = np.array((k // 9, k // 3 % 3, k % 3))
        cube = box(*(cell / 3 + 0.014), *(cell / 3 + 0.319))
        for f in cube.faces:
            face = Mesh(cube.verts[list(f)], [(0, 1, 2, 3)])
            if (cell != 1).any() and np.abs(face.verts.mean(0) - 0.5).max() < 0.48:
                panes += face
    o.picture(panes, inner, size=16, glow=True)

    def sun(s):
        return alpha(ramp(fbm(s.p + loop(s.t, 0.05), 8, seed=2), (0.2, "#ffdc48"), (0.6, "#fff08a"), (1, "#ffffff")), 0.98)
    o.mesh(orb(radius=0.13, segments=14, rings=8), sun, size=32, frames=12, glow=True)
    o.flat(orb(radius=0.18, segments=12, rings=8), (*rgb("#fff07a"), 0.5), glow=True)
    o.flat(orb(radius=0.25, segments=12, rings=7), (*rgb("#ffd040"), 0.3), glow=True)
    o.particles("glow", "#ffc82e", size=(0.45, 0.55), count=2, life=(40, 60), motion="still", area="center")
    o.particles("glow", ["#ffc84a", "#ff9a2a"], size=(0.06, 0.14), count=6, life=(40, 60), motion="drift", speed=0.004, area="inside")
    o.light = 9
    o.sound = "glass"


def slab(low, high, size, seed, rough):
    """A square plate with broken edges. The corners stay sharp when rough is small."""
    rng = np.random.default_rng(seed)
    edge = [(-1, -1), (-0.4, -1), (0.3, -1), (1, -1), (1, -0.3), (1, 0.4), (1, 1), (0.4, 1), (-0.3, 1), (-1, 1), (-1, 0.4), (-1, -0.4)]
    verts = []
    for y in (low, high):
        for x, z in edge:
            r = size / 2 * (1 - rough * rng.random())
            verts.append((0.5 + x * r, y + (rng.random() - 0.5) * rough * 0.12, 0.5 + z * r))
    n = len(edge)
    verts += [(0.5, low, 0.5), (0.5, high, 0.5)]
    faces = [((i + 1) % n, i, n + i, n + (i + 1) % n) for i in range(n)]
    faces += [(i, (i + 1) % n, 2 * n) for i in range(n)] + [(n + (i + 1) % n, n + i, 2 * n + 1) for i in range(n)]
    return outward(Mesh(verts, faces))


@ore("rusticog")
def rusticog(o):
    slabs = join(
        slab(0.81, 1.0, 1.0, 1, 0.03), slab(0.6, 0.74, 1.12, 2, 0.2).turn("y", 13), slab(0.41, 0.6, 0.98, 3, 0.08).turn("y", -6),
        slab(0.2, 0.33, 1.12, 4, 0.22).turn("y", 18), slab(0.0, 0.13, 0.94, 5, 0.08).turn("y", -4))

    def rust(s):
        n = fbm(warp(s.p, 0.08, 6, seed=1), 6, seed=3)
        color = ramp(n, (0.15, "#8a2a12"), (0.4, "#d25626"), (0.62, "#f58446"), (0.9, "#ffbe84"))
        return mix(color, "#561b0e", 0.75 * smooth(fbm(s.p, 9, seed=9), 0.6, 0.72))
    o.mesh(slabs, rust, size=128, shade=0.3)

    def heat(s):
        return ramp(fbm(s.p + loop(s.t, 0.1), 5, seed=6), (0.2, "#e0200a"), (0.6, "#ff4a18"), (0.95, "#ffae4a"))
    o.cube(heat, (0.09, 0.04, 0.09), (0.91, 0.95, 0.91), frames=12, frametime=4, glow=True, share="all")
    o.particles("smoke", ["#ff4a14", "#d42a08", "#8a1a06"], size=(0.2, 0.4), count=7, life=(40, 70), motion="rise", speed=0.008)
    o.particles("glow", "#ff3208", size=(1.0, 1.15), count=2, life=(50, 70), motion="still", area="center")
    o.particles("spark", ["#ff8a3c", "#ff4a14"], size=(0.015, 0.035), count=6, life=(30, 60), motion="rise", speed=0.015)
    o.light = 10
    o.sound = "netherite"


def globe(o, center, radius, segments, rings, paint, size=64, frames=12, frametime=4):
    """A glowing sphere with evenly sized pixels. Its picture goes around twice, so s.n and what is painted repeat after half a turn."""
    grid = (np.arange(size) + 0.5) / size
    uv = np.stack(np.meshgrid(grid, grid), -1)

    def out(u, v):
        return np.stack([np.sin(np.pi * v) * np.cos(np.pi * u), np.cos(np.pi * v), -np.sin(np.pi * v) * np.sin(np.pi * u)], -1)
    n = out(uv[..., 0], uv[..., 1])
    texture = o._texture([paint(Surface(center + radius * n, n, uv, k / frames)) for k in range(frames)], frametime)
    quads = []
    for i in range(segments):
        for k in range(rings):
            u, v = np.array((i, i, i + 1, i + 1)) * 2 / segments, np.array((k, k + 1, k + 1, k)) / rings
            quads.append(np.column_stack([center + radius * out(u, v), u - (i * 2 // segments), v]))
    o._part(texture, True, quads, [None] * len(quads))


def arcs(n, t, count, seed, width, low=0.0, high=0.45):
    """Fine circles around a globe that sway with time. n is the direction from its middle, 1 is on a line.
    low and high: how far from the middle the circles cut, so 0 makes great circles and 0.8 small ones."""
    rng = np.random.default_rng(seed)
    total = np.zeros(n.shape[:-1])
    for axis, at in zip(rng.normal(size=(count, 3)), rng.uniform(low, high, count)):
        for half_turn in (n, n * (-1, 1, -1)):
            off = np.abs(half_turn @ (axis / np.linalg.norm(axis)) - at - 0.12 * np.sin(2 * np.pi * (t + at)))
            fade = smooth(noise(half_turn, 1.5, seed + int(100 * abs(at))), 0.25, 0.6)
            total = np.maximum(total, smooth(off, width, width * 0.3) * fade)
    return total


@ore("vanadinite")
def vanadinite(o):
    def glass(s):
        rim = np.max(np.abs(s.uv - 0.5), -1)
        edge = smooth(rim, 0.46, 0.485)
        return alpha(mix("#c00a0c", "#ff2a24", edge) * daylight(s.n), 0.34 + 0.35 * edge)
    o.cube(glass, glow=True, inside=True)

    def lightning(s):
        line = arcs(s.n, s.t, 6, 3, 0.07)
        return alpha(mix("#d40a0a", "#ff6654", line), 0.14 + 0.86 * line)
    globe(o, 0.5, 0.4, 16, 10, lightning)
    o.mesh(orb(radius=0.1, segments=12, rings=8), lambda s: alpha(mix("#ff2a1c", "#ff8a6c", noise(s.p, 14)), 0.98), size=32, glow=True)
    for radius, thick, x, z in ((0.455, 0.035, 72, 18), (0.44, 0.02, 15, 20)):
        o.flat(ring(radius=radius, thickness=thick, height=0.02, segments=24).turn("x", x).turn("z", z), "#ff3a30", glow=True)
    o.flat(join(*(spike((0.5, 0.5, 0.5), 0.5 + (0.17 + 0.07 * (i % 3)) * d, 0.026, 3) for i, d in enumerate(fan(16)))), "#ff4030", glow=True)
    o.particles("glow", "#ff0c0c", size=(1.0, 1.15), count=1, life=(50, 70), motion="still", area="center")
    o.particles("streak", ["#ff1c14", "#ff4a3a"], size=(0.12, 0.25), count=6, life=(15, 30), motion="out", speed=0.03)
    o.particles("square", ["#ff1a14", "#a80a0a"], size=(0.03, 0.07), count=4, life=(30, 60), motion="out", speed=0.01, spin=3)
    o.light = 12
    o.sound = "glass"


@ore("alternium")
def alternium(o):
    def crystal(s):
        x, y = np.moveaxis(s.uv - 0.5, -1, 0)
        r, angle = 2 * np.hypot(x, y), np.arctan2(y, x)
        shift = 0.9 * wave(s.t, -0.25)
        star = smooth(r * (1.35 - 0.55 * np.cos(4 * angle) - 0.2 * np.sin(8 * angle + 2 * np.pi * s.t)), 0.95, 0.25)
        color = mix(mix("#b81eff", "#4438ff", shift), mix("#7408f8", "#2014f4", shift), smooth(r, 0.4, 1.3))
        color = mix(color, mix("#dc30ff", "#7a78ff", shift), 0.85 * star)
        return mix(color, mix("#ffa8ff", "#d4dcff", shift), 0.8 * smooth(r, 0.45, 0)) * (0.55 + 0.45 * daylight(s.n))
    o.cube(crystal, frames=16, frametime=5, glow=True)

    def ray(s):
        u, v = 2 * np.abs(s.uv[..., 0] - 0.5), 1 - s.uv[..., 1]
        inside = np.clip(1 - u / np.maximum(1 - 0.75 * v, 1e-3), 0, 1)
        return alpha(mix("#7038ff", "#2a14ff", v), smooth(inside, 0, 0.8) * smooth(v, 0, 0.25) * (1 - v) ** 0.8 * (0.65 + 0.35 * wave(s.t)))
    rng = np.random.default_rng(6)
    rays = []
    for d in fan(90):
        near = 0.5 / np.abs(d).max()
        rays.append(aim(rng.uniform(0.22, 0.45), near + 0.01, near + rng.uniform(0.22, 0.38), d, rng.uniform(0, 180)))
    o.picture(join(*rays), ray, frames=8, frametime=5, glow=True)
    o.particles("glow", "#3a14ff", size=(1.15, 1.3), count=2, life=(50, 70), motion="still", area="center")
    o.particles("glow", ["#a00a60", "#6a0a90"], size=(1.6, 1.9), count=1, life=(50, 70), motion="still", area="center")
    o.particles("star4", ["#ff8cff", "#8a7cff"], size=(0.06, 0.14), count=4, life=(20, 40), motion="out", speed=0.012)
    o.light = 15
    o.sound = "amethyst"


def fan(count):
    """Directions spread evenly over a sphere."""
    k = np.arange(count) + 0.5
    y, a = 1 - 2 * k / count, k * 2.39996
    r = np.sqrt(1 - y * y)
    return np.stack([r * np.cos(a), y, r * np.sin(a)], -1)


def aim(width, near, far, direction, roll):
    """A panel that starts at a distance from the middle of the block and points away from it."""
    mesh = panel(width, far - near, (0.5, 0.5 + (near + far) / 2, 0.5)).turn("y", roll)
    axis = np.cross((0, 1, 0), direction)
    return mesh.turn(axis, np.degrees(np.arccos(np.clip(direction[1], -1, 1))))


def comet(o, start, ahead, radii, segments, paint, size=64, frames=8):
    """A tube with its texture wrapped around it once: u goes around and v from the start to the end."""
    mesh = path_tube(start + np.asarray(ahead) * np.linspace(0, 1, len(radii))[:, None], radii, segments)
    grid = (np.arange(size) + 0.5) / size
    uv = np.stack(np.meshgrid(grid, grid), -1)
    texture = o._texture([paint(Surface(None, None, uv, k / frames)) for k in range(frames)], 4)
    quads = []
    for i, face in enumerate(mesh.faces):
        k, j = divmod(i, segments)
        corners = np.array(((j, k), (j + 1, k), (j + 1, k + 1), (j, k + 1)), float) / (segments, len(radii) - 1)
        quads.append(np.concatenate([mesh.verts[list(face)], corners], 1))
    quads += [q[::-1] for q in quads]
    o._part(texture, True, quads, [None] * len(quads))


@ore("viverra")
def viverra(o):
    ball, tail = np.array((0.56, 0.42, 0.5)), np.array((-0.82, 0.88, -0.04))

    def shell(s):
        gold = arcs(s.n, s.t, 7, 21, 0.04, 0.35, 0.8)
        turned = np.maximum(fbm(s.n + loop(s.t, 0.15), 1.6, octaves=2, seed=5), fbm(s.n * (-1, 1, -1) + loop(s.t, 0.15), 1.6, octaves=2, seed=5))
        cloud = 0.45 * smooth(turned, 0.7, 0.9)
        color = mix("#140e09", ramp(np.maximum(gold, cloud), (0.2, "#a8650f"), (1, "#ffcb58")), smooth(gold, 0.1, 0.5) + cloud)
        return alpha(color, np.maximum(0.3 + cloud, smooth(gold, 0.1, 0.6)))
    globe(o, ball, 0.4, 16, 12, shell)

    def eye(s):
        d = (s.p - ball) / 0.2
        n = fbm(d * 0.6 + loop(s.t, 0.2), 3, seed=8)
        color = ramp(n, (0.25, "#c26a0c"), (0.5, "#ffb42e"), (0.8, "#ffe48c"))
        # A dark hole towards each side a player may look from
        for hole in ((1, 0.6, 1), (1, 0.6, -1), (-1, 0.6, 1), (-1, 0.6, -1), (0, -1, 0)):
            color = mix(color, "#070402", smooth(d @ (hole / np.linalg.norm(hole)) + 0.12 * (n - 0.5), 0.8, 0.93))
        return color
    o.mesh(orb(ball, 0.2, 14, 10), eye, size=48, frames=12, frametime=4, glow=True)

    def strands(seed, thin):
        def paint(s):
            angle, along = 2 * np.pi * (s.uv[..., 0] + 0.12 * np.sin(4 * s.uv[..., 1] + seed)), s.uv[..., 1]
            flow = 0.35 * np.sin(2 * np.pi * (s.t + along))
            streak = fbm(np.stack([2.2 * np.cos(angle), 2.2 * np.sin(angle), 0.9 * along + 0.2 * flow], -1) + loop(s.t, 0.1), 1.5, octaves=3, seed=seed)
            gold = smooth(streak, 0.5, 0.66)
            body = smooth(np.abs(streak - 0.47), 0.0, 0.1)
            color = mix("#130d08", ramp(streak, (0.5, "#93560f"), (0.7, "#f0a632"), (0.9, "#ffd87a")), gold)
            ragged = noise(np.stack([np.cos(angle), np.sin(angle), 0 * angle], -1), 3, seed)
            return alpha(color, thin * (0.25 + 0.75 * body) * smooth(along + 0.35 * ragged, 1.12, 0.6) * smooth(along + 0.2 * ragged, 0.04, 0.24))
        return paint
    t = np.linspace(0, 1, 7)
    comet(o, ball + 0.13 * tail, 0.88 * tail, 0.375 * (1 - 0.8 * t ** 0.9), 10, strands(3, 0.85))
    comet(o, ball + 0.2 * tail, 0.72 * tail, 0.24 * (1 - 0.85 * t), 8, strands(13, 1.0), size=32)
    for radius, x, z, color in ((0.48, 70, 25, "#c98a24"), (0.45, 25, -30, "#1a1410")):
        o.flat(ring(ball, radius, 0.01, 0.01, 24).turn("x", x, ball).turn("z", z, ball), color, glow=True)
    o.particles("smoke", ["#15100c", "#2a2018"], size=(0.15, 0.3), count=4, life=(40, 70), motion="drift", speed=0.008)
    o.particles("wisp", ["#e0a030", "#1a120a"], size=(0.08, 0.15), count=3, life=(30, 50), motion="orbit", speed=0.04)
    o.particles("spark", ["#ffc850", "#1a120a"], size=(0.015, 0.035), count=5, life=(30, 60), motion="drift", speed=0.01)
    o.light = 8
    o.sound = "netherite"
