"""The ores of the basalt layer."""
import math

import numpy as np

from orekit import *


def slanted(p, stretch=0.45, lean=0.7):
    """The point, turned a bit and stretched, so that noise makes flakes that lean to one side."""
    x, y, z = p[..., 0], p[..., 1], p[..., 2]
    along = y + lean * (x + z) * 0.7
    return np.stack([x - lean * y, along * stretch, z - lean * y], -1)


def rising(p, t, scale, seed=0):
    """Noise that streams upwards and still ends as it began: two streams that take turns."""
    first = noise(p - np.array((0, t, 0)), scale, seed)
    second = noise(p - np.array((0, t - 1, 0)), scale, seed)
    return first * (1 - t) + second * t


def twinkle(s, count, size, seed=0, arms=4, margin=0.06):
    """Small stars on the faces of a cube that come and go."""
    rng = np.random.default_rng(seed)
    points = [(*(margin + (1 - 2 * margin) * rng.random(2)), max(0.0, np.sin(math.tau * (s.t + rng.random()))) * rng.uniform(0.6, 1.2)) for _ in range(count)]
    return smooth(stars(s.uv, points, size, arms), 0, 0.45)


def rim(uv, width):
    """1 on the edges of a face, 0 further in than width."""
    return smooth(np.minimum(uv, 1 - uv).min(-1), width, 0)


@ore("hemimorphite")
def hemimorphite(o):
    def flakes(s):
        n = fbm(slanted(s.p), 9, octaves=2, seed=4, rough=0.6)
        teal = ramp(fbm(s.p, 5, seed=8), (0.2, "#176a98"), (0.8, "#2290ba"))
        cyan = mix("#25b4dc", "#3ccbe8", fbm(s.p, 9, seed=3))
        color = mix(teal, cyan, smooth(n, 0.4, 0.46))
        return mix(color, "#90dcf4", smooth(n, 0.6, 0.65))
    o.cube(flakes)


@ore("druzurite")
def druzurite(o):
    def stone(s):
        n = fbm(slanted(s.p, 0.5), 8, octaves=2, seed=11, rough=0.6)
        blue = ramp(fbm(s.p, 6, seed=5), (0.25, "#070d5e"), (0.55, "#0a18a8"), (0.8, "#1230ee"))
        color = mix(blue, "#3f4a86", smooth(n, 0.63, 0.68))
        return mix(color, "#d4ecff", twinkle(s, 12, 0.1, seed=3))
    o.cube(stone)


@ore("turquenite")
def turquenite(o):
    def tiles(s):
        u, v = s.uv[..., 0], s.uv[..., 1]
        if abs(s.n[0, 0, 1]) > 0.5:
            a, b = 2.5 * (u + v), 2.5 * (u - v) + 5
        else:
            a, b = 3.6 * u - 1.6 * v + 4, 1.9 * v + 2.2 * u
        dark = (np.floor(a) + np.floor(b)) % 2
        slope = (a % 1) * 0.6 + (b % 1) * 0.4
        light = 0.32 + 0.25 * noise(np.stack([np.floor(a), np.floor(b), 0 * a], -1), 1, seed=8) + 0.35 * slope - 0.3 * dark + 0.3 * (noise(np.stack([a, b * 0.2, 0 * a], -1), 5, seed=6) - 0.5)
        shine = smooth(np.abs((u * 0.5 + v * 0.5 - s.t) % 1 - 0.5), 0.12, 0)
        light = light + 0.16 * shine * (1 - dark)
        return ramp(light, (0, "#0e6c88"), (0.3, "#16a4bc"), (0.6, "#2cd4e2"), (1, "#a6f8f6"))
    o.cube(tiles, frames=8, frametime=5)
    o.sound = "glass"


@ore("yvonite")
def yvonite(o):
    def cobbles(s):
        grain = fbm(slanted(s.p, 0.3), 9, octaves=2, seed=9)
        violet = ramp(grain, (0.1, "#34339a"), (0.4, "#5654d6"), (0.75, "#7a76f4"), (1, "#9a96ff"))
        crack = ramp(grain, (0.2, "#17172c"), (0.8, "#3a3a58"))
        _, edge, _ = cells(warp(s.p, 0.12, 4, seed=5), 1.9, seed=20)
        return mix(crack, violet, smooth(edge + 0.16 * (grain - 0.5), 0.03, 0.13))
    o.cube(cobbles)
    o.sound = "deepslate"


