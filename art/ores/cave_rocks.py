"""Paints the rocks that the caves are made of and writes all that their blocks need: python3 art/ores/cave_rocks.py [id ...]

Writes the textures, models, blockstates, items, loot tables and names of the rocks in src/main/resources/caves.json, and
the blocks that show Minecraft's own ores in these rocks. What belongs to all blocks at once, such as the pickaxe tag, is
up to finish.py.

A cave has thousands of the same rock, and a texture that repeats in every block looks like wallpaper. So each rock is
painted as one large picture that is 4 blocks wide and high and fits to itself at the edges. Every block shows its part of
it: the block state says where in the 4 x 4 x 4 it is, see CaveRock.java. Needs the same packages as orekit.py.
"""
import json
import sys

from orekit import ASSETS, ROOT, rgb  # first, as it brings bpy along
import numpy as np
from PIL import Image

DATA = ROOT / "src/main/resources/data/rex"
CAVES = ROOT / "src/main/resources/caves.json"
ORES = ROOT / "src/main/resources/ores.json"
TEXTURES = ASSETS / "textures/block/cave"
MODELS = ASSETS / "models/block/cave"
TILES = 4  # as in CaveRock.java
SIZE = 16 * TILES

ROCKS = {}


def rock(name):
    """Registers the function that returns the pictures of this rock: side, and if they differ top and glow. See picture()."""
    def register(function):
        ROCKS[name] = function
        return function
    return register


# --- patterns. Each is a square of SIZE x SIZE pixels that fits to itself -------------------------------------------------
# The rocks are drawn like Minecraft's own: 16 pixels for a block, a handful of colours from dark to light that also change
# their hue, hard edges, and light from the upper left.


def cloud(count, seed):
    """Soft noise from 0 to 1 with count blobs along the picture."""
    values = np.random.default_rng(seed).random((count, count))
    at = (np.arange(SIZE) + 0.5) / SIZE * count
    x, y = np.meshgrid(at, at)
    i, j = np.floor(x).astype(int), np.floor(y).astype(int)
    u, v = x - i, y - j
    u, v = u * u * (3 - 2 * u), v * v * (3 - 2 * v)

    def corner(dx, dy):
        return values[(j + dy) % count, (i + dx) % count]
    return (corner(0, 0) * (1 - u) + corner(1, 0) * u) * (1 - v) + (corner(0, 1) * (1 - u) + corner(1, 1) * u) * v


def grain(seed):
    """A random number for each pixel, from 0 to 1."""
    return np.random.default_rng(seed).random((SIZE, SIZE))


def chips(count, seed, wide=1.0, high=1.0, bend=0.0, slant=0.0):
    """Angular pieces, about count x count of them. Returns, for each pixel, what one needs to draw them:

    number   a random number of the piece
    right    how far right of the middle of its piece the pixel is, in pieces, and below in the same way
    lit      whether another piece begins above or to the left, dark whether one does below or to the right
    """
    p = np.random.default_rng(seed).random((count, count, 3))
    at = (np.arange(SIZE) + 0.5) / SIZE * count
    x, y = np.meshgrid(at, at)
    x, y = x + bend * (cloud(count * 2, seed + 500) - 0.5), y + bend * (cloud(count * 2, seed + 501) - 0.5)
    nearest, number, right, below = np.full(x.shape, 99.0), *np.zeros((3, *x.shape))
    for j in range(-2, count + 2):
        for i in range(-2, count + 2):
            a, b, c = p[j % count, i % count]
            dx, dy = x - i - 0.1 - 0.8 * a, y - j - 0.1 - 0.8 * b
            far = np.hypot((dx + slant * dy) / wide, (dy - slant * dx) / high)
            near = far < nearest
            nearest, number, right, below = (np.where(near, new, old) for new, old in ((far, nearest), (c + i % count + j % count * count, number), (dx, right), (dy, below)))

    def differs(axis, by):
        return np.roll(number, by, axis) != number
    return number % 1, right, below, differs(0, 1) | differs(1, 1), differs(0, -1) | differs(1, -1)


def shades(tone, colors):
    """Gives each pixel one of the colours: tone 0 is the first, 1 the second and so on."""
    palette = np.array([rgb(color) for color in colors])
    return palette[np.clip(np.floor(tone + 0.5), 0, len(colors) - 1).astype(int)]


