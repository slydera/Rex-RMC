#!/usr/bin/env python3
"""Models the signs and the fittings of the gear shop in Blender.

Run with no arguments:  python3 art/gear/build.py   (pip install bpy numpy)
Writes art/gear/gear_shop.blend and the gear_* meshes in src/client/resources/assets/rex/prism_meshes.
Set PREVIEW=1 to also render to /tmp/gear_*.png. The house itself is in ../natura/highlands.py.

Made with the tools of ../smithy/build.py, which explains the axes, and with the Galedrive of ../build_galedrive.py.
"""
import importlib.util, math, os, sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE.parent), str(HERE.parent / "worldloom")]
import bpy
import build_galedrive as drive
import build_prism as kit
from build_prism import TAU, V
from mathutils import Matrix
from shapes import Crisp

spec = importlib.util.spec_from_file_location("smithy", HERE.parent / "smithy/build.py")
smithy = importlib.util.module_from_spec(spec)
spec.loader.exec_module(smithy)
box, extrude, word, planks, studs, turn, shaded, rows = (getattr(smithy, n) for n in ("box", "extrude", "word", "planks", "studs", "turn", "shaded", "rows"))
WOOD, WOOD_EDGE, WOOD_DARK, OUTLINE = smithy.WOOD, smithy.WOOD_EDGE, smithy.WOOD_DARK, smithy.OUTLINE
STEEL, STEEL_LIGHT, STEEL_DARK = smithy.STEEL, smithy.STEEL_LIGHT, smithy.STEEL_DARK
IRON, IRON_LIGHT, IRON_DARK = smithy.IRON, smithy.IRON_LIGHT, smithy.IRON_DARK
BRASS, BRASS_LIGHT, BRASS_DARK = (226, 164, 52), (255, 220, 112), (164, 106, 28)
COPPER, COPPER_LIGHT, COPPER_DARK = smithy.COPPER, smithy.COPPER_LIGHT, smithy.COPPER_DARK
NAVY, NAVY_LIGHT, NAVY_DARK = (38, 62, 104), (58, 90, 142), (24, 40, 72)
HULL, HULL_LIGHT, HULL_DARK = (66, 94, 152), (108, 142, 204), (40, 58, 104)
TEAL, TEAL_LIGHT, TEAL_DARK = (44, 232, 214), (184, 255, 246), (14, 140, 150)

smithy.FONT.update({
    "G": [".####.", "##..##", "##....", "##....", "##.###", "##..##", "##..##", ".####."],
    "E": ["######", "##....", "##....", "#####.", "##....", "##....", "##....", "######"],
    "R": ["#####.", "##..##", "##..##", "#####.", "####..", "##.##.", "##..##", "##..##"],
    "O": [".####.", "##..##", "##..##", "##..##", "##..##", "##..##", "##..##", ".####."],
    "P": ["#####.", "##..##", "##..##", "#####.", "##....", "##....", "##....", "##...."],
    " ": ["..."] * 8,
})
FORWARD = drive.aim((0, 0, 1))


def rotor(name, at, r, speed, blades=6, colors=((66, 94, 152), (108, 142, 204))):
    """The wheel of a turbine which looks south and spins."""
    part = Crisp(name, "solid", spin=(0, 0, speed), pivot=tuple(at))
    at = V(at)

    for i in range(blades):
        t = TAU * i / blades
        p = lambda a, d, z: at + V((math.cos(t + a) * d, math.sin(t + a) * d, z))
        front, back = [p(-.2, r * .2, .05), p(-.05, r, .05), p(.62, r * .94, -.04), p(.5, r * .24, -.03)], None
        part.face(front, colors[1], at + V((0, 0, -5)))
        part.face([q - V((0, 0, .03)) for q in front], colors[0], at + V((0, 0, 5)))
        # The bright edge that cuts the air
        part.face([p(-.2, r * .2, .055), p(-.05, r, .055), p(.03, r * .995, .048), p(-.06, r * .2, .048)], STEEL_LIGHT, at + V((0, 0, -5)))
    part.lathe([(-.05, r * .24), (.07, r * .24), (.13, r * .14), (.16, 0)], 8, lambda i, j: (BRASS, BRASS_LIGHT, BRASS_LIGHT)[i], at, FORWARD)
    return part


