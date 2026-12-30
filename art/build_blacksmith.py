#!/usr/bin/env python3
"""Builds the blacksmith Bram Emberroot: his shape and his textures. Needs Pillow and numpy.

Run with no arguments:  python3 art/build_blacksmith.py
Writes BlacksmithShape.java (the boxes, in Minecraft's own model format) and textures/entity/blacksmith*.png.

One unit is one of Minecraft's pixels, a sixteenth of a block. Y points down, -Z is where he looks, -X is his right.
The textures have two pixels for each unit. Boxes with the same skin share their pixels, and `mirror` turns them around.
All shading is done by hand: a few tones for each material, light from above, no noise.
"""
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
JAVA = ROOT / "src/client/java/io/github/slydera/rex/client/smith/BlacksmithShape.java"
TEXTURES = ROOT / "src/client/resources/assets/rex/textures"
SIZE = 128  # units
K = 2  # pixels for each unit


def ramp(text):
    """From the darkest to the lightest tone."""
    return [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) for c in text.split()]


SKIN = ramp("6f3d2b a0624a c68a68 dfa47f f0c29f")
FLUSH = ramp("7e3a2c a4543f c06f53 d58468 e39c7d")
SOOT = ramp("3d2a24 5c4036 86604c")
GINGER = ramp("6e2c11 96421a bd5e22 d97c34 f0a357")
BROW = ramp("3a180b 552612 6f3418")
GREY = ramp("8a6f5c b0937c cfb6a0 e8d8c6")
LEATHER = ramp("1f130d 33211a 4a3024 624130 7d5840")
CHAR = ramp("120c0a 1c1411 2a1d18")
GLOVE = ramp("452312 6b3a1c 91562a b37637 cf9850")
LINEN = ramp("756852 9c8e72 beb092 d8ccae ebe2ca")
CLOTH = ramp("1c2530 293644 384a5a 4c6172")
BOOT = ramp("16100d 271b15 3a2a20 523d2e 6b5140")
IRON = ramp("24272e 3d424c 5f6671 8b939e bcc4cc e6ebee")
BRASS = ramp("57340f 8c5a19 c08a2b e8bb52 fff0a4")
WOOD = ramp("3a210f 5a3719 7c4f28 9e6c3a bd8a50")
LENS = ramp("0b2f38 125a66 239090 5fcfc0 d6fff0")
LEAF = ramp("0f5a2c 1fa04a 4fe07a b6ffc0")
FIRE = ramp("8f1f08 d8470e ff8a1e ffc447 fff2b0")


# --- shape ---------------------------------------------------------------------------------------------------------

class Box:
    def __init__(self, skin, x, y, z, w, h, d, grow=0.0, mirror=False):
        self.skin, self.at, self.size, self.grow, self.mirror = skin, (x, y, z), (w, h, d), grow, mirror


class Part:
    def __init__(self, name, parent, pivot, *boxes, turn=None):
        self.name, self.parent, self.pivot, self.boxes, self.turn = name, parent, pivot, boxes, turn


def both(name, parent, pivot, make, turn=None):
    """The same part on his right and mirrored on his left. `make(m)` gives the boxes as on the right."""
    x, y, z = pivot
    right = make()
    left = [Box(b.skin, -b.at[0] - b.size[0], b.at[1], b.at[2], *b.size, b.grow, not b.mirror) for b in right]
    tx, ty, tz = turn or (0, 0, 0)
    parent_left = parent.replace("right", "left") if parent else parent
    return [Part("right_" + name, parent, (x, y, z), *right, turn=turn),
            Part("left_" + name, parent_left, (-x, y, z), *left, turn=turn and (tx, -ty, -tz))]


