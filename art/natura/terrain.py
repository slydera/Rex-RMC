"""The floating island: its shape, its rock layers, paths, river and, at the very end, its trees and flowers."""
import math

import numpy as np
from scipy.ndimage import distance_transform_edt, gaussian_filter

from voxels import GROUND, MIN_X, MIN_Y, MIN_Z, SIZE, Mix, _hash

X, Z = np.meshgrid(np.arange(MIN_X, MIN_X + SIZE), np.arange(MIN_Z, MIN_Z + SIZE), indexing="ij")
R = np.hypot(X, Z)

# Level ground for buildings: centre x, centre z, half size x, half size z, height of the top terrain block
SITES = {
    "plaza": (0, 94, 26, 24, 64),
    "town": (-112, 24, 46, 38, 66),
    "cathedral": (-122, -66, 36, 32, 80),
    "statue": (-66, -112, 24, 22, 86),
    "hand": (-52, -160, 18, 14, 82),
    "forge": (-8, -126, 20, 16, 74),
    "gear_shop": (104, -66, 34, 24, 102),
    "village": (84, 84, 42, 34, 65),
    "farm": (148, 78, 22, 26, 65),
    "portal": (-104, 124, 34, 26, 66),
}

# Walkways: points of (x, height, z). The land is smoothed so that they can be walked without jumping.
PATHS = {
    "mine": [(0, 64, 72), (0, 64, 50), (0, 63, 36)],
    "town": [(-20, 64, 92), (-44, 65, 74), (-64, 66, 46), (-70, 66, 28)],
    "portal": [(-22, 64, 102), (-50, 65, 116), (-72, 66, 124)],
    "village": [(24, 64, 92), (40, 65, 88), (50, 65, 86)],
    "farm": [(120, 65, 84), (130, 65, 82)],
    "gear_shop": [(84, 65, 52), (92, 68, 34), (112, 76, 22), (118, 82, 6), (100, 88, -6), (88, 95, -20), (96, 102, -40), (100, 102, -46)],
    "cathedral": [(-112, 66, -14), (-108, 72, -26), (-114, 80, -38)],
    "statue": [(-88, 80, -70), (-76, 86, -88), (-70, 86, -94)],
    "forge": [(-46, 86, -114), (-34, 80, -120), (-24, 74, -124)],
    "hand": [(-60, 86, -132), (-56, 82, -148)],
}

WATER_LEVEL = 62
RIVER = [(146, -50, 9), (150, -30, 10), (146, -8, 7), (152, 16, 6), (168, 32, 6), (190, 40, 7), (207, 44, 8)]  # x, z, half width

# The nine layers from the wiki, with a Minecraft block for each. The first one starts under the soil.
LAYERS = ["stone", "smooth_basalt", "granite", "diorite", "obsidian", "calcite", "netherrack", "red_concrete", "shroomlight"]
LAYER_TOP = 58
LAYER_HEIGHT = 128
# How the island narrows with depth: 1 is a cone, less is rounder
TAPER = 0.6
BOTTOM = LAYER_TOP - LAYER_HEIGHT * len(LAYERS)  # -1094
# The shape of the underside was made for this depth. Below y = 0 it is stretched to reach BOTTOM, more and more towards the
# tip, so that the rim and everything above it don't change with the depth of the layers
SHAPE_BOTTOM = -526
STRETCH = 1.5

# The mine: a funnel under the World Tree that opens into the layers, which go on forever to all sides. Inside the island
# their rock is here; the mod makes the rest when somebody digs there (EndlessRock.java).
MINE_TOP = 57
MINE_MOUTH = 17
ENDLESS_TOP = 44
# So near the middle, layers are level. Further out they are wavy, as real rock is.
LEVEL_RADIUS = 56
# Looks like any falling water, but the game never makes this level by itself, so the mod can tell it from the players' water
WATERFALL = "water[level=9]"

CLIFF = Mix({"deepslate": 4, "tuff": 3, "cobbled_deepslate": 2, "andesite": 1}, 5)


