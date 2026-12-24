"""The World Tree in the middle of the island, with the mine in its hollow foot."""
import math

import numpy as np

import terrain
from voxels import GROUND, MIN_X, MIN_Z, Mix, _hash

# Cream woods and stones, by how often a slab is made of them
CREAMS = ["smooth_sandstone"] * 5 + ["bone_block"] * 4 + ["stripped_birch_wood"] * 3 + ["cut_sandstone"] * 2 + ["stripped_pale_oak_wood"]
CROWN_TOP = 312

CHAMBER = 24.5  # how far the hollow reaches from the middle
DOME = 92  # the y of its highest point
KERB = 18.6  # outer edge of the kerb around the mine's mouth
SLOPE = 0.3  # how much the floor climbs with each block away from the mouth
GATE_HALF_WIDTH = 5.6
GATE_TOP = 87
SIDE_HALF_WIDTH = 3.6
SIDE_TOP = 74


def build(world):
    rng = np.random.default_rng(4)
    before = world.a[:, GROUND - 2 - terrain.MIN_Y:GROUND + 14 - terrain.MIN_Y, :].copy()
    trunk(world, rng)
    roots(world, rng)
    hollow(world)
    mine_light(world)
    crown(world, rng)
    hanging_roots(world)
    # Keep trees and flowers away from everything that was built near the ground
    built = (world.a[:, GROUND - 2 - terrain.MIN_Y:GROUND + 14 - terrain.MIN_Y, :] != before).any(axis=1)
    near = built.copy()
    for shift in (1, -1):
        for axis in (0, 1):
            near |= np.roll(built, shift, axis) | np.roll(built, 2 * shift, axis)
    world.reserved |= near
    world.reserved |= terrain.R < 42


def cream(rng):
    return CREAMS[int(rng.integers(len(CREAMS)))]


# --- trunk ---

def slab(world, angle, width, foot, head, y0, top, slant, block, inner=0.0):
    """A tall flat board that leans against the trunk.

    foot and head are the distances of its outer face from the middle at y0 and at the top; slant cuts the top askew.
    """
    c, s = math.cos(angle), math.sin(angle)
    high = top + abs(slant) * width / 2
    reach = math.hypot(foot, width / 2) + 1

    def test(x, y, z):
        out, side = x * c + z * s, z * c - x * s
        t = np.clip((y - y0) / (top - y0), 0, 1)
        half = width / 2 * (1 - 0.22 * t)
        return (out <= foot + (head - foot) * t) & (out >= inner) & (np.abs(side) <= half) & (y <= top + slant * side)

    # Only the part of the world on this side of the tree
    corners = [(c * o - s * p, s * o + c * p) for o in (inner, reach) for p in (-width / 2 - 1, width / 2 + 1)]
    xs, zs = zip(*corners)
    world.where((math.floor(min(xs)), y0, math.floor(min(zs)), math.ceil(max(xs)), math.ceil(high), math.ceil(max(zs))), test, block)


def trunk(world, rng):
    # The heart, then rings of slabs from the tallest inside to the shortest outside
    world.cone(0, 0, 57, 100, 26, 20, "stripped_birch_wood")
    world.cone(0, 0, 100, 232, 18, 10, "smooth_sandstone")
    rings = [  # slabs, face at the foot, face at the top, lowest and highest top, width
        (8, 22, 13.5, 206, 242, 12),
        (9, 26, 17.5, 146, 206, 12.5),
        (10, 30, 22, 108, 166, 13),
        (11, 34.5, 27, 82, 126, 13),
        (12, 39.5, 33, 71, 97, 12),
    ]
    last = None
    for number, foot, head, low, high, width in rings:
        turn = rng.uniform(0, math.tau)
        heights = rng.permutation(np.linspace(low, high, number))
        for k in range(number):
            angle = turn + (k + rng.uniform(-0.22, 0.22)) * math.tau / number
            block = cream(rng)
            while block == last:
                block = cream(rng)
            last = block
            depth = rng.uniform(-1.6, 1.6)
            slab(world, angle, width * rng.uniform(0.7, 1.12), foot + depth, head + depth * 0.8, 57, heights[k], rng.choice((-1, 1)) * rng.uniform(0.1, 1.6), block, inner=6)


# --- roots and branches ---

