#!/usr/bin/env python3
"""Models the Galedrive in Blender: two small turbines on a harness, worn on the back.

Run with no arguments:  python3 art/build_galedrive.py   (pip install bpy)
Writes art/galedrive.blend and the galedrive* meshes in src/client/resources/assets/rex/prism_meshes.
Set PREVIEW=1 to also render to /tmp/galedrive_*.png.

Axes as in build_prism.py, in blocks. The origin is the neck of whoever wears it, +z is behind them, and their back is at z = 1/8.
The fan and the jet are meshes of their own around the origin, as they turn and grow in the game: NACELLES says where they go,
and WornGearLayer.java has the same numbers.
"""
import math, os, sys

import bpy
import build_prism as kit
import build_stone_ravager as flint
from build_prism import TAU, V
from build_stone_ravager import Cut
from mathutils import Matrix

NAME = "galedrive"
BACK = .125
# The middle of the right one (at +x), and where its exhaust points
MIDDLE, EXHAUST = V((.285, -.17, .385)), V((.13, -.09, 1)).normalized()
HALF = .2
# How deep in the nozzle the fan is, from the middle
FAN = .125

# By where a face points: up, slanted up, to the side, slanted down, down
flint.TONES.update({
    "hull": ((122, 156, 214), (98, 132, 194), (66, 94, 152), (44, 64, 112), (34, 50, 92)),
    "white": ((255, 255, 255), (240, 245, 252), (208, 218, 234), (158, 170, 196), (132, 144, 174)),
    "dark": ((58, 68, 96), (50, 59, 86), (38, 45, 68), (27, 32, 50), (22, 26, 42)),
    "brass": ((255, 226, 122), (250, 200, 82), (222, 156, 46), (166, 106, 28), (132, 80, 22)),
    "copper": ((250, 170, 124), (232, 140, 94), (200, 104, 66), (146, 70, 44), (120, 56, 36)),
    "leather": ((150, 92, 58), (136, 82, 51), (112, 66, 41), (82, 47, 30), (68, 39, 25)),
    "leather_edge": ((194, 132, 88), (182, 120, 78), (156, 100, 64), (118, 72, 46), (98, 60, 38)),
    "steel": ((236, 242, 250), (212, 221, 236), (164, 176, 198), (112, 123, 148), (90, 100, 126)),
})
TEAL, TEAL_LIGHT, TEAL_DARK = (44, 232, 214), (176, 255, 244), (14, 140, 150)


def aim(direction):
    """Turns +y to there, with +x staying level."""
    y = V(direction).normalized()
    x = y.cross(V((0, 1, 0))).normalized()
    return Matrix((x, y, x.cross(y))).transposed()


def nacelles():
    for side in (1, -1):
        yield side, V((MIDDLE.x * side, MIDDLE.y, MIDDLE.z)), V((EXHAUST.x * side, EXHAUST.y, EXHAUST.z))


def ring(y, r, n, m, at):
    return [m @ V((r * math.cos(TAU * (j + .5) / n), y, r * math.sin(TAU * (j + .5) / n))) + at for j in range(n)]


def inside(part, y0, r0, y1, r1, n, col, m, at):
    """The inner side of a pipe, which looks at its axis."""
    a, b = ring(y0, r0, n, m, at), ring(y1, r1, n, m, at)
    middle = m @ V((0, (y0 + y1) / 2, 0)) + at

    for j in range(n):
        q = [a[j], a[(j + 1) % n], b[(j + 1) % n], b[j]]
        center = sum(q, V()) / 4
        part.face(q, col, center * 2 - middle)


def disc(part, y, r0, r1, n, col, m, at, up):
    """A flat ring, or a whole disc if r0 is 0. up: whether it looks along the axis or back."""
    a, b = ring(y, r1, n, m, at), ring(y, r0, n, m, at)
    away = m @ V((0, y - (1 if up else -1), 0)) + at

    for j in range(n):
        k = (j + 1) % n
        part.face([a[j], a[k], b[k], b[j]] if r0 else [a[j], a[k], m @ V((0, y, 0)) + at], col, away)


def blade(part, points, thick, col):
    """A thin fin with a sharp edge all around: the ridge is in the middle."""
    points = [V(p) for p in points]
    n = (points[1] - points[0]).cross(points[-1] - points[0]).normalized() * thick
    middle = sum(points, V()) / len(points)
    inner = [p.lerp(middle, .3) for p in points]

    for side in (1, -1):
        top = [p + n * side for p in inner]

        for j in range(len(points)):
            k = (j + 1) % len(points)
            part.face([points[j], points[k], top[k], top[j]], col[0], middle)

        part.face(top, col[1], middle)