def pick(where, a, b):
    return np.where(where[..., None], a, b)


def picture(color, alpha=1.0):
    return np.dstack([color, np.broadcast_to(np.asarray(alpha, float), color.shape[:2])])


# --- the rocks ---------------------------------------------------------------------------------------------------------


@rock("cave_ice")
def ice():
    """Glacier ice in large slabs with bright edges and deep blue cracks. The floors are covered in snow."""
    blue = ("#4a86d4", "#68a8ea", "#86c2f6", "#a2d6fc", "#bfe7ff", "#dcf5ff", "#f8feff")
    snow = ("#b9daf4", "#d2e9fa", "#e4f3fd", "#f1f9ff", "#fbfeff")
    number, right, below, lit, dark = chips(6, 211, 1.5, 0.8, 0.5, 0.25)
    tone = 1.4 + 1.5 * number - 1.0 * below + 1.6 * (cloud(16, 212) - 0.5) + 0.8 * (cloud(5, 213) - 0.5)
    tone = np.where(dark & ~lit, tone - 1.3, tone)
    tone = np.where(lit & ~dark, np.maximum(tone + 1.5, 4), tone)
    # Thin white scratches
    scratch = (np.abs(cloud(9, 214) - 0.5) < 0.02) & (cloud(6, 215) > 0.55)
    floor = 0.9 + 1.9 * cloud(9, 216) + 1.5 * cloud(20, 217) + 0.9 * (grain(218) > 0.96)
    return {"side": picture(shades(np.where(scratch, 5, tone), blue)), "top": picture(shades(floor, snow))}


def mirrors(seed, colors, brighter):
    """Every facet shows a piece of a bright sky and a dark ground, with a hard line between them."""
    number, right, below, lit, dark = chips(7, seed, 1.25, 0.9, 0.0, 0.2)
    lean = np.floor(number * 17) % 3 - 1
    horizon = below + 0.6 * right * lean + 0.6 * (number - 0.5)
    tone = np.where(horizon < 0, 3.3 + 1.6 * horizon, 1.5 + 1.2 * horizon) + brighter + 0.8 * (number - 0.5)
    tone = np.where((horizon < -0.16) & (horizon > -0.3) & (number > 0.45), tone + 1.2, tone)
    tone = np.where(dark & ~lit, tone - 1.0, tone)
    return picture(shades(np.where(lit & ~dark, tone + 1.3, tone), colors))


@rock("reflectistone")
def reflectistone():
    """Broken steel like a heap of mirrors. What lies on the floor mirrors a blue sky."""
    steel = ("#2b3750", "#40506f", "#586d8f", "#7690b0", "#9ab5ce", "#c3dcec", "#f0faff")
    sky = ("#2a549c", "#3a72c4", "#4f92e2", "#6fb0f4", "#96ccfc", "#c2e6ff", "#f4fcff")
    return {"side": mirrors(221, steel, 0.0), "top": mirrors(222, sky, 0.3)}


@rock("crystallized_stone")
def crystallized_stone():
    """Violet crystals grown into each other, with bright tips here and there."""
    violet = ("#33285a", "#483a78", "#614f98", "#7e6bb8", "#a08ed6", "#c8b6f0", "#f3e8ff")
    number, right, below, lit, dark = chips(9, 231, 0.8, 1.45, 0.0, 0.35)
    light = -0.85 * right - 0.35 * below
    tone = 1.1 + 1.7 * number + np.where(light > 0.02, 0.9, 0.0) + 0.8 * (cloud(5, 232) - 0.5)
    tone = np.where(dark & ~lit, tone - 1.1, tone)
    tone = np.where(lit & ~dark & (number > 0.4), tone + 0.9, tone)
    tone = np.where((number > 0.82) & (light > 0.1), tone + 1.5, tone)
    return {"side": picture(shades(tone, violet))}