def beam(world, points, block, twist=0.0, only=None, flat=1.0):
    """An angular beam through points of (x, y, z, half thickness), with a square cross-section turned by twist."""
    for (ax, ay, az, ar), (bx, by, bz, br) in zip(points, points[1:]):
        d = np.array([bx - ax, by - ay, bz - az], float)
        length = float(np.linalg.norm(d))
        if length < 1e-6:
            continue
        d /= length
        side = np.array([-d[2], 0.0, d[0]])
        side = side / np.linalg.norm(side) if np.linalg.norm(side) > 1e-3 else np.array([1.0, 0, 0])
        up = np.cross(side, d)
        u = side * math.cos(twist) + up * math.sin(twist)
        v = up * math.cos(twist) - side * math.sin(twist)

        def test(x, y, z):
            px, py, pz = x - ax, y - ay, z - az
            along = px * d[0] + py * d[1] + pz * d[2]
            t = np.clip(along / length, 0, 1)
            half = np.maximum(ar + (br - ar) * t, 0.62)
            return (along >= -half * 0.6) & (along <= length + half * 0.6) \
                & (np.abs(px * u[0] + py * u[1] + pz * u[2]) <= half) & (np.abs(px * v[0] + py * v[1] + pz * v[2]) <= np.maximum(half * flat, 0.62))

        r = 1.5 * max(ar, br, 1) + 1
        box = (min(ax, bx) - r, min(ay, by) - r, min(az, bz) - r, max(ax, bx) + r, max(ay, by) + r, max(az, bz) + r)
        world.where(tuple(map(math.floor, box[:3])) + tuple(map(math.ceil, box[3:])), test, block, only)


def ground(world, x, z):
    y = world.ground(x, z) if world.inside(x, 0, z) else GROUND
    return y if y > 0 else GROUND