@ore("chalcedony")
def chalcedony(o):
    def core(s):
        base = ramp(s.p[..., 1], (0, "#1a40c8"), (0.7, "#2a5ce0"), (1, "#4a86f0"))
        base = mix(base, "#4fb2ff", smooth(s.n[..., 1], 0.5, 1))
        return mix(base, "#8cc4ff", 0.3 * (noise(warp(s.p, 0.2, 2, seed=1), 1.5, seed=5) * 5 % 1) ** 3)
    def skin(s):
        veils = (noise(warp(s.p, 0.2, 2, seed=7), 1.7, seed=3) * 6 % 1) ** 4
        star = twinkle(s, 14, 0.06, seed=12)
        cover = np.maximum.reduce([0.05 + 0.32 * veils, star, 0.4 * rim(s.uv, 0.06)])
        return alpha(mix("#8ccaff", "#ffffff", star), cover)
    o.cube(core, 0.015, 0.985, glow=True)
    o.cube(skin, 0.001, 0.999, frames=10, frametime=5, glow=True)
    o.particles("star4", ["#d8f0ff", "#8cc8ff"], size=(0.03, 0.06), count=2, motion="still", life=(20, 35))
    o.light = 4
    o.sound = "amethyst"


@ore("bluesteel")
def bluesteel(o):
    def steel(s):
        _, _, flake = cells(warp(slanted(s.p, 0.5), 0.08, 6), 8, seed=3)
        patches = ramp(flake, (0, "#12384c"), (0.5, "#1d5a72"), (1, "#3f8aa0"))
        patches = mix(patches, "#1f86c8", 0.45 * smooth(s.n[..., 1], 0.5, 1))
        sweep = smooth(np.abs((s.uv.sum(-1) / 2 - s.t) % 1 - 0.5), 0.1, 0)
        color = mix(patches, "#59d2f0", 0.4 * sweep)
        return mix(color, "#3fc4ee", 0.7 * rim(s.uv, 0.035))
    o.cube(steel, frames=12, frametime=5)
    o.particles("star4", ["#28c8f8", "#1b8fd8"], size=(0.08, 0.2), count=2, motion="drift", speed=0.008, life=(25, 45))
    o.light = 3
    o.sound = "metal"


@ore("afghanite")
def afghanite(o):
    def stone(s):
        n = fbm(slanted(s.p, 0.35), 13, octaves=2, seed=2, rough=0.5)
        color = ramp(noise(s.p, 5, seed=4), (0.2, "#6a78dc"), (0.5, "#8492f8"), (0.8, "#a6b2ff"))
        color = mix(color, "#535b78", 0.85 * smooth(n, 0.36, 0.26))
        color = mix(color, "#dfe4ff", 0.75 * smooth(n, 0.7, 0.82))
        top = ramp(n, (0.15, "#aeb0c8"), (0.4, "#dcdcf2"), (0.8, "#ffffff"))
        color = mix(color, top, 0.85 * smooth(s.n[..., 1], 0.5, 1))
        return mix(color, "#ffffff", twinkle(s, 5, 0.17, seed=9, margin=0.15))
    o.cube(stone, frames=10, frametime=4)
    o.particles("star4", ["#ffffff", "#d4dcff"], size=(0.06, 0.12), count=2, motion="still", life=(15, 30))
    o.particles("shard", ["#5a6cff", "#8f9cff"], size=(0.03, 0.05), count=2, motion="out", speed=0.008, spin=6)
    o.light = 3