PARTS = [
    # Stays still: the hips, the belt and the legs
    Part("hips", None, (0, 13, 0),
         Box("trunk", -5.5, 0, -3.5, 11, 3, 7),
         Box("belt", -6.5, -1, -4.5, 13, 2, 9, 0.15),
         Box("buckle", -1.5, -1.5, -5.5, 3, 3, 1),
         Box("pouch", 5, 0.5, -1.5, 3, 4, 3.5),
         Box("pouch_flap", 5, 0.5, -1.5, 3, 1.5, 3.5, 0.3)),
    Part("skirt", "hips", (0, 0.5, -4.5),
         Box("skirt", -5.5, 0, -0.5, 11, 8, 1),
         Box("skirt_pocket", -3, 2, -1, 6, 3.5, 1)),
    *both("flap", "hips", (-6, 0.5, -0.5), lambda: [Box("flap", -0.5, 0, -3.5, 1, 7, 6)], turn=(0, 0, 5)),
    *both("leg", None, (-3, 14, 0), lambda: [
        Box("leg", -2.5, 0, -2.5, 5, 7, 5),
        Box("boot", -2.5, 5.5, -2.5, 5, 4.5, 5, 0.4),
        Box("boot_cuff", -2.5, 5, -2.5, 5, 1.5, 5, 0.8),
        Box("toe", -2.5, 7.5, -5, 5, 2.5, 2.5, 0.4)], turn=(0, 7, 0)),

    # Leans, turns and breathes
    Part("torso", None, (0, 13, 0),
         Box("chest", -7, -13, -3.5, 14, 7, 7),
         Box("belly", -6, -6.5, -4, 12, 7, 8),
         Box("bib", -5, -10.5, -5, 10, 11, 1),
         Box("bib_pocket", -4.5, -5, -5.5, 4, 3, 1),
         Box("chisel", -4, -6.5, -5.4, 1, 3, 1, -0.1),
         Box("punch", -2.5, -7, -5.4, 1, 3, 1, -0.1)),
    *both("strap", "torso", (-4, -13, 0), lambda: [Box("strap", -1, 0, -4, 2, 13, 8, 0.4)]),

    # The head, with everything that moves in a face
    Part("head", "torso", (0, -13, -0.5),
         Box("head", -4, -10, -4, 8, 10, 8),
         Box("hair", -4, -5.5, -0.5, 8, 5, 4.5, 0.45),
         Box("sideburns", -4, -3, -3.2, 8, 3, 3, 0.3),
         Box("headband", -4, -9.5, -4, 8, 2, 8, 0.35)),
    Part("nose", "head", (0, -3.5, -4), Box("nose", -1, 0, -2.5, 2, 4.5, 2.5), turn=(-3, 0, 0)),
    Part("goggles", "head", (0, -8.3, -4.3),
         Box("goggles", -3.75, -1.75, -1.5, 3.5, 3.5, 1.5),
         Box("goggles", 0.25, -1.75, -1.5, 3.5, 3.5, 1.5),
         Box("goggles_bridge", -0.5, -0.5, -1, 1, 1, 1), turn=(-9, 0, 0)),
    *both("brow", "head", (-1.6, -5, -4), lambda: [Box("brow", -2, -0.5, -0.6, 3.5, 1, 1, 0.1)]),
    *both("eye", "head", (-2, -3.75, -4.05), lambda: [Box("eye", -0.5, -0.75, 0, 1, 1.5, 0.5)]),
    *both("lid", "head", (-2.5, -4.5, -4.1), lambda: [Box("lid", -1, 0, 0, 2, 1.5, 0.5)]),
    *both("moustache", "head", (0, -0.9, -4.8), lambda: [
        Box("moustache", -4, -0.75, -1.2, 4, 1.5, 1.5),
        Box("moustache_tip", -5, -0.25, -1.2, 1.5, 2.5, 1.5, 0.1)], turn=(0, 0, -14)),
    # Behind his beard, until it sinks as he opens his mouth
    Part("mouth", "head", (0, 0, -4), Box("mouth", -2.5, -0.5, -1, 5, 3, 1)),
    Part("beard", "head", (0, -0.4, -2.5),
         Box("beard_top", -4, 0, -2.5, 8, 3, 4.5, 0.5),
         Box("beard_middle", -3.5, 3, -3.2, 7, 2, 2.5, 0.2)),
    Part("braid", "beard", (0, 4.6, -2.2),
         Box("braid", -1.5, 0, -1.2, 3, 4, 2.5),
         Box("clasp", -1.5, 3.5, -1.5, 3, 2, 3, 0.1),
         Box("tuft", -1, 5.5, -1, 2, 1.5, 2, 0.2)),
    *both("plait", "beard", (-2.4, 3.9, -2), lambda: [
        Box("plait", -0.75, 0, -0.9, 1.5, 2.5, 1.5),
        Box("ring", -0.75, 1.75, -0.9, 1.5, 1, 1.5, 0.12),
        Box("plait_tip", -0.5, 3, -0.6, 1, 1, 1, 0.1)], turn=(0, 0, 8)),

    # Arms. The hands' origin is where the hammer lies in them
    *both("arm", "torso", (-9, -11, 0), lambda: [
        Box("upper_arm", -2.5, -2, -2.5, 5, 9, 5),
        Box("sleeve", -2.5, -2, -2.5, 5, 5.5, 5, 0.35),
        Box("sleeve_roll", -2.5, 2.5, -2.5, 5, 1.5, 5, 0.75)]),
    *both("forearm", "right_arm", (0, 5.5, 0), lambda: [
        Box("forearm", -2.5, -1.5, -2.5, 5, 7, 5, 0.2)]),
    *both("hand", "right_forearm", (0, 7.5, 0), lambda: [
        Box("cuff", -2.5, -4, -2.5, 5, 2.5, 5, 0.7)]),
    *both("fist", "right_hand", (0, 0, 0), lambda: [
        Box("fist", -2.5, -2, -2.5, 5, 4, 5, 0.05),
        Box("thumb", 1.5, -1.5, -3.5, 1.5, 2, 3)]),
    *both("palm", "right_hand", (0, 0, 0), lambda: [
        Box("palm", -2.5, -2, -1, 5, 3.5, 2),
        Box("fingers", -2.5, 1.5, -1, 5, 2.5, 1.5),
        Box("open_thumb", 2, -1.5, -1.5, 1.5, 3, 1.5)]),
    Part("finger", "left_hand", (0.5, 1.5, -1.2), Box("finger", -1, 0, -1, 2, 5, 2)),

    # What he works with. The hammer's origin is where he holds it, the tongs' too
    Part("hammer", None, (0, 0, 0),
         Box("handle", -1, -1, -11, 2, 2, 14, -0.2),
         Box("pommel", -1, -1, 2.5, 2, 2, 1.5, 0.15),
         Box("hammer_head", -2.5, -2.5, -13, 5, 5, 5),
         Box("hammer_face", -2.5, 2, -13, 5, 1.5, 5, 0.25),
         Box("hammer_face", -2.5, -3.5, -13, 5, 1.5, 5, 0.25)),
    Part("tongs", None, (0, 0, 0),
         Box("tong", -1.2, -0.5, -10, 1, 1, 13, -0.1),
         Box("tong", 0.2, -0.5, -10, 1, 1, 13, -0.1, True),
         Box("rivet", -1, -1, -6.5, 2, 2, 1)),
    Part("bar", None, (0, 0, 0), Box("bar", -3.5, -1.5, -1.5, 7, 1.5, 3)),
    Part("flash", None, (0, 0, 0),
         Box("flash", -5, -5, 0, 10, 10, 0),
         Box("flash_flat", -6, -0.2, -6, 12, 0, 12)),
]


