"""Pictures of the grid without starting the game.

shot(world, "out.png", eye=(x, y, z), look=(x, y, z)) takes about a second. Colours are the averages of the game's
textures, read from the Minecraft client jar that Loom has downloaded.
"""
import ctypes
import glob
import json
import os
import re
import subprocess
import tempfile
import zipfile

import numpy as np
from PIL import Image

from voxels import MIN_X, MIN_Y, MIN_Z, parse

HERE = os.path.dirname(os.path.abspath(__file__))
GRASS, FOLIAGE, WATER = (0x5F, 0x8F, 0x45), (0x3F, 0x6E, 0x38), (0x3A, 0x9F, 0xC4)  # as in the biome
GLOWING = re.compile("lantern|shroomlight|froglight|glowstone|torch|campfire|sea_lantern|magma|lava|end_rod|candle|lamp|cave_vines|beacon|crying_obsidian|amethyst_cluster")
THIN = re.compile("fence(?!_gate)|_wall$|chain|(?<!sea_)lantern$|iron_bars|pane|end_rod|pointed_dripstone|lightning_rod|candle|bamboo|scaffolding|_bars|flower_pot|potted")
PLANT = re.compile("^(short_|tall_)?(grass|fern|dry_grass)$|^large_fern|flower|tulip|poppy|dandelion|allium|bluet|daisy|cornflower|lily|orchid|sapling|torch|roots$|mushroom$|bush$|wheat|carrots|potatoes|beetroots|petals|vines?|_plant|sunflower|lilac|peony|leaf_litter|dripleaf|blossom|propagule|azure|cluster|bud$|button|lever|sugar_cane|eyeblossom|moss_carpet|_carpet|rail|ladder|sign|banner|glow_lichen|pressure_plate|wildflowers|fungus|sprouts|seagrass|kelp")


class _Block(ctypes.Structure):
    _fields_ = [("top", ctypes.c_float * 3), ("side", ctypes.c_float * 3), ("alpha", ctypes.c_float), ("glow", ctypes.c_float), ("shape", ctypes.c_int32)]


_library = None
_jar = None
_looks = {}


def _load():
    global _library, _jar
    if _library is None:
        source = os.path.join(HERE, "render.cpp")
        target = os.path.join(tempfile.gettempdir(), f"rex-render-{int(os.path.getmtime(source))}.so")
        if not os.path.exists(target):
            subprocess.run(["g++", "-O3", "-march=native", "-ffast-math", "-shared", "-fPIC", "-fopenmp", source, "-o", target + str(os.getpid())], check=True)
            os.replace(target + str(os.getpid()), target)
        _library = ctypes.CDLL(target)
        jars = [j for j in glob.glob(os.path.expanduser("~/.gradle/caches/fabric-loom/**/minecraft-client*.jar"), recursive=True) + glob.glob(os.path.join(HERE, "../../.gradle/**/minecraft-client*.jar"), recursive=True) if "sources" not in j]
        _jar = next(z for z in map(zipfile.ZipFile, jars) if "assets/minecraft/textures/block/stone.png" in z.namelist())
    return _library


def _json(path):
    try:
        return json.loads(_jar.read(path))
    except KeyError:
        return None


def exists(name):
    _load()
    if name.startswith("rex:"):
        return os.path.exists(os.path.join(HERE, "../../src/client/resources/assets/rex/blockstates", name[4:] + ".json"))
    return name == "air" or _json(f"assets/minecraft/blockstates/{name}.json") is not None


def _texture(name):
    name = name if isinstance(name, str) else name.get("sprite", "")
    try:
        with _jar.open(f"assets/minecraft/textures/{name.split(':')[-1]}.png") as file:
            pixels = np.asarray(Image.open(file).convert("RGBA"), float).reshape(-1, 4) / 255
    except KeyError:
        return None
    weight = pixels[:, 3].sum()
    return (pixels[:, :3] * pixels[:, 3:]).sum(0) / weight if weight else None