def ring(part, at, inner, outer, back, front, n=16, colors=(BRASS, BRASS_LIGHT, BRASS_DARK)):
    """A brass hoop around it."""
    base, light, dark = colors
    at = V(at)
    drive.inside(part, front, inner, back, inner, n, dark, FORWARD, at)
    drive.disc(part, front, inner, outer, n, light, FORWARD, at, True)
    part.lathe([(back, outer), (front, outer)], n, base, at, FORWARD, 0, (False, False))


def letters(solid, glow, text, width, px, x0, y, z, front):
    shadow = {(x + 1, y_ - 1): OUTLINE for x, y_ in text if (x + 1, y_ - 1) not in text}
    extrude(solid, shadow, px, (x0, y, z), .012, 0, closed=False)
    extrude(glow, {(x, y_): TEAL_LIGHT if y_ > 4 else TEAL for x, y_ in text}, px, (x0, y, z), front, 0, closed=False)


def build_board():
    """Stands on the roof of the porch: the name, and a turbine above it that never stops."""
    solid, glow = Crisp("board", "solid"), Crisp("letters", "glow")
    px = .125
    text, width = word("GEAR SHOP", TEAL)
    wide, high = width + 8, 14
    extrude(solid, planks(wide, high, 5, 2, BRASS_DARK, BRASS), px, (-wide * px / 2, 0, -.5), .2)
    letters(solid, glow, text, width, px, -width * px / 2, 3 * px, -.3, .12)
    half = wide * px / 2
    studs(solid, [(x * (half - .3), y) for x in (-1, 1) for y in (.35, high * px - .35)], -.3, None)
    # The turbine, between two swept wings
    middle = V((0, high * px + 1.02, -.36))
    for x in (-.55, .55):
        box(solid, (x - .09, high * px - .1, -.48), (x + .09, high * px + .5, -.34), IRON, None, IRON_LIGHT)
    solid.lathe([(-.1, .92), (-.06, .92)], 16, NAVY_DARK, middle, FORWARD)
    ring(solid, middle, .92, 1.08, -.14, .16)
    ring(glow, middle + V((0, 0, .012)), .955, .995, .1, .16, 16, (TEAL, TEAL, TEAL))
    for side in (1, -1):
        for k, (reach, low) in enumerate(((1.55, .62), (1.2, .18), (.85, -.2))):
            a = [middle + V((side * x, y, z)) for x, y, z in ((1.0, low - .1, .02), (1.0 + reach, low + .5 - k * .1, -.02), (1.0 + reach - .22, low + .24 - k * .1, -.02), (1.0, low - .36, .02))]
            solid.loft([a, [p + V((0, 0, .09)) for p in a]], (HULL_LIGHT, STEEL, HULL)[k])
            strip = [a[3].lerp(a[2], t) + V((0, 0, .1)) for t in (.1, .92)]
            drive.strip(glow, strip[0], strip[1], .025, TEAL)
    return [solid, glow, rotor("rotor", middle, .86, 150)]


def build_post():
    """Points to the left of whoever stands in front of it, on both sides, with a small turbine on top."""
    solid, glow = Crisp("post", "solid"), Crisp("letters", "glow")
    box(solid, (-.125, 0, -.125), (.125, 2.55, .125), WOOD[0], None, WOOD_EDGE)
    box(solid, (-.19, 0, -.19), (.19, .3, .19), BRASS_DARK, None, BRASS)
    box(solid, (-.17, 2.45, -.17), (.17, 2.58, .17), BRASS_DARK, None, BRASS_LIGHT)
    text, width = word("GEAR SHOP", TEAL)
    s = 1 / 32
    long, high = width + 22, 16
    for side in (1, -1):
        m = turn(0 if side > 0 else 180)
        arrow = {}
        for (x, y), c in planks(long, high, 5, 0, None, None).items():
            tip = abs(y - 7.5) * 1.15
            left = x if side > 0 else long - 1 - x
            if left >= tip:
                edge = left < tip + 1.6 or y in (0, high - 1) or left == long - 1
                arrow[x, y] = (WOOD_EDGE if y > 7 else WOOD_DARK) if edge else c
        extrude(solid, arrow, s, (-long * s / 2 - .12 * side, 1.62, .125), .09, -.02, m)
        extrude(glow, text, s, (-width * s / 2 + .04 * side - .06, 1.62 + 4 * s, .215), .025, 0, m, closed=False)
    middle = V((0, 2.98, 0))
    box(solid, (-.05, 2.55, -.05), (.05, 2.72, .05), IRON)
    solid.lathe([(-.05, .3), (-.03, .3)], 12, NAVY_DARK, middle, FORWARD)
    ring(solid, middle, .3, .38, -.09, .09, 12)
    drive.disc(solid, -.09, 0, .38, 12, BRASS_DARK, FORWARD, middle, False)
    return [solid, glow, rotor("rotor", middle, .28, 170, 5)]