# --- where each skin lies on the texture ---------------------------------------------------------------------------

def pack():
    """Rows of boxes, the highest first. Gives the corner of each skin in units."""
    skins = {}

    for part in PARTS:
        for box in part.boxes:
            if skins.setdefault(box.skin, box.size) != box.size:
                raise SystemExit(f"{box.skin} is used for boxes of different sizes")

    corners, x, y, high = {}, 0, 0, 0

    for skin, (w, h, d) in sorted(skins.items(), key=lambda s: (-(s[1][1] + s[1][2]), s[0])):
        wide, tall = int(np.ceil(2 * (w + d))) + 1, int(np.ceil(h + d)) + 1

        if x + wide > SIZE:
            x, y, high = 0, y + high, 0

        corners[skin] = (x, y)
        x, high = x + wide, max(high, tall)

    if y + high > SIZE:
        raise SystemExit(f"The texture is full: {y + high}")

    return skins, corners


SKINS, CORNERS = pack()


class Sheet:
    """A texture, with a view of each side of each box as seen from outside, the front for the top and bottom at the lower edge."""

    def __init__(self):
        self.pixels = np.zeros((SIZE * K, SIZE * K, 4), np.uint8)

    def side(self, skin, name):
        w, h, d = (round(s * K) for s in SKINS[skin])
        u, v = (c * K for c in CORNERS[skin])
        x, y, wide, tall = {
            "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d),
            "right": (u, v + d, d, h), "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h),
        }[name]
        return self.pixels[y:y + tall, x:x + wide]

    def save(self, name):
        path = TEXTURES / name
        path.parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(self.pixels).save(path, optimize=True)


SKIN_SHEET, GLOW, HOT = Sheet(), Sheet(), Sheet()
AROUND = ("right", "front", "left", "back")


def dot(a, x, y, color, w=1, h=1):
    """Counts from the far edge if x or y is negative."""
    tall, wide = a.shape[:2]
    x, y = x + wide if x < 0 else x, y + tall if y < 0 else y
    a[max(y, 0):max(y + h, 0), max(x, 0):max(x + w, 0)] = (*color, 255)


def block(skin, tones, base, sides=(*AROUND, "top", "bottom"), rim=True):
    """Plain, lit from above: a light upper edge, a dark lower one, a bright top and a dark underside."""
    last = len(tones) - 1

    for name in sides:
        a = SKIN_SHEET.side(skin, name)

        if not a.size:
            continue

        tone = base + {"top": 1, "bottom": -2}.get(name, 0)
        dot(a, 0, 0, tones[min(max(tone, 0), last)], a.shape[1], a.shape[0])

        if rim and name in AROUND and a.shape[0] > 3:
            dot(a, 0, 0, tones[min(base + 1, last)], a.shape[1], 1)
            dot(a, 0, -1, tones[max(base - 1, 0)], a.shape[1], 1)


def pixels(a, x, y, rows, colors):
    """Draws a picture made of letters. Anything that is not in `colors` stays as it is."""
    for j, row in enumerate(rows):
        for i, letter in enumerate(row):
            if letter in colors and 0 <= y + j < a.shape[0] and 0 <= x + i < a.shape[1]:
                a[y + j, x + i] = (*colors[letter], 255)


def letters(tones, names="abcdef"):
    return dict(zip(names, tones))


def hair(skin, tones=GINGER, base=2, ragged=False):
    """Straight thick locks, four pixels wide each: a bright ridge and a dark gap. Ragged ones end in points."""
    lock = [-1, 0, 1, 0]
    last = len(tones) - 1

    for name in (*AROUND, "top", "bottom"):
        a = SKIN_SHEET.side(skin, name)
        tall, wide = a.shape[:2]

        for y in range(tall):
            for x in range(wide):
                tone = base + lock[x % 4] + (1 if y == 0 else 0) - (1 if y >= tall - 2 else 0) - (2 if name == "bottom" else 0)
                a[y, x] = (*tones[min(max(tone, 0), last)], 255)

        if ragged and name == "bottom":
            a[:] = 0
        elif ragged and name != "top":
            a[-1, 0::4] = 0
            a[-1, 1::4] = 0
            a[-2, 0::4] = 0


def braid(skin, sides=AROUND, tones=GINGER):
    """A plait: V over V."""
    for name in (*sides, "top", "bottom"):
        a = SKIN_SHEET.side(skin, name)
        tall, wide = a.shape[:2]

        for y in range(tall):
            for x in range(wide):
                from_middle = abs(x - (wide - 1) / 2)
                step = (y + int(from_middle)) % 4
                tone = [3, 4, 2, 0][step] if step < 4 else 0
                tone = min(tone, len(tones) - 1)

                if from_middle > wide / 2 - 1:
                    tone = max(tone - 1, 0)

                a[y, x] = (*tones[tone], 255)