def strip(part, a, b, r, col):
    """A thin rod."""
    a, b = V(a), V(b)
    m = aim(b - a)
    part.lathe([(0, r), ((b - a).length, r)], 4, col, a, m)


def turbine(solid, glow, side, at, direction, n=12):
    m = aim(direction)
    h = HALF
    # From the intake to the nozzle
    solid.lathe([(-h, .108), (-h - .012, .122), (-h + .012, .136), (-h + .035, .136)], n, "brass", at, m, 0, (False, False))
    solid.lathe([(-h + .035, .13), (-.1, .147), (-.03, .15)], n, "hull", at, m, 0, (False, False))
    solid.lathe([(-.03, .153), (-.022, .158), (.026, .157), (.034, .151)], n, lambda i, j: "white", at, m, 0, (False, False))
    solid.lathe([(.034, .149), (.09, .143), (.125, .134)], n, "hull", at, m, 0, (False, False))
    solid.lathe([(.125, .126), (.14, .126)], n, "dark", at, m, 0, (False, False))
    # Petals of the nozzle, every other one a little shorter
    solid.lathe([(.14, .138), (h - .02, .128)], n, lambda i, j: "steel" if j % 2 else "dark", at, m, 0, (False, False))
    solid.lathe([(h - .02, .13), (h - .012, .137), (h + .004, .136), (h + .01, .126)], n, "brass", at, m, 0, (False, False))
    glow.lathe([(h + .008, .1262), (h + .0145, .121), (h + .008, .1105)], n, TEAL, at, m, 0, (False, False))
    disc(glow, h + .0125, .108, .1235, n, TEAL_LIGHT, m, at, True)
    inside(solid, h + .01, .109, .1, .103, n, (24, 58, 78), m, at)
    disc(solid, .1, 0, .104, n, (16, 38, 56), m, at, True)
    # The intake
    inside(solid, -h - .01, .11, -h + .06, .1, n, (30, 38, 60), m, at)
    disc(solid, -h + .06, 0, .101, n, (18, 24, 40), m, at, False)
    # Rivets on the white band
    for j in range(0, n, 2):
        t = TAU * (j + 1) / n
        p = m @ V((.1535 * math.cos(t), .002, .1535 * math.sin(t))) + at
        solid.ico(.0095, (240, 176, 60), p, 1)


def wings(solid, glow, side, at):
    """Swept back and up, as on something fast."""
    p = lambda x, y, z: V((x * side, y, z))
    out = at.x * side
    a, b, c, d = p(out + .1, at.y + .07, .27), p(out + .37, at.y + .245, .6), p(out + .345, at.y + .225, .73), p(out + .11, at.y + .06, .5)
    blade(solid, (a, b, c, d), .016, ("hull", "white"))
    strip(glow, c.lerp(d, .06), c.lerp(d, .8), .009, TEAL)
    solid.lathe([(-.02, .013), (0, .02), (.12, .016), (.15, 0)], 6, "brass", b.lerp(c, .3), aim(V((.12 * side, 0, 1))))
    # A smaller one below
    a, b, c, d = p(out + .09, at.y - .09, .3), p(out + .25, at.y - .24, .53), p(out + .235, at.y - .235, .62), p(out + .08, at.y - .09, .47)
    blade(solid, (a, b, c, d), .012, ("hull", "steel"))
    strip(glow, c.lerp(d, .08), c.lerp(d, .8), .007, TEAL)


def hexagon(r, z, y=-.25, squash=1.0):
    return [V((r * math.cos(TAU * j / 6), y + r * squash * math.sin(TAU * j / 6), z)) for j in range(6)]