def build_bench():
    """One block large. What the tinker works on stands on it."""
    solid, glow = Crisp("bench", "solid"), Crisp("lines", "glow")
    for x in (-.42, .42):
        for z in (-.42, .42):
            box(solid, (x - .08, 0, z - .08), (x + .08, .88, z + .08), WOOD[2], None, WOOD_EDGE)
            box(solid, (x - .095, 0, z - .095), (x + .095, .1, z + .095), BRASS_DARK, None, BRASS)
    box(solid, (-.4, .16, -.4), (.4, .22, .4), WOOD[1], None, WOOD_EDGE, WOOD_DARK)
    # Drawers to the south
    box(solid, (-.38, .5, -.38), (.38, .88, .4), WOOD[0], None, WOOD_EDGE, WOOD_DARK)
    for x in (-.185, .185):
        box(solid, (x - .165, .54, .4), (x + .165, .84, .43), smithy.OAK, None, smithy.OAK_LIGHT, smithy.OAK_DARK)
        box(solid, (x - .06, .68, .43), (x + .06, .72, .465), BRASS, None, BRASS_LIGHT, BRASS_DARK)
    # Things on the shelf below: a crate of bolts and a coil of copper
    box(solid, (-.32, .22, .02), (.0, .42, .3), smithy.OAK, None, (52, 40, 36), smithy.OAK_DARK)
    for i, (x, z) in enumerate(((-.25, .1), (-.14, .2), (-.07, .09), (-.23, .24))):
        solid.lathe([(.4, .035), (.46, .035)], 6, (STEEL_LIGHT, BRASS_LIGHT)[i % 2], (x, 0, z))
    for i in range(4):
        solid.lathe([(.22 + i * .05, .12), (.245 + i * .05, .135), (.27 + i * .05, .12)], 10, COPPER if i % 2 else COPPER_LIGHT, (.2, 0, .14), None, 0, (i == 0, i == 3))
    # A steel top with a grid of light, to measure things on
    box(solid, (-.5, .88, -.5), (.5, .985, .5), IRON, None, NAVY_DARK, IRON_DARK)
    for a, b in (((-.5, .985, -.5), (.5, 1, -.44)), ((-.5, .985, .44), (.5, 1, .5)), ((-.5, .985, -.44), (-.44, 1, .44)), ((.44, .985, -.44), (.5, 1, .44))):
        box(solid, a, b, BRASS, None, BRASS_LIGHT)
    for k in (-.3, -.1, .1, .3):
        glow.face([(k - .006, .987, -.44), (k + .006, .987, -.44), (k + .006, .987, .44), (k - .006, .987, .44)], TEAL_DARK, (k, 0, 0))
        glow.face([(-.44, .9872, k - .006), (.44, .9872, k - .006), (.44, .9872, k + .006), (-.44, .9872, k + .006)], TEAL_DARK, (0, 0, k))
    # A few screws and a ruler, out of her way
    box(solid, (-.4, .985, .33), (-.02, 1.005, .4), BRASS, None, BRASS_LIGHT)
    for x, z in ((.27, .34), (.36, .3), (.33, .39)):
        solid.lathe([(.985, .022), (1.01, .022)], 6, STEEL_LIGHT, (x, 0, z))
    return [solid, glow]


def plan():
    """The drawing of a Galedrive on blue paper, 40 by 28 pixels."""
    out = {(x, y): NAVY_LIGHT if x % 5 == 2 or y % 5 == 2 else NAVY for x in range(40) for y in range(28)}
    line = {}
    for side in (-1, 1):
        for step in range(48):
            t = TAU * step / 48
            for r in (5.6, 3.2):
                line[round(19.5 + side * 9 + r * math.cos(t)), round(14 + r * math.sin(t))] = 1
        for k in range(6):
            line[round(19.5 + side * (14 + k)), round(17 + k * .8)] = 1
            if k < 4:
                line[round(19.5 + side * (13.5 + k)), round(10 - k * .9)] = 1
        line[round(19.5 + side * 9), 14] = 1
    for step in range(6):
        a, b = (TAU * (step + k) / 6 for k in (0, 1))
        for i in range(8):
            line[round(19.5 + 3.4 * (math.cos(a) + (math.cos(b) - math.cos(a)) * i / 8)), round(14 + 3.4 * (math.sin(a) + (math.sin(b) - math.sin(a)) * i / 8))] = 1
    for x in range(5, 35):
        if x % 7:
            line[x, 4] = 1
    return out, line