def stitches(a, tones, y=None, x=None):
    """A seam along an edge: every other pixel."""
    if y is not None:
        a[y, 1:-1:2] = (*tones, 255)

    if x is not None:
        a[1:-1:2, x] = (*tones, 255)


# --- painting ------------------------------------------------------------------------------------------------------

def head():
    block("head", SKIN, 3)

    for name in AROUND:
        a = SKIN_SHEET.side("head", name)
        dot(a, 0, 0, SKIN[4], a.shape[1], 2)

    top = SKIN_SHEET.side("head", "top")
    dot(top, 0, 0, SKIN[3], 16, 16)
    dot(top, 2, 2, SKIN[4], 12, 11)
    pixels(top, 4, 4, ["hhh.....", "hhhhh...", ".hh....."], {"h": (239, 198, 163)})

    a = SKIN_SHEET.side("head", "front")
    # Two pixels for each unit: the eyes are in the rows 11 to 13
    dot(a, 0, 8, SKIN[3], 16, 12)
    dot(a, 0, 9, SKIN[2], 1, 11)
    dot(a, 15, 9, SKIN[2], 1, 11)
    pixels(a, 0, 8, [
        "3333333333333333",
        "2333333333333332",
        "2222222332222222",
        "21wwww2222wwww12",
        "21wwww2222wwww12",
        "22vvvv2222vvvv22",
        "2322223333222232",
        "3ffff333333ffff3",
        "3fffff3333fffff3",
        "2333333333333332",
        "2222222222222222",
        "2222222222222222",
    ], {"1": SKIN[1], "2": SKIN[2], "3": SKIN[3], "w": (246, 240, 226), "v": (206, 194, 178), "f": FLUSH[3]})
    block("mouth", [(58, 18, 18)], 0, rim=False)
    pixels(SKIN_SHEET.side("mouth", "front"), 0, 0, ["mmmmmmmmmm", "mttttttttm", "mmmmmmmmmm", "mmmmmmmmmm", "mmrrrrrrmm", "mrrrrrrrrm"], {"m": (58, 18, 18), "t": (236, 222, 196), "r": (168, 62, 56)})
    # Soot from the forge: a smear on his left cheek, and one where he has wiped his forehead
    pixels(a, 10, 14, ["..ss..", ".ssss.", "ss...."], {"s": SOOT[2]})
    pixels(a, 11, 6, ["..s", ".ss", "s.."], {"s": SOOT[2]})
    side = SKIN_SHEET.side("head", "left")
    pixels(side, 1, 11, ["ss.", ".ss"], {"s": SOOT[2]})

    block("nose", FLUSH, 3)
    a = SKIN_SHEET.side("nose", "front")
    pixels(a, 0, 0, ["2332", "3443", "3443", "3443", "3443", "3443", "4444", "3333", "2221"], {str(i): FLUSH[i] for i in range(5)})

    for name in ("left", "right"):
        a = SKIN_SHEET.side("nose", name)
        pixels(a, 0, 0, ["22222", "22222", "22222", "22222", "22222", "32223", "32223", "21112", "11111"], {str(i): FLUSH[i] for i in range(5)})

    dot(SKIN_SHEET.side("nose", "bottom"), 0, 0, FLUSH[0], 4, 5)

    block("brow", BROW, 1, rim=False)
    pixels(SKIN_SHEET.side("brow", "front"), 0, 0, ["1212121", "0000000"], {str(i): BROW[i] for i in range(3)})
    block("eye", LEAF, 1)
    pixels(SKIN_SHEET.side("eye", "front"), 0, 0, ["dg", "dG", "gG"], {"d": (16, 32, 20), "g": (26, 118, 54), "G": (70, 190, 90)})
    block("lid", SKIN, 2, rim=False)
    pixels(SKIN_SHEET.side("lid", "front"), 0, 0, ["3333", "2222", "0000"], {str(i): SKIN[i] for i in range(5)})


def hairs():
    hair("hair", ragged=True)
    hair("sideburns", ragged=True)
    hair("beard_top", ragged=True)
    hair("beard_middle", ragged=True)
    hair("tuft", base=3)
    hair("plait_tip", base=3)
    braid("braid")
    braid("plait")

    # Age shows first at the corners of his mouth, and at his temples
    a = SKIN_SHEET.side("beard_top", "front")

    for x in (1, 13):
        pixels(a, x, 0, ["dd", "dd", "cd", "bc", "b."] if x == 1 else ["dd", "dd", "dc", "cb", ".b"], letters(GREY))

    for name in ("left", "right"):
        a = SKIN_SHEET.side("hair", name)
        x = 5 if name == "right" else 1
        pixels(a, x, 0, ["dd", "dc", "dc", "dc", "dc", "cc", "cb", "bb", ".b"], letters(GREY))

    for name in (*AROUND, "top", "bottom"):
        for skin in ("moustache", "moustache_tip"):
            a = SKIN_SHEET.side(skin, name)
            dot(a, 0, 0, GREY[{"top": 3, "bottom": 0}.get(name, 2)], a.shape[1], a.shape[0])

    a = SKIN_SHEET.side("moustache", "front")
    pixels(a, 0, 0, ["dddddddc", "ccdcccdc", "bbbabbbb"], letters(GREY))
    a = SKIN_SHEET.side("moustache_tip", "front")
    pixels(a, 0, 0, ["ddd", "cdc", "cdc", "bcb", "aba"], letters(GREY))

    block("ring", BRASS, 2)
    block("clasp", BRASS, 2)

    for name in AROUND:
        a = SKIN_SHEET.side("clasp", name)
        pixels(a, 0, 0, ["344443", "233332", "222222", "111111"], {str(i): BRASS[i] for i in range(5)})

    pixels(SKIN_SHEET.side("clasp", "front"), 1, 1, ["1441", "0110"], {str(i): BRASS[i] for i in range(5)})