def build(parts_too=False):
    """The fan and the jets only stand still where nothing moves them."""
    solid, glow, heart = Cut("drive", "solid"), Cut("light", "glow"), Cut("heart", "glow", tinted=True)

    # What lies on the back
    slab = lambda z, cut: [V((x, y, z)) for x, y in ((-.15 + cut, -.05), (.15 - cut, -.05), (.17, -.11), (.17, -.38), (.11, -.5 + cut), (-.11, -.5 + cut), (-.17, -.38), (-.17, -.11))]
    solid.loft([slab(BACK - .005, 0), slab(BACK + .035, .01)], "dark")
    solid.loft([[V((x, y, z)) for x, y in ((-.05, -.4), (.05, -.4), (.035, -.6), (-.035, -.6))] for z in (BACK, BACK + .05)], "leather")
    # The heart of it: a crystal in a brass nut
    solid.loft([hexagon(.15, BACK + .02), hexagon(.155, BACK + .09), hexagon(.135, BACK + .13), hexagon(.1, BACK + .13)], "brass", (False, False))
    solid.loft([hexagon(.1, BACK + .13), hexagon(.092, BACK + .1)], "dark", (False, True))
    heart.loft([hexagon(.085, BACK + .1), hexagon(.07, BACK + .135), hexagon(.03, BACK + .165)], lambda i, j: ((226, 255, 252), (150, 246, 238), (84, 226, 220))[(j + i) % 3])
    for x, y, r in ((0, -.085, .016), (-.115, -.4, .014), (.115, -.4, .014)):
        solid.lathe([(0, r), (.012, r), (.02, r * .6)], 6, "brass", V((x, y, BACK + .035)), aim((0, 0, 1)))
    # Under the crystal, a small vent
    for i in range(3):
        y = -.435 - i * .035
        strip(glow, (-.045 + i * .008, y, BACK + .056), (.045 - i * .008, y, BACK + .056), .0075, TEAL)

    for side, at, direction in nacelles():
        turbine(solid, glow, side, at, direction)
        wings(solid, glow, side, at)
        # What holds it: an arm, and a hose from the crystal
        solid.loft([[V((side * x, y + dy, z + dz)) for dy, dz in ((-.045, -.03), (.045, -.03), (.03, .03), (-.03, .03))] for x, y, z in ((.09, -.2, BACK + .06), (.2, -.175, BACK + .15))], "steel")
        hose = [V((side * x, y, z)) for x, y, z in ((.1, -.34, BACK + .06), (.16, -.385, BACK + .11), (.235, -.375, BACK + .17), (.28, -.3, BACK + .2))]
        solid.tube(hose, .019, 6, "copper")

    parts = [solid, glow, heart]

    if parts_too:
        fans, jets, haze = Cut("fans", "solid"), Cut("jets", "glow"), Cut("haze", "translucent")

        for side, at, direction in nacelles():
            m = aim(direction)
            place = lambda p: m @ p + at
            wheel(fans, FAN, m, at)
            jet(jets, haze, HALF + .005, m, at, .5)

        parts += [fans, jets, haze]

    return parts


def wheel(part, y, m, at, blades=7):
    """Blades around a cone which points out of the nozzle."""
    part.lathe([(y - .01, .036), (y + .012, .036), (y + .045, .016), (y + .055, 0)], 7, lambda i, j: "brass", at, m, 0, (False, False))

    for i in range(blades):
        t = TAU * i / blades
        inner, outer = V((math.cos(t), 0, math.sin(t))), V((math.cos(t + .28), 0, math.sin(t + .28)))
        across_in, across_out = V((-math.sin(t), 0, math.cos(t))), V((-math.sin(t + .28), 0, math.cos(t + .28)))
        q = [inner * .03 - across_in * .01 + V((0, y + .012, 0)), outer * .1 - across_out * .024 + V((0, y + .02, 0)),
             outer * .1 + across_out * .024 + V((0, y - .012, 0)), inner * .03 + across_in * .01 + V((0, y - .008, 0))]
        q = [m @ p + at for p in q]
        toward = m @ V((0, y - 1, 0)) + at
        light = (206, 226, 240) if i % 2 else (150, 176, 204)
        part.face(q, light, toward)
        part.face(q, (92, 110, 140), m @ V((0, y + 1, 0)) + at)


def jet(core, haze, y, m, at, long=1.0):
    """A flame, one block long before the game scales it."""
    core.lathe([(y - .03, .05), (y + .1 * long, .066), (y + .34 * long, .042), (y + .72 * long, 0)], 7, lambda i, j: ((236, 255, 252), (168, 252, 242), (84, 236, 226))[i], at, m)
    haze.lathe([(y - .02, .095), (y + .16 * long, .104), (y + .5 * long, .062), (y + long, 0)], 9, lambda i, j: ((40, 220, 214, 120), (30, 190, 214, 84), (30, 140, 214, 40))[i], at, m, 0, (False, False))


def build_fan():
    """One wheel. Its axis is y, the way out of the nozzle."""
    solid = Cut("fan", "solid")
    wheel(solid, 0, Matrix.Identity(3), V())
    return [solid]


