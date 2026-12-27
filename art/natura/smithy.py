"""The blacksmith's house: warm timber and copper between the World Tree and the east gate of the town, beside the road.

The numbers that the mod needs are in Smithy.java: where the smith stands, and the room. The smith faces south, to the
door. In front of them are the anvil and then nothing, up to the beams, as players and the camera move there. The signs
and fittings that start with rex: are meshes from ../smithy.
"""
import numpy as np

from town import BASE, PAVING
from voxels import Mix

FLOOR = 67  # the y in which people stand
X, SMITH = -49, 42  # the middle of the house, and the z of the smith
WEST, EAST, NORTH, SOUTH = X - 6, X + 6, 37, 51  # the outer walls
EAVES = FLOOR + 7
LOTS = [(-62, 33, -40, 61)]

STONE = Mix({"stone_bricks": 6, "cobblestone": 2, "andesite": 1, "cracked_stone_bricks": 1}, 61)
CLAY = Mix({"packed_mud": 5, "mud_bricks": 3}, 62)
CHIMNEY = Mix({"bricks": 6, "granite": 1, "stone_bricks": 1}, 63)
COPPER = "waxed_cut_copper"
BEAM = "stripped_dark_oak_log"
POST = "dark_oak_log[axis=y]"


def build(w):
    ground(w)
    walls(w)
    roof(w)
    front(w)
    hearth(w)
    room(w)
    yard(w)
    logs(w)
    road(w)


def ground(w):
    """Clears the plants, and paves the way from the road to the door."""
    w.fill(-62, FLOOR, 34, -41, FLOOR + 24, 57, "air")
    w.foundation(WEST, NORTH - 1, EAST + 1, SOUTH, FLOOR - 1, BASE)
    w.fill(WEST, FLOOR - 2, NORTH, EAST, FLOOR - 2, SOUTH, BASE)

    def paved(x, _, z):
        door = (np.abs(x - X) < 3.6) & (z > SOUTH) & (z < 56)
        way = (np.abs(z - 54) < 2.3) & (x > -61) & (x < X + 3)
        yard_ = (x > -62) & (x < WEST) & (z > 36) & (z < 53)
        return door | way | yard_
    w.where((-62, FLOOR - 1, 36, -41, FLOOR - 1, 57), paved, PAVING, only="solid")


def walls(w):
    y = FLOOR
    w.walls(WEST, y, NORTH, EAST, y + 1, SOUTH, STONE)
    w.walls(WEST, y + 2, NORTH, EAST, EAVES - 1, SOUTH, CLAY)
    for x in (WEST, EAST):
        for z in (NORTH, 42, 47, SOUTH):
            w.fill(x, y, z, x, EAVES - 1, z, POST)
        for level in (y + 2, EAVES - 1):
            w.fill(x, level, NORTH + 1, x, level, SOUTH - 1, BEAM + "[axis=z]")
    for level in (y + 2, EAVES - 1):
        w.fill(WEST + 1, level, NORTH, EAST - 1, level, NORTH, BEAM + "[axis=x]")
    # Windows: warm glass to the east, and to the west an opening with bars through which the road sees the forge
    for z0, z1 in ((43, 46), (48, 50)):
        w.fill(EAST, y + 3, z0, EAST, y + 5, z1, "orange_stained_glass_pane")
        w.fill(EAST + 1, y + 2, z0, EAST + 1, y + 2, z1, "dark_oak_trapdoor[facing=east,half=top,open=false]")
    w.fill(WEST, y + 2, 43, WEST, y + 5, 46, "iron_bars")
    w.fill(WEST, y + 2, 43, WEST, y + 2, 46, "stone_brick_slab[type=bottom]")
    w.fill(WEST, y + 3, 48, WEST, y + 5, 50, "orange_stained_glass_pane")
    # The floor: stone with a dark edge
    w.fill(WEST + 1, y - 1, NORTH + 1, EAST - 1, y - 1, SOUTH, "polished_deepslate")
    w.fill(WEST + 3, y - 1, NORTH + 3, EAST - 3, y - 1, SOUTH, Mix({"polished_andesite": 2, "stone_bricks": 3}, 64))


