"""Tools to model the ore blocks in Blender and to write them for the mod. See README.md in this folder.

Everything is in block space: x east, y up, z south, and the block reaches from 0 to 1. Colours are sRGB from 0 to 1.
An ore is a function with @ore("its_id") that adds parts to the Ore it gets. A part is a mesh with a painted texture.
"""
import json
import math
from pathlib import Path

import bpy  # comes first, as it brings bmesh along
import bmesh
import numpy as np
from PIL import Image

from fx import LOOKS, Effects

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/client/resources/assets/rex"
MODELS = ASSETS / "models/block/ore"
TEXTURES = ASSETS / "textures/block/ore"
SHEET = ROOT / "src/main/resources/ores.json"


ORES = {}


def ore(name):
    """Registers the function that models the ore of this id."""
    def register(function):
        ORES[name] = function
        return function
    return register


# --- colours -----------------------------------------------------------------------------------------------------------


def rgb(color):
    """"#a05f35" or "a05f35" -> three numbers from 0 to 1. Arrays and tuples pass through."""
    if isinstance(color, str):
        color = color.lstrip("#")
        return np.array([int(color[i:i + 2], 16) / 255 for i in (0, 2, 4)])
    return np.asarray(color, float)


def mix(a, b, amount):
    """From a to b. a and b are colours or fields of colours, amount is a field from 0 to 1."""
    amount = np.clip(np.asarray(amount, float), 0, 1)[..., None]
    return rgb(a) * (1 - amount) + rgb(b) * amount


def ramp(value, *stops):
    """A gradient: ramp(noise, (0.0, "#000000"), (0.4, "#803010"), (1.0, "#ffd080"))."""
    value = np.asarray(value, float)
    at = [s[0] for s in stops]
    colors = np.array([rgb(s[1]) for s in stops])
    return np.stack([np.interp(value, at, colors[:, i]) for i in range(3)], -1)


def alpha(color, a):
    """Adds opacity to a field of colours. a is a number or a field."""
    color = np.asarray(color, float)
    return np.concatenate([color[..., :3], np.broadcast_to(np.asarray(a, float), color.shape[:-1])[..., None]], -1)


def brighten(color, factor):
    """Multiplies a field of colours by a number or a field."""
    return np.asarray(color, float) * np.asarray(factor, float)[..., None] if np.ndim(factor) else rgb(color) * factor


def smooth(value, low, high):
    """0 below low, 1 above high, with a soft step between. Also works downwards, with low > high."""
    x = np.clip((np.asarray(value, float) - low) / (high - low), 0, 1)
    return x * x * (3 - 2 * x)


# --- patterns in 3D. They take the point p, an array (..., 3), so that they go on around the edges of a block -----------


def _hash(ix, iy, iz, seed):
    h = (ix * 374761393 + iy * 668265263 + iz * 2147483647 + seed * 1274126177) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    h = ((h ^ (h >> 16)) * 2246822519) & 0xFFFFFFFF
    return (h ^ (h >> 15)) & 0xFFFFFFFF


def noise(p, scale=4.0, seed=0):
    """Soft blobs from 0 to 1, about scale of them along a block. scale can be three numbers, to stretch them."""
    q = np.asarray(p, float) * np.asarray(scale, float) + 100.0
    base = np.floor(q).astype(np.int64)
    f = q - base
    f = f * f * f * (f * (f * 6 - 15) + 10)
    total = 0.0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                weight = np.abs(1 - dx - f[..., 0]) * np.abs(1 - dy - f[..., 1]) * np.abs(1 - dz - f[..., 2])
                total = total + weight * _hash(base[..., 0] + dx, base[..., 1] + dy, base[..., 2] + dz, seed)
    return total / 0xFFFFFFFF


def fbm(p, scale=4.0, octaves=4, seed=0, rough=0.5):
    """Noise with finer and finer detail, spread to about 0 to 1. The usual start for stone."""
    total, weight, sum_ = 0.0, 1.0, 0.0
    for i in range(octaves):
        total = total + weight * noise(p, np.asarray(scale, float) * 2 ** i, seed + i * 17)
        sum_ += weight
        weight *= rough
    return np.clip((total / sum_ - 0.5) * 1.6 + 0.5, 0, 1)