@rock("celestone")
def celestone():
    """Pale, smooth rock. Long glowing veins of fire, water, plants and air run through it."""
    pale = ("#9497ab", "#b3b6c6", "#ced0db", "#e1e2e9", "#eeeef1", "#f8f7f5", "#ffffff")
    elements = (("#c8400f", "#fb8322", "#ffd264"), ("#1a62cc", "#2f9ff4", "#a2e8ff"), ("#25892c", "#54cc3e", "#cbf884"), ("#7f4cd8", "#b985fa", "#f0d8ff"))
    number, right, below, lit, dark = chips(7, 241, 1.35, 0.9, 0.4)
    tone = 3.0 + 1.3 * number - 0.8 * below + 1.4 * (cloud(16, 242) - 0.5)
    tone = np.where(dark & ~lit, tone - 1.2, tone)
    tone = np.where(lit & ~dark, tone + 0.9, tone)
    piece, _, _, _, crack = chips(3, 243, 1.0, 1.0, 0.7)
    strength = cloud(3, 248)
    vein = crack & (strength > 0.5)
    # Each quarter of the picture, with soft borders, belongs to one element
    half = SIZE // 2
    y, x = np.mgrid[0:SIZE, 0:SIZE]
    wobble = (12 * (cloud(6, 245) - 0.5)).astype(int)
    element = ((x + wobble) % SIZE) // half + 2 * (((y + wobble) % SIZE) // half)
    tone = np.where(np.roll(vein, 1, 0) | np.roll(vein, -1, 0) | np.roll(vein, 1, 1) | np.roll(vein, -1, 1), tone - 0.9, tone)
    light = np.zeros((SIZE, SIZE, 3))
    for k, colors in enumerate(elements):
        light = pick(element == k, shades(np.clip((strength - 0.5) * 9 + 0.8 * (grain(246) - 0.5), 0, 2), colors), light)
    return {"side": picture(shades(tone, pale)), "glow": picture(light, vein)}


def marble(seed, colors):
    """With gold in its cracks."""
    gold = ("#9a6512", "#d99f20", "#fad444", "#fff6bc")
    n = 0.55 * cloud(7, seed) + 0.45 * cloud(15, seed + 1)
    tone = 0.9 + 4.2 * n - 1.1 * (np.abs(cloud(6, seed + 2) - 0.5) < 0.025)
    color = shades(tone, colors)
    vein = chips(4, seed + 3, 1.1, 1.0, 0.7)[4] & (cloud(5, seed + 4) > 0.42)
    color = pick(np.roll(vein, 1, 0) & ~vein, color * 0.8, color)
    shine = 0.6 * cloud(12, seed + 5) + 0.4 * grain(seed + 6)
    return picture(pick(vein, shades(4.2 * shine - 0.5, gold), color))


@rock("etherstone")
def etherstone():
    """Marble of heaven, mended with gold."""
    return {"side": marble(251, ("#93a3c4", "#aebdd8", "#c6d3e7", "#dae4f2", "#eaf1fa", "#f8fcff")),
            "top": marble(261, ("#7ba2dc", "#92b8ec", "#aacdf8", "#c2defe", "#d9ecff", "#f2faff"))}


@rock("prismatistone")
def prismatistone():
    """Cut gems in shades of grey. The game gives them their colour, which runs through the whole rainbow along the cave."""
    grey = ("#6a6a6a", "#868686", "#a0a0a0", "#b8b8b8", "#d0d0d0", "#e8e8e8", "#ffffff")
    number, right, below, lit, dark = chips(6, 271)
    # Facets around a flat middle, each with its own share of the light from the upper left
    side = np.floor((np.arctan2(below, right) / (2 * np.pi) + number) * 6)
    middle = (side + 0.5) / 6 - number
    light = -np.cos(2 * np.pi * (middle - 0.125))
    tone = 2.3 + 1.7 * light + 0.9 * (number - 0.5)
    tone = np.where(np.hypot(right, below) < 0.2, 4.0 + number, tone)
    tone = np.where(dark & ~lit, tone - 0.9, tone)
    tone = np.where(lit & ~dark, tone + 0.9, tone)
    return {"side": picture(shades(np.where((grain(272) > 0.992) & (tone > 3), 6, tone), grey))}


@rock("voidstone")
def voidstone():
    """Nearly black slate. Violet light shines out of its cracks."""
    black = ("#06060e", "#0e0f1d", "#17192d", "#222540", "#32375a", "#4c5380")
    violet = ("#3a14b4", "#6229f0", "#9d61ff", "#e2ccff")
    number, right, below, lit, dark = chips(8, 281, 1.6, 0.7, 0.4)
    tone = 1.6 + 1.4 * number - 0.9 * below + 1.6 * (cloud(16, 282) - 0.5)
    tone = np.where(dark & ~lit, tone - 1.2, tone)
    tone = np.where(lit & ~dark, tone + 1.0, tone)
    strength = cloud(3, 287)
    crack = chips(3, 284, 1.2, 0.9, 0.8)[4] & (strength > 0.52)
    star = (grain(285) > 0.9965) & ~crack
    light = shades(np.where(star, 2.6, (strength - 0.52) * 7 + 1.2 * (grain(286) - 0.5)), violet)
    return {"side": picture(shades(tone, black)), "glow": picture(light, crack | star)}