def headgear():
    block("headband", LEATHER, 3)

    for name in AROUND:
        a = SKIN_SHEET.side("headband", name)
        pixels(a, 0, 0, ["3" * 16, "2" * 16, "2" * 16, "1" * 16], {str(i): LEATHER[i] for i in range(5)})
        a[1, 1::4] = (*LEATHER[4], 255)

    a = SKIN_SHEET.side("headband", "back")
    pixels(a, 8, 0, ["4334", "3..3", "3..3", "2112"], {str(i): BRASS[i] for i in range(5)})

    block("goggles", BRASS, 1)
    pixels(SKIN_SHEET.side("goggles", "front"), 0, 0, [
        ".344443.",
        "3211112.",
    ], {})
    pixels(SKIN_SHEET.side("goggles", "front"), 0, 0, [
        "3444432",
        "4abbba1",
        "4bcdeb1",
        "3bdccb1",
        "3bccbb1",
        "3abbba1",
        "2111110",
    ], {**{str(i): BRASS[i] for i in range(5)}, **letters(LENS)})
    block("goggles_bridge", LEATHER, 2)


def clothes():
    block("chest", LINEN, 3)
    block("belly", LINEN, 2)
    a = SKIN_SHEET.side("chest", "front")
    # An open collar
    pixels(a, 8, 0, ["1222222222 1".replace(" ", "2"), ".12222222221", "..122222221.", "...1222221..", "....12221...", ".....121....", "......1....."],
           {"1": LINEN[1], "2": SKIN[2]})
    a = SKIN_SHEET.side("chest", "back")
    pixels(a, 10, 3, ["1......1", "21....12", ".21..12.", "..1221..", "........"], {"1": LINEN[1], "2": LINEN[2]})
    dot(a, 0, -3, LINEN[2], 28, 2)
    dot(a, 0, -1, LINEN[1], 28, 1)

    for name in ("left", "right"):
        a = SKIN_SHEET.side("chest", name)
        dot(a, 0, -4, LINEN[2], 14, 3)
        pixels(a, 3, 5, ["1.......", ".11...1.", "...1.1..", "....1..."], {"1": LINEN[2]})

    for name in ("left", "right", "back"):
        a = SKIN_SHEET.side("belly", name)
        wide = a.shape[1]
        pixels(a, 2, 1, ["1...........1", "1....1......1", ".1...1.....1.", ".1....1....1.", "..1...1...1..", "..1.......1.."], {"1": LINEN[1]})
        dot(a, 0, -3, LINEN[1], wide, 3)

    block("sleeve", LINEN, 3)
    block("sleeve_roll", LINEN, 4)

    for name in AROUND:
        a = SKIN_SHEET.side("sleeve", name)
        pixels(a, 1, 3, ["......1.", ".....11.", "....1...", "........", "1.......", ".11....."], {"1": LINEN[2]})
        dot(a, 0, -2, LINEN[1], 10, 2)
        a = SKIN_SHEET.side("sleeve_roll", name)
        pixels(a, 0, 0, ["4443444434", "3343334333", "1121112111"], {str(i): LINEN[i] for i in range(5)})

    block("upper_arm", SKIN, 3)
    block("forearm", SKIN, 3)

    for name in AROUND:
        dot(SKIN_SHEET.side("upper_arm", name), 0, 11, SKIN[1], 10, 2)
        a = SKIN_SHEET.side("forearm", name)
        dot(a, 0, 0, SKIN[3], 10, 14)
        dot(a, 0, 3, SKIN[4], 3, 4)
        dot(a, 9, 0, SKIN[2], 1, 14)
        dot(a, 0, 9, SKIN[2], 10, 2)

    # Freckles of old burns, and soot
    pixels(SKIN_SHEET.side("forearm", "front"), 3, 2, ["..ss..", ".ss...", "......", "...f..", ".f...."], {"f": FLUSH[1], "s": SOOT[2]})
    pixels(SKIN_SHEET.side("forearm", "right"), 2, 2, ["f....", "...ss", "..ss."], {"f": FLUSH[1], "s": SOOT[2]})