def _look(name):
    """The colours of the top and the sides."""
    if name in _looks:
        return _looks[name]
    if name.startswith("rex:"):  # meshes, which only the game draws
        _looks[name] = (np.array((0.3, 0.19, 0.11)),) * 2
        return _looks[name]
    states = _json(f"assets/minecraft/blockstates/{name}.json")
    if states is None:
        raise ValueError(f"There is no block called {name}")
    first = next(iter(states["variants"].values())) if "variants" in states else states["multipart"][0]["apply"]
    model = (first[0] if isinstance(first, list) else first)["model"]
    textures = {}
    while model:
        data = _json(f"assets/minecraft/models/{model.split(':')[-1]}.json") or {}
        textures = {**data.get("textures", {}), **textures}
        model = data.get("parent")

    def find(*keys):
        for key in keys:
            value = textures.get(key)
            while isinstance(value, str) and value.startswith("#"):
                value = textures.get(value[1:])
            if value and (color := _texture(value)) is not None:
                return color
        return None

    fallback = find("particle", "all", *textures)
    if fallback is None:
        fallback = np.array(WATER) / 255 if name == "water" else np.array((0.9, 0.35, 0.05)) if name == "lava" else np.array((0.5, 0.5, 0.5))
    top = find("top", "end", "all", "up")
    side = find("side", "all", "wall", "texture", "cross", "north")
    top, side = (fallback if top is None else top), (fallback if side is None else side)
    if name == "grass_block":
        top = top * np.array(GRASS) / 255 * 1.0
    elif name in ("short_grass", "tall_grass", "fern", "large_fern", "bush", "sugar_cane"):
        top = side = side * np.array(GRASS) / 255
    elif name.endswith("_leaves") and name.split("_")[0] in ("oak", "dark", "jungle", "acacia", "mangrove") or name == "vine":
        top = side = side * np.array(FOLIAGE) / 255
    elif name == "spruce_leaves":
        top = side = side * np.array((0x61, 0x99, 0x61)) / 255
    elif name == "birch_leaves":
        top = side = side * np.array((0x80, 0xA7, 0x55)) / 255
    elif name == "water":
        top = side = np.array(WATER) / 255
    _looks[name] = top, side
    return _looks[name]


_LEFT = {"north": "west", "west": "south", "south": "east", "east": "north"}


def _octants(name, p):
    def bits(test):
        return sum(1 << k for k in range(8) if test(k & 1, k >> 1 & 1, k >> 2 & 1))

    if name.endswith("_slab"):
        kind = p.get("type", "bottom")
        return 255 if kind == "double" else bits(lambda x, y, z: y == (kind == "top"))
    if name.endswith("_stairs"):
        top = p.get("half", "bottom") == "top"
        back = {"east": lambda x, z: x == 1, "west": lambda x, z: x == 0, "south": lambda x, z: z == 1, "north": lambda x, z: z == 0}[p.get("facing", "north")]
        return bits(lambda x, y, z: y == top or back(x, z))
    if name.endswith("_trapdoor"):
        if p.get("open") == "true":
            front = p.get("facing", "north")
            return bits({"north": lambda x, y, z: z == 1, "south": lambda x, y, z: z == 0, "east": lambda x, y, z: x == 0, "west": lambda x, y, z: x == 1}[front])
        return bits(lambda x, y, z: y == (p.get("half") == "top"))
    return 255


def _table(world):
    table = (_Block * len(world.palette))()
    for i, state in enumerate(world.palette):
        name, properties = parse(state)
        if i == 0 or name in ("air", "light", "barrier"):
            continue
        top, side = _look(name)
        row = table[i]
        row.top[:], row.side[:] = top, side
        row.alpha = 0.55 if name == "water" else 0.45 if "glass" in name and name != "tinted_glass" else 1.0
        row.glow = 1.0 if GLOWING.search(name) and properties.get("lit") != "false" else 0.0
        row.shape = 256 if name.startswith("rex:") else 257 if PLANT.search(name) and not name.endswith("_block") else 256 if THIN.search(name) else _octants(name, properties)
    return table


def shot(world, path, eye, look, fov=70, size=(1200, 720), sun=(-0.55, 0.75, 0.45), sky=(0.45, 0.66, 0.95), fog=0.0011, ortho=0, transparent=False, smooth=2):
    """ortho: the width of the view in blocks for a picture without perspective, or 0."""
    width, height = size[0] * smooth, size[1] * smooth
    out = np.zeros((height, width, 4), np.uint8)
    offset = np.array((MIN_X, MIN_Y, MIN_Z), float)
    vector = lambda v: (ctypes.c_float * 3)(*v)
    a = world.a
    _load().render(a.ctypes.data_as(ctypes.c_void_p), *a.shape, _table(world), vector(np.array(eye) + 0.001 - offset), vector(np.array(look) - offset),
                   ctypes.c_float(ortho or fov), 1 if ortho else 0, vector(sun), vector(sky), ctypes.c_float(-1.0 if transparent else 0.0 if ortho else fog), width, height, out.ctypes.data_as(ctypes.c_void_p))
    image = Image.fromarray(out)
    if smooth > 1:
        image = image.resize(size, Image.BOX)
    if path:
        (image if transparent else image.convert("RGB")).save(path)
    return image
