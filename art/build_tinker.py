#!/usr/bin/env python3
"""Builds the tinker Juno Quill, a heron: her shape and her textures. Needs Pillow and numpy.

Run with no arguments:  python3 art/build_tinker.py
Writes TinkerShape.java and textures/entity/tinker*.png. Everything works as in build_blacksmith.py, which this uses: the names of
the parts, where a hand holds something, and two pixels for each unit. Her shoulders are 0.72 times as wide as his.

With a path, it also draws a picture of her there:  python3 art/build_tinker.py /tmp/tinker.png
"""
import sys

import numpy as np
from PIL import Image

import build_blacksmith as kit
from build_blacksmith import AROUND, BRASS, IRON, LEATHER, LENS, Box, Part, both, dot, letters, pixels, ramp

JAVA = kit.JAVA.with_name("TinkerShape.java")

FEATHER = ramp("26313f 3a4a5e 536880 7188a0 95abbf")
DARK = ramp("0c1118 161e2a 232f3f 35455a")
WHITE = ramp("8b9aa8 b4c1cb d6dfe5 eef3f5 ffffff")
BEAK = ramp("6d3508 a85a10 dc8a1c f7b53a ffdc7a")
EYE = ramp("8a5a08 d89a14 ffd23c fff0a0")
JACKET = ramp("0a2f38 0f4650 17636c 23858a 3bb0ac")
SCARF = ramp("6e1a12 a02c1a d2482a f07444 ffa36e")
CANVAS = ramp("4b3b28 6f5838 947850 b89c6e d8c193")
TROUSER = ramp("231c22 352b33 4b3e48 665661")
LEG = ramp("5a3a10 8b5d18 bd8526 e0ab46")
GLOVE = ramp("22160f 3b271a 5a3d28 7b573a 9d7550")
WIND = ramp("0b4a55 138a90 2fd6cc 8ff7ea e6fffb")