def apron():
    block("bib", LEATHER, 2)
    a = SKIN_SHEET.side("bib", "front")
    pixels(a, 0, 0, [
        "33333333333333333333",
        "34222222222222222243",
        "32222222222222222223",
    ], {str(i): LEATHER[i] for i in range(5)})
    dot(a, 0, 1, LEATHER[3], 1, 21)
    dot(a, 19, 1, LEATHER[1], 1, 21)
    stitches(a, LEATHER[4], x=1)
    stitches(a, LEATHER[3], x=18)
    # Worn smooth where he leans on the anvil, burnt where sparks land
    pixels(a, 3, 18, ["..33333.", ".3333333", "...333.."], {"3": LEATHER[3]})
    pixels(a, 14, 4, [".00.", "0110", ".00."], {str(i): CHAR[i] for i in range(3)})
    pixels(a, 3, 5, [".0.", "010"], {str(i): CHAR[i] for i in range(3)})

    for x in (1, 17):
        pixels(a, x, 1, ["43", "31"], {str(i): BRASS[i] for i in range(5)})

    # The World Tree's leaf with its roots, burnt into the leather and still glowing
    emblem = [
        "....d..",
        "...cd..",
        "..cdcb.",
        ".bcdcb.",
        ".bcdbb.",
        "..bcb..",
        "...b...",
        ".ab.ba.",
    ]
    dot(a, 12, 10, LEATHER[0], 7, 8)

    for sheet in (SKIN_SHEET, GLOW):
        pixels(sheet.side("bib", "front"), 12, 10, emblem, letters(LEAF))

    block("bib_pocket", LEATHER, 3)
    a = SKIN_SHEET.side("bib_pocket", "front")
    dot(a, 0, 0, LEATHER[4], 8, 1)
    dot(a, 0, 1, LEATHER[1], 8, 1)
    stitches(a, LEATHER[4], y=-2)
    block("chisel", IRON, 3)
    dot(SKIN_SHEET.side("chisel", "front"), 0, 0, IRON[5], 1, 6)
    block("punch", WOOD, 3)

    block("strap", LEATHER, 2)

    for name in ("front", "back"):
        a = SKIN_SHEET.side("strap", name)
        dot(a, 0, 0, LEATHER[3], 1, 26)
        dot(a, 3, 0, LEATHER[1], 1, 26)

    a = SKIN_SHEET.side("strap", "top")
    dot(a, 0, 0, LEATHER[3], 4, 16)
    dot(a, 0, 0, LEATHER[4], 1, 16)
    dot(a, 3, 0, LEATHER[2], 1, 16)

    # Under his arms there is no leather
    for name in ("left", "right", "bottom"):
        a = SKIN_SHEET.side("strap", name)
        a[:] = 0
    for name, x in (("right", (0, 15)), ("left", (0, 15))):
        a = SKIN_SHEET.side("strap", name)
        a[0] = (*LEATHER[2], 255)

    block("skirt", LEATHER, 2)

    for name, wide in (("front", 22), ("back", 22)):
        a = SKIN_SHEET.side("skirt", name)
        pixels(a, 0, 0, ["1" * wide, "1" * wide, "2" * wide], {str(i): LEATHER[i] for i in range(5)})
        dot(a, 0, 0, LEATHER[3], 1, 12)
        dot(a, 21, 0, LEATHER[1], 1, 12)

        for x in (5, 16):
            dot(a, x, 9, LEATHER[1], 1, 8)

        # Burnt at the hem, with bites out of it
        pixels(a, 0, 10, [
            "...1......11.......1..",
            ".1111...111111...1111.",
            "1111111111111111111111",
            "0111001111000111100110",
            "0000000110000001000000",
            "0.0000.00000.00000.000",
        ], {str(i): CHAR[min(i + 1, 2)] if i else CHAR[0] for i in range(3)})

        for x in (1, 6, 12, 18):
            a[15, x] = 0

    block("skirt_pocket", LEATHER, 3)
    a = SKIN_SHEET.side("skirt_pocket", "front")
    dot(a, 0, 0, LEATHER[4], 12, 1)
    dot(a, 0, 1, LEATHER[1], 12, 1)
    dot(a, 5, 2, LEATHER[1], 2, 5)
    stitches(a, LEATHER[4], y=-2)

    for x in (0, 11):
        dot(a, x, 0, BRASS[3])

    block("flap", LEATHER, 2)

    for name in AROUND:
        a = SKIN_SHEET.side("flap", name)
        dot(a, 0, 0, LEATHER[1], a.shape[1], 2)
        dot(a, 0, -4, CHAR[2], a.shape[1], 1)
        dot(a, 0, -3, CHAR[1], a.shape[1], 3)

        if a.shape[1] > 4:
            stitches(a, LEATHER[3], x=1)
            a[-1, 2::5] = 0

    block("belt", LEATHER, 1)

    for name in AROUND:
        a = SKIN_SHEET.side("belt", name)
        wide = a.shape[1]
        dot(a, 0, 0, LEATHER[3], wide, 1)
        dot(a, 0, 1, LEATHER[1], wide, 2)
        dot(a, 0, 3, LEATHER[0], wide, 1)
        a[1, 2::5] = (*BRASS[3], 255)
        a[2, 2::5] = (*BRASS[1], 255)

    block("buckle", BRASS, 2)
    pixels(SKIN_SHEET.side("buckle", "front"), 0, 0, ["344443", "4abb.3", "3b3322", "3b2222", "3abb.1", "211110"],
           {**{str(i): BRASS[i] for i in range(5)}, "a": LEATHER[0], "b": LEATHER[1], ".": LEATHER[1]})
    block("pouch", LEATHER, 3)
    block("pouch_flap", LEATHER, 4)

    for name in ("left", "right"):
        pixels(SKIN_SHEET.side("pouch_flap", name), 3, 1, ["3", "2"], {str(i): BRASS[i] for i in range(5)})