def roof(w):
    """A gable of copper, lined with wood, with dark edges on both ends."""
    left, right, y = WEST - 1, EAST + 1, EAVES
    while left < right:
        for z in range(NORTH - 1, SOUTH + 2):
            edge = z in (NORTH - 1, SOUTH + 1)
            stairs = "dark_oak_stairs" if edge else COPPER + "_stairs"
            w.set(left, y, z, f"{stairs}[facing=east,half=bottom]")
            w.set(right, y, z, f"{stairs}[facing=west,half=bottom]")
            if edge:  # doubles the edge from below
                w.set(left + 1, y, z, "dark_oak_stairs[facing=west,half=top]")
                w.set(right - 1, y, z, "dark_oak_stairs[facing=east,half=top]")
        if right - left > 2:
            w.fill(left + 1, y, NORTH, left + 1, y, SOUTH, "dark_oak_planks")
            w.fill(right - 1, y, NORTH, right - 1, y, SOUTH, "dark_oak_planks")
            for z in (NORTH, SOUTH):
                w.fill(left + 1, y, z, right - 1, y, z, CLAY)
        left, right, y = left + 1, right - 1, y + 1
    w.fill(left, y, NORTH - 1, left, y, SOUTH + 1, COPPER)
    w.fill(left, y + 1, NORTH - 1, left, y + 1, SOUTH + 1, COPPER + "_slab[type=bottom]")
    for z in (NORTH - 1, SOUTH + 1):
        w.set(left, y, z, "dark_oak_planks")
        w.set(left, y + 1, z, "dark_oak_fence")
    # Tie beams over the room, with lanterns on chains
    for z in (43, 47, 50):
        w.fill(WEST + 1, EAVES, z, EAST - 1, EAVES, z, BEAM + "[axis=x]")
        w.fill(X, EAVES + 1, z, X, EAVES + 5, z, BEAM + "[axis=y]")
        for x in (X - 4, X + 4):
            w.set(x, EAVES - 1, z, "iron_chain[axis=y]")
            w.set(x, EAVES - 2, z, "lantern[hanging=true]")


def front(w):
    y, z = FLOOR, SOUTH
    # The door: five wide and open, with a pointed arch
    w.fill(X - 2, y, z, X + 2, y + 3, z, "air")
    w.fill(X - 1, y + 4, z, X + 1, y + 4, z, "air")
    w.set(X - 2, y + 4, z, "dark_oak_stairs[facing=west,half=top]")
    w.set(X + 2, y + 4, z, "dark_oak_stairs[facing=east,half=top]")
    for x in (X - 3, X + 3):
        w.fill(x, y, z, x, y + 4, z, POST)
    w.fill(WEST + 1, y + 5, z, EAST - 1, y + 5, z, BEAM + "[axis=x]")
    for x0, x1 in ((WEST + 1, X - 4), (X + 4, EAST - 1)):
        w.fill(x0, y + 2, z, x1, y + 4, z, "orange_stained_glass_pane")
        w.fill(x0, y + 1, z + 1, x1, y + 1, z + 1, "dark_oak_trapdoor[facing=south,half=top,open=false]")
    # Timber in the gables
    for side in (NORTH, SOUTH):
        for x, high in ((X - 4, 2), (X, 6), (X + 4, 2)):
            w.fill(x, EAVES, side, x, EAVES + high - 1, side, POST)
    w.set(X, y + 5, z + 1, "rex:smith_board[rotation=0]")
    for x in (X - 5, X + 5):
        w.set(x, y + 5, z + 1, "dark_oak_fence")
        w.set(x, y + 4, z + 1, "lantern[hanging=true]")
    # Barrels and ore beside the door
    w.set(EAST - 1, y, z + 1, "barrel[facing=up]")
    w.set(EAST, y, z + 1, "barrel[facing=south]")
    w.set(EAST, y + 1, z + 1, "barrel[facing=up]")
    w.set(EAST + 1, y, z + 1, "coal_block")
    w.set(WEST + 1, y, z + 1, "raw_iron_block")
    w.set(WEST, y, z + 1, "raw_iron_block")
    w.set(WEST, y + 1, z + 1, "raw_iron_block")