def nuggets(seed, brighter):
    gold = ("#8a4f08", "#b9760f", "#dc9c1c", "#f3bf31", "#fddb56", "#fff09a", "#fffde2")
    number, right, below, lit, dark = chips(9, seed, 1.25, 0.95, 0.3)
    tone = 2.7 + 0.8 * number - 1.6 * below - 1.0 * right + brighter
    tone = np.where(dark & ~lit, 0.7 + 1.2 * number, tone)
    return picture(shades(np.where((np.hypot(right + 0.2, below + 0.22) < 0.11 + 0.08 * number) & ~dark, 5.6, tone), gold))


@rock("goldstone")
def goldstone():
    """A wall of nuggets."""
    return {"side": nuggets(291, 0.0), "top": nuggets(292, 0.4)}


# Rocks that the game colours, see CaveColors.java, with the colour of the item
TINTED = {"prismatistone": -4153089}


# --- Minecraft's ores in these rocks -----------------------------------------------------------------------------------

# How the pieces of an ore look: its colours from dark to light, and how large they are
LUMPS = {
    "copper": (("#8a4128", "#c4633f", "#ec8a5e", "#ffc09a"), 2.2),
    "iron": (("#8a634c", "#bf977c", "#e3bda3", "#fbe8da"), 2.2),
    "coal": (("#101016", "#22232c", "#383a47", "#666a7a"), 2.4),
    "gold": (("#9a620e", "#e4a31f", "#ffd93f", "#fffac4"), 2.2),
    "emerald": (("#0b6a37", "#14b257", "#3fec86", "#d2ffe1"), 2.1),
    "quartz": (("#a9a3b4", "#d9d4de", "#f3f0f4", "#ffffff"), 2.4),
}
PATINA = ("#2f7a68", "#48a08a", "#6fd0b4", "#aef0da")
PLACES = ((4.2, 3.6), (10.6, 3.0), (7.4, 8.2), (13.2, 8.6), (3.2, 11.6), (10.0, 13.0))


def lumps(name):
    """An ore without the rock around it, on 16 x 16 pixels. Each lump has a light and a dark side, and a shadow below."""
    colors, radius = LUMPS[name]
    random = np.random.default_rng((sum(map(ord, name)), 5))
    image = np.zeros((16, 16, 4))
    y, x = np.mgrid[0:16, 0:16] + 0.5
    for k, (x0, y0) in enumerate(PLACES):
        dx, dy = x - x0 - random.uniform(-0.8, 0.8), y - y0 - random.uniform(-0.8, 0.8)
        turn, r = random.uniform(0, np.pi), radius * random.uniform(0.7, 1.2)
        along, across = dx * np.cos(turn) + dy * np.sin(turn), dy * np.cos(turn) - dx * np.sin(turn)
        lump = np.abs(along) / 1.3 + np.abs(across) < r
        hues = PATINA if name == "copper" and k in (1, 4) else colors
        shadow = (np.roll(lump, 1, 0) | np.roll(np.roll(lump, 1, 0), 1, 1)) & ~lump & (image[..., 3] == 0)
        image[shadow] = (*(rgb(hues[0]) * 0.7), 1)
        image[lump] = picture(shades(np.clip(1.45 - 1.25 * (dx + dy) / r, 0, 3), hues))[lump]
    return image


# --- files -------------------------------------------------------------------------------------------------------------


def save(name, image):
    Image.fromarray((image * 255 + 0.5).astype(np.uint8), "RGBA").save(TEXTURES / f"{name}.png")


def tiles(name, image):
    """Cuts a picture into the textures of the blocks: name_<column>_<row>."""
    for row in range(TILES):
        for column in range(TILES):
            save(f"{name}_{column}_{row}", image[row * 16:row * 16 + 16, column * 16:column * 16 + 16])


