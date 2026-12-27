#!/usr/bin/env python3
"""Builds the Stone Ravager pickaxe and the block of stone in the picture of its ability.

Run with no arguments:  python3 art/build_stone_ravager.py
Writes art/stone_ravager.blend, and stone_ravager.json, stone_ravager_icon.json and stone_block.json in
src/client/resources/assets/rex/prism_meshes.

The outlines are traced from the pickaxe's icon on the REx wiki, in pixels of that picture (1932 wide), and turned so that
the handle is upright: the blades point to +X, and the middle of the grip is at the origin. Axes are as in build_prism.py.
"""
import math

import bpy
import build_prism as kit
from build_prism import Part, V, TAU, mix

NAME = "stone_ravager"
BLOCK = 950  # pixels of the icon
TILT = math.radians(8.49)

# The tones of each material by where a face points: up, slanted up, to the side, slanted down, down
TONES = {
    "stone": ((112, 125, 160), (138, 154, 192), (90, 102, 137), (60, 69, 99), (45, 52, 76)),
    "groove": ((58, 66, 95), (58, 66, 95), (44, 50, 75), (38, 43, 66), (38, 43, 66)),
    "wood": ((126, 73, 60), (126, 73, 60), (112, 64, 54), (92, 50, 43), (84, 45, 39)),
    "wrap_dark": ((78, 40, 35),) * 5,
    "wrap_light": ((150, 90, 74),) * 5,
    "leather": ((204, 160, 131), (196, 152, 124), (180, 137, 110), (150, 110, 87), (134, 97, 77)),
    "leather_light": ((218, 176, 146), (214, 172, 142), (202, 158, 129), (170, 128, 102), (150, 110, 87)),
    "leather_dark": ((172, 130, 104), (172, 130, 104), (154, 114, 91), (132, 96, 76), (118, 85, 67)),
}
CRACK, CHIP = (36, 41, 63), (158, 173, 214)
PALE = ((214, 222, 244), (206, 215, 240), (164, 175, 208), (122, 132, 166), (100, 109, 142))
for step in range(5):  # thorns and blades get paler towards their tips
    TONES[f"horn{step}"] = tuple(mix(a, b, (step / 4) ** 1.6 * .75) for a, b in zip(TONES["stone"], PALE))


class Cut(Part):
    """Flat colours with crisp steps, as if every face was cut: the name of a material stands for its tones."""
    def face(self, pts, col, away=None):
        if isinstance(col, str):
            pts = [V(p) for p in pts]
            if len(pts) == 4:
                n = (pts[1] - pts[0]).cross(pts[3] - pts[0])
                if n.length > 1e-9 and abs((pts[2] - pts[0]).dot(n.normalized())) > 1e-3:
                    # Not flat: two faces with an edge between them
                    self.face([pts[0], pts[1], pts[3]], col, away)
                    self.face(pts[1:], col, away)
                    return
                n = (pts[2] - pts[0]).cross(pts[3] - pts[1])
            else:
                n = (pts[1] - pts[0]).cross(pts[2] - pts[0])
            if away is not None and n.dot(sum(pts, V()) / len(pts) - V(away)) < 0:
                n = -n
            y = n.normalized().y
            col = TONES[col][0 if y > .85 else 1 if y > .25 else 2 if y > -.25 else 3 if y > -.8 else 4]
        super().face(pts, col, away)

    def shade(self, n):
        return 1.0


def at(x, y):
    """A pixel of the icon as a place in the model."""
    dx, dy = x - 826, y - 1335
    return V(((dx * math.cos(TILT) - dy * math.sin(TILT)) / BLOCK, -(dx * math.sin(TILT) + dy * math.cos(TILT)) / BLOCK, 0))


def out(p, z):
    return V((p.x, p.y, z))


def blade(part, tops, bottoms, thick):
    """A horn with a flat back, wide shoulders and a sharp edge below."""
    rings, last = [], len(tops) - 1
    for i, (t, b) in enumerate(zip(tops, bottoms)):
        t, b = at(*t), at(*b)
        # Wide and narrow in turn, as knapped flint
        w = thick * (1 - i / last) ** .8 * (1.0 if i % 2 else .9) + .004
        shoulder, low = t.lerp(b, .2 if i % 2 else .27), t.lerp(b, .68 if i % 2 else .8)
        rings.append([out(t, w * .4), out(shoulder, w), out(low, w * .92), b, out(low, -w * .92), out(shoulder, -w), out(t, -w * .4)])
    part.loft(rings, lambda i, j: f"horn{max(0, round((i + 1) / last * 4 - .6))}")


