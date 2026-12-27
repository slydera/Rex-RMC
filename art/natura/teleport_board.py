"""The Teleportation Board: a paved forecourt right of the way into the World Tree, where players choose a layer of the mine.

The board itself is a mesh from ../teleport_board. Its middle stands at (X, FLOOR, Z) and looks south, to the spawn. The
players' eyes and clicks reach it from up to 9 blocks away, so nothing but the ground is in front of it.
"""
import numpy as np

from voxels import MIN_X, MIN_Z, Mix, _hash

X, FLOOR, Z = 8, 65, 46  # the block that draws the board; FLOOR is the y in which people stand
CLEAR = 9  # so many blocks in front of the board stay empty
LOTS = [(4, 44, 12, 54)]

STONE = Mix({"stone_bricks": 6, "mossy_stone_bricks": 3, "cracked_stone_bricks": 1}, 71)
COBBLE = Mix({"mossy_cobblestone": 4, "cobblestone": 3, "mossy_stone_bricks": 2}, 72)
FRAYED = Mix({"mossy_cobblestone": 3, "moss_block": 4, "dirt_path": 2}, 73)
DARK = Mix({"deepslate_bricks": 3, "deepslate_tiles": 2, "cracked_deepslate_bricks": 1}, 74)


def build(w):
    ground(w)
    board(w)
    lanterns(w)
    garden(w)


def ground(w):
    """Level stone from the path to the board and around it, with a dark ring in which roots of the tree seem to glow."""
    box = (3, FLOOR - 1, Z - 6, X + 11, FLOOR - 1, Z + 13)
    view, (x, _, z) = w.region(box[0], FLOOR, box[2], box[3], FLOOR + 3, box[5])
    view[forecourt(x, z) < 1] = 0
    # Nothing but the land itself is in the way of the screen
    w.fill(X - 5, FLOOR + 1, Z + 1, X + 5, FLOOR + 3, Z + CLEAR, "air")
    for px in range(box[0], box[3] + 1):
        for pz in range(box[2], box[5] + 1):
            if forecourt(px, pz) < 1:
                w.height[px - MIN_X, pz - MIN_Z] = FLOOR - 1

    def paved(low, high):
        return lambda x, y, z: (forecourt(x, z) >= low) & (forecourt(x, z) < high)
    w.where(box, paved(0, 1), "grass_block")
    w.where(box, lambda x, y, z: forecourt(x, z) + 0.16 * _hash(x, 0, z, 75) < 0.98, FRAYED)
    w.where(box, paved(0, 0.8), COBBLE)
    w.where(box, paved(0.52, 0.66), DARK)
    w.where(box, paved(0, 0.52), STONE)
    for x, z in ((X, Z + 7), (X - 4, Z + 4), (X + 4, Z + 4)):
        w.set(x, FLOOR - 1, z, "ochre_froglight")


def forecourt(x, z):
    """How far a column is from the middle of the forecourt: 1 at its edge."""
    return np.hypot((x - X) / 7.8, (z - Z - 2.5) / 7.2)


def board(w):
    w.fill(X - 4, FLOOR - 1, Z - 1, X + 4, FLOOR - 1, Z + 1, STONE)
    w.fill(X - 4, FLOOR, Z - 1, X + 4, FLOOR + 6, Z + 1, "air")
    w.fill(X - 3, FLOOR, Z, X + 3, FLOOR + 4, Z, "rex:teleport_board_part[facing=south]")
    w.set(X, FLOOR, Z, "rex:teleport_board[facing=south]")


def lanterns(w):
    """Stone lanterns: one right of the board, and one across the way into the tree."""
    for x in (-4, X + 6):
        y = w.ground(x, Z)
        w.set(x, y, Z, "chiseled_stone_bricks")
        w.set(x, y + 1, Z, "mossy_stone_bricks")
        w.set(x, y + 2, Z, "mossy_stone_brick_wall")
        w.set(x, y + 3, Z, "lantern[hanging=false]")


def garden(w):
    """Alliums, ferns and moss behind the board and along the edge."""
    for x in range(3, X + 14):
        for z in range(Z - 7, Z + 13):
            y = w.ground(x, z) + 1
            behind = x > 4 and z < Z - 1
            beside = x > 4 and forecourt(x, z) >= 0.98
            before = abs(x - X) <= 5 and Z < z <= Z + CLEAR
            if forecourt(x, z) > 1.5 or before or not (behind or beside) or not w.is_air(x, y, z) or w.get(x, y - 1, z) not in ("grass_block", "moss_block"):
                continue
            roll = float(_hash(x, 1, z, 76))
            if roll < 0.5:
                w.set(x, y, z, "allium" if roll < 0.24 else "fern" if roll < 0.38 else "moss_carpet" if roll < 0.45 else "firefly_bush")
    for x, z in ((X - 4, Z - 3), (X + 5, Z - 2)):
        w.set(x, w.ground(x, z) + 1, z, "flowering_azalea")