PARTS = [
    Part("hips", None, (0, 13, 0),
         Box("trunk", -4, 0, -3, 8, 2.5, 6),
         Box("belt", -4.5, -1, -3.5, 9, 2, 7, 0.15),
         Box("buckle", -1.25, -1.25, -4.25, 2.5, 2.5, 1),
         Box("pouch", 3.8, 0.2, -2.5, 2.5, 4, 4),
         Box("pouch_flap", 3.8, 0.2, -2.5, 2.5, 1.5, 4, 0.3)),
    Part("skirt", "hips", (0, 0.5, -3.4),
         Box("skirt", -4, 0, -0.5, 8, 5.5, 1),
         Box("skirt_pocket", -3, 1.5, -1, 6, 3, 1),
         Box("pencil", -2.2, 0, -0.9, 1, 3, 0.5),
         Box("ruler", 0.6, -0.5, -0.9, 1.5, 3, 0.5)),
    Part("tail", "hips", (0, -0.5, 2.8),
         Box("tail", -3, 0, 0, 6, 8, 1),
         Box("tail_long", -2, 1, -0.6, 4, 10, 1)),
    *both("leg", None, (-2.2, 14, 0), lambda: [
        Box("trouser", -2, 0, -2, 4, 4.5, 4, 0.2),
        Box("trouser_cuff", -2, 3.5, -2, 4, 1.5, 4, 0.5),
        Box("shin", -0.75, 4.5, -0.75, 1.5, 5, 1.5),
        Box("knee", -1, 6.5, -1, 2, 1.5, 2),
        Box("foot", -1.5, 9, -4, 3, 1, 5),
        Box("toe", -2.5, 9, -4.5, 1, 1, 3.5),
        Box("toe", 1.5, 9, -4.5, 1, 1, 3.5),
        Box("heel", -0.5, 9, 1, 1, 1, 2)], turn=(0, 7, 0)),

    Part("torso", None, (0, 13, 0),
         Box("chest", -5, -12, -3, 10, 7, 6),
         Box("belly", -4, -5.5, -3, 8, 6, 6),
         Box("hem", -4, -2.5, -3, 8, 2.5, 6, 0.45),
         Box("neck", -1.75, -18, -2, 3.5, 7, 3.5),
         Box("scarf", -3, -13.5, -3.2, 6, 2.5, 6, 0.2),
         Box("knot", -2.8, -12.4, -4.4, 2.5, 2.5, 1.5)),
    Part("scarf_end", "torso", (-1.6, -10.4, -3.9), Box("scarf_end", -1, 0, -0.5, 2, 5, 0.5), turn=(-6, 0, 8)),
    Part("streamer", "torso", (1.6, -12.4, 3),
         Box("streamer", -1.25, 0, 0, 2.5, 10, 0.5), turn=(24, 0, -10)),
    *both("lapel", "torso", (-1.4, -12, -3.1), lambda: [Box("lapel", -2.5, 0, -0.5, 2.5, 6, 0.5, 0.05)], turn=(0, 0, 10)),

    Part("head", "torso", (0, -17, -0.5),
         Box("head", -3.5, -6, -4, 7, 6, 7),
         Box("nape", -2.5, -4.5, 2.5, 5, 4.5, 1.5),
         Box("strap", -3.5, -5.6, -4, 7, 1.5, 7, 0.3)),
    Part("beak", "head", (0, -2.2, -4),
         Box("beak", -1.25, -1, -4.5, 2.5, 1.5, 4.5),
         Box("beak_ridge", -0.75, -1.5, -3, 1.5, 1, 3),
         Box("beak_tip", -0.75, -0.7, -9, 1.5, 1, 4.5)),
    Part("jaw", "head", (0, -1.7, -3.6),
         Box("jaw", -1, 0, -4.5, 2, 1, 4.5),
         Box("jaw_tip", -0.5, 0, -8.3, 1, 0.6, 4),
         Box("throat", -0.8, -0.2, -3.5, 1.6, 0.4, 3.5)),
    Part("goggles", "head", (0, -5.6, -4.1),
         Box("goggles", -3.6, -1.75, -1.5, 3.5, 3.5, 1.5),
         Box("goggles", 0.1, -1.75, -1.5, 3.5, 3.5, 1.5),
         Box("goggles_bridge", -0.5, -0.5, -1.2, 1, 1, 1)
         , turn=(-14, 0, 0)),
    *both("brow", "head", (-2.2, -3.8, -4), lambda: [Box("brow", -1.4, -0.5, -0.5, 2.8, 0.75, 0.75, 0.05)], turn=(0, 0, 0)),
    *both("eye", "head", (-2.4, -2.6, -4.05), lambda: [Box("eye", -0.5, -0.5, 0, 1, 1, 0.5)]),
    *both("lid", "head", (-2.4, -3.5, -4.1), lambda: [Box("lid", -1, 0, 0, 2, 1.75, 0.5)]),
    Part("crest", "head", (0, -5, 2.6),
         Box("crest", -1, -0.6, -1, 2, 1.2, 6),
         Box("plume", -0.75, -0.2, 4, 1.5, 0.8, 5)
         , turn=(-14, 0, 0)),
    *both("side_plume", "head", (-1.6, -4.4, 3), lambda: [Box("side_plume", -0.5, -0.5, -0.5, 1, 1, 6.5)], turn=(-26, -10, 0)),

    # Arms. The hands' origin is where the wrench lies in them
    *both("arm", "torso", (-6.48, -11, 0), lambda: [
        Box("sleeve", -1.75, -1.5, -1.75, 3.5, 7.5, 3.5, 0.15),
        Box("pad", -1.75, -1.5, -1.75, 3.5, 2.5, 3.5, 0.45)]),
    *both("forearm", "right_arm", (0, 5.5, 0), lambda: [
        Box("forearm", -1.5, -1, -1.5, 3, 6, 3, 0.1),
        Box("roll", -1.5, -1.2, -1.5, 3, 1.5, 3, 0.5),
        # Behind, so that it hangs down when she lifts a hand
        Box("wing", -0.5, -1, 1, 1, 6, 3.5),
        Box("wing_long", -0.25, 0.5, 3, 0.5, 6, 3)]),
    *both("hand", "right_forearm", (0, 7.5, 0), lambda: [Box("cuff", -1.75, -3.5, -1.75, 3.5, 2, 3.5, 0.4)]),
    *both("fist", "right_hand", (0, 0, 0), lambda: [
        Box("fist", -1.75, -1.75, -1.75, 3.5, 3.5, 3.5, 0.05),
        Box("thumb", 0.8, -1.2, -2.6, 1.2, 1.6, 2)]),
    *both("palm", "right_hand", (0, 0, 0), lambda: [
        Box("palm", -1.75, -1.75, -0.75, 3.5, 3, 1.5),
        Box("fingers", -1.75, 1.25, -0.75, 3.5, 2.5, 1.2),
        Box("open_thumb", 1.4, -1.2, -1, 1.2, 2.5, 1.2)]),
    Part("finger", "left_hand", (0.3, 1.3, -0.9), Box("finger", -0.75, 0, -0.75, 1.5, 4, 1.5)),

    # Her wrench. What it turns is 9.5 units from the hand
    Part("hammer", None, (0, 0, 0),
         Box("handle", -0.75, -0.6, -6.5, 1.5, 1.2, 9.5),
         Box("grip", -0.75, -0.6, -1.5, 1.5, 1.2, 4.5, 0.25),
         Box("wrench_head", -2, -0.9, -8.5, 4, 1.8, 2.5),
         Box("prong", -2.25, -0.9, -10.8, 1.25, 1.8, 2.5),
         Box("prong", 1, -0.9, -10.8, 1.25, 1.8, 2.5, 0, True)),
    # A screwdriver, which stays on the belt
    Part("tongs", None, (0, 0, 0),
         Box("screwdriver", -0.75, -0.75, -1, 1.5, 1.5, 4),
         Box("blade", -0.35, -0.35, -5, 0.7, 0.7, 4)),
    # What she works on: a small turbine on a stand
    Part("bar", None, (0, 0, 0),
         Box("stand", -3, -0.75, -3, 6, 0.75, 6),
         Box("housing", -2.25, -3.5, -2.25, 4.5, 3, 4.5),
         Box("ring", -2.75, -2.75, -2.75, 5.5, 1, 5.5)),
    Part("fan", "bar", (0, -3.6, 0),
         Box("hub", -0.75, -1.2, -0.75, 1.5, 1.2, 1.5),
         Box("rotor", -3, -0.6, -0.75, 6, 0.4, 1.5),
         Box("rotor_across", -0.75, -0.6, -3, 1.5, 0.4, 6)),
    Part("flash", None, (0, 0, 0),
         Box("flash", -5, -5, 0, 10, 10, 0),
         Box("flash_flat", -6, -0.2, -6, 12, 0, 12)),
]

