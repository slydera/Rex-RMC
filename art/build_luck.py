"""Draws the four-leaf clover of the pickaxes menu. Needs Pillow: python3 art/build_luck.py"""

import math
from pathlib import Path

from PIL import Image

OUT = Path(__file__).parent.parent / "src/client/resources/assets/rex/textures/gui/pickaxes/luck.png"
SIZE = 32
MIDDLE = (15.5, 14.5)

OUTLINE = (6, 46, 26, 255)
# From the shade to the light
LEAF = [(17, 104, 52, 255), (28, 146, 68, 255), (47, 186, 88, 255), (92, 222, 120, 255), (168, 248, 176, 255)]
STEM = [(17, 104, 52, 255), (47, 186, 88, 255)]


def leaf(x, y):
    """How the leaf that points up looks here, with its tip at 0, 0. None outside of it, else how light it is."""
    y = -y
    # Two round halves and a wedge below them make a heart
    halves = [math.hypot(x - side * 2.9, y - 8.8) for side in (-1, 1)]
    wedge = 0.8 <= y <= 8.8 and abs(x) <= (y - 0.8) * 0.68
    notch = y > 10.2 and abs(x) < (y - 10.2) * 0.75

    if notch or not (min(halves) <= 3.5 or wedge):
        return None

    return 0.0 if abs(x) < 0.5 and y < 9.5 else 1.0


def main():
    image = Image.new("RGBA", (SIZE, SIZE))
    pixels = image.load()
    inside = {}

    for py in range(SIZE):
        for px in range(SIZE):
            dx, dy = px - MIDDLE[0], py - MIDDLE[1]

            for turn in range(4):
                angle = math.radians(45 + turn * 90)
                x = dx * math.cos(angle) + dy * math.sin(angle)
                y = -dx * math.sin(angle) + dy * math.cos(angle)
                found = leaf(x, y)

                if found is not None:
                    # The light comes from the upper left, and each leaf is round
                    cx, cy = 8.0 * math.sin(angle), -8.0 * math.cos(angle)
                    light = 3.4 - (dx + dy) * 0.03 - math.hypot(dx - cx + 2.0, dy - cy + 2.0) * 0.38
                    inside[px, py] = LEAF[max(0, min(4, round(light - (1.2 if found == 0.0 else 0.0))))]

    # A bent stem between the lower leaves
    for step in range(60):
        t = step / 59
        x = MIDDLE[0] + 3.4 * t * t
        y = MIDDLE[1] + 2 + 13 * t

        for wide in (0, 1):
            inside.setdefault((int(x + wide), int(y)), STEM[1 - wide])

    for (px, py), color in inside.items():
        for nx, ny in ((px + 1, py), (px - 1, py), (px, py + 1), (px, py - 1)):
            if (nx, ny) not in inside and 0 <= nx < SIZE and 0 <= ny < SIZE:
                pixels[nx, ny] = OUTLINE

    for place, color in inside.items():
        if 0 <= place[0] < SIZE and 0 <= place[1] < SIZE:
            pixels[place] = color

    OUT.parent.mkdir(parents=True, exist_ok=True)
    image.save(OUT)


if __name__ == "__main__":
    main()
