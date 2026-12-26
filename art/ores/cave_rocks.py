"""Paints the rocks that the caves are made of and writes all that their blocks need: python3 art/ores/cave_rocks.py [id ...]

Writes the textures, models, blockstates, items, loot tables and names of the rocks in src/main/resources/caves.json. What
belongs to all blocks at once, such as the pickaxe tag, is up to finish.py.

A cave has thousands of the same rock, so every rock has several pictures that the game picks from by chance. Those of rocks
without an outline fit beside each other in any order: their patterns are laid on a grid whose outer points are the same in
all of them. Needs the same packages as orekit.py.
"""
import json
import sys

from orekit import ASSETS, ROOT, _pixels, _rgba, _shrink, mix, ramp, rgb, smooth  # first, as it brings bpy along
import numpy as np
from PIL import Image

DATA = ROOT / "src/main/resources/data/rex"
CAVES = ROOT / "src/main/resources/caves.json"
TEXTURES = ASSETS / "textures/block/cave"
FINE = 3  # how many points across are painted for each pixel
SIDES = ("north", "south", "west", "east")

ROCKS = {}


def rock(name):
    """Registers the function that returns the models of this rock, as a list of dictionaries, see cube()."""
    def register(function):
        ROCKS[name] = function
        return function
    return register


# --- patterns that fit beside each other. x goes right and y down, both from 0 to 1 ------------------------------------


def grid(size=16):
    at = (np.arange(size * FINE) + 0.5) / (size * FINE)
    return np.meshgrid(at, at)


def points(count, variant, seed, last):
    """count x count x 3 random numbers. Those of the first row and column, and up from last, are the same for all variants."""
    same, own = (np.random.default_rng((seed, k)).random((count, count, 3)) for k in (0, variant + 1))
    same[1:last, 1:last] = own[1:last, 1:last]
    return same


def blobs(count, variant, seed, x, y):
    """Soft noise from 0 to 1 with count blobs along a block."""
    values = points(count, variant, seed, count)[..., 0]
    values[0], values[1:, 0] = 0.25 + 0.5 * values[0], 0.25 + 0.5 * values[1:, 0]  # what repeats in all of them must not stand out
    i, j = np.floor(x * count).astype(int), np.floor(y * count).astype(int)
    u, v = x * count - i, y * count - j
    u, v = u * u * (3 - 2 * u), v * v * (3 - 2 * v)

    def at(dx, dy):
        return values[(j + dy) % count, (i + dx) % count]
    return (at(0, 0) * (1 - u) + at(1, 0) * u) * (1 - v) + (at(0, 1) * (1 - u) + at(1, 1) * u) * v


def facets(count, variant, seed, x, y):
    """Cells with straight borders: (random number of the cell, how far right of its middle, how far below it, in cells)."""
    p = points(count, variant, seed, count - 1)
    nearest, number, right, below = np.full(x.shape, 9.0), *np.zeros((3, *x.shape))
    for j in range(-1, count + 1):
        for i in range(-1, count + 1):
            a, b, c = p[j % count, i % count]
            dx, dy = x * count - i - 0.1 - 0.8 * a, y * count - j - 0.1 - 0.8 * b
            near = np.hypot(dx, dy) < nearest
            nearest, number, right, below = (np.where(near, new, old) for new, old in ((np.hypot(dx, dy), nearest), (c, number), (dx, right), (dy, below)))
    return number, right, below


# --- files -------------------------------------------------------------------------------------------------------------


def paint(names, function, colors=7, crisp=0.4, size=16):
    """Paints one texture for each name with function(variant, x, y). All share a palette of so many colours."""
    x, y = grid(size)
    images = [_shrink(_rgba(function(k, x, y), x.shape), FINE) for k in range(len(names))]
    if colors:
        images = _pixels(images, colors, crisp)
    for name, image in zip(names, images):
        Image.fromarray((image * 255 + 0.5).astype(np.uint8), "RGBA").save(TEXTURES / f"{name}.png")
    return names