kit.PARTS = PARTS
kit.SKINS, kit.CORNERS = kit.pack()
kit.SKIN_SHEET, kit.GLOW, kit.HOT = kit.Sheet(), kit.Sheet(), kit.Sheet()
block = kit.block


def side(skin, name):
    return kit.SKIN_SHEET.side(skin, name)


def tones(ramp_):
    return {str(i): c for i, c in enumerate(ramp_)}


def feathers(skin, colors, base, sides=AROUND):
    """Rows of round scales, each a bright edge over a dark gap."""
    last = len(colors) - 1

    for name in sides:
        a = side(skin, name)

        for y in range(a.shape[0]):
            for x in range(a.shape[1]):
                row = y // 3
                in_row, in_scale = y % 3, (x + 2 * (row % 2)) % 4
                tone = base + (1 if in_row == 0 and in_scale in (1, 2) else 0) - (1 if in_row == 2 and in_scale in (0, 3) else 0)
                a[y, x] = (*colors[min(max(tone, 0), last)], 255)


def quills(skin, colors, base, sides=AROUND, ends=True):
    """Long feathers side by side: two pixels each, dark at the tips, which are cut to points."""
    last = len(colors) - 1

    for name in sides:
        a = side(skin, name)
        tall, wide = a.shape[:2]

        for x in range(wide):
            tone = base + (1 if x % 3 == 0 else -1 if x % 3 == 2 else 0)
            a[:, x] = (*colors[min(max(tone, 0), last)], 255)

            if tall > 6:
                a[-4:, x] = (*DARK[1 + (x % 3 == 0)], 255)

        if ends and tall > 6:
            a[-1, 1::3] = 0
            a[-1, 2::3] = 0
            a[-2, 2::3] = 0


