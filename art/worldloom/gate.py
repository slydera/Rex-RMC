"""The gate that the Worldknot becomes: a ring of enamel and woven gold that any world can use, and what grows on it.

world_gate          the ring, its six gems and the floor. What is tinted takes the colour of the world
world_gate_halo     signs of light that turn around it
world_gate_natura   the World Tree that climbs the ring, and the ground it brought along
world_gate_natura_bloom   its crown
world_view_natura   what lies behind it, see view.py

The faces are in the order in which they appear when the gate grows. The knot itself sits on top, see WorldGateRenderer.
"""
import math

import numpy as np

import view
from build_prism import V, TAU, mix
from shapes import GOLD, GOLD_DARK, GOLD_LIGHT, THREADS, WHITE, Crisp, voxels

# The game shades upright faces once more
LIFT = .14
SOFT = [("world_gate_natura_bloom", "blossoms")]
MIDDLE = V((0, 1.3, 0))
INNER, OUTER = 1.47, 2.0
# The rest of the ring is below the ground
FROM, TO = math.radians(-64), math.radians(244)
# The part of the time that the floor takes
FLOOR = .22
# Also in WorldGateRenderer
GEMS = [135, 45, 9, -27, 207, 171]


def polar(r, a, z=0.0):
    return MIDDLE + V((math.cos(a) * r, math.sin(a) * r, z))


def from_below(p):
    """How far around the ring something is: 0 where it leaves the ground on both sides, 1 at the top."""
    a = abs((math.atan2(p.y - MIDDLE.y, p.x) + math.pi / 2 + math.pi) % TAU - math.pi)
    return (a - math.radians(26)) / math.radians(154)


def on_ring(p):
    """The floor lights up first, from the middle out. A jewel comes as a whole."""
    r = math.hypot(p.x, p.y - MIDDLE.y)
    if p.y < .08 and not .84 < r / 1.735 < 1.16:
        return FLOOR * math.hypot(p.x, p.z) / 2.3
    jewels = [polar(1.735, math.radians(a)) for a in GEMS]
    close = min(jewels, key=lambda j: (V((p.x, p.y, 0)) - j).length)
    if abs(p.z) > .2 and (V((p.x, p.y, 0)) - close).length < .6:
        p = close
    return FLOOR + (1 - FLOOR) * from_below(p)


def in_order(part, key=from_below):
    """Sorts the faces, and notes for each when it appears, from 0 to 1."""
    when = [round(max(0, min(1, key(sum((part.v[j] for j in f), V()) / len(f)))), 3) for f in part.f]
    order = sorted(range(len(part.f)), key=lambda i: when[i])
    part.meta["times"] = [when[i] for i in order]
    part.f, part.c = [part.f[i] for i in order], [part.c[i] for i in order]
    return part


# ---------------------------------------------------------------- the ring
def ring(gold, enamel):
    """Two gold rims with a sunken band between them."""
    steps, shine = 76, GOLD_LIGHT
    rim = [(-.05, .10), (-.05, .17), (-.02, .2), (.045, .2), (.075, .17), (.075, .10)]
    for i in range(steps):
        a, b = FROM + (TO - FROM) * i / steps, FROM + (TO - FROM) * (i + 1) / steps
        middle = (a + b) / 2

        def strip(part, p, q, color, core):
            part.face([polar(p[0], a, p[1]), polar(p[0], b, p[1]), polar(q[0], b, q[1]), polar(q[0], a, q[1])], color, core)

        for r0, way in ((INNER, 1), (OUTER, -1)):
            core = polar(r0 + way * .02, middle)
            for f in (1, -1):
                line = [(r0 + way * r, f * z) for r, z in rim]
                for (p, q), color in zip(zip(line, line[1:]), (GOLD, shine, GOLD, shine, GOLD_DARK)):
                    strip(gold, p, q, color, core)
            strip(gold, (r0 - way * .05, .10), (r0 - way * .05, -.10), GOLD, core)
        for f in (1, -1):
            strip(enamel, (INNER + .06, f * .115), (OUTER - .06, f * .115), (92, 92, 92) if i % 2 else (84, 84, 84), polar(1.7, middle))


