"""Draws the screen of the Worldloom, the view through the gate and the padlock of the world selector: python3 art/worldloom/gui.py

Needs Pillow and numpy. The positions are those of WorldloomMenu and WorldloomScreen.
"""

import json
import math
from pathlib import Path

import numpy as np
from PIL import Image

TEXTURES = Path(__file__).resolve().parent.parent.parent / "src/client/resources/assets/rex/textures/gui"
W, H = 176, 212
SLOTS = [(54, 22), (85, 40), (85, 76), (54, 94), (23, 76), (23, 40)]
HEART, RESULT = (54, 58), (134, 58)
FILL, LIGHT, SHADOW, SLOT, SLOT_DARK = "#C6C6C6", "#FFFFFF", "#555555", "#8B8B8B", "#373737"
GOLD, GOLD_LIGHT, GOLD_DARK = "#D9A03A", "#F7D774", "#8A5A1C"


def rgb(color, alpha=255):
    return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5)) + (alpha,)


def rect(image, x, y, w, h, color):
    image.paste(rgb(color), (x, y, x + w, y + h))


def inset(image, x, y, w, h, fill=SLOT):
    rect(image, x, y, w, h, fill)
    rect(image, x, y, w - 1, 1, SLOT_DARK)
    rect(image, x, y, 1, h - 1, SLOT_DARK)
    rect(image, x + 1, y + h - 1, w - 1, 1, LIGHT)
    rect(image, x + w - 1, y + 1, 1, h - 1, LIGHT)


def panel(image, W=W, H=H):
    """The frame that every container of the game has."""
    rect(image, 2, 0, W - 5, H, "#000000")
    rect(image, 0, 2, W, H - 5, "#000000")
    rect(image, 1, 1, W - 3, H - 3, "#000000")
    rect(image, 3, 2, W - 4, H - 4, "#000000")
    rect(image, 3, 3, W - 4, H - 4, SHADOW)
    rect(image, 1, 1, W - 4, H - 4, LIGHT)
    rect(image, 3, 3, W - 6, H - 6, FILL)
    for x, y in ((0, 0), (1, 0), (0, 1), (W - 1, 0), (W - 2, 0), (W - 3, 0), (W - 1, 1), (W - 1, 2), (W - 2, 1), (0, H - 1), (0, H - 2), (0, H - 3), (1, H - 1), (2, H - 1), (1, H - 2),
                 (W - 1, H - 1), (W - 2, H - 1), (W - 1, H - 2)):
        image.putpixel((x, y), (0, 0, 0, 0))
    for x, y in ((1, 1), (W - 3, 1), (W - 2, 2), (1, H - 3), (2, H - 2), (W - 2, H - 2)):
        image.putpixel((x, y), rgb("#000000"))
    for x, y in ((W - 3, 2), (2, H - 3)):
        image.putpixel((x, y), rgb(FILL))
    rect(image, 3, 3, 1, 1, LIGHT)
    rect(image, W - 4, H - 4, 1, 1, SHADOW)


def groove(slot):
    """The pixels between a slot and the heart. WorldloomScreen walks the same way to fill them with light."""
    x, y = slot[0] + 8, slot[1] + 8
    dx, dy = HEART[0] + 8 - x, HEART[1] + 8 - y
    steps = max(abs(dx), abs(dy))
    return [(math.floor(x + dx * i / steps + .5) - 1, math.floor(y + dy * i / steps + .5) - 1) for i in range(steps + 1)]


def screen():
    image = Image.new("RGBA", (256, 256))
    panel(image)
    # A ring that joins the six threads, engraved in the panel
    for y in range(H):
        for x in range(W):
            d = math.hypot(x + .5 - 62, y + .5 - 66)
            if 35 <= d < 37:
                image.putpixel((x, y), rgb(SLOT))
            elif 37 <= d < 38 and x + y > 128 or 34 <= d < 35 and x + y < 128:
                image.putpixel((x, y), rgb(LIGHT if 37 <= d else SHADOW))
            elif d < 34:
                image.putpixel((x, y), rgb("#BDBDBD"))
    for slot in SLOTS:
        for x, y in groove(slot):
            rect(image, x, y + 2, 2, 1, LIGHT)
        for x, y in groove(slot):
            rect(image, x, y, 2, 2, SLOT)
    for x, y in SLOTS:
        inset(image, x - 1, y - 1, 18, 18)
    for (x, y) in (HEART, RESULT):
        inset(image, x - 5, y - 5, 26, 26)
    x, y = HEART[0] - 4, HEART[1] - 4
    rect(image, x, y, 24, 24, GOLD)
    rect(image, x, y + 23, 24, 1, GOLD_DARK)
    rect(image, x + 1, y + 1, 22, 22, SLOT)
    for cx in (0, 23):
        for cy in (0, 23):
            image.putpixel((x + cx, y + cy), rgb(GOLD_LIGHT))
    for row in range(3):
        for column in range(9):
            inset(image, 7 + column * 18, 129 + row * 18, 18, 18)
    for column in range(9):
        inset(image, 7 + column * 18, 187, 18, 18)
    # The arrow, once in grey where it belongs and once in white to be tinted
    for i in range(22):
        half = 2 if i < 13 else 8 - (i - 13)
        for y in range(8 - half, 8 + half):
            image.putpixel((104 + i, 58 + y), rgb(SLOT))
            image.putpixel((176 + i, y), rgb("#FFFFFF"))
    image.save(TEXTURES / "loom/worldloom.png")