def head():
    block("head", WHITE, 3)

    for name in AROUND:
        a = side("head", name)
        dot(a, 0, 0, FEATHER[1], 14, 4)
        dot(a, 0, 4, FEATHER[0], 14, 1)
        dot(a, 0, -2, WHITE[2], 14, 2)

    dot(side("head", "top"), 0, 0, FEATHER[1], 14, 14)
    dot(side("head", "top"), 2, 0, FEATHER[2], 10, 14)
    dot(side("head", "bottom"), 0, 0, WHITE[1], 14, 14)
    # The black stripe from the eye to the crest
    right = ["11111111111111", "11111111111111", ".1111111111111", "...11111111111", ".....111111111", ".......1111111"]
    pixels(side("head", "right"), 0, 4, [row[::-1] for row in right], tones(DARK))
    pixels(side("head", "left"), 0, 4, right, tones(DARK))
    dot(side("head", "back"), 0, 0, DARK[1], 14, 10)
    # Yellow eyes on both sides of the beak
    pixels(side("head", "front"), 0, 4, [
        "00000022000000",
        "0yyyy0220yyyy0",
        "0yYYy0220yYYy0",
        "0yYYy0220yYYy0",
        "01yy10220" + "1yy10",
        "44114344341144",
        "44443333334444",
        "33333333333333",
    ], {**tones(WHITE), "0": DARK[1], "1": DARK[2], "2": FEATHER[2], "y": EYE[2], "Y": EYE[3]})
    block("nape", DARK, 2)
    quills("nape", DARK, 2, ends=False)

    block("eye", DARK, 0)
    pixels(side("eye", "front"), 0, 0, ["01", "00"], {"0": (12, 14, 22), "1": (250, 252, 255)})
    block("lid", FEATHER, 2, rim=False)
    pixels(side("lid", "front"), 0, 0, ["3333", "2222", "2222", "0000"], tones(FEATHER))
    block("brow", DARK, 1, rim=False)

    block("neck", WHITE, 3)

    for name in AROUND:
        a = side("neck", name)
        dot(a, 0, 0, WHITE[2], 1, 14)
        dot(a, -1, 0, WHITE[2], 1, 14)

    a = side("neck", "front")
    pixels(a, 1, 1, ["1...1", "1...1", ".....", ".1.1.", ".1.1.", ".....", "1...1", "1...1", "....."], {"1": DARK[2]})
    dot(side("neck", "back"), 0, 0, FEATHER[2], 7, 14)

    quills("crest", DARK, 2, ("left", "right", "top", "bottom", "front", "back"), ends=False)
    block("crest", DARK, 1, rim=False)
    dot(side("crest", "top"), 1, 0, DARK[3], 1, 12)
    block("plume", DARK, 0, rim=False)
    dot(side("plume", "top"), 1, 0, DARK[2], 1, 10)
    block("side_plume", FEATHER, 1, rim=False)
    dot(side("side_plume", "top"), 0, 0, FEATHER[3], 1, 13)


def beak():
    block("beak", BEAK, 3)
    block("beak_ridge", BEAK, 3)
    block("beak_tip", BEAK, 3)
    block("jaw", BEAK, 2)
    block("jaw_tip", BEAK, 2)
    block("throat", ramp("7a1f1a a4352a"), 1, rim=False)

    for name in ("left", "right"):
        a = side("beak", name)
        dot(a, 0, -1, BEAK[1], a.shape[1], 1)
        pixels(a, 2 if name == "left" else 5, 1, ["00"], tones(BEAK))
        a = side("beak_tip", name)
        # Dark at its point
        dot(a, 0 if name == "left" else -2, 0, BEAK[1], 2, a.shape[0])

    dot(side("beak_tip", "front"), 0, 0, BEAK[1], 3, 2)
    dot(side("beak_tip", "top"), 0, -2, BEAK[1], 3, 2)