def noise(seed, scale, octaves=3):
    """Smooth noise from about -1 to 1."""
    rng = np.random.default_rng(seed)
    total = np.zeros((SIZE, SIZE))
    for octave in range(octaves):
        layer = gaussian_filter(rng.standard_normal((SIZE, SIZE)), scale / 2 ** octave, mode="wrap")
        total += layer / np.abs(layer).max() / 2 ** octave
    return total / np.abs(total).max()


def smoothstep(low, high, value):
    t = np.clip((value - low) / (high - low), 0, 1)
    return t * t * (3 - 2 * t)


def rim():
    """How far the island reaches in the direction of each column."""
    angle = np.arctan2(Z, X)
    wobble = sum(math.sin(k * 7.3) * 0.0 + a * np.cos(k * angle + p) for k, a, p in ((2, 4, 0.4), (3, 5, 2.1), (5, 4, 1.0), (9, 2.5, 4.0), (17, 1.6, 0.3), (31, 1.0, 2.2)))
    return 188 + wobble


def stretched(y):
    """Where a height of the island's shape is in the world."""
    down = np.maximum(-np.asarray(y, float), 0)
    return np.maximum(y, 0) - down - (SHAPE_BOTTOM - (BOTTOM - 8)) * (down / -SHAPE_BOTTOM) ** STRETCH


def island_radius(y):
    """The usual radius of the island at a height below ground: an upside-down mountain."""
    shape = np.arange(SHAPE_BOTTOM, GROUND + 1)
    t = np.clip((np.interp(y, stretched(shape), shape) - SHAPE_BOTTOM) / (GROUND - SHAPE_BOTTOM), 0, 1)
    return 188 * t ** TAPER


def mine_radius(y):
    """How far from the middle players may dig at each height; 0 where there is no mine."""
    y = np.asarray(y, float)
    funnel = np.where(y > 50, MINE_MOUTH, MINE_MOUTH + (50 - y) * 3)
    return np.where((y > MINE_TOP) | (y < BOTTOM), 0, np.where(y <= ENDLESS_TOP, 1e9, funnel))


def _segments(points):
    return zip(points, points[1:])


def _along(points, column=1):
    """For each column of the world: its distance to a line of (x, value, z) points, and the value there."""
    best = np.full(X.shape, 1e9)
    value = np.zeros(X.shape)
    for a, b in _segments(points):
        dx, dz = b[0] - a[0], b[2] - a[2]
        t = np.clip(((X - a[0]) * dx + (Z - a[2]) * dz) / max(1e-6, dx * dx + dz * dz), 0, 1)
        d = np.hypot(X - a[0] - t * dx, Z - a[2] - t * dz)
        closer = d < best
        best = np.where(closer, d, best)
        value = np.where(closer, a[column] + (b[column] - a[column]) * t, value)
    return best, value


def site_distance(name):
    """0 inside the site, then the distance to its rounded edge."""
    cx, cz, rx, rz, _ = SITES[name]
    corner = min(rx, rz) * 0.55
    dx, dz = np.maximum(np.abs(X - cx) - (rx - corner), 0), np.maximum(np.abs(Z - cz) - (rz - corner), 0)
    return np.maximum(np.hypot(dx, dz) - corner, 0)


def heights():
    """The land as decimals, without the river."""
    land = GROUND + 1.5 + 3.2 * noise(1, 26) + 1.0 * noise(2, 9)
    # Highlands in the north, highest in the north-east, with steps like in REx
    warp = 16 * noise(3, 22) + 5 * noise(4, 8)
    north = smoothstep(-44, -150, Z + warp + np.maximum(0, -X - 40) * 0.12)
    east = smoothstep(24, 70, X + warp) * smoothstep(6, -44, Z + 0.7 * warp) * smoothstep(196, 168, X + warp * 0.5)
    high = 30 * north * smoothstep(30, 60, R) + 36 * east
    step = 7.0
    shelf = np.floor(high / step) * step + step * smoothstep(0.72, 1.0, high / step % 1.0)
    land = land + shelf + 1.2 * noise(5, 6) * (high > 3)
    # Rolling hills in the south-west and south-east corners
    land += 9 * smoothstep(120, 165, R) * smoothstep(-0.1, 0.8, noise(6, 24))
    # The World Tree stands on level ground
    land = GROUND + (land - GROUND) * smoothstep(34, 78, R)

    for name, (_, _, _, _, y) in SITES.items():
        blend = smoothstep(13, 0, site_distance(name))
        land = land * (1 - blend) + (y + 0.25) * blend

    for points in PATHS.values():
        distance, y = _along(points)
        blend = smoothstep(9, 2.6, distance)
        land = land * (1 - blend) + y * blend

    return land


