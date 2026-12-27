#!/usr/bin/env python3
"""Models the Teleportation Board beside the mine of Natura in Blender: a dark screen in a frame that grew from the World Tree.

Run with no arguments:  python3 art/teleport_board/build.py   (pip install bpy numpy)
Writes art/teleport_board/teleport_board.blend and the teleport_board* meshes in src/client/resources/assets/rex/prism_meshes.
Set PREVIEW=1 to also render to /tmp/board_model_*.png, see preview.py.

teleport_board            the screen and the frame: woven posts, a plinth in the grip of roots, and the cap
teleport_board_glow       the sap that runs in it, the gems and the emblem
teleport_board_bloom      a soft light around the sap
teleport_board_leaves_n   what grows on it, in groups that sway around their pivots, see LEAVES

Shapes are in Minecraft axes (see ../build_prism.py), in blocks. The origin is the middle of the floor, and the front looks
south (+z). The size of the screen is also in TeleportBoard.java.
"""
import math, os, sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE), str(HERE.parent), str(HERE.parent / "worldloom")]
import bpy
import build_prism as kit
from build_prism import V, TAU, mix
from shapes import Crisp
from voxels import Grid, bark

# The game shades upright faces once more
LIFT = .14
SCREEN = (3.0, 1.0, 4.7, .125)
SCREEN_COLOR = (10, 16, 13)

# From dark to light
CREAM = [(168, 122, 72), (222, 184, 126), (246, 220, 168), (255, 242, 208)]
BROWN = [(66, 38, 24), (112, 68, 40), (140, 88, 52), (172, 114, 68)]
DARK, DARK_LIGHT, DARKEST = (62, 40, 28), (84, 55, 37), (38, 24, 18)
SLATE = [(50, 53, 64), (62, 66, 79), (76, 81, 96), (104, 110, 128)]
SAP_EDGE, SAP, SAP_CORE = (24, 200, 88), (70, 240, 110), (190, 255, 150)
AMBER, AMBER_LIGHT, AMBER_DARK = (255, 176, 40), (255, 232, 150), (226, 116, 16)
LEAF = [(34, 112, 56), (52, 152, 62), (90, 198, 70), (160, 236, 96)]
PINK = [(236, 78, 172), (255, 132, 208), (255, 224, 244)]
MOSS = [(74, 128, 48), (104, 166, 58)]
ALLIUM = [(134, 72, 190), (178, 112, 232), (214, 164, 250)]

U = 1 / 16
POST = 58 * U  # the middle of a post


# ---------------------------------------------------------------- the frame, in sixteenths of a block
def edged(a, b, color, light, dark):
    """Colours for a box: a light edge on top and a dark one below."""
    return lambda x, y, z: light if y == b[1] - 1 else dark if y == a[1] and b[1] - a[1] > 3 else color


def slab(grid, a, b, color, light, dark):
    grid.box(a, b, edged(a, b, color, light, dark))


