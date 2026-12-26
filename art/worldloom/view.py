"""What lies behind the gate to Natura: a meadow with a path, a bridge, and the island of the World Tree.

It is a real landscape of small blocks. GateView draws it behind the gate as through a window, so the near things move
past the far ones when the player walks around. x is to the right, y up, and the gate stands at z = 0 with everything
behind it at negative z. All light is baked into the colours: sun, shade in corners, lanterns, and haze far away.

Whatever can't be seen through the gate from anywhere in front of it is left out, see seen().
"""
import math

import numpy as np
from PIL import Image, ImageDraw

from build_prism import V, mix
from shapes import Crisp

NEAR, FAR = .2, .5
SCALE = .62
SUN = V((-.5, .75, .55)).normalized()
HAZE, DEEP = (255, 196, 186), (196, 150, 214)

GRASS = [(92, 164, 78), (98, 172, 82), (86, 156, 74), (106, 180, 86)]
STONE = [(214, 204, 192), (200, 190, 182), (224, 214, 200), (188, 180, 176)]
EARTH = [(142, 100, 66), (126, 88, 58)]
ROCK = [(134, 134, 146), (118, 118, 132), (150, 150, 160)]
STRATA = [EARTH, ROCK, [(172, 108, 80), (154, 94, 70)], [(226, 226, 234), (208, 208, 220)], [(74, 74, 90), (88, 88, 106)], [(196, 70, 58), (176, 56, 50)]]
WOOD = [(122, 82, 50), (106, 70, 42), (138, 96, 60)]
DARK = [(74, 50, 36), (62, 42, 30)]
BARK = [(240, 224, 192), (226, 206, 170), (210, 188, 150), (248, 236, 212)]
PINK = [(214, 92, 168), (240, 128, 198), (255, 160, 216), (255, 192, 232), (255, 224, 244)]
PINE = [(46, 112, 72), (56, 128, 80), (38, 96, 64)]
FLOWERS = [(255, 236, 110), (255, 255, 255), (255, 140, 204), (150, 190, 255), (255, 120, 96)]
LAMP, WINDOW = (255, 226, 130), (255, 206, 110)