def river_mask():
    distance = np.full(X.shape, 1e9)
    for (ax, az, aw), (bx, bz, bw) in _segments(RIVER):
        t = np.clip(((X - ax) * (bx - ax) + (Z - az) * (bz - az)) / ((bx - ax) ** 2 + (bz - az) ** 2), 0, 1)
        distance = np.minimum(distance, np.hypot(X - ax - t * (bx - ax), Z - az - t * (bz - az)) - (aw + (bw - aw) * t))
    return distance  # less than 0 in the water


def build(world):
    """Fills in land and rock. Buildings come after this and scenery() last."""
    edge = rim()
    land = heights()
    rng_edge = 6 * noise(7, 7)
    on_island = R < edge + rng_edge * 0.6
    river = river_mask()
    # Where the river leaves the island, the rim stays closed under the water
    bank = smoothstep(14, 1, river)
    land = np.where(river < 14, land * (1 - bank) + np.minimum(land, WATER_LEVEL + 1.2) * bank, land)
    bed = WATER_LEVEL - np.clip(1.2 - river * 0.55, 1, 4)
    land = np.where(river < 0, bed, land)

    # The outermost blocks slope down a little, so that the island does not end like a cake
    drop = smoothstep(9, 0, edge + rng_edge * 0.6 - R) * (4 + 3 * noise(8, 5))
    land = np.where(river < 6, land, land - np.maximum(drop, 0))
    top = np.floor(land + 0.5).astype(np.int32)
    world.height[:] = np.where(on_island, top, MIN_Y)

    # The underside: narrower with depth, with hanging rock
    ys = np.arange(MIN_Y, MIN_Y + world.a.shape[1])
    lumps = 0.055 * noise(9, 16) + 0.05 * noise(10, 6) + 0.02 * noise(11, 2.5, 1)
    share = np.clip(R / edge + lumps * 1.6, 0, 1.2)
    depth = stretched(SHAPE_BOTTOM + (GROUND - SHAPE_BOTTOM) * np.clip(share, 0, 1) ** (1 / TAPER))
    under = np.minimum(np.floor(depth + 14 * np.maximum(0, noise(12, 4, 2) - 0.25) * -2.2), top - 5)

    wave = 5 * noise(13, 20) + 1.5 * noise(14, 5)
    soil = 3 + (noise(15, 6) > 0.1)
    steep = _steepness(top.astype(float))
    layer_ids = np.array([world.id(b) for b in LAYERS], np.uint16)
    grass, dirt, sand, sandstone = (world.id(b) for b in ("grass_block", "dirt", "sand", "sandstone"))
    desert = smoothstep(20, 6, site_distance("portal")) + 0.35 * noise(16, 9) > 0.55
    beach = (river < 5 + 2.5 * noise(17, 8)) & (top <= WATER_LEVEL + 3)
    rocky = (steep > 2.4) & ~desert & ~beach
    inside_mine = mine_radius(ys)

    for i, y in enumerate(ys):
        solid = on_island & (y <= top) & (y >= under)
        if not solid.any():
            continue
        wavy = wave * smoothstep(LEVEL_RADIUS, LEVEL_RADIUS + 34, R)
        number = np.floor((LAYER_TOP + wavy - y) / LAYER_HEIGHT).astype(int)
        block = layer_ids[np.clip(number, 0, len(LAYERS) - 1)]
        crust = (number < 0) | (y > ENDLESS_TOP) & (R > inside_mine[i])
        block = np.where(crust, world.ids(CLIFF, X // 3 + (wave * 1.3).astype(int), y // 2 + 0 * X, Z // 3), block)
        below = top - y
        block = np.where((below <= soil) & ~rocky & (y > 40), dirt, block)
        block = np.where((below == 0) & ~rocky & (y > 40), grass, block)
        block = np.where(desert & (below <= 5), np.where(below <= 2, sand, sandstone), block)
        block = np.where(beach & (below <= 3), np.where(below <= 1, sand, sandstone), block)
        world.a[:, i, :][solid] = block[solid]

    water = (river < 0) & on_island
    for y in range(WATER_LEVEL - 5, WATER_LEVEL + 1):
        view = world.a[:, y - MIN_Y, :]
        view[water & (y > top)] = world.id("water")
    # The river falls off the rim, all the way down, so that the water never has to look for a way
    outside = (river < -1.5) & ~on_island
    lip = outside & (distance_transform_edt(~(water)) <= 1)
    for x, z in zip(*np.nonzero(lip)):
        world.a[x, WATER_LEVEL - MIN_Y, z] = world.id("water[level=1]")
        world.a[x, :WATER_LEVEL - MIN_Y, z] = world.id(WATERFALL)
    world.river = river
    world.reserved |= river < 2

    mine_wall(world)
    paths(world, land)
    islets(world)


def _steepness(top):
    pad = np.pad(top, 1, mode="edge")
    return np.max([np.abs(top - pad[1 + dx:SIZE + 1 + dx, 1 + dz:SIZE + 1 + dz]) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))], axis=0)