def stones(row, long, height, y0):
    """Cut stones with a dark joint between them, the same on both sides of the middle."""
    tones = [1, 0, 1, 2, 0, 1, 0, 2, 1, 0]

    def color(x, y, z):
        far = x if x >= 0 else -1 - x
        far += long // 2 * (row % 2)
        if y == y0 + height - 1:
            return SLATE[3] if far % long else SLATE[1]
        if far % long == 0:
            return (32, 33, 41)
        return SLATE[tones[(far // long + row * 3) % 10]]
    return color


def weave(wood, half_turns, reach, thick, place, side=1, steps=8):
    """Two strands, light and dark, that cross over and under each other. place(t, across, out) puts them somewhere, with t from 0 to 1."""
    for strand, tones in ((0, CREAM), (1, BROWN)):
        path = []
        for i in range(half_turns * steps + 1):
            a = math.pi * i / steps + math.pi * strand
            # A little pointed, so that the eyes between them are wide
            path.append(place(i / half_turns / steps, reach * math.sin(a), thick * .55 * math.cos(a)))
        wood.limb(path, [thick] * len(path), bark(tones, 3, (.1, .2, .95 * side)), steps=4)


def build_frame():
    """Returns the grids of the wood and the stone, and of the sap in it."""
    dead, wood, sap = Grid(U), Grid(U), Grid(U)
    # The plinth: two steps of stone, and a sill
    dead.box((-71, 0, -9), (71, 5, 11), stones(0, 14, 5, 0))
    dead.box((-68, 5, -8), (68, 9, 9), stones(1, 12, 4, 5))
    slab(dead, (-66, 9, -6), (66, 11, 7), DARK, DARK_LIGHT, DARKEST)
    # Behind the screen and the posts
    dead.box((-64, 11, -5), (64, 82, 1), lambda x, y, z: (DARKEST if (x + 64) % 9 == 0 else DARK if (x + 64) // 9 % 2 else (54, 34, 24)) if z < 0 else DARKEST)
    # A lip around the screen, and a channel for the sap around that
    for a, b in (((-49, 15, 1), (-48, 77, 5)), ((-49, 76, 1), (0, 78, 5)), ((-49, 14, 1), (0, 16, 4))):
        dead.box(a, b, BROWN[1])
    sap.box((-53, 11, 1), (-49, 82, 4), SAP)
    sap.box((-53, 78, 1), (0, 82, 5), SAP)
    sap.box((-53, 11, 1), (0, 14, 5), SAP)
    # The posts: sap between two strands of wood
    dead.box((-65, 11, -4), (-53, 82, 3), DARKEST)
    sap.box((-61, 13, 3), (-56, 81, 4), SAP)
    y0, y1 = 9 * U, 85 * U
    for side in (1, -1):
        weave(wood, 5, 4.5 * U, 2.35 * U, lambda t, across, out: (-58.5 * U + across, y0 + (y1 - y0) * t, side * (5.6 * U + out)), side)
    # The cap: a beam with a step below it and one on top, and the same weave along it
    slab(dead, (-66, 82, -8), (0, 84, 8), DARK_LIGHT, BROWN[2], DARKEST)
    dead.box((-68, 84, -8), (0, 93, 6), DARKEST)
    slab(dead, (-70, 93, -9), (0, 96, 9), DARK, BROWN[2], DARKEST)
    sap.box((-62, 87, 6), (-8, 90, 7), SAP)
    weave(wood, 6, 2.9 * U, 1.75 * U, lambda t, across, out: ((-64 + 56 * t) * U, 88.5 * U + across, 7.6 * U + out))
    # Roots that hold on to the plinth
    for points, radii in (([(-3.65, 1.15, .3), (-3.95, .75, .5), (-4.35, .3, .55), (-4.75, -.3, .5)], [.26, .22, .17, .1]),
                          ([(-3.6, 1.05, .35), (-3.75, .68, .62), (-3.8, .3, .8), (-3.95, -.3, .95)], [.24, .2, .16, .1]),
                          ([(-3.5, 1.0, .35), (-3.1, .66, .58), (-2.6, .5, .66), (-2.2, .2, .76), (-2.0, -.3, .85)], [.22, .17, .14, .11, .08]),
                          ([(-2.85, .56, .62), (-2.1, .66, .58), (-1.5, .6, .6), (-1.15, .28, .72), (-1.0, -.3, .8)], [.11, .11, .1, .09, .07]),
                          ([(-3.65, 1.1, -.3), (-4.0, .7, -.42), (-4.4, .25, -.45), (-4.7, -.3, -.4)], [.24, .2, .15, .1]),
                          ([(-3.5, 1.0, -.3), (-3.0, .6, -.5), (-2.4, .35, -.6), (-2.1, -.3, -.7)], [.22, .17, .12, .08])):
        wood.limb(points, radii, bark(CREAM))
    # Boughs that rise from the posts into the crown
    for points, radii in (([(-3.65, 5.0, .15), (-3.98, 5.45, .28), (-4.1, 5.9, .2), (-3.8, 6.3, .1)], [.24, .2, .16, .1]),
                          ([(-4.05, 5.6, .25), (-4.35, 5.75, .3), (-4.55, 6.0, .25)], [.13, .1, .08])):
        wood.limb(points, radii, bark(CREAM))
    # The tree on the back, from the ground into the crown
    for points, radii in (([(-.25, -.3, -.5), (-.2, 1.2, -.42), (-.25, 2.6, -.42), (-.15, 4.0, -.42), (-.1, 5.0, -.5), (0, 6.6, -.45)], [.34, .24, .21, .2, .19, .14]),
                          ([(-.3, 2.7, -.42), (-1.0, 3.7, -.42), (-1.7, 4.4, -.42), (-2.1, 5.2, -.55), (-2.3, 6.1, -.5)], [.18, .15, .13, .12, .1]),
                          ([(-.2, .8, -.45), (-.8, .4, -.55), (-1.3, -.3, -.7)], [.2, .15, .09])):
        wood.limb(points, radii, bark(CREAM, 5, (.1, .5, -.85)))
    # The light inside it shows through a crack
    for y in range(24, 44):
        wide = 1 + (27 < y < 41) + (30 < y < 37)
        for x in range(-wide, wide):
            for z in range(-12, -6):
                wood.blocks.pop((x, y, z), None)
            sap.blocks[x, y, -7] = SAP
    for grid in (dead, wood, sap):
        grid.mirror()
    for x, y, z in [p for p in wood.blocks if p[1] == -1 and (p[0], 0, p[2]) not in wood.blocks]:
        # A face right on the grass would flicker
        del wood.blocks[x, y, z]
    dead.without(wood, sap)
    sap.without(wood)
    return dead, wood, sap


def moss(dead, wood):
    """Moss on the steps, in long flat patches."""
    out = Grid(U)
    for x0, x1, y, z0, z1 in ((-52, -38, 9, 7, 9), (-46, -30, 5, 9, 11), (-28, -10, 5, 9, 11), (-14, 2, 9, 7, 9)):
        for x in range(x0, x1):
            ends = min(x - x0, x1 - 1 - x)
            for z in range(z0, z1):
                out.blocks[x, y, z] = MOSS[1]
            hang = (0, 1, 1, 3, 2, 1, 2, 4, 2, 1)[(x - x0) % 10] if ends > 1 else 0
            for k in range(hang):
                out.blocks[x, y - k, z1] = MOSS[1] if k < hang - 1 else MOSS[0]
    return out.mirror().without(dead, wood)


# ---------------------------------------------------------------- light
def sap_time(p):
    """How far the sap has run: out along the floor, up in the posts, and in along the cap to the emblem."""
    x = min(abs(p.x) / 3.3, 1)
    if p.y > 5.2:
        return .85 + .15 * min(1, (p.y - 5.2) / 1.2)
    if p.y > 4.85 and abs(p.x) < 3.1:
        return .85 - .2 * x
    if p.y < .95 and abs(p.x) < 3.1:
        return .2 * x
    return .2 + .45 * max(0, min(1, (p.y - .9) / 4.1))


def in_order(part):
    when = [round(sap_time(sum((part.v[j] for j in f), V()) / len(f)), 3) for f in part.f]
    order = sorted(range(len(part.f)), key=lambda i: when[i])
    part.meta["times"] = [when[i] for i in order]
    part.f, part.c = [part.f[i] for i in order], [part.c[i] for i in order]
    # The faces look for their colours in the order of the corners
    return part


def tint_sap(sap):
    """A light core along the middle of each strip."""
    def near(p, dx, dy):
        n = 0
        while n < 6 and (p[0] + dx * (n + 1), p[1] + dy * (n + 1), p[2]) in sap.blocks:
            n += 1
        return n
    tones = {}
    for p in sap.blocks:
        side = min(min(near(p, 1, 0), near(p, -1, 0)), min(near(p, 0, 1), near(p, 0, -1)))
        tones[p] = SAP_CORE if side >= 1 else SAP
    sap.blocks = tones


EMBLEM = V((0, 5.72, .56))


def ring(part, r0, r1, z0, z1, color, light, dark, n=32):
    """A round frame with cut edges, seen from the front and from the side."""
    at = lambda r, a, z: EMBLEM + V((math.cos(a) * r, math.sin(a) * r, z))
    bevel = (r1 - r0) * .3
    line = [(r1, z0), (r1, z1 - bevel), (r1 - bevel, z1), (r0 + bevel, z1), (r0, z1 - bevel), (r0, z0)]
    for i in range(n):
        a, b = TAU * i / n, TAU * (i + 1) / n
        up = math.sin((a + b) / 2)
        core = at((r0 + r1) / 2, (a + b) / 2, z0)
        for k, (p, q) in enumerate(zip(line, line[1:])):
            c = (dark, light if up > -.2 else color, color, dark if up > -.2 else light, dark)[k]
            part.face([at(p[0], a, p[1]), at(p[0], b, p[1]), at(q[0], b, q[1]), at(q[0], a, q[1])], c, core)


def knot_path(size, lean, depth, steps=30, cut=.1):
    """Three pointed loops, as in the Worldknot (see ../worldloom/build.py)."""
    arcs = []
    for k in range(3):
        a, b = math.radians(90 + 120 * k), math.radians(210 + 120 * k)
        middle = (a + b) / 2
        centre = V((math.cos(middle) * lean, math.sin(middle) * lean, 0))
        tip = V((math.cos(a), math.sin(a), 0)) - centre
        turn = (middle + math.pi - math.atan2(tip.y, tip.x) + math.pi) % TAU - math.pi
        start = middle + math.pi - turn
        arcs.append(lambda u, c=centre, r=tip.length, s=start, t=turn:
                    c + V((math.cos(s + 2 * t * u) * r, math.sin(s + 2 * t * u) * r, depth * math.sin(TAU * u))))
    points = []
    for k in range(3):
        here, after = arcs[k], arcs[(k + 1) % 3]
        points += [here(cut + (1 - 2 * cut) * i / steps) for i in range(steps + 1)]
        p, q = here(1 - cut), after(cut)
        reach = (p - q).length * 1.05
        p1, q1 = p + (p - here(1 - cut - .01)).normalized() * reach, q + (q - after(cut + .01)).normalized() * reach
        points += [p * (1 - t) ** 3 + p1 * 3 * t * (1 - t) ** 2 + q1 * 3 * t * t * (1 - t) + q * t ** 3 for t in (i / 8 for i in range(1, 8))]
    return [p * size for p in points]


def emblem(solid, glow):
    """The knot of the worlds in sap, on a round shield."""
    at = lambda r, a, z: EMBLEM + V((math.cos(a) * r, math.sin(a) * r, z))
    ring(solid, .68, .86, -.4, .12, CREAM[2], CREAM[3], CREAM[1])
    for i in range(32):
        solid.face([at(0, 0, 0), at(.72, TAU * i / 32, 0), at(.72, TAU * (i + 1) / 32, 0)], DARKEST, EMBLEM - V((0, 0, 1)))
        solid.face([at(0, 0, -.4), at(.8, TAU * i / 32, -.4), at(.8, TAU * (i + 1) / 32, -.4)], DARK, EMBLEM)
    points = [EMBLEM + p + V((0, -.06, .075)) for p in knot_path(.62, .33, .06)]
    n, width = len(points), .07
    sides = [(points[(i + 1) % n] - points[i - 1]).normalized().cross(V((0, 0, 1))).normalized() * width for i in range(n)]
    up = V((0, 0, .04))
    for i in range(n):
        j = (i + 1) % n
        core = (points[i] + points[j]) / 2 - up
        for e in (1, -1):
            a, b = points[i] + sides[i] * e, points[j] + sides[j] * e
            glow.face([a, b, points[j] + sides[j] * e * .35 + up, points[i] + sides[i] * e * .35 + up], SAP if e > 0 else SAP_EDGE, core)
            glow.face([a, b, b - up * 2, a - up * 2], SAP_EDGE, core)
        glow.face([points[i] + sides[i] * .35 + up, points[j] + sides[j] * .35 + up, points[j] - sides[j] * .35 + up, points[i] - sides[i] * .35 + up], SAP_CORE, core)


def jewel(solid, gems, x, y, z, w, h):
    """A cut amber stone in a setting of light wood."""
    spot = V((x, y, z))
    points = [V((math.cos(TAU * (k + .5) / 8) * w, math.sin(TAU * (k + .5) / 8) * h, 0)) for k in range(8)]
    table = V((0, 0, min(w, h) * .55))
    for k in range(8):
        p, q = points[k], points[(k + 1) % 8]
        up = (p + q).normalized().dot(V((-.35, .9, 0)))
        gems.face([spot + p, spot + q, spot + q * .52 + table, spot + p * .52 + table], AMBER_LIGHT if up > .5 else AMBER if up > -.5 else AMBER_DARK, spot - table)
        gems.face([spot + p * .52 + table, spot + q * .52 + table, spot + table], mix(AMBER, AMBER_LIGHT, .75 if up > 0 else .4), spot - table)
        solid.face([spot + p * 1.38 - table * .5, spot + q * 1.38 - table * .5, spot + q * .97 + table * .3, spot + p * .97 + table * .3],
                   CREAM[3] if up > 0 else CREAM[1], spot - table)
        solid.face([spot + p * 1.38 - table * .5, spot + q * 1.38 - table * .5, spot + q * 1.38 - V((0, 0, .3)), spot + p * 1.38 - V((0, 0, .3))], CREAM[1], spot)


JEWELS = [(0, EMBLEM.y - .06, EMBLEM.z + .1, .11, .11)] + [(s * x, y, z, w, h) for s in (1, -1) for x, y, z, w, h in ((POST + .05, 5.05, .7, .19, .19), (POST + .03, 1.0, .72, .15, .15))]


def build_bloom():
    """Light that fades out around the strips and the emblem. It stays off the middle of the screen, where the text is."""
    shine = Crisp("shine", "translucent")
    color = (70, 255, 120)

    def fade(points, near, far):
        shine.face(points, [color + (near,)] * 2 + [color + (far,)] * 2, V((0, 2.8, -9)))

    x, low, high = 51 * U, 13 * U, 80 * U
    for near, reach in ((70, .3), (34, .75)):
        for s in (1, -1):
            fade([(s * x, low, .34), (s * x, high, .34), (s * (x + reach), high + reach, .34), (s * (x + reach), low - reach, .34)], near, 0)
        fade([(-x, high, .34), (x, high, .34), (x + reach, high + reach, .34), (-x - reach, high + reach, .34)], near, 0)
        fade([(-x, low, .34), (x, low, .34), (x + reach, low - reach, .34), (-x - reach, low - reach, .34)], near, 0)
    # Only a breath of it on the screen, up to where the buttons begin
    for s in (1, -1):
        fade([(s * x, low, .33), (s * x, high, .33), (s * 2.88, high - .33, .14), (s * 2.88, low + .3, .14)], 60, 0)
    fade([(-x, high, .33), (x, high, .33), (2.88, high - .33, .14), (-2.88, high - .33, .14)], 60, 0)
    fade([(-x, low, .33), (x, low, .33), (2.88, low + .3, .14), (-2.88, low + .3, .14)], 60, 0)

    for r0, r1, alpha, z in ((.7, .3, 46, .125), (.82, 1.7, 60, .02)):
        for k in range(24):
            at = lambda r, k: EMBLEM + V((math.cos(TAU * k / 24) * r, math.sin(TAU * k / 24) * r, z))
            # Not down to the title
            low = lambda k: r1 if k % 24 <= 12 or r1 < 1 else r1 - (r1 - 1) * -math.sin(TAU * k / 24)
            shine.face([at(r0, k), at(r0, k + 1), at(low(k + 1), k + 1), at(low(k), k)], [color + (alpha,)] * 2 + [color + (0,)] * 2, EMBLEM - V((0, 0, 9)))
    for x, y, z, w, h in JEWELS:
        for k in range(8):
            a, b = TAU * k / 8, TAU * (k + 1) / 8
            at = lambda a: V((x + math.cos(a) * w * 2.3, y + math.sin(a) * h * 2.3, z + .1))
            shine.face([V((x, y, z + .13)), at(a), at(b)], [AMBER + (90,), AMBER + (0,), AMBER + (0,)], V((x, y, z - 9)))
    return [shine]


# ---------------------------------------------------------------- what grows on it, in eighths of a block
E = 1 / 8
# So that no leaf lies in the same plane as the frame or as those of another group
OFF = lambda n: (.004 * n, .021 + .005 * n, .017 + .006 * n)
# The groups that sway, and the point around which each does
LEAVES = [("crown", (0, 5.6, 0)), ("crown_left", (-3.3, 5.4, 0)), ("crown_right", (3.3, 5.4, 0)),
          ("vines_left", (-4.0, 5.3, .5)), ("vines_right", (4.0, 5.3, .5)), ("flowers_left", (-3.9, 0, .8)), ("flowers_right", (3.9, 0, .8))]


def clump(x, y, z):
    """The same number from 0 to 1 for a small bunch of leaves."""
    return ((x // 2 * 73856093) ^ (y // 2 * 19349663) ^ (z // 2 * 83492791)) % 1000 / 1000


def cloud(grid, clouds, flat=.62):
    """Heaps of leaves: dark below and light on top, in bunches."""
    for cx, cy, cz, size in clouds:
        n = int(size / E) + 2
        mx, my, mz = round(cx / E), round(cy / E), round(cz / E)
        for x in range(mx - n, mx + n + 1):
            for y in range(my - n, my + n + 1):
                for z in range(mz - n, mz + n + 1):
                    p = V(((x + .5) * E - cx, ((y + .5) * E - cy) / flat, ((z + .5) * E - cz) / .78))
                    d = p.length / size
                    if d < .9 or d < 1.04 and clump(x + 40, y + 7, z + 3) > .5:
                        level = 1.3 + p.y / size * 2 + (clump(x, y, z) - .5) * .7
                        color = LEAF[max(0, min(3, round(level)))]
                        old = grid.blocks.get((x, y, z))
                        if old is None or LEAF.index(old) < LEAF.index(color):
                            grid.blocks[x, y, z] = color


def blossoms(grid, places):
    """Pink blossoms of the World Tree on the front of the leaves, five petals around a light middle."""
    for x, y in places:
        column = [z for i, j, z in grid.blocks if (i, j) == (x, y)]
        if column:
            z = max(column) + 1
            for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                grid.blocks[x + i, y + j, z] = PINK[1 if j >= 0 else 0]
                grid.blocks[x + i, y + j, z - 1] = PINK[0]
            grid.blocks[x, y, z] = PINK[2]


def crown_clear(p):
    """Leaves stay behind the emblem and above the cap."""
    x, y, z = ((c + .5) * E for c in p)
    if math.hypot(x, y - EMBLEM.y) < .86 and z > -.1:
        return False
    return y > 5.3 or abs(x) > 4.05


def build_leaves():
    groups = {name: ([Grid(E), Grid(E)]) for name, _ in LEAVES}
    middle, side = groups["crown"][0], groups["crown_left"][0]
    cloud(middle, [(0, 6.42, -.12, .86), (-.95, 6.3, -.05, .74), (-1.75, 6.15, .02, .74), (-2.4, 6.0, .08, .5)])
    middle.mirror()
    cloud(side, [(-2.95, 6.12, .02, .72), (-3.7, 6.12, .02, .8), (-4.3, 5.85, .05, .56), (-3.3, 5.98, .3, .5)])
    for grid in (middle, side):
        grid.blocks = {p: c for p, c in grid.blocks.items() if crown_clear(p)}
    blossoms(middle, [(s, y) for x, y in ((8, 53), (13, 50), (17, 53), (5, 56)) for s in (x, -1 - x)])
    blossoms(side, [(-22, 50), (-27, 53), (-31, 50), (-35, 48), (-24, 47)])
    vines, berries = groups["vines_left"]
    for x, top, z, long in ((-36, 46, 3, 15), (-33, 45, 6, 6), (-27, 46, 6, 6)):
        for k in range(long):
            y = top - k
            vines.blocks[x, y, z] = LEAF[1]
            if k % 2 == 0 and k < long - 1:
                way = 1 if k % 4 else -1
                vines.blocks[x + way, y, z] = LEAF[2]
                vines.blocks[x + way, y + 1, z] = LEAF[3]
            if k % 5 == 4 or k == long - 1:
                berries.blocks[x, y, z + 1] = AMBER_LIGHT
                berries.blocks[x, y - 1, z + 1] = berries.blocks[x, y - 1, z] = AMBER
    vines.without(berries)
    beds, _ = groups["flowers_left"]
    for x, z, high in ((-38, 5, 9), (-35, 8, 6), (-41, 1, 6)):
        for y in range(-3, high):
            beds.blocks[x, y, z] = LEAF[2]
        beds.blocks[x + 1, 1, z] = beds.blocks[x - 1, 2, z] = LEAF[3]
        for i in (-1, 0, 1):
            for j in (0, 1, 2):
                for k in (-1, 0, 1):
                    if abs(i) + abs(j - 1) + abs(k) < 3:
                        beds.blocks[x + i, high + j, z + k] = ALLIUM[j]
    for left, right in (("crown_left", "crown_right"), ("vines_left", "vines_right"), ("flowers_left", "flowers_right")):
        for a, b in zip(groups[left], groups[right]):
            b.blocks = {(-1 - x, y, z): c for (x, y, z), c in a.blocks.items()}
    meshes = {}
    for n, (name, pivot) in enumerate(LEAVES):
        solid, glow = Crisp("leaves", "solid", lift=LIFT, pivot=pivot), Crisp("berries", "glow", pivot=pivot)
        groups[name][0].add_to(solid, shift=OFF(n))
        groups[name][1].add_to(glow, shift=OFF(n))
        meshes[f"teleport_board_leaves_{n}"] = [p for p in (solid, glow) if p.f]
    return meshes


# ---------------------------------------------------------------- everything together
def build():
    dead, wood, sap = build_frame()
    tint_sap(sap)
    green = moss(dead, wood)
    screen, frame, bark_, soft = (Crisp(n, "solid", lift=LIFT) for n in ("screen", "frame", "bark", "moss"))
    screen.shade = lambda n: 1
    light, gems = Crisp("sap", "glow", pulse=True), Crisp("gems", "glow")
    x, low, high, z = SCREEN
    screen.face([(-x, low, z), (x, low, z), (x, high + .05, z), (-x, high + .05, z)], SCREEN_COLOR, (0, 0, -9))
    dead.add_to(frame, [wood, sap])
    wood.add_to(bark_, [dead, sap], before=[dead, sap])
    sap.add_to(light, [dead, wood], most=3)
    green.add_to(soft, [dead])
    emblem(frame, light)
    for spot in JEWELS:
        jewel(bark_, gems, *spot)
    return {"teleport_board": [screen, frame, bark_, soft], "teleport_board_glow": [in_order(light), gems], "teleport_board_bloom": build_bloom(), **build_leaves()}


def main():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    objects = {}
    for name, parts in build().items():
        objects[name] = kit.to_blender(name, parts, (0, 0, 0))
        kit.export(name, objects[name])
        print("   ", {p.meta["name"]: len(p.f) for p in parts})
    sc = bpy.context.scene
    sc.name = "Teleportation Board"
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
    cam.location, cam.rotation_euler = (0, -14, 3), (math.pi / 2, 0, 0)
    sc.render.engine = "CYCLES"
    sc.cycles.device, sc.cycles.samples = "CPU", 16
    sc.cycles.transparent_max_bounces = 24
    sc.cycles.use_denoising = False
    bpy.context.preferences.filepaths.save_version = 0
    bpy.ops.wm.save_as_mainfile(filepath=str(HERE / "teleport_board.blend"), compress=True)
    if os.environ.get("PREVIEW"):
        import preview
        preview.render(os.environ["PREVIEW"])


if __name__ == "__main__":
    main()