def thorn(part, ups, downs, depth=.46):
    """A claw with a ridge along each side."""
    rings = []
    for u, d in zip(ups, downs):
        u, d = at(*u), at(*d)
        w = (u - d).length * depth
        rings.append([u, out(u.lerp(d, .55), w), d, out(u.lerp(d, .55), -w)])
    part.loft(rings, lambda i, j: f"horn{min(4, i + 1)}")


def slab(x, lo, hi, z, cut, chips=(0, 0, 0, 0)):
    """An upright rectangle with cut corners, across X. Chips are taken off the corners on top and below, front and back."""
    a, b, c, d = (cut + chip for chip in chips)
    return [V((x, hi, z - a)), V((x, hi - a, z)), V((x, lo + b, z)), V((x, lo, z - b)),
            V((x, lo, c - z)), V((x, lo + c, -z)), V((x, hi - d, -z)), V((x, hi, d - z))]


def head(part, x0, x1, lo, hi, z, cut):
    """A block of stone with a collar round the root of its blade."""
    w, c = x1 - x0, cut
    part.loft([
        slab(x0, lo + c, hi - c, z - c, c * .8),
        slab(x0 + c, lo, hi, z, c),
        slab(x0 + w * .22, lo, hi + c * .12, z, c, (0, 0, c * .9, 0)),
        slab(x0 + w * .30, lo, hi + c * .15, z, c, (c * 1.2, 0, 0, 0)),
        slab(x0 + w * .37, lo, hi + c * .1, z, c, (0, c * .9, 0, 0)),
        slab(x0 + w * .52, lo, hi, z, c, (0, 0, 0, c * 1.1)),
        slab(x0 + w * .64, lo, hi, z, c),
        slab(x0 + w * .69, lo + c * .5, hi - c * .5, z - c * .5, c)], "stone")
    part.loft([slab(x, lo + c * .5, hi - c * .5, z - c * .5, c) for x in (x0 + w * .66, x0 + w * .78)], "groove", (False, False))
    out_ = c * .5
    part.loft([
        slab(x0 + w * .74, lo, hi, z, c),
        slab(x0 + w * .77, lo - out_, hi + out_, z + out_, c),
        slab(x0 + w * .85, lo - out_, hi + out_, z + out_, c, (0, c * .5, c * .5, 0)),
        slab(x0 + w * .92, lo - out_, hi + out_, z + out_, c),
        slab(x1, lo + c, hi - c, z - c, c)], "stone")


def crack(part, points, width, z):
    """A dark line in the side of the stone with a lit lower lip, thinner towards its end. On both sides."""
    ps = [V((x, y, 0)) for x, y in points]
    def ribbon(lift, wide, col, proud):
        for side in (1, -1):
            rows = []
            for i, p in enumerate(ps):
                d = (ps[min(i + 1, len(ps) - 1)] - ps[max(i - 1, 0)]).normalized()
                n = V((-d.y, d.x, 0)) * (wide * (1 - i / (len(ps) - 1)) + .0012)
                rows.append((out(p + n + V((0, lift, 0)), side * (z + proud)), out(p - n + V((0, lift, 0)), side * (z + proud))))
            for (a, b), (c, d) in zip(rows, rows[1:]):
                part.face([a, b, d, c], col, (0, 0, 0))
    ribbon(-width * 1.1, width * .8, CHIP, .0015)
    ribbon(0, width, CRACK, .003)


def shaft(part, y0, y1, r, sides=8):
    """Wound with bark: bands of different heights with dark gaps, all a little slanted."""
    ring = lambda y, r: [V((r * math.cos(TAU * (j + .5) / sides), y + .14 * r * math.cos(TAU * (j + .5) / sides), r * math.sin(TAU * (j + .5) / sides)))
                         for j in range(sides)]
    heights, y, i = (.052, .034, .061, .043), y0, 0
    while y < y1 - 1e-6:
        top = min(y1, y + heights[i % 4])
        if y1 - top < .02:
            top = y1
        part.loft([ring(y, r * .9), ring(y + .008, r * .9)], "wrap_dark", (False, False))
        part.loft([ring(y + .008, r * .9), ring(y + .012, r), ring(top - .008, r), ring(top, r * .9)],
                  lambda k, j: ("wood", "wood", "wrap_light")[k], (False, False))
        y, i = top, i + 1