def ridges(p, scale=4.0, octaves=3, seed=0):
    """Thin bright lines where noise crosses its middle: veins, wrinkles, lightning. 1 on the line."""
    total, weight, sum_ = 0.0, 1.0, 0.0
    for i in range(octaves):
        n = noise(p, np.asarray(scale, float) * 2 ** i, seed + i * 31)
        total = total + weight * (1 - np.abs(n * 2 - 1)) ** 3
        sum_ += weight
        weight *= 0.5
    return total / sum_


def warp(p, amount=0.15, scale=3.0, seed=0):
    """Bends the points, so that what is painted on them swirls."""
    p = np.asarray(p, float)
    return p + amount * np.stack([noise(p, scale, seed + k) * 2 - 1 for k in (101, 202, 303)], -1)


def cells(p, scale=4.0, seed=0, jitter=1.0):
    """Voronoi cells: (distance to the nearest centre, distance to the nearest border, random number 0 to 1 of the cell).

    Borders below about 0.06 make cracks; the random number gives each facet its own shade.
    """
    q = np.asarray(p, float) * np.asarray(scale, float) + 100.0
    base = np.floor(q).astype(np.int64)
    first = np.full(q.shape[:-1], 9.0)
    second = np.full(q.shape[:-1], 9.0)
    number = np.zeros(q.shape[:-1])
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            for dz in (-1, 0, 1):
                ix, iy, iz = base[..., 0] + dx, base[..., 1] + dy, base[..., 2] + dz
                h = [_hash(ix, iy, iz, seed + k) / 0xFFFFFFFF for k in (1, 2, 3)]
                center = np.stack([ix + 0.5 + (h[0] - 0.5) * jitter, iy + 0.5 + (h[1] - 0.5) * jitter, iz + 0.5 + (h[2] - 0.5) * jitter], -1)
                d = np.sqrt(((q - center) ** 2).sum(-1))
                nearer = d < first
                second = np.where(nearer, first, np.minimum(second, d))
                number = np.where(nearer, _hash(ix, iy, iz, seed + 9) / 0xFFFFFFFF, number)
                first = np.where(nearer, d, first)
    return first, second - first, number


def loop(t, radius=0.1):
    """An offset that returns to its start as t goes from 0 to 1. Add it to p to make noise move in a seamless loop."""
    return radius * np.array([math.cos(math.tau * t), math.sin(math.tau * t), math.sin(math.tau * t) * 0.7])


def wave(t, phase=0.0):
    """0 to 1 and back as t goes from 0 to 1. phase can be a field, such as the random number of cells."""
    return 0.5 + 0.5 * np.sin(math.tau * (t + np.asarray(phase, float)))


def stars(uv, points, size=0.1, arms=4):
    """Drawn star sparkles in uv space: points is a list of (u, v, size factor). 1 in the middle of a star."""
    total = np.zeros(uv.shape[:-1])
    for u, v, factor in points:
        dx, dy = uv[..., 0] - u, uv[..., 1] - v
        angle = np.arctan2(dy, dx)
        reach = size * factor * (0.18 + 0.82 * np.abs(np.cos(angle * arms / 2)) ** 6)
        total = np.maximum(total, np.clip(1 - np.hypot(dx, dy) / np.maximum(reach, 1e-6), 0, 1))
    return total


# --- meshes ------------------------------------------------------------------------------------------------------------


