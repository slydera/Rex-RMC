"""Draws the textures of the backpack screen. Needs Pillow: python3 art/build_backpack_gui.py"""

from pathlib import Path

from PIL import Image

OUT = Path(__file__).parent.parent / "src/client/resources/assets/rex/textures/gui/backpack"

# The tier colour fades to dark from left to right, as on the rows of the REx inventory
RAMP = [(0.0, 1.0), (0.5, 0.66), (0.62, 0.54), (0.78, 0.42), (1.0, 0.24)]

COLORS = {
    ".": (0, 0, 0, 0),
    "#": (24, 14, 44, 255),
    "d": (72, 40, 140, 255),
    "v": (106, 62, 204, 255),
    "l": (146, 100, 246, 255),
    "h": (192, 160, 255, 255),
    "g": (246, 201, 64, 255),
    "y": (255, 236, 150, 255),
    "c": (86, 230, 214, 255),
    "w": (226, 255, 250, 255),
    "m": (255, 80, 220, 255),
}

ICON = [
    "......####......",
    ".....#h..l#.....",
    "...##cw#mm##....",
    "..#ccwc#mmlm#...",
    "..#cccc#mmmm#...",
    ".############...",
    ".#hhllllllvv#...",
    ".#hllllllvvv###.",
    ".#lllllllvvv#v#.",
    ".############d#.",
    ".#vvv#yg#vvd#d#.",
    ".#vlv#gg#vvd#d#.",
    ".#vvvv##vvvd#d#.",
    ".#vvvvvvvvdd##..",
    ".#dddddddddd#...",
    "..##########....",
]


def ramp():
    image = Image.new("RGBA", (256, 1))

    for x in range(256):
        at = x / 255

        for (x0, v0), (x1, v1) in zip(RAMP, RAMP[1:]):
            if x0 <= at <= x1:
                value = round(255 * (v0 + (v1 - v0) * (at - x0) / (x1 - x0)))
                image.putpixel((x, 0), (value, value, value, 255))
                break

    image.save(OUT / "ramp.png")


def icon():
    image = Image.new("RGBA", (16, 16))

    for y, row in enumerate(ICON):
        for x, key in enumerate(row):
            image.putpixel((x, y), COLORS[key])

    image.save(OUT / "icon.png")


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    ramp()
    icon()