def weave(gold, light):
    """Two gold cords that cross over and under each other all the way round, with light in them."""
    half_turns, each = 22, 8
    n, r0 = half_turns * each, (INNER + OUTER) / 2
    width, reach = .052, .122
    for f in (1, -1):
        for cord in (0, 1):
            path = []
            for i in range(n + 1):
                t = math.pi * i / each + math.pi * cord
                path.append(polar(r0 + reach * math.sin(t), FROM + (TO - FROM) * i / n, f * (.15 + .028 * math.cos(t))))
            sides = []
            for i in range(n + 1):
                along = path[min(i + 1, n)] - path[max(i - 1, 0)]
                sides.append(V((-along.y, along.x, 0)).normalized())
            for i in range(n):
                core = (path[i] + path[i + 1]) / 2 - V((0, 0, f * .3))

                def strip(part, x0, z0, x1, z1, color):
                    part.face([path[i] + sides[i] * x0 + V((0, 0, f * z0)), path[i + 1] + sides[i + 1] * x0 + V((0, 0, f * z0)),
                               path[i + 1] + sides[i + 1] * x1 + V((0, 0, f * z1)), path[i] + sides[i] * x1 + V((0, 0, f * z1))], color, core)

                for e in (1, -1):
                    strip(gold, e * width, -.035, e * width, .012, GOLD_DARK)
                    strip(gold, e * width, .012, e * width * .36, .026, GOLD_LIGHT if e > 0 else GOLD)
                strip(light, -width * .36, .026, width * .36, .026, WHITE)
        # A bead of light in each eye of the weave
        for k in range(half_turns):
            light.gem(polar(r0, FROM + (TO - FROM) * (k + .5) / half_turns, f * .135), .034, .034, 4, WHITE)


def plate(part, a, corners, thick, at=1.735, bevel=.75):
    """A flat piece of gold across the ring with cut edges. Corners are outwards and sideways."""
    out, side = V((math.cos(a), math.sin(a), 0)), V((-math.sin(a), math.cos(a), 0))
    base, n = MIDDLE + out * at, len(corners)
    rim = [base + out * x + side * y for x, y in corners]
    for f in (1, -1):
        low, high = V((0, 0, f * (thick - .035))), V((0, 0, f * thick))
        table = [base + (p - base) * bevel + high for p in rim]
        for k in range(n):
            m = (k + 1) % n
            lit = (rim[k] + rim[m]) / 2 - base
            part.face([rim[k] + low, rim[m] + low, table[m], table[k]], GOLD_LIGHT if lit.y - lit.x * .3 > 0 else GOLD_DARK, base)
            part.face([rim[k], rim[m], rim[m] + low, rim[k] + low], GOLD, base)
            part.face([table[k], table[m], base + high], GOLD, base - high)