class Mesh:
    """Corners and faces of 3 or 4 corners, counterclockwise from outside."""

    def __init__(self, verts, faces):
        self.verts = np.asarray(verts, float).reshape(-1, 3)
        self.faces = [tuple(f) for f in faces]

    def __add__(self, other):
        n = len(self.verts)
        return Mesh(np.concatenate([self.verts, other.verts]), self.faces + [tuple(i + n for i in f) for f in other.faces])

    def move(self, x=0.0, y=0.0, z=0.0):
        return Mesh(self.verts + (x, y, z), self.faces)

    def scale(self, x, y=None, z=None, around=(0.5, 0.5, 0.5)):
        around = np.asarray(around, float)
        return Mesh((self.verts - around) * (x, x if y is None else y, x if z is None else z) + around, self.faces)

    def turn(self, axis, degrees, around=(0.5, 0.5, 0.5)):
        """Around "x", "y", "z" or any direction."""
        k = np.asarray({"x": (1, 0, 0), "y": (0, 1, 0), "z": (0, 0, 1)}[axis] if isinstance(axis, str) else axis, float)
        k = k / np.linalg.norm(k)
        a = math.radians(degrees)
        c = np.array([[0, -k[2], k[1]], [k[2], 0, -k[0]], [-k[1], k[0], 0]])
        r = np.eye(3) + math.sin(a) * c + (1 - math.cos(a)) * c @ c
        around = np.asarray(around, float)
        return Mesh((self.verts - around) @ r.T + around, self.faces)

    def flipped(self):
        return Mesh(self.verts, [tuple(reversed(f)) for f in self.faces])


def join(*meshes):
    total = Mesh(np.zeros((0, 3)), [])
    for mesh in meshes:
        total = total + mesh
    return total


def _from_bmesh(bm):
    bm.verts.index_update()
    mesh = Mesh([v.co[:] for v in bm.verts], [[v.index for v in f.verts] for f in bm.faces])
    bm.free()
    return mesh


def box(x0, y0, z0, x1, y1, z1):
    v = [(x, y, z) for x in (x0, x1) for y in (y0, y1) for z in (z0, z1)]
    return Mesh(v, [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)])


def rock(center, size, seed=0, detail=1, rough=0.35, squash=(1, 1, 1)):
    """An angular chunk of stone. detail 1 has 20 faces as a start, 2 has 80."""
    bm = bmesh.new()
    bmesh.ops.create_icosphere(bm, subdivisions=detail, radius=1.0)
    rng = np.random.default_rng(seed)
    for v in bm.verts:
        v.co *= 1 + rough * (rng.random() * 2 - 1)
    mesh = _from_bmesh(bm)
    # The axes of Blender are z up, but a rock has no up
    return Mesh(mesh.verts * size * np.asarray(squash, float) + np.asarray(center, float), mesh.faces)


def spike(base, tip, radius, sides=4, waist=0.0, twist=0.0):
    """A crystal from base to tip. waist, from 0 to 1, is where along it the crystal is widest: 0 is a cone, 0.7 a gem."""
    base, tip = np.asarray(base, float), np.asarray(tip, float)
    d = tip - base
    side = np.cross(d, (0, 1, 0) if abs(d[1]) < 0.9 * np.linalg.norm(d) else (1, 0, 0))
    side /= np.linalg.norm(side)
    other = np.cross(d / np.linalg.norm(d), side)
    angles = math.tau * (np.arange(sides) + twist) / sides

    def around(at, r):
        return [at + r * (math.cos(a) * side + math.sin(a) * other) for a in angles]

    lower = around(base, radius * (0.75 if waist else 1))
    if not waist:
        verts = lower + [tip, base]
        faces = [((i + 1) % sides, sides, i) for i in range(sides)] + [(i, sides + 1, (i + 1) % sides) for i in range(sides)]
    else:
        verts = lower + around(base + d * waist, radius) + [tip, base]
        faces = [((i + 1) % sides, sides + (i + 1) % sides, sides + i, i) for i in range(sides)]
        faces += [(sides + (i + 1) % sides, 2 * sides, sides + i) for i in range(sides)]
        faces += [(i, 2 * sides + 1, (i + 1) % sides) for i in range(sides)]
    return outward(Mesh(verts, faces))


def orb(center=(0.5, 0.5, 0.5), radius=0.35, segments=12, rings=8):
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=segments, v_segments=rings, radius=radius)
    mesh = _from_bmesh(bm)
    return outward(Mesh(mesh.verts[:, [0, 2, 1]] + np.asarray(center, float), mesh.faces))