def ice_shell(steps, seed):
    """A cube of flat facets that bulges out by a random amount at each corner of a grid, less at the corners of the cube."""
    rng = np.random.default_rng(seed)
    places, verts, faces = {}, [], []

    def corner(p):
        key = tuple(np.round(p, 6))
        if key not in places:
            places[key] = len(verts)
            round_ = np.abs(p - 0.5).max() / np.linalg.norm(p - 0.5)
            verts.append(0.5 + (p - 0.5) * (1.01 + rng.uniform(0.03, 0.26) * round_ ** 2))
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
        _, edge, shade = cells(s.p, 3.5, seed=4)
        n = fbm(s.p, 6, seed=2)
        color = ramp(0.5 * shade + 0.5 * n, (0.1, "#1420b4"), (0.5, "#2038e8"), (0.9, "#4a6cff"))
        color = mix(color, "#7fa4ff", 0.5 * smooth(edge, 0.05, 0))
        color = mix(color, "#4f8cff", 0.5 * smooth(s.n[..., 1], 0.5, 1))
        return mix(color, "#e6ecff", twinkle(s, 7, 0.13, seed=5, arms=6, margin=0.12))
    o.cube(core, 0.03, 0.97, frames=12, frametime=5, glow=True)
    shell = ice_shell(4, seed=3)
    facets = np.random.default_rng(1).permutation(len(shell.faces))
    for part, color in ((facets[:10], (0.85, 0.95, 1, 0.55)), (facets[10:38], (0.6, 0.8, 1, 0.28)), (facets[38:], (0.4, 0.6, 1, 0.13))):
        o.flat(Mesh(shell.verts, [shell.faces[i] for i in part]), color, glow=True)
    o.particles("snowflake", ["#e0eaff", "#9fb4ff"], size=(0.05, 0.09), count=3, motion="drift", speed=0.008, life=(30, 60), spin=2)
    o.particles("glow", ["#a8b8ff", "#5a78ff"], size=(0.04, 0.08), count=2, motion="drift", speed=0.006, life=(30, 50))
    o.particles("smoke", "#2a2ab0", size=(0.2, 0.35), count=1, motion="drift", speed=0.008, life=(40, 60))
    o.light = 7
    o.sound = "glass"


@ore("coldfirium")
def coldfirium(o):
    def stone(s):
        n = fbm(s.p, 7, seed=3)
        color = ramp(n, (0.2, "#0b1138"), (0.6, "#1a2766"), (0.9, "#30459c"))
        _, edge, _ = cells(warp(s.p, 0.12, 5), 3.6, seed=7)
        veins = 0.8 * smooth(edge, 0.1, 0.01)
        pulse = 0.55 + 0.45 * wave(s.t, noise(s.p, 2, seed=5))
        color = mix(color, "#2a70ff", veins * pulse)
        return mix(color, "#b4f6ff", smooth(s.n[..., 1], 0.5, 1) * smooth(noise(s.p, 5, seed=6) + 0.3 - np.hypot(s.p[..., 0] - 0.5, s.p[..., 2] - 0.5), 0.3, 0.7))
    def fire(s):
        x, y = np.abs(s.p[..., 0] - 0.5) * 2, s.p[..., 1]
        flow = rising(s.p, s.t, (5, 3, 5), seed=2)
        body = 1.25 - y * 0.9 - x * (0.25 + 1.1 * y) + (flow - 0.5) * 1.6 * (0.25 + y)
        color = ramp(body, (0.2, "#0a35ff"), (0.45, "#1aa0ff"), (0.75, "#5ff0ff"), (1.05, "#e8ffff"))
        return alpha(color, smooth(body, 0.18, 0.5) * smooth(x, 1, 0.7) * smooth(y, 1, 0.8) * 0.9)
    def trail(s):
        along = (np.arctan2(s.p[..., 2] - 0.5, s.p[..., 0] - 0.5) / math.tau * 2 - s.t) % 1
        return alpha(mix("#0f5cff", "#4cc4ff", along), along ** 1.5 * smooth(along, 1, 0.85))
    o.cube(stone, frames=8, frametime=6)
    flame = panel(0.95, 0.48, (0.5, 1.235, 0.76)).turn("x", -20, (0.5, 1, 0.76))
    o.picture(join(*(flame.turn("y", a) for a in (0, 90, 180, 270))), fire, frames=14, glow=True)
    hoop = ring(radius=0.8, thickness=0.012, height=0.025, segments=24)
    o.mesh(join(hoop.turn("x", 14), hoop.scale(0.96).turn("x", -22).turn("z", 18)), trail, frames=12, glow=True)
    o.particles("glow", ["#0a3cff", "#0a50ff"], size=(1.2, 1.4), count=2, life=(45, 60), motion="still", area="center")
    o.particles("glow", ["#7ff4ff", "#2fa8ff"], size=(0.05, 0.13), count=4, motion="rise", speed=0.025, life=(20, 40), area="top")
    o.particles("snowflake", ["#6fd0ff", "#2f8cff"], size=(0.04, 0.07), count=3, motion="orbit", speed=0.03, life=(30, 60), spin=3)
    o.light = 10
    o.sound = "deepslate"