def hearth(w):
    """Fire and lava under a hood that leads to the chimney. Barriers in front keep everybody out, and MineProtection keeps the fire in."""
    y, back = FLOOR, NORTH
    black = Mix({"polished_blackstone_bricks": 4, "deepslate_bricks": 3, "cracked_polished_blackstone_bricks": 1}, 65)
    w.fill(X - 3, y - 1, back - 1, X + 3, y + 6, 40, black)
    w.fill(X - 2, y + 1, 38, X + 2, y + 3, 40, "air")
    w.fill(X - 2, y + 4, 38, X + 2, y + 6, 38, "air")
    # Flames at the back, where netherrack keeps them alive, and lava before them
    w.fill(X - 2, y, 39, X + 2, y, 39, "lava")
    w.fill(X - 2, y, 38, X + 2, y, 38, "netherrack")
    w.fill(X - 2, y + 1, 38, X + 2, y + 1, 38, "fire")
    w.fill(X - 2, y + 1, back, X + 2, y + 1, back, "magma_block")
    w.fill(X - 1, y + 2, back, X + 1, y + 2, back, "magma_block")
    w.fill(X - 2, y + 1, 40, X + 2, y + 3, 40, "barrier")
    w.fill(X - 2, y, 40, X + 2, y, 40, "polished_blackstone")
    for x, side in ((X - 2, "west"), (X + 2, "east")):
        w.set(x, y + 3, 40, f"polished_blackstone_brick_stairs[facing={side},half=top]")
    # The hood gets narrower towards the roof
    w.fill(X - 3, y + 4, 40, X + 3, y + 4, 40, "waxed_copper_block")
    w.fill(X - 3, y + 5, 40, X + 3, y + 5, 40, COPPER + "_stairs[facing=north,half=bottom]")
    w.fill(X - 3, y + 6, 40, X + 3, y + 6, 40, "air")
    w.fill(X - 2, y + 6, 39, X + 2, y + 9, 39, black)
    # Furnaces on both sides
    for x in (X - 4, X + 4):
        w.fill(x, y, 38, x, y + 4, 40, STONE)
        w.set(x, y + 1, 40, "blast_furnace[facing=south,lit=true]")
        w.set(x, y, 40, "chiseled_stone_bricks")
        w.set(x, y + 3, 40, "stone_brick_stairs[facing=north,half=bottom]")
        w.set(x, y + 4, 40, "air")
        w.set(x, y + 2, 40, "smooth_stone")
    # The chimney, with the fire glowing through slits, and embers and smoke at the top
    top = EAVES + 13
    w.fill(X - 2, y + 7, back - 1, X + 2, top, back + 2, CHIMNEY)
    w.fill(X - 3, y, back - 1, X + 3, EAVES + 2, back - 1, CHIMNEY)
    w.fill(X - 3, EAVES + 3, back - 1, X + 3, EAVES + 3, back - 1, "brick_stairs[facing=south,half=bottom]")
    w.fill(X - 1, y + 8, back, X + 1, top - 1, back + 1, "air")
    w.fill(X - 1, EAVES + 1, back, X + 1, top - 1, back + 1, "shroomlight")
    for x, z in ((X - 2, back - 1), (X + 2, back - 1), (X - 2, back + 2), (X + 2, back + 2)):
        w.fill(x, y + 7, z, x, top, z, "polished_deepslate")
    for level in range(EAVES + 9, top - 1):
        for x in (X - 2, X + 2):
            w.set(x, level, back, "orange_stained_glass")
        for z in (back - 1, back + 2):
            w.set(X, level, z, "orange_stained_glass")
    w.walls(X - 3, top, back - 2, X + 3, top, back + 3, "brick_stairs[facing=north,half=top]")
    for side, box in (("east", (X - 3, back - 1, X - 3, back + 2)), ("west", (X + 3, back - 1, X + 3, back + 2)), ("south", (X - 3, back - 2, X + 3, back - 2)), ("north", (X - 3, back + 3, X + 3, back + 3))):
        w.fill(box[0], top, box[1], box[2], top, box[3], f"brick_stairs[facing={side},half=top]")
    w.walls(X - 2, top + 1, back - 1, X + 2, top + 1, back + 2, "polished_blackstone_brick_wall")
    w.fill(X - 1, top, back, X + 1, top, back + 1, "magma_block")
    for x, z in ((X - 1, back), (X + 1, back + 1), (X, back + 1)):
        w.set(x, top + 1, z, "campfire[facing=south,lit=true,signal_fire=true]")