def roots(world, rng):
    # Broken slabs that lean out of the foot. Angles are in degrees, 90 is south; how far they reach follows the sites
    for angle, reach in ((38, 58), (12, 64), (-20, 68), (-44, 66), (-68, 74), (-95, 72), (-118, 74), (-142, 70), (-166, 62), (164, 58), (140, 57), (118, 50), (62, 50)):
        a = math.radians(angle)
        points, at, r, size = [], a, 27.0, rng.uniform(6.0, 7.6)
        y = GROUND + rng.uniform(12, 18)
        points.append((math.cos(at) * r, y, math.sin(at) * r, size))
        steps = 4
        for k in range(1, steps + 1):
            r = 27 + (reach - 27) * k / steps
            at = a + rng.uniform(-0.11, 0.11)
            x, z = math.cos(at) * r, math.sin(at) * r
            size *= 0.72
            hump = 3.5 * rng.uniform(0.2, 1.0) if k < steps else -1.5
            points.append((x, ground(world, x, z) + max(0.4, (GROUND + 13 - ground(world, x, z)) * (1 - k / steps) ** 1.8 * 0.6) + hump * 0.6, z, max(size, 1.1)))
        # One tone for each piece, so that they look broken
        for one, two in zip(points, points[1:]):
            beam(world, [one, two], cream(rng), twist=rng.uniform(-0.5, 0.5), flat=rng.uniform(0.55, 0.85))
        # Splinters beside it
        for _ in range(2):
            b = a + rng.uniform(-0.2, 0.2)
            r0 = rng.uniform(33, 40)
            x0, z0, x1, z1 = math.cos(b) * r0, math.sin(b) * r0, math.cos(b + 0.1) * (r0 + 13), math.sin(b + 0.1) * (r0 + 13)
            if math.hypot(x1, z1) < reach + 4:
                beam(world, [(x0, ground(world, x0, z0) + rng.uniform(4, 9), z0, 2.6), (x1, ground(world, x1, z1), z1, 1.5)], cream(rng), twist=rng.uniform(-0.8, 0.8), flat=0.7)

    # Arches to walk under
    arches = [
        [(30, 20, 13, 3.2), (42, 24, 26, 2.6), (54, 9, 32, 2.0), (59, -1, 34, 1.8)],
        [(-29, 19, 16, 3.2), (-40, 24, 24, 2.6), (-51, 9, 27, 2.0), (-55, -1, 28, 1.7)],
        [(26, 22, -24, 3.4), (40, 27, -34, 2.8), (56, 11, -40, 2.1), (62, -1, -42, 1.8)],
        [(-20, 21, -28, 3.4), (-31, 28, -44, 2.8), (-38, 11, -60, 2.1), (-40, -1, -66, 1.8)],
        [(8, 20, -34, 3.0), (12, 26, -50, 2.5), (10, 9, -68, 2.0), (9, -1, -74, 1.6)],
    ]
    for points in arches:
        ends = points[-1]
        base = [(x, GROUND + y, z, r) for x, y, z, r in points[:-1]] + [(ends[0], ground(world, ends[0], ends[2]) - 1, ends[2], ends[3])]
        for one, two in zip(base, base[1:]):
            beam(world, [one, two], cream(rng), twist=rng.uniform(-0.3, 0.3))

    # The root over the spawn. It comes out of the foot in the south-east and spreads like a hand on both sides
    y = GROUND
    spawn = [(25, y + 17, 23, 3.8), (35, y + 13, 40, 3.2), (33, y + 17, 57, 3.0), (24, y + 21, 70, 2.8), (8, y + 23, 74, 2.6), (-9, y + 21, 74, 2.3), (-22, y + 14, 73, 2.0), (-31, y - 1, 70, 1.7)]
    for k, (one, two) in enumerate(zip(spawn, spawn[1:])):
        beam(world, [one, two], ("smooth_sandstone", "bone_block", "stripped_birch_wood")[k % 3], twist=0.15 * (-1) ** k)
    fingers = [
        [(33, y + 17, 57, 2.0), (37, y + 11, 66, 1.6), (35, y - 1, 71, 1.2)],
        [(24, y + 21, 70, 1.8), (31, y + 15, 78, 1.4), (33, y + 6, 85, 1.0), (32, y - 1, 87, 0.8)],
        [(8, y + 23, 74, 1.5), (10, y + 24, 84, 1.1), (15, y + 18, 91, 0.8), (16, y + 14, 92, 0.6)],
        [(-9, y + 21, 74, 1.5), (-15, y + 22, 84, 1.1), (-20, y + 16, 90, 0.8), (-19, y + 12, 92, 0.6)],
        [(-22, y + 14, 73, 1.4), (-29, y + 13, 64, 1.1), (-34, y + 6, 58, 0.9), (-35, y - 1, 56, 0.8)],
    ]
    for points in fingers:
        beam(world, points, "bone_block", twist=0.3)

    # Thin pale roots that crawl further out, half above the ground
    for angle in (26, -6, -33, -56, -82, -106, -130, -154, 176, 151):
        a, r = math.radians(angle), rng.uniform(40, 48)
        points = []
        for k in range(6):
            x, z = math.cos(a) * r, math.sin(a) * r
            points.append((x, ground(world, x, z) + (rng.uniform(3, 6.5) if k % 2 else -1), z, 1.3 - 0.13 * k))
            a += rng.uniform(-0.16, 0.16)
            r += rng.uniform(6, 9.5)
            if blocked(math.cos(a) * r, math.sin(a) * r):
                break
        if len(points) > 1:
            if len(points) % 2 == 0:  # the last point goes back into the ground
                x, _, z, size = points[-1]
                points[-1] = (x, ground(world, x, z) - 1, z, size)
            beam(world, points, cream(rng), twist=0.4)


def blocked(x, z):
    """Whether a building or a path is there."""
    i, j = int(x) - MIN_X, int(z) - MIN_Z
    return any(abs(x - cx) < rx + 4 and abs(z - cz) < rz + 4 for cx, cz, rx, rz, _ in terrain.SITES.values()) \
        or any(terrain._along(points)[0][i, j] < 6 for points in terrain.PATHS.values())


# --- the mine ---

def floor_height(distance):
    """The floor in half blocks: level at the mouth, a kerb, then slowly up to the land outside."""
    slope = np.where(distance <= terrain.MINE_MOUTH, terrain.MINE_TOP, np.where(distance <= KERB, terrain.MINE_TOP + 0.5, terrain.MINE_TOP + 0.5 + (distance - KERB) * SLOPE))
    return np.floor(slope * 2 + 0.5) / 2


def chamber_radius(x, y, z):
    """The hollow has flat sides like the trunk, and closes to a dome."""
    angle = np.arctan2(z, x) + 0.012 * (y - GROUND)
    sides = 11
    part = math.tau / sides
    flat = math.cos(part / 2) / np.cos((angle % part) - part / 2)
    t = np.clip((y - 68) / (DOME - 68), 0, 1)
    return CHAMBER * flat * 1.02 * np.sqrt(np.maximum(0, 1 - t ** 2.2))


