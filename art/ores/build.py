"""Models ore blocks and writes them for the mod: python3 art/ores/build.py [id ...]

Without ids it makes all of them, one process for each layer, and then ores.blend and the shared lists. With ids, only
the models and textures of these. Needs bpy 5.3 (Blender as a Python package), numpy and pillow.
"""
import importlib
import subprocess
import sys
import time
from pathlib import Path

HERE = Path(__file__).resolve().parent
LAYERS = ("stone", "basalt", "granite", "diorite", "obsidian", "marble", "mantle", "core", "caves")


def main():
    ids = sys.argv[1:]
    if not ids:
        for i in range(0, len(LAYERS), 3):
            running = [subprocess.Popen([sys.executable, __file__, "--layer", layer]) for layer in LAYERS[i:i + 3]]
            if any([process.wait() for process in running]):
                raise SystemExit("Some ores failed")
        subprocess.run([sys.executable, HERE / "finish.py"], check=True)
        return
    import orekit
    layers = [ids[1]] if ids[0] == "--layer" else [layer for layer in LAYERS if (HERE / f"{layer}.py").exists()]
    for layer in layers:
        importlib.import_module(layer)
    for name in list(orekit.ORES) if ids[0] == "--layer" else ids:
        start = time.time()
        ore = orekit.build(name)
        ore.write()
        pixels = sum(len(images) * images[0].shape[0] ** 2 for images, _ in ore.textures.values())
        print(f"{name}: {ore.quads()} quads, {len(ore.textures)} textures, {pixels // 1024}k pixels, {'solid' if ore.solid() else 'see-through'}, {time.time() - start:.1f} s", flush=True)


if __name__ == "__main__":
    main()