def book():
    """The list of worlds, on the left of the loom."""
    image = Image.new("RGBA", (128, 256))
    panel(image, 116, 166)
    inset(image, 6, 18, 104, 141, "#B0B0B0")
    image.save(TEXTURES / "loom/book.png")


def clouds(size, scale, seed):
    """Soft noise from 0 to 1 that repeats to the sides."""
    rng = np.random.default_rng(seed)
    total = np.zeros((size, size))
    for octave in range(5):
        n = scale * 2 ** octave
        grid = Image.fromarray((np.pad(rng.random((n, n)), 1, mode="wrap") * 255).astype(np.uint8))
        step = size / n
        total += np.asarray(grid.resize((round(size + 2 * step),) * 2, Image.BICUBIC), dtype=float)[round(step):round(step) + size, round(step):round(step) + size] / 255 / 2 ** octave
    return (total - total.min()) / (total.max() - total.min())


def sky():
    """The morning behind the island of Natura."""
    size = 256
    stops = [(0, "#0b1040"), (.22, "#1c2a86"), (.4, "#4a4fc4"), (.52, "#b87ad6"), (.6, "#ff9fa0"), (.66, "#ffd08c"), (.74, "#c77fd0"), (.86, "#5b3fa8"), (1, "#2c2170")]
    y = np.linspace(0, 1, size)
    picture = np.stack([np.interp(y, [s for s, _ in stops], [rgb(c)[i] for _, c in stops]) for i in range(3)], -1)[:, None].repeat(size, 1)
    stretched = np.asarray(Image.fromarray((clouds(size, 4, 3) * 255).astype(np.uint8)).resize((size, size // 2)), dtype=float) / 255
    cloud = np.concatenate([stretched, stretched[::-1]])
    amount = np.clip((cloud - .5) * 3, 0, 1) * np.interp(y, [.3, .6, .9], [.05, .5, .55])[:, None]
    picture = picture + (np.array([255, 240, 246]) - picture) * amount[..., None]
    rng = np.random.default_rng(8)
    for _ in range(90):
        sx, sy = rng.integers(0, size), int(rng.random() ** 1.6 * size * .36)
        picture[sy, sx] = 255
    Image.fromarray(np.clip(picture, 0, 255).astype(np.uint8)).save(TEXTURES / "loom/sky_natura.png")
    smooth("sky_natura")


def smooth(name):
    (TEXTURES / f"loom/{name}.png.mcmeta").write_text(json.dumps({"texture": {"blur": True}}) + "\n")


def portal():
    """What moves in a gate: threads of light, which repeat to all sides, a bank of mist, and a soft glow."""
    size = 256
    y, x = np.mgrid[0:size, 0:size] / size
    # Bent by one noise, so that the threads of the other one curl
    bend, base = clouds(size, 3, 21), clouds(size, 4, 22)
    rows = (y * size + bend * 70).astype(int) % size
    cols = (x * size + np.roll(bend, 90, axis=0) * 50).astype(int) % size
    ridge = 1 - np.abs(base[rows, cols] * 2 - 1)
    alpha = np.clip(ridge ** 7 * 1.15 + ridge ** 2 * .16, 0, 1)
    save("threads", np.full((size, size, 3), 255), alpha)

    puffs = np.clip((clouds(size, 4, 31) - .3) * 2, 0, 1)
    top = np.clip((y - .12) / .5, 0, 1) * np.clip((1 - y) / .12, 0, 1)
    tint = np.array([255, 214, 236]) + (np.array([255, 252, 246]) - np.array([255, 214, 236])) * puffs[..., None]
    save("mist", tint, np.clip(top * (puffs * .95 + top * .25), 0, 1))

    away = np.hypot(x - .5, y - .5) * 2
    save("glow", np.full((size, size, 3), 255), np.clip(1 - away, 0, 1) ** 1.5)


def save(name, colors, alpha):
    picture = np.dstack([colors, alpha * 255])
    Image.fromarray(np.clip(picture, 0, 255).astype(np.uint8), "RGBA").save(TEXTURES / f"loom/{name}.png")
    smooth(name)


LOCK = ["................", ".....######.....", "....#gggggg#....", "...#gG####gg#...", "...#gG#..#gg#...", "...#gG#..#gg#...", "..############..", ".#yyyyyyyyyyyy#.",
        ".#yYYYYYYYYYYd#.", ".#yYYYY##YYYYd#.", ".#yYYYY##YYYYd#.", ".#yYYYYY#YYYYd#.", ".#yYYYYYYYYYYd#.", ".#dddddddddddd#.", "..############..", "................"]


def lock():
    colors = {".": (0, 0, 0, 0), "#": rgb("#180E2C"), "g": rgb("#A9A4BC"), "G": rgb("#E4E0F2"), "y": rgb(GOLD_LIGHT), "Y": rgb(GOLD), "d": rgb(GOLD_DARK)}
    image = Image.new("RGBA", (16, 16))
    for y, row in enumerate(LOCK):
        for x, key in enumerate(row):
            image.putpixel((x, y), colors[key])
    image.save(TEXTURES / "worlds/lock.png")


(TEXTURES / "loom").mkdir(parents=True, exist_ok=True)
screen()
book()
sky()
portal()
lock()