def build_jet():
    core, haze = Cut("jet", "glow"), Cut("haze", "translucent")
    jet(core, haze, 0, Matrix.Identity(3), V())
    return [core, haze]


def build_straps():
    """Around the chest of a player, which is 8 by 12 by 4 pixels."""
    solid, glow = Cut("straps", "solid"), Cut("gauge", "glow")

    def box(a, b, col):
        a, b = V(a), V(b)
        solid.loft([[V((x, y, z)) for x, z in ((a.x, a.z), (b.x, a.z), (b.x, b.z), (a.x, b.z))] for y in (a.y, b.y)], col)

    t = .022
    for side in (1, -1):
        x0, x1 = sorted((side * .11, side * .185))
        e0, e1 = sorted((side * .175, side * .195))
        box((x0, -.53, -BACK - t), (x1, 0, -BACK + .005), "leather")
        box((x0, -.004, -BACK - t), (x1, t, BACK + t), "leather")
        box((e0, -.53, -BACK - t - .004), (e1, 0, -BACK), "leather_edge")
        box((x0 - .008, -.17, -BACK - t - .012), (x1 + .008, -.13, -BACK), "brass")
        box((side * .25 - .004, -.53, -BACK - .005), (side * .25 + side * t, -.46, BACK + .005) if side > 0 else (side * .25 + .004, -.46, BACK + .005), "leather") if side > 0 else \
            box((-.25 - t, -.53, -BACK - .005), (-.246, -.46, BACK + .005), "leather")
    box((-.25 - t, -.53, -BACK - t - .002), (.25 + t, -.46, -BACK + .005), "leather")
    box((-.25 - t, -.53, BACK - .005), (.25 + t, -.46, BACK + t), "leather")
    box((-.05, -.545, -BACK - t - .016), (.05, -.445, -BACK - .01), "brass")
    box((-.026, -.52, -BACK - t - .021), (.026, -.47, -BACK - .02), "dark")
    # A gauge over the heart, on the left of whoever wears it
    m = aim((0, 0, -1))
    at = V((-.1475, -.27, -BACK - t))
    solid.lathe([(-.005, .058), (.018, .058), (.026, .046)], 8, "brass", at, m)
    disc(glow, .0275, 0, .044, 8, TEAL_DARK, m, at, True)
    disc(glow, .0285, .026, .038, 8, TEAL, m, at, True)
    solid.loft([[at + V((x, y, -z)) for x, y in ((-.005, -.004), (.006, .004), (.024, .03), (.018, .033))] for z in (.029, .034)], "white")
    return [solid, glow]


def build_icon():
    """For the inventory: seen from behind, with everything closer together and short wings, so that the turbines are large in the slot."""
    parts = [part for part in build(True) if part.meta["name"] not in ("jets", "haze")]
    turned = Matrix.Rotation(math.radians(16), 3, "X")

    for part in parts:
        for i, v in enumerate(part.v):
            x = math.copysign(min(abs(v.x), .34) + max(abs(v.x) - .34, 0) * .42, v.x)
            part.v[i] = turned @ V((x, v.y + .2, (v.z - .4) * .6))

    print("icon", [[round(f(v[k] for part in parts for v in part.v), 3) for f in (min, max)] for k in range(3)])

    return parts


def main():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    x = 0

    for name, parts in ((NAME, build()), (f"{NAME}_straps", build_straps()), (f"{NAME}_fan", build_fan()), (f"{NAME}_jet", build_jet()),
                        (f"{NAME}_item", build(True)), (f"{NAME}_icon", build_icon())):
        for part in parts:
            if part.meta["name"] == "heart":
                part.meta["tinted"] = name == NAME
        kit.export(name, kit.to_blender(name, parts, (x, 0, 0)))
        x += 0 if name == NAME else 2

    kit.save("Galedrive", NAME)

    if os.environ.get("PREVIEW"):
        kit.render("/tmp/galedrive_back.png", (.9, -4, .5), (0, 0, -.2), 1.7, (900, 700))
        kit.render("/tmp/galedrive_item.png", (6 + 2.6, -3, 1.6), (6, 0, -.2), 1.8, (900, 700))
        kit.render("/tmp/galedrive_icon.png", (8, -5, 0), (8, 0, 0), 1.5, (700, 700))
        kit.render("/tmp/galedrive_front.png", (-1.6, 4, .4), (0, 0, -.25), 1.7, (900, 700))


if __name__ == "__main__":
    main()