def mine_wall(world):
    """Bedrock where the mine ends: around the funnel, above the endless layers and below them."""
    # Above, not where the island ends, so that it can't be seen from outside
    rock = world.a != 0
    for low, high in ((ENDLESS_TOP + 1, ENDLESS_TOP + 2), (BOTTOM - 2, BOTTOM - 1)):
        for y in range(low, high + 1):
            i = y - MIN_Y
            inner = rock[:, i, :]
            if y > 0:
                inner = distance_transform_edt(inner & rock[:, i - 1, :] & rock[:, i + 1, :]) > 2
            world.a[:, i, :][inner & ((R > mine_radius(y)) | (y < BOTTOM))] = world.id("bedrock")
    reach = MINE_MOUTH + 3 * (50 - ENDLESS_TOP) + 3
    view, (x, y, z) = world.region(-reach, ENDLESS_TOP + 1, -reach, reach, MINE_TOP - 4, reach)
    distance = np.hypot(x, z)
    shell = (distance > mine_radius(y)) & ((distance <= mine_radius(y) + 1.5) | (distance <= np.where(y - 1 > ENDLESS_TOP, mine_radius(y - 1), 0)))
    view[shell & (view != 0)] = world.id("bedrock")


def paths(world, land):
    stones = Mix({"dirt_path": 5, "gravel": 0.001, "cobblestone": 2, "stone_bricks": 2, "mossy_cobblestone": 1, "andesite": 1}, 8)
    fray = 0.9 * noise(18, 3, 2)
    for points in PATHS.values():
        distance, y = _along(points)
        for i, j in zip(*np.nonzero(distance + fray < 2.7)):
            x, z = i + MIN_X, j + MIN_Z
            top = world.ground(x, z)
            if top <= MIN_Y or world.river[i, j] < 0:
                continue
            block = world.palette[world.ids(stones, x, top, z)]
            world.set(x, top, z, block)
            # Half steps where the path climbs
            if land[i, j] + 0.5 - top >= 0.5 and _climbs(world, x, z, top):
                world.set(x, top + 1, z, "cobblestone_slab")
                world.set(x, top, z, "cobblestone")
        world.reserved |= distance < 5


def _climbs(world, x, z, top):
    return any(world.ground(x + dx, z + dz) == top + 1 for dx in range(-3, 4) for dz in range(-3, 4) if world.inside(x + dx, top, z + dz))