def headgear():
    block("strap", LEATHER, 3)

    for name in AROUND:
        a = side("strap", name)
        pixels(a, 0, 0, ["3" * 14, "2" * 14, "1" * 14], tones(LEATHER))
        a[1, 1::4] = (*BRASS[3], 255)

    # Open above, so that her feathers are there
    side("strap", "top")[:] = 0
    side("strap", "bottom")[:] = 0
    block("goggles", BRASS, 1)
    rows = [
        "3444432",
        "4abbba1",
        "4bddcb1",
        "3bdccb1",
        "3bccbe1",
        "3abbea1",
        "2111110",
    ]
    pixels(side("goggles", "front"), 0, 0, rows, {**tones(BRASS), **letters(LENS)})
    pixels(kit.GLOW.side("goggles", "front"), 0, 0, [r.replace("a", ".").replace("1", ".").replace("2", ".").replace("3", ".").replace("4", ".").replace("0", ".") for r in rows],
           {k: tuple(int(v * 0.5) for v in c) for k, c in letters(LENS).items()})
    block("goggles_bridge", LEATHER, 2)


def clothes():
    # A short jacket, open over white feathers
    block("chest", JACKET, 2)
    block("belly", WHITE, 3)
    feathers("belly", WHITE, 3)
    a = side("chest", "front")
    feathers("chest", WHITE, 3, ("front",))
    dot(a, 0, 0, JACKET[2], 5, 14)
    dot(a, 15, 0, JACKET[2], 5, 14)
    dot(a, 4, 0, JACKET[1], 1, 14)
    dot(a, 15, 0, JACKET[1], 1, 14)
    pixels(a, 8, 3, ["1...", "...1", "....", "1...", "...1", "....", ".1.."], {"1": DARK[2]})
    # A badge: a small wing in teal light
    badge = ["d.....", "dcb...", "ddccb.", ".ddcb.", "..d..."]
    pixels(a, 14, 4, badge, letters(WIND))
    pixels(kit.GLOW.side("chest", "front"), 14, 4, badge, letters(WIND))
    a = side("chest", "back")
    dot(a, 9, 1, JACKET[1], 2, 13)
    pixels(a, 4, 3, ["4..........4", "34........43", ".34......43.", "..34....43..", "...34..43...", "....3443....", ".....33....."], tones(JACKET))

    for name in ("left", "right"):
        pixels(side("chest", name), 2, 5, ["1......1", ".11..11.", "...11..."], tones(JACKET))

    block("hem", JACKET, 3)

    for name in AROUND:
        a = side("hem", name)
        dot(a, 0, 0, JACKET[1], a.shape[1], 1)
        dot(a, 0, 3, JACKET[4], a.shape[1], 1)

    # Open in front, like the rest of the jacket
    side("hem", "front")[:, 5:11] = 0
    side("hem", "top")[:] = 0
    side("hem", "bottom")[:] = 0
    block("lapel", CANVAS, 3)
    dot(side("lapel", "front"), 0, 0, CANVAS[4], 5, 1)
    pixels(side("lapel", "front"), 0, -4, ["....1", "...11", "..111", ".1111"], tones(CANVAS))

    for skin in ("scarf", "knot", "scarf_end", "streamer"):
        block(skin, SCARF, 2)

    for name in AROUND:
        a = side("scarf", name)
        pixels(a, 0, 0, ["333333333333", "323222232222", "222322222322", "322222322223", "111111111111"], tones(SCARF))

    pixels(side("knot", "front"), 0, 0, ["34443", "33332", "23322", "22221", "11111"], tones(SCARF))

    for skin, tall in (("scarf_end", 10), ("streamer", 20)):
        for name in ("front", "back"):
            a = side(skin, name)
            dot(a, 0, 0, SCARF[3], 1, tall)
            dot(a, -1, 0, SCARF[1], 1, tall)
            # Two stripes and a fringe
            dot(a, 0, tall - 6, EYE[2], a.shape[1], 1)
            dot(a, 0, tall - 4, EYE[1], a.shape[1], 1)
            a[-1, 1::2] = 0

    block("sleeve", JACKET, 2)
    block("pad", JACKET, 3)

    for name in AROUND:
        a = side("sleeve", name)
        dot(a, 0, 0, JACKET[3], 1, 15)
        dot(a, 0, 10, JACKET[1], 7, 1)
        dot(a, 0, -2, JACKET[1], 7, 2)
        a = side("pad", name)
        pixels(a, 0, 0, ["4444444", "3333333", "3333333", "2323232", "1111111"], tones(JACKET))

    block("forearm", FEATHER, 3)
    feathers("forearm", FEATHER, 3)
    block("roll", CANVAS, 3)
    quills("wing", FEATHER, 2, (*AROUND, "top", "bottom"))
    quills("wing_long", DARK, 2, (*AROUND, "top", "bottom"))


