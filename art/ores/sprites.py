"""Draws the particles of the ores in white, to be coloured by the game: python3 art/ores/sprites.py"""
import json
import math
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "src/client/resources/assets/rex/textures/particle/ore"
SIZE = 64
OVER = 4


def grid():
    g = (np.arange(SIZE * OVER) + 0.5) / (SIZE * OVER) * 2 - 1
    x, y = np.meshgrid(g, g)
    return x, y, np.hypot(x, y), np.arctan2(y, x)


def smooth(v, low, high):
    x = np.clip((v - low) / (high - low), 0, 1)
    return x * x * (3 - 2 * x)


def soft_noise(x, y, seed, scale):
    rng = np.random.default_rng(seed)
    total = 0
    for i in range(5):
        a, b, c = rng.uniform(-1, 1, 3)
        total = total + np.sin((x * a + y * b) * scale * (1 + i * 0.6) + c * 9) / (1 + i * 0.5)
    return total / 3


def star(r, a, arms, sharp):
    reach = 0.12 + 0.86 * np.abs(np.cos(a * arms / 2)) ** sharp
    return np.maximum(np.clip(1 - r / reach, 0, 1) ** 0.8, np.clip(1 - r / 0.25, 0, 1))


def polygon(x, y, sides, turn=0.0):
    """The distance from the middle, measured so that a polygon with this many sides has 1 on its border."""
    a = np.arctan2(y, x) + turn
    step = math.tau / sides
    return np.hypot(x, y) * np.cos((a + step / 2) % step - step / 2)


def draw():
    x, y, r, a = grid()
    yield "glow", np.clip(1 - r, 0, 1) ** 1.7
    yield "star4", star(r, a, 4, 9)
    yield "star6", star(r, a, 6, 7)
    yield "spark", np.clip(1 - r / 0.55, 0, 1) ** 0.5
    yield "ring", smooth(np.abs(r - 0.72), 0.16, 0.05)
    yield "hexagon", smooth(np.abs(polygon(x, y, 6) - 0.7), 0.17, 0.1)
    yield "square", smooth(np.maximum(np.abs(x), np.abs(y)), 0.72, 0.68)
    yield "shard", smooth(polygon(x * 1.25, y + 0.12, 3, math.pi / 2), 0.5, 0.46)
    yield "smoke", np.clip(1 - r * (1.15 + 0.45 * soft_noise(x, y, 4, 6)), 0, 1) ** 1.2 * 0.8
    yield "streak", np.clip(1 - np.abs(x) / 0.09, 0, 1) * np.clip(1 - np.abs(y), 0, 1) ** 0.6
    lick = 0.55 * np.sqrt(np.clip((y + 1) / 1.6, 0, 1)) * smooth(y, 0.98, 0.5)
    yield "flame", np.clip(1 - np.abs(x + 0.12 * np.sin(y * 5)) / np.maximum(lick, 1e-3), 0, 1) ** 0.7
    glyph = np.zeros_like(x)
    for x0, y0, x1, y1 in ((-.5, -.7, -.5, .7), (-.5, -.7, .5, -.7), (.5, -.7, .5, 0), (.5, 0, -.5, 0), (0, 0, .5, .7)):
        t = np.clip(((x - x0) * (x1 - x0) + (y - y0) * (y1 - y0)) / ((x1 - x0) ** 2 + (y1 - y0) ** 2), 0, 1)
        glyph = np.maximum(glyph, smooth(np.hypot(x - x0 - t * (x1 - x0), y - y0 - t * (y1 - y0)), 0.17, 0.1))
    yield "glyph", glyph
    path = 0.45 * np.sin(y * 3.4)
    yield "wisp", np.clip(1 - np.abs(x - path) / 0.16, 0, 1) * np.clip(1 - np.abs(y), 0, 1) ** 0.5
    arm = np.abs((a % (math.tau / 6)) - math.pi / 6)
    across, along = r * np.sin(math.pi / 6 - arm), r * np.cos(math.pi / 6 - arm)
    flake = smooth(np.abs(across), 0.1, 0.05) * (along < 0.92)
    for at in (0.42, 0.68):
        flake = np.maximum(flake, smooth(np.abs(along - at - np.abs(across) * 0.8), 0.09, 0.04) * (np.abs(across) < 0.28))
    yield "snowflake", flake


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    names = []
    for name, opacity in draw():
        small = np.clip(opacity, 0, 1).reshape(SIZE, OVER, SIZE, OVER).mean((1, 3))
        image = np.full((SIZE, SIZE, 4), 255, np.uint8)
        image[..., 3] = small * 255 + 0.5
        Image.fromarray(image, "RGBA").save(OUT / f"{name}.png")
        names.append(name)
    particles = OUT.parents[2] / "particles/ore.json"
    particles.parent.mkdir(exist_ok=True)
    particles.write_text(json.dumps({"textures": [f"rex:ore/{name}" for name in names]}, indent="\t") + "\n")
