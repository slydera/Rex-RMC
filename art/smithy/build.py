#!/usr/bin/env python3
"""Models the signs and the fittings of the blacksmith's house in Blender.

Run with no arguments:  python3 art/smithy/build.py   (pip install bpy numpy)
Writes art/smithy/smithy.blend and the smith_* meshes in src/client/resources/assets/rex/prism_meshes.
Set PREVIEW=1 to also render to /tmp/smith_*.png. The house itself is in ../natura/smithy.py.

Everything is made of pixels with a thickness, like items in the hand, and of plain boxes. Shapes are in Minecraft axes
(see ../build_prism.py), in blocks. The origin is the middle of the block's floor, and the front looks south (+z).
"""
import math, os, sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE.parent), str(HERE.parent / "worldloom")]
import bpy
import build_prism as kit
from build_prism import V
from mathutils import Matrix
from shapes import Crisp

WOOD = [(74, 46, 28), (64, 39, 23), (84, 54, 33)]
WOOD_DARK, WOOD_EDGE = (44, 26, 15), (108, 71, 43)
IRON, IRON_LIGHT, IRON_DARK = (66, 69, 82), (104, 109, 126), (38, 40, 50)
STEEL, STEEL_LIGHT, STEEL_DARK = (168, 176, 192), (226, 232, 242), (108, 115, 133)
GOLD, GOLD_LIGHT, GOLD_DARK = (240, 176, 48), (255, 224, 112), (176, 110, 24)
OAK, OAK_LIGHT, OAK_DARK = (152, 100, 54), (186, 130, 76), (106, 66, 34)
COPPER, COPPER_LIGHT, COPPER_DARK = (214, 118, 78), (244, 160, 116), (156, 78, 52)
LEATHER, LEATHER_DARK = (120, 62, 36), (86, 42, 25)
OUTLINE = (24, 20, 24)
HOT, HOT_LIGHT = (255, 158, 44), (255, 212, 110)

FONT = {
    "B": ["#####.", "##..##", "##..##", "#####.", "##..##", "##..##", "##..##", "#####."],
    "L": ["##...", "##...", "##...", "##...", "##...", "##...", "##...", "#####"],
    "A": [".####.", "##..##", "##..##", "##..##", "######", "##..##", "##..##", "##..##"],
    "C": [".####.", "##..##", "##....", "##....", "##....", "##....", "##..##", ".####."],
    "K": ["##..##", "##..##", "##.##.", "####..", "####..", "##.##.", "##..##", "##..##"],
    "S": [".####.", "##..##", "##....", ".####.", "....##", "....##", "##..##", ".####."],
    "M": ["##...##", "###.###", "#######", "##.#.##", "##...##", "##...##", "##...##", "##...##"],
    "I": ["##", "##", "##", "##", "##", "##", "##", "##"],
    "T": ["######", "..##..", "..##..", "..##..", "..##..", "..##..", "..##..", "..##.."],
    "H": ["##..##", "##..##", "##..##", "######", "##..##", "##..##", "##..##", "##..##"],
}


# ---------------------------------------------------------------- pixels. A picture is a dictionary of (x, y) and colours, y up
def word(text, color):
    pixels, x = {}, 0
    for letter in text:
        rows = FONT[letter]
        for j, row in enumerate(rows):
            for i, c in enumerate(row):
                if c == "#":
                    pixels[x + i, 7 - j] = color
        x += len(rows[0]) + 1
    return pixels, x - 1


def rects(cells):
    """Joins cells of the same colour to rectangles x0, y0, x1, y1, colour."""
    left, out = dict(cells), []
    for x, y in sorted(cells, key=lambda p: (p[1], p[0])):
        if (x, y) not in left:
            continue
        color, x1 = left[x, y], x
        while left.get((x1 + 1, y)) == color:
            x1 += 1
        y1 = y
        while all(left.get((i, y1 + 1)) == color for i in range(x, x1 + 1)):
            y1 += 1
        for i in range(x, x1 + 1):
            for j in range(y, y1 + 1):
                del left[i, j]
        out.append((x, y, x1 + 1, y1 + 1, color))
    return out