def spanner():
    head = rows((17, 0, 1), (17, 5, 6), (16, 0, 2), (16, 4, 6), (15, 0, 6), (14, 0, 6), (13, 1, 5), (12, 2, 4))
    out = shaded(rows(*((y, 2, 4) for y in range(2, 13))) | rows((1, 1, 5), (0, 1, 5), (-1, 1, 5), (-2, 2, 4)), STEEL, STEEL_LIGHT, STEEL_DARK)
    out.update(shaded(head, STEEL, STEEL_LIGHT, STEEL_DARK))
    out[3, 0] = OUTLINE
    return {(x, y + 2): c for (x, y), c in out.items()}


def goggles():
    lens = rows((6, 2, 5), (5, 1, 6), (4, 1, 6), (3, 1, 6), (2, 1, 6), (1, 2, 5))
    out = {}
    for x0 in (0, 8):
        rim = {(x + dx, y + dy) for x, y in lens for dx in (-1, 0, 1) for dy in (-1, 0, 1) if abs(dx) + abs(dy) < 2}
        out.update({(x + x0, y): c for (x, y), c in shaded(rim, BRASS, BRASS_LIGHT, BRASS_DARK).items()})
        out.update({(x + x0, y): TEAL_LIGHT if y > 4 and x < 4 else (40, 150, 160) if x + y > 5 else (24, 104, 118) for x, y in lens})
    for x in (-2, -1, 16, 17):
        out[x, 4] = out[x, 3] = smithy.LEATHER
    return out