def legs():
    block("trunk", CLOTH, 1)
    block("leg", CLOTH, 2)

    for name in AROUND:
        a = SKIN_SHEET.side("leg", name)
        dot(a, 0, 0, CLOTH[1], 10, 3)
        pixels(a, 1, 5, ["1......1", ".11..11.", "...11..."], {"1": CLOTH[1]})

    block("boot", BOOT, 2)
    block("boot_cuff", BOOT, 3)
    block("toe", IRON, 2)

    for name in AROUND:
        a = SKIN_SHEET.side("boot", name)
        dot(a, 0, 0, BOOT[2], 10, 9)
        dot(a, 0, 4, BOOT[1], 10, 1)
        dot(a, 0, -2, BOOT[0], 10, 2)

        if name in ("left", "right"):
            dot(a, 4, 3, LEATHER[4], 2, 3)

        a = SKIN_SHEET.side("boot_cuff", name)
        pixels(a, 0, 0, ["4444444444", "3333333333", "1111111111"], {str(i): BOOT[i] for i in range(5)})
        a = SKIN_SHEET.side("toe", name)
        dot(a, 0, 0, IRON[2], a.shape[1], 5)
        dot(a, 0, 0, IRON[4], a.shape[1], 1)
        dot(a, 0, -2, BOOT[0], a.shape[1], 2)

    pixels(SKIN_SHEET.side("toe", "top"), 0, 0, ["1333333331", "2333333332", "2344444332", "2344333332", "3333333333"], {str(i): IRON[i] for i in range(5)})


def hands():
    block("cuff", GLOVE, 3)

    for name in AROUND:
        a = SKIN_SHEET.side("cuff", name)
        pixels(a, 0, 0, ["4444444444", "2323232323", "3333333333", "3333333333", "1111111111"], {str(i): GLOVE[i] for i in range(5)})
        dot(a, 9, 1, GLOVE[2], 1, 3)

    # He looks into the cuff from above and sees shade
    dot(SKIN_SHEET.side("cuff", "top"), 0, 0, GLOVE[1], 10, 10)

    for skin in ("fist", "palm", "fingers"):
        block(skin, GLOVE, 2)

    for name in ("front", "back"):
        a = SKIN_SHEET.side("fist", name)
        pixels(a, 0, 0, ["3333333333", "3333333332", "2222222222", "2222222222", "3323323323", "2212212212", "2212212212", "1101101101"], {str(i): GLOVE[i] for i in range(5)})
        a = SKIN_SHEET.side("fingers", name)
        pixels(a, 0, 0, ["2212212212", "3213213212", "3213213212", "2212212212", "1101101101"], {str(i): GLOVE[i] for i in range(5)})
        a = SKIN_SHEET.side("palm", name)
        pixels(a, 0, 0, ["3333333333", "3222222221", "3223333221", "3233333321", "3223333221", "3222222221", "2222222221"], {str(i): GLOVE[i] for i in range(5)})

    for name in ("left", "right"):
        a = SKIN_SHEET.side("fist", name)
        pixels(a, 0, 0, ["3333333333", "3333333332", "2222222221", "2222222221", "2222222221", "2222222221", "2222222221", "1111111110"], {str(i): GLOVE[i] for i in range(5)})
        # A patch, sewn on
        pixels(a, 3, 2, ["4343", "3223", "4224", "3434"], {str(i): GLOVE[i] for i in range(5)})

    bottom = SKIN_SHEET.side("fist", "bottom")
    dot(bottom, 0, 0, GLOVE[1], 10, 10)

    for x in (2, 5, 8):
        dot(bottom, x, 0, GLOVE[0], 1, 10)

    block("thumb", GLOVE, 3)
    block("open_thumb", GLOVE, 3)
    block("finger", GLOVE, 3)
    dot(SKIN_SHEET.side("finger", "bottom"), 0, 0, GLOVE[3], 4, 4)
    dot(SKIN_SHEET.side("finger", "bottom"), 0, 0, GLOVE[4], 3, 1)