def below():
    block("trunk", TROUSER, 1)
    block("trouser", TROUSER, 2)
    block("trouser_cuff", TROUSER, 3)
    block("shin", LEG, 2)
    block("knee", LEG, 3)
    block("foot", LEG, 2)
    block("toe", LEG, 2)
    block("heel", LEG, 2)

    for name in AROUND:
        a = side("shin", name)
        a[1::3] = np.where(a[1::3, :, 3:] > 0, (*LEG[1], 255), 0)

    for skin in ("foot", "toe"):
        a = side(skin, "top")
        a[2::3] = (*LEG[1], 255)
        # Claws
        dot(side(skin, "front"), 0, 1, DARK[1], side(skin, "front").shape[1], 1)
        dot(a, 0, -1, DARK[1], a.shape[1], 1)

    dot(side("foot", "front"), 2, 0, LEG[0], 2, 2)
    block("tail", FEATHER, 2)
    quills("tail", FEATHER, 2)
    block("tail_long", DARK, 2)
    quills("tail_long", DARK, 2)

    block("belt", LEATHER, 2)

    for name in AROUND:
        a = side("belt", name)
        pixels(a, 0, 0, ["3" * 18, "2" * 18, "2" * 18, "0" * 18], tones(LEATHER))
        a[1, 2::4] = (*BRASS[3], 255)

    block("buckle", BRASS, 2)
    # A gear wheel
    pixels(side("buckle", "front"), 0, 0, [".4.4.", "44344", ".303.", "33322", ".2.1."], {**tones(BRASS), "0": LEATHER[0], ".": LEATHER[1]})
    block("pouch", CANVAS, 2)
    block("pouch_flap", CANVAS, 3)
    pixels(side("pouch_flap", "left"), 3, 1, ["33", "21"], tones(BRASS))
    block("skirt", CANVAS, 2)

    for name in ("front", "back"):
        a = side("skirt", name)
        dot(a, 0, 0, CANVAS[1], 16, 2)
        dot(a, 0, 0, CANVAS[3], 1, 11)
        kit.stitches(a, CANVAS[4], y=-2)

    block("skirt_pocket", CANVAS, 3)
    a = side("skirt_pocket", "front")
    dot(a, 0, 0, CANVAS[4], 12, 1)
    dot(a, 4, 1, CANVAS[1], 1, 5)
    dot(a, 8, 1, CANVAS[1], 1, 5)
    pixels(a, 9, 2, ["11", "11"], tones(JACKET))
    block("pencil", SCARF, 3)
    dot(side("pencil", "front"), 0, 0, CANVAS[4], 2, 1)
    block("ruler", BRASS, 3)
    a = side("ruler", "front")
    a[1::2, 0] = (*BRASS[0], 255)