def faces(x, y, z):
    """Which part of the picture each side of the block shows, so that the parts meet when one looks at a wall."""
    last = TILES - 1
    return {"north": (last - x, last - y), "south": (x, last - y), "west": (z, last - y), "east": (last - z, last - y), "up": (x, z), "down": (x, last - z)}


def cube(names, x=0, y=0, z=0, tinted=False):
    """The model of one part of a rock, whose pictures are names: some of side, top and glow."""
    parts, textures = faces(x, y, z), {}
    for face, (column, row) in parts.items():
        kind = "top" if face == "up" and "top" in names else "side"
        textures[face] = f"rex:block/cave/{names[kind]}_{column}_{row}"
        if "glow" in names:
            textures[f"{face}_glow"] = f"rex:block/cave/{names['glow']}_{column}_{row}"
    textures["particle"] = textures["south"]

    def element(ending="", **light):
        tint = {"tintindex": 0} if tinted else {}
        return {"from": [0, 0, 0], "to": [16, 16, 16], **light, "faces": {face: {"texture": f"#{face}{ending}", "cullface": face, **tint} for face in parts}}
    elements = [element()]
    if "glow" in names:
        # Light from the model itself, and the bright shade of a top on all sides
        elements.append(element("_glow", light_emission=15, shade_direction_override="up"))
    return {"parent": "minecraft:block/block", "textures": textures, "elements": elements}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent="\t", ensure_ascii=False) + "\n")


def places():
    return [(x, y, z) for x in range(TILES) for y in range(TILES) for z in range(TILES)]


def write_rock(name):
    pictures = ROCKS[name]()
    names = {kind: name if kind == "side" else f"{name}_{kind}" for kind in pictures}
    for kind, image in pictures.items():
        tiles(names[kind], image)
    for x, y, z in places():
        write(MODELS / f"{name}_{x}{y}{z}.json", cube(names, x, y, z, name in TINTED))
    write(ASSETS / f"blockstates/{name}.json", {"variants": {f"x={x},y={y},z={z}": {"model": f"rex:block/cave/{name}_{x}{y}{z}"} for x, y, z in places()}})
    tint = {"tints": [{"type": "minecraft:constant", "value": TINTED[name]}]} if name in TINTED else {}
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"rex:block/cave/{name}_000", **tint}})
    write(DATA / f"loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{
        "rolls": 1, "entries": [{"type": "minecraft:item", "name": f"rex:{name}"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})


def write_ores(caves):
    """One block for each of Minecraft's ores: the rock of the cave, and the ore on top of it."""
    for ore in json.loads(ORES.read_text()):
        if "block" in ore:
            name = f"cave_{ore['id']}"
            save(f"ore_{ore['id']}", lumps(ore["id"]))
            write(MODELS / f"ore_{ore['id']}.json", {"parent": "minecraft:block/block", "textures": {"all": f"rex:block/cave/ore_{ore['id']}", "particle": "#all"}, "elements": [
                {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {face: {"texture": "#all", "cullface": face} for face in faces(0, 0, 0)}}]})
            parts = [{"when": {"cave": str(number), "x": str(x), "y": str(y), "z": str(z)}, "apply": {"model": f"rex:block/cave/{cave['rock']}_{x}{y}{z}"}} for number, cave in enumerate(caves) for x, y, z in places()]
            write(ASSETS / f"blockstates/{name}.json", {"multipart": [*parts, {"apply": {"model": f"rex:block/cave/ore_{ore['id']}"}}]})


def main():
    TEXTURES.mkdir(parents=True, exist_ok=True)
    caves = json.loads(CAVES.read_text())
    rocks = {cave["rock"]: cave["rock_name"] for cave in caves}
    for name in sys.argv[1:] or rocks:
        for old in [*TEXTURES.glob(f"{name}*.png"), *MODELS.glob(f"{name}*.json")]:
            old.unlink()
        write_rock(name)
    write_ores(caves)
    lang, layer = ASSETS / "lang/en_us.json", DATA / "tags/item/tier/layer.json"
    write(lang, json.loads(lang.read_text()) | {f"block.rex.{name}": title for name, title in rocks.items()})
    values = json.loads(layer.read_text())["values"]
    write(layer, {"values": values + [f"rex:{name}" for name in rocks if f"rex:{name}" not in values]})


if __name__ == "__main__":
    main()
