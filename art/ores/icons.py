"""Draws the pictures of the ores with effects for the inventory, where only still ones fit: python3 art/ores/icons.py [id ...]"""
import json
import math
import sys

import moderngl
import numpy as np
from PIL import Image

import fx
from orekit import MODELS, TEXTURES
from preview import Studio, look_at

OUT = TEXTURES.parents[1] / "item/ore"
SIZE = 64
# From where Minecraft shows blocks in the inventory. Far away, as it has no perspective there
AWAY = np.array((math.cos(math.radians(30)) * math.sqrt(0.5), math.sin(math.radians(30)), math.cos(math.radians(30)) * math.sqrt(0.5))) * 40
MOMENT = 3.3


def icon(studio, name):
    layers = json.loads((MODELS / f"{name}.json").read_text())["rex"].get("fx", [])
    # Rings and flames need more room than the block itself
    reach = max([np.max(layer.get("size", 0)) for layer in layers if layer["kind"] in ("flare", "disc")] + [0])
    height = 1.62 if reach < 0.9 else 1.95
    view, proj, right, up = look_at(AWAY, (0, 0, 0), 2 * math.degrees(math.atan(height / 2 / 40)), studio.size)
    studio.target.use()
    studio.gl.clear(0, 0, 0, 0)
    studio.gl.enable(moderngl.DEPTH_TEST | moderngl.CULL_FACE | moderngl.BLEND)
    studio.gl.blend_func = (moderngl.ONE, moderngl.ONE_MINUS_SRC_ALPHA)
    studio.model(name, -0.5 - AWAY, view, proj, MOMENT, 1.0)
    studio.effects(fx.quads(layers, (0, 0, 0), AWAY, right, up, MOMENT), view, proj, MOMENT)
    pixels = np.frombuffer(studio.target.read(components=4), np.uint8).reshape(studio.size, studio.size, 4)[::-1] / 255
    step = studio.size // SIZE
    pixels = pixels.reshape(SIZE, step, SIZE, step, 4).mean((1, 3))
    # Light has no opacity of its own, but needs some to be seen
    opacity = np.maximum(pixels[..., 3], pixels[..., :3].max(-1))
    color = pixels[..., :3] / np.maximum(opacity, 1e-3)[..., None]
    opacity[opacity < 0.04] = 0
    # Glow must not end in a straight line at the border
    border = np.minimum(np.arange(SIZE), np.arange(SIZE)[::-1]) / 5
    opacity *= np.minimum(border[:, None], border[None]).clip(0, 1)
    return Image.fromarray((np.dstack([color, opacity]).clip(0, 1) * 255).round().astype(np.uint8), "RGBA")


def main():
    studio = Studio(SIZE * 4)
    OUT.mkdir(parents=True, exist_ok=True)
    names = sys.argv[1:] or sorted(path.stem for path in MODELS.glob("*.json") if json.loads(path.read_text())["rex"].get("fx"))
    if not sys.argv[1:]:
        for old in OUT.glob("*.png"):
            old.unlink()
    for name in names:
        icon(studio, name).save(OUT / f"{name}.png")
    print(f"{len(names)} icons. Run finish.py next.")


if __name__ == "__main__":
    main()