@ore("lavendulan")
def lavendulan(o):
    rng = np.random.default_rng(8)
    drops = [((column + 0.5) / 32, rng.random(), rng.uniform(0.14, 0.28)) for column in rng.permutation(np.arange(2, 30, 2))[:9]]

    def silk(s):
        u, v = s.uv[..., 0], s.uv[..., 1]
        if abs(s.n[0, 0, 1]) > 0.5:
            grain = fbm(s.p, (14, 1, 1.6), octaves=2, seed=5)
            color = ramp(grain, (0.2, "#2f6cc0"), (0.6, "#458cdc"), (0.9, "#68b0f4"))
            return mix(color, "#d4f2ff", 0.8 * twinkle(s, 5, 0.12, seed=2))
        grain = fbm(s.p, (12, 1.0, 12), octaves=2, seed=5)
        color = ramp(grain, (0.15, "#18224e"), (0.45, "#2c3e84"), (0.7, "#4059a8"), (0.95, "#5a76c4"))
        color = brighten(color, 1.15 - 0.4 * v)
        light = np.zeros_like(u)
        for x, phase, length in drops:
            away = (v - phase - s.t + 0.5) % 1 - 0.5
            light = np.maximum(light, (np.abs(u - x) < 1 / 64) * smooth(np.abs(away), length, length * 0.2))
        return mix(color, "#6cc4ff", light)
    o.cube(silk, frames=16, share="sides")
    o.particles("streak", ["#4aa8ff", "#9fdcff"], size=(0.1, 0.2), count=4, motion="fall", speed=0.012, life=(15, 30))
    o.particles("wisp", ["#1f4cc0", "#2a64d8"], size=(0.25, 0.4), count=2, motion="drift", speed=0.01, life=(40, 60), spin=1)
    o.light = 6
    o.sound = "amethyst"


@ore("tanzanite")
def tanzanite(o):
    def glass(s):
        n = fbm(s.p + loop(s.t, 0.08), 3, octaves=3, seed=4)
        middle = 1 - np.linalg.norm(s.uv - 0.5, axis=-1) * 1.6
        color = ramp(n * 0.5 + middle * 0.5, (0, "#0a1660"), (0.5, "#0c3ab4"), (0.9, "#1f7cf0"))
        crack = smooth(ridges(s.p, 3, octaves=1, seed=9), 0.93, 1) * 0.35
        star = twinkle(s, 16, 0.072, seed=6)
        return alpha(mix(color, "#5ce4ff", np.maximum(star, crack)), np.maximum(0.34 + 0.2 * n, star))
    def cloud(s):
        n = fbm(s.p + loop(s.t, 0.12), 3.5, seed=7)
        return alpha(mix("#0a48d8", "#38a8ff", n), 0.4 * smooth(n, 0.4, 0.85))
    o.flat(frame(0.003, 0.997, 0.034), "#12a4ff", glow=True)
    o.cube(glass, 0.02, 0.98, frames=12, frametime=4, glow=True, inside=True)
    for radius in (0.14, 0.22, 0.3):
        o.mesh(orb(radius=radius, segments=12, rings=8), cloud, size=32, frames=12, frametime=4, glow=True)
    o.particles("glow", ["#0f58ff", "#1478ff"], size=(0.4, 0.55), count=1, motion="still", life=(40, 60), area="center")
    o.particles("spark", ["#6fe4ff", "#22a8ff"], size=(0.015, 0.03), count=6, motion="drift", speed=0.004, life=(30, 50), area="inside")
    o.particles("glow", "#0a2cc0", size=(0.85, 1.0), count=1, motion="still", life=(40, 60), area="center")
    o.light = 10
    o.sound = "glass"


