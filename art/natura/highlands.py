"""The highlands in the north: gear shop, water wheel, waterfall, broken bridge, forge, petrified hand and ruins."""
import math

import numpy as np

import terrain
from voxels import MIN_X, MIN_Y, MIN_Z, Mix, _hash

ROCK = Mix({"deepslate": 4, "tuff": 3, "cobbled_deepslate": 2, "andesite": 1}, 31)
MOSSY_ROCK = Mix({"deepslate": 3, "tuff": 3, "mossy_cobblestone": 2, "moss_block": 1}, 32)
RUIN = Mix({"stone_bricks": 5, "cracked_stone_bricks": 2, "mossy_stone_bricks": 4, "andesite": 1}, 33)
TRAIL = Mix({"stone_bricks": 3, "cobblestone": 3, "mossy_cobblestone": 2, "andesite": 2}, 34)
PALE_PAVING = Mix({"calcite": 4, "polished_diorite": 3, "diorite": 1}, 35)
COBBLE = Mix({"cobblestone": 4, "stone": 2, "andesite": 2, "mossy_cobblestone": 1}, 36)
PETRIFIED = Mix({"stone": 5, "andesite": 3, "tuff": 2}, 37)

GEAR_FLOOR = 102
FORGE_FLOOR = 74


def build(world):
    trails(world)
    waterfall(world)
    gear_shop(world)
    garden(world)
    stall(world)
    water_wheel(world)
    stair_tower(world)
    plateau_wall(world)
    broken_bridge(world)
    forge(world)
    hand(world)
    ruins(world)
    signposts(world)
    bury_grass(world)


# --- Shared parts ---

def timbered(l, x0, y0, z0, x1, y1, z1, infill, post, beam, window=None, sill=2, tall=2, spacing=4, door=None):
    """Walls of a timber frame with posts, a beam on top and windows between the posts.

    door: (side, from, to, height) of an opening, with side one of "north", "south", "east" and "west".
    """
    def cell(side, k, last, x, z):
        middle = last / 2
        near = min(k, last - k)
        upright = near % spacing == 0 and near <= middle
        for y in range(y0, y1 + 1):
            along = x if side in ("north", "south") else z
            if door and door[0] == side and door[1] <= along <= door[2] and y < y0 + door[3]:
                block = "air"
            elif y == y1:
                block = beam + ("[axis=x]" if side in ("north", "south") else "[axis=z]")
            elif upright:
                block = post
            elif window and sill <= y - y0 < sill + tall:
                block = window
            else:
                block = infill
            l.set(x, y, z, block)

    for k in range(x1 - x0 + 1):
        cell("north", k, x1 - x0, x0 + k, z0)
        cell("south", k, x1 - x0, x0 + k, z1)
    for k in range(z1 - z0 + 1):
        cell("west", k, z1 - z0, x0, z0 + k)
        cell("east", k, z1 - z0, x1, z0 + k)


def line(world, a, b, block):
    """A line of single blocks."""
    steps = int(max(abs(b[i] - a[i]) for i in range(3))) or 1
    for k in range(steps + 1):
        world.set(*(round(a[i] + (b[i] - a[i]) * k / steps) for i in range(3)), block)


def ball(world, x, y, z, radius, block):
    world.ellipsoid(x, y, z, radius, radius * 0.9, radius, block, only="air")


def chimney_smoke(l, x, y, z):
    """The top of a chimney: a campfire in a ring of walls."""
    l.set(x, y, z, "campfire[lit=true,signal_fire=false]")


# --- Trails ---

TRAILS = [
    # From the forge up to the gear shop
    [(6, 74, -118), (16, 75, -110), (27, 80, -98), (31, 85, -86), (39, 92, -74), (53, 99, -71), (62, 102, -66), (74, 102, -62)],
    # From the forge up to the ruins
    [(-2, 74, -112), (12, 74, -118), (13, 75, -130), (7, 77, -139), (-7, 82, -145), (-21, 88, -149), (-10, 93, -156), (2, 94.5, -160)],
]


def trails(world):
    for points in TRAILS:
        distance, y = terrain._along(points)
        for i, j in zip(*np.nonzero(distance < 3.4)):
            x, z = i + MIN_X, j + MIN_Z
            old = world.ground(x, z)
            if old <= MIN_Y:
                continue
            step = math.floor(y[i, j] * 2 + 0.5) / 2
            top = math.floor(step)
            if distance[i, j] >= 2.4:
                # The border: a wall holds back higher land, and a kerb marks the drop
                if old < top:
                    world.fill(x, old + 1, z, x, top, z, COBBLE)
                    world.height[i, j] = top
                    if _hash(x, 5, z, 2) < 0.35:
                        world.set(x, top + 1, z, "mossy_cobblestone_wall" if _hash(x, 6, z, 2) < 0.5 else "cobblestone_wall")
                elif old > top + 1:
                    world.fill(x, top - 1, z, x, min(old, top + 5), z, Mix({"stone_bricks": 2, "cobblestone": 3, "mossy_cobblestone": 3, "tuff": 2}, 38))
                continue
            world.fill(x, top + 1, z, x, max(old, top) + 6, z, "air")
            world.fill(x, min(old, top), z, x, top, z, COBBLE)
            world.set(x, top, z, TRAIL)
            if step > top:
                world.set(x, top + 1, z, "stone_brick_slab" if _hash(x, 7, z) < 0.5 else "cobblestone_slab")
            world.height[i, j] = top
        world.reserved |= distance < 5
        length = 0
        for a, b in zip(points, points[1:]):
            dx, dz = b[0] - a[0], b[2] - a[2]
            size = math.hypot(dx, dz)
            length += size
            if length > 24:
                length = 0
                lamp_post(world, round(b[0] - dz / size * 3), round(b[2] + dx / size * 3))


def lamp_post(world, x, z):
    y = world.ground(x, z)
    if y <= MIN_Y:
        return
    world.fill(x, y + 1, z, x, y + 5, z, "air")
    world.set(x, y + 1, z, "cobblestone_wall")
    world.fill(x, y + 2, z, x, y + 3, z, "dark_oak_fence")
    world.set(x, y + 4, z, "lantern")


# --- The waterfall ---

FALL_TOP = 104
FALL_Z = -66