def tools():
    block("handle", WOOD, 3)

    for name in ("left", "right", "top", "bottom"):
        a = SKIN_SHEET.side("handle", name)
        # Along its length: a leather grip, then bare wood
        length_first = name in ("top", "bottom")
        view = a.transpose(1, 0, 2) if length_first else a
        tone = {"top": 4, "bottom": 1}.get(name, 3)
        dot(view, 0, 0, WOOD[tone], view.shape[1], view.shape[0])
        dot(view, 0, -1, WOOD[max(tone - 1, 0)], view.shape[1], 1)

        # The back end is at x = 0 on his right side and at the far edge on his left
        grip = view[:, ::-1] if name in ("left",) else view

        for x in range(2, 12):
            shade = LEATHER[4 if x % 3 == 0 else 3 if x % 3 == 1 else 1]
            grip[:, x] = (*shade, 255)

    block("pommel", IRON, 3)
    block("hammer_head", IRON, 2)

    for name in AROUND:
        a = SKIN_SHEET.side("hammer_head", name)
        pixels(a, 0, 0, [
            "2222222222",
            "2333333332",
            "2322222212",
            "2322222212",
            "2322222212",
            "2322222212",
            "2322222212",
            "2322222212",
            "2111111112",
            "1111111111",
        ], {str(i): IRON[i] for i in range(6)})

    # His mark, an ember rune
    rune = ["..e...", ".eee..", "ee.ee.", "..e...", "..e...", ".e.e.."]
    for name in ("left", "right"):
        a = SKIN_SHEET.side("hammer_head", name)
        pixels(a, 2, 2, rune, {"e": FIRE[1]})
        pixels(GLOW.side("hammer_head", name), 2, 2, rune, {"e": FIRE[2]})

    block("hammer_face", IRON, 3)

    for name in AROUND:
        a = SKIN_SHEET.side("hammer_face", name)
        pixels(a, 0, 0, ["4554444443", "3333333332", "2222222221"], {str(i): IRON[i] for i in range(6)})

    for name in ("top", "bottom"):
        a = SKIN_SHEET.side("hammer_face", name)
        dot(a, 0, 0, IRON[3], 10, 10)
        dot(a, 1, 1, IRON[4], 8, 8)
        dot(a, 1, 1, IRON[5], 8, 1)
        dot(a, 1, 1, IRON[5], 1, 8)

    block("tong", IRON, 1)

    for name in ("left", "right", "top", "bottom"):
        a = SKIN_SHEET.side("tong", name)
        dot(a, 0, 0, IRON[{"top": 3, "bottom": 0}.get(name, 1)], a.shape[1], a.shape[0])
        dot(a, 0, 0, IRON[{"top": 3, "bottom": 0}.get(name, 2)], a.shape[1], 1)

    block("rivet", IRON, 3)

    # The iron on the anvil, cold here. How it glows is on a texture of its own, which fades as it cools
    block("bar", IRON, 1)
    warm = {
        "top": ["33444443333333", "34444444444332", "34444444444432", "34444444444432", "33444444443322", "23333333333222"],
        "front": ["33444444444332", "23334444433322", "12223333222111"],
        "back": ["23333333333332", "22333333333222", "11222222222111"],
        "left": ["233332", "122221", "111111"],
        "right": ["344443", "333333", "222222"],
    }

    for name, rows in warm.items():
        pixels(HOT.side("bar", name), 0, 0, rows, {str(i): FIRE[i] for i in range(5)})

    # The light of a blow
    for skin, name in (("flash", "front"), ("flash", "back"), ("flash_flat", "top"), ("flash_flat", "bottom")):
        a = HOT.side(skin, name)
        size = a.shape[0]
        middle = (size - 1) / 2

        for y in range(size):
            for x in range(size):
                dx, dy = abs(x - middle), abs(y - middle)
                straight = min(dx, dy) * 3.4 + max(dx, dy)
                diagonal = abs(dx - dy) * 1.6 + max(dx, dy) * 1.5
                far = min(straight, diagonal) / (middle + 0.5)

                if far < 1:
                    tone = 4 if far < 0.45 else 3 if far < 0.72 else 2
                    a[y, x] = (*FIRE[tone], 235 if far < 0.72 else 170)


def spark():
    """What flies off the iron. It points along its way, to the right."""
    image = np.zeros((8, 8, 4), np.uint8)
    pixels(image, 0, 3, ["..223344", ".1223344"], {str(i): FIRE[i] for i in range(5)})
    path = TEXTURES / "particle/smith_spark.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(image).save(path)


# --- the Java class ------------------------------------------------------------------------------------------------

def number(value):
    return f"{round(value, 3) + 0.0}F"


def java(path=JAVA, who="the blacksmith is", script=Path(__file__).name):
    names = {None: "root"}
    lines = []

    for part in PARTS:
        variable = "".join(w if i == 0 else w.capitalize() for i, w in enumerate(part.name.split("_")))
        names[part.name] = variable
        used = any(p.parent == part.name for p in PARTS)
        boxes = []
        mirrored = False

        for box in part.boxes:
            u, v = CORNERS[box.skin]
            flip = "" if box.mirror == mirrored else f".mirror({str(box.mirror).lower()})"
            mirrored = box.mirror
            grow = f", new CubeDeformation({number(box.grow)})" if box.grow else ""
            boxes.append(f"\n\t\t\t\t{flip}.texOffs({u}, {v}).addBox({', '.join(number(n) for n in (*box.at, *box.size))}{grow})")

        x, y, z = (number(n) for n in part.pivot)

        if part.turn:
            turn = ", ".join(number(np.radians(n)) for n in part.turn)
            pose = f"PartPose.offsetAndRotation({x}, {y}, {z}, {turn})"
        else:
            pose = f"PartPose.offset({x}, {y}, {z})"

        start = f"PartDefinition {variable} = " if used else ""
        lines.append(f"\t\t{start}{names[part.parent]}.addOrReplaceChild(\"{part.name}\", CubeListBuilder.create(){''.join(boxes)}, {pose});")

    body = "\n".join(lines)
    path.write_text(f"""package io.github.slydera.rex.client.smith;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** The boxes that {who} made of. Written by {{@code art/{script}}}, together with the texture: change them there. */
final class {path.stem} {{
	private {path.stem}() {{
	}}

	static LayerDefinition create() {{
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
{body}
		return LayerDefinition.create(mesh, {SIZE}, {SIZE});
	}}
}}
""")


def main():
    for paint in (head, hairs, headgear, clothes, apron, legs, hands, tools, spark):
        paint()

    SKIN_SHEET.save("entity/blacksmith.png")
    GLOW.save("entity/blacksmith_glow.png")
    HOT.save("entity/blacksmith_hot.png")
    java()


if __name__ == "__main__":
    main()