def islets(world):
    """Small islands that float around the big one."""
    for n, (cx, cy, cz, radius) in enumerate(((-186, 96, 84, 11), (178, 112, 128, 13), (70, 118, 190, 9), (-176, 132, -130, 14), (186, 150, -128, 12), (-60, 104, 196, 8))):
        view, (x, y, z) = world.region(cx - radius - 2, cy - radius * 2 - 6, cz - radius - 2, cx + radius + 2, cy + 3, cz + radius + 2)
        distance = np.hypot(x - cx, z - cz) + 2.4 * (_hash(x // 3, y // 5, z // 3, n) - 0.5)
        bottom = np.clip((y - (cy - radius * 1.9)) / (radius * 1.9), 0, 1) ** 0.7 * radius
        mask = (distance <= bottom) & (y <= cy)
        block = world.ids(CLIFF, x // 2, y // 2, z // 2)
        view[mask] = block[mask]
        view[mask & (y > cy - 3)] = world.id("dirt")
        view[mask & (y == cy)] = world.id("grass_block")
        tree(world, cx, cy + 1, cz, n + 50, 9 + n % 4)
        for k in range(14):
            px, pz = cx + int((_hash(k, 1, n) - 0.5) * 1.5 * radius), cz + int((_hash(k, 2, n) - 0.5) * 1.5 * radius)
            if world.get(px, cy, pz) == "grass_block" and world.is_air(px, cy + 1, pz):
                world.set(px, cy + 1, pz, ("fern", "short_grass", "allium", "azure_bluet")[k % 4])


LEAVES = Mix({"dark_oak_leaves[persistent=true]": 7, "oak_leaves[persistent=true]": 2, "spruce_leaves[persistent=true]": 2}, 3)


def tree(world, x, y, z, seed, height=9):
    """A dark tree with flat, layered crowns, as they stand all over Natura."""
    rng = np.random.default_rng(seed)
    lean = rng.uniform(-2.5, 2.5, 2)
    tip = (x + lean[0], y + height, z + lean[1])
    world.tube([(x, y - 1, z, 1.1 if height > 10 else 0.7), (x + lean[0] * 0.3, y + height * 0.55, z + lean[1] * 0.3, 0.6), (*tip, 0.5)], "dark_oak_wood")
    for k in range(int(rng.integers(3, 6))):
        angle = rng.uniform(0, math.tau)
        reach = rng.uniform(1.5, height * 0.34) if k else 0
        cx, cz = tip[0] + math.cos(angle) * reach, tip[2] + math.sin(angle) * reach
        cy = tip[1] - rng.integers(0, max(2, height // 3)) + (1 if k == 0 else 0)
        if k:
            world.tube([(x + lean[0] * 0.4, y + height * 0.5, z + lean[1] * 0.4, 0.5), (cx, cy, cz, 0.5)], "dark_oak_wood")
        size, turn = rng.uniform(2.4, 3.2) + height * 0.11, rng.uniform(0, math.pi)
        cos, sin = math.cos(turn), math.sin(turn)

        def slab(px, py, pz, size=size, cx=cx, cz=cz, cos=cos, sin=sin, cy=cy):
            u, v = (px - cx) * cos + (pz - cz) * sin, (pz - cz) * cos - (px - cx) * sin
            reach = size - 0.9 * np.abs(py - cy - 0.4)
            return (np.maximum(np.abs(u), np.abs(v) * 1.2) + 0.35 * np.minimum(np.abs(u), np.abs(v))) <= reach

        r = int(size + 2)
        world.where((cx - r, cy, cz - r, cx + r, cy + 1, cz + r), slab, LEAVES, only="air")


def boulder(world, cx, cz, rx, ry, rz, seed):
    """A big rock with flat faces."""
    rng = np.random.default_rng(seed)
    faces = [(math.cos(a) * math.cos(b), math.sin(b), math.sin(a) * math.cos(b), rng.uniform(0.72, 1.0)) for a, b in zip(rng.uniform(0, math.tau, 13), rng.uniform(-0.2, 1.1, 13))]
    faces.append((0, 1, 0, 0.72))
    ground = world.ground(cx, cz)
    if ground <= MIN_Y:
        return

    def test(x, y, z):
        u, v, w = (x - cx) / rx, (y - ground) / ry, (z - cz) / rz
        inside = u * u + w * w < 1.6
        for a, b, c, limit in faces:
            inside = inside & (a * u + b * v + c * w <= limit)
        return inside

    world.where((cx - rx * 1.3, ground - 4, cz - rz * 1.3, cx + rx * 1.3, ground + ry * 1.2, cz + rz * 1.3), test, Mix({"stone": 4, "andesite": 5, "tuff": 1}, seed))
    world.reserve(cx - rx, cz - rz, cx + rx, cz + rz)


BOULDERS = [(-40, 132, 15, 11, 12, 1), (44, 134, 17, 12, 14, 2), (-34, 60, 7, 6, 6, 3), (38, 58, 8, 6, 7, 4), (-60, 100, 8, 6, 9, 5), (112, 132, 14, 12, 11, 6), (6, 152, 9, 6, 8, 7),
            (-156, 76, 11, 10, 12, 8), (172, 4, 9, 9, 11, 9), (60, 22, 8, 7, 8, 10), (-58, -30, 9, 8, 10, 11), (20, -92, 10, 9, 8, 12), (-168, -10, 8, 9, 9, 13), (78, 150, 10, 8, 9, 14)]


def scenery(world, lots=()):
    """Rocks, trees, grass and flowers wherever nothing else stands. No tree comes near the lots (x0, z0, x1, z1)."""
    for x, z, rx, ry, rz, seed in BOULDERS:
        if not world.reserved[x - MIN_X, z - MIN_Z]:
            boulder(world, x, z, rx, ry, rz, seed)
    grass = world.id("grass_block")
    tops = np.zeros((SIZE, SIZE), bool)
    ii, jj = np.nonzero(world.height > MIN_Y)
    hh = world.height[ii, jj] - MIN_Y
    tops[ii, jj] = (world.a[ii, hh, jj] == grass) & (world.a[ii, hh + 1, jj] == 0)
    free = tops & ~world.reserved
    room = distance_transform_edt(free)
    # Woods: thicker in some places than in others
    rng = np.random.default_rng(77)
    density = noise(20, 18)
    standing = np.zeros((0, 2))
    for i, j in rng.permutation(np.argwhere(room > 4)):
        x, z = i + MIN_X, j + MIN_Z
        gap = 7.5 if density[i, j] > 0.15 else 13 if density[i, j] > -0.25 else 25
        if R[i, j] < 62 or len(standing) and np.min(np.hypot(standing[:, 0] - x, standing[:, 1] - z)) < gap:
            continue
        standing = np.vstack((standing, (x, z)))
        height = int(rng.integers(8, 14))
        if not any(x0 - 5 < x < x1 + 5 and z0 - 5 < z < z1 + 5 for x0, z0, x1, z1 in lots):
            tree(world, x, world.ground(x, z) + 1, z, len(standing), height)
    # Undergrowth in patches of one kind
    meadow, kind = noise(21, 9), noise(22, 14)
    roll = _hash(X, 3, Z, 9)
    flowers = ["allium", "azure_bluet", "cornflower", "oxeye_daisy", "lily_of_the_valley", "pink_tulip"]
    for i, j in np.argwhere(tops):
        x, z, y = i + MIN_X, j + MIN_Z, world.height[i, j] + 1
        if world.reserved[i, j] and not (roll[i, j] < 0.1 and R[i, j] < 90) or not world.is_air(x, y, z):
            continue
        if world.get(x, y - 1, z) != "grass_block":
            continue
        r = roll[i, j]
        if meadow[i, j] > 0.32 and r < 0.3:
            world.set(x, y, z, flowers[int((kind[i, j] + 1) * 9) % len(flowers)])
        elif r < 0.012:
            world.set(x, y, z, "firefly_bush")
        elif r < 0.3:
            world.set(x, y, z, "short_grass")
        elif r < 0.36:
            world.set(x, y, z, "fern")
        elif r < 0.372:
            world.set(x, y, z, "azalea" if kind[i, j] > 0 else "bush")
    # Vines of glow berries and roots hang from the rim
    edge = distance_transform_edt(world.height > MIN_Y)
    for i, j in np.argwhere((edge > 0) & (edge < 5)):
        column = np.nonzero(world.a[i, :, j])[0]
        if len(column) == 0 or roll[i, j] > 0.16:
            continue
        y = int(column[0]) + MIN_Y
        length = 2 + int(roll[i, j] * 100) % 9
        if world.get(i + MIN_X, y, j + MIN_Z) in (WATERFALL, "water") or y - length <= MIN_Y:
            continue
        for k in range(1, length + 1):
            berries = "true" if (k + i) % 3 == 0 else "false"
            world.set(i + MIN_X, y - k, j + MIN_Z, f"cave_vines[age=25,berries={berries}]" if k == length else f"cave_vines_plant[berries={berries}]")