def extrude(part, pixels, size, at=(0, 0, 0), front=.1, back=0.0, m=None, closed=True):
    """Pixels as thick as front - back. at is where the pixel (0, 0) starts. Seen from +z before the matrix m."""
    move = lambda x, y, z: (m @ V((at[0] + x * size, at[1] + y * size, at[2] + z)) if m else V((at[0] + x * size, at[1] + y * size, at[2] + z)))

    def quad(points, away, color):
        points = [move(*p) for p in points]
        out = (m.to_3x3() if m else Matrix.Identity(3)) @ V(away)
        part.face(points, color, sum(points, V()) / 4 - out)

    for x0, y0, x1, y1, color in rects(pixels):
        quad([(x0, y0, front), (x1, y0, front), (x1, y1, front), (x0, y1, front)], (0, 0, 1), color)
        if closed:
            quad([(x0, y0, back), (x1, y0, back), (x1, y1, back), (x0, y1, back)], (0, 0, -1), color)
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        # Only the edges that show. Swapped for the left and right ones, so that they join along y
        edge = {((x, y) if dx == 0 else (y, x)): (c, x if dx else y) for (x, y), c in pixels.items() if (x + dx, y + dy) not in pixels}
        rows = {}
        for (along, line), (color, _) in edge.items():
            rows.setdefault(line, {})[along, 0] = color
        for line, cells in rows.items():
            for a0, _, a1, _, color in rects(cells):
                if dx:
                    x = line + (dx > 0)
                    quad([(x, a0, back), (x, a1, back), (x, a1, front), (x, a0, front)], (dx, 0, 0), color)
                else:
                    y = line + (dy > 0)
                    quad([(a0, y, back), (a1, y, back), (a1, y, front), (a0, y, front)], (0, dy, 0), color)


def box(part, a, b, color, m=None, light=None, dark=None):
    """A box between two corners. The top can be lighter and the underside darker."""
    lo, hi = V(a), V(b)
    for axis in range(3):
        for end in (0, 1):
            u, v = (axis + 1) % 3, (axis + 2) % 3
            points = []
            for i, j in ((0, 0), (1, 0), (1, 1), (0, 1)):
                p = V()
                p[axis], p[u], p[v] = (hi if end else lo)[axis], (hi if i else lo)[u], (hi if j else lo)[v]
                points.append(m @ p if m else p)
            middle = (lo + hi) / 2
            shade = (light if end else dark) if axis == 1 else None
            part.face(points, shade or color, m @ middle if m else middle)


def turn(degrees, at=(0, 0, 0)):
    return Matrix.Translation(V(at)) @ Matrix.Rotation(math.radians(degrees), 4, "Y")


def shaded(mask, base, light, dark, outline=None):
    """Colours a set of pixels: light along the top left, dark along the bottom right, and a line around it."""
    out = {}
    for x, y in mask:
        color = base
        if (x, y + 1) not in mask or (x - 1, y) not in mask and (x, y - 1) in mask:
            color = light
        elif (x, y - 1) not in mask or (x + 1, y) not in mask:
            color = dark
        out[x, y] = color
    if outline:
        for x, y in mask:
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1):
                    if (x + dx, y + dy) not in mask:
                        out.setdefault((x + dx, y + dy), outline)
    return out


def rows(*spans):
    """Pixels from (y, x0, x1) with both ends."""
    return {(x, y) for y, x0, x1 in spans for x in range(x0, x1 + 1)}


# ---------------------------------------------------------------- the emblem: an anvil under two crossed hammers, 32 pixels wide
def anvil():
    body = rows((0, 7, 24), (1, 7, 24), (2, 8, 23), (3, 10, 21), (4, 11, 20), (5, 12, 19), (6, 12, 19), (7, 11, 20),
                (8, 9, 23), (9, 7, 25), (10, 4, 28), (11, 2, 28), (12, 1, 28), (13, 0, 28))
    out = shaded(body, STEEL, STEEL_LIGHT, STEEL_DARK)
    for x in range(1, 28):
        out[x, 12] = STEEL_LIGHT if x > 8 else STEEL
    for y in range(1, 11):  # the side away from the light
        for x in range(18, 29):
            if (x, y) in body and x > {1: 21, 2: 20, 3: 18, 4: 17, 5: 17, 6: 17, 7: 18, 8: 20, 9: 22, 10: 24}[y]:
                out[x, y] = STEEL_DARK
    for x in range(8, 24):
        out[x, 0] = STEEL_DARK
    for p in ((25, 11), (26, 11)):
        out[p] = OUTLINE
    return out


