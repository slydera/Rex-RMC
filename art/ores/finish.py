"""Makes everything around the models that the game needs, and ores.blend: python3 art/ores/finish.py [--no-blend]

Reads the list of ores in src/main/resources/ores.json and the models that build.py wrote. Ores without a model are left
out and named at the end. build.py runs this after it has made all ores. The rocks of the caves come from cave_rocks.py.
"""
import json
import math
import sys
import tempfile
from pathlib import Path

import bpy  # before everything that needs a part of it
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/client/resources/assets/rex"
DATA = ROOT / "src/main/resources/data"
SHEET = ROOT / "src/main/resources/ores.json"
CAVES = ROOT / "src/main/resources/caves.json"
MODELS = ASSETS / "models/block/ore"
TEXTURES = ASSETS / "textures/block/ore"
ICONS = ASSETS / "textures/item/ore"  # from icons.py
LANG = ASSETS / "lang/en_us.json"
BLEND = Path(__file__).resolve().parent / "ores.blend"

LAYERS = ("Stone", "Basalt", "Granite", "Diorite", "Obsidian", "Marble", "Mantle", "Outer Core", "Inner Core")
TIERS = ("common", "uncommon", "rare", "master", "surreal", "mythic")
COLORS = {"common": "c1c1c1", "uncommon": "ff2626", "rare": "ff8001", "master": "9a00e6", "surreal": "1dd7a9", "mythic": "ff00eb"}
SOUNDS = ("stone", "metal", "glass", "amethyst", "wood", "deepslate", "froglight", "netherite")


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent="\t", ensure_ascii=False) + "\n")


def clear(folder, ids):
    """Removes what this script made for ores that are gone. Only files that name a model of an ore are its own."""
    for file in folder.glob("*.json"):
        if file.stem not in ids and "rex:block/ore/" in file.read_text():
            file.unlink()


def read_model(name):
    """The model, or None if it or one of its textures is missing."""
    file = MODELS / f"{name}.json"
    model = json.loads(file.read_text()) if file.exists() else None
    return model if model and all((TEXTURES / f"{texture.rsplit('/', 1)[1]}.png").exists() for texture in model["textures"].values() if texture[0] != "#") else None


