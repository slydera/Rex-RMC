"""Renders the whole island in Blender for the world selector: python3 art/natura/island_picture.py

Run it after changing the island. Needs what build.py needs, and Blender as a module (pip install bpy). It takes about
two minutes.
"""
import math
import os
import sys
import tempfile

import bpy
import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import build  # noqa: E402
import preview  # noqa: E402
from voxels import MIN_X, MIN_Y, MIN_Z  # noqa: E402

OUTPUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/client/resources/assets/rex/textures/gui/worlds/natura.png")

# The island is far deeper than wide. So that the picture shows it large and down to the glowing tip, what is below y = 0
# is this much flatter there
FLATTER = 0.6

# For each side of a block: where its neighbour is, and its four corners
SIDES = [
    ((1, 0, 0), ((1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1))),
    ((-1, 0, 0), ((0, 0, 1), (0, 1, 1), (0, 1, 0), (0, 0, 0))),
    ((0, 1, 0), ((0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0))),
    ((0, -1, 0), ((0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1))),
    ((0, 0, 1), ((0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1))),
    ((0, 0, -1), ((0, 0, 0), (0, 1, 0), (1, 1, 0), (1, 0, 0))),
]


def linear(color):
    return np.where(color <= 0.04045, color / 12.92, ((color + 0.055) / 1.055) ** 2.4)


def island(world):
    """One mesh of all sides that can be seen, coloured by block. Blender's z is up, so z and y swap places."""
    preview._load()
    table = preview._table(world)
    top = linear(np.array([row.top[:] for row in table]))
    side = linear(np.array([row.side[:] for row in table]))
    glow = np.array([row.glow for row in table])
    clear = np.array([row.alpha < 1 for row in table])
    drawn = np.array([row.shape != 0 and row.shape != 257 for row in table])
    blocks = np.pad(world.a, 1)
    corners, colors, strengths = [], [], []

    for offset, square in SIDES:
        neighbour = np.roll(blocks, [-d for d in offset], (0, 1, 2))
        seen = drawn[blocks] & (~drawn[neighbour] | clear[neighbour] & (neighbour != blocks))
        where = np.argwhere(seen)
        ids = blocks[seen]
        shade = 0.93 + 0.14 * np.random.default_rng(1).random(len(ids))
        corners.append((where[:, None, :] - 1 + np.array(square)[None]).reshape(-1, 3))
        colors.append((top if offset[1] == 1 else side)[ids] * shade[:, None])
        strengths.append(glow[ids])

    points = np.concatenate(corners) + (MIN_X, MIN_Y, MIN_Z)
    points = points * np.where((points < 0) & (np.arange(3) == 1), FLATTER, 1)
    points = np.stack((points[:, 0], -points[:, 2], points[:, 1]), 1).astype(np.float32)
    faces = len(points) // 4
    mesh = bpy.data.meshes.new("island")
    mesh.vertices.add(len(points))
    mesh.vertices.foreach_set("co", points.ravel())
    mesh.loops.add(len(points))
    mesh.loops.foreach_set("vertex_index", np.arange(len(points), dtype=np.int32))
    mesh.polygons.add(faces)
    mesh.polygons.foreach_set("loop_start", np.arange(0, len(points), 4, dtype=np.int32))
    color = mesh.attributes.new("block", "FLOAT_COLOR", "FACE")
    color.data.foreach_set("color", np.concatenate((np.concatenate(colors), np.concatenate(strengths)[:, None]), 1).astype(np.float32).ravel())
    mesh.update(calc_edges=True)
    print(f"{faces} sides")

    material = bpy.data.materials.new("blocks")
    material.use_nodes = True
    nodes, links = material.node_tree.nodes, material.node_tree.links
    shader = nodes["Principled BSDF"]
    attribute = nodes.new("ShaderNodeAttribute")
    attribute.attribute_name = "block"
    strength = nodes.new("ShaderNodeMath")
    strength.operation = "MULTIPLY"
    strength.inputs[1].default_value = 3.0
    links.new(attribute.outputs["Alpha"], strength.inputs[0])
    links.new(attribute.outputs["Color"], shader.inputs["Base Color"])
    links.new(attribute.outputs["Color"], shader.inputs["Emission Color"])
    links.new(strength.outputs[0], shader.inputs["Emission Strength"])
    shader.inputs["Roughness"].default_value = 0.85
    mesh.materials.append(material)
    item = bpy.data.objects.new("island", mesh)
    bpy.context.scene.collection.objects.link(item)


def light(kind, energy, color, rotation, angle):
    data = bpy.data.lights.new(kind, "SUN")
    data.energy, data.color, data.angle = energy, color, angle
    item = bpy.data.objects.new(kind, data)
    item.rotation_euler = rotation
    bpy.context.scene.collection.objects.link(item)


def render(path, size):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    island(build.build())
    # The afternoon sun from the front left, and violet light of the selector's sky from behind and below
    light("sun", 3.3, (1.0, 0.9, 0.74), (math.radians(48), 0, math.radians(-38)), 0.03)
    light("rim", 1.6, (0.62, 0.45, 1.0), (math.radians(105), 0, math.radians(150)), 0.3)
    world = bpy.data.worlds.new("sky")
    scene.world = world
    world.use_nodes = True
    world.node_tree.nodes["Background"].inputs[0].default_value = (0.42, 0.5, 0.85, 1)
    world.node_tree.nodes["Background"].inputs[1].default_value = 0.75
    camera = bpy.data.objects.new("camera", bpy.data.cameras.new("camera"))
    scene.collection.objects.link(camera)
    scene.camera = camera
    camera.data.type = "ORTHO"
    camera.data.ortho_scale = 990
    camera.data.clip_end = 5000
    turn, tilt = math.radians(28), math.radians(36)
    middle = np.array((0, 0, -165.0))
    camera.location = middle + 1500 * np.array((math.sin(turn) * math.cos(tilt), -math.cos(turn) * math.cos(tilt), math.sin(tilt)))
    camera.rotation_euler = (math.pi / 2 - tilt, 0, turn)
    scene.render.engine = "CYCLES"
    scene.cycles.samples = 48
    scene.cycles.use_denoising = True
    scene.cycles.max_bounces = 4
    scene.render.film_transparent = True
    scene.view_settings.view_transform = "Standard"
    scene.render.resolution_x = scene.render.resolution_y = size
    scene.render.filepath = os.path.abspath(path)
    bpy.ops.render.render(write_still=True)


def crop(image):
    """A square around the island. The waterfall fades out below it."""
    pixels = np.asarray(image.convert("RGBA")).copy()
    height = len(pixels)
    fade = np.clip((0.9 - np.arange(height) / height) / 0.22, 0, 1)
    blue = pixels[..., 2].astype(int) > pixels[..., 0].astype(int) + 60
    pixels[..., 3] = np.where(blue, pixels[..., 3] * fade[:, None], pixels[..., 3])
    pixels[int(height * 0.92):, :, 3] = 0  # where the waterfall ends
    image = Image.fromarray(pixels)
    left, top, right, bottom = image.getbbox()
    side = max(right - left, bottom - top) + 8
    x, y = (left + right - side) // 2, (top + bottom - side) // 2
    return image.crop((x, y, x + side, y + side)).resize((512, 512), Image.LANCZOS)


if __name__ == "__main__":
    picture = os.path.join(tempfile.mkdtemp(), "island.png")
    render(picture, 1024)
    crop(Image.open(picture)).save(OUTPUT, optimize=True)