def gate_width(y, bottom, top, half):
    t = np.clip((y - bottom) / (top - bottom), 0, 1)
    return np.where(y > top, -1, half * (1 - t ** 1.8))


def openings(x, y, z, extra=0.0):
    south = (z > 10) & (z < 47) & (np.abs(x + 0.08 * (y - GROUND)) <= gate_width(y, 62, GATE_TOP + extra * 2, GATE_HALF_WIDTH + extra))
    sides = (np.abs(x) > 10) & (np.abs(x) < 47) & (np.abs(z) <= gate_width(y, 62, SIDE_TOP + extra, SIDE_HALF_WIDTH + extra))
    return south | sides


def amber(x, y, z):
    """Walls in tall panels of different ambers, with veins of light."""
    names = ["honeycomb_block", "yellow_terracotta", "stripped_oak_wood", "stripped_acacia_wood", "orange_terracotta", "honeycomb_block", "stripped_oak_wood"]
    ids = np.array([amber.world.id(n) for n in names], np.uint16)
    angle = (np.arctan2(z, x) + math.pi) / math.tau * 34
    panel = np.floor(angle).astype(int)
    shift = (_hash(panel, 1, 0) * 17).astype(int)
    chosen = ids[(_hash(panel, (y + shift) // 15, 0, 3) * len(ids)).astype(int)]
    # Light runs up the seams between some panels, and sits in a few spots
    seam = (angle % 1 < 0.2) & (_hash(panel, (y + shift) // 11, 0, 4) < 0.42)
    chosen = np.where(seam, amber.world.id("ochre_froglight"), chosen)
    return np.where(_hash(x, y, z, 6) < 0.035, amber.world.id("shroomlight"), chosen).astype(np.uint16)


def hollow(world):
    amber.world = world
    reach = 48
    box = (-reach, 56, -reach, reach, DOME + 3, reach)

    # Glowing walls around the hollow and inside the three ways in
    def lining(x, y, z):
        d = np.hypot(x, z)
        return (y >= 57) & ((d <= chamber_radius(x, np.maximum(y - 1.5, 0), z) + 2.6) | openings(x, y, z, 1.3) & (d < 33)) & ((d > 17) | (y > 70))

    world.where(box, lining, amber, only="solid")

    # Dig out the hollow, the ways in and the floor
    view, (x, y, z) = world.region(*box)
    d = np.hypot(x, z)
    level = np.minimum(floor_height(d), np.maximum(world.height[x - MIN_X, z - MIN_Z], terrain.MINE_TOP))
    open_space = (d <= chamber_radius(x, y, z)) | openings(x, y, z)
    column = open_space[:, 63 - 56:66 - 56, :].all(axis=1)[:, None, :] & np.ones_like(open_space)
    view[(open_space | column & (y < 66)) & (y > level)] = 0

    # The floor: bare earth and moss, and slabs for the half steps
    earth = Mix({"rooted_dirt": 4, "coarse_dirt": 4, "moss_block": 3, "cobblestone": 1, "mossy_cobblestone": 2}, 12)
    slabs = Mix({"cobblestone_slab": 3, "mossy_cobblestone_slab": 4, "stone_slab": 2}, 13)
    inside = column & (d > KERB) & (d < 45)
    natural = world.ids(earth, x // 2, 0 * y, z // 2)
    view[inside & (y <= level) & (y > level - 3)] = natural[inside & (y <= level) & (y > level - 3)]
    half = column & (level % 1 == 0.5)
    chosen = world.ids(slabs, x, 0 * y, z)
    spot = inside & half & (y == np.floor(level) + 1)
    view[spot] = chosen[spot]

    # The mouth of the mine: a kerb, and the round patch of rock with its colours
    disc = Mix({"stone": 60, "andesite": 8, "tuff": 7, "cobblestone": 6, "granite": 5, "polished_granite": 3, "calcite": 3, "orange_terracotta": 2, "red_terracotta": 2, "purple_terracotta": 1,
                "yellow_terracotta": 1, "light_blue_terracotta": 1, "smooth_basalt": 5}, 21)
    m = terrain.MINE_TOP
    kerb = (d > terrain.MINE_MOUTH) & (d <= KERB)
    view[(d <= KERB) & (y > m) & (y < 64)] = 0
    patch = (d <= terrain.MINE_MOUTH) & (y == m)
    view[patch] = world.ids(disc, x, y, z)[patch]
    view[kerb & (y <= m)] = world.id("stone_bricks")
    view[kerb & (y == m + 1)] = world.id("stone_brick_slab")

    golden_roots(world)

    # Growth on the floor and light above it
    for i, j in np.argwhere((terrain.R > KERB + 1) & (terrain.R < 27)):
        px, pz = i + MIN_X, j + MIN_Z
        level = float(floor_height(np.hypot(px, pz)))
        if level % 1 or abs(px) < 7 and pz > 0 or abs(pz) < 5 or not world.is_air(px, level + 1, pz):
            continue
        roll = float(_hash(px, 5, pz, 14))
        under = world.get(px, level, pz)
        if under in ("moss_block", "rooted_dirt", "coarse_dirt") and roll < 0.24:
            world.set(px, level + 1, pz, "firefly_bush" if roll < 0.05 else "fern" if roll < 0.12 else "short_grass" if roll < 0.19 else "azalea" if roll < 0.205 else "moss_carpet")


def in_bands(world, mix):
    """The same mix in pieces of a few blocks instead of single ones."""
    return lambda x, y, z: world.ids(mix, (x + y) // 5, 0 * y, (z - y) // 5)


def golden_roots(world):
    gold = in_bands(world, Mix({"honeycomb_block": 6, "stripped_oak_wood": 4, "yellow_terracotta": 2, "ochre_froglight": 2}, 31))
    bright = in_bands(world, Mix({"ochre_froglight": 4, "honeycomb_block": 5, "yellow_terracotta": 2}, 32))
    y = GROUND
    # A thick one falls across the hollow and splits like a claw at the edge of the mouth
    for points, block in (
        ([(-17, y + 23, -12, 2.4), (-9, y + 15, -4, 2.0), (4, y + 11, 3, 1.7), (15, y + 3, 9, 1.4), (19.5, y - 5, 11, 1.0)], gold),
        ([(4, y + 11, 3, 1.2), (12, y + 10, -5, 1.0), (19, y + 2, -9, 0.8), (20.5, y - 5, -10, 0.7)], gold),
        ([(15, y + 3, 9, 0.9), (14.5, y + 0, 15, 0.8), (13, y - 5, 16.5, 0.6)], bright),
        ([(20, y + 20, 8, 1.8), (10, y + 21, 13, 1.4), (-4, y + 20, 14, 1.2), (-17, y + 12, 14, 1.0), (-19, y - 5, 11, 0.8)], gold),
        ([(-20, y + 9, -9, 1.5), (-12, y + 13, -15, 1.2), (2, y + 13, -19, 1.0), (15, y + 17, -15, 0.9)], bright),
        ([(-12, y + 13, -15, 0.9), (-14, y + 5, -15, 0.8), (-13, y - 5, -14.5, 0.6)], bright),
        ([(-9, y + 15, -4, 0.8), (-7, y + 9, -9, 0.6), (-3, y + 6, -10, 0.6)], bright),
    ):
        beam(world, points, block, twist=0.35)
    # Ribs from the floor to the top of the dome
    for k in range(7):
        a = k * math.tau / 7 + 0.27
        points = [(math.cos(a + t * 0.25) * r, h, math.sin(a + t * 0.25) * r, size) for t, r, h, size in ((0, 23.6, y - 6, 1.7), (0.4, 23.5, y + 7, 1.4), (0.8, 19, y + 18, 1.2), (1, 10, y + 26, 1.0), (1.1, 2, y + 28, 0.9))]
        if any(openings(np.array(px), np.array(py), np.array(pz), 1.5) for px, py, pz, _ in points[:2]):
            points = points[2:]
        beam(world, points, "ochre_froglight" if k % 3 == 1 else gold, twist=0.5)


def mine_light(world):
    """Light without a visible source over the mine, which is too wide for the glow of the walls."""
    for x, z in ((0, 0), *((round(9 * math.cos(k * math.tau / 6)), round(9 * math.sin(k * math.tau / 6))) for k in range(6))):
        if world.is_air(x, GROUND - 3, z):
            world.set(x, GROUND - 3, z, "light[level=13]")


# --- crown ---

def cloud(world, cx, cy, cz, rx, ry, seed):
    """A big clump of blossoms: soft leafy heaps inside a faceted, broken shell of coloured glass."""
    rng = np.random.default_rng(seed)
    faces = []
    sides = int(rng.integers(6, 8))
    turn = rng.uniform(0, math.tau)
    for k in range(sides):
        a = turn + (k + rng.uniform(-0.15, 0.15)) * math.tau / sides
        for lean in (0.75, -0.75):
            n = np.array([math.cos(a), lean, math.sin(a)])
            faces.append((*(n / np.linalg.norm(n)), rng.uniform(0.74, 0.9)))
        faces.append((math.cos(a), 0.0, math.sin(a), rng.uniform(0.86, 1.0)))
    faces += [(0, 1, 0, 0.72), (0, -1, 0, 0.72)]
    glass = ["pink_stained_glass"] * 4 + ["magenta_stained_glass"] + ["white_stained_glass"] * 2
    kinds = [world.id("cherry_leaves[persistent=true]") if rng.random() < 0.3 else world.id(glass[int(rng.integers(len(glass)))]) for _ in faces]
    leaves, lamp = world.id("cherry_leaves[persistent=true]"), world.id("pearlescent_froglight")
    view, (x, y, z) = world.region(cx - rx - 1, cy - ry - 1, cz - rx - 1, cx + rx + 1, min(cy + ry + 1, CROWN_TOP), cz + rx + 1)
    u, v, w = (x - cx) / rx, (y - cy) / ry, (z - cz) / rx
    slack = np.stack([limit - (a * u + b * v + c * w) for a, b, c, limit in faces])
    nearest = slack.argmin(axis=0)
    depth = slack.min(axis=0)
    # Thickness of about one block, whichever way the face looks
    thick = np.array([math.sqrt((a / rx) ** 2 + (b / ry) ** 2 + (c / rx) ** 2) for a, b, c, _ in faces])[nearest]
    shell = (depth >= 0) & (depth < thick * 1.05) & (view == 0)
    chosen = np.array(kinds, np.uint16)[nearest]
    patches = _hash(x // 3, y // 2, z // 3, seed)
    chosen = np.where((patches < 0.13) & (depth < thick * 1.05), leaves, chosen)
    chosen = np.where((_hash(x, y, z, seed) < 0.006), lamp, chosen)
    # Holes let the sky through
    shell &= (_hash(x // 5, y // 3, z // 5, seed + 1) > 0.42) | (chosen == lamp)
    view[shell] = chosen[shell]
    # Heaps of blossoms, flat below and round above, hollow so that they stay light
    heaps = [(0.0, 0.0, 0.0, 0.62)]
    for k in range(7):
        a = turn + (k + rng.uniform(-0.3, 0.3)) * math.tau / 7
        reach = rng.uniform(0.42, 0.66)
        heaps.append((math.cos(a) * reach, rng.uniform(-0.25, 0.2), math.sin(a) * reach, rng.uniform(0.3, 0.44)))
    inside = np.zeros(view.shape, bool)
    for a, b, c, size in heaps:
        down = np.where(v < b, 2.2, 1.0)
        inside |= (u - a) ** 2 + ((v - b) * down * 0.8) ** 2 + (w - c) ** 2 < (size * (0.93 + 0.14 * _hash(x // 2, y // 2, z // 2, seed + 2))) ** 2
    deep = inside.copy()
    for axis in range(3):
        for shift in (2, -2):
            deep &= np.roll(inside, shift, axis)
    blossoms = inside & ~deep & (view == 0)
    view[blossoms] = leaves
    view[blossoms & (_hash(x, y, z, seed + 3) < 0.005)] = lamp


def crown(world, rng):
    placed = []

    def try_cloud(x, y, z, rx, ry):
        if y + ry > CROWN_TOP or any(math.hypot(x - a, z - b) < (rx + r) * 0.56 and abs(y - h) < (ry + q) * 0.62 for a, h, b, r, q in placed):
            return
        placed.append((x, y, z, rx, ry))
        cloud(world, x, y, z, rx, ry, 100 + len(placed))

    # The trunk forks high up; long boughs bend outwards
    boughs = 10
    for k in range(boughs):
        a = k * math.tau / boughs + rng.uniform(-0.16, 0.16)
        low = k % 2
        start = rng.uniform(196, 210) if low else rng.uniform(222, 234)
        reach = rng.uniform(80, 92) if low else rng.uniform(56, 76)
        rise = rng.uniform(26, 40) if low else rng.uniform(40, 58)
        points = [(math.cos(a) * 9, start, math.sin(a) * 9, 4.2)]
        for t, high in ((0.3, 0.45), (0.55, 0.62), (0.8, 1.0), (1.0, 0.93)):
            a += rng.uniform(-0.17, 0.17)
            r = 9 + (reach - 9) * t
            points.append((math.cos(a) * r, start + rise * high + rng.uniform(-3, 3), math.sin(a) * r, 4.2 - 3.1 * t))
        for one, two in zip(points, points[1:]):
            beam(world, [one, two], cream(rng), twist=rng.uniform(-0.6, 0.6))
        x, y, z, _ = points[-1]
        try_cloud(x, y + 4, z, rng.uniform(23, 29), rng.uniform(12, 15))
        # Twigs that fork off each bend, with a cloud on some
        for n, (x, y, z, size) in enumerate(points[1:], 1):
            for side in (-1, 1):
                b = a + side * rng.uniform(0.6, 1.2)
                far = rng.uniform(12, 20)
                mid = (x + math.cos(b) * far * 0.55, y + rng.uniform(4, 9), z + math.sin(b) * far * 0.55, max(size * 0.45, 0.8))
                end = (x + math.cos(b + side * 0.4) * far, y + rng.uniform(4, 13), z + math.sin(b + side * 0.4) * far, 0.7)
                beam(world, [(x, y, z, max(size * 0.6, 0.9)), mid, end], "bone_block", twist=0.4)
                if n > 1 or (side + k) % 2 == 0:
                    try_cloud(end[0], end[1] + 3, end[2], rng.uniform(17, 24), rng.uniform(10, 14))
                # Branch ends hang down like roots
                if rng.random() < 0.6:
                    hang(world, mid, rng)
        hang(world, points[-1], rng)
        hang(world, points[-2], rng)

    # The leader, straight up
    beam(world, [(0, 228, 0, 7.5), (4, 252, -3, 5), (-2, 272, 2, 3.2), (3, 290, 5, 1.8)], "smooth_sandstone", twist=0.4)
    for x, y, z, rx, ry in ((3, 296, 5, 27, 14), (26, 280, -18, 22, 12), (-26, 281, 16, 22, 12), (20, 278, 24, 21, 11), (-18, 279, -26, 21, 11)):
        try_cloud(x, y, z, rx, ry)

    skylights(world)


def skylights(world):
    """Lets daylight through the crown. Leaves stop it but glass doesn't, so a few columns get glass for leaves.

    No column is more than two blocks from one of them, so what is below stays nearly as bright as under open sky.
    """
    reach = 130
    view, (x, _, z) = world.region(-reach, 190, -reach, reach, CROWN_TOP, reach)
    dark = (view == world.id("cherry_leaves[persistent=true]")) | (view == world.id("pearlescent_froglight"))
    view[dark & ((x * 5 + z) % 13 == 0)] = world.id("pink_stained_glass")


def hang(world, start, rng):
    """A thin pale branch end that falls in sharp bends."""
    x, y, z = start[:3]
    points = [(x, y, z, 0.9)]
    a = math.atan2(z, x) + rng.uniform(-0.5, 0.5)
    for k in range(int(rng.integers(3, 6))):
        step, fall = (rng.uniform(4, 7), rng.uniform(2, 5)) if k % 2 else (rng.uniform(1, 2.5), rng.uniform(7, 12))
        x, y, z = x + math.cos(a) * step, y - fall, z + math.sin(a) * step
        points.append((x, y, z, 0.62))
        a += rng.uniform(-0.9, 0.9)
    beam(world, points, "bone_block", twist=0.2, only="air")


def hanging_roots(world):
    """The tips of the deepest roots come out of the rock under the rim."""
    rng = np.random.default_rng(12)
    for k in range(17):
        a = k * math.tau / 17 + rng.uniform(-0.12, 0.12)
        if -0.1 < a % math.tau < 0.45:  # the waterfall
            continue
        y = rng.uniform(-70, 34)
        r = float(terrain.island_radius(y)) * 0.86
        points = [(math.cos(a) * r, y, math.sin(a) * r, 2.6)]
        for n in range(int(rng.integers(3, 6))):
            out, fall = (rng.uniform(9, 17), rng.uniform(0, 5)) if n % 2 == 0 else (rng.uniform(-2, 5), rng.uniform(10, 18))
            r, y = min(r + out, 203), y - fall
            a += rng.uniform(-0.07, 0.07)
            points.append((math.cos(a) * r, y, math.sin(a) * r, 2.0 - 0.33 * n))
        beam(world, points, cream(rng), twist=0.4, only="air")