def jewel(gold, glow, shine, a, color):
    out = V((math.cos(a), math.sin(a), 0))
    # A star of two plates: a long one outwards, and a broad one across the ring
    plate(gold, a, [(0, .3), (.13, .13), (.36, .22), (.27, 0), (.36, -.22), (.13, -.13), (0, -.3), (-.25, -.12), (-.25, .12)], .215)
    plate(gold, a, [(.62, 0), (.2, .17), (-.27, .09), (-.27, -.09), (.2, -.17)], .245)
    for f in (1, -1):
        spot = MIDDLE + out * 1.735 + V((0, 0, f * .265))
        # A cut stone: a flat table in the middle, and facets around it
        side = V((-out.y, out.x, 0))
        points = [(out * math.cos(TAU * k / 8) * .19 + side * math.sin(TAU * k / 8) * .13) for k in range(8)]
        for k in range(8):
            p, q = points[k], points[(k + 1) % 8]
            table = V((0, 0, f * .085))
            tone = (mix(color, WHITE, .55), color, mix(color, (0, 0, 0), .22), mix(color, WHITE, .2))[(k // 2) % 4]
            glow.face([spot + p, spot + q, spot + q * .5 + table, spot + p * .5 + table], tone, spot - table)
            glow.face([spot + p * .5 + table, spot + q * .5 + table, spot + table], mix(color, WHITE, .7 if k in (0, 1, 2) else .4), spot - table)
            gold.face([spot + p * 1.16 - table * .3, spot + q * 1.16 - table * .3, spot + q * .98 + table * .25, spot + p * .98 + table * .25],
                      GOLD_LIGHT if k % 2 else GOLD, spot - table)
        for size, alpha in ((1.5, 46), (2.0, 26)):
            for k in range(8):
                shine.face([spot + points[k] * size + V((0, 0, f * .06)), spot + points[(k + 1) % 8] * size + V((0, 0, f * .06)), spot + V((0, 0, f * .1))],
                           [color + (0,), color + (0,), color + (alpha * 3,)], spot - V((0, 0, f)))


def scroll(gold, light, mirror, start, size, turns, bend):
    """A flat gold band that rolls up at its end."""
    n, points = 34, []
    for i in range(n + 1):
        t = i / n
        r = size * (1 - t) ** .8 + .012
        a = bend + turns * TAU * t
        points.append(V((math.cos(a) * r, math.sin(a) * r, 0)))
    shift = V(start) - points[0]
    points = [p + shift for p in points]
    for i in range(n):
        p, q = points[i], points[i + 1]
        w = [.05 * (1 - .55 * (i + e) / n) for e in (0, 1)]
        s = [V((-(points[min(i + e + 1, n)] - points[max(i + e - 1, 0)]).y, (points[min(i + e + 1, n)] - points[max(i + e - 1, 0)]).x, 0)).normalized() for e in (0, 1)]

        def put(part, x0, z0, x1, z1, color):
            quad = [p + s[0] * x0 * w[0] + V((0, 0, z0)), q + s[1] * x0 * w[1] + V((0, 0, z0)), q + s[1] * x1 * w[1] + V((0, 0, z1)), p + s[0] * x1 * w[0] + V((0, 0, z1))]
            part.face([V((c.x * mirror, c.y, c.z)) for c in quad], color, V((mirror * (p.x + q.x) / 2, (p.y + q.y) / 2, 0)))

        for e in (1, -1):
            put(gold, e, -.075, e, .075, GOLD_LIGHT if e > 0 else GOLD_DARK)
            for f in (1, -1):
                put(gold, e, f * .075, e * .4, f * .1, GOLD if e > 0 else GOLD_LIGHT)
        for f in (1, -1):
            put(light, .4, f * .1, -.4, f * .1, WHITE)


def crest(gold, light):
    """What holds the knot on top: a plate on the ring and scrolls to both sides."""
    top = MIDDLE.y + OUTER
    for mirror in (1, -1):
        scroll(gold, light, mirror, (.12, top - .0, 0), .27, 1.35, math.radians(200))
        scroll(gold, light, mirror, (.52, top - .1, 0), .18, 1.3, math.radians(190))
    plate(gold, math.pi / 2, [(.5, 0), (.34, .1), (.3, .3), (.1, .2), (-.22, .1), (-.28, 0), (-.22, -.1), (.1, -.2), (.3, -.3), (.34, -.1)], .235)


def floor(stone, gold, light):
    """A round of paving, low enough to walk over it, with a knot of light let into it."""
    high = .055
    rings = [(0, .62, 12), (.62, 1.22, 18), (1.3, 1.86, 24), (1.94, 2.3, 30)]
    tones = [(62, 64, 76), (72, 74, 88), (54, 56, 68), (80, 83, 97)]
    r = np.random.default_rng(3)

    def flat(rad, a, y=high):
        return V((math.cos(a) * rad, y, math.sin(a) * rad))

    for number, (r0, r1, n) in enumerate(rings):
        for k in range(n):
            a, b = TAU * k / n, TAU * (k + 1) / n
            gap0, gap1 = .016 / max(r0, .3), .016 / r1
            tone = tones[int(r.integers(4))]
            stone.face([flat(r0, a + gap0), flat(r1 - .012, a + gap1), flat(r1 - .012, b - gap1), flat(r0, b - gap0)], tone, V((0, -9, 0)))
    for k in range(48):
        a, b = TAU * k / 48, TAU * (k + 1) / 48
        stone.face([flat(0, a, high - .012), flat(2.3, a, high - .012), flat(2.3, b, high - .012)], (30, 31, 38), V((0, -9, 0)))
        stone.face([flat(2.3, a, 0), flat(2.3, b, 0), flat(2.3, b), flat(2.3, a)], (46, 48, 58), V((0, 0, 0)))
        for r0, r1 in ((1.215, 1.305), (1.855, 1.945)):
            gold.face([flat(r0, a, high + .006), flat(r1, a, high + .006), flat(r1, b, high + .006), flat(r0, b, high + .006)], GOLD if k % 4 else GOLD_LIGHT, V((0, -9, 0)))
        for r0, r1 in ((1.25, 1.27), (1.89, 1.91)):
            light.face([flat(r0, a, high + .012), flat(r1, a, high + .012), flat(r1, b, high + .012), flat(r0, b, high + .012)], WHITE, V((0, -9, 0)))
    # Signs in the outer ring, one for each sixth
    for k in range(24):
        a = TAU * (k + .5) / 24
        out, side = V((math.cos(a), 0, math.sin(a))), V((-math.sin(a), 0, math.cos(a)))
        spot = out * 1.58 + V((0, high + .008, 0))

        def line(p, q, w=.016):
            p, q = [spot + out * c[0] + side * c[1] for c in (p, q)]
            across = (q - p).normalized().cross(V((0, 1, 0))) * w
            light.face([p + across, q + across, q - across, p - across], WHITE, V((0, -9, 0)))
        for stroke in SIGNS[k % len(SIGNS)]:
            line(*stroke)


# Strokes, each from a point to another: outwards, sideways
SIGNS = [[((-.12, 0), (.12, 0)), ((.12, 0), (.03, .08)), ((.12, 0), (.03, -.08))], [((-.12, -.07), (.12, .07)), ((-.12, .07), (.12, -.07))],
         [((-.12, 0), (0, .08)), ((0, .08), (.12, 0)), ((.12, 0), (0, -.08)), ((0, -.08), (-.12, 0))], [((-.12, -.06), (.12, -.06)), ((.12, -.06), (0, .07)), ((0, .07), (-.12, .07))],
         [((-.12, 0), (.12, 0)), ((0, -.08), (0, .08))], [((-.12, .06), (.0, -.06)), ((0, -.06), (.12, .06))]]


def build_frame():
    gold, enamel, stone = Crisp("gold", "solid", lift=LIFT), Crisp("enamel", "solid", lift=LIFT, tinted=True), Crisp("floor", "solid", lift=LIFT)
    light, gems, shine = Crisp("light", "glow", tinted=True, pulse=True), Crisp("gems", "glow"), Crisp("shine", "translucent")
    floor(stone, gold, light)
    ring(gold, enamel)
    weave(gold, light)
    for a, color in zip(GEMS, THREADS):
        jewel(gold, gems, shine, math.radians(a), color)
    crest(gold, light)

    return [in_order(p, on_ring) for p in (gold, enamel, stone, light, gems, shine)]


def build_halo():
    """Two broken circles of light that turn against each other behind the ring."""
    outer, inner = Crisp("outer", "glow", tinted=True, spin=(0, 0, 7), pivot=tuple(MIDDLE)), Crisp("inner", "glow", tinted=True, spin=(0, 0, -11), pivot=tuple(MIDDLE))

    def arc(part, r, a, b, w, color=WHITE):
        n = max(2, round(abs(b - a) * 14))
        for i in range(n):
            p, q = a + (b - a) * i / n, a + (b - a) * (i + 1) / n
            for f in (1, -1):
                part.face([polar(r - w, p), polar(r + w, p), polar(r + w, q), polar(r - w, q)], color, V((0, 0, -9 * f)))

    for k in range(6):
        a = TAU * k / 6
        arc(outer, 2.62, a + .1, a + TAU / 6 - .1, .014)
        arc(outer, 2.55, a + .3, a + TAU / 6 - .3, .008)
        outer.gem(polar(2.62, a), .075, .045, 4, WHITE)
        for j in range(5):
            b = a + .34 + j * .09
            for f in (1, -1):
                outer.face([polar(2.655, b), polar(2.655, b + .012), polar(2.72, b + .012), polar(2.72, b)], WHITE, V((0, 0, -9 * f)))
    for k in range(9):
        a = TAU * k / 9
        arc(inner, 2.32, a, a + TAU / 9 * .62, .012)
        inner.gem(polar(2.32, a + TAU / 9 * .81), .03, .03, 4, WHITE)
    return [outer, inner]


# ---------------------------------------------------------------- Natura
SIZE = .1
BARK = [(236, 218, 184), (222, 200, 162), (206, 182, 142), (244, 230, 204)]
PINKS = [(226, 104, 182), (246, 136, 204), (255, 166, 220), (255, 196, 234), (255, 226, 246)]
GRASS = [(104, 190, 72), (126, 208, 84), (88, 170, 62)]
STRATA = [[(140, 98, 62), (124, 86, 54)], [(134, 134, 142), (118, 118, 126)], [(168, 104, 76), (150, 92, 68)], [(226, 226, 232), (206, 206, 214)], [(62, 62, 74), (76, 76, 90)], [(196, 64, 52), (176, 50, 44)]]


def cell(p):
    return tuple(round(c / SIZE) for c in p)


def ball(blocks, centre, radius, color, keep=None, flat=1.0):
    """Fills a round place, or a flat one. color(cell) gives the colour, unless something is there already."""
    reach = int(radius / SIZE) + 1
    c = cell(centre)
    for x in range(-reach, reach + 1):
        for y in range(-reach, reach + 1):
            for z in range(-reach, reach + 1):
                p = (c[0] + x, c[1] + y, c[2] + z)
                away = V(p) * SIZE - V(centre)
                if math.hypot(away.x, away.y / flat, away.z) <= radius and p not in blocks and (keep is None or keep(p)):
                    blocks[p] = color(p)


def above_ground(p):
    return p[1] >= 0


def outside_way(p):
    """Nothing grows in the opening, or over the gold."""
    x, y, z = (c * SIZE for c in p)
    r = math.hypot(x, y - MIDDLE.y)
    return p[1] >= 0 and not (r < OUTER + .08 and abs(z) < .3) and not r < INNER - .12


def limb(blocks, points, radii, r):
    """Wood along a smooth line through these points."""
    points = [V(p) for p in points]
    n = 26 * (len(points) - 1)
    for i in range(n + 1):
        t = i / n * (len(points) - 1)
        k = min(int(t), len(points) - 2)
        u, p = t - k, [points[max(k - 1, 0)], points[k], points[k + 1], points[min(k + 2, len(points) - 1)]]
        at = (p[1] * 2 + (p[2] - p[0]) * u + (p[0] * 2 - p[1] * 5 + p[2] * 4 - p[3]) * u * u + (p[1] * 3 - p[0] - p[2] * 3 + p[3]) * u ** 3) / 2
        rad = radii[k] + (radii[k + 1] - radii[k]) * u
        ball(blocks, at, max(rad, .055), lambda c: BARK[(c[0] * 3 + c[2] * 5 + (c[1] + c[0]) // 5) % 4], above_ground)


def build_natura():
    r = np.random.default_rng(21)
    wood, land, leaves, bloom = {}, {}, {}, {}
    out = lambda rad, deg, z=0.0: polar(rad, math.radians(deg), z)
    # The tree climbs the left side, once around the ring's edge, and reaches over the top
    limb(wood, [(-2.3, -.05, -.1), (-2.33, .5, -.08), out(2.33, 190, .1), out(2.36, 170, .16), out(2.34, 150, 0), out(2.45, 130, -.12), out(2.65, 112, -.16), out(2.8, 97, -.25)],
         [.36, .27, .25, .23, .2, .17, .14, .1], r)
    limb(wood, [out(2.34, 152, 0), out(2.75, 148, .2), out(3.2, 143, .3)], [.15, .11, .07], r)
    limb(wood, [out(2.4, 135, -.1), out(2.8, 128, -.3), out(3.2, 122, -.3)], [.14, .1, .06], r)
    limb(wood, [out(2.75, 98, -.25), out(2.85, 80, -.3), out(2.6, 64, -.12), out(2.45, 50, 0)], [.1, .1, .08, .06], r)
    for points in ([(-2.25, .3, .1), (-2.0, .12, .5), (-1.75, .02, .85)], [(-2.3, .3, .1), (-2.45, .12, .55), (-2.35, 0, .95)], [(-2.3, .3, -.2), (-2.05, .1, -.6), (-1.8, 0, -.9)],
                   [(-2.35, .25, -.2), (-2.5, .1, -.5), (-2.4, 0, -.95)], [(-2.4, .3, 0), (-2.62, .12, .1), (-2.8, 0, .2)]):
        limb(wood, points, [.17, .11, .06], r)

    # A piece of the island on the other side, torn out with its layers
    for x in range(15, 29):
        for z in range(-9, 10):
            d = math.hypot((x - 22.5) / 6, z / 8.5)
            high = round(4.6 * max(0, 1 - d ** 1.6) + r.uniform(-.35, .35))
            for y in range(high):
                p = (x, y, z)
                if d < 1 and p not in wood and outside_way(p):
                    tones = GRASS if y == high - 1 else STRATA[0] if y == high - 2 else STRATA[1]
                    land[p] = tones[int(r.integers(len(tones)))]
    tops = [p for p in land if (p[0], p[1] + 1, p[2]) not in land]
    for i in r.permutation(len(tops))[:13]:
        x, y, z = tops[i]
        tone = [(255, 236, 120), (255, 255, 255), (255, 150, 204), (150, 200, 255)][int(r.integers(4))]
        land[x, y + 1, z] = (78, 156, 58)
        land[x, y + 2, z] = tone
    # A vine up that side
    for i in range(150):
        t = i / 149
        a = -22 + 72 * t
        p = out(OUTER + .12 + .05 * math.sin(t * 19), a, .2 * math.sin(t * 13))
        leaves[cell(p)] = [(70, 150, 56), (92, 178, 66)][i // 3 % 2]
        if i % 13 == 5:
            for q in ((1, 0, 0), (0, 1, 0), (0, 0, 1 if i % 2 else -1)):
                c = cell(p)
                bloom[c[0] + q[0], c[1] + q[1], c[2] + q[2]] = PINKS[2 + (i + q[1]) % 3]

    # The crown: round clouds of blossom, dark below and light on top
    clouds = [(-2.55, 3.35, .3, .7), (-2.15, 3.75, -.35, .8), (-1.45, 4.25, -.15, .78), (-2.9, 2.95, -.05, .4), (-1.75, 3.55, .45, .42), (-.75, 4.55, -.4, .55),
              (.55, 4.4, -.42, .5), (1.2, 4.0, -.2, .6), (1.75, 3.55, .1, .5), (2.05, 3.1, -.1, .3)]
    flat = .52
    for x, y, z, size in clouds:
        centre = V((x, y, z))

        def tone(c, centre=centre, size=size):
            level = (c[1] * SIZE - centre.y) / size / flat * 1.7 + 2.3 + r.uniform(-.7, .7)
            return PINKS[max(0, min(4, round(level)))]

        cloud = {}
        ball(cloud, centre, size, tone, flat=flat)
        for p, color in cloud.items():
            away = V(p) * SIZE - centre
            if p not in wood and outside_way(p) and (math.hypot(away.x, away.y / flat, away.z) / size < .8 or r.random() < .7):
                bloom[p] = color
    # Blossoms that hang down from it
    low = {}
    for x, y, z in bloom:
        low[x, z] = min(y, low.get((x, z), 999))
    hanging = [(p, y) for p, y in low.items() if y > 22]
    for i in r.permutation(len(hanging))[:34]:
        (x, z), y = hanging[i]
        for k in range(int(r.integers(2, 8))):
            p = (x, y - 1 - k, z)
            if not outside_way(p) or p in wood:
                break
            bloom[p] = PINKS[min(4, 1 + k // 2)]
    for p in [p for p in leaves if p in bloom or p in land or p in wood]:
        del leaves[p]

    parts = Crisp("wood", "solid", lift=LIFT), Crisp("land", "solid", lift=LIFT), Crisp("vine", "solid", lift=LIFT), Crisp("blossoms", "solid", lift=LIFT)
    for part, blocks in zip(parts, (wood, land, leaves, bloom)):
        voxels(part, blocks, SIZE, (0, SIZE * .5, 0))
        in_order(part)
    return parts[:3], parts[3:]


def build_islets():
    """Small pieces of Natura that float beside the gate, each turning on its own."""
    r = np.random.default_rng(12)
    parts = []
    for n, (x, y, z, wide, speed) in enumerate(((2.62, 2.75, .25, 3.2, 16), (2.95, 1.75, -.3, 2.1, -22), (-2.95, 1.9, .35, 1.8, 20))):
        part, blocks, size = Crisp(f"islet_{n}", "solid", lift=LIFT, spin=(0, speed, 0), pivot=(x, y, z)), {}, .075
        for down in range(6):
            for i in range(-4, 5):
                for j in range(-4, 5):
                    if math.hypot(i, j) <= wide * (1 - (down / 6) ** 1.3) + r.uniform(-.3, .2):
                        tones = GRASS if down == 0 else STRATA[down - 1]
                        blocks[i, -down, j] = tones[int(r.integers(len(tones)))]
        if n < 2:
            for k in range(1, 4 - n):
                blocks[0, k, 0] = BARK[k % 3]
            for i in range(-2, 3):
                for k in range(0, 3):
                    for j in range(-2, 3):
                        if i * i + j * j + (k - .6) ** 2 * 1.6 <= 5.2 - n * 2:
                            blocks[i, 3 - n + k, j] = PINKS[1 + min(3, k + int(r.integers(2)))]
        voxels(part, blocks, size, (x, y, z))
        parts.append(part)
    return parts


def build():
    grown, crown = build_natura()
    return {"world_gate": build_frame(), "world_gate_halo": build_halo(), "world_gate_natura": list(grown), "world_gate_natura_bloom": list(crown) + build_islets(),
            "world_view_natura": view.build(MIDDLE.y, INNER + .03)}