def hammer(flip):
    """Leans to the right with its head at the top, or to the left if flipped."""
    handle, head = set(), set()
    for x in range(-4, 36):
        for y in range(-4, 36):
            # Along the handle and across it
            a, b = ((x - 9) + (y - 5)) / math.sqrt(2), ((x - 9) - (y - 5)) / math.sqrt(2)
            if -7.5 <= a <= 21 and abs(b) < 1.45:
                handle.add((x, y))
            if 18.6 <= a <= 24.4 and -5.7 <= b <= 5.7:
                head.add((x, y))
    out = shaded(handle, OAK, OAK_LIGHT, OAK_DARK)
    top = shaded(head, GOLD, GOLD_LIGHT, GOLD_DARK)
    out.update(top)
    return {(31 - x if flip else x, y): c for (x, y), c in out.items()}


def outlined(pixels):
    out = dict(pixels)
    for x, y in pixels:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            out.setdefault((x + dx, y + dy), OUTLINE)
    return out


def emblem(part, size, at, m=None):
    """at is the middle of its lower edge."""
    x = at[0] - 16 * size
    extrude(part, outlined(hammer(True)), size, (x, at[1], at[2]), .06, 0, m, closed=False)
    extrude(part, outlined(hammer(False)), size, (x, at[1], at[2]), .12, 0, m, closed=False)
    extrude(part, outlined(anvil()), size, (x + 1.5 * size, at[1], at[2]), .22, 0, m, closed=False)


