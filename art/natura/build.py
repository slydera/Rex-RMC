"""Builds World 1, Natura, and writes it for the mod: python3 art/natura/build.py

Needs numpy, scipy and pillow, and the Minecraft jar that ./gradlew downloads. Pictures (preview.py) also need g++.
"""
import importlib
import os
import struct
import sys
import time
import zlib

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import terrain  # noqa: E402
from voxels import HEIGHT, MIN_X, MIN_Y, MIN_Z, SIZE, World, parse  # noqa: E402

OUTPUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/worlds/natura.bin")

# In this order; later ones build over earlier ones
LANDMARKS = ["world_tree", "town", "highlands", "lowlands"]
# Built after the scenery, on lots where no tree stands, so that all other trees and flowers stay where they always were
LATECOMERS = ["smithy", "teleport_board"]


def build(landmarks=LANDMARKS, scenery=True):
    world = World()
    terrain.build(world)
    for name in landmarks:
        if os.path.exists(os.path.join(os.path.dirname(os.path.abspath(__file__)), name + ".py")):
            importlib.import_module(name).build(world)
    if scenery:
        latecomers = [importlib.import_module(name) for name in LATECOMERS]
        terrain.scenery(world, [lot for latecomer in latecomers for lot in latecomer.LOTS])
        for latecomer in latecomers:
            latecomer.build(world)
    return world


def export(world, path):
    """Writes the world for WorldBlueprint.java, which describes the format."""
    from preview import exists

    for block in world.palette:
        if not exists(parse(block)[0]):
            raise ValueError(f"There is no block called {block}")
    out = [struct.pack(">4siiii", b"REXW", 2, MIN_Y // 16, HEIGHT // 16, len(world.palette))]
    for block in world.palette:
        text = (block if ":" in block else "minecraft:" + block).encode()
        out.append(struct.pack(">H", len(text)) + text)
    out.append(terrain.mine_radius(np.arange(MIN_Y, MIN_Y + HEIGHT)).astype(">f4").tobytes())
    out.append(struct.pack(">iiii", terrain.ENDLESS_TOP, terrain.LAYER_TOP, terrain.LAYER_HEIGHT, len(terrain.LAYERS)))
    out.append(struct.pack(f">{len(terrain.LAYERS)}i", *map(world.id, terrain.LAYERS)))
    chunks = SIZE // 16
    out.append(struct.pack(">iiii", MIN_X // 16, MIN_Z // 16, chunks, chunks))
    blobs = []
    for cx in range(chunks):
        for cz in range(chunks):
            chunk = world.a[cx * 16:cx * 16 + 16, :, cz * 16:cz * 16 + 16]
            data = b""
            if chunk.any():
                for section in range(HEIGHT // 16):
                    blocks = chunk[:, section * 16:section * 16 + 16, :]
                    data += b"\1" + blocks.transpose(1, 2, 0).astype(">u2").tobytes() if blocks.any() else b"\0"
                data = zlib.compress(data, 9)
            blobs.append(data)
    out.append(struct.pack(f">{len(blobs)}i", *map(len, blobs)))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as file:
        file.write(b"".join(out + blobs))


if __name__ == "__main__":
    start = time.time()
    world = build()
    export(world, OUTPUT)
    print(f"built in {time.time() - start:.0f} s, {len(world.palette)} blocks in the palette")