def build_pick(icon=False):
    """The icon is a stouter one, so that it is still easy to make out when it is only 16 pixels large."""
    stone, handle = Cut("stone", "solid"), Cut("handle", "solid")

    # The large head
    blade(stone, ((806, 316), (960, 324), (1100, 344), (1240, 371), (1380, 400), (1500, 429), (1600, 460), (1670, 487), (1704, 505)),
          ((820, 541), (960, 513), (1085, 494), (1210, 479), (1340, 470), (1465, 474), (1575, 490), (1650, 503), (1699, 512)), .098)
    head(stone, -.18, .165, .797, 1.083, .135, .03)
    thorn(stone, ((624, 335), (616, 230), (604, 165), (592, 104)), ((728, 325), (694, 220), (652, 150), (600, 102)))
    thorn(stone, ((612, 340), (540, 292), (480, 266), (407, 243)), ((525, 385), (482, 322), (440, 285), (403, 249)))
    thorn(stone, ((535, 442), (470, 470), (405, 520), (357, 568)), ((548, 542), (470, 547), (415, 558), (358, 576)))
    thorn(stone, ((548, 580), (526, 612), (508, 640), (492, 668)), ((604, 600), (562, 632), (527, 660), (496, 674)))
    crack(stone, ((-.07, 1.052), (-.045, 1.0), (-.075, .96), (-.05, .905), (-.062, .885)), .0065, .135)
    crack(stone, ((-.055, .968), (-.02, .945), (-.005, .915)), .004, .135)
    crack(stone, ((-.15, .83), (-.125, .87), (-.13, .895)), .005, .135)
    large = len(stone.v)

    # The small one
    blade(stone, ((800, 690), (900, 686), (1000, 696), (1100, 716), (1190, 741), (1270, 768), (1335, 793), (1384, 811)),
          ((806, 832), (905, 814), (990, 804), (1080, 800), (1170, 803), (1255, 809), (1325, 816), (1378, 820)), .068)
    head(stone, -.112, .098, .512, .7, .096, .022)
    thorn(stone, ((700, 690), (650, 664), (615, 651), (574, 641)), ((650, 735), (622, 692), (602, 669), (573, 647)))
    thorn(stone, ((658, 726), (590, 748), (540, 785), (494, 823)), ((668, 820), (600, 818), (550, 820), (496, 830)))
    crack(stone, ((-.05, .68), (-.03, .64), (-.05, .605), (-.035, .575)), .005, .096)

    # Sockets that hold the shaft
    for y0, y1 in ((.77, .81), (.69, .722)):
        stone.lathe([(y0, .056), (y0 + .008, .07), (y1 - .008, .07), (y1, .056)], 8, "stone")
    stone.lathe([(.488, .05), (.496, .064), (.53, .064)], 8, "stone")

    # Handle: shaft, flared grip, shaft and pommel
    shaft(handle, .71, .785, .05)
    shaft(handle, .2, .5, .05)
    shaft(handle, -.35, -.15, .045)
    grain = lambda i, j: ("leather_light", "leather", "leather", "leather_dark")[(j + (i % 3 == 2)) % 4]
    handle.lathe([(.178, .058), (.188, .076), (.21, .076), (.224, .06), (.226, .03)], 8, lambda i, j: "leather_light" if j % 2 else "leather")
    handle.lathe([(-.17, .03), (-.172, .054), (-.155, .064), (-.08, .054), (.0, .047), (.09, .052), (.18, .062)], 8, grain)
    handle.lathe([(-.56, .03), (-.553, .052), (-.52, .076), (-.488, .08), (-.445, .06), (-.38, .053), (-.32, .054), (-.312, .03)], 8, grain)
    if icon:
        for i, v in enumerate(stone.v):
            size, y = (1.25, .94) if i < large else (1.22, .6)
            stone.v[i] = V((v.x * size, (v.y - y) * size + y, v.z * size))
        for i, v in enumerate(handle.v):
            handle.v[i] = V((v.x * 1.45, v.y if v.y > .5 else .5 + (v.y - .5) * .8, v.z * 1.45))
    return [stone, handle]


def build_block():
    """One block of stone, tinted, with a cut edge that catches the light."""
    part = Cut("stone", "solid", tinted=True)
    cut = .07
    TONES["block"] = ((236,) * 3, (255,) * 3, (186,) * 3, (140,) * 3, (120,) * 3)
    part.loft([slab(-.5, -.5 + cut, .5 - cut, .5 - cut, cut * .6), slab(-.5 + cut, -.5, .5, .5, cut), slab(.5 - cut, -.5, .5, .5, cut),
               slab(.5, -.5 + cut, .5 - cut, .5 - cut, cut * .6)], "block")
    return [part]


def main():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    kit.export(NAME, kit.to_blender(NAME, build_pick(), (0, 0, 0)))
    kit.export(f"{NAME}_icon", kit.to_blender(f"{NAME}_icon", build_pick(icon=True), (3.6, 0, 0)))
    kit.export("stone_block", kit.to_blender("stone_block", build_block(), (2, 0, 0)))
    kit.save("Stone Ravager", NAME)


if __name__ == "__main__":
    main()