@ore("elysian")
def elysian(o):
    def neon(s):
        middle = np.abs(s.uv - 0.5).max(-1) * 2
        flow = fbm(s.p + loop(s.t, 0.12), 3, octaves=2, seed=3)
        color = ramp(middle + (flow - 0.5) * 0.35, (0.3, "#4effff"), (0.65, "#00f0ff"), (0.9, "#0cc0ff"), (1.05, "#0a7cff"))
        rng = np.random.default_rng(5)
        for _ in range(9):
            x, y, phase, r = *rng.uniform(0.1, 0.9, 2), rng.random(), rng.uniform(0.04, 0.09)
            at = np.hypot(s.uv[..., 0] - x, s.uv[..., 1] - (y - s.t) % 1)
            color = mix(color, "#d8ffff", 0.7 * smooth(at, r, r * 0.4) * np.sin(math.pi * ((y - s.t) % 1)) * (0.5 + 0.5 * phase))
        return color
    o.cube(neon, frames=16, glow=True, share="all")
    bubbles = [((1.12, 0.75, 0.7), 0.055), ((0.2, 0.3, 1.13), 0.07), ((0.75, 1.13, 0.2), 0.06), ((-0.12, 0.6, 0.35), 0.06),
               ((0.8, 0.12, 1.1), 0.04), ((0.4, -0.12, 0.6), 0.06), ((0.55, 0.8, -0.12), 0.07), ((0.15, 1.1, 0.75), 0.04)]
    o.mesh(join(*(orb(at, r, 8, 6) for at, r in bubbles)), lambda s: ramp(s.n[..., 1], (-1, "#0a5cf0"), (0, "#12a8ff"), (1, "#8cfcff")), glow=True)
    o.particles("glow", ["#0a9cff", "#00d8ff"], size=(0.95, 1.15), count=1, motion="still", life=(40, 60), area="center")
    o.particles("spark", ["#14a0ff", "#38d8ff"], size=(0.03, 0.08), count=9, motion="out", speed=0.012, life=(40, 70))
    o.particles("glow", ["#0f58c8", "#0a78e0"], size=(0.1, 0.18), count=3, motion="out", speed=0.01, life=(40, 70))
    o.light = 12
    o.sound = "froglight"


def around(s, turn, up=0.0):
    """Flat places on a sphere as seen from outside in a direction: right and up in radii, and whether it is on this side."""
    a, b = math.radians(turn), math.radians(up)
    out = np.array((math.sin(a) * math.cos(b), math.sin(b), math.cos(a) * math.cos(b)))
    right = np.array((math.cos(a), 0, -math.sin(a)))
    q = s.p - 0.5
    q = q / np.maximum(np.linalg.norm(q, axis=-1, keepdims=True), 1e-6)
    return q @ right, q @ np.cross(out, right), q @ out > 0


def sunrays(count, seed=0):
    """Thin rays all around a sphere. Each leans over and can be seen from one side only, so that you see those on the rim
    from wherever you look, but none in front of the sphere."""
    rng = np.random.default_rng(seed)
    rays = []
    for i in range(count):
        y, turn = 1 - (2 * i + 1) / count, i * math.pi * (3 - math.sqrt(5))
        flat = math.sqrt(1 - y * y)
        out = np.array((flat * math.cos(turn), y, flat * math.sin(turn)))
        side = np.cross(out, (0, 1, 0)) / flat
        for k in range(3):
            a = math.tau * (k + rng.random()) / 3
            lean = math.cos(a) * side + math.sin(a) * np.cross(out, side)
            foot, wide = 0.5 + 0.48 * out, 0.03 * np.cross(out, lean)
            ray = Mesh([foot - wide, foot + wide, foot + rng.uniform(0.12, 0.27) * (out + 0.8 * lean)], [(0, 1, 2)])
            p = ray.verts
            rays.append(ray.flipped() if np.cross(p[1] - p[0], p[2] - p[0]) @ out > 0 else ray)
    return join(*rays)