class Grid:
    """Small blocks of one size."""
    def __init__(self, size):
        self.size, self.blocks, self.glow = size, {}, set()

    def cell(self, x, y, z):
        return math.floor(x / self.size), math.floor(y / self.size), math.floor(z / self.size)

    def put(self, p, color, glow=False, over=True):
        if over or p not in self.blocks:
            self.blocks[p] = color
            if glow:
                self.glow.add(p)

    def ball(self, centre, radius, color, flat=1.0, rough=0.0, r=None, over=False):
        c, n = self.cell(*centre), int(radius / self.size) + 2
        for i in range(-n, n + 1):
            for j in range(-n, n + 1):
                for k in range(-n, n + 1):
                    p = (c[0] + i, c[1] + j, c[2] + k)
                    d = [(p[a] + .5) * self.size - centre[a] for a in range(3)]
                    away = math.hypot(d[0], d[1] / flat, d[2]) / radius
                    if away <= 1 and (away < .8 or not rough or r.random() > rough):
                        self.put(p, color(p, d), over=over)

    def crown(self, centre, radius, r, flat=.6):
        self.ball(centre, radius, lambda p, d: PINK[max(0, min(4, round(d[1] / radius / flat * 1.7 + 2.3 + r.uniform(-.7, .7))))], flat, .3, r)

    def limb(self, points, radii, colors=BARK):
        points = [V(p) for p in points]
        for i in range(len(points) - 1):
            steps = max(2, int((points[i + 1] - points[i]).length / self.size * 2))
            for s in range(steps + 1):
                t = s / steps
                self.ball(points[i].lerp(points[i + 1], t), max(self.size * .55, radii[i] + (radii[i + 1] - radii[i]) * t),
                          lambda p, d: colors[(p[0] * 3 + p[2] * 5 + (p[1] + p[0]) // 5) % len(colors)], over=True)

    def bake(self, part, lights=()):
        """The visible sides, with their light."""
        blocks, size = self.blocks, self.size
        full = blocks.keys()
        for p, color in blocks.items():
            for axis in range(3):
                for sign in (1, -1):
                    if axis == 2 and sign < 0:
                        continue  # nobody is behind the landscape
                    n = [0, 0, 0]
                    n[axis] = sign
                    if (p[0] + n[0], p[1] + n[1], p[2] + n[2]) in full:
                        continue
                    a, b = (axis + 1) % 3, (axis + 2) % 3
                    middle = V([(c + .5) * size for c in p]) + V(n) * size / 2
                    if axis == 1 and sign < 0 and middle.y < .5:
                        continue
                    lit = max(0, V(n).dot(SUN))
                    if lit > 0:
                        # Is anything between it and the sun?
                        for step in range(1, 16):
                            q = middle + SUN * size * (step * .9 + .3)
                            if self.cell(*q) in full:
                                lit *= .12
                                break
                    corners, colors = [], []
                    for i, j in ((1, 1), (-1, 1), (-1, -1), (1, -1)):
                        at = list(n)
                        at[a] += i
                        one = tuple(p[k] + at[k] for k in range(3))
                        at = list(n)
                        at[b] += j
                        two = tuple(p[k] + at[k] for k in range(3))
                        at[a] += i
                        both = tuple(p[k] + at[k] for k in range(3))
                        closed = 3 if one in full and two in full else (one in full) + (two in full) + (both in full)
                        off = [0, 0, 0]
                        off[a], off[b] = i, j
                        corner = middle + V(off) * size / 2
                        corners.append(corner)
                        colors.append(light(color, corner, n, lit, 1 - closed * .15, p in self.glow, lights))
                    part.face(corners, colors, middle - V(n))


def light(color, at, n, sun, open_, glows, lights):
    if glows:
        return color
    sky = .68 + .08 * n[1]
    warm = [sky * .98 + sun * .62, sky * .96 + sun * .56, sky * 1.12 + sun * .42]
    for where, reach in lights:
        d = (at - V(where)).length / reach
        if d < 1:
            k = (1 - d) ** 2 * .9
            warm = [warm[0] + k, warm[1] + k * .72, warm[2] + k * .3]
    c = [color[i] * warm[i] * open_ for i in range(3)]
    away = max(0, -at.z - 6)
    fog = 1 - math.exp(-away / 95)
    low = max(0, min(.85, (-at.y - 1.5) / 11))
    return tuple(max(0, min(255, x)) for x in mix(mix(c, HAZE, fog), DEEP, low))


def smooth(t):
    t = max(0, min(1, t))
    return t * t * (3 - 2 * t)


# ---------------------------------------------------------------- the meadow behind the threshold
EDGE = -10.0


def path_x(z):
    return .85 * math.sin(z * .42)


def meadow(r):
    g, lights = Grid(NEAR), []
    waves = r.uniform(0, 6.28, 6)

    def ground(x, z):
        side = abs(x - path_x(z) * .6)
        return .85 * smooth((side - 2.2) / 4) + .12 * math.sin(x * 1.3 + waves[0]) * math.sin(z * 1.1 + waves[1]) * smooth((side - 1) / 2)

    def edge(x):
        return EDGE + .5 * math.sin(x * 1.1 + waves[2]) + .3 * math.sin(x * 2.7 + waves[3]) + (abs(x) / 9) ** 2 * 2.5

    top = {}
    for i in range(-52, 52):
        for k in range(-56, 0):
            x, z = (i + .5) * NEAR, (k + .5) * NEAR
            if z < edge(x):
                continue
            off = abs(x - path_x(z))
            high = math.floor((ground(x, z) + .05) / NEAR + .5) - 1
            on_path = off < .62 + .12 * math.sin(z * 5) + .06 * math.sin(z * 11 + x * 7)
            if on_path:
                high = -1
            patch = math.sin(x * .9 + waves[4]) + math.sin(z * .8 + waves[5]) + r.uniform(-.8, .8)
            color = STONE[int(r.integers(4))] if on_path else GRASS[max(0, min(3, int(patch + 1.5)))]
            if on_path and r.random() < .12:
                color = (140, 170, 110)
            g.put((i, high, k), color)
            for down in range(1, 4 + int(3 * smooth((edge(x) + 1.2 - z) / 1.2))):
                g.put((i, high - down, k), (EARTH if down < 3 else ROCK)[int(r.integers(2))])
            top[i, k] = high
            if not on_path and off > .8 and z < -.7:
                dice = r.random()
                if dice < .03:
                    g.put((i, high + 1, k), GRASS[int(r.integers(1, 4))])
                    if dice < .008:
                        g.put((i, high + 2, k), GRASS[3])
                elif dice < .3 and math.sin(x * 1.7 + waves[2]) * math.sin(z * 1.4 + waves[3]) > .62:
                    g.put((i, high + 1, k), (74, 156, 58))
                    g.put((i, high + 2, k), FLOWERS[int(x + 9) % 5])

    def stand(x, z):
        i, _, k = g.cell(x, 0, z)
        return (top.get((i, k), 0) + 1) * NEAR

    for x, z in ((path_x(-4.4) + 1.5, -4.4), (path_x(-6.8) - 1.2, -6.8), (path_x(-9.3) + 1.0, -9.3), (path_x(-9.3) - 1.0, -9.3)):
        i, y, k = g.cell(x, stand(x, z) + .01, z)
        for h in range(7):
            g.put((i, y + h, k), DARK[h % 2])
        for h in (7, 8):
            g.put((i, y + h, k), LAMP, True)
        g.put((i, y + 9, k), DARK[0])
        lights.append((((i + .5) * NEAR, (y + 7.6) * NEAR, (k + .5) * NEAR), 2.6))

    # Cherry trees that frame the way
    for x, z, high, size in ((-3.3, -5.2, 2.0, 1.25), (4.4, -7.4, 2.4, 1.5), (-5.8, -8.6, 2.2, 1.3)):
        y = stand(x, z)
        lean = .35 if x < 0 else -.4
        g.limb([(x, y, z), (x + lean * .4, y + high * .5, z), (x + lean, y + high, z)], [.24, .18, .13], WOOD)
        g.crown((x + lean, y + high + .35, z), size, r)
        g.crown((x + lean * 2.6, y + high - .1, z + .4), size * .62, r)
        g.crown((x - lean * 1.6, y + high + .05, z - .3), size * .6, r)
        for _ in range(26):
            a, b = r.uniform(-1.6, 1.6, 2)
            c = g.cell(x + a, stand(x + a, z + b) + .01, z + b)
            if (c[0], c[1] - 1, c[2]) in g.blocks and abs(x + a - path_x(z + b)) > .7:
                g.put((c[0], c[1] - 1, c[2]), PINK[int(r.integers(2, 5))])
    for x, z, size in ((2.5, -3.6, .42), (2.95, -3.2, .28), (-2.3, -7.4, .4)):
        g.ball((x, stand(x, z), z), size, lambda p, d: ROCK[(p[0] + p[1] * 2 + p[2]) % 3], .8, over=True)

    # At the sides, for who looks in at an angle: pines and great toadstools that glow a little
    for x, z, high in ((7.6, -5.4, 11), (6.3, -6.6, 8), (-7.4, -5.6, 11), (-6.0, -4.3, 7), (8.6, -8.4, 12), (-8.8, -8.0, 13)):
        i, y, k = g.cell(x, stand(x, z) + .01, z)
        for h in range(-1, 3):
            g.put((i, y + h, k), DARK[0])
        for h in range(high):
            out = (high - h) / high * (2.6 if h % 3 == 0 else 2.0 if h % 3 == 1 else 1.3) * (high / 9)
            for a in range(-4, 5):
                for b in range(-4, 5):
                    if math.hypot(a, b) <= out:
                        g.put((i + a, y + 2 + h, k + b), PINE[(a + b + h) % 3] if h % 3 else (92, 168, 104))
    for x, z, high, wide, cap in ((5.0, -4.4, 6, 3, (236, 84, 78)), (5.9, -3.7, 3, 2, (236, 84, 78)), (-4.7, -3.0, 5, 3, (96, 132, 232)), (-5.4, -2.3, 3, 2, (150, 110, 236))):
        i, y, k = g.cell(x, stand(x, z) + .01, z)
        for h in range(high):
            g.put((i, y + h, k), (246, 232, 208))
        for h in range(3):
            out = wide - (h * h + 1) // 2
            for a in range(-out, out + 1):
                for b in range(-out, out + 1):
                    if out >= 0 and abs(a) + abs(b) < 2 * out + (out == 0):
                        dot = (a * 2 + b * 3 + h) % 7 == 0
                        g.put((i + a, y + high + h, k + b), (255, 250, 236) if dot else cap, dot)
        lights.append((((i + .5) * NEAR, (y + high - 1) * NEAR, (k + .5) * NEAR), 1.6))

    # The bridge
    for k in range(-85, -48):
        z = (k + .5) * NEAR
        t = (z - EDGE) / -7.0
        y = math.floor((.7 * math.sin(math.pi * max(0, min(1, t))) + .02) / NEAR)
        c = path_x(EDGE) * (1 - smooth(t)) + .7 * smooth(t)
        for i in range(-3, 4):
            g.put((round(c / NEAR) + i, y, k), WOOD[k % 3])
        for i in (-4, 4):
            post = k % 6 == 0
            for h in range(4 if post else 1):
                g.put((round(c / NEAR) + i, y + h, k), DARK[h % 2])
            g.put((round(c / NEAR) + i, y + 3 - (0 if k % 6 in (0, 1, 5) else 1), k), WOOD[2])
    return g, lights


# ---------------------------------------------------------------- the island of the World Tree
def island(r):
    g, lights = Grid(FAR), []
    middle = (.8, -28.5)
    wide = lambda a: 11.5 + 1.2 * math.sin(3 * a + 1) + .8 * math.sin(5 * a)

    def ground(x, z):
        hill = 3.4 * math.exp(-((x + 7.5) ** 2 + (z + 30) ** 2) / 14) + 2.4 * math.exp(-((x - 9) ** 2 + (z + 32) ** 2) / 16)
        return .3 + hill + .25 * math.sin(x * .8) * math.sin(z * .7)

    stream = lambda z: -5.6 + .7 * math.sin(z * .5)
    top = {}
    for i in range(-28, 32):
        for k in range(-84, -30):
            x, z = (i + .5) * FAR, (k + .5) * FAR
            dx, dz = x - middle[0], (z - middle[1]) * 1.15
            far, limit = math.hypot(dx, dz), wide(math.atan2(dz, dx))
            if far > limit:
                continue
            high = math.floor(ground(x, z) / FAR)
            water = abs(x - stream(z)) < .7 and z > -29
            way = abs(x - (.7 + .5 * math.sin((z + 17) * .5))) < .75 and z > -26.5
            if water:
                high = min(high, 0)
            color = (96, 190, 236) if water else STONE[int(r.integers(4))] if way else GRASS[int(r.integers(4))]
            g.put((i, high, k), color)
            top[i, k] = high
            depth = int((1 - (far / limit) ** 2.2) * 17 + 2 + r.uniform(-1, 1))
            for down in range(1, depth):
                g.put((i, high - down, k), STRATA[min(5, (down - 1) // 3)][int(r.integers(2))])
            if not water and not way and r.random() < .06:
                g.put((i, high + 1, k), FLOWERS[int(r.integers(5))] if r.random() < .6 else GRASS[3])

    def stand(x, z):
        i, _, k = g.cell(x, 0, z)
        return (top.get((i, k), 0) + 1) * FAR

    # The World Tree, with a door of light at the end of the path
    x, z = .9, -29.0
    g.limb([(x, 0, z), (x + .2, 2.5, z), (x - .1, 5, z), (x + .1, 7.6, z)], [2.0, 1.5, 1.25, 1.0])
    for a in range(9):
        t = a / 9 * math.tau + .3
        if abs(math.sin(t) - 1) > .15:
            g.limb([(x + math.cos(t) * 1.2, 1.6, z + math.sin(t) * 1.2), (x + math.cos(t) * 2.6, .9, z + math.sin(t) * 2.6), (x + math.cos(t) * 3.8, .3, z + math.sin(t) * 3.8)], [.8, .5, .3])
    for dx, dy, dz in ((-4.2, 8.4, .6), (4.4, 8.8, .2), (-2.2, 10, -1.5), (2.4, 10.4, 1), (0, 7.6, 3)):
        g.limb([(x, 6, z), (x + dx * .5, dy - 1.2, z + dz * .5), (x + dx, dy, z + dz)], [.8, .5, .35])
    for dx, y, dz, size in ((-4.6, 8.9, .6, 2.9), (4.8, 9.1, .2, 3.0), (-2.2, 10.7, -1.2, 3.1), (2.4, 11, .8, 3.0), (0, 9.4, 2.6, 2.6), (-7, 7.9, .4, 1.8), (7.3, 7.9, .6, 1.9), (.2, 12.2, -.4, 2.4)):
        g.crown((x + dx, y, z + dz), size, r, .55)
    low = {}
    for i, j, k in [p for p, c in g.blocks.items() if c in PINK]:
        low[i, k] = min(j, low.get((i, k), 99))
    hang = list(low.items())
    for n in r.permutation(len(hang))[:60]:
        (i, k), j = hang[n]
        for d in range(1, int(r.integers(2, 6))):
            g.put((i, j - d, k), PINK[min(4, 1 + d // 2)], over=False)
    for i in range(-1, 3):
        for h in range(0, 5 - (i in (-1, 2)) * 2):
            for k in range(3, 5):
                c = g.cell(x, 0, z)
                g.put((c[0] + i, 1 + h, c[2] + k), LAMP, True)
    lights.append(((x, 1.6, z + 3), 6))

    for hx, hz, roof in ((6.4, -22.6, (206, 74, 70)), (-2.6, -21.6, (84, 116, 196)), (9.2, -26, (226, 150, 66))):
        i, y, k = g.cell(hx, stand(hx, hz) + .01, hz)
        for a in range(-2, 3):
            for b in range(-2, 2):
                for h in range(-1, 3):
                    g.put((i + a, y + h, k + b), DARK[0] if abs(a) == 2 and b in (-2, 1) else (238, 222, 192))
        g.put((i - 1, y + 1, k + 1), WINDOW, True)
        g.put((i + 1, y + 1, k + 1), WINDOW, True)
        for h in (0, 1):
            g.put((i, y + h, k + 1), WOOD[1])
        for h in range(4):
            for a in range(-3 + h, 4 - h):
                for b in range(-3, 3):
                    g.put((i + a, y + 3 + h, k + b), mix(roof, (0, 0, 0), .12 * ((a + h + b) % 2)))
        lights.append(((hx, stand(hx, hz) + .6, hz + 1.4), 2.6))
    for px, pz, high in ((-8.2, -25, 5), (-9.4, -27.5, 6), (-4.4, -25.6, 4), (10.4, -23.4, 5), (4.0, -24.6, 4), (11, -29, 6), (-7.4, -21.8, 4), (8.4, -29.5, 6)):
        i, y, k = g.cell(px, stand(px, pz) + .01, pz)
        g.put((i, y, k), DARK[0])
        for h in range(high):
            wide_ = max(0, (high - h) // 2) if h % 2 == 0 else max(0, (high - h) // 2 - 1)
            for a in range(-wide_, wide_ + 1):
                for b in range(-wide_, wide_ + 1):
                    if abs(a) + abs(b) <= wide_ + (wide_ > 1):
                        g.put((i + a, y + 1 + h, k + b), PINE[(a + b + h) % 3])
    return g, lights


def islet(r, x, y, z, wide, tree):
    g = Grid(FAR if z < -18 else .3)
    s = g.size
    c = g.cell(x, y, z)
    n = int(wide / s)
    for down in range(n * 2):
        for a in range(-n - 1, n + 2):
            for b in range(-n - 1, n + 2):
                if math.hypot(a, b) <= n * (1 - (down / (n * 2)) ** 1.2) + r.uniform(-.4, .3):
                    g.put((c[0] + a, c[1] - down, c[2] + b), GRASS[int(r.integers(4))] if down == 0 else STRATA[min(5, down * 5 // (n * 2))][int(r.integers(2))])
    if tree:
        g.limb([(x, y, z), (x + s * .5, y + wide * 1.1, z)], [s * .6, s * .5], BARK)
        g.crown((x + s * .5, y + wide * 1.35, z), wide * .85, r)
    else:
        for h in range(5):
            w = (5 - h) // 2
            for a in range(-w, w + 1):
                for b in range(-w, w + 1):
                    if abs(a) + abs(b) <= w:
                        g.put((c[0] + a, c[1] + 2 + h, c[2] + b), PINE[(a + b + h) % 3])
    return g


ISLETS = [(-9.5, 3.2, -19, 1.9, True), (11.5, 5.2, -24, 2.3, True), (-16, 7.5, -36, 3, False), (18, 2.5, -38, 3.2, True), (5.6, 1.7, -13, .95, True), (-5.6, .4, -14.5, .9, False),
          (-24, 2, -44, 3.4, True), (25, 9, -46, 3, False)]


def waterfall(x, y, z, wide):
    """Water that runs over the front edge of an islet and turns to mist. The game lets light run down it."""
    part = Crisp(f"fall_{x}", "glow", pulse=True, pivot=(x, y, z))
    front, step, times = z + wide * .8, .25, []
    for k in range(3):
        left = x + (k - 1.5) * .3
        for i in range(44):
            t = i / 44
            high, low = y + .5 - i * step, y + .5 - (i + 1) * step
            color = mix((120, 206, 250), (226, 196, 232), t)
            part.face([(left, low, front), (left + .3, low, front), (left + .3, high, front), (left, high, front)], mix(color, (255, 255, 255), .16 * ((i + k) % 2)), (x, y, z - 9))
            times.append(round(t * .9 + k * .04, 3))
    part.meta["times"] = times
    return part


FALLS = (0, 1, 6)


# ---------------------------------------------------------------- only what can be seen
def seen(parts, middle_y, radius):
    """Draws the numbers of all faces from many places in front of the gate, and keeps the ones that show up."""
    faces = [(p, i) for p in parts for i in range(len(p.f))]
    points = np.array([[tuple(p.v[j]) for j in p.f[i]] for p, i in faces])
    normal = np.cross(points[:, 2] - points[:, 0], points[:, 3] - points[:, 1])
    found, size = np.zeros(len(faces), bool), 620
    # The islands bob, so they are also drawn a little higher and lower
    drift = np.array([p.meta["name"] != "land" for p, _ in faces])
    spots = [(x, y, z) for z in (.75, 1.5, 3, 5, 9) for x in (-1.6, -.8, 0, .8, 1.6) for y in (1.62, 2.6 if z > 2 else .9)]
    for n, (x, y, z) in enumerate(spots):
        eye = np.array([x * z * .75, y, z])
        p = points + np.array([0, (-.2, .2, 0)[n % 3], 0]) * drift[:, None, None]
        t = z / (z - p[..., 2])
        flat = eye[:2] + (p[..., :2] - eye[:2]) * t[..., None]
        ahead = ((p[:, 0] - eye) * normal).sum(-1) < 0
        near = (np.abs(flat[..., 0]).min(-1) < radius + .3) & (flat[..., 1].min(-1) < middle_y + radius) & (flat[..., 1].max(-1) > 0)
        pick = np.where(ahead & near)[0]
        pick = pick[np.argsort(np.linalg.norm(p[pick].mean(1) - eye, axis=-1))[::-1]]
        image = Image.new("I", (size, size))
        draw = ImageDraw.Draw(image)
        pixels = np.stack([(flat[..., 0] / radius / 2 + .5) * size, (.5 - (flat[..., 1] - middle_y) / radius / 2) * size], -1)
        for i in pick:
            draw.polygon([tuple(c) for c in pixels[i]], fill=int(i) + 1)
        ids = np.unique(np.asarray(image))
        found[ids[ids > 0] - 1] = True
    for p in parts:
        keep = [k for k, (q, _) in enumerate(faces) if q is p]
        keep = [faces[k][1] for k in keep if found[k]]
        p.f, p.c = [p.f[i] for i in keep], [p.c[i] for i in keep]
        if "times" in p.meta:
            p.meta["times"] = [p.meta["times"][i] for i in keep]
    return parts


def build(middle_y, radius):
    r = np.random.default_rng(17)
    land = Crisp("land", "glow")
    near, lights = meadow(r)
    near.bake(land, lights)
    far, lights = island(r)
    first = len(land.v)
    far.bake(land, lights)
    # Small enough that the whole tree can be seen from a few steps in front of the gate
    for v in land.v[first:]:
        v.x, v.y, v.z = .8 + (v.x - .8) * SCALE, v.y * SCALE, -17.4 + (v.z + 17) * SCALE
    parts = [land]
    for i, spot in enumerate(ISLETS):
        # What has a middle of its own floats up and down in the game
        part = Crisp(f"islet_{i}", "glow", pivot=spot[:3])
        islet(r, *spot).bake(part)
        parts.append(part)
        if i in FALLS:
            parts.append(waterfall(*spot[:4]))
    return seen(parts, middle_y, radius)