def hands():
    for skin in ("cuff", "fist", "palm", "fingers"):
        block(skin, GLOVE, 2)

    for name in AROUND:
        pixels(side("cuff", name), 0, 0, ["4444444", "3333333", "3333333", "1111111"], tones(GLOVE))
        a = side("fist", name)
        pixels(a, 0, 0, ["3333333", "3333332", "2222222", "3233232", "2122121", "2122121", "1011010"] if name in ("front", "back")
               else ["3333333", "3222221", "2244221", "2242221", "2222221", "2222221", "1111110"], tones(GLOVE))

    for name in ("front", "back"):
        pixels(side("palm", name), 0, 0, ["3333333", "3222221", "3233221", "3223321", "3222221", "2222221"], tones(GLOVE))
        pixels(side("fingers", name), 0, 0, ["2122121", "3233232", "3233232", "2122121", "1011010"], tones(GLOVE))

    for skin in ("thumb", "open_thumb", "finger"):
        block(skin, GLOVE, 3)


def tools():
    block("handle", IRON, 3)
    block("grip", SCARF, 2)
    side("grip", "top")[2::3] = (*SCARF[0], 255)
    side("grip", "bottom")[2::3] = (*SCARF[0], 255)
    side("grip", "left")[:, 2::3] = (*SCARF[0], 255)
    side("grip", "right")[:, 2::3] = (*SCARF[0], 255)
    block("wrench_head", IRON, 3)
    block("prong", IRON, 4)
    a = side("wrench_head", "top")
    dot(a, 0, 0, IRON[4], 8, 5)
    pixels(a, 3, 1, ["23", "32"], tones(WIND))
    pixels(kit.GLOW.side("wrench_head", "top"), 3, 1, ["23", "32"], tones(WIND))
    block("screwdriver", SCARF, 3)
    block("blade", IRON, 3)

    block("stand", IRON, 1)
    block("housing", IRON, 3)
    block("ring", BRASS, 2)
    block("hub", BRASS, 3)
    block("rotor", IRON, 4, rim=False)
    block("rotor_across", IRON, 4, rim=False)

    for name in AROUND:
        a = side("housing", name)
        dot(a, 0, 0, IRON[4], 9, 1)
        dot(a, 0, 0, IRON[4], 1, 6)
        dot(a, 0, -1, IRON[1], 9, 1)
        # A slit through which its core shines
        dot(a, 2, 4, WIND[0], 5, 1)
        dot(kit.HOT.side("housing", name), 2, 4, (90, 230, 255), 5, 1)
        b = side("ring", name)
        b[0, 1::3] = (*BRASS[4], 255)

    dot(side("housing", "top"), 1, 1, IRON[1], 7, 7)
    dot(kit.HOT.side("housing", "top"), 2, 2, (120, 240, 255), 5, 5)

    # The light of a click
    for skin, name in (("flash", "front"), ("flash", "back"), ("flash_flat", "top"), ("flash_flat", "bottom")):
        a = kit.HOT.side(skin, name)
        middle = (a.shape[0] - 1) / 2

        for y in range(a.shape[0]):
            for x in range(a.shape[1]):
                dx, dy = abs(x - middle), abs(y - middle)
                far = (min(dx, dy) * 4.5 + max(dx, dy)) / (middle + 0.5)

                if far < 1:
                    a[y, x] = (*((255, 255, 255) if far < 0.5 else (170, 240, 255)), 220 if far < 0.6 else 130)


# --- a picture, to look at without the game ------------------------------------------------------------------------

def rotation(x, y, z):
    x, y, z = np.radians([x, y, z])
    rx = np.array([[1, 0, 0], [0, np.cos(x), -np.sin(x)], [0, np.sin(x), np.cos(x)]])
    ry = np.array([[np.cos(y), 0, np.sin(y)], [0, 1, 0], [-np.sin(y), 0, np.cos(y)]])
    rz = np.array([[np.cos(z), -np.sin(z), 0], [np.sin(z), np.cos(z), 0], [0, 0, 1]])
    return rz @ ry @ rx