def build_rack():
    """Behind the block, two and a half blocks to each side: a wall of parts, plans and wheels that turn in the draught."""
    solid, glow = Crisp("rack", "solid"), Crisp("lines", "glow")
    px = .0625
    extrude(solid, {(x, y): (NAVY if (x // 8 + y // 8) % 2 else (34, 56, 95)) if x % 4 != 1 or y % 4 != 1 else NAVY_DARK for x in range(80) for y in range(44)}, px, (-2.5, 0, -.5), .08)
    for a, b in (((-2.56, -.06, -.5), (2.56, .07, -.32)), ((-2.56, 2.69, -.5), (2.56, 2.82, -.32)), ((-2.56, .07, -.5), (-2.43, 2.69, -.32)), ((2.43, .07, -.5), (2.56, 2.69, -.32))):
        box(solid, a, b, WOOD[0], None, WOOD_EDGE, WOOD_DARK)
    studs(solid, [(x, y) for x in (-2.495, 2.495) for y in (.005, 2.755)], -.33, None, .1, BRASS, BRASS_LIGHT)
    # The plan in the middle
    paper, line = plan()
    s = .04
    at = (-20 * s, .95, -.42)
    extrude(solid, paper, s, at, .02, 0, closed=False)
    extrude(glow, {p: TEAL for p in line}, s, (at[0], at[1], at[2] + .02), .008, 0, closed=False)
    for x, y in ((-.76, .99), (.76, .99), (-.76, 2.03), (.76, 2.03)):
        box(solid, (x - .03, y - .03, -.41), (x + .03, y + .03, -.36), BRASS, None, BRASS_LIGHT)
    # A wheel on each side, at different speeds
    wheels = []
    for name, x, y, r, speed in (("large", -1.65, 1.72, .56, 70), ("small", 1.72, 2.02, .4, -110)):
        ring(solid, (x, y, -.36), r + .02, r + .1, -.06, .08, 14, (COPPER, COPPER_LIGHT, COPPER_DARK) if name == "small" else (BRASS, BRASS_LIGHT, BRASS_DARK))
        wheels.append(rotor(name, (x, y, -.36), r, speed, 7 if name == "large" else 5))
    extrude(solid, spanner(), px, (1.2, .16, -.42), .1, 0)
    extrude(solid, {(x, y): c for (x, y), c in spanner().items()}, .045, (1.78, .42, -.42), .08, 0)
    extrude(solid, goggles(), .055, (-2.1, .32, -.42), .1, 0)
    # A shelf below the plan with a row of crystals in jars
    box(solid, (-.9, .52, -.42), (.9, .58, -.12), WOOD[2], None, WOOD_EDGE, WOOD_DARK)
    for i, color in enumerate(((44, 232, 214), (120, 150, 255), (255, 190, 80), (44, 232, 214), (236, 120, 200))):
        x = -.68 + i * .34
        solid.lathe([(.58, .075), (.62, .085)], 8, BRASS_DARK, (x, 0, -.26))
        glow.gem((x, .72, -.26), .1, .05, 5, lambda k, j, c=color: tuple(min(255, int(v * (1.0 + .35 * (j % 2)))) for v in c))
        solid.lathe([(.83, .075), (.86, .085), (.89, .05)], 8, BRASS, (x, 0, -.26))
        for dx, dz in ((-.07, 0), (.07, 0), (0, -.07), (0, .07)):
            box(solid, (x + dx - .008, .62, -.26 + dz - .008), (x + dx + .008, .83, -.26 + dz + .008), BRASS_LIGHT)
    return [solid, glow] + wheels


def build_stand():
    """A dress stand with a Galedrive, whose nozzles look at whoever comes in."""
    solid, glow = Crisp("stand", "solid"), Crisp("ring", "glow")
    solid.lathe([(0, .4), (.07, .42), (.13, .42), (.17, .34)], 12, lambda i, j: (WOOD[0], WOOD[2], WOOD_EDGE)[i], caps=(False, True))
    solid.lathe([(.13, .425), (.155, .425)], 12, BRASS, caps=(False, False))
    glow.lathe([(.171, .3), (.176, .3), (.176, .26), (.171, .26)], 12, TEAL, caps=(False, False))
    solid.lathe([(.17, .06), (.9, .05)], 8, BRASS, caps=(False, False))
    for y in (.4, .7):
        solid.lathe([(y, .07), (y + .05, .07)], 8, BRASS_LIGHT)
    # A chest of cloth
    up = V((0, 1.5, 0))
    slab = lambda y, w, d: [V((x * w, y, z * d)) for x, z in ((-1, -.6), (-.6, -1), (.6, -1), (1, -.6), (1, .6), (.6, 1), (-.6, 1), (-1, .6))]
    solid.loft([slab(.88, .17, .1), slab(.96, .21, .115), slab(1.2, .19, .11), slab(1.42, .25, .115), slab(1.49, .19, .1), slab(1.52, .08, .06)], (196, 178, 146))
    solid.lathe([(1.5, .05), (1.6, .05), (1.63, .075), (1.69, .06), (1.72, 0)], 8, lambda i, j: WOOD[2] if i < 1 else BRASS_LIGHT)
    parts = [solid, glow]
    for part in drive.build(True) + drive.build_straps():
        if part.meta["name"] in ("jets", "haze"):
            continue
        part.meta["tinted"] = False
        part.v = [v + up for v in part.v]
        parts.append(part)
    return parts


MESHES = {"gear_board": build_board, "gear_post": build_post, "gear_bench": build_bench, "gear_rack": build_rack, "gear_stand": build_stand}


def main():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    for n, (name, build) in enumerate(MESHES.items()):
        kit.export(name, kit.to_blender(name, build(), (n * 9, 0, 0)))
    kit.ART = str(HERE)
    kit.save("Gear shop", "gear_shop")
    if os.environ.get("PREVIEW"):
        bpy.context.scene.cycles.samples = 12
        kit.render("/tmp/gear_board.png", (-2, -12, 3), (0, 0, 1.9), 8.6, (900, 600))
        kit.render("/tmp/gear_post.png", (10, -8, 2.6), (9, 0, 1.7), 3.8, (600, 600))
        kit.render("/tmp/gear_bench.png", (19.3, -3, 2.2), (18, 0, .55), 1.7, (600, 600))
        kit.render("/tmp/gear_rack.png", (27, -8, 1.8), (27, 0, 1.4), 5.4, (900, 560))
        kit.render("/tmp/gear_stand.png", (37, -4, 2.6), (36, 0, .95), 2.3, (600, 600))


if __name__ == "__main__":
    main()
