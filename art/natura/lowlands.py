"""The gentle south of the island: the spawn plaza, the village with its farm, the desert portal and a hidden cellar."""
import math

import numpy as np

from voxels import MIN_X, MIN_Y, MIN_Z, Mix, _hash

PAVING = Mix({"stone_bricks": 5, "cobblestone": 3, "andesite": 3, "mossy_cobblestone": 1, "cracked_stone_bricks": 1}, 31)
LANE = Mix({"cobblestone": 4, "andesite": 3, "stone_bricks": 2, "mossy_cobblestone": 2, "dirt_path": 3}, 32)
FOOT = Mix({"cobblestone": 4, "stone_bricks": 3, "mossy_cobblestone": 1, "andesite": 1}, 33)
PLASTER = "mushroom_stem"
BEAM = "dark_oak_log"
PALE = Mix({"stripped_birch_wood": 3, "bone_block": 1, "stripped_pale_oak_wood": 1}, 34)


def build(world):
    plaza(world)
    village(world)
    farm(world)
    portal(world)
    cellar(world)


# --- shared pieces ---


def octagon(dx, dz):
    return np.maximum(np.maximum(np.abs(dx), np.abs(dz)), (np.abs(dx) + np.abs(dz)) / math.sqrt(2))


def tent(world, cx, cz, radius, y, slope, full, slab, shell=1.0):
    """An eight-sided pyramid roof in half-block steps."""
    r = math.ceil(radius)
    for x in range(cx - r, cx + r + 1):
        for z in range(cz - r, cz + r + 1):
            d = float(octagon(x - cx, z - cz))
            if d > radius:
                continue
            top = round((radius - d) * slope * 2) + 1  # in half blocks
            low = max(0, int(top / 2 - shell - slope * 0.7))
            for k in range(low, top // 2):
                world.set(x, y + k, z, full)
            if top % 2:
                world.set(x, y + top // 2, z, slab)


def lamp_post(world, x, y, z, direction, height=4):
    """A timber post on a stone foot with a lantern on its arm. y is the first block above the ground."""
    dx, dz = direction
    axis = "x" if dx else "z"
    world.set(x, y, z, "chiseled_stone_bricks")
    for facing, sx, sz in (("west", 1, 0), ("east", -1, 0), ("north", 0, 1), ("south", 0, -1)):
        if world.is_air(x + sx, y, z + sz) and not world.is_air(x + sx, y - 1, z + sz):
            world.set(x + sx, y, z + sz, f"stone_brick_stairs[facing={facing},half=bottom]")
    world.fill(x, y + 1, z, x, y + height, z, "dark_oak_log[axis=y]")
    world.set(x - dx, y + height, z - dz, "dark_oak_fence")
    for k in (1, 2):
        world.set(x + k * dx, y + height, z + k * dz, f"stripped_dark_oak_log[axis={axis}]")
    world.set(x + dx, y + height - 1, z + dz, "dark_oak_fence")
    world.set(x + 2 * dx, y + height - 1, z + 2 * dz, "lantern[hanging=true]")
    world.reserve(x - 2, z - 2, x + 2, z + 2)


def bench(world, x, z, turns, length=3):
    """Two or more seats in a row; people sit looking towards local south."""
    y = world.ground(x, z) + 1
    spot = world.local(x, y, z, turns)
    for k in range(length):
        spot.set(k, 0, 0, "dark_oak_stairs[facing=north,half=bottom]")
    for k, facing in ((-1, "east"), (length, "west")):
        spot.set(k, 0, 0, f"dark_oak_trapdoor[facing={'west' if k < 0 else 'east'},half=bottom,open=true]")
    world.reserve(x - 3, z - 3, x + 3, z + 3)


def lane(world, points, half_width=1.8, block=LANE):
    """Paves the ground along a line of (x, z) points."""
    for (ax, az), (bx, bz) in zip(points, points[1:]):
        length = max(1.0, math.hypot(bx - ax, bz - az))
        for x in range(int(min(ax, bx) - 3), int(max(ax, bx) + 4)):
            for z in range(int(min(az, bz) - 3), int(max(az, bz) + 4)):
                t = min(1, max(0, ((x - ax) * (bx - ax) + (z - az) * (bz - az)) / length ** 2))
                d = math.hypot(x - ax - t * (bx - ax), z - az - t * (bz - az))
                if d + 0.8 * (float(_hash(x, 1, z, 40)) - 0.5) < half_width and world.inside(x, 64, z) and world.ground(x, z) > MIN_Y:
                    world.set(x, world.ground(x, z), z, block)
                    world.reserve(x - 1, z - 1, x + 1, z + 1)


# --- the spawn ---


def plaza(world):
    cx, cz, y = 0, 94, 64
    dark = Mix({"polished_andesite": 3, "andesite": 1}, 35)
    ring = Mix({"deepslate_bricks": 3, "deepslate_tiles": 2, "cracked_deepslate_bricks": 1}, 36)

    def frayed(x, z):
        return np.hypot(x - cx, z - cz) + 1.6 * (_hash(x, 0, z, 37) - 0.5)

    area = (cx - 26, y, cz - 26, cx + 26, y, cz + 26)
    world.where(area, lambda x, y, z: frayed(x, z) < 24, PAVING, only="solid")
    for low, high, block in ((22, 23, dark), (13.5, 15, ring), (6, 7, dark)):
        world.where(area, lambda x, y, z, low=low, high=high: (np.hypot(x - cx, z - cz) >= low) & (np.hypot(x - cx, z - cz) < high), block)
    # A compass star in the middle
    def star(x, y, z):
        u, v = np.abs(x - cx), np.abs(z - cz)
        return (np.minimum(u, v) * 3 + np.maximum(u, v) <= 13) & (np.hypot(u, v) > 0)
    world.where(area, star, "polished_diorite")
    world.where(area, lambda x, y, z: (np.abs(x - cx) + np.abs(z - cz) <= 4) & (np.abs(x - cx) == np.abs(z - cz)), "polished_andesite")
    world.set(cx, y, cz, "chiseled_stone_bricks")
    for step in range(22, 27):  # the way to the tree
        world.where((-3, y, 94 - step, 3, y, 94 - step), lambda x, y, z: np.abs(x) + _hash(x, 0, z, 3) < 3.2, PAVING, only="solid")
    world.fill(-26, y + 1, 70, 26, y + 9, 118, "air")
    world.reserve(-27, 68, 27, 119)

    gazebo(world, -13, 85, y + 1)
    booth(world.local(17, y + 1, 86, 1))
    board(world.local(15, y + 1, 76, 0))
    globe(world, 8, y + 1, 99)

    for x, z, way in ((-6, 73, (1, 0)), (6, 73, (-1, 0)), (-23, 94, (1, 0)), (22, 97, (-1, 0)), (-17, 107, (1, 0)), (16, 108, (-1, 0)), (-5, 113, (1, 0)), (6, 113, (-1, 0))):
        lamp_post(world, x, y + 1, z, way)
    bench(world, -1, 114, 2)
    bench(world, 13, 103, 1)
    bench(world, -15, 98, 3)

    # Flower beds in low stone frames along the edge
    flowers = ["allium", "azure_bluet", "pink_tulip", "oxeye_daisy", "cornflower", "fern", "flowering_azalea", "lily_of_the_valley", "firefly_bush"]
    for start, end in ((22, 38), (118, 134), (52, 66)):  # degrees, from east towards south
        for x in range(-26, 27):
            for z in range(68, 119):
                d, angle = math.hypot(x, z - cz), math.degrees(math.atan2(z - cz, x)) % 360
                if not (start <= angle <= end and 18.4 <= d < 22.6):
                    continue
                border = d < 19.4 or d >= 21.6 or angle - start < 2.6 or end - angle < 2.6
                if border:
                    world.set(x, y + 1, z, "stone_brick_slab[type=bottom]")
                else:
                    world.set(x, y + 1, z, "grass_block")
                    world.set(x, y + 2, z, flowers[int(_hash(x // 2, 5, z // 2, 41) * len(flowers))])


def gazebo(world, cx, cz, y):
    wood = Mix({"dark_oak_planks": 4, "spruce_planks": 1}, 42)
    world.where((cx - 8, y, cz - 8, cx + 8, y, cz + 8), lambda px, py, pz: octagon(px - cx, pz - cz) <= 7.2, "dark_oak_slab[type=bottom]")
    world.where((cx - 7, y, cz - 7, cx + 7, y, cz + 7), lambda px, py, pz: octagon(px - cx, pz - cz) <= 6.2, "spruce_planks")
    world.where((cx - 7, y, cz - 7, cx + 7, y, cz + 7), lambda px, py, pz: (octagon(px - cx, pz - cz) <= 6.2) & (octagon(px - cx, pz - cz) > 5.2), "stripped_dark_oak_wood")
    corners = [(5, 2), (2, 5), (-2, 5), (-5, 2), (-5, -2), (-2, -5), (2, -5), (5, -2)]
    for i, (dx, dz) in enumerate(corners):
        world.fill(cx + dx, y + 1, cz + dz, cx + dx, y + 5, cz + dz, "dark_oak_log[axis=y]")
        world.set(cx + dx, y + 1, cz + dz, "polished_blackstone_bricks")
        ex, ez = corners[(i + 1) % 8]
        world.tube([(cx + dx, y + 5, cz + dz, 0.5), (cx + ex, y + 5, cz + ez, 0.5)], "stripped_dark_oak_wood", only="air")
        # Railings on the four slanted sides; the straight ones stay open
        if abs(dx - ex) == 3 and abs(dz - ez) == 3:
            for k in (1, 2):
                world.set(cx + dx + (ex - dx) * k // 3, y + 1, cz + dz + (ez - dz) * k // 3, "dark_oak_fence")
    # Arches: brackets beside each post of the straight sides
    for sx in (-5, 5):
        world.set(cx + sx, y + 4, cz - 1, "dark_oak_stairs[facing=north,half=top]")
        world.set(cx + sx, y + 4, cz + 1, "dark_oak_stairs[facing=south,half=top]")
        world.set(cx - 1, y + 4, cz + sx, "dark_oak_stairs[facing=west,half=top]")
        world.set(cx + 1, y + 4, cz + sx, "dark_oak_stairs[facing=east,half=top]")
    tent(world, cx, cz, 7.4, y + 6, 0.75, wood, "dark_oak_slab[type=bottom]")
    # The cupola
    top = y + 6 + 4
    world.where((cx - 2, top, cz - 2, cx + 2, top, cz + 2), lambda px, py, pz: octagon(px - cx, pz - cz) <= 2.2, "dark_oak_planks")
    for dx, dz in ((1, 1), (1, -1), (-1, 1), (-1, -1)):
        world.fill(cx + dx, top + 1, cz + dz, cx + dx, top + 2, cz + dz, "dark_oak_fence")
    world.fill(cx, top + 1, cz, cx, top + 1, cz, "shroomlight")
    world.fill(cx, top + 2, cz, cx, top + 2, cz, "dark_oak_fence")
    tent(world, cx, cz, 2.6, top + 3, 1.0, "dark_oak_planks", "dark_oak_slab[type=bottom]")
    world.set(cx, top + 6, cz, "dark_oak_fence")
    world.set(cx, top + 7, cz, "dark_oak_fence")
    # Inside: a hanging lantern
    world.fill(cx, y + 5, cz, cx, top - 1, cz, "dark_oak_fence")
    world.set(cx, y + 4, cz, "lantern[hanging=true]")


def booth(spot):
    """The purple stand that will buy ores. Its counter faces local south."""
    spot.fill(-4, -1, -3, 4, -1, 2, "polished_deepslate")
    for x in (-4, 4):
        spot.fill(x, 0, -3, x, 4, -3, "purpur_pillar[axis=y]")
        spot.fill(x, 0, 1, x, 3, 1, "purpur_pillar[axis=y]")
    spot.fill(-3, 0, -3, 3, 0, -3, "purpur_block")
    spot.fill(-3, 1, -3, 3, 3, -3, "purple_terracotta")
    spot.fill(-2, 1, -3, 2, 3, -3, "purple_stained_glass")
    spot.fill(-2, 1, -4, 2, 3, -4, "pearlescent_froglight")
    spot.fill(-3, 0, -4, 3, 0, -4, "purpur_block")
    spot.fill(-3, 4, -4, 3, 4, -4, "purpur_slab[type=bottom]")
    for x in (-3, 3):
        spot.fill(x, 1, -4, x, 3, -4, "purpur_block")
    for x in (-4, 4):
        spot.fill(x, 0, -2, x, 0, 0, "purpur_block")
        spot.fill(x, 1, -2, x, 1, 0, "purple_stained_glass_pane")
    # Counter with samples of what it will buy
    spot.fill(-3, 0, 1, 3, 0, 1, "purple_terracotta")
    spot.fill(-3, 1, 1, 3, 1, 1, "purpur_slab[type=bottom]")
    # A shelf inside, with samples
    for x, sample in zip((-3, -2, 2, 3), ("lime_stained_glass", "light_blue_stained_glass", "orange_stained_glass", "magenta_stained_glass")):
        spot.set(x, 0, -2, "purpur_block")
        spot.set(x, 1, -2, sample)
    # A striped awning that leans to the front
    for x in range(-5, 6):
        color = "purple" if x % 2 else "magenta"
        spot.fill(x, 5, -4, x, 5, -2, f"{color}_wool")
        spot.fill(x, 4, -1, x, 4, 1, f"{color}_wool")
        spot.fill(x, 3, 2, x, 3, 3, f"{color}_wool")
    spot.fill(-4, 4, 1, 4, 4, 1, "purple_wool")
    spot.set(-2, 3, 0, "soul_lantern[hanging=true]")
    spot.set(2, 3, 0, "soul_lantern[hanging=true]")
    spot.set(0, 3, 0, "pearlescent_froglight")
    # A round sign on the roof
    spot.fill(-1, 6, -3, 1, 8, -3, "purpur_block")
    spot.set(0, 7, -3, "ochre_froglight")


def board(spot):
    """Three wooden panels for the leaderboards, facing local south."""
    for i, (x, tall) in enumerate(((-6, 4), (0, 5), (6, 4))):
        for side in (-3, 3):
            spot.set(x + side, 0, 0, "stone_bricks")
            spot.fill(x + side, 1, 0, x + side, tall, 0, "dark_oak_log[axis=y]")
        spot.fill(x - 2, 1, 0, x + 2, tall, 0, "stripped_birch_wood")
        spot.fill(x - 2, 1, 0, x + 2, 1, 0, "stripped_dark_oak_log[axis=x]")
        spot.fill(x - 3, tall + 1, 0, x + 3, tall + 1, 0, "dark_oak_slab[type=bottom]")
        spot.fill(x - 3, tall, 1, x + 3, tall, 1, "dark_oak_trapdoor[facing=south,half=top,open=false]")
        for row in range(2, tall):
            for k in range(-2, 3):
                if k == -2 or _hash(k, row, i, 44) < 0.6:
                    spot.set(x + k, row, 1, "birch_trapdoor[facing=south,half=bottom,open=true]")
    for x in (-3, 3):
        spot.set(x, 0, 1, "stone_bricks")
        spot.set(x, 1, 1, "lantern[hanging=false]")


def globe(world, x, y, z):
    """A small glowing world on a plinth, for choosing where to travel later on."""
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            world.set(x + dx, y, z + dz, "polished_andesite")
    for facing, dx, dz in (("east", -2, 0), ("west", 2, 0), ("south", 0, -2), ("north", 0, 2)):
        for k in (-1, 0, 1):
            world.set(x + dx + (k if dz else 0), y, z + dz + (k if dx else 0), f"polished_andesite_stairs[facing={facing},half=bottom]")
    world.set(x, y + 1, z, "chiseled_stone_bricks")
    world.set(x, y + 2, z, "stone_brick_wall")
    world.set(x, y + 3, z, "verdant_froglight")
    for facing, dx, dz in (("east", 1, 0), ("west", -1, 0), ("south", 0, 1), ("north", 0, -1)):
        world.set(x + dx, y + 1, z + dz, f"stone_brick_stairs[facing={ {'east': 'west', 'west': 'east', 'south': 'north', 'north': 'south'}[facing]},half=bottom]")
        world.set(x + dx, y + 3, z + dz, f"dark_oak_trapdoor[facing={facing},half=bottom,open=true]")


# --- the village ---


def steep_roof(spot, w, d, y, stairs, full, wall, overhang=1, steep=True):
    """A gable roof with its ridge along local z: two blocks up for each block in if steep. Returns the ridge's y."""
    left, right, layer = -w - overhang, w + overhang, y
    z0, z1 = -d - overhang, d + overhang
    first = True
    while left < right:
        for z in range(z0, z1 + 1):
            if steep and not first:
                spot.set(left, layer, z, full)
                spot.set(right, layer, z, full)
            up = layer + (1 if steep and not first else 0)
            spot.set(left, up, z, f"{stairs}[facing=east,half=bottom]")
            spot.set(right, up, z, f"{stairs}[facing=west,half=bottom]")
        rows = 2 if steep and not first else 1
        for k in range(rows):
            for z in (-d, d):
                for x in range(left + 1, right):
                    beam = x == 0 or k == 0 and layer - y in (3, 4) and not first
                    spot.set(x, layer + k, z, "dark_oak_log[axis=y]" if x == 0 else "dark_oak_log[axis=x]" if beam else wall)
        layer += rows
        left, right, first = left + 1, right - 1, False
    if left == right:
        for z in range(z0, z1 + 1):
            spot.set(left, layer, z, full)
            spot.set(left, layer + 1, z, full.replace("_bricks", "_brick").replace("_tiles", "_tile").replace("polished_andesite", "andesite") + "_slab[type=bottom]")
        for z in (-d, d):
            spot.set(0, layer, z, full)
        layer += 1
    return layer


def storey(spot, w, d, y, height, door=False, lit=True, seed=0, wall=PLASTER):
    """Timber-framed walls from y up. Windows glow by a light right behind them."""
    top = y + height - 1
    spot.walls(-w, y, -d, w, top, d, wall)
    for half, flip in ((w, False), (d, True)):
        other = d if not flip else w
        for side in (-1, 1):
            front = not flip and side == 1

            def put(u, v, block, depth=0):
                a, b = u, side * (other - depth)
                if flip:
                    a, b = b, a
                    block = block.replace("axis=x", "axis=z") if isinstance(block, str) else block
                spot.set(a, v, b, block)

            posts = {half, max(half - 3, 0)}
            for u in range(-half, half + 1):
                if abs(u) in posts and not (front and door and u == 0):
                    for v in range(y, top + 1):
                        put(u, v, "dark_oak_log[axis=y]")
                put(u, top, "dark_oak_log[axis=x]")
                put(u, y, FOOT if y <= 1 else "stripped_dark_oak_log[axis=x]")
            middle = y + (height - 1) // 2
            for u in range(-half + 1, half):
                window = half - 3 < abs(u) < half or u == 0 and half >= 5
                if window and not (front and door and abs(u) <= 1):
                    for v in range(middle, min(middle + 2, top)):
                        put(u, v, "yellow_stained_glass" if lit else "yellow_stained_glass_pane")
                        if lit and _hash(u + side, v // 3, y + flip, seed) < 0.85:
                            put(u, v, "shroomlight", 1)
                        elif lit:
                            put(u, v, "stripped_dark_oak_wood", 1)
            if front and door:
                for u in (-1, 1):
                    for v in range(y, top):
                        put(u, v, "dark_oak_log[axis=y]")


def cottage(world, x, z, turns, w, d, walls=4, upper=0, roof="stone_brick", steep=True, enter=False, porch=False, seed=0, chimney=1, sideways=False):
    """A house whose door faces local south. w and d are half its size.

    upper: height of a second floor that juts out over the first. sideways: the ridge runs from side to side.
    """
    y = max(world.ground(x, z), 64)
    world.foundation(x - w - d, z - w - d, x + w + d, z + w + d, y, "coarse_dirt")
    world.reserve(x - max(w, d) - 3, z - max(w, d) - 3, x + max(w, d) + 3, z + max(w, d) + 3)
    spot = world.local(x, y, z, turns)
    full = {"stone_brick": "stone_bricks", "deepslate_tile": "deepslate_tiles", "andesite": "polished_andesite", "cobbled_deepslate": "cobbled_deepslate", "stone": "stone"}[roof]
    spot.fill(-w, 0, -d, w, 0, d, FOOT)
    spot.fill(-w + 1, 0, -d + 1, w - 1, 0, d - 1, "spruce_planks")
    storey(spot, w, d, 1, walls, door=True, lit=not enter, seed=seed)
    # The door
    if enter:
        spot.fill(0, 1, d, 0, 2, d, "air")
        spot.set(0, 3, d, "dark_oak_log[axis=x]")
    else:
        spot.fill(0, 1, d - 1, 0, 2, d - 1, "spruce_planks")
        spot.fill(0, 1, d, 0, 2, d, "stripped_spruce_wood")
        spot.set(0, 3, d, "dark_oak_log[axis=x]")
        for v in (1, 2):
            spot.set(0, v, d + 1, "dark_oak_trapdoor[facing=south,half=bottom,open=true]")
    if porch:
        depth = 3
        for px in (-w, w):
            spot.fill(px, 1, d + depth, px, walls - 1, d + depth, "dark_oak_fence")
        spot.fill(-w, 0, d + 1, w, 0, d + depth, "spruce_planks")
        spot.fill(-w - 1, walls, d + 1, w + 1, walls, d + 1, f"{roof}_stairs[facing=north,half=bottom]")
        spot.fill(-w - 1, walls - 1, d + 2, w + 1, walls - 1, d + 2, f"{roof}_stairs[facing=north,half=bottom]")
        spot.fill(-w - 1, walls - 1, d + 3, w + 1, walls - 1, d + 3, f"{roof}_slab[type=bottom]")
        for px in range(-w, w + 1):
            if abs(px) > 1 and abs(px) < w:
                spot.set(px, 1, d + depth, "dark_oak_fence")
        world.reserve(*[c for i, c in enumerate(spot.at(-w - 1, 0, d + 5)) if i != 1], *[c for i, c in enumerate(spot.at(w + 1, 0, d)) if i != 1])
    else:
        spot.set(1, 3, d + 1, "dark_oak_trapdoor[facing=south,half=bottom,open=false]")
        spot.set(0, 3, d + 1, "dark_oak_trapdoor[facing=south,half=bottom,open=false]")
        spot.set(-1, 3, d + 1, "dark_oak_trapdoor[facing=south,half=bottom,open=false]")
        spot.set(1, 2, d + 1, "lantern[hanging=true]")
    level = 1 + walls
    if upper:
        spot.fill(-w - 1, level - 1, -d - 1, w + 1, level - 1, d + 1, "dark_oak_planks")
        spot.walls(-w - 1, level - 1, -d - 1, w + 1, level - 1, d + 1, "stripped_dark_oak_log[axis=x]")
        for px in range(-w, w + 1, w):  # brackets under the upper floor
            if porch is False and px:
                spot.set(px, level - 2, d + 1, "dark_oak_stairs[facing=north,half=top]")
            spot.set(px, level - 2, -d - 1, "dark_oak_stairs[facing=south,half=top]")
        w, d = w + 1, d + 1
        storey(spot, w, d, level, upper, lit=True, seed=seed + 1)
        level += upper
    # A ceiling, so that nobody looks up into the roof
    spot.fill(-w + 1, level - 1, -d + 1, w - 1, level - 1, d - 1, "spruce_planks")
    top = spot if not sideways else world.local(x, y, z, turns + 1)
    rw, rd = (w, d) if not sideways else (d, w)
    ridge = steep_roof(top, rw, rd, level, f"{roof}_stairs", full, PLASTER, steep=steep)
    for end, facing in ((rd, "south"), (-rd, "north")):  # attic windows
        at = level + (3 if steep else 1)
        if rw >= 4:
            top.set(0, at + 1, end, "dark_oak_log[axis=x]")
            top.set(0, at, end, "yellow_stained_glass")
            top.set(0, at, end - (1 if end > 0 else -1), "shroomlight")
    if chimney:
        cx, cz = chimney * (w - 1), -d // 2
        stack = Mix({"bricks": 2, "stone_bricks": 3, "cobblestone": 3}, seed)
        spot.fill(cx, level - 1, cz, cx + chimney, ridge + 1, cz + 1, stack)
        spot.set(cx, ridge + 2, cz, "campfire[lit=true,signal_fire=false]")
        spot.set(cx + chimney, ridge + 2, cz + 1, "campfire[lit=true,signal_fire=false]")
        spot.set(cx + chimney, ridge + 2, cz, "stone_brick_wall")
        spot.set(cx, ridge + 2, cz + 1, "stone_brick_wall")
    return spot


def village(world):
    lane(world, [(46, 87), (56, 85), (72, 83), (84, 84), (100, 85), (123, 84)], 2.3)
    lane(world, [(84, 50), (85, 62), (83, 74), (84, 84), (84, 94)], 2.0)
    lane(world, [(84, 84), (73, 94), (74, 110)], 1.5)
    lane(world, [(94, 86), (95, 100), (96, 112)], 1.5)
    lane(world, [(50, 78), (52, 86), (51, 96)], 1.3)
    lane(world, [(113, 78), (112, 84), (117, 95)], 1.4)
    square = (74, 65, 74, 94, 65, 94)
    world.where(square, lambda x, y, z: np.hypot(x - 84, z - 84) + _hash(x, 0, z, 45) < 9.6, PAVING, only="solid")
    world.reserve(74, 74, 94, 94)

    cottage(world, 66, 71, 0, 4, 5, walls=5, upper=0, roof="andesite", seed=1)
    cottage(world, 101, 71, 0, 5, 4, walls=4, upper=4, roof="stone_brick", steep=False, sideways=True, seed=2, chimney=-1)
    cottage(world, 63, 99, 2, 4, 5, walls=4, upper=4, roof="deepslate_tile", seed=3)
    inn = cottage(world, 84, 104, 2, 6, 5, walls=5, upper=4, roof="stone_brick", steep=True, sideways=True, enter=True, seed=4)
    cottage(world, 105, 99, 2, 4, 6, walls=5, roof="andesite", steep=True, porch=True, seed=5)
    cottage(world, 115, 69, 0, 4, 4, walls=4, upper=4, roof="deepslate_tile", steep=True, seed=6, chimney=-1)
    cottage(world, 71, 55, 3, 4, 4, walls=4, roof="stone_brick", steep=True, seed=7)
    cottage(world, 99, 55, 1, 4, 5, walls=4, roof="deepslate_tile", steep=True, seed=8)
    home = cottage(world, 50, 70, 0, 4, 4, walls=4, roof="stone_brick", steep=True, enter=True, seed=9)
    cottage(world, 48, 101, 2, 4, 4, walls=4, roof="andesite", steep=False, porch=True, seed=10, chimney=0)
    cottage(world, 118, 101, 2, 4, 4, walls=5, roof="stone_brick", steep=True, seed=11)

    furnish_inn(inn)
    furnish_home(home)
    sculpture(world, 84, 84)
    well(world, 71, 91)
    cart(world.local(92, 66, 93, 1))
    cart(world.local(58, 66, 81, 0))
    for x, z in ((60, 77), (92, 73), (100, 108), (112, 93), (71, 64), (108, 57)):
        woodpile(world, x, z)
    for x, z, way in ((57, 88, (0, -1)), (76, 78, (1, 0)), (92, 78, (-1, 0)), (78, 92, (0, -1)), (108, 88, (0, -1)), (80, 64, (1, 0)), (89, 55, (-1, 0)), (121, 80, (0, 1)), (47, 83, (0, 1)), (92, 101, (1, 0))):
        lamp_post(world, x, world.ground(x, z) + 1, z, way, 3)
    garden(world, 56, 107, 70, 114, 1)
    garden(world, 100, 109, 112, 115, 2)
    garden(world, 104, 60, 110, 65, 3)
    garden(world, 56, 58, 64, 64, 4)
    bench(world, 88, 77, 0, 2)
    bench(world, 78, 77, 0, 2)


def furnish_inn(spot):
    # Local south is the door; tables, a counter with a barrel-like keg, and a hearth
    for x, z in ((-4, 1), (4, 1), (-4, -2)):
        spot.set(x, 1, z, "dark_oak_fence")
        spot.set(x, 2, z, "dark_oak_pressure_plate")
        spot.set(x, 1, z + 1, "spruce_stairs[facing=south,half=bottom]")
        spot.set(x, 1, z - 1, "spruce_stairs[facing=north,half=bottom]")
    spot.fill(1, 1, -2, 3, 1, -2, "stripped_spruce_log[axis=x]")
    spot.set(3, 1, -3, "stripped_spruce_log[axis=x]")
    for x in (1, 2, 3):
        spot.set(x, 2, -4, "bookshelf")
        spot.set(x, 1, -4, "stripped_dark_oak_log[axis=z]")
        spot.set(x, 3, -4, "stripped_dark_oak_log[axis=z]")
    spot.fill(-2, 1, -4, 0, 3, -4, "bricks")
    spot.set(-1, 1, -4, "campfire[lit=true,signal_fire=false]")
    spot.set(-1, 2, -4, "air")
    for x, z in ((-3, 0), (3, 0), (0, -1)):
        spot.set(x, 4, z, "lantern[hanging=true]")
    spot.fill(-1, 1, 1, 1, 1, 3, "red_carpet")


def furnish_home(spot):
    spot.fill(-3, 1, -3, -2, 1, -3, "white_wool")
    spot.fill(-3, 1, -2, -2, 1, -1, "green_wool")
    spot.set(2, 1, -2, "dark_oak_fence")
    spot.set(2, 2, -2, "dark_oak_pressure_plate")
    spot.set(1, 1, -2, "spruce_stairs[facing=west,half=bottom]")
    spot.fill(3, 1, 1, 3, 3, 1, "bookshelf")
    spot.set(3, 1, 2, "crafting_table")
    spot.set(0, 3, 0, "lantern[hanging=true]")
    spot.fill(-1, 1, 0, 1, 1, 1, "brown_carpet")


def sculpture(world, x, z):
    """The twisted pale tree on a round stone in the middle of the village."""
    y = 66
    world.cylinder(x, z, y, y, 4.4, "stone_brick_slab[type=bottom]")
    world.cylinder(x, z, y, y, 3.3, Mix({"polished_andesite": 3, "stone_bricks": 2, "andesite": 1}, 46))
    world.cylinder(x, z, y, y, 2.0, "moss_block")
    rng = np.random.default_rng(12)
    world.tube([(x, y, z, 1.3), (x + 0.8, y + 3, z - 0.6, 0.9), (x - 0.6, y + 6, z + 0.4, 0.7)], PALE)
    for k in range(5):
        angle = k * math.tau / 5 + rng.uniform(-0.3, 0.3)
        c, s = math.cos(angle), math.sin(angle)
        out, start = rng.uniform(4, 6.5), rng.uniform(3, 6)
        bend = rng.uniform(1.5, 4)
        world.tube([(x, y + start, z, 0.9), (x + c * out * 0.5, y + start + bend, z + s * out * 0.5, 0.8), (x + c * out, y + start + bend * 0.7, z + s * out, 0.72),
                    (x + c * out * 1.15 - s, y + start + bend * 0.7 - 2.2, z + s * out * 1.15 + c, 0.7)], PALE, only="air")
    for dx, dz in ((3, 3), (-3, 3), (3, -3), (-3, -3)):
        world.set(x + dx, y, z + dz, "chiseled_stone_bricks")
        world.set(x + dx, y + 1, z + dz, "lantern[hanging=false]")


def well(world, x, z):
    y = world.ground(x, z) + 1
    world.fill(x - 1, y - 5, z - 1, x + 1, y, z + 1, "stone_bricks")
    world.fill(x - 1, y, z - 1, x + 1, y, z + 1, FOOT)
    world.fill(x, y - 4, z, x, y - 1, z, "water")
    world.set(x, y, z, "air")
    for dx, dz in ((-1, 0), (1, 0)):
        world.fill(x + dx, y + 1, z + dz, x + dx, y + 2, z + dz, "dark_oak_fence")
    for dx in (-1, 0, 1):
        world.set(x + dx, y + 3, z - 1, "deepslate_tile_stairs[facing=south,half=bottom]")
        world.set(x + dx, y + 3, z + 1, "deepslate_tile_stairs[facing=north,half=bottom]")
        world.set(x + dx, y + 3, z, "dark_oak_planks")
        world.set(x + dx, y + 4, z, "deepslate_tile_slab[type=bottom]")
    world.set(x, y + 2, z, "lantern[hanging=true]")
    world.reserve(x - 3, z - 3, x + 3, z + 3)


def cart(spot):
    """A hay cart that points to local south."""
    spot.fill(-1, 0, -1, 1, 0, 2, "spruce_slab[type=top]")
    for z in (-1, 2):
        for x, facing in ((-2, "west"), (2, "east")):
            spot.set(x, 0, z, f"dark_oak_trapdoor[facing={facing},half=bottom,open=true]")
    for z in (0, 1):
        for x, facing in ((-2, "west"), (2, "east")):
            spot.set(x, 1, z, f"spruce_trapdoor[facing={facing},half=bottom,open=true]")
    spot.fill(-1, 1, -1, 1, 1, 1, "hay_block[axis=x]")
    spot.set(0, 2, 0, "hay_block[axis=z]")
    spot.set(1, 1, 2, "pumpkin")
    spot.set(-1, 0, 3, "spruce_fence")
    spot.set(1, 0, 3, "spruce_fence")


def woodpile(world, x, z):
    y = world.ground(x, z) + 1
    if not world.is_air(x, y, z):
        return
    for k, (dx, dz, dy) in enumerate(((0, 0, 0), (0, 1, 0), (0, 2, 0), (0, 0, 1), (0, 1, 1))):
        for u in (0, 1):
            if world.is_air(x + u, y + dy, z + dz):
                world.set(x + u, y + dy, z + dz, ("spruce_log[axis=x]", "dark_oak_log[axis=x]")[k % 2])


def garden(world, x0, z0, x1, z1, seed):
    """A fenced vegetable patch with a gap on its north side."""
    plants = ["azalea", "fern", "flowering_azalea", "short_grass", "allium", "oxeye_daisy", "cornflower"]
    world.reserve(x0, z0, x1, z1)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            y = world.ground(x, z)
            if y <= MIN_Y or not world.is_air(x, y + 1, z):
                continue
            if x in (x0, x1) or z in (z0, z1):
                if not (z == z0 and abs(x - (x0 + x1) // 2) <= 1):
                    world.set(x, y + 1, z, "spruce_fence")
            elif (z - z0) % 2 == 1:
                r = float(_hash(x, seed, z, 47))
                world.set(x, y, z, "rooted_dirt" if r < 0.5 else "coarse_dirt")
                world.set(x, y + 1, z, "pumpkin" if r < 0.1 else "melon" if r < 0.18 else plants[(z // 2 + seed) % len(plants)] if r < 0.85 else "air")
            else:
                world.set(x, y, z, "podzol" if _hash(x, seed, z, 48) < 0.3 else "grass_block")


# --- the farm ---


def farm(world):
    x0, x1, z0, z1 = 132, 168, 62, 98

    def land(x, z):
        return math.hypot(x, z) < 174 and world.ground(x, z) > MIN_Y

    lane(world, [(120, 84), (134, 82)], 1.8)
    world.reserve(126, 52, 172, 104)
    rows = ["bush", "azalea", "pumpkin", "fern", "melon", "bush", "hay", "flowering_azalea"]
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if not land(x, z):
                continue
            y = world.ground(x, z)
            rim = not all(land(x + dx, z + dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            if rim or x in (x0, x1) or z in (z0, z1):
                if not (x == x0 and 80 <= z <= 84):
                    world.set(x, y + 1, z, "spruce_fence")
                continue
            r = float(_hash(x, 0, z, 49))
            if 81 <= z <= 83:  # the way through the middle
                world.set(x, y, z, "dirt_path" if r < 0.8 else "coarse_dirt")
                continue
            strip = (z - z0) % 3
            world.set(x, y, z, "podzol" if strip == 1 else ("rooted_dirt" if r < 0.35 else "coarse_dirt"))
            if strip == 1:
                world.set(x, y, z, "rooted_dirt" if r < 0.7 else "podzol")
                crop = rows[(z - z0) // 3 % len(rows)]
                if crop == "hay":
                    if x % 7 == 0:
                        world.set(x, y + 1, z, "hay_block[axis=x]")
                        world.set(x + 1, y + 1, z, "hay_block[axis=x]")
                elif crop in ("pumpkin", "melon"):
                    if r < 0.22:
                        world.set(x, y + 1, z, crop)
                    elif r < 0.6:
                        world.set(x, y + 1, z, "bush")
                elif r < 0.62:
                    world.set(x, y + 1, z, crop)
    scarecrow(world, 145, 74)
    scarecrow(world, 152, 90)
    windmill(world, 158, 60)
    barn(world, 138, 57)
    for x, z in ((130, 88), (130, 90), (131, 89)):
        world.set(x, world.ground(x, z) + 1, z, "hay_block[axis=x]")
    world.set(130, world.ground(130, 89) + 1, 89, "hay_block[axis=z]")
    world.set(130, world.ground(130, 89) + 2, 89, "hay_block[axis=x]")
    lamp_post(world, 129, world.ground(129, 79) + 1, 79, (0, 1), 3)


def scarecrow(world, x, z):
    y = world.ground(x, z) + 1
    world.fill(x, y, z, x, y + 1, z, "spruce_fence")
    world.set(x, y + 2, z, "hay_block[axis=y]")
    for k in (-1, 1):
        world.set(x + k, y + 2, z, "spruce_fence")
    world.set(x, y + 3, z, "carved_pumpkin[facing=south]")
    world.set(x, y + 4, z, "brown_carpet")


def windmill(world, x, z):
    """A round stone and plaster tower with four sails that face south."""
    y = world.ground(x, z)
    world.foundation(x - 6, z - 6, x + 6, z + 6, y, "cobblestone")
    world.fill(x - 6, y + 1, z - 6, x + 6, y + 4, z + 6, "air")
    world.cylinder(x, z, y, y, 6, FOOT)
    world.cone(x, z, y + 1, y + 4, 5.4, 5.0, FOOT, hollow=1.3)
    world.cone(x, z, y + 5, y + 15, 4.9, 3.6, PLASTER, hollow=1.3)
    for angle in range(8):
        a = angle * math.tau / 8 + math.tau / 16
        world.tube([(x + 4.6 * math.cos(a), y + 5, z + 4.6 * math.sin(a), 0.5), (x + 3.4 * math.cos(a), y + 15, z + 3.4 * math.sin(a), 0.5)], "dark_oak_wood")
    for level, r in ((5, 5.0), (10, 4.4), (15, 3.8)):
        world.cylinder(x, z, y + level, y + level, r, "stripped_dark_oak_wood", inner=r - 1.2)
    world.cylinder(x, z, y + 15, y + 15, 3, "spruce_planks")
    tent(world, x, z, 5.2, y + 16, 1.4, "deepslate_tiles", "deepslate_tile_slab[type=bottom]", 1.5)
    # Door and windows on the south side
    world.fill(x, y + 1, z + 4, x, y + 2, z + 6, "air")
    world.fill(x, y + 3, z + 5, x, y + 3, z + 5, "dark_oak_log[axis=x]")
    for level in (8, 13):
        for dx, dz in ((0, 1), (1, 0), (-1, 0), (0, -1)):
            for r in range(6, 1, -1):
                if not world.is_air(x + dx * r, y + level, z + dz * r):
                    world.set(x + dx * r, y + level, z + dz * r, "yellow_stained_glass")
                    world.set(x + dx * (r - 1), y + level, z + dz * (r - 1), "shroomlight")
                    break
    world.set(x, y + 1, z - 1, "hay_block[axis=x]")
    world.set(x - 1, y + 1, z - 2, "hay_block[axis=z]")
    world.cylinder(x, z, y + 5, y + 5, 3.6, "spruce_planks")
    world.set(x, y + 4, z, "lantern[hanging=true]")
    # The sails turn in front of the cap
    hub_y, hub_z = y + 15, z + 6
    world.fill(x, hub_y, z + 3, x, hub_y, hub_z, "stripped_dark_oak_log[axis=z]")
    world.set(x, hub_y, hub_z, "stripped_dark_oak_wood")
    for quarter in range(4):
        a = quarter * math.pi / 2 + math.pi / 4
        c, s = math.cos(a), math.sin(a)
        for r in range(1, 12):
            px, py = x + round(c * r * 0.78), hub_y + round(s * r * 0.78)
            world.set(px, py, hub_z, "stripped_dark_oak_wood")
            if r > 2:
                for k in (1, 2):
                    qx, qy = px + round(-s * k * 1.2), py + round(c * k * 1.2)
                    if world.is_air(qx, qy, hub_z):
                        world.set(qx, qy, hub_z, "white_wool" if (r + k) % 4 else "dark_oak_fence")


def barn(world, x, z):
    y = world.ground(x, z)
    spot = world.local(x, y, z, 0)
    world.fill(x - 6, y + 1, z - 4, x + 6, y + 4, z + 4, "air")
    spot.fill(-5, 0, -4, 5, 0, 4, FOOT)
    spot.fill(-4, 0, -3, 4, 0, 3, "coarse_dirt")
    spot.walls(-5, 1, -4, 5, 4, 4, Mix({"spruce_planks": 4, "stripped_spruce_wood": 1}, 50))
    spot.walls(-5, 1, -4, 5, 1, 4, FOOT)
    for px in (-5, -2, 2, 5):
        for pz in (-4, 4):
            spot.fill(px, 1, pz, px, 4, pz, "dark_oak_log[axis=y]")
    for pz in (-4, 0, 4):
        for px in (-5, 5):
            spot.fill(px, 1, pz, px, 4, pz, "dark_oak_log[axis=y]")
    spot.fill(-1, 1, 4, 1, 3, 4, "air")
    spot.fill(-5, 4, 4, 5, 4, 4, "dark_oak_log[axis=x]")
    spot.fill(-5, 4, -4, 5, 4, -4, "dark_oak_log[axis=x]")
    steep_roof(spot, 5, 4, 5, "deepslate_tile_stairs", "deepslate_tiles", "spruce_planks", steep=False)
    for px, pz, height in ((-4, -3, 2), (-3, -3, 2), (-4, -2, 1), (4, -3, 3), (4, -2, 1), (3, -3, 1)):
        spot.fill(px, 1, pz, px, height, pz, "hay_block[axis=y]")
    spot.set(0, 4, 0, "dark_oak_fence")
    spot.fill(-4, 5, 0, 4, 5, 0, "dark_oak_log[axis=x]")
    spot.set(0, 3, 0, "lantern[hanging=true]")


# --- the desert ---

SANDSTONE = Mix({"sandstone": 3, "smooth_sandstone": 2, "cut_sandstone": 2}, 51)
REDSTONE_LIKE = Mix({"red_nether_bricks": 5, "polished_granite": 2, "granite": 2, "mud_bricks": 1}, 52)


def portal(world):
    y = 66
    world.reserve(-139, 97, -69, 151)
    gate(world.local(-114, y, 124, 3))
    lane(world, [(-72, 124), (-84, 125), (-100, 124)], 2.0, Mix({"cut_sandstone": 3, "smooth_sandstone": 3, "sand": 3}, 53))
    oasis(world, -91, 140, y)
    ruins(world, y)


def gate(spot):
    """The way to the subworld, facing local south. y 0 is the ground."""
    # Steps
    for k, (w, d) in enumerate(((9, 7), (8, 6))):
        spot.fill(-w, 1 + k, -d + 1, w, 1 + k, d, REDSTONE_LIKE)
        for x in range(-w, w + 1):
            spot.set(x, 1 + k, d, "red_nether_brick_stairs[facing=north,half=bottom]")
            spot.set(x, 1 + k, -d + 1, "red_nether_brick_stairs[facing=south,half=bottom]")
        for z in range(-d + 2, d):
            spot.set(-w, 1 + k, z, "red_nether_brick_stairs[facing=east,half=bottom]")
            spot.set(w, 1 + k, z, "red_nether_brick_stairs[facing=west,half=bottom]")
    spot.fill(-3, 2, 1, 3, 2, 5, Mix({"polished_granite": 3, "mud_bricks": 2}, 54))
    base = 3
    # The arch: a glowing surface in a thick frame
    for x in range(-7, 8):
        for v in range(0, 16):
            inside = abs(x) <= 3 and v <= 8 or math.hypot(x, v - 8) <= 3.6
            frame = abs(x) <= 5 and v <= 8 or math.hypot(x, v - 8) <= 5.6
            if inside:
                glass = "blue_stained_glass" if (x + v * 2) % 5 < 3 else "purple_stained_glass"
                spot.set(x, base + v, 0, glass)
                spot.set(x, base + v, -1, "purple_stained_glass" if (x + v) % 3 else "blue_stained_glass")
                spot.set(x, base + v, -2, "pearlescent_froglight" if (x - v) % 4 else "sea_lantern")
                spot.set(x, base + v, -3, "red_nether_bricks")
            elif frame:
                for z in (-3, -2, -1, 0, 1):
                    spot.set(x, base + v, z, REDSTONE_LIKE)
    # Timber on the frame, and a crown of curved horns
    for x in (-5, 5):
        spot.fill(x, base, 2, x, base + 6, 2, "stripped_mangrove_log[axis=y]")
        spot.set(x, base + 7, 2, "mangrove_fence")
        spot.set(x, base + 8, 2, "soul_lantern[hanging=false]")
        side = "west" if x < 0 else "east"
        spot.fill(x + (1 if x > 0 else -1), base, -1, x + (1 if x > 0 else -1), base + 3, 0, "red_nether_bricks")
        for z in (-1, 0):
            spot.set(x + (1 if x > 0 else -1), base + 4, z, f"red_nether_brick_stairs[facing={'east' if x < 0 else 'west'},half=bottom]")
    for v, x in ((3, 5), (6, 5)):
        for s in (-1, 1):
            spot.set(s * 4, base + v, 2, "mangrove_trapdoor[facing=south,half=bottom,open=true]")
    for s in (-1, 1):
        for x, v in ((1, 14), (2, 15), (3, 15), (4, 16), (4, 17)):
            spot.fill(s * x, base + v, -1, s * x, base + v, 0, "polished_blackstone")
    spot.fill(-1, base + 13, -1, 1, base + 14, 0, "chiseled_polished_blackstone")
    # Sockets for the two stones that open it
    for s, color in ((-1, "red"), (1, "green")):
        x = s * 7
        spot.set(x, 3, 4, "polished_blackstone")
        spot.set(x, 4, 4, f"{color}_terracotta")
        spot.set(x, 5, 4, f"{color}_stained_glass")
        for dx, dz, facing in ((1, 0, "west"), (-1, 0, "east"), (0, 1, "north"), (0, -1, "south")):
            spot.set(x + dx, 3, 4 + dz, f"polished_blackstone_stairs[facing={facing},half=bottom]")


def oasis(world, cx, cz, y):
    rx, rz = 6.5, 4.6

    def pool(x, z, grow=0.0):
        return ((x - cx) / (rx + grow)) ** 2 + ((z - cz) / (rz + grow)) ** 2 + 0.12 * np.sin(x * 1.3) * np.cos(z * 1.1) <= 1

    # Level ground around it, so that the water stays in
    world.where((cx - 10, y - 4, cz - 9, cx + 10, y - 1, cz + 9), lambda x, _, z: pool(x, z, 2.6), "sandstone")
    world.where((cx - 10, y, cz - 9, cx + 10, y, cz + 9), lambda x, _, z: pool(x, z, 2.6), Mix({"grass_block": 3, "sand": 1}, 55))
    world.where((cx - 10, y - 1, cz - 9, cx + 10, y, cz + 9), lambda x, _, z: pool(x, z), "water")
    world.where((cx - 10, y - 2, cz - 9, cx + 10, y - 2, cz + 9), lambda x, _, z: pool(x, z, -1.5), "water")
    for x in range(cx - 10, cx + 11):
        for z in range(cz - 9, cz + 10):
            if world.get(x, y, z) == "grass_block" and world.is_air(x, y + 1, z):
                r = float(_hash(x, 0, z, 56))
                near = any(world.get(x + dx, y, z + dz) == "water" for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                if near and r < 0.22:
                    world.fill(x, y + 1, z, x, y + 3, z, "sugar_cane")
                elif r > 0.6:
                    world.set(x, y + 1, z, "short_grass" if r < 0.85 else "fern")
            elif world.get(x, y, z) == "water" and _hash(x, 1, z, 56) < 0.09:
                world.set(x, y + 1, z, "lily_pad")
    for x, z, height, lean in ((cx - 8, cz + 1, 8, (2, 1)), (cx + 8, cz - 1, 9, (-2, 1)), (cx - 3, cz - 6, 7, (0, -2)), (cx + 4, cz + 6, 7, (1, 2))):
        palm(world, x, z, height, lean)


def palm(world, x, z, height, lean):
    y = world.ground(x, z)
    if y <= MIN_Y:
        return
    world.set(x, y, z, "sandstone")
    tx, tz, ty = x + lean[0], z + lean[1], y + height
    world.tube([(x, y + 1, z, 0.5), (x + lean[0] * 0.3, y + height * 0.5, z + lean[1] * 0.3, 0.5), (tx, ty, tz, 0.5)], "jungle_wood")
    leaf = "jungle_leaves[persistent=true]"
    world.set(tx, ty + 1, tz, leaf)
    for k in range(7):
        a = k * math.tau / 7 + 0.3
        c, s = math.cos(a), math.sin(a)
        world.tube([(tx, ty + 1, tz, 0.5), (tx + c * 2, ty + 1.4, tz + s * 2, 0.72), (tx + c * 4, ty + 0.2, tz + s * 4, 0.66), (tx + c * 4.8, ty - 1.4, tz + s * 4.8, 0.5)], leaf, only="air")


def ruins(world, y):
    # Columns, some of them broken, along the way to the gate
    for i, (x, z, height) in enumerate(((-80, 118, 7), (-80, 131, 3), (-88, 117, 4), (-88, 132, 8), (-96, 117, 8), (-96, 131, 2), (-104, 113, 3), (-103, 136, 6))):
        g = world.ground(x, z)
        if g <= MIN_Y:
            continue
        world.fill(x - 1, g + 1, z - 1, x + 1, g + 1, z + 1, "smooth_sandstone")
        world.fill(x, g + 2, z, x, g + height, z, "cut_sandstone")
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            broken = int(_hash(x + dx, i, z + dz, 57) * 3)
            world.fill(x + dx, g + 2, z + dz, x + dx, g + max(2, height - broken), z + dz, "smooth_sandstone")
        if height > 6:
            world.fill(x - 1, g + height + 1, z - 1, x + 1, g + height + 1, z + 1, "chiseled_sandstone")
    # A fallen column and beam
    world.tube([(-90, y + 1, 111, 1.0), (-83, y + 1, 107, 1.0)], "smooth_sandstone", square=False)
    world.tube([(-100, y + 1, 143, 1.0), (-108, y, 146, 1.0)], "smooth_sandstone")
    # Corners of buried houses
    for cx, cz, w, d, height in ((-124, 108, 7, 6, 5), (-78, 108, 4, 4, 3), (-121, 141, 6, 5, 4)):
        for x in range(cx - w, cx + w + 1):
            for z in range(cz - d, cz + d + 1):
                g = world.ground(x, z)
                if g <= MIN_Y or not (x in (cx - w, cx + w) or z in (cz - d, cz + d)):
                    continue
                wave = math.sin(x * 0.55 + cz) + math.cos(z * 0.6 + cx)
                tall = int(height * (0.45 + 0.3 * wave) + float(_hash(x, 2, z, 58)) * 1.5)
                if tall > 0:
                    world.fill(x, g + 1, z, x, g + tall, z, SANDSTONE)
                    if _hash(x, 4, z, 58) < 0.35:
                        world.set(x, g + tall + 1, z, "sandstone_slab[type=bottom]")
        for x in range(cx - w + 1, cx + w):
            for z in range(cz - d + 1, cz + d):
                if world.ground(x, z) > MIN_Y and _hash(x, 5, z, 58) < 0.3:
                    world.set(x, world.ground(x, z), z, "cut_sandstone")
    # Plants of the desert
    rng = np.random.default_rng(61)
    planted = 0
    while planted < 34:
        x, z = int(rng.integers(-138, -69)), int(rng.integers(98, 151))
        planted += 1
        g = world.ground(x, z)
        if g <= MIN_Y or world.get(x, g, z) != "sand" or not world.is_air(x, g + 1, z):
            continue
        if planted % 4 == 0:
            if all(world.is_air(x + dx, g + k, z + dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)) for k in (1, 2, 3)):
                world.fill(x, g + 1, z, x, g + 3, z, "cactus[age=0]")
        else:
            world.set(x, g + 1, z, "dead_bush" if planted % 3 else "short_dry_grass")


# --- the cellar ---


def cellar(world):
    """The Transformation Machine, in a dark room under the grass south-west of the spawn."""
    x0, x1, z0, z1, floor, ceiling = -17, 3, 122, 140, 50, 59
    wall = Mix({"stone_bricks": 4, "cobblestone": 3, "deepslate_bricks": 2, "mossy_stone_bricks": 1, "cracked_stone_bricks": 1}, 62)
    world.fill(x0 - 1, floor - 1, z0 - 1, x1 + 1, ceiling + 1, z1 + 1, wall)
    world.fill(x0, floor, z0, x1, ceiling, z1, "air")
    world.fill(x0, floor, z0, x1, floor, z1, Mix({"dark_oak_planks": 5, "spruce_planks": 2}, 63))
    for x in (x0, -10, -4, x1):  # posts and beams
        for z in (z0, z1):
            world.fill(x, floor + 1, z, x, ceiling, z, "dark_oak_log[axis=y]")
        world.fill(x, ceiling, z0, x, ceiling, z1, "dark_oak_log[axis=z]")
    # The way down: three wide, from the grass at the plaza's edge
    top_z, sx = 114, -21
    start = world.ground(sx, top_z)
    steps = start - floor
    for k in range(steps + 1):
        z, y = top_z + k, start - k
        end = k == steps
        world.fill(sx - 2, y - 1, z, sx + 2, min(y + 4, world.ground(sx, z)) if k > 3 else y, z, wall)
        # The first steps are open to the sky
        world.fill(sx - 1, y + 1, z, sx + 1, y + (3 if k > 3 else 6), z, "air")
        world.fill(sx - 1, y, z, sx + 1, y, z, "stone_brick_stairs[facing=north,half=bottom]" if not end else "stone_bricks")
        if k > 3:
            world.fill(sx - 1, y + 4, z, sx + 1, y + 4, z, "dark_oak_planks" if k % 3 else "dark_oak_log[axis=x]")
            if k % 4 == 2:
                world.set(sx - 1, y + 3, z, "lantern[hanging=true]")
    bottom = top_z + steps
    world.fill(sx - 2, floor, bottom, sx + 2, floor + 4, bottom + 4, wall)
    world.fill(sx - 1, floor + 1, bottom, sx + 1, floor + 3, bottom + 3, "air")
    world.fill(sx + 2, floor + 1, bottom + 1, x0 - 1, floor + 3, bottom + 3, "air")
    world.fill(sx + 2, floor, bottom + 1, x0 - 1, floor, bottom + 3, "stone_bricks")
    # Low walls and a small roof over the opening, half hidden by greenery
    for k in range(0, 5):
        z = top_z + k
        for side in (-2, 2):
            g = max(world.ground(sx + side, z), start - 1)
            world.fill(sx + side, start - k, z, sx + side, g, z, wall)
            world.set(sx + side, g + 1, z, "cobblestone_wall" if k % 2 else "mossy_cobblestone_wall")
    for side in (-2, 2):
        world.fill(sx + side, start + 1, top_z + 1, sx + side, start + 3, top_z + 1, "dark_oak_fence")
        world.fill(sx + side, start + 1, top_z + 5, sx + side, start + 3, top_z + 5, "dark_oak_fence")
    for z in range(top_z, top_z + 7):
        for dx, block in ((-3, "spruce_stairs[facing=east,half=bottom]"), (3, "spruce_stairs[facing=west,half=bottom]")):
            world.set(sx + dx, start + 4, z, block)
        for dx, block in ((-2, "spruce_stairs[facing=east,half=bottom]"), (2, "spruce_stairs[facing=west,half=bottom]")):
            world.set(sx + dx, start + 5, z, block)
            world.set(sx + dx, start + 4, z, "dark_oak_planks" if z in (top_z, top_z + 6) else "air")
        world.fill(sx - 1, start + 6, z, sx + 1, start + 6, z, "spruce_slab[type=bottom]")
        world.fill(sx - 1, start + 5, z, sx + 1, start + 5, z, "dark_oak_planks" if z in (top_z + 1, top_z + 5) else "air")
    world.set(sx, start + 4, top_z + 1, "lantern[hanging=true]")
    lane(world, [(-14, 107), (-19, 110), (sx, top_z - 1)], 1.6)
    world.reserve(sx - 5, top_z - 3, sx + 5, top_z + 9)
    machine(world, -2, floor + 5, 131, floor, ceiling)
    # Work tables and shelves
    for z in (124, 125, 126):
        world.set(-12, floor + 1, z, "stripped_dark_oak_log[axis=z]")
    world.set(-12, floor + 2, 125, "lantern[hanging=false]")
    for x in range(-15, -11):
        world.fill(x, floor + 1, z1, x, floor + 3, z1, "bookshelf")
    for x, z in ((-13, 128), (-13, 134)):
        world.set(x, ceiling, z, "lantern[hanging=true]")
    # Pale roots of the World Tree have found their way in
    world.tube([(-15, ceiling, 139, 0.8), (-13, ceiling - 3, 137, 0.6), (-14, ceiling - 6, 135, 0.5)], PALE, only="air")
    world.tube([(-13, ceiling - 3, 137, 0.6), (-10, ceiling - 4, 138, 0.5)], PALE, only="air")


def machine(world, cx, cy, cz, floor, ceiling):
    """A round boiler with a glowing mouth that looks west."""
    metal = Mix({"polished_blackstone": 4, "polished_deepslate": 3, "deepslate_tiles": 2, "polished_blackstone_bricks": 2}, 64)
    radius = 4.6
    world.ellipsoid(cx, cy, cz, radius, radius, radius, metal)
    world.where((cx - 1, cy - 6, cz - 6, cx, cy + 6, cz + 6), lambda x, y, z: (np.hypot(y - cy, z - cz) <= 5.3) & (np.hypot(y - cy, z - cz) > 4.2) & (y > floor), "chiseled_polished_blackstone")
    # The mouth
    front = cx - 4
    world.where((front - 1, cy - 4, cz - 4, front, cy + 4, cz + 4), lambda x, y, z: np.hypot(y - cy, z - cz) <= 3.6, "polished_blackstone_bricks")
    world.where((front - 1, cy - 3, cz - 3, front + 2, cy + 3, cz + 3), lambda x, y, z: np.hypot(y - cy, z - cz) <= 2.5, "orange_stained_glass")
    world.where((front, cy - 3, cz - 3, front + 2, cy + 3, cz + 3), lambda x, y, z: np.hypot(y - cy, z - cz) <= 2.5, Mix({"shroomlight": 3, "ochre_froglight": 2, "magma_block": 1}, 65))
    world.where((front - 1, cy - 3, cz - 3, front - 1, cy + 3, cz + 3), lambda x, y, z: (np.hypot(y - cy, z - cz) <= 2.5) & ((z == cz) | (y == cy)), "polished_blackstone_wall")
    # Feet, tray, pipes and the chimney
    for dz in (-3, 3):
        for dx in (-2, 2):
            world.fill(cx + dx, floor + 1, cz + dz, cx + dx, cy - 3, cz + dz, "polished_basalt[axis=y]", only="air")
    world.fill(front - 3, floor + 1, cz - 2, front - 2, floor + 1, cz + 2, "polished_blackstone_slab[type=bottom]")
    for dz in (-1, 1):
        a, b = cz + dz * 5, cz + dz * 7
        world.fill(cx, cy, min(a, b), cx, cy, max(a, b), "polished_basalt[axis=z]")
        world.fill(cx, floor + 1, b, cx, cy, b, "polished_basalt[axis=y]")
        world.set(cx, cy, b, "polished_blackstone")
        world.fill(cx - 5, floor + 1, b, cx - 1, floor + 1, b, "polished_basalt[axis=x]")
        world.fill(cx - 7, floor + 1, b - 1, cx - 6, floor + 3, b + 1, metal)
        world.set(cx - 8, floor + 2, b, "red_stained_glass" if dz < 0 else "lime_stained_glass")
        world.set(cx - 7, floor + 2, b, "shroomlight")
        world.set(cx - 7, floor + 4, b, "polished_blackstone_wall")
    top = world.ground(cx, cz)
    brick = Mix({"bricks": 3, "stone_bricks": 3, "cobblestone": 2, "mossy_cobblestone": 1}, 66)
    world.fill(cx - 1, ceiling - 1, cz - 1, cx + 1, top + 6, cz + 1, brick)
    world.fill(cx - 2, top - 1, cz - 2, cx + 2, top + 1, cz + 2, brick)
    world.fill(cx, top + 6, cz, cx, top + 6, cz, "campfire[lit=true,signal_fire=true]")
    world.reserve(cx - 4, cz - 4, cx + 4, cz + 4)
