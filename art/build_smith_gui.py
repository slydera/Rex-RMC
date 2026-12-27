"""Draws the small textures of the blacksmith's menus: the box of their tooltips, black with a thin grey line and an orange one below.

Run it with python3 art/build_smith_gui.py. It needs Pillow.
"""
import json
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "src/client/resources/assets/rex/textures/gui/sprites/tooltip"
SIZE = 32
# Minecraft leaves this much around the box
MARGIN = 9
BACK = (13, 12, 11, 245)
LINE = (92, 87, 82, 255)
EMBER = (214, 112, 38, 255)


def box(line: bool) -> Image.Image:
    image = Image.new("RGBA", (SIZE, SIZE))
    first, last = MARGIN, SIZE - MARGIN - 1

    for y in range(first, last + 1):
        for x in range(first, last + 1):
            sides = (x in (first, last)) + (y in (first, last))

            if sides == 2:
                # The corners are cut off
                continue

            if line and sides:
                image.putpixel((x, y), EMBER if y == last else LINE)
            elif not line and not sides:
                image.putpixel((x, y), BACK)

    return image


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)

    for name, line in (("smith_background", False), ("smith_frame", True)):
        box(line).save(OUT / f"{name}.png")
        scaling = {"type": "nine_slice", "width": SIZE, "height": SIZE, "border": MARGIN + 2, "stretch_inner": True}
        (OUT / f"{name}.png.mcmeta").write_text(json.dumps({"gui": {"scaling": scaling}}, indent="\t") + "\n")


main()