def numbered(name, count):
    return [name if k == 0 else f"{name}_{k}" for k in range(count)]


def cube(side, top=None, bottom=None, glow=None, **more):
    """A model. glow is a texture that shines on top of all faces, weight=3 makes the model three times as common."""
    if not (top or glow):
        return {"parent": "minecraft:block/cube_all", "textures": {"all": side}, **more}
    if not glow:
        return {"parent": "minecraft:block/cube_bottom_top", "textures": {"side": side, "top": top, "bottom": bottom or top}, **more}
    faces = {face: "#side" for face in SIDES} | {"up": "#top", "down": "#bottom"}

    def element(texture=None, **light):
        return {"from": [0, 0, 0], "to": [16, 16, 16], **light, "faces": {f: {"texture": texture or t, "cullface": f} for f, t in faces.items()}}
    # Light from the model itself, and the bright shade of a top on all sides
    shine = element("#glow", light_emission=15, shade_direction_override="up")
    textures = {"particle": side, "side": side, "top": top or side, "bottom": bottom or top or side, "glow": glow}
    return {"parent": "minecraft:block/block", "textures": textures, "elements": [element(), shine], **more}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent="\t", ensure_ascii=False) + "\n")


def write_rock(name, models, turns=(0,)):
    """turns: around the y axis, in degrees."""
    variants = []
    for k, model in enumerate(models):
        weight = {"weight": model.pop("weight")} if "weight" in model else {}
        model["textures"] = {slot: t if t[0] == "#" else f"rex:block/cave/{t}" for slot, t in model["textures"].items()}
        file = numbered(name, len(models))[k]
        write(ASSETS / f"models/block/cave/{file}.json", model)
        variants += [{"model": f"rex:block/cave/{file}", **({"y": turn} if turn else {}), **weight} for turn in turns]
    write(ASSETS / f"blockstates/{name}.json", {"variants": {"": variants}})
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"rex:block/cave/{name}"}})
    write(DATA / f"loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{
        "rolls": 1, "entries": [{"type": "minecraft:item", "name": f"rex:{name}"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})


# --- the rocks ---------------------------------------------------------------------------------------------------------


@rock("cave_ice")
def ice():
    """Frosted plates with fine white cracks."""
    def look(k, x, y):
        bend = (blobs(4, k, 5, x, y) - 0.5) * 0.1
        number, right, below = facets(4, k, 11, x + bend, y - bend)
        lean = right * np.cos(number * 40) + below * np.sin(number * 40)
        frost = blobs(4, k, 2, x, y) * 0.6 + blobs(8, k, 3, x, y) * 0.4
        color = ramp(0.5 * frost + 0.25 * number + 0.3 * lean + 0.12, (0.1, "#8fc4ee"), (0.4, "#a4d2f4"), (0.65, "#b5ddf9"), (0.9, "#c6e8fd"))
        crack = smooth(np.abs(blobs(4, k, 14, x, y) - 0.52), 0.045, 0.02) * smooth(blobs(4, k, 8, x, y), 0.4, 0.55)
        return mix(color, "#dcf3ff", crack * 0.9)
    return [cube(t) for t in paint(numbered("cave_ice", 4), look, 7, 0.3)]


@rock("reflectistone")
def reflectistone():
    """Polished steel: the top mirrors the sky, and a few sides have a gleam across them."""
    def side(k, x, y):
        color = ramp(np.floor(y * 16) / 15, (0, "#b9cbe4"), (0.07, "#9fb3d1"), (0.4, "#8095b6"), (1, "#60759a"))
        across = np.floor(x * 16) + np.floor(y * 16) - 11
        return mix(color, "#d6e6f8", k * (0.5 * ((across >= 0) & (across < 4)) + 0.35 * (across == 5)))

    def top(k, x, y):
        return ramp(blobs(4, k, 31, x, y), (0.2, "#5db1f2"), (0.8, "#7cc4f8"))
    plain, gleam = paint(["reflectistone", "reflectistone_gleam"], side, None)
    tops = paint(numbered("reflectistone_top", 3), top, 4, 0)
    bottom, = paint(["reflectistone_bottom"], lambda k, x, y: ramp(blobs(4, 0, 4, x, y), (0, "#8d9198"), (1, "#9a9fa8")), 3, 0)
    return [cube(plain, top, bottom, weight=4) for top in tops] + [cube(gleam, tops[0], bottom)]


@rock("crystallized_stone")
def crystallized_stone():
    """Crystals grown into each other. The light falls on them from the upper left, and on some of them the edge glints."""
    def look(k, x, y):
        number, right, below = facets(4, k, 29, x, y)
        light = -0.6 * right - 0.8 * below
        color = ramp(0.2 + 0.45 * number + 0.45 * light + 0.15 * blobs(8, k, 6, x, y), (0, "#4f486a"), (0.35, "#69618a"), (0.65, "#7f76a2"), (0.95, "#978eb9"))
        return mix(color, "#cdc3ea", (number > 0.66) * (light > 0.3) * 0.9)
    return [cube(t) for t in paint(numbered("crystallized_stone", 4), look, 8, 0.2)]


@rock("celestone")
def celestone():
    """Engraved arcs around the corners of a square, turned by chance. All cross the edges at a quarter and at three, so they always meet."""
    def arcs(u, v, flip, radii):
        u = np.where(flip, 1 - u, u)
        d = np.minimum(np.hypot(u, v), np.hypot(1 - u, 1 - v))
        return np.stack([d - r for r in radii])

    def look(k, x, y):
        if k < 2:  # one large square
            off, width = arcs(x, y, k == 1, (0.25, 0.75)), 1
        else:  # 2 x 2 small ones
            turned = np.array((((1, 0), (0, 1)), ((0, 0), (1, 0)), ((0, 1), (0, 0)), ((1, 1), (0, 1)))[k - 2])
            i, j = (x * 2).astype(int), (y * 2).astype(int)
            off, width = arcs(x * 2 - i, y * 2 - j, turned[j, i] == 1, (0.5,)), 2
        off = np.take_along_axis(off, np.abs(off).argmin(0)[None], 0)[0] / width
        color = mix("#eceef2", "#f5f6f8", smooth(np.abs(off), 0.08, 0.16))
        return mix(color, "#d6d9e1", np.abs(off) < 0.045)
    return [cube(t, weight=2 if k < 2 else 1) for k, t in enumerate(paint(numbered("celestone", 6), look, 6, 0))]


def outline(color):
    """The edges of a block, half a pixel wide: with the neighbour's half they are one."""
    def look(_, x, y):
        near = np.minimum(np.minimum(x, 1 - x), np.minimum(y, 1 - y)) < 1 / 32
        return np.concatenate([np.broadcast_to(rgb(color), x.shape + (3,)), near[..., None]], -1)
    return look


@rock("etherstone")
def etherstone():
    """Marble in golden frames."""
    def look(dark, light, vein):
        def marble(k, x, y):
            n = blobs(4, k, 51, x, y) * 0.75 + blobs(8, k, 52, x, y) * 0.25
            line = np.abs(blobs(4, k + 9, 53, x + 0.2 * n, y) - 0.5)
            return mix(ramp(n, (0.2, dark), (0.8, light)), vein, smooth(line, 0.05, 0.02) * 0.7)
        return marble
    sides = paint(numbered("etherstone", 4), look("#abb4c2", "#bbc4d0", "#cdd5df"), 5, 0)
    tops = paint(numbered("etherstone_top", 4), look("#8bb0e2", "#9bbeea", "#b4d0f3"), 5, 0)
    frame, = paint(["etherstone_edge"], outline("#e0c81c"), None, size=32)
    return [cube(s, t, s, frame) for s, t in zip(sides, tops)]


JEWELS = ("#5a28c0", "#2434c4", "#1660c0", "#0c86a8", "#0a866c", "#16803a", "#5c8a14", "#b8860e", "#bc5018", "#b01e38", "#b42278", "#8c24a8")


@rock("prismatistone")
def prismatistone():
    """Every block another colour, with a few large facets like a gem."""
    names, tops = numbered("prismatistone", 12), numbered("prismatistone_top", 12)
    for k, jewel in enumerate(map(rgb, JEWELS)):
        cuts = np.random.default_rng((81, k)).random((2, 3))

        def cut(x, y):
            """0 to 1 in steps: on which side of the two cuts it lies."""
            return sum(w * ((x - 0.25 - a / 2) * np.cos(c * 6.3) + (y - 0.25 - b / 2) * np.sin(c * 6.3) > 0) for w, (a, b, c) in zip((0.6, 0.4), cuts))
        pastel = mix(jewel * 0.45 + 0.52, "#a8e4f0", np.array(0.25))
        paint([names[k]], lambda _, x, y: mix(jewel * 0.88, jewel * 0.95 + 0.06, cut(x, y)), 4, 0)
        paint([tops[k]], lambda _, x, y: mix(pastel, pastel * 0.8 + 0.2, cut(y, x)), 4, 0)
    return [cube(s, t, s) for s, t in zip(names, tops)]


@rock("voidstone")
def voidstone():
    """Rough and nearly black, in frames that glow in the dark."""
    def look(k, x, y):
        n = blobs(4, k, 61, x + 0.5 * y, y) * 0.4 + blobs(8, k, 62, x + 0.5 * y, y) * 0.6
        return ramp(n, (0.2, "#0f1119"), (0.5, "#1b1f2c"), (0.7, "#272d3e"), (0.85, "#3a4358"))
    glow, = paint(["voidstone_edge"], outline("#421ed6"), None, size=32)
    return [cube(s, glow=glow) for s in paint(numbered("voidstone", 4), look, 7, 0.6)]


@rock("goldstone")
def goldstone():
    """Smooth metal with a soft shine."""
    def look(*stops):
        def metal(k, x, y):
            return ramp(blobs(4, k, 71, x, y) * 0.85 + blobs(8, k, 72, x, y) * 0.15, *zip((0.1, 0.5, 0.75, 0.95), stops))
        return metal
    sides = paint(numbered("goldstone", 4), look("#ce9a18", "#d8a41f", "#e0ae29", "#ebbd3e"), 6, 0)
    tops = paint(numbered("goldstone_top", 4), look("#a49a42", "#aca24a", "#b5ac55", "#c2ba66"), 6, 0)
    return [cube(s, t, s) for s, t in zip(sides, tops)]


TURNS = {"prismatistone": (0, 180), "etherstone": (0, 90, 180, 270), "voidstone": (0, 90, 180, 270)}


def main():
    TEXTURES.mkdir(parents=True, exist_ok=True)
    rocks = {cave["rock"]: cave["rock_name"] for cave in json.loads(CAVES.read_text())}
    for name in sys.argv[1:] or rocks:
        for old in [*TEXTURES.glob(f"{name}*.png"), *(ASSETS / "models/block/cave").glob(f"{name}*.json")]:
            old.unlink()
        write_rock(name, ROCKS[name](), TURNS.get(name, (0,)))
    lang, layer = ASSETS / "lang/en_us.json", DATA / "tags/item/tier/layer.json"
    write(lang, json.loads(lang.read_text()) | {f"block.rex.{name}": title for name, title in rocks.items()})
    values = json.loads(layer.read_text())["values"]
    write(layer, {"values": values + [f"rex:{name}" for name in rocks if f"rex:{name}" not in values]})


if __name__ == "__main__":
    main()