def waterfall(world):
    x0, x1 = 139, 153
    # A rock face, higher and rougher at the sides
    for x in range(x0 - 9, x1 + 10):
        side = max(x0 - x, x - x1, 0)
        for z in range(-84, FALL_Z + 6):
            if world.ground(x, z) <= MIN_Y:
                continue
            rough = _hash(x // 3, 1, z // 3, 4)
            front = FALL_Z - 1 + (round(1 + side * 0.45 + 2 * rough) if side else 0)
            if z > front:
                continue
            crest = FALL_TOP + (1 + round(3 * rough) if side else 0) if side < 4 else 0
            if z < -80:
                crest = max(crest, FALL_TOP + round(4 * rough) + (z < -82))
            ground = world.ground(x, z)
            if crest > ground:
                world.fill(x, min(ground, 60), z, x, crest, z, ROCK)
                world.height[x - MIN_X, z - MIN_Z] = crest
            elif ground > FALL_TOP and side == 0:
                world.fill(x, FALL_TOP + 1, z, x, ground, z, "air")
                world.height[x - MIN_X, z - MIN_Z] = FALL_TOP
            world.fill(x, 58, z, x, min(crest or ground, FALL_TOP), z, ROCK)
    # Room for the pool in front of the face
    for x in range(x0 - 3, x1 + 4):
        for z in range(FALL_Z, -48):
            side = max(x0 - x, x - x1, 0)
            ground = world.ground(x, z)
            if side * 1.6 + 2 * _hash(x // 2, 2, z // 2, 6) > 5 or side and z < FALL_Z + 4:
                continue
            world.fill(x, 63, z, x, max(ground, 63), z, "air")
            bed = 58 if side == 0 else 60
            world.fill(x, min(ground, bed) - 1, z, x, bed, z, "sand" if z > -58 else "tuff")
            world.fill(x, bed - 1, z, x, bed - 1, z, "sandstone")
            world.fill(x, bed + 1, z, x, 62, z, "water")
            world.height[x - MIN_X, z - MIN_Z] = bed
    # Close the pool wherever its edge is lower than the water
    for x in range(x0 - 5, x1 + 6):
        for z in range(FALL_Z - 1, -44):
            for y in (60, 61, 62):
                if world.is_air(x, y, z) and any(world.get(x + dx, y, z + dz) == "water" for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    world.set(x, y, z, "mossy_cobblestone")
    # The spring basin on top, with the lip that lets the water fall. The lip is not a source, so it can't spread.
    world.where((x0 - 1, FALL_TOP - 4, -81, x1 + 1, FALL_TOP - 1, FALL_Z - 1), lambda x, y, z: (y < FALL_TOP - 2) | (z == FALL_Z - 1) | (x < x0) | (x > x1), ROCK)
    split = {143: 3, 144: 4}  # a rib of rock parts the water
    for x in range(x0, x1 + 1):
        for z in range(-80, FALL_Z):
            corner = min(x - x0, x1 - x) + (z + 80) * 0.9 < 3.5
            world.set(x, FALL_TOP, z, MOSSY_ROCK if corner else "water")
            if not corner:
                world.set(x, FALL_TOP - 1, z, "tuff")
            world.fill(x, FALL_TOP + 1, z, x, FALL_TOP + 8, z, "air")
        if x in split:
            world.fill(x, 58, FALL_Z, x, FALL_TOP + split[x] // 2, FALL_Z, ROCK)
            for y in range(62, FALL_TOP):
                if _hash(x // 2, y // 5, 1, 21) < 0.5 and world.get(x, y, FALL_Z + 1) in ("air", "water"):
                    world.set(x, y, FALL_Z + 1, MOSSY_ROCK)
            world.fill(x, FALL_TOP, FALL_Z - 2, x, FALL_TOP + split[x] // 2, FALL_Z - 1, ROCK)
            continue
        world.set(x, FALL_TOP, FALL_Z, "water[level=1]")
        world.fill(x, 63, FALL_Z, x, FALL_TOP - 1, FALL_Z, "water[level=8]")
        world.set(x, 62, FALL_Z, "water")
    for side_x in (x0 - 1, x1 + 1):
        world.fill(side_x, 58, FALL_Z, side_x, FALL_TOP + 1, FALL_Z + 1, MOSSY_ROCK)
    # Rocks in the pool, moss on the face, and smoke that passes for mist
    for x, z, r in ((138, -62, 2.6), (155, -61, 3.0), (145, -62, 1.7), (151, -57, 1.6), (141, -55, 1.4)):
        world.ellipsoid(x, 62, z, r, r * 0.9, r, MOSSY_ROCK)
        top = 62 + int(r * 0.9)
        if world.is_air(x, top + 1, z) and r > 2:
            world.fill(x - 1, top, z - 1, x + 1, top, z + 1, "mossy_cobblestone")
            world.fill(x - 1, top + 1, z - 1, x + 1, top + 1, z + 1, "mossy_cobblestone_wall")
            world.set(x, top + 1, z, "soul_campfire[lit=true]")
    view, (x, y, z) = world.region(x0 - 9, 62, -84, x1 + 9, FALL_TOP + 5, FALL_Z + 6)
    open_above = np.zeros(view.shape, bool)
    open_above[:, :-1] = (view[:, :-1] != 0) & (view[:, 1:] == 0)
    rock = np.isin(view, [world.id(b) for b in ROCK.blocks])
    view[open_above & rock & (_hash(x, y, z, 8) < 0.6)] = world.id("moss_block")
    for x in range(x0 - 7, x1 + 8):
        for z in range(-84, FALL_Z + 6):
            for y in range(64, FALL_TOP + 6):
                if world.get(x, y, z) == "moss_block" and world.is_air(x, y + 1, z) and _hash(x, y, z, 9) < 0.4:
                    world.set(x, y + 1, z, ("fern", "azalea", "short_grass", "flowering_azalea")[int(_hash(x, y, z, 10) * 4)])
    world.reserve(x0 - 8, -84, x1 + 8, -46)


# --- The gear shop ---

RED = "red_wool"
WALL = Mix({"calcite": 5, "white_concrete": 2}, 39)
WARM_GLASS = "yellow_stained_glass_pane"


# Where they are, and how they are turned: 0 points west, 4 north, 8 east
GEAR_SIGNS = ((29, 95, 6), (79, 51, 6), (85, -24, 6))


def gear_shop(world):
    cx, cz = 92, -66
    world.reserve(68, -90, 140, -26)
    for x in range(70, 121):
        for z in range(-78, -42):
            if world.ground(x, z) == GEAR_FLOOR and not (z < -75 and x > 104):
                near = abs(x - 100) < 4 or z > -56 and x > 83 or x > 102 and z > -72 or abs(x - cx) < 12 and z > -76
                if near:
                    world.set(x, GEAR_FLOOR, z, PALE_PAVING)
    l = world.local(cx, GEAR_FLOOR, cz)
    l.fill(-9, 1, -7, 9, 30, 12, "air")
    l.fill(-10, 0, -8, 10, 0, 8, "stone_bricks")
    l.fill(-8, 0, -6, 8, 0, 6, "spruce_planks")
    post, beam = "stripped_dark_oak_log[axis=y]", "dark_oak_log"
    timbered(l, -9, 1, -7, 9, 5, 7, WALL, post, beam, WARM_GLASS, sill=1, door=("south", -1, 1, 3))
    l.set(-1, 3, 7, "dark_oak_stairs[facing=west,half=top]")
    l.set(1, 3, 7, "dark_oak_stairs[facing=east,half=top]")
    timbered(l, -9, 6, -7, 9, 10, 7, WALL, post, beam, WARM_GLASS, sill=1)
    l.fill(-8, 6, -6, 8, 6, 6, "spruce_planks")
    # Dark braces across some panels
    for side in (-9, 9):
        for k in range(3):
            l.set(side, 7 + k, -3 + k if side < 0 else 3 - k, "dark_oak_planks")
    # Main roof along x, with a gable on the front
    r = world.local(cx, GEAR_FLOOR, cz, 1)
    ridge = r.gable(-7, -9, 7, 9, 11, "red_wool_stairs", RED, WALL)
    for side in (-9, 9):
        for k in range(6):
            l.set(side, 11 + k, -7 + k + 1, "dark_oak_planks")
            l.set(side, 11 + k, 7 - k - 1, "dark_oak_planks")
        l.fill(side, 11, 0, side, 17, 0, post)
        for z in (-2, 2):
            l.fill(side, 12, z, side, 13, z, WARM_GLASS)
    l.fill(-4, 6, 8, 4, 10, 8, WALL)
    for x in (-4, 4):
        l.fill(x, 6, 8, x, 11, 8, post)
    l.fill(-3, 6, 7, 3, 11, 7, "air")
    front = world.local(cx, GEAR_FLOOR, cz)
    front.gable(-4, 1, 4, 8, 12, "red_wool_stairs", RED, None)
    for k in range(6):
        l.fill(-4 + k, 11 + k, 8, 4 - k, 11 + k, 8, WALL)
    l.fill(-4, 11, 8, 4, 11, 8, "dark_oak_planks")
    for x in range(-3, 4):
        for y in range(7, 14):
            d = math.hypot(x, y - 10)
            if d < 3.4:
                l.set(x, y, 8, "dark_oak_planks" if d > 2.4 or x == 0 or y == 10 else "yellow_stained_glass")
    l.fill(-3, 6, 7, 3, 6, 7, "spruce_planks")
    # Porch: a lean-to roof on posts
    for x in range(-11, 12):
        if abs(x) > 4:
            l.set(x, 6, 8, "red_wool_stairs[facing=north]")
        l.set(x, 5, 9, RED if abs(x) < 5 else "red_wool_stairs[facing=north]")
        l.set(x, 5, 8, RED)
        if abs(x) < 5:
            l.set(x, 6, 9, "red_wool_stairs[facing=north]")
        l.set(x, 5, 10, "red_wool_stairs[facing=north]")
        l.set(x, 4, 11, "red_wool_stairs[facing=north]")
        l.set(x, 4, 10, "dark_oak_log[axis=x]")
        l.set(x, 0, 11, "stone_bricks")
    l.fill(-11, 0, 8, 11, 0, 10, "dark_oak_planks")
    for x in (-10, -5, 5, 10):
        l.fill(x, 1, 10, x, 3, 10, "dark_oak_fence")
        l.set(x, 1, 10, "stone_brick_wall")
    for x in (-7, 0, 7):
        l.set(x, 3, 10, "lantern[hanging=true]")
    for x in (-8, -7, 7, 8):
        l.set(x, 1, 8, "spruce_stairs[facing=north]")
    # Chimney
    l.fill(5, 1, -9, 7, 21, -8, "bricks")
    l.fill(5, 0, -9, 7, 1, -8, "stone_bricks")
    l.set(6, 21, -8, "air")
    chimney_smoke(l, 6, 21, -8)
    for x, z in ((5, -8), (7, -8), (6, -9), (5, -9), (7, -9), (6, -7)):
        l.set(x, 21, z, "brick_wall")
    l.set(6, 20, -7, "bricks")
    # The name on the roof of the porch
    l.set(0, 5, 11, "rex:gear_board[rotation=0]")
    # Ground floor: the tinker stands behind the counter at (0, 1, -3), see ShopRoom.java, with her workbench in the middle of it
    for x in (-5, -4, -3, -2, -1, 1, 2, 3, 4, 5):
        l.set(x, 1, -2, "spruce_slab[type=top]" if abs(x) % 5 else "stripped_dark_oak_log[axis=y]")
    l.set(0, 1, -2, "rex:gear_bench[rotation=0]")
    l.set(-4, 2, -2, "lantern")
    l.set(4, 2, -2, "potted_blue_orchid")
    l.set(-6, 1, -2, "cartography_table")
    # Behind her, her tools and plans between shelves
    l.fill(-3, 1, -6, 3, 5, -6, WALL)
    for x in (-3, 3):
        l.fill(x, 1, -6, x, 5, -6, post)
    l.fill(-2, 1, -6, 2, 1, -6, "barrel[facing=south]")
    l.set(0, 2, -5, "rex:gear_rack[rotation=0]")
    for x in (-6, -5, -4, 4, 5, 6):
        l.fill(x, 1, -6, x, 4, -6, ("bookshelf", "waxed_chiseled_copper", "spruce_planks")[x % 3])
        l.set(x, 5, -6, "spruce_slab[type=top]")
    # What is sold here, on both sides of the way in
    for x, rotation in ((-4, 15), (4, 1)):
        l.set(x, 0, 2, "chiseled_copper")
        l.set(x, 1, 2, f"rex:gear_stand[rotation={rotation}]")
    l.set(-8, 1, -5, "loom[facing=east]")
    l.set(-8, 1, 5, "fletching_table")
    l.set(-8, 1, 4, "smithing_table")
    l.set(-8, 1, -4, "stonecutter[facing=east]")
    # A corner to wait in
    l.set(-8, 1, 1, "spruce_stairs[facing=west]")
    l.set(-8, 1, 2, "barrel[facing=up]")
    l.fill(-2, 1, 0, 2, 1, 5, "cyan_carpet")
    l.fill(-1, 1, 0, 1, 1, 5, "light_blue_carpet")
    for x, z in ((-6, 0), (-3, 4), (3, 4), (5, -4), (-5, -4)):
        l.set(x, 5, z, "lantern[hanging=true]")
    # Invisible, for the faces in the talk, which the lanterns are too far away from
    for z in (-4, 2):
        l.set(0, 4, z, "light[level=15]")
    for k in range(5):
        l.fill(8, 6, 4 - k - 1, 7, 6, 4 - k, "air")
        l.fill(7, 1 + k, 3 - k, 8, 1 + k, 3 - k, "spruce_stairs[facing=north]")
        if k:
            l.fill(7, k, 3 - k, 8, k, 3 - k, "spruce_planks")
    l.fill(6, 7, -1, 6, 7, 4, "dark_oak_fence")
    l.set(7, 7, 4, "dark_oak_fence")
    l.set(8, 7, 4, "dark_oak_fence")
    # Upper floor: a workshop
    l.fill(-8, 7, -6, -8, 9, -3, "bookshelf")
    l.fill(-3, 7, -6, 2, 7, -6, "spruce_slab[type=top]")
    l.set(-3, 8, -6, "potted_fern")
    l.set(2, 8, -6, "potted_azalea_bush")
    l.fill(-4, 7, -2, 2, 7, 3, "light_blue_carpet")
    for x, z in ((-5, 0), (0, 0), (4, -4)):
        l.fill(x, 12, z, x, 17, z, "iron_chain[axis=y]")
        l.set(x, 11, z, "lantern[hanging=true]")
    l.fill(-8, 11, 0, 8, 11, 0, "dark_oak_log[axis=x]")
    for x, z in ((-5, 0), (0, 0), (4, -4)):
        l.set(x, 10, z, "lantern[hanging=true]")
        l.fill(x, 11, z, x, 11, z, "dark_oak_log[axis=x]")
        l.fill(x, 12, z, x, 17, z, "air")
    l.fill(-8, 11, -4, 8, 11, -4, "dark_oak_log[axis=x]")
    stork(world, cx, GEAR_FLOOR + ridge + 1, cz)


def stork(world, x, y, z):
    """The heron on the roof, on a nest of pale branches."""
    pale, blue = "stripped_birch_wood", Mix({"blue_concrete": 2, "light_blue_concrete": 1}, 40)
    world.fill(x - 3, y - 1, z - 1, x + 3, y - 1, z + 1, "blue_wool")
    world.tube([(x - 2, y, z, 0.8), (x + 2, y, z, 0.8)], "blue_concrete")
    # Branches to both sides
    for sx in (-1, 1):
        for points in (((2, 0, 0), (5, 2, 0), (7, 5, 1), (7, 9, 1)), ((5, 2, 0), (9, 3, -1), (11, 6, -1)), ((7, 5, 1), (10, 8, 1), (10, 11, 1)), ((7, 7, 1), (5, 10, 1), (5, 12, 0))):
            for a, b in zip(points, points[1:]):
                line(world, (x + sx * a[0], y + a[1], z + a[2]), (x + sx * b[0], y + b[1], z + b[2]), pale)
    for leg in (-1, 1):
        line(world, (x + leg, y, z), (x + leg * 0.6, y + 6, z), blue)
    world.ellipsoid(x, y + 8, z, 3.6, 2.1, 1.8, "white_concrete")
    # Folded wings, tail, neck, head and beak
    for side in (-1, 1):
        world.ellipsoid(x - 1, y + 8, z + side * 1.6, 3.2, 1.5, 0.7, "light_blue_wool")
    line(world, (x - 3, y + 8, z), (x - 7, y + 6, z), "blue_wool")
    line(world, (x - 3, y + 7, z), (x - 6, y + 5, z), "light_blue_wool")
    for a, b in (((2, 9), (4, 11)), ((4, 11), (3, 14)), ((3, 14), (4, 16))):
        line(world, (x + a[0], y + a[1], z), (x + b[0], y + b[1], z), "white_concrete")
    world.fill(x + 4, y + 16, z, x + 5, y + 17, z, "white_concrete")
    world.set(x + 4, y + 18, z, "blue_wool")
    world.set(x + 3, y + 17, z, "blue_wool")
    line(world, (x + 6, y + 16, z), (x + 9, y + 14, z), "blue_concrete")


def garden(world):
    """Two walled beds with round bushes west of the shop."""
    y = GEAR_FLOOR
    for z0, z1 in ((-75, -65), (-62, -50)):
        x0, x1 = 73, 80
        world.fill(x0, y, z0, x1, y, z1, PALE_PAVING)
        world.fill(x0 + 1, y, z0 + 1, x1 - 1, y, z1 - 1, "rooted_dirt")
        world.fill(x0 + 1, y + 1, z0 + 1, x1 - 1, y + 1, z1 - 1, Mix({"podzol": 2, "coarse_dirt": 3}, 41))
        world.walls(x0, y + 1, z0, x1, y + 1, z1, Mix({"polished_diorite": 3, "calcite": 2}, 42))
        world.where((x0, y + 2, z0, x1, y + 2, z1), lambda x, _, z: (x == x0) | (x == x1) | (z == z0) | (z == z1), "polished_diorite_slab")
        for x in (75, 78):
            for z in range(z0 + 2, z1, 4):
                world.fill(x, y + 2, z, x, y + 5, z, "oak_wood")
                leaves = "azalea_leaves[persistent=true]" if (x + z) % 3 else "flowering_azalea_leaves[persistent=true]"
                ball(world, x, y + 3, z, 1.5, "oak_leaves[persistent=true]")
                ball(world, x, y + 5.6, z, 1.3, leaves)
        for x in range(x0 + 1, x1):
            for z in range(z0 + 1, z1):
                if world.is_air(x, y + 2, z) and _hash(x, 1, z, 12) < 0.45:
                    world.set(x, y + 2, z, ("fern", "cornflower", "allium", "short_grass")[int(_hash(x, 2, z, 13) * 4)])


def signposts(world):
    """The way to the gear shop: from the plaza, out of the village and where the path turns to the hill."""
    for x, z, rotation in GEAR_SIGNS:
        world.set(x, world.ground(x, z) + 1, z, f"rex:gear_post[rotation={rotation}]")


def stall(world):
    """The market stall with crates of fruit."""
    l = world.local(110, GEAR_FLOOR, -55)
    l.fill(-5, 0, -4, 5, 0, 3, "spruce_planks")
    for x in (-5, 0, 5):
        l.fill(x, 1, -4, x, 6, -4, "stripped_dark_oak_log[axis=y]")
        l.fill(x, 1, 3, x, 3, 3, "dark_oak_fence")
    l.fill(-5, 1, -4, 5, 3, -4, "spruce_planks")
    l.fill(-5, 5, -4, 5, 5, -4, "dark_oak_log[axis=x]")
    # A lean-to roof that falls towards the front
    for x in range(-6, 7):
        for k, (y, z) in enumerate(((7, -5), (7, -4), (6, -3), (6, -2), (5, -1), (5, 0), (4, 1), (4, 2), (4, 3), (3, 4))):
            if k == 0:
                l.set(x, y, z, "blue_wool_stairs[facing=south]")
            elif k in (1, 3, 5, 7, 8):
                l.set(x, y, z, "blue_wool")
            if k in (2, 4, 6, 9):
                l.set(x, y + (k != 9) * 1, z, "blue_wool_stairs[facing=north]")
                if k != 9:
                    l.set(x, y, z, "blue_wool")
    l.fill(-5, 3, 3, 5, 3, 3, "air")
    for x in (-5, 0, 5):
        l.fill(x, 1, 3, x, 3, 3, "dark_oak_fence")
    # The counter: crates, open at the top
    for x, fruit in ((-4, "red_mushroom_block"), (-3, "melon"), (-2, "pumpkin"), (-1, "lime_wool"), (1, "melon"), (2, "orange_wool"), (3, "pumpkin"), (4, "red_mushroom_block")):
        l.set(x, 1, 2, fruit)
        l.set(x, 1, 3, "spruce_trapdoor[facing=south,open=true,half=bottom]")
    for x in (-4, -3, 3):
        l.set(x, 1, -3, "hay_block[axis=x]")
    l.set(-3, 2, -3, "pumpkin")
    l.set(3, 2, -3, "melon")
    l.set(0, 3, -3, "lantern")
    l.fill(-1, 1, -3, 1, 1, -3, "spruce_planks")
    l.fill(-1, 2, -3, 1, 2, -3, "spruce_planks")
    for x, z in ((-7, 2), (-7, 0), (7, 1)):
        l.set(x, 1, z, "composter[level=0]")
    l.set(-8, 1, 2, "spruce_planks")
    l.set(-8, 2, 2, "dark_oak_trapdoor[half=bottom,open=false,facing=north]")


def plateau_wall(world):
    """A low wall with lanterns along the edge of the plateau, open where paths arrive."""
    edge = []
    for x in range(66, 141):
        for z in range(-90, -37):
            if world.ground(x, z) not in (102, 101) or not world.is_air(x, world.ground(x, z) + 1, z):
                continue
            if any(world.ground(x + dx, z + dz) < 100 for dx in (-2, 0, 2) for dz in (-2, 0, 2)):
                edge.append((x, z))
    cells = set(edge)
    distance = np.minimum(terrain._along(terrain.PATHS["gear_shop"])[0], terrain._along(TRAILS[0])[0])
    for x, z in edge:
        # Only the outermost row
        if all((x + dx, z + dz) in cells or world.ground(x + dx, z + dz) >= 100 for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            continue
        if distance[x - MIN_X, z - MIN_Z] < 4 or 128 <= x and -40 <= z <= -28:
            continue
        y = world.ground(x, z)
        world.set(x, y, z, "stone_bricks")
        world.set(x, y + 1, z, "stone_brick_wall")
        if (x * 3 + z * 5) % 11 == 0:
            world.set(x, y + 1, z, "stone_bricks")
            world.set(x, y + 2, z, "lantern")


# --- The water wheel ---

FLUME_X, FLUME_Y = 122, 124
HUB_Y, HUB_Z, WHEEL_R = 114, -56, 12


def water_wheel(world):
    spring(world)
    flume(world)
    race(world)
    wheel(world)
    mill(world)


def spring(world):
    """A small pond between rocks, high on the hill, that feeds the flume."""
    cx, cz = FLUME_X, -127
    for x in range(cx - 8, cx + 9):
        for z in range(cz - 7, cz + 8):
            d = math.hypot((x - cx) / 1.1, z - cz) + 1.2 * _hash(x // 2, 1, z // 2, 14)
            if d > 7.5:
                continue
            ground = world.ground(x, z)
            world.fill(x, FLUME_Y + 1, z, x, max(FLUME_Y + 1, ground + 1), z, "air")
            world.fill(x, min(ground, FLUME_Y - 3), z, x, FLUME_Y - 1, z, "tuff")
            crest = FLUME_Y + (round(3 * _hash(x // 2, 2, z // 2, 15)) if z < cz + 3 else 0)
            if d > 5:
                world.fill(x, FLUME_Y, z, x, crest, z, MOSSY_ROCK)
            else:
                world.set(x, FLUME_Y, z, "water")
                crest = FLUME_Y - 1
            world.height[x - MIN_X, z - MIN_Z] = crest
    for x, z in ((cx - 3, cz - 2), (cx + 3, cz), (cx - 2, cz + 2)):
        world.set(x, FLUME_Y + 1, z, "lily_pad")
    world.reserve(cx - 8, cz - 8, cx + 8, cz + 8)


def flume(world):
    """A wooden channel on a trestle. The last block of water is not a source, so it only falls."""
    x, y = FLUME_X, FLUME_Y
    start, end = -124, -71
    for z in range(start, end + 1):
        world.fill(x - 1, y - 1, z, x + 1, y - 1, z, "spruce_planks")
        world.fill(x - 1, y, z, x + 1, y, z, "stripped_spruce_log[axis=z]")
        if z > -121:
            world.fill(x - 1, y + 1, z, x + 1, y + 1, z, "air")
        world.set(x, y, z, "water")
    world.set(x, y, end, "water[level=1]")
    world.set(x, y - 1, end, "air")
    world.fill(x, 103, end, x, y - 1, end, "water[level=8]")
    for z in range(end - 1, -118, -9):
        trestle(world, z, 1.5)
    for sx in (-2, 2):
        line(world, (x + sx, y - 2, start + 6), (x + sx, y - 2, end - 1), "stripped_oak_log[axis=z]")
    world.reserve(x - 5, -122, x + 5, end + 3)


def trestle(world, z, splay, half=2):
    """A pair of legs from the flume to the ground, with cross beams."""
    x, top = FLUME_X, FLUME_Y - 2
    feet = []
    for sx in (-1, 1):
        ground = world.ground(x + sx * half, z)
        foot = (x + sx * round(half + splay * (top - ground) / 12), ground, z)
        foot = (foot[0], min(ground, world.ground(foot[0], z)), z)
        feet.append(foot)
        line(world, (x + sx * half, top, z), foot, "stripped_oak_wood")
        world.fill(foot[0], foot[1], z, foot[0], foot[1] + 1, z, "stone_bricks")
    world.fill(x - half, top, z, x + half, top, z, "stripped_oak_log[axis=x]")
    for y in range(top - 7, max(foot[1] for foot in feet) + 2, -7):
        reach = half + splay * (top - y) / 12
        world.fill(round(x - reach), y, z, round(x + reach), y, z, "stripped_oak_log[axis=x]")


def race(world):
    """The pond under the wheel, level with the paving."""
    y = GEAR_FLOOR
    for x in range(117, 128):
        for z in range(-75, -35):
            pond = math.hypot((x - 122) / 4.0, (z + 41) / 4.6) <= 1
            channel = 120 <= x <= 124 and -73 <= z <= -42
            border = math.hypot((x - 122) / 5.3, (z + 41) / 5.9) <= 1 or 119 <= x <= 125 and -74 <= z <= -42
            if pond or channel or border:
                world.fill(x, min(world.ground(x, z), y - 3), z, x, y, z, "stone_bricks")
                world.height[x - MIN_X, z - MIN_Z] = y
            if pond or channel:
                world.fill(x, y - 1, z, x, y, z, "water")
    for x, z in ((120, -40), (124, -39)):
        world.set(x, y + 1, z, "lily_pad")


def wheel(world):
    # A broad rim with paddles, on spokes in the middle
    world.where((FLUME_X - 2, HUB_Y - WHEEL_R, HUB_Z - WHEEL_R, FLUME_X + 2, HUB_Y + WHEEL_R, HUB_Z + WHEEL_R),
                lambda x, y, z: np.abs(np.hypot(y - HUB_Y, z - HUB_Z) - WHEEL_R + 1.6) <= np.where(np.abs(x - FLUME_X) == 2, 0.75, 0.5),
                lambda x, y, z: np.where(np.abs(x - FLUME_X) == 2, world.id("spruce_wood"), world.id("spruce_planks")))
    for k in range(16):
        angle = k * math.tau / 16 + math.tau / 32
        cos, sin = math.cos(angle), math.sin(angle)
        for r in (WHEEL_R - 1, WHEEL_R, WHEEL_R + 0.7):
            y, z = round(HUB_Y + sin * r), round(HUB_Z + cos * r)
            world.fill(FLUME_X - 2, y, z, FLUME_X + 2, y, z, "stripped_oak_wood")
    for k in range(8):
        angle = k * math.tau / 8
        y, z = HUB_Y + math.sin(angle) * (WHEEL_R - 2), HUB_Z + math.cos(angle) * (WHEEL_R - 2)
        line(world, (FLUME_X, HUB_Y, HUB_Z), (FLUME_X, y, z), "stripped_oak_wood")
        line(world, (FLUME_X + 1, HUB_Y, HUB_Z), (FLUME_X + 1, y, z), "stripped_oak_wood")
    world.where((FLUME_X - 2, HUB_Y - 2, HUB_Z - 2, FLUME_X + 2, HUB_Y + 2, HUB_Z + 2), lambda x, y, z: np.hypot(y - HUB_Y, z - HUB_Z) <= 1.6, "dark_oak_planks")
    world.fill(FLUME_X - 6, HUB_Y, HUB_Z, FLUME_X + 7, HUB_Y, HUB_Z, "stripped_dark_oak_log[axis=x]")
    # The frame that carries the axle on the open side
    x = FLUME_X - 4
    for side in (-1, 1):
        line(world, (x, HUB_Y, HUB_Z + side), (x, GEAR_FLOOR + 1, HUB_Z + side * 6), "stripped_oak_wood")
    world.fill(x, GEAR_FLOOR + 5, HUB_Z - 3, x, GEAR_FLOOR + 5, HUB_Z + 3, "stripped_oak_log[axis=z]")


def mill(world):
    """The mill house beside the wheel, half on the plateau and half on stilts above the river."""
    y = GEAR_FLOOR
    x0, z0, x1, z1 = 127, -63, 136, -51
    # Stilts and a deck around it
    for x in range(x0 - 1, x1 + 5):
        for z in range(z0 - 2, z1 + 5):
            if world.ground(x, z) < y:
                world.set(x, y, z, "spruce_planks")
                world.set(x, y - 1, z, "stripped_spruce_log[axis=x]" if (z - z0) % 4 == 2 else "air" if world.is_air(x, y - 1, z) else world.get(x, y - 1, z))
            else:
                world.set(x, y, z, "spruce_planks")
            world.height[x - MIN_X, z - MIN_Z] = max(world.ground(x, z), MIN_Y)
    for x in (128, 132, 136, 140):
        for z in (-65, -59, -53, -47):
            ground = world.ground(x, z)
            if ground < y - 1:
                world.fill(x, min(ground, y - 2), z, x, y - 1, z, "stripped_oak_wood")
                for dx, dz in ((1, 0), (-1, 0)):
                    for k in range(1, 3):
                        if world.is_air(x + dx * k, y - 5 + k, z):
                            world.set(x + dx * k, y - 5 + k, z, "spruce_planks")
    for x in range(x0 - 1, x1 + 5):
        for z in (z0 - 2, z1 + 4):
            if world.ground(x, z) < y - 1:
                world.set(x, y + 1, z, "spruce_fence")
    for z in range(z0 - 2, z1 + 5):
        world.set(x1 + 4, y + 1, z, "spruce_fence")
    for z in (z0 - 2, -57, z1 + 4):
        world.set(x1 + 4, y + 2, z, "lantern")
    l = world.local(x0, y, z0)
    w, d = x1 - x0, z1 - z0
    l.fill(0, 1, 0, w, 16, d, "air")
    timbered(l, 0, 1, 0, w, 5, d, "spruce_planks", "stripped_dark_oak_log[axis=y]", "dark_oak_log", WARM_GLASS, sill=1, spacing=3, door=("south", 4, 5, 3))
    timbered(l, 0, 6, 0, w, 10, d, Mix({"stripped_oak_wood": 3, "oak_planks": 2}, 45), "stripped_dark_oak_log[axis=y]", "dark_oak_log", WARM_GLASS, sill=1, spacing=3)
    l.gable(0, 0, w, d, 11, "dark_oak_stairs", "dark_oak_planks", Mix({"stripped_oak_wood": 3, "oak_planks": 2}, 45))
    for z in (0, d):
        l.fill(4, 12, z, 5, 13, z, WARM_GLASS)
    l.fill(1, 10, 3, w - 1, 10, 3, "dark_oak_log[axis=x]")
    l.fill(1, 10, 9, w - 1, 10, 9, "dark_oak_log[axis=x]")
    # The works: the axle ends in a gear that turns a millstone
    gx = 2
    world.where((x0 + gx, HUB_Y - 3, HUB_Z - 3, x0 + gx, HUB_Y + 3, HUB_Z + 3), lambda x, yy, z: np.hypot(yy - HUB_Y, z - HUB_Z) <= 3.2, "spruce_planks", only="air")
    world.fill(x0, HUB_Y, HUB_Z, x0 + 4, HUB_Y, HUB_Z, "stripped_dark_oak_log[axis=x]")
    world.fill(x0 + 5, y + 3, HUB_Z, x0 + 5, HUB_Y, HUB_Z, "stripped_dark_oak_log[axis=y]")
    world.cylinder(x0 + 5, HUB_Z, y + 1, y + 1, 1.6, "smooth_stone")
    world.cylinder(x0 + 5, HUB_Z, y + 2, y + 2, 1.6, "polished_andesite")
    for x, z in ((8, 1), (8, 2), (7, 1), (8, 10)):
        l.set(x, 1, z, "hay_block")
    l.set(8, 2, 1, "hay_block")
    for x, z in ((3, 3), (3, 9), (7, 3), (7, 9)):
        l.set(x, 9, z, "lantern[hanging=true]")
    world.reserve(x0 - 2, z0 - 3, x1 + 5, z1 + 5)


def stair_tower(world):
    """Winding stairs in a wooden frame from the river up to the plateau."""
    cx, cz, foot, top = 137, -34, 63, 102
    world.fill(cx - 5, foot + 1, cz - 5, cx + 5, top + 6, cz + 5, "air")
    for x in range(cx - 5, cx + 6):
        for z in range(cz - 5, cz + 6):
            ground = world.ground(x, z)
            if ground < foot:
                world.fill(x, ground, z, x, foot, z, "stone_bricks")
            world.set(x, foot, z, Mix({"stone_bricks": 3, "mossy_stone_bricks": 2, "cobblestone": 2}, 46))
            world.height[x - MIN_X, z - MIN_Z] = foot
    world.fill(cx, foot + 1, cz, cx, top + 5, cz, "stripped_spruce_log[axis=y]")
    pitch = 6.0
    # The climb ends in the west, where the bridge starts
    last = top - foot
    for x in range(cx - 4, cx + 5):
        for z in range(cz - 4, cz + 5):
            d = math.hypot(x - cx, z - cz)
            if d < 0.9 or d > 4.4:
                continue
            around = (math.atan2(z - cz, x - cx) - math.pi) / math.tau % 1.0
            height = last - pitch * (1 - around) if around else last
            while height > 0:
                step = math.floor(height * 2 + 0.5) / 2
                y = foot + math.floor(step)
                if step > 0:
                    if d > 3.7:
                        world.set(x, y + (step % 1 > 0), z, "spruce_planks")
                        world.set(x, y + (step % 1 > 0) + 1, z, "spruce_fence")
                    elif step % 1:
                        world.set(x, y + 1, z, "spruce_slab[type=bottom]")
                    else:
                        world.set(x, y, z, "spruce_slab[type=top]")
                height -= pitch
    for sx in (-4, 4):
        for sz in (-4, 4):
            world.fill(cx + sx, foot + 1, cz + sz, cx + sx, top + 5, cz + sz, "stripped_oak_wood")
    for y in range(foot + 9, top, 9):
        for s in (-4, 4):
            world.where((cx - 4, y, cz + s, cx + 4, y, cz + s), lambda x, _, z: np.True_, "stripped_oak_log[axis=x]", only="air")
            world.where((cx + s, y, cz - 4, cx + s, y, cz + 4), lambda x, _, z: np.True_, "stripped_oak_log[axis=z]", only="air")
            world.set(cx + s, y + 1, cz + 4, "stripped_oak_wood")
        world.set(cx, y - 2, cz, "ochre_froglight")
    # The way in from the river, a roof, and the bridge
    for z in range(cz - 1, cz + 2):
        world.fill(cx + 4, foot + 1, z, cx + 5, foot + 3, z, "air")
    for k in range(5):
        world.where((cx - 5 + k, top + 6 + k, cz - 5 + k, cx + 5 - k, top + 6 + k, cz + 5 - k), lambda x, y, z: np.maximum(abs(x - cx), abs(z - cz)) >= 4 - k, "dark_oak_planks")
    world.set(cx, top + 5, cz, "ochre_froglight")
    for x in range(cx - 12, cx - 3):
        for z in range(cz - 2, cz + 3):
            if world.ground(x, z) > top:
                world.fill(x, top + 1, z, x, top + 5, z, "air")
            world.fill(x, top + 1, z, x, top + 3, z, "air")
            world.set(x, top, z, "spruce_planks")
            if abs(z - cz) == 2 and world.ground(x, z) < top - 1:
                world.set(x, top + 1, z, "spruce_fence")
    for x in (cx - 6, cx - 9):
        for z in (cz - 2, cz + 2):
            ground = world.ground(x, z)
            if ground < top - 1:
                world.fill(x, ground, z, x, top - 1, z, "stripped_oak_wood")
    world.reserve(cx - 13, cz - 6, cx + 6, cz + 6)


# --- The broken bridge ---

def pillar(world, cx, cz, half, top, seed):
    """A stepped tower of rock whose blocks jut out here and there."""
    base = min(world.ground(x, z) for x in range(cx - 10, cx + 11, 4) for z in range(cz - 10, cz + 11, 4) if world.ground(x, z) > MIN_Y) - 3
    strata = Mix({"deepslate": 5, "tuff": 4, "cobbled_deepslate": 2, "andesite": 2}, seed)
    for sx, sz, share, rise in ((0, 0, 1.0, 1.0), (0.5, 0.4, 0.72, 0.8), (-0.5, 0.3, 0.68, 0.66), (0.35, -0.5, 0.7, 0.72), (-0.4, -0.4, 0.75, 0.86), (0.1, 0.7, 0.55, 0.5), (-0.75, -0.05, 0.5, 0.4), (0.8, -0.1, 0.5, 0.45)):
        height = base + (top - base) * rise
        x0, z0, size = cx + sx * half, cz + sz * half, half * share

        def test(x, y, z, x0=x0, z0=z0, size=size, height=height):
            t = (y - base) / max(1, height - base)
            # Narrower in steps, with a ledge under the top
            step = np.floor(t * 6) / 6
            reach = size * (1.12 - 0.42 * step) + 1.6 * (_hash(x // 5, y // 9, z // 5, seed) - 0.5)
            u, v = np.abs(x - x0), np.abs(z - z0)
            return (np.maximum(u, v) <= reach) & (u + v <= reach * 1.62) & (y <= height)

        world.where((x0 - size - 4, base, z0 - size - 4, x0 + size + 4, height, z0 + size + 4), test, lambda x, y, z: world.ids(strata, x // 4, y // 3, z // 4))
    # Grass on every ledge, and a tree on top
    view, (x, y, z) = world.region(cx - half - 12, base + 12, cz - half - 12, cx + half + 12, top + 1, cz + half + 12)
    ledge = np.zeros(view.shape, bool)
    ledge[:, :-1] = (view[:, :-1] != 0) & (view[:, 1:] == 0)
    rock = np.isin(view, [world.id(b) for b in strata.blocks])
    grown = _hash(x // 3, y, z // 3, seed) < 0.75
    view[ledge & rock & grown] = world.id("grass_block")
    for i, j, k in np.argwhere(ledge & rock & grown):
        roll = _hash(x[i, j, k], y[i, j, k], z[i, j, k], seed + 1)
        if roll < 0.3:
            world.set(x[i, j, k], y[i, j, k] + 1, z[i, j, k], ("short_grass", "fern", "azalea")[int(roll * 10)])
    terrain.tree(world, cx - 1, top + 1, cz + 1, seed, 9)
    terrain.tree(world, cx + 3, top + 1, cz - 3, seed + 1, 6)
    world.reserve(cx - half - 4, cz - half - 4, cx + half + 4, cz + half + 4)


def heavy_chain(world, a, b, sag):
    """Links as thick as a player, turned in alternation."""
    length = math.dist(a, b)
    steps = int(length)
    for k in range(steps + 1):
        t = k / steps
        x, y, z = (a[i] + (b[i] - a[i]) * t for i in range(3))
        y -= sag * 4 * t * (1 - t)
        if k // 2 % 2:
            world.fill(round(x), round(y), round(z), round(x), round(y) + 1, round(z), "polished_deepslate")
        else:
            world.fill(round(x), round(y), round(z), round(x), round(y), round(z) + 1, "polished_blackstone")


def broken_bridge(world):
    west, east, z, deck = 42, 96, -146, 160
    pillar(world, west, z, 9.5, 184, 61)
    pillar(world, east, z, 9.5, 178, 71)
    for start, end, lean in ((west + 5, west + 26, -1), (east - 5, east - 23, -2)):
        way = 1 if end > start else -1
        length = abs(end - start)
        for k in range(length + 1):
            x = start + way * k
            t = k / length
            y = round(deck + lean * t * t * 2)
            thick = 2 + round(11 * (1 - t) ** 2.2)
            for dz in range(-4, 5):
                # The broken end is ragged
                if k > length - 5 * _hash(dz, 1, start, 16):
                    continue
                world.fill(x, y - thick, z + dz, x, y, z + dz, RUIN)
                world.fill(x, y + 1, z + dz, x, y + 4, z + dz, "air")
                if abs(dz) == 4:
                    world.set(x, y + 1, z + dz, "stone_bricks" if k % 5 == 0 else "stone_brick_wall")
                    if k % 5 == 0:
                        world.set(x, y + 2, z + dz, "mossy_stone_brick_slab")
                elif _hash(x, 3, dz, 17) < 0.12:
                    world.set(x, y + 1, z + dz, "moss_carpet")
        for side in (-5, 4):
            heavy_chain(world, (start + way * 1, deck + 14, z + side), (end - way * 2, deck + lean * 2 + 1, z + side), 2.0)


# --- The forge ---

GREEN = "dark_prismarine"


def forge(world):
    l = world.local(-6, FORGE_FLOOR, -126, 1)  # its front looks west, to the path
    world.reserve(-28, -142, 14, -108)
    yard = Mix({"cobblestone": 4, "andesite": 2, "stone_bricks": 2, "gravel": 1, "mossy_cobblestone": 1}, 47)
    for x in range(-27, 13):
        for z in range(-140, -110):
            d = math.hypot((x + 8) / 19, (z + 126) / 14) + 0.15 * _hash(x, 1, z, 20)
            if d < 1 and world.ground(x, z) == FORGE_FLOOR:
                world.set(x, FORGE_FLOOR, z, yard)
    stone = Mix({"cobblestone": 4, "stone": 2, "andesite": 2, "mossy_cobblestone": 1, "stone_bricks": 2}, 48)
    infill = Mix({"calcite": 5, "smooth_sandstone": 1}, 49)
    post, beam = "stripped_dark_oak_log[axis=y]", "dark_oak_log"
    l.fill(-6, 1, -8, 6, 34, 8, "air")
    # Stone below, and a timber floor above that juts out at the front and back
    l.walls(-6, 1, -8, 6, 5, 8, stone)
    l.fill(-6, 0, -8, 6, 0, 8, "polished_andesite")
    l.fill(-1, 1, 8, 1, 3, 8, "air")
    l.set(-1, 3, 8, "cobblestone_stairs[facing=west,half=top]")
    l.set(1, 3, 8, "cobblestone_stairs[facing=east,half=top]")
    for x in (-4, 4):
        l.fill(x, 2, 8, x, 3, 8, "iron_bars")
        l.fill(x, 2, -8, x, 3, -8, "iron_bars")
    for z in (-4, 0, 4):
        l.fill(-6, 2, z, -6, 3, z, "yellow_stained_glass")
    l.fill(-7, 6, -10, 7, 6, 10, "spruce_planks")
    l.walls(-7, 6, -10, 7, 6, 10, "dark_oak_planks")
    for x in range(-6, 7, 3):
        for z, facing in ((9, "south"), (-9, "north")):
            l.set(x, 5, z, f"dark_oak_stairs[facing={'north' if facing == 'south' else 'south'},half=top]")
    for x in (-5, -2, 2, 5):
        l.set(x, 5, 10, "lantern[hanging=true]")
    # A steep roof: two up for one in
    layers = 9
    for k in range(layers):
        for side in (-1, 1):
            x = side * (8 - k)
            facing = "east" if side < 0 else "west"
            for z in range(-11, 12):
                l.set(x, 7 + 2 * k, z, GREEN)
                l.set(x, 8 + 2 * k, z, f"dark_prismarine_stairs[facing={facing}]")
        for z in (-10, 10):
            wide = 7 - k
            if wide >= 0:
                l.fill(-wide, 7 + 2 * k, z, wide, 8 + 2 * k, z, infill)
    l.fill(0, 23, -11, 0, 24, 11, GREEN)
    l.fill(0, 25, -11, 0, 25, 11, "dark_prismarine_slab")
    for z in (-10, 10):
        # The frame of the gable, with a lattice window
        l.fill(0, 7, z, 0, 22, z, post)
        for y, wide in ((7, 7), (12, 5), (17, 3)):
            l.fill(-wide + 1, y, z, wide - 1, y, z, beam + "[axis=x]")
        for side in (-1, 1):
            for k in range(4):
                l.set(side * (5 - k), 8 + k, z, "dark_oak_planks")
        l.fill(-1, 13, z, 1, 16, z, "yellow_stained_glass")
        l.fill(-2, 13, z, -2, 16, z, post)
        l.fill(2, 13, z, 2, 16, z, post)
        l.fill(0, 13, z, 0, 16, z, "yellow_stained_glass")
    for z in (-11, 11):
        l.fill(0, 26, z, 0, 27, z, "dark_oak_fence")
    # Inside: hearth, anvils, tools and a loft
    l.fill(3, 1, -7, 5, 5, -5, "bricks")
    l.fill(4, 1, -5, 4, 2, -5, "iron_bars")
    l.fill(3, 1, -5, 3, 2, -5, "bricks")
    l.set(4, 1, -6, "magma_block")
    l.set(4, 2, -6, "air")
    l.set(4, 1, -4, "polished_blackstone_slab")
    l.fill(-5, 1, -7, -2, 1, -7, "spruce_slab[type=top]")
    l.set(-1, 1, -7, "crafting_table")
    l.set(0, 1, -7, "smithing_table")
    l.set(-5, 1, -5, "grindstone[face=floor,facing=east]")
    l.set(1, 1, -2, "anvil[facing=north]")
    l.set(-2, 1, 0, "chipped_anvil[facing=east]")
    l.set(-5, 1, 5, "water_cauldron[level=3]")
    l.fill(5, 1, 3, 5, 3, 6, "bookshelf")
    l.set(5, 1, 1, "stonecutter[facing=west]")
    for x, z in ((-3, 3), (3, 3), (-3, -4), (2, -3)):
        l.set(x, 5, z, "lantern[hanging=true]")
    l.set(-3, 5, -4, "lantern[hanging=true]")
    l.fill(-6, 7, -4, -6, 8, -4, "spruce_planks")
    for z in (-6, 0, 6):
        l.set(0, 21, z, "iron_chain[axis=y]")
        l.set(0, 22, z, "dark_oak_planks")
        l.set(0, 20, z, "lantern[hanging=true]")
    # Chimney at the side, wide at the foot
    l.fill(7, 1, -7, 9, 8, -3, stone)
    l.fill(7, 9, -6, 9, 27, -4, Mix({"cobblestone": 3, "bricks": 2, "stone_bricks": 2}, 50))
    l.set(8, 27, -5, "campfire[lit=true,signal_fire=false]")
    for x, z in ((7, -6), (8, -6), (9, -6), (7, -5), (9, -5), (7, -4), (8, -4), (9, -4)):
        l.set(x, 27, z, "cobblestone_wall")
    # The open smithy at the other side
    for x, z in ((-13, -7), (-13, 5)):
        l.fill(x, 1, z, x, 4, z, post)
    for x in range(-14, -6):
        for z in range(-8, 7):
            y = 6 if x > -9 else 5
            l.set(x, y, z, "spruce_slab[type=bottom]" if x in (-14, -13, -8, -7) and y == 6 else "spruce_planks" if y == 5 and x > -12 else "spruce_slab[type=bottom]")
    l.fill(-13, 4, -7, -13, 4, 5, "dark_oak_log[axis=z]")
    l.set(-10, 4, 4, "air")
    l.fill(-12, 1, -7, -9, 3, -6, "stone_bricks")
    l.fill(-11, 1, -6, -10, 2, -6, "iron_bars")
    l.fill(-11, 1, -7, -10, 1, -7, "magma_block")
    l.fill(-11, 2, -7, -10, 2, -7, "orange_stained_glass")
    l.fill(-11, 4, -7, -10, 8, -7, "cobblestone_wall")
    l.set(-11, 1, -2, "anvil[facing=east]")
    l.set(-9, 1, 2, "smithing_table")
    l.set(-8, 1, 2, "grindstone[face=floor,facing=south]")
    l.set(-12, 1, 1, "water_cauldron[level=3]")
    l.set(-10, 4, -1, "lantern[hanging=true]")
    # Round shields hang from a long beam beside the entrance
    zb = 12
    l.fill(3, 1, zb, 3, 7, zb, post)
    l.fill(20, 1, zb, 20, 7, zb, post)
    l.fill(1, 7, zb, 22, 7, zb, "dark_oak_log[axis=x]")
    for x in range(2, 22):
        l.set(x, 8, zb, "dark_prismarine_slab")
    for k, (rim, face) in enumerate((("dark_oak_planks", "red_terracotta"), ("spruce_planks", "cyan_terracotta"), ("polished_deepslate", "yellow_terracotta"), ("dark_oak_planks", "green_terracotta"))):
        cx = 6 + k * 4
        for dx in range(-1, 2):
            for dy in range(-1, 2):
                l.set(cx + dx, 4 + dy, zb, "polished_andesite" if not dx and not dy else face if not dx or not dy else rim)
        l.set(cx, 6, zb, "iron_chain[axis=y]")
    # Firewood and stones in the yard
    l.fill(9, 1, 2, 11, 1, 5, "spruce_log[axis=z]")
    l.fill(9, 2, 3, 10, 2, 5, "spruce_log[axis=z]")
    for x, z in ((-6, 13), (6, 15), (-14, 12)):
        px, _, pz = l.at(x, 0, z)
        lamp_post(world, px, pz)


# --- The petrified hand ---

def hand(world):
    cx, cz, y = -52, -160, 82
    world.reserve(cx - 22, cz - 18, cx + 22, cz + 18)

    def stone(points):
        world.tube(points, lambda a, b, c: world.ids(PETRIFIED, a // 3, b // 3, c // 3), square=True)

    # Forearm, wrist and a palm that opens to the sky
    stone([(cx, y - 4, cz, 7), (cx, y + 4, cz, 5.4), (cx, y + 9, cz, 4.6)])
    world.where((cx - 12, y + 8, cz - 10, cx + 12, y + 17, cz + 10),
                lambda a, b, c: (np.abs(a - cx) + 0.35 * np.abs(c - cz) <= 5.0 + (b - y - 8) * 0.85) & (np.abs(c - cz) <= 4.2 + (b - y - 8) * 0.35)
                & (b - y <= 13 + 0.05 * (a - cx) ** 2 + 0.10 * np.maximum(0, cz - c) ** 2 * 0.6), lambda a, b, c: world.ids(PETRIFIED, a // 3, b // 3, c // 3))
    # Four fingers along the back, each bent forward, and the thumb at the side
    for dx, length, lean in ((-9.5, 0.86, -2.5), (-3.8, 1.05, -0.8), (2.2, 1.1, 0.8), (8, 0.95, 2.4)):
        x = cx + dx
        stone([(x, y + 13, cz - 4, 2.4), (x + lean, y + 13 + 8 * length, cz - 8, 2.1), (x + lean * 1.3, y + 13 + 14 * length, cz - 6, 1.7), (x + lean * 1.1, y + 13 + 18 * length, cz - 1.5, 1.2)])
    stone([(cx + 9, y + 13, cz + 3, 2.3), (cx + 14, y + 18, cz + 4, 2.0), (cx + 15, y + 23, cz + 3, 1.6), (cx + 12.5, y + 27, cz + 2, 1.1)])
    # Cracks with moss, and spikes that lean away from the hand
    view, (a, b, c) = world.region(cx - 20, y + 1, cz - 14, cx + 20, y + 34, cz + 10)
    view[(view != 0) & (_hash(a // 2, b // 2, c // 2, 23) < 0.05)] = world.id("mossy_cobblestone")
    rng = np.random.default_rng(24)
    for k in range(46):
        angle = k * 2.399
        reach = 10 + 11 * math.sqrt((k + 1) / 46)
        x, z = cx + math.cos(angle) * reach * 1.12, cz + math.sin(angle) * reach * 0.8
        if not world.inside(x, y, z) or world.ground(x, z) <= MIN_Y or abs(x - cx + 4) < 4 and z > cz:
            continue
        base = world.ground(x, z)
        tall = rng.uniform(4, 13) * (1.1 if reach < 17 else 0.8)
        out = rng.uniform(0.15, 0.45) * tall
        world.tube([(x, base - 2, z, tall * 0.16 + 0.4), (x + math.cos(angle) * out * 0.5, base + tall * 0.5, z + math.sin(angle) * out * 0.5, tall * 0.11 + 0.2), (x + math.cos(angle) * out, base + tall, z + math.sin(angle) * out, 0.3)],
                   Mix({"stone": 3, "andesite": 3, "tuff": 2, "calcite": 0.4}, k))
    ground = Mix({"tuff": 3, "gravel": 1, "coarse_dirt": 2, "stone": 2}, 25)
    for x in range(cx - 20, cx + 21):
        for z in range(cz - 16, cz + 17):
            if world.inside(x, y, z) and world.ground(x, z) > MIN_Y and world.get(x, world.ground(x, z), z) == "grass_block" and math.hypot((x - cx) / 19, (z - cz) / 14) + 0.3 * _hash(x // 2, 1, z // 2, 26) < 1.05:
                world.set(x, world.ground(x, z), z, ground)


# --- Ruins ---

def column(world, x, z, height, seed):
    """A round column that may have lost its top."""
    y = world.ground(x, z)
    if y <= MIN_Y:
        return
    world.fill(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1, RUIN)
    for k in range(2, height + 1):
        for dx, dz in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
            if k < height - 2 * _hash(x + dx, seed, z + dz, 27):
                world.set(x + dx, y + k, z + dz, RUIN)
    if height >= 10:
        world.fill(x - 1, y + height, z - 1, x + 1, y + height, z + 1, "chiseled_stone_bricks")


def arch(world, x, z, half, height, along_x=True, thick=2, broken=1.0):
    """A stone arch over a way; broken below 1 leaves out the end of the curve."""
    y = min(world.ground(x - half, z), world.ground(x + half, z)) if along_x else min(world.ground(x, z - half), world.ground(x, z + half))
    straight = height - half

    def test(a, b, c):
        u, v = (a - x, c - z) if along_x else (c - z, a - x)
        d = np.where(b - y > straight, np.hypot(u, b - y - straight), np.abs(u))
        whole = (u < half * (2 * broken - 1)) | (b - y < straight - 3 + 3 * _hash(u, b, 0, 28))
        return (d <= half + 2.4) & (d > half - 0.4) & (np.abs(v) <= thick) & whole

    reach = half + 3
    world.where((x - reach, y - 3, z - reach, x + reach, y + height + 3, z + reach), test, RUIN)


def ruins(world):
    # A round temple above the forge
    cx, cz = 10, -166
    for x in range(cx - 13, cx + 14):
        for z in range(cz - 13, cz + 14):
            if world.ground(x, z) <= MIN_Y:
                continue
            d = math.hypot(x - cx, z - cz)
            if d < 12.5 and _hash(x, 1, z, 29) < 1.15 - d / 26:
                world.set(x, world.ground(x, z), z, Mix({"stone_bricks": 4, "mossy_stone_bricks": 3, "cracked_stone_bricks": 2, "moss_block": 1}, 51) if d > 4 else "polished_andesite")
    for k in range(10):
        angle = k * math.tau / 10 + 0.3
        column(world, round(cx + 10.5 * math.cos(angle)), round(cz + 10.5 * math.sin(angle)), (12, 7, 12, 12, 4, 9, 12, 5, 12, 12)[k], k)
    for k in (2, 8):
        # Two pairs still carry their beam
        a, b = k * math.tau / 10 + 0.3, (k + 1) * math.tau / 10 + 0.3
        y = world.ground(cx, cz) + 13
        world.tube([(cx + 10.5 * math.cos(a), y, cz + 10.5 * math.sin(a), 1), (cx + 10.5 * math.cos(b), y, cz + 10.5 * math.sin(b), 1)], RUIN, square=True)
    y = world.ground(cx, cz)
    world.cylinder(cx, cz, y + 1, y + 1, 3.3, "polished_andesite")
    world.cylinder(cx, cz, y + 2, y + 2, 1.8, "chiseled_stone_bricks")
    world.fill(cx, y + 3, cz, cx, y + 3, cz, "verdant_froglight")
    world.reserve(cx - 14, cz - 14, cx + 14, cz + 14)
    # Gates over the trails, and arches out in the open
    arch(world, 62, -66, 4, 8, along_x=False)
    arch(world, 12, -124, 4, 8, along_x=True)
    arch(world, 104, -108, 9, 16, along_x=True, thick=2, broken=0.8)
    arch(world, 20, -140, 7, 13, along_x=False, broken=0.7)
    world.reserve(92, -112, 116, -104)
    # Broken walls on the terraces
    for x, z, length, height, along_x in ((84, -104, 14, 5, True), (84, -104, 9, 7, False), (-34, -172, 12, 5, True), (-28, -160, 8, 4, False), (30, -168, 10, 6, False), (56, -90, 8, 4, True), (110, -128, 12, 5, True)):
        for k in range(length):
            px, pz = (x + k, z) if along_x else (x, z + k)
            ground = world.ground(px, pz)
            if ground <= MIN_Y or world.reserved[px - MIN_X, pz - MIN_Z]:
                continue
            up = round(height * (0.35 + 0.65 * _hash(k // 2, x, z, 30)))
            world.fill(px, ground - 1, pz, px, ground + up, pz, RUIN)
            if k % 4 == 2 and up > 3:
                world.fill(px, ground + 2, pz, px, ground + 3, pz, "air")
        world.reserve(x - 1, z - 1, x + (length if along_x else 1), z + (1 if along_x else length))
    for k in range(6):
        x, z = 96 + k * 5, -112 - (k * 7) % 11
        column(world, x, z, 3 + k % 4, k + 40)
        world.reserve(x - 2, z - 2, x + 2, z + 2)


def bury_grass(world):
    """Grass under other blocks turns to dirt in the game sooner or later, so it starts as dirt."""
    plants = ("air", "short_grass", "fern", "azalea", "flowering_azalea", "cornflower", "allium", "moss_carpet", "lantern")
    covered = np.array([block.split("[")[0] not in plants and not block.endswith(("_fence", "_wall", "_slab")) for block in world.palette])
    view, grass = world.a[:, :, :-30 - MIN_Z], world.id("grass_block")
    mask = (view[:, :-1] == grass) & covered[view[:, 1:]]
    view[:, :-1][mask] = world.id("dirt")