def room(w):
    """Along the walls. X - 3 to X + 3 stays free up to the beams."""
    y = FLOOR
    w.set(X, y, SMITH + 1, "anvil[facing=east]")
    west, east = WEST + 1, EAST - 1
    # West: the bellows, water to quench in, and the workbench under the opening
    w.set(west + 1, y, 41, "water_cauldron[level=3]")
    w.set(west, y, 41, "polished_andesite")
    w.set(west, y + 1, 41, "rex:smith_ingots[rotation=4]")
    w.fill(west, y, 43, west, y, 46, "dark_oak_planks")
    w.set(west, y, 43, "smithing_table")
    w.set(west, y, 46, "smithing_table")
    w.set(west, y, 44, "stonecutter[facing=east]")
    w.set(west, y + 1, 43, "rex:smith_ingots[rotation=12]")
    w.set(west, y + 1, 46, "lantern[hanging=false]")
    w.set(west, y, 48, "barrel[facing=up]")
    w.set(west, y, 49, "barrel[facing=east]")
    w.set(west, y + 1, 49, "barrel[facing=up]")
    w.set(west, y, 50, "coal_block")
    w.set(west + 1, y, 50, "barrel[facing=up]")
    # East: the bellows at the furnace, tools over a chest of drawers, and what is made here
    w.set(east - 1, y, 41, "rex:smith_bellows[rotation=8]")
    w.fill(EAST, y + 2, 43, EAST, y + 5, 46, CLAY)
    w.fill(EAST, y + 2, 43, EAST, y + 2, 46, BEAM + "[axis=z]")
    w.set(east, y + 2, 44, "rex:smith_rack[rotation=4]")
    for z in range(43, 47):
        w.set(east, y, z, "barrel[facing=west]" if z % 2 else "dark_oak_planks")
    w.set(east, y + 1, 46, "rex:smith_ingots[rotation=3]")
    w.set(east, y, 48, "grindstone[face=floor,facing=west]")
    w.set(east, y, 49, "iron_block")
    w.set(east, y, 50, "raw_iron_block")
    w.set(east, y + 1, 50, "raw_gold_block")
    w.set(east - 1, y, 50, "raw_iron_block")


def yard(w):
    """Under a low roof along the road: a second anvil, a grindstone, water and coal."""
    y = FLOOR
    for x, level, kind in ((WEST - 1, y + 6, "top"), (WEST - 2, y + 6, "bottom"), (WEST - 3, y + 5, "top"), (WEST - 4, y + 5, "bottom"), (WEST - 5, y + 4, "top"), (WEST - 6, y + 4, "bottom")):
        w.fill(x, level, 37, x, level, 48, f"{COPPER}_slab[type={kind}]")
        for z in (37, 48):
            w.set(x, level, z, f"dark_oak_slab[type={kind}]")
    for z in (38, 42, 47):
        w.fill(WEST - 5, y, z, WEST - 5, y + 2, z, POST)
        w.set(WEST - 5, y, z, "stone_bricks")
        w.fill(WEST - 4, y + 4, z, WEST - 1, y + 4, z, BEAM + "[axis=x]")
    w.fill(WEST - 5, y + 3, 37, WEST - 5, y + 3, 48, BEAM + "[axis=z]")
    w.set(WEST - 3, y + 3, 42, "lantern[hanging=true]")
    w.set(WEST - 3, y + 3, 47, "lantern[hanging=true]")
    # Coal in a bin, water for the hot iron, a log to sit on
    w.fill(WEST - 4, y, 38, WEST - 1, y, 40, "coal_block")
    w.fill(WEST - 3, y + 1, 38, WEST - 1, y + 1, 39, "coal_block")
    w.set(WEST - 1, y + 2, 38, "coal_block")
    w.fill(WEST - 4, y, 41, WEST - 1, y, 41, "dark_oak_slab[type=bottom]")
    w.set(WEST - 1, y, 43, "water_cauldron[level=3]")
    w.set(WEST - 1, y, 44, "water_cauldron[level=3]")
    w.set(WEST - 3, y, 45, "anvil[facing=north]")
    w.set(WEST - 1, y, 47, "grindstone[face=floor,facing=west]")


def logs(w):
    """Firewood along the east wall."""
    y = FLOOR
    for level, z0, z1 in ((0, 39, 47), (1, 40, 46), (2, 41, 45)):
        for z in range(z0, z1 + 1):
            w.set(EAST + 1, y + level, z, ("dark_oak_log[axis=x]", "spruce_log[axis=x]", "oak_log[axis=x]")[(z * 2 + level) % 3])


def road(w):
    """The big sign over the road, and small ones that show the way there."""
    x, z, y = -55, 54, FLOOR
    w.fill(x - 1, y, z - 1, x + 1, y, z + 1, "stone_brick_slab[type=bottom]")
    w.set(x, y, z, "chiseled_stone_bricks")
    w.fill(x, y + 1, z, x, y + 10, z, "stripped_dark_oak_log[axis=y]")
    w.set(x, y + 1, z, "stone_bricks")
    w.set(x, y + 11, z, "dark_oak_slab[type=bottom]")
    w.set(x - 1, y + 8, z, "rex:smith_sign[rotation=4]")
    w.set(x + 1, y + 5, z, "dark_oak_fence")
    w.set(x + 1, y + 4, z, "lantern[hanging=true]")
    # At the spawn, where the road to the town leaves the plaza, and before the east gate, in view of the whole street
    for x, z, rotation in ((-5, 97, 0), (-25, 83, 1), (-62, 28, 12)):
        w.set(x, w.ground(x, z) + 1, z, f"rex:smith_post[rotation={rotation}]")