def ring(center=(0.5, 0.5, 0.5), radius=0.5, thickness=0.03, height=None, segments=20, around="y"):
    """A flat hoop. Turn it with .turn(). thickness is across, height along its axis."""
    height = thickness if height is None else height
    verts, faces = [], []
    for i in range(segments):
        a = math.tau * i / segments
        for r, y in ((radius - thickness / 2, -height / 2), (radius + thickness / 2, -height / 2), (radius + thickness / 2, height / 2), (radius - thickness / 2, height / 2)):
            verts.append((r * math.cos(a), y, r * math.sin(a)))
        n = (i + 1) % segments
        for k in range(4):
            faces.append((i * 4 + k, i * 4 + (k + 1) % 4, n * 4 + (k + 1) % 4, n * 4 + k))
    mesh = Mesh(np.array(verts) + 0.5, [tuple(reversed(f)) for f in faces])
    if around != "y":
        mesh = mesh.turn("z" if around == "x" else "x", 90)
    return mesh.move(*(np.asarray(center, float) - 0.5))


def frame(low=0.0, high=1.0, bar=0.08):
    """The twelve edges of a cube as square bars."""
    a, b, c, d = low, low + bar, high - bar, high
    bars = []
    for p in ((a, b), (c, d)):
        for q in ((a, b), (c, d)):
            bars.append(box(a, p[0], q[0], d, p[1], q[1]))
            bars.append(box(p[0], b, q[0], p[1], c, q[1]))
            bars.append(box(p[0], q[0], b, p[1], q[1], c))
    return join(*bars)


def panel(width, height, center=(0.5, 0.5, 0.5)):
    """A single upright rectangle that can be seen from both sides. Good for flames, rays and leaves with a see-through texture."""
    w, h = width / 2, height / 2
    v = np.array([(-w, -h, 0), (w, -h, 0), (w, h, 0), (-w, h, 0)]) + np.asarray(center, float)
    return Mesh(np.concatenate([v, v]), [(0, 1, 2, 3), (7, 6, 5, 4)])


def outward(mesh):
    """Turns the faces of a rounded mesh so that they look away from its middle."""
    middle = mesh.verts.mean(0)
    faces = []
    for f in mesh.faces:
        p = mesh.verts[list(f)]
        n = np.cross(p[1] - p[0], p[2] - p[0])
        faces.append(f if n @ (p.mean(0) - middle) >= 0 else tuple(reversed(f)))
    return Mesh(mesh.verts, faces)


# --- ores --------------------------------------------------------------------------------------------------------------


class Surface:
    """What a paint function gets for each pixel: p (the point in the block), n (where the face looks), uv (0 to 1 within
    the face of a cube, u to the right and v down as seen from outside) and t (0 to 1 through the animation)."""

    def __init__(self, p, n, uv, t):
        self.p, self.n, self.uv, self.t = p, n, uv, t