@ore("nocturnite")
def nocturnite(o):
    def night(s):
        n = fbm(s.p + loop(s.t, 0.05), 5, seed=3)
        color = ramp(n, (0.2, "#040a48"), (0.6, "#0a24a8"), (0.9, "#1a4ce8"))
        for turn in (35, 155, 275):
            x, y, front = around(s, turn, 18)
            moon = smooth(np.hypot(x - 0.1, y + 0.08), 0.56, 0.5) * smooth(np.hypot(x + 0.12, y - 0.14), 0.52, 0.58) * front
            color = mix(color, "#2cf6ff", moon)
        return color
    def corona(s):
        n = fbm(s.p + loop(s.t, 0.1), 5, octaves=2, seed=9)
        return ramp(n, (0.2, "#00c4ff"), (0.6, "#10f4ff"), (0.9, "#c4ffff"))
    def ray(s):
        r = np.linalg.norm(s.p - 0.5, axis=-1)
        return alpha(ramp(r, (0.5, "#10e0ff"), (0.6, "#0a90ff"), (0.75, "#0a48ff")), 0.85 * smooth(r, 0.76, 0.54))
    o.mesh(orb(radius=0.35, segments=16, rings=12), night, size=128, glow=True)
    # Turned inside out, so that only the far side shows: a bright ring around the night from wherever you look
    o.mesh(orb(radius=0.51, segments=16, rings=12).flipped(), corona, frames=12, frametime=4, glow=True)
    o.mesh(sunrays(110, seed=2), ray, glow=True)
    o.particles("glow", "#089cff", size=(1.1, 1.3), count=1, motion="still", life=(40, 60), area="center")
    o.particles("star4", ["#5ff0ff", "#2a9cff"], size=(0.05, 0.12), count=3, motion="out", speed=0.01, life=(30, 50))
    o.particles("smoke", ["#0a2a9c", "#0a3cc8"], size=(0.3, 0.45), count=1, motion="out", speed=0.01, life=(40, 70))
    o.light = 15
    o.sound = "amethyst"


def six_points(profile):
    """A star with an arm in each direction of space. profile: (distance from the middle, half width) from inside to the tip."""
    verts, faces = [], []
    for i, (at, width) in enumerate(profile):
        verts += [(width * a, at, width * b) for a, b in ((1, 0), (0, 1), (-1, 0), (0, -1))]
        if i:
            faces += [(4 * i - 4 + k, 4 * i - 4 + (k + 1) % 4, 4 * i + (k + 1) % 4, 4 * i + k) for k in range(4)]
    arm = Mesh(np.array(verts) + 0.5, faces)
    arm = arm if np.cross(*(arm.verts[list(faces[0])][[1, 2]] - arm.verts[faces[0][0]]))[0] > 0 else arm.flipped()
    return join(arm, arm.turn("x", 180), *(arm.turn(axis, a) for axis in "xz" for a in (90, -90)))


@ore("nuummite")
def nuummite(o):
    def sky(s):
        n = fbm(s.p + loop(s.t, 0.06), 4, seed=5)
        color = ramp(n, (0.2, "#02021c"), (0.6, "#06087a"), (0.95, "#1a22e8"))
        near, _, number = cells(s.p, 14, seed=3)
        return mix(color, "#a8c8ff", smooth(near, 0.3, 0.15) * smooth(number, 0.9, 0.93) * wave(s.t, number * 7))
    deep = "#1c22ff"
    o.mesh(orb(radius=0.38, segments=16, rings=12).flipped(), sky, frames=12, frametime=4, glow=True)
    o.flat(orb(radius=0.42, segments=16, rings=12).flipped(), deep, glow=True)
    o.mesh(six_points(((0, 0.1), (0.1, 0.055), (0.2, 0.025), (0.6, 0.002))), lambda s: ramp(np.abs(s.p - 0.5).max(-1), (0.05, "#010110"), (0.16, "#0810a0"), (0.4, "#3044ff")), glow=True)
    o.mesh(six_points(((0, 0.135), (0.13, 0.085), (0.23, 0.045), (0.64, 0.01))).flipped(), lambda s: ramp(np.abs(s.p - 0.5).max(-1), (0.1, "#5a80ff"), (0.5, deep)), glow=True)
    o.flat(ring(radius=0.67, thickness=0.035, segments=32).turn((1, 0, -1), 50), "#1c20ff", glow=True)
    o.particles("shard", ["#2a48ff", "#8cb4ff"], size=(0.02, 0.045), count=6, motion="orbit", speed=0.04, life=(30, 60), spin=8)
    o.particles("glow", "#0a0ab0", size=(0.8, 1.0), count=1, motion="still", life=(40, 60), area="center")
    o.light = 11
    o.sound = "deepslate"