def picture(path, views=((25, 8), (-60, 5), (180, 8), (0, 0)), size=560, scale=15.0):
    poses = {"right_arm": (-30, 0, 14), "left_arm": (-20, 0, -14), "right_forearm": (-55, 0, 0), "left_forearm": (-60, 0, 0)}
    places = {None: (np.eye(3), np.zeros(3))}
    points, colors, normals = [], [], []

    for part in PARTS:
        turn, at = places[part.parent]
        own = rotation(*(poses.get(part.name) or part.turn or (0, 0, 0)))
        places[part.name] = turn @ own, at + turn @ np.array(part.pivot, float)

        if part.name in ("flash", "right_lid", "left_lid", "right_palm", "left_fist", "finger", "bar", "fan", "tongs", "hammer"):
            continue

        turn, at = places[part.name]

        for box in part.boxes:
            low = np.array(box.at) - box.grow
            high = np.array(box.at) + box.size + box.grow
            (x0, y0, z0), (x1, y1, z1) = low, high
            sides = {
                "front": ((x0, y0, z0), (x1 - x0, 0, 0), (0, y1 - y0, 0), (0, 0, -1)), "back": ((x1, y0, z1), (x0 - x1, 0, 0), (0, y1 - y0, 0), (0, 0, 1)),
                "right": ((x0, y0, z1), (0, 0, z0 - z1), (0, y1 - y0, 0), (-1, 0, 0)), "left": ((x1, y0, z0), (0, 0, z1 - z0), (0, y1 - y0, 0), (1, 0, 0)),
                "top": ((x0, y0, z1), (x1 - x0, 0, 0), (0, 0, z0 - z1), (0, -1, 0)), "bottom": ((x0, y1, z1), (x1 - x0, 0, 0), (0, 0, z0 - z1), (0, 1, 0)),
            }

            for name, (corner, u, v, normal) in sides.items():
                a = side(box.skin, name)

                if not a.size:
                    continue

                if box.mirror:
                    corner, u = np.add(corner, u), np.negative(u)

                    if name in ("left", "right"):
                        a = side(box.skin, {"left": "right", "right": "left"}[name])
                        corner, u = np.add(corner, u), np.negative(u)
                        corner, u = np.add(corner, u), np.negative(u)

                n = 14
                ys, xs = np.mgrid[0:a.shape[0] * n, 0:a.shape[1] * n]
                texels = a[ys // n, xs // n].reshape(-1, 4)
                spots = np.array(corner) + np.outer((xs.ravel() + 0.5) / (a.shape[1] * n), u) + np.outer((ys.ravel() + 0.5) / (a.shape[0] * n), v)
                keep = texels[:, 3] > 0
                points.append((spots[keep] @ turn.T) + at)
                colors.append(texels[keep, :3])
                normals.append(np.tile(turn @ np.array(normal, float), (keep.sum(), 1)))

    points, colors, normals = np.concatenate(points), np.concatenate(colors).astype(float), np.concatenate(normals)
    sheet = []

    for yaw, pitch in views:
        view = rotation(pitch, 0, 0) @ rotation(0, yaw, 0)
        p, m = points @ view.T, normals @ view.T
        light = 0.62 + 0.38 * np.clip(m @ np.array([-0.35, -0.75, -0.55]), 0, 1)
        x = (size / 2 + p[:, 0] * scale).astype(int)
        y = (size * 0.42 + (p[:, 1] - 4) * scale).astype(int)
        inside = (x >= 0) & (x < size) & (y >= 0) & (y < size) & (m[:, 2] < 0)
        order = np.argsort(-p[inside, 2])
        image = np.full((size, size, 3), (58, 64, 72), np.uint8)
        image[y[inside][order], x[inside][order]] = (colors * light[:, None])[inside][order]
        sheet.append(image)

    Image.fromarray(np.concatenate(sheet, 1)).save(path)


def main():
    for paint in (head, beak, headgear, clothes, below, hands, tools):
        paint()

    kit.SKIN_SHEET.save("entity/tinker.png")
    kit.GLOW.save("entity/tinker_glow.png")
    kit.HOT.save("entity/tinker_hot.png")
    kit.java(JAVA, "the tinker is", "build_tinker.py")

    if len(sys.argv) > 1:
        picture(sys.argv[1])


if __name__ == "__main__":
    main()