def planks(width, height, tall, corner=0, rim=None, rim_light=None, seed=3):
    """Boards across, each of its own shade, with a few long streaks, and an iron rim."""
    out = {}
    for x in range(width):
        for y in range(height):
            cut = min(x, width - 1 - x) + min(y, height - 1 - y)
            if cut < corner:
                continue
            row = y // tall
            color = WOOD[(row * 2 + seed) % 3]
            if y % tall == 0:
                color = WOOD_DARK
            elif (x + row * 11 + seed * 5) % 19 < 7 and y % tall == 1 + (row + x // 19) % (tall - 1):
                color = WOOD[(row * 2 + seed + 1) % 3]
            if rim and (min(x, width - 1 - x, y, height - 1 - y) == 0 or cut == corner):
                color = rim_light if y == height - 1 or y > height / 2 and cut == corner else rim
            out[x, y] = color
    return out


def studs(part, places, z, m, size=.17, color=GOLD, light=GOLD_LIGHT):
    for x, y in places:
        box(part, (x - size / 2, y - size / 2, z), (x + size / 2, y + size / 2, z + .1), color, m, light)


# ---------------------------------------------------------------- the big sign that hangs over the road
def build_sign():
    """Hangs from an arm that sticks out of its post to the front (+z). Its faces look to both sides."""
    solid, glow = Crisp("sign", "solid"), Crisp("letters", "glow")
    wide, tall, px = 36, 36, .125
    middle, top = .75 + wide * px / 2, -.62
    low = top - tall * px
    # The arm with its wrought iron
    box(solid, (-.14, .02, -.5), (.14, .3, 5.6), IRON, None, IRON_LIGHT, IRON_DARK)
    box(solid, (-.24, -.35, -.5), (.24, 1.75, -.36), IRON, None, IRON_LIGHT)
    box(solid, (-.2, -.06, 5.5), (.2, .38, 5.72), GOLD, None, GOLD_LIGHT, GOLD_DARK)
    solid.gem((0, .16, 5.88), .16, .16, 4, GOLD_LIGHT)
    last = None
    for i in range(15):  # a brace in a curve from the post to the arm
        a = math.radians(90 * i / 14)
        here = V((0, .3 + 1.3 * (1 - math.sin(a)), -.4 + 3.2 * (1 - math.cos(a))))
        if last:
            solid.loft([[p + V((x, y, 0)) for x, y in ((-.07, -.07), (.07, -.07), (.07, .07), (-.07, .07))] for p in (last, here)], IRON_LIGHT)
        last = here
    for z in (middle - 1.55, middle + 1.55):
        chain(solid, z, .02, top)
        chain(solid, z, low + .06, low - .4)
    for side in (-1, 1):
        # x to the right as somebody in front of this face sees it
        m = turn(90 * side, (0, 0, middle))
        extrude(solid, planks(wide, tall, 6, 5, IRON, IRON_LIGHT), px, (-wide * px / 2, low, 0), .13, 0, m, closed=False)
        studs(solid, [(x, y) for x in (-1.2, 1.2) for y in (low + .28, top - .28)], .13, m)
        emblem(solid, px, (0, low + .5, .13), m)
        text, width = word("BLACKSMITH", HOT)
        s = .0625
        board, high = width + 7, 14
        extrude(solid, planks(board, high, 5, 1, IRON, IRON_LIGHT), s, (-board * s / 2, low - .4 - high * s, 0), .09, 0, m, closed=False)
        extrude(glow, text, s, (-width * s / 2, low - .4 - high * s + 3 * s, .09), .05, 0, m, closed=False)
    return [solid, glow]


def chain(part, z, high, low):
    """Links that take turns, from high down to low."""
    count = max(1, round((high - low) / .16))
    step = (high - low) / count
    for i in range(count):
        y = high - (i + .5) * step
        if i % 2:
            box(part, (-.03, y - step * .75, z - .075), (.03, y + step * .75, z + .075), IRON_DARK, None, IRON)
        else:
            box(part, (-.075, y - step * .75, z - .03), (.075, y + step * .75, z + .03), IRON_LIGHT, None, IRON_LIGHT)


# ---------------------------------------------------------------- the board over the door
def build_board():
    """On the wall behind the block: the name, and the emblem above it on a shield."""
    solid, glow = Crisp("board", "solid"), Crisp("letters", "glow")
    px = .125
    text, width = word("BLACKSMITH", HOT)
    wide, high = width + 6, 14
    extrude(solid, planks(wide, high, 5, 2, IRON, IRON_LIGHT), px, (-wide * px / 2, 0, -.5), .2)
    x0 = -width * px / 2
    shadow = {(x + 1, y - 1): OUTLINE for x, y in text if (x + 1, y - 1) not in text}
    extrude(solid, shadow, px, (x0, 3 * px, -.3), .012, 0, closed=False)
    lit = {(x, y): HOT_LIGHT if y > 5 else HOT for x, y in text}
    extrude(glow, lit, px, (x0, 3 * px, -.3), .12, 0, closed=False)
    shield, w = {}, 36
    for (x, y), c in planks(w, 34, 6, 6, IRON, IRON_LIGHT, 4).items():
        shield[x, y] = c
    base = high * px + .06
    extrude(solid, shield, px, (-w * px / 2, base, -.5), .2)
    emblem(solid, px, (0, base + .42, -.3))
    studs(solid, [(x * (w * px / 2 - .34), base + y) for x in (-1, 1) for y in (1.1, 3.1)], -.3, None)
    return [solid, glow]


# ---------------------------------------------------------------- the little signposts on the way
def build_post():
    """An arrow to the left of whoever stands in front of it, on both sides, and a small anvil on top."""
    solid, glow = Crisp("post", "solid"), Crisp("letters", "glow")
    box(solid, (-.125, 0, -.125), (.125, 2.55, .125), WOOD[0], None, WOOD_EDGE)
    box(solid, (-.19, 0, -.19), (.19, .3, .19), IRON, None, IRON_LIGHT)
    box(solid, (-.17, 2.45, -.17), (.17, 2.58, .17), IRON, None, IRON_LIGHT)
    text, width = word("BLACKSMITH", HOT)
    s = 1 / 32
    long, high = width + 22, 16
    for side in (1, -1):
        m = turn(0 if side > 0 else 180)
        arrow = {}
        for (x, y), c in planks(long, high, 5, 0, None, None).items():
            tip = abs(y - 7.5) * 1.15
            left = x if side > 0 else long - 1 - x
            if left >= tip:
                edge = left < tip + 1.6 or y in (0, high - 1) or left == long - 1
                arrow[x, y] = (WOOD_EDGE if y > 7 else WOOD_DARK) if edge else c
        x0 = -long * s / 2 - .12 * side
        extrude(solid, arrow, s, (x0, 1.62, .125), .09, -.02, m)
        extrude(glow, text, s, (-width * s / 2 + .04 * side - .06, 1.62 + 4 * s, .215), .025, 0, m, closed=False)
        extrude(solid, outlined(anvil()), s, (-14.5 * s, 2.6, 0), .12, 0, m, closed=False)
    return [solid, glow]


# ---------------------------------------------------------------- what hangs and lies around in the room
def tool(part, pixels, x, y, z):
    """Hangs with its top at y."""
    high = max(p[1] for p in pixels) + 1
    extrude(part, pixels, .0625, (x, y - high * .0625, z), .125, 0)


def pick(base, light, dark):
    """A pickaxe with its handle straight down, 15 pixels wide."""
    head = rows((17, 4, 10), (16, 2, 12), (15, 1, 13), (14, 0, 4), (14, 10, 14), (13, 0, 2), (13, 12, 14), (12, 0, 1), (12, 13, 14), (11, 0, 0), (11, 14, 14))
    out = shaded(rows(*((y, 6, 8) for y in range(0, 18))), (96, 58, 36), (124, 78, 50), (66, 38, 22))
    out.update(shaded(head, base, light, dark))
    return out


def sledge(base, light, dark):
    out = shaded(rows(*((y, 3, 5) for y in range(0, 14))), (96, 58, 36), (124, 78, 50), (66, 38, 22))
    out.update(shaded(rows(*((y, 0, 8) for y in range(13, 18))), base, light, dark))
    return out


def tongs():
    out = {}
    for y in range(17):
        open_ = 2 if y < 8 or y in (14, 15) else 1 if y in (8, 9, 13, 16) else 0
        for x in (3 - open_, 4 + open_):
            out[x, y] = IRON_LIGHT if x < 4 else IRON
    out[3, 12] = out[4, 12] = STEEL_LIGHT
    return out


def build_rack():
    """Tools on a board on the wall behind the block and its neighbour to the right."""
    solid = Crisp("rack", "solid")
    swap = dict(zip(WOOD + [WOOD_DARK], [(176, 124, 72), (166, 115, 66), (186, 133, 79), (128, 84, 46)]))
    extrude(solid, {p: swap[c] for p, c in planks(60, 28, 7, 0, None, None).items()}, .0625, (-1.375, 0, -.5), .1)
    for y in (-.06, 1.7):
        box(solid, (-1.44, y, -.5), (2.44, y + .13, -.3), WOOD[0], None, WOOD_EDGE, WOOD_DARK)
    tool(solid, pick(STEEL, STEEL_LIGHT, STEEL_DARK), -1.28, 1.55, -.38)
    tool(solid, sledge(IRON, IRON_LIGHT, IRON_DARK), -.14, 1.5, -.38)
    tool(solid, tongs(), .62, 1.5, -.38)
    tool(solid, pick(COPPER, COPPER_LIGHT, COPPER_DARK), 1.36, 1.55, -.38)
    return [solid]


def build_ingots():
    """A pile of bars on whatever is below the block, two of them fresh from the fire."""
    solid, glow = Crisp("ingots", "solid"), Crisp("hot", "glow")

    def bar(part, x, y, z, along, colors):
        base, light, dark = colors
        w, l, h, t = .085, .2, .13, .03
        flat = lambda s, y: [V((x + (a * (w - s) if along else b * (l - s)), y, z + (b * (l - s) if along else a * (w - s)))) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
        part.loft([flat(0, y), flat(t, y + h)], lambda i, j: base if j % 2 else dark, (False, False))
        part.face(flat(t, y + h), light, (x, y, z))

    steel, gold, copper = (STEEL, STEEL_LIGHT, STEEL_DARK), (GOLD, GOLD_LIGHT, GOLD_DARK), (COPPER, COPPER_LIGHT, COPPER_DARK)
    for i in range(3):
        bar(solid, -.27 + i * .19, 0, -.2, True, steel)
    for i in range(2):
        bar(solid, -.17 + i * .19, .13, -.2, True, steel if i else gold)
    bar(solid, -.2, 0, .26, False, copper)
    bar(solid, -.2, .13, .26, False, copper)
    bar(glow, .24, 0, .27, False, ((255, 136, 30), (255, 206, 96), (236, 88, 16)))
    return [solid, glow]


def build_bellows():
    """Blows into the fire in front of it: two boards, leather folds between them and an iron nose."""
    solid = Crisp("bellows", "solid")
    shape = lambda grow, y: [V((x * (1 + grow), y, z)) for x, z in ((-.13, .42), (-.42, 0), (-.46, -.55), (-.25, -.85), (.25, -.85), (.46, -.55), (.42, 0), (.13, .42))]
    legs = ((-.32, -.7), (.32, -.7), (0, .25))
    for x, z in legs:
        box(solid, (x - .06, 0, z - .06), (x + .06, .36, z + .06), WOOD[1])
    solid.loft([shape(0, .34), shape(0, .44)], OAK)
    for i in range(4):
        solid.loft([shape(-.1, .44 + i * .11), shape(-.02, .495 + i * .11), shape(-.1, .55 + i * .11)], lambda k, j: LEATHER if k else LEATHER_DARK, (False, False))
    solid.loft([shape(0, .88), shape(0, .98)], OAK_LIGHT)
    box(solid, (-.05, .98, -1.05), (.05, 1.06, .1), WOOD[0], None, WOOD_EDGE)
    for x in (-.3, .3):
        box(solid, (x - .04, .98, -.6), (x + .04, 1.02, -.52), GOLD, None, GOLD_LIGHT)
    solid.loft([[V((x * r, .62 + y * r, z)) for x, y in ((-1, -1), (1, -1), (1, 1), (-1, 1))] for z, r in ((.38, .15), (.6, .11), (1.0, .06))], IRON)
    return [solid]


MESHES = {"smith_sign": build_sign, "smith_board": build_board, "smith_post": build_post, "smith_rack": build_rack, "smith_ingots": build_ingots,
          "smith_bellows": build_bellows}


def main():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    for n, (name, build) in enumerate(MESHES.items()):
        kit.export(name, kit.to_blender(name, build(), (n * 9, 0, 0)))
    sc = bpy.context.scene
    sc.name = "Smithy"
    sc.world = bpy.data.worlds.new("World")
    sc.world.use_nodes = True
    sc.world.node_tree.nodes["Background"].inputs[0].default_value = (.45, .5, .6, 1)
    sc.view_settings.view_transform = "Standard"
    for loc, e in (((3, -4, 5), 2.6), ((-4, 2, 1), 1.0)):
        light = bpy.data.lights.new("Sun", "SUN")
        light.energy = e
        o = bpy.data.objects.new("Sun", light)
        o.rotation_euler = (-V(loc)).to_track_quat("-Z", "Y").to_euler()
        sc.collection.objects.link(o)
    cam = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
    sc.collection.objects.link(cam)
    sc.camera = cam
    cam.location, cam.rotation_euler = (18, -40, 3), (math.pi / 2, 0, 0)
    sc.render.engine = "CYCLES"
    sc.cycles.device, sc.cycles.samples = "CPU", 16
    sc.cycles.use_denoising = False
    bpy.context.preferences.filepaths.save_version = 0
    bpy.ops.wm.save_as_mainfile(filepath=str(HERE / "smithy.blend"), compress=True)
    if os.environ.get("PREVIEW"):
        kit.render("/tmp/smith_sign.png", (16, -9, -1), (0, -3, -2), 8.5, (800, 800))
        kit.render("/tmp/smith_board.png", (11, -12, 4), (9, 0, 2.8), 9.5, (900, 700))
        kit.render("/tmp/smith_post.png", (19.5, -8, 2.6), (18, 0, 1.5), 3.8, (640, 640))
        kit.render("/tmp/smith_rack.png", (28.5, -8, 1.8), (27.5, 0, .9), 4.2, (640, 480))
        kit.render("/tmp/smith_ingots.png", (37, -3, 2.4), (36, 0, .2), 1.3, (480, 400))
        kit.render("/tmp/smith_bellows.png", (47.5, -4, 2.4), (45, 0, .5), 2.8, (480, 400))


if __name__ == "__main__":
    main()
