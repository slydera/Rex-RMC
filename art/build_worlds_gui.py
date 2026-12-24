"""Draws the textures of the world selector: python3 art/build_worlds_gui.py [--islands]

Needs Pillow and numpy. With --islands it also takes the pictures of the islands from src/main/resources/worlds, which
needs what art/natura/preview.py needs.
"""

import json
import struct
import sys
import zlib
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

ROOT = Path(__file__).parent.parent
OUT = ROOT / "src/client/resources/assets/rex/textures/gui/worlds"
SMOOTH = {"texture": {"blur": True, "clamp": True}}

COLORS = {
    ".": (0, 0, 0, 0),
    "#": (24, 14, 44, 255),
    "g": (84, 190, 68, 255),
    "h": (156, 232, 104, 255),
    "f": (48, 132, 60, 255),
    "t": (206, 184, 150, 255),
    "s": (150, 124, 104, 255),
    "d": (106, 62, 204, 255),
    "e": (72, 40, 140, 255),
    "w": (86, 230, 214, 255),
    "y": (255, 236, 150, 255),
}

# A floating island with a tree and a waterfall
ICON = [
    ".....####.......",
    "...##hhgg##.....",
    "..#hhgggggf#....",
    "..#hgggfggf#.#..",
    "..#ggfggfff##y#.",
    "...##ftsf##..#..",
    "....##ts#.......",
    ".#####ts######..",
    "#hhhggtsggwggf#.",
    "#ggfgggggfwffs#.",
    ".#ssddsssdwes#..",
    "..##sdddseww#...",
    "....#sdde#w#....",
    ".....#de#.#.....",
    "......##........",
    "................",
]


def icon():
    image = Image.new("RGBA", (16, 16))

    for y, row in enumerate(ICON):
        for x, key in enumerate(row):
            image.putpixel((x, y), COLORS[key])

    image.save(OUT / "icon.png")


def save_smooth(image, name):
    image.save(OUT / f"{name}.png", optimize=True)
    (OUT / f"{name}.png.mcmeta").write_text(json.dumps(SMOOTH, indent=2) + "\n")


def white(alpha):
    """A white picture with this alpha from 0 to 1, to be tinted by the game."""
    pixels = np.full((*alpha.shape, 4), 255, np.uint8)
    pixels[..., 3] = np.clip(alpha * 255, 0, 255)
    return Image.fromarray(pixels)


def glow():
    y, x = np.mgrid[-1:1:128j, -1:1:128j]
    save_smooth(white(np.clip(1 - np.hypot(x, y), 0, 1) ** 1.6), "glow")


def cloud():
    """Puffs on a flat base, lighter on top."""
    y, x = np.mgrid[0:64, 0:192]
    shape = np.zeros((64, 192))

    for cx, cy, r in [(36, 44, 14), (58, 34, 20), (88, 26, 24), (118, 33, 21), (142, 40, 16), (162, 46, 11)]:
        shape = np.maximum(shape, np.hypot(x - cx, y - cy) < r)

    shape[(y > 48) | (x < 24) & (y < 40)] = 0
    alpha = np.asarray(Image.fromarray((shape * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(4)), float) / 255
    save_smooth(white(alpha * np.clip(1.15 - y / 64, 0.2, 1)), "cloud")


def island(name):
    """The island from the south-east, without perspective, on a transparent background."""
    sys.path.insert(0, str(ROOT / "art/natura"))
    from preview import shot
    from voxels import World

    data = (ROOT / f"src/main/resources/worlds/{name}.bin").read_bytes()
    at = 20
    _, _, _, sections, size = struct.unpack(">4siiii", data[:at])
    world = World()
    palette = []

    for _ in range(size):
        length = struct.unpack_from(">H", data, at)[0]
        palette.append(world.id(data[at + 2:at + 2 + length].decode().removeprefix("minecraft:")))
        at += 2 + length

    at += sections * 16 * 4
    _, _, width, depth = struct.unpack_from(">iiii", data, at)
    at += 16
    lengths = struct.unpack_from(f">{width * depth}i", data, at)
    at += 4 * len(lengths)

    for i, length in enumerate(lengths):
        if not length:
            continue

        blocks, p = zlib.decompress(data[at:at + length]), 0
        at += length
        x, z = i // depth * 16, i % depth * 16

        for section in range(sections):
            p += 1

            if blocks[p - 1]:
                ids = np.frombuffer(blocks, ">u2", 4096, p).reshape(16, 16, 16)
                world.a[x:x + 16, section * 16:section * 16 + 16, z:z + 16] = np.array(palette, np.uint16)[ids].transpose(2, 0, 1)
                p += 8192

    picture = shot(world, None, (420, 330, 560), (0, 10, 0), ortho=560, size=(1024, 1024), transparent=True)
    box = picture.getbbox()
    side = max(box[2] - box[0], box[3] - box[1]) + 8
    x, y = (box[0] + box[2] - side) // 2, (box[1] + box[3] - side) // 2
    save_smooth(picture.crop((x, y, x + side, y + side)).resize((512, 512), Image.LANCZOS), name)


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    icon()
    glow()
    cloud()

    if "--islands" in sys.argv:
        island("natura")