def main():
    ores = json.loads(SHEET.read_text())
    own = [ore for ore in ores if "block" not in ore]
    made = {ore["id"]: model for ore in own if (model := read_model(ore["id"]))}
    missing = [ore["id"] for ore in own if ore["id"] not in made]

    for ore in own:
        if ore["id"] in made:
            rex = made[ore["id"]]["rex"]
            assert rex["sound"] in SOUNDS and 0 <= rex["light"] <= 15, (ore["id"], rex["sound"], rex["light"])
            ore.update(opaque=rex["opaque"], light=rex["light"], sound=rex["sound"])
    SHEET.write_text("[\n" + ",\n".join("\t" + json.dumps(ore, ensure_ascii=False) for ore in ores) + "\n]\n")

    clear(ASSETS / "blockstates", made)
    clear(ASSETS / "items", made)
    for old in (ASSETS / "models/item/ore").glob("*.json"):
        old.unlink()
    for name in made:
        model = f"rex:block/ore/{name}"
        write(ASSETS / f"blockstates/{name}.json", {"variants": {"": {"model": model}}})
        item = {"type": "minecraft:model", "model": model}
        if (ICONS / f"{name}.png").exists():
            # Blocks in the inventory have no effects, but a picture can show them
            write(ASSETS / f"models/item/ore/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"rex:item/ore/{name}"}})
            item = {"type": "minecraft:select", "property": "minecraft:display_context",
                    "cases": [{"when": "gui", "model": {"type": "minecraft:model", "model": f"rex:item/ore/{name}"}}], "fallback": item}
        write(ASSETS / f"items/{name}.json", {"model": item})
    for ore in own:
        write(DATA / f"rex/loot_table/blocks/{ore['id']}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "entries": [{"type": "minecraft:item", "name": f"rex:{ore['id']}"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    for tier in TIERS:
        write(DATA / f"rex/tags/item/ores/{tier}.json", {"values": [f"rex:{ore['id']}" for ore in own if ore["tier"] == tier]})
    write(DATA / "minecraft/tags/block/mineable/pickaxe.json", {"values": [f"rex:{name}" for name in [ore["id"] for ore in own] + [cave["rock"] for cave in json.loads(CAVES.read_text())]
                                                                                            + [f"cave_{ore['id']}" for ore in ores if "block" in ore]]})

    names = {f"block.rex.{ore['id']}": ore["name"] for ore in own}
    texts = {key: text for key, text in json.loads(LANG.read_text()).items() if key not in names}
    write(LANG, {**texts, **names})
    effects = {name: model["rex"]["fx"] for name, model in made.items() if model["rex"].get("fx")}
    (ASSETS / "ore_effects.json").write_text("{\n" + ",\n".join(f"\t{json.dumps(name)}: {json.dumps(list_)}" for name, list_ in effects.items()) + "\n}\n")

    if "--no-blend" not in sys.argv:
        blend([ore for ore in own if ore["id"] in made], made)
    print(f"{len(made)} of {len(own)} ores are finished." + (f" Without a model: {', '.join(missing)}" if missing else ""))


# --- ores.blend --------------------------------------------------------------------------------------------------------


def linear(color):
    channels = [int(color[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    return [c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4 for c in channels] + [1.0]


def picture(name, folder):
    """The texture, packed into the file. Of moving ones the first frame."""
    path = TEXTURES / f"{name}.png"
    image = Image.open(path)
    if image.height > image.width:
        path = Path(folder) / f"{name}.png"
        image.crop((0, 0, image.width, image.width)).save(path)
    loaded = bpy.data.images.load(str(path))
    loaded.name = name
    loaded.pack()
    loaded.filepath = f"//{name}.png"
    return loaded


def material(name, glows, folder):
    key = name + (" glow" if glows else "")
    if key in bpy.data.materials:
        return bpy.data.materials[key]
    result = bpy.data.materials.new(key)
    result.use_nodes = True
    result.use_backface_culling = True
    nodes, links = result.node_tree.nodes, result.node_tree.links
    shader = nodes["Principled BSDF"]
    texture = nodes.new("ShaderNodeTexImage")
    texture.image = bpy.data.images.get(name) or picture(name, folder)
    texture.interpolation = "Closest"
    texture.location = (-400, 200)
    shader.inputs["Roughness"].default_value = 0.6
    links.new(texture.outputs["Alpha"], shader.inputs["Alpha"])
    if glows:
        shader.inputs["Base Color"].default_value = (0, 0, 0, 1)
        shader.inputs["Emission Strength"].default_value = 1.0
        links.new(texture.outputs["Color"], shader.inputs["Emission Color"])
    else:
        links.new(texture.outputs["Color"], shader.inputs["Base Color"])
    return result


def model_object(name, model, folder):
    corners, faces, uvs, slots, materials = {}, [], [], [], []
    for part in model["parts"]:
        texture = model["textures"][part["texture"][1:]].rsplit("/", 1)[1]
        materials.append(material(texture, part["glow"], folder))
        for quad in part["quads"]:
            face, uv = [], []
            for i in range(0, 20, 5):
                x, y, z, u, v = quad[i:i + 5]
                # Minecraft has y up and z south
                index = corners.setdefault((x - 0.5, 0.5 - z, y), len(corners))
                if index not in face:
                    face.append(index)
                    uv.append((u, 1 - v))
            if len(face) > 2:
                faces.append(face)
                uvs += uv
                slots.append(len(materials) - 1)
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata(list(corners), [], faces)
    for one in materials:
        mesh.materials.append(one)
    mesh.polygons.foreach_set("material_index", slots)
    layer = mesh.uv_layers.new(name="UVMap")
    layer.data.foreach_set("uv", [n for uv in uvs for n in uv])
    mesh.update()
    return bpy.data.objects.new(name, mesh)


def label(text, size, color, location):
    key = f"label {color}"
    if key in bpy.data.materials:
        paint = bpy.data.materials[key]
    else:
        paint = bpy.data.materials.new(key)
        paint.use_nodes = True
        shader = paint.node_tree.nodes["Principled BSDF"]
        shader.inputs["Base Color"].default_value = (0, 0, 0, 1)
        shader.inputs["Emission Color"].default_value = linear(color)
        shader.inputs["Emission Strength"].default_value = 1.0
    curve = bpy.data.curves.new(text, "FONT")
    curve.body, curve.size, curve.align_x = text, size, "CENTER"
    curve.materials.append(paint)
    result = bpy.data.objects.new(text, curve)
    result.location = location
    return result


def blend(ores, models):
    """Every ore in rows, one or more for each layer in which they first appear, from common to rare. Those of the caves come last."""
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.name = "Ores"
    columns, step = 10, 2.0
    y = 0.0
    with tempfile.TemporaryDirectory() as folder:
        for number, title in enumerate((*LAYERS, "Caves")):
            here = sorted((ore for ore in ores if (ore["layers"] or [len(LAYERS)])[0] == number), key=lambda ore: ore["rarity"])
            if not here:
                continue
            collection = bpy.data.collections.new(f"{number + 1} {title}")
            scene.collection.children.link(collection)
            collection.objects.link(label(title, 0.7, "ffffff", ((columns - 1) * step / 2, y + 0.9, 0)))
            for i, ore in enumerate(here):
                x, row = i % columns * step, y - i // columns * (step + 0.4)
                block = model_object(ore["id"], models[ore["id"]], folder)
                block.location = (x, row - 0.4, 0)
                block["tier"], block["rarity"] = ore["tier"], ore["rarity"]
                collection.objects.link(block)
                collection.objects.link(label(ore["name"], 0.24, COLORS[ore["tier"]], (x, row - 1.3, 0)))
                collection.objects.link(label(f"1 in {ore['rarity']:,}", 0.17, "a0a0a0", (x, row - 1.52, 0)))
            y -= math.ceil(len(here) / columns) * (step + 0.4) + 1.8
    height = -y
    world = bpy.data.worlds.new("World")
    world.use_nodes = True
    world.node_tree.nodes["Background"].inputs[0].default_value = (0.05, 0.05, 0.07, 1)
    scene.world = world
    sun = bpy.data.objects.new("Sun", bpy.data.lights.new("Sun", "SUN"))
    sun.data.energy = 3.5
    sun.rotation_euler = (math.radians(35), math.radians(20), math.radians(15))
    camera = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
    camera.data.type, camera.data.ortho_scale = "ORTHO", height * 0.85 + 1
    camera.data.clip_end = 500
    tilt = math.radians(35)
    middle = ((columns - 1) * step / 2, -height / 2 + 1)
    camera.location = (middle[0], middle[1] - 100 * math.sin(tilt), 100 * math.cos(tilt))
    camera.rotation_euler = (tilt, 0, 0)
    for extra in (sun, camera):
        scene.collection.objects.link(extra)
    scene.camera = camera
    scene.view_settings.view_transform = "Standard"
    scene.render.engine = "BLENDER_EEVEE"
    scene.render.resolution_x, scene.render.resolution_y = 1080, 1920
    bpy.context.preferences.filepaths.save_version = 0
    bpy.ops.wm.save_as_mainfile(filepath=str(BLEND), compress=True)


if __name__ == "__main__":
    main()