# The corners of each face as the game maps them: top left, bottom left, bottom right, top right of the picture
FACES = {
    "up": ((0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)),
    "down": ((0, 0, 1), (0, 0, 0), (1, 0, 0), (1, 0, 1)),
    "north": ((1, 1, 0), (1, 0, 0), (0, 0, 0), (0, 1, 0)),
    "south": ((0, 1, 1), (0, 0, 1), (1, 0, 1), (1, 1, 1)),
    "west": ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)),
    "east": ((1, 1, 1), (1, 0, 1), (1, 0, 0), (1, 1, 0)),
}
NORMALS = {"up": (0, 1, 0), "down": (0, -1, 0), "north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0)}
CORNER_UV = ((0, 0), (0, 1), (1, 1), (1, 0))
SHARED = {"all": [("up", "down", "north", "south", "west", "east")],
          "sides": [("up", "down"), ("south", "north", "west", "east")],
          "three": [("up", "down"), ("south", "north"), ("east", "west")],
          "six": [("up",), ("down",), ("south",), ("north",), ("east",), ("west",)]}


class Ore(Effects):
    def __init__(self, name):
        self.id = name
        self.parts = []
        self.textures = {}  # name -> (frames of RGBA floats, frametime)
        self.fx = []
        self.light = 0
        self.sound = "stone"
        self.opaque = False
        self.meshes = []  # for the .blend: (mesh, quads, texture)

    # --- what modellers call ---

    def cube(self, paint, low=0.0, high=1.0, size=16, frames=1, frametime=3, glow=False, share="three", inside=False, colors=7, crisp=0.6):
        """A cube with a texture painted on its faces.

        paint(s) gets a Surface and returns colours (h, w, 3), or (h, w, 4) with opacity.
        share: which faces have the same picture: "all", "sides" (top and bottom have another), "three" or "six".
        glow: full brightness in the dark and no shading. inside: also shows the faces from inside, for glass shells.
        colors: how many the texture may have, as Minecraft's own have few. None for smooth ones. crisp: how much stronger the
        differences between pixels are made.
        """
        low, high = np.broadcast_to(low, 3).astype(float), np.broadcast_to(high, 3).astype(float)
        full = bool((low == 0).all() and (high == 1).all())
        solid = True
        for group in SHARED[share]:
            corners = np.array(FACES[group[0]], float) * (high - low) + low
            images = []
            for k in range(frames):
                s = 3 if size <= 32 else 2
                g = (np.arange(size * s) + 0.5) / (size * s)
                u, v = np.meshgrid(g, g)
                p = corners[0] + u[..., None] * (corners[3] - corners[0]) + v[..., None] * (corners[1] - corners[0])
                n = np.broadcast_to(np.array(NORMALS[group[0]], float), p.shape)
                images.append(_shrink(_rgba(paint(Surface(p, n, np.stack([u, v], -1), k / frames)), p.shape[:2]), s))
            if colors:
                images = _pixels(images, colors, crisp)
            texture = self._texture(images, frametime)
            solid &= all((image[..., 3] > 0.999).all() for image in images)
            for face in group:
                c = np.array(FACES[face], float) * (high - low) + low
                quad = np.concatenate([c, np.array(CORNER_UV, float)], 1)
                quads = [quad] + ([quad[::-1]] if inside else [])
                self._part(texture, glow, quads, [face if full else None] + ([None] if inside else []))
        self.opaque |= full and solid
        return self

    def mesh(self, mesh, paint, size=48, frames=1, frametime=3, glow=False, shade=0.55, near=None, colors=12, crisp=0.3):
        """Any mesh, unwrapped onto a texture of its own by Blender.

        paint: as for cube, but uv is the place in the texture, so paint by p and n.
        shade: how much of the light and shadow between its parts, baked by Blender, is painted in. 0 for glowing things.
        near: a Mesh that also throws shadows on it, such as unit_cube() for rocks that grow out of a cube.
        colors, crisp: as for cube.
        """
        uv = _unwrap(mesh)
        p, n, covered = _rasterize(mesh, uv, size)
        light = np.ones((size, size))
        if shade and not glow:
            sun = np.array((0.35, 0.8, 0.45)) / np.linalg.norm((0.35, 0.8, 0.45))
            facing = 0.5 + 0.5 * (n @ sun)
            light = 1 - shade + shade * _occlusion(mesh, uv, size, near) * (0.45 + 0.75 * facing)
        grid = (np.arange(size) + 0.5) / size
        uvs = np.stack(np.meshgrid(grid, grid), -1)
        images = []
        for k in range(frames):
            image = _rgba(paint(Surface(p, n, uvs, k / frames)), (size, size))
            image[..., :3] *= light[..., None]
            images.append(_bleed(np.clip(image, 0, 1), covered))
        if colors:
            images = _pixels(images, colors, crisp)
        texture = self._texture(images, frametime)
        quads = []
        for f, corners in zip(mesh.faces, uv):
            quad = np.concatenate([mesh.verts[list(f)], corners], 1)
            quads.append(quad if len(quad) == 4 else np.concatenate([quad, quad[-1:]]))
        self._part(texture, glow, quads, [None] * len(quads))
        return self

    def flat(self, mesh, color, glow=False):
        """A mesh in a single colour, or a colour with opacity as four numbers. Costs nearly no texture."""
        c = np.asarray(color, float) if not isinstance(color, str) else rgb(color)
        image = _rgba(np.broadcast_to(c, (16, 16, len(c))).copy(), (16, 16))
        texture = self._texture([image], 1)
        quads = []
        for f in mesh.faces:
            quad = np.concatenate([mesh.verts[list(f)], np.array(((.25, .25), (.25, .75), (.75, .75), (.75, .25)))[:len(f)]], 1)
            quads.append(quad if len(quad) == 4 else np.concatenate([quad, quad[-1:]]))
        self._part(texture, glow, quads, [None] * len(quads))
        return self

    def picture(self, mesh, paint, size=32, frames=1, frametime=3, glow=False):
        """The same whole picture on every face of a mesh of rectangles, such as panel(). uv is the place in the picture."""
        images = []
        for k in range(frames):
            g = (np.arange(size * 3) + 0.5) / (size * 3)
            uv = np.stack(np.meshgrid(g, g), -1)
            p = np.concatenate([uv[..., :1], 1 - uv[..., 1:], np.full(uv.shape[:2] + (1,), 0.5)], -1)
            images.append(_shrink(_rgba(paint(Surface(p, np.zeros_like(p), uv, k / frames)), p.shape[:2]), 3))
        texture = self._texture(images, frametime)
        quads = []
        for i, f in enumerate(mesh.faces):
            # panel() goes bottom left, bottom right, top right, top left, and its back the other way around
            v = mesh.verts[list(f)]
            order = ((0, 1), (1, 1), (1, 0), (0, 0)) if i % 2 == 0 else ((0, 0), (1, 0), (1, 1), (0, 1))
            quads.append(np.concatenate([v, np.array(order, float)], 1))
        self._part(texture, glow, quads, [None] * len(quads))
        return self

    def _texture(self, images, frametime):
        for name, (others, time) in self.textures.items():
            if len(others) == len(images) and time == frametime and all(a.shape == b.shape and (a == b).all() for a, b in zip(others, images)):
                return name
        name = self.id if not self.textures else f"{self.id}_{len(self.textures)}"
        self.textures[name] = (images, frametime)
        return name

    def _part(self, texture, glow, quads, cull):
        for part in self.parts:
            if part["texture"] == texture and part["glow"] == glow:
                part["quads"] += quads
                part["cull"] += cull
                return
        self.parts.append({"texture": texture, "glow": glow, "quads": list(quads), "cull": list(cull)})

    def quads(self):
        return sum(len(part["quads"]) for part in self.parts)

    def solid(self):
        """Whether nothing shows through it. Crystals on a cube get the light inside of the block, and a solid one has none, so with them it isn't."""
        return self.opaque and all(part["glow"] or side for part in self.parts for side in part["cull"])

    def write(self):
        MODELS.mkdir(parents=True, exist_ok=True)
        TEXTURES.mkdir(parents=True, exist_ok=True)
        for old in [*TEXTURES.glob(f"{self.id}.png*"), *(f for f in TEXTURES.glob(f"{self.id}_*.png*") if f.name[len(self.id) + 1:].split(".")[0].isdigit())]:
            old.unlink()
        for name, (images, frametime) in self.textures.items():
            strip = np.concatenate(images, 0)
            picture = Image.fromarray((np.clip(strip, 0, 1) * 255 + 0.5).astype(np.uint8), "RGBA")
            picture.save(TEXTURES / f"{name}.png")
            if len(images) > 1:
                (TEXTURES / f"{name}.png.mcmeta").write_text(json.dumps({"animation": {"interpolate": True, "frametime": frametime}}) + "\n")
        slots = {name: f"rex:block/ore/{name}" for name in self.textures}
        parts = []
        for part in self.parts:
            quads = [[round(float(x), 4) + 0.0 for x in np.asarray(q).ravel()] for q in part["quads"]]
            entry = {"texture": "#" + part["texture"], "glow": part["glow"], "quads": quads}
            if any(part["cull"]):
                entry["cull"] = [c or "" for c in part["cull"]]
            parts.append(entry)
        first = next(iter(self.textures))
        for layer in self.fx:
            # Fog would only make the sides of a full cube dull
            if self.solid() and layer["kind"] == "flare" and layer["look"] in (LOOKS["smoke"], LOOKS["glow"]) and layer["at"] == [0, 0, 0] and not layer["orbit"]:
                layer["behind"] = True
        model = {"fabric:type": "rex:ore", "parent": "minecraft:block/block", "textures": {"particle": "#" + first, **slots}, "parts": parts,
                 "rex": {"opaque": self.solid(), "light": self.light, "sound": self.sound, "fx": self.fx}}
        (MODELS / f"{self.id}.json").write_text(json.dumps(model, separators=(",", ":")) + "\n")


def unit_cube():
    return box(0, 0, 0, 1, 1, 1)


def build(name):
    """Models one ore. Its function may set light (0 to 15) and sound (stone, metal, glass, amethyst, wood, deepslate, froglight, netherite)."""
    o = Ore(name)
    ORES[name](o)
    if not o.parts:
        raise ValueError(f"{name} has no parts")
    return o


# --- pixels ------------------------------------------------------------------------------------------------------------


def _rgba(image, shape):
    image = np.asarray(image, float)
    if image.ndim < 3:
        image = np.broadcast_to(image, shape + image.shape[-1:]).copy()
    if image.shape[-1] == 3:
        image = np.concatenate([image, np.ones(image.shape[:-1] + (1,))], -1)
    return np.clip(image, 0, 1)


def _shrink(image, s):
    h, w = image.shape[0] // s, image.shape[1] // s
    weight = image[..., 3:]
    total = weight.reshape(h, s, w, s, 1).mean((1, 3))
    color = (image[..., :3] * weight).reshape(h, s, w, s, 3).mean((1, 3)) / np.maximum(total, 1e-6)
    plain = image[..., :3].reshape(h, s, w, s, 3).mean((1, 3))
    return np.concatenate([np.where(total > 1e-6, color, plain), np.where(total > 0.996, 1, total)], -1)


def _pixels(images, number, crisp):
    """Makes textures look like Minecraft's: hard steps between a few colours, the same ones in all frames."""
    stack = np.stack(images)
    color, opacity = stack[..., :3], stack[..., 3:]
    around = sum(np.roll(np.roll(color, x, 2), y, 1) for x in (-1, 0, 1) for y in (-1, 0, 1)) / 9
    color = np.clip(color + (color - around) * crisp, 0, 1)
    points = color.reshape(-1, 3)
    # Starts with colours from dark to bright, then moves each to the middle of the pixels that are closest to it
    order = points[np.argsort(points @ (0.3, 0.59, 0.11))]
    palette = order[np.linspace(len(order) * 0.01, len(order) * 0.99 - 1, number).astype(int)].copy()
    for _ in range(12):
        nearest = ((points[:, None] - palette[None]) ** 2).sum(-1).argmin(1)
        for i in range(number):
            if (nearest == i).any():
                palette[i] = points[nearest == i].mean(0)
    color = palette[((points[:, None] - palette[None]) ** 2).sum(-1).argmin(1)].reshape(color.shape)
    return list(np.concatenate([color, np.round(opacity * 6) / 6], -1))


def _bleed(image, covered):
    """Spreads the colours past the edges of the unwrapped faces, so that no gaps show from far away."""
    covered = covered.copy()
    for _ in range(max(image.shape[:2])):
        if covered.all():
            break
        total, count = np.zeros_like(image), np.zeros(covered.shape)
        for axis, step in ((0, 1), (0, -1), (1, 1), (1, -1)):
            near = np.roll(covered, step, axis)
            total += np.roll(image, step, axis) * near[..., None]
            count += near
        grow = ~covered & (count > 0)
        image[grow] = total[grow] / count[grow][:, None]
        covered |= grow
    return image


def _object(mesh, uv=None):
    data = bpy.data.meshes.new("ore")
    v = mesh.verts
    data.from_pydata(np.stack([v[:, 0], -v[:, 2], v[:, 1]], 1).tolist(), [], [list(f) for f in mesh.faces])
    if uv is not None:
        layer = data.uv_layers.new(name="UVMap")
        for polygon, corners in zip(data.polygons, uv):
            for index, (a, b) in zip(polygon.loop_indices, corners):
                layer.data[index].uv = (a, 1 - b)
    obj = bpy.data.objects.new("ore", data)
    bpy.context.scene.collection.objects.link(obj)
    return obj


def _remove(obj):
    data = obj.data
    bpy.data.objects.remove(obj)
    bpy.data.meshes.remove(data)


def _only(obj):
    bpy.ops.object.select_all(action="DESELECT")
    obj.select_set(True)
    bpy.context.view_layer.objects.active = obj


def _unwrap(mesh):
    """Lets Blender lay the faces out on the texture. Returns the corners of each face, v down."""
    obj = _object(mesh, [np.zeros((len(f), 2)) for f in mesh.faces])
    _only(obj)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.smart_project(angle_limit=math.radians(50), island_margin=0.02)
    bpy.ops.object.mode_set(mode="OBJECT")
    layer = obj.data.uv_layers[0]
    uv = [np.array([(layer.data[i].uv[0], 1 - layer.data[i].uv[1]) for i in polygon.loop_indices]) for polygon in obj.data.polygons]
    _remove(obj)
    return [np.clip(corners, 0, 1) for corners in uv]


def _rasterize(mesh, uv, size):
    """The point and the direction of the surface at each pixel, and which pixels have any."""
    p = np.full((size, size, 3), 0.5)
    n = np.zeros((size, size, 3)) + (0, 1, 0)
    covered = np.zeros((size, size), bool)
    for f, corners in zip(mesh.faces, uv):
        v = mesh.verts[list(f)]
        for k in range(1, len(f) - 1):
            tri, at = corners[[0, k, k + 1]] * size, v[[0, k, k + 1]]
            normal = np.cross(at[1] - at[0], at[2] - at[0])
            length = np.linalg.norm(normal)
            area = (tri[1, 0] - tri[0, 0]) * (tri[2, 1] - tri[0, 1]) - (tri[2, 0] - tri[0, 0]) * (tri[1, 1] - tri[0, 1])
            if length < 1e-12 or abs(area) < 1e-9:
                continue
            x0, y0 = np.maximum(np.floor(tri.min(0)).astype(int) - 1, 0)
            x1, y1 = np.minimum(np.ceil(tri.max(0)).astype(int) + 1, size)
            x, y = np.meshgrid(np.arange(x0, x1) + 0.5, np.arange(y0, y1) + 0.5)
            b = ((x - tri[0, 0]) * (tri[2, 1] - tri[0, 1]) - (tri[2, 0] - tri[0, 0]) * (y - tri[0, 1])) / area
            c = ((tri[1, 0] - tri[0, 0]) * (y - tri[0, 1]) - (x - tri[0, 0]) * (tri[1, 1] - tri[0, 1])) / area
            a = 1 - b - c
            slack = 0.75 * size / max(1.0, abs(area)) if abs(area) < size else 0.75 / max(1.0, math.sqrt(abs(area)))
            hit = (a >= -slack) & (b >= -slack) & (c >= -slack)
            exact = (a >= 0) & (b >= 0) & (c >= 0)
            take = exact | hit & ~covered[y0:y1, x0:x1]
            weights = np.stack([a, b, c], -1)
            p[y0:y1, x0:x1][take] = (weights @ at)[take]
            n[y0:y1, x0:x1][take] = normal / length
            covered[y0:y1, x0:x1] |= take
    return p, n, covered


def _occlusion(mesh, uv, size, near):
    """Ambient occlusion from Cycles, 0 in deep corners and 1 in the open."""
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    scene.cycles.samples = 24
    scene.render.bake.margin = 0
    if scene.world is None:
        scene.world = bpy.data.worlds.new("World")
    scene.world.light_settings.distance = 0.5
    obj = _object(mesh, uv)
    other = _object(near) if near is not None else None
    image = bpy.data.images.new("bake", size, size, float_buffer=True)
    material = bpy.data.materials.new("bake")
    material.use_nodes = True
    node = material.node_tree.nodes.new("ShaderNodeTexImage")
    node.image = image
    material.node_tree.nodes.active = node
    obj.data.materials.append(material)
    _only(obj)
    bpy.ops.object.bake(type="AO", margin=0, use_clear=True)
    pixels = np.array(image.pixels[:]).reshape(size, size, 4)[::-1, :, 0]
    _remove(obj)
    if other is not None:
        _remove(other)
    bpy.data.materials.remove(material)
    bpy.data.images.remove(image)
    return np.clip(pixels, 0, 1)
