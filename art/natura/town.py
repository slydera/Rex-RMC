"""The old kingdom west of the World Tree: the castle town, the cathedral above it and the ruined ring with the statue."""
import math

import numpy as np

from voxels import MIN_Y, Mix, _hash

SIDES = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}
OPPOSITE = {"north": "south", "south": "north", "east": "west", "west": "east"}

SLATE_WALL = Mix({"deepslate_bricks": 6, "deepslate_tiles": 2, "cracked_deepslate_bricks": 1, "polished_deepslate": 1}, 11)
BLACK_WALL = Mix({"polished_blackstone_bricks": 6, "blackstone": 1, "cracked_polished_blackstone_bricks": 1, "deepslate_bricks": 2}, 12)
TUFF_WALL = Mix({"tuff_bricks": 6, "polished_tuff": 2, "tuff": 1, "deepslate_bricks": 1}, 13)
PURPLE_WALL = Mix({"deepslate_bricks": 4, "blue_terracotta": 3, "polished_deepslate": 2, "deepslate_tiles": 1}, 14)
BASE = Mix({"cobbled_deepslate": 4, "deepslate_bricks": 2, "blackstone": 1, "tuff": 1}, 15)
PAVING = Mix({"cobbled_deepslate": 3, "tuff_bricks": 2, "polished_tuff": 2, "cobblestone": 2, "stone_bricks": 1, "andesite": 1}, 16)

RED = Mix({"red_nether_bricks": 5, "bricks": 2, "red_terracotta": 3}, 21)
CRIMSON = Mix({"red_nether_bricks": 5, "nether_bricks": 2, "red_terracotta": 1}, 22)
PURPLE = Mix({"purple_terracotta": 3, "blue_terracotta": 4, "purpur_block": 2}, 23)
VIOLET = Mix({"blue_terracotta": 5, "purple_terracotta": 2, "purple_concrete": 1}, 24)
BLUE = Mix({"blue_concrete": 2, "light_blue_terracotta": 4, "blue_terracotta": 2, "cyan_terracotta": 1}, 25)
TEAL = Mix({"dark_prismarine": 6, "warped_planks": 2, "cyan_terracotta": 2}, 26)
SLATE = Mix({"deepslate_tiles": 6, "cyan_terracotta": 3, "cracked_deepslate_tiles": 1}, 27)

EMBER = ("orange_stained_glass", "shroomlight")
FIRE = ("red_stained_glass", "shroomlight")
GOLD = ("yellow_stained_glass", "ochre_froglight")
AZURE = ("light_blue_stained_glass", "pearlescent_froglight")
LIGHTS = (EMBER, GOLD, EMBER, FIRE, GOLD)


# --- parts ---

def window(w, x, y, z, side, height=3, width=1, light=EMBER, trim="polished_deepslate", deep=True):
    """A pointed window in a wall, lit from behind. x, z is the wall block in the middle, y the lowest pane."""
    dx, dz = SIDES[side]
    tx, tz = abs(dz), abs(dx)
    half = width // 2
    for a in range(-half, half + 1):
        tall = height - (abs(a) if half else 0)
        for k in range(tall):
            w.set(x + a * tx, y + k, z + a * tz, light[0])
            if deep:
                w.set(x + a * tx - dx, y + k, z + a * tz - dz, light[1])
        w.set(x + a * tx + dx, y - 1, z + a * tz + dz, f"{trim}_stairs[facing={OPPOSITE[side]},half=top]")
        w.set(x + a * tx + dx, y + tall, z + a * tz + dz, f"{trim}_slab[type=bottom]")


def spire(w, x, z, y, radius, height, roof, tip=3):
    """A steep cone that flares a little at its foot, and a spike on top. Returns the y of the tip."""
    r = math.ceil(radius) + 1

    def test(px, py, pz):
        t = (py - y) / height
        reach = radius * (1 - t) ** 1.08 + 0.75 * np.maximum(0, 1 - (py - y) / 2.2)
        return np.hypot(px - x, pz - z) <= np.maximum(reach, 0.4)

    w.where((x - r - 1, y, z - r - 1, x + r + 1, y + height, z + r + 1), test, roof)
    for k in range(tip):
        w.set(x, y + height + 1 + k, z, "polished_blackstone_wall" if k == 0 and tip > 2 else "nether_brick_fence")
    return y + height + tip


def tower(w, x, z, y, radius, height, wall, roof, roof_height, light=EMBER, trim="polished_tuff", rows=None, foot=True, square=False):
    """A slim tower from y (its lowest block) with bands, lit windows and a tall pointed roof."""
    r = int(radius)
    top = y + height - 1
    reach = r + 3

    def shaft(extra):
        if square:
            return lambda px, py, pz: np.maximum(np.abs(px - x), np.abs(pz - z)) <= radius + extra
        return lambda px, py, pz: np.hypot(px - x, pz - z) <= radius + extra

    box = lambda y0, y1: (x - reach, y0, z - reach, x + reach, y1, z + reach)
    w.where(box(y, top), shaft(0), wall)
    if foot:
        w.where(box(y, y + 2), shaft(1.0), BASE)
        w.where(box(y + 3, y + 3), lambda a, b, c: shaft(1.0)(a, b, c) & ~shaft(0)(a, b, c), trim + "_slab[type=bottom]")
    # A wider head under the roof, on corbels
    head = max(4, height // 5)
    w.where(box(top - head, top - head), shaft(0.75), trim if trim.startswith("polished") else wall)
    w.where(box(top - head + 1, top), shaft(0.75), wall)
    w.where(box(top, top), shaft(1.3), trim + "_slab[type=top]")
    w.where(box(top, top), shaft(0.75), wall)
    # Bands
    band = y + 7
    while band < top - head - 3:
        w.where(box(band, band), lambda a, b, c: shaft(0.9)(a, b, c) & ~shaft(0)(a, b, c), trim + "_slab[type=bottom]")
        band += 8
    # Windows
    levels = rows if rows is not None else list(range(y + 9, top - head - 3, 8))
    for n, level in enumerate(levels):
        for m, side in enumerate(SIDES):
            if (n + m) % 2 == 0 or r >= 4:
                dx, dz = SIDES[side]
                _slit(w, x + dx * r, level, z + dz * r, side, 3 if r > 2 else 2, light)
    for side, (dx, dz) in SIDES.items():
        out = int(radius + 0.75)
        _slit(w, x + dx * out, top - head + 2, z + dz * out, side, min(3, head - 2), light)
    # A round tower keeps the grid's stair-steps from looking flat with thin ribs on the diagonals
    if radius >= 3.4 and not square:
        d = round(radius * 0.7071) + 0
        for sx in (-1, 1):
            for sz in (-1, 1):
                for k in range(y + 4, top - head):
                    if w.is_air(x + sx * (d + 1), k, z + sz * d):
                        w.set(x + sx * (d + 1), k, z + sz * d, "deepslate_brick_wall" if k % 8 else "polished_deepslate")
    return spire(w, x, z, top + 1, radius + 0.9, roof_height, roof, 3 if radius > 2 else 2)


def _slit(w, x, y, z, side, height, light):
    dx, dz = SIDES[side]
    for k in range(height):
        w.set(x, y + k, z, light[0])
        w.set(x - dx, y + k, z - dz, light[1])


def steep_roof(w, x0, z0, x1, z1, y, roof, gable, along="z", rise=2, overhang=1, crest=True):
    """A steep gable roof; the ridge runs along the given axis. Returns the y of the ridge."""
    if along == "z":
        low, high, start, end = x0 - overhang, x1 + overhang, z0, z1
    else:
        low, high, start, end = z0 - overhang, z1 + overhang, x0, x1

    def put(a0, y0, b0, a1, y1, b1, block):
        w.fill(a0, y0, b0, a1, y1, b1, block) if along == "z" else w.fill(b0, y0, a0, b1, y1, a1, block)

    layer = y
    while low <= high:
        for k in range(rise):
            put(low, layer, start - overhang, low, layer, end + overhang, roof)
            put(high, layer, start - overhang, high, layer, end + overhang, roof)
            if high - low > 1:
                put(low + 1, layer, start, high - 1, layer, start, gable)
                put(low + 1, layer, end, high - 1, layer, end, gable)
            layer += 1
        low, high = low + 1, high - 1
    if crest:
        middle = (x0 + x1) // 2 if along == "z" else (z0 + z1) // 2
        for b in range(start - overhang, end + overhang + 1):
            spike = (b - start) % 4 == 0
            put(middle, layer, b, middle, layer, b, "polished_blackstone_wall" if spike else "polished_blackstone_slab[type=bottom]")
    return layer - 1


def dome(w, x, z, y, radius, drum, wall, light=GOLD):
    """A drum of columns and windows under a ribbed golden bulb."""
    w.cylinder(x, z, y, y + drum - 1, radius, wall)
    w.cylinder(x, z, y, y + 1, radius + 1, BASE)
    ring = int(radius)
    for n in range(12):
        a = n * math.tau / 12
        px, pz = round(x + math.cos(a) * (radius + 0.5)), round(z + math.sin(a) * (radius + 0.5))
        w.fill(px, y + 2, pz, px, y + drum - 1, pz, "deepslate_brick_wall" if n % 3 else "polished_deepslate", only="air")
    for level in range(y + 4, y + drum - 3, 6):
        for side, (dx, dz) in SIDES.items():
            for s in (-2, 0, 2) if radius > 4.5 else (0,):
                wx, wz = x + dx * ring + abs(dz) * s, z + dz * ring + abs(dx) * s
                if s:
                    while w.is_air(wx, level, wz):
                        wx, wz = wx - dx, wz - dz
                _slit(w, wx, level, wz, side, 3, light)
    base = y + drum
    w.cylinder(x, z, base, base, radius + 1.2, "smooth_sandstone")
    w.cylinder(x, z, base + 1, base + 1, radius + 0.4, "cut_sandstone")
    height = radius * 2.3

    def bulb(px, py, pz):
        t = (py - base - 1) / height
        t = np.clip(t, 0, 1)
        # Swells out first and then runs up to a point
        reach = (radius + 0.4) * (np.sqrt(np.maximum(0, 1 - np.maximum(0, (t - 0.28) / 0.72) ** 1.35)) * (1 + 0.13 * np.sin(np.minimum(t / 0.5, 1) * math.pi)))
        return np.hypot(px - x, pz - z) <= np.maximum(reach, 0.3)

    ids = [w.id(b) for b in ("ochre_froglight", "honeycomb_block", "yellow_terracotta", "orange_terracotta", "brown_terracotta")]

    def skin(px, py, pz):
        angle = np.arctan2(pz - z, px - x)
        rib = np.abs((angle / math.tau * 12) % 1 - 0.5) > 0.36
        tone = np.where(_hash(px, py, pz, 4) < 0.45, ids[1], ids[2])
        return np.where(rib, ids[4], np.where((py - base) % 5 == 0, ids[3], tone)).astype(np.uint16)

    r = math.ceil(radius * 1.2) + 1
    top = base + 1 + math.ceil(height)
    w.where((x - r, base + 2, z - r, x + r, top, z + r), bulb, skin)
    for k, block in enumerate(("cut_sandstone", "sandstone_wall", "sandstone_wall", "end_rod[facing=up]")):
        w.set(x, top + k, z, block)
    return top + 3


def lamp(w, x, y, z):
    w.set(x, y, z, "polished_blackstone")
    for k in (1, 2):
        w.set(x, y + k, z, "polished_blackstone_brick_wall")
    w.set(x, y + 3, z, "lantern[hanging=false]")


def house(w, x0, z0, x1, z1, y, height, wall, roof, light, door, along="z", turrets=(), trim="polished_tuff", hollow=False):
    """A tall town house with pillars, ledges and lit windows. door is (side, offset along the wall) or None."""
    w.foundation(x0 - 1, z0 - 1, x1 + 1, z1 + 1, y - 1, BASE)
    top = y + height - 1
    w.fill(x0, y, z0, x1, top, z1, wall)
    if hollow:
        w.fill(x0 + 1, y, z0 + 1, x1 - 1, top - 1, z1 - 1, "air")
        w.fill(x0 + 1, y - 1, z0 + 1, x1 - 1, y - 1, z1 - 1, "polished_deepslate")
    w.walls(x0 - 1, y, z0 - 1, x1 + 1, y, z1 + 1, BASE)
    ledges = [y + k for k in range(5, height - 2, 6)] + [top]
    for level in ledges:
        for side, (dx, dz) in SIDES.items():
            stair = f"{trim}_stairs[facing={OPPOSITE[side]},half=top]"
            if dx:
                w.fill(x1 + 1 if dx > 0 else x0 - 1, level, z0 - 1, x1 + 1 if dx > 0 else x0 - 1, level, z1 + 1, stair)
            else:
                w.fill(x0 - 1, level, z1 + 1 if dz > 0 else z0 - 1, x1 + 1, level, z1 + 1 if dz > 0 else z0 - 1, stair)
    for side, (dx, dz) in SIDES.items():
        low, high = (z0, z1) if dx else (x0, x1)
        fixed = (x1 if dx > 0 else x0) if dx else (z1 if dz > 0 else z0)
        length = high - low + 1
        count = max(1, (length - 1) // 4)
        spots = [low + round((n + 0.5) * (length - 1) / count) for n in range(count)]
        posts = sorted({low, high} | {low + round(n * (length - 1) / count) for n in range(count + 1)})
        at = lambda s, out=0: (fixed + dx * out, s) if dx else (s, fixed + dz * out)
        for s in posts:
            px, pz = at(s, 1)
            w.fill(px, y, pz, px, top - 1, pz, "polished_deepslate" if s in (low, high) else "deepslate_brick_wall")
        for n, level in enumerate([y + 1] + [v + 2 for v in ledges[:-1]]):
            limit = min((v for v in ledges if v > level), default=top) - level - 1
            for m, s in enumerate(spots):
                if door and door[0] == side and abs(s - door[1]) < 3 and n == 0 or limit < 2:
                    continue
                if (n * 3 + m * 5 + low) % 7 == 0:
                    continue
                px, pz = at(s)
                window(w, px, level + 1 if n == 0 else level, pz, side, min(3, limit - (n == 0)), 1, light, trim)
    ridge = steep_roof(w, x0, z0, x1, z1, top + 1, roof, wall, along)
    # A round light in each gable
    for side in (("south", "north") if along == "z" else ("east", "west")):
        dx, dz = SIDES[side]
        gx = (x0 + x1) // 2 if along == "z" else (x1 if dx > 0 else x0)
        gz = (z0 + z1) // 2 if along == "x" else (z1 if dz > 0 else z0)
        _slit(w, gx, top + 3, gz, side, 3, light)
    if door:
        side, s = door
        dx, dz = SIDES[side]
        fixed = (x1 if dx > 0 else x0) if dx else (z1 if dz > 0 else z0)
        depth = 1 if hollow else 3
        for out in range(-depth, 2):
            for a in (-1, 0, 1):
                px, pz = (fixed + dx * out, s + a) if dx else (s + a, fixed + dz * out)
                w.fill(px, y, pz, px, y + (3 if a == 0 else 2), pz, "air")
        if not hollow:
            px, pz = (fixed - dx * 4, s) if dx else (s, fixed - dz * 4)
            w.fill(px, y, pz, px, y + 1, pz, "dark_oak_planks")
            px, pz = (fixed - dx * 2, s) if dx else (s, fixed - dz * 2)
            w.set(px, y + 3, pz, "lantern[hanging=true]")
    for x, z, extra, roof_height, color in turrets:
        # A turret that hangs on the corner
        start = y + max(3, height - 9)
        for k in range(3):
            w.cylinder(x, z, start + k, start + k, 0.6 + k * 0.7, wall)
        tower(w, x, z, start + 3, 2.3, height - (start + 3 - y) + extra, wall, color, roof_height, light, trim, rows=[], foot=False)
    w.reserve(x0 - 2, z0 - 2, x1 + 2, z1 + 2)
    return ridge


def curtain(w, a, b, y, height, wall=SLATE_WALL, gaps=()):
    """A town wall with battlements and a walk on top. gaps are (x, z, radius) that stay open."""
    ax, az, bx, bz = *a, *b
    length = math.hypot(bx - ax, bz - az)
    ux, uz = (bx - ax) / length, (bz - az) / length
    x0, x1, z0, z1 = min(ax, bx) - 3, max(ax, bx) + 3, min(az, bz) - 3, max(az, bz) + 3

    def around(low, high):
        def test(x, y_, z):
            along, off = (x - ax) * ux + (z - az) * uz, (x - ax) * -uz + (z - az) * ux
            inside = (along >= -1) & (along <= length + 1) & (off >= low) & (off <= high)
            for gx, gz, gr in gaps:
                inside = inside & (np.maximum(np.abs(x - gx), np.abs(z - gz)) > gr)
            return inside
        return test

    for x in range(int(x0), int(x1) + 1):
        for z in range(int(z0), int(z1) + 1):
            if around(-2.6, 2.6)(x, 0, z) and w.inside(x, y, z) and w.ground(x, z) > MIN_Y:
                w.fill(x, min(w.ground(x, z) + 1, y), z, x, y, z, BASE)
    w.where((x0, y, z0, x1, y + 1, z1), around(-2.3, 2.3), BASE)
    w.where((x0, y, z0, x1, y + height - 1, z1), around(-1.5, 1.5), wall)
    w.where((x0, y + height - 1, z0, x1, y + height - 1, z1), around(-2.4, 2.4), "polished_deepslate")
    for low, high in ((-2.4, -1.5), (1.5, 2.4)):
        w.where((x0, y + height, z0, x1, y + height, z1), around(low, high), wall)
        rim = around(low, high)
        w.where((x0, y + height + 1, z0, x1, y + height + 1, z1),
                lambda x, y_, z: rim(x, y_, z) & (np.floor((x - ax) * ux + (z - az) * uz) % 4 < 2), wall)
    # Buttresses and slit windows
    for n in range(1, int(length // 7)):
        t = n * length / (length // 7)
        x, z = ax + ux * t, az + uz * t
        if any(max(abs(x - gx), abs(z - gz)) <= gr + 2 for gx, gz, gr in gaps):
            continue
        for s in (-2.6, 2.6):
            w.tube([(x - uz * s, y, z + ux * s, 0.9), (x - uz * s * 0.8, y + height - 2, z + ux * s * 0.8, 0.5)], "polished_deepslate", only="air")
    w.reserve(x0, z0, x1, z1)


def arch(w, x, z, y, side, width, height, wall, depth=2):
    """An open pointed gateway through whatever is there, seen from the given side."""
    dx, dz = SIDES[side]
    for out in range(-depth, depth + 1):
        for a in range(-width, width + 1):
            px, pz = x + dx * out + abs(dz) * a, z + dz * out + abs(dx) * a
            tall = height - max(0, abs(a) - 0) * (1 if abs(a) < width else 1.5)
            w.fill(px, y, pz, px, y + int(tall) - 1, pz, "air")


def bridge(w, a, b, y, wall=SLATE_WALL):
    """A covered walk high up between two towers, on a flat arch."""
    (ax, az), (bx, bz) = a, b
    steps = int(max(abs(bx - ax), abs(bz - az)))
    ux, uz = (bx - ax) / steps, (bz - az) / steps
    sx, sz = (0, 1) if abs(ux) >= abs(uz) else (1, 0)
    for n in range(steps + 1):
        x, z = round(ax + ux * n), round(az + uz * n)
        sag = round(3 * (abs(n - steps / 2) / (steps / 2)) ** 2)
        for s in (-1, 0, 1):
            w.fill(x + s * sx, y - 1 - sag, z + s * sz, x + s * sx, y, z + s * sz, wall, only="air")
        for s in (-1, 1):
            w.set(x + s * sx, y + 1, z + s * sz, "deepslate_brick_wall") if w.is_air(x + s * sx, y + 1, z + s * sz) else None
            if n % 4 == 2 and w.is_air(x + s * sx, y + 2, z + s * sz):
                w.set(x + s * sx, y + 2, z + s * sz, "lantern[hanging=false]")


# --- the castle town ---

def town(w):
    y = 67
    w.reserve(-158, -14, -66, 62)
    w.reserve(-68, 16, -56, 40)
    # Streets and the square
    def paved(x, _, z):
        street = (np.abs(z - 28) < 3.4) & (x > -118) & (x < -66)
        north = (np.abs(x + 112) < 2.9) & (z < 28) & (z > -15)
        square = np.hypot(x + 110, z - 27) < 11.5
        lanes = (np.abs(x + 90 + 0.2 * (z - 28)) < 2.2) & (z > 24) & (z < 52) | (np.abs(x + 94) < 2.2) & (z > 0) & (z < 28)
        yard = np.maximum(np.abs(x + 112), np.abs(z - 24) * 1.2) < 44
        return street | north | square | lanes | yard & (_hash(x // 2, 0, z // 2, 6) < 0.5)
    w.where((-158, 66, -15, -66, 66, 62), paved, PAVING, only="solid")

    corners = [(-73, 21), (-78, 3), (-93, -9), (-131, -9), (-150, 5), (-155, 26), (-149, 46), (-130, 58), (-98, 58), (-79, 50), (-73, 35)]
    gates = [(-112, -10, 3.4)]
    for a, b in zip(corners, corners[1:]):
        curtain(w, a, b, y, 9, gaps=gates)
    colors = [None, (RED, 15), (VIOLET, 17), (BLUE, 17), (RED, 15), (SLATE, 18), (PURPLE, 15), (BLUE, 16), (RED, 17), (TEAL, 16), None]
    for n, ((x, z), color) in enumerate(zip(corners, colors)):
        if color:
            w.foundation(x - 5, z - 5, x + 5, z + 5, y - 1, BASE)
            tower(w, x, z, y, 3.5, 15 + n * 5 % 7, SLATE_WALL if n % 2 else BLACK_WALL, color[0], color[1], LIGHTS[n % 5])

    # The east gate, where the path from the plaza arrives
    for z, roof in ((21, CRIMSON), (35, CRIMSON)):
        tower(w, -73, z, y, 4.5, 21, BLACK_WALL, roof, 21, EMBER)
    w.fill(-76, y, 25, -70, y + 13, 31, BLACK_WALL)
    w.walls(-77, y + 13, 24, -69, y + 13, 32, "polished_blackstone_brick_stairs[facing=west,half=top]")
    w.fill(-76, y + 14, 25, -70, y + 14, 31, BLACK_WALL)
    for z in (25, 27, 29, 31):
        w.fill(-76, y + 15, z, -76, y + 16, z, BLACK_WALL)
        w.fill(-70, y + 15, z, -70, y + 16, z, BLACK_WALL)
    arch(w, -73, 28, y, "east", 3, 8, BLACK_WALL, 4)
    for z in (26, 28, 30):
        w.fill(-71, y + 6 + (z == 28), z, -71, y + 8, z, "iron_bars", only="air")
        window(w, -70, y + 10, z, "east", 2, 1, FIRE, "polished_blackstone")
    for z in (24, 32):
        w.fill(-70, y + 6, z, -68, y + 6, z, "polished_blackstone_slab[type=top]", only="air")
        w.set(-68, y + 5, z, "lantern[hanging=true]")
    # The north gate towards the cathedral
    for x in (-117, -107):
        w.foundation(x - 3, -13, x + 3, -7, y - 1, BASE)
        tower(w, x, -10, y, 2.6, 15, SLATE_WALL, VIOLET, 13, GOLD)
    w.fill(-114, y + 7, -11, -110, y + 9, -9, SLATE_WALL)
    w.fill(-114, y + 10, -11, -110, y + 10, -11, "deepslate_brick_wall")
    w.fill(-114, y + 10, -9, -110, y + 10, -9, "deepslate_brick_wall")
    w.fill(-114, y + 6, -10, -114, y + 6, -10, "deepslate_brick_stairs[facing=west,half=top]")
    w.fill(-110, y + 6, -10, -110, y + 6, -10, "deepslate_brick_stairs[facing=east,half=top]")
    w.set(-112, y + 6, -10, "lantern[hanging=true]")

    # Town houses. In front the red-lit one from the picture
    house(w, -89, 6, -80, 20, y, 17, PURPLE_WALL, VIOLET, FIRE, ("west", 13), "z", [(-80, 20, 7, 14, PURPLE), (-80, 6, 3, 12, RED), (-89, 20, 5, 12, VIOLET)])
    house(w, -106, 8, -98, 19, y, 14, TUFF_WALL, SLATE, GOLD, ("east", 14), "z", [(-98, 19, 6, 13, BLUE)])
    house(w, -106, -4, -98, 3, y, 19, SLATE_WALL, RED, EMBER, ("east", 0), "x", [(-98, 3, 4, 12, RED), (-106, -4, 8, 13, VIOLET)])
    house(w, -87, 40, -81, 47, y, 13, BLACK_WALL, CRIMSON, EMBER, ("west", 43), "x", [(-81, 40, 5, 13, BLUE)])
    house(w, -106, 41, -97, 50, y, 16, SLATE_WALL, BLUE, GOLD, ("north", -101), "x", [(-97, 41, 7, 14, TEAL), (-97, 50, 3, 12, BLUE)])
    house(w, -129, -4, -119, 5, y, 16, TUFF_WALL, PURPLE, EMBER, ("east", 1), "x", [(-119, 5, 6, 13, VIOLET), (-129, 5, 3, 12, RED)])
    house(w, -124, 45, -114, 53, y, 15, PURPLE_WALL, RED, GOLD, ("north", -119), "x", [(-114, 45, 6, 14, RED), (-124, 45, 3, 12, PURPLE)])
    # Free-standing slim towers that make the skyline
    for x, z, radius, height, wall, roof, tall, light in (
            (-92, 1, 2.6, 27, SLATE_WALL, RED, 20, EMBER), 
            (-93, 36, 3.4, 26, BLACK_WALL, RED, 22, EMBER), (-109, 54, 2.6, 24, SLATE_WALL, VIOLET, 17, GOLD), (-110, 45, 2.6, 30, TUFF_WALL, BLUE, 19, GOLD),
            (-86, -1, 2.4, 20, PURPLE_WALL, BLUE, 15, GOLD), (-94, 22, 2.4, 27, PURPLE_WALL, PURPLE, 18, FIRE)):
        w.foundation(x - 4, z - 4, x + 4, z + 4, y - 1, BASE)
        tower(w, x, z, y, radius, height, wall, roof, tall, light)

    # Golden domes
    dome(w, -91, 50, y, 4.5, 17, SLATE_WALL)

    keep(w, y)

    # The square: a well of light under a small open crown
    w.cylinder(-110, 27, 66, 66, 5.5, "polished_deepslate")
    w.cylinder(-110, 27, 67, 67, 3.6, "polished_blackstone_brick_slab[type=bottom]")
    w.cylinder(-110, 27, 67, 67, 2.6, "polished_blackstone_bricks")
    w.cylinder(-110, 27, 67, 67, 1.6, "water")
    w.fill(-110, 67, 27, -110, 70, 27, "polished_blackstone_brick_wall")
    w.set(-110, 71, 27, "sea_lantern")
    w.set(-110, 72, 27, "polished_blackstone_brick_wall")
    w.set(-110, 73, 27, "lantern[hanging=false]")
    for x, z in ((-102, 20), (-102, 34), (-118, 20), (-118, 34), (-84, 23), (-84, 33), (-109, 6), (-115, 12), (-86, 36), (-97, 25)):
        lamp(w, x, y, z)


def keep(w, y):
    """The castle itself, with a great hall that is open to walk in."""
    x0, z0, x1, z1 = -146, 12, -127, 42
    w.foundation(x0 - 6, z0 - 6, x1 + 4, z1 + 6, y - 1, BASE)
    high = 22
    w.fill(x0, y, z0, x1, y + high - 1, z1, BLACK_WALL)
    w.fill(x0 + 2, y, z0 + 2, x1 - 2, y + high - 2, z1 - 2, "air")
    floor = np.array([w.id("polished_deepslate"), w.id("polished_tuff")], np.uint16)
    w.fill(x0 + 1, y - 1, z0 + 1, x1 - 1, y - 1, z1 - 1, lambda x, _, z: floor[(x // 2 + z // 2) % 2])
    # Outside: pillars, ledges, windows
    for z in range(z0, z1 + 1, 6):
        for x, out in ((x0, -1), (x1, 1)):
            w.fill(x + out, y, z, x + out, y + high - 1, z, "polished_deepslate")
            w.fill(x + out * 2, y, z, x + out * 2, y + 9, z, "deepslate_bricks")
            w.set(x + out * 2, y + 10, z, f"deepslate_brick_stairs[facing={'west' if out > 0 else 'east'},half=bottom]")
            w.set(x + out, y + high, z, "polished_blackstone_brick_wall")
            w.set(x + out, y + high + 1, z, "nether_brick_fence")
        if z < z1:
            for level, tall in ((y + 3, 4), (y + 11, 7)):
                if not (level < y + 9 and abs(z + 3 - 27) < 3):
                    for x, side in ((x1, "east"), (x0, "west")):
                        window(w, x, level, z + 3, side, tall, 3, EMBER if level > y + 9 else FIRE, "polished_blackstone", deep=False)
                        dx = SIDES[side][0]
                        w.fill(x - dx, level, z + 2, x - dx, level + tall - 1, z + 4, "air")
                        w.fill(x - dx, level + tall, z + 2, x - dx, level + tall, z + 4, "shroomlight")
                        w.fill(x - dx, level - 1, z + 2, x - dx, level - 1, z + 4, "shroomlight")
    for level in (y + 9, y + high - 1):
        w.fill(x1 + 1, level, z0, x1 + 1, level, z1, "polished_blackstone_brick_stairs[facing=west,half=top]", only="air")
        w.fill(x0 - 1, level, z0, x0 - 1, level, z1, "polished_blackstone_brick_stairs[facing=east,half=top]", only="air")
    ridge = steep_roof(w, x0, z0, x1, z1, y + high, CRIMSON, BLACK_WALL, "z", rise=1)
    # Dormers with glowing gables on the side of the tree
    for z in (18, 27, 36):
        w.fill(x1 - 3, y + high, z - 2, x1 + 1, y + high + 4, z + 2, BLACK_WALL)
        window(w, x1 + 1, y + high + 1, z, "east", 4, 3, GOLD, "polished_blackstone")
        steep_roof(w, x1 - 5, z - 2, x1 + 1, z + 2, y + high + 5, RED, BLACK_WALL, "x", rise=2, crest=False)
    # The door to the square, in a porch with two slim towers
    w.fill(x1, y, 22, x1 + 3, y + 11, 32, BLACK_WALL)
    steep_roof(w, x1 + 1, 23, x1 + 3, 31, y + 12, CRIMSON, BLACK_WALL, "x", rise=1, crest=False)
    for z in (21, 33):
        tower(w, x1 + 4, z, y, 2.4, 19, BLACK_WALL, RED, 15, EMBER, rows=[y + 8])
    arch(w, x1 + 1, 27, y, "east", 3, 8, BLACK_WALL, 4)
    w.set(x1 + 2, y + 6, 27, "lantern[hanging=true]")
    for a in range(-3, 4):
        w.set(x1 + 4, y + 9, 27 + a, "polished_blackstone_brick_stairs[facing=west,half=top]") if abs(a) < 3 else None
    for z in (25, 27, 29):
        _slit(w, x1 + 3, y + 9, z, "east", 2, FIRE)
    # Inside the hall: columns, beams, a carpet to the thrones, chandeliers
    for z in range(z0 + 6, z1 - 2, 6):
        for x in (x0 + 5, x1 - 5):
            w.fill(x, y, z, x, y + high - 3, z, "polished_basalt[axis=y]")
            w.set(x, y, z, "polished_blackstone")
            w.set(x, y + high - 3, z, "polished_blackstone")
            w.set(x, y + 7, z, "shroomlight")
        w.fill(x0 + 2, y + high - 2, z, x1 - 2, y + high - 2, z, "dark_oak_log[axis=x]")
        middle = (x0 + x1) // 2
        if (z - z0) % 12 == 6:
            w.fill(middle, y + 12, z, middle, y + high - 3, z, "iron_chain[axis=y]")
            for a, b in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
                w.set(middle + a, y + 11, z + b, "dark_oak_fence")
                w.set(middle + a, y + 10, z + b, "lantern[hanging=true]") if (a, b) != (0, 0) else w.set(middle, y + 10, z, "shroomlight")
    w.fill(x0 + 1, y + high - 1, z0 + 1, x1 - 1, y + high - 1, z1 - 1, "dark_oak_planks")
    w.fill(x0 + 7, y, 26, x1 - 2, y, 28, "red_carpet")
    w.fill(x0 + 2, y, 21, x0 + 5, y, 33, "polished_blackstone_bricks")
    w.fill(x0 + 6, y, 22, x0 + 6, y, 32, "polished_blackstone_brick_stairs[facing=west]")
    for z, tall in ((25, 3), (27, 5), (29, 3)):
        w.set(x0 + 3, y + 1, z, "red_nether_brick_stairs[facing=west]")
        w.fill(x0 + 2, y + 1, z, x0 + 2, y + tall, z, "red_nether_bricks")
    for z in (17, 37):
        for x in range(x0 + 8, x1 - 7):
            w.set(x, y, z, "dark_oak_slab[type=top]")
            for s, side in ((-1, "north"), (1, "south")):
                if x % 2:
                    w.set(x, y, z + s, f"dark_oak_stairs[facing={side}]")
            if x % 3 == 0:
                w.set(x, y + 1, z, "candle[candles=3,lit=true]")

    # The great towers around it, the tallest in the town
    for x, z, radius, height, wall, roof, tall, light in (
            (x1 + 1, z0 - 4, 4.5, 34, BLACK_WALL, RED, 27, EMBER), (x1 + 1, z1 + 4, 4.5, 29, PURPLE_WALL, PURPLE, 25, FIRE),
            (x0 - 1, z0 - 2, 4.5, 38, SLATE_WALL, BLUE, 26, GOLD), (x0 - 1, z1 + 2, 3.6, 30, SLATE_WALL, SLATE, 23, EMBER),
            (-137, 7, 2.6, 41, TUFF_WALL, VIOLET, 20, GOLD), (-137, 47, 2.6, 33, BLACK_WALL, RED, 19, EMBER)):
        tower(w, x, z, y, radius, height, wall, roof, tall, light)
    # A golden dome in the middle of the roof
    dome(w, (x0 + x1) // 2 + 1, 27, ridge - 5, 4.5, 11, SLATE_WALL)
    bridge(w, (-134, 8), (-126, 8), y + 26)
    bridge(w, (-134, 46), (-126, 46), y + 22)
    bridge(w, (-122, 46), (-110, 45), y + 19)


# --- the cathedral ---

def cathedral(w):
    cx, y = -115, 81
    south, north = -44, -88
    w.reserve(-158, -98, -86, -34)
    w.foundation(cx - 19, north - 12, cx + 19, south + 6, y - 1, BASE)
    w.fill(cx - 13, 80, -42, cx + 13, 80, -35, PAVING, only="solid")
    wall = Mix({"deepslate_bricks": 6, "polished_blackstone_bricks": 3, "deepslate_tiles": 2, "cracked_deepslate_bricks": 1}, 31)
    aisle, nave = 13, 27  # wall heights
    glass = [AZURE, ("purple_stained_glass", "pearlescent_froglight"), ("orange_stained_glass", "ochre_froglight"), ("magenta_stained_glass", "pearlescent_froglight"), ("yellow_stained_glass", "ochre_froglight")]

    # Bodies: aisles, nave, transept and the round end
    w.fill(cx - 12, y, north, cx + 12, y + aisle - 1, south, wall)
    w.fill(cx - 6, y, north, cx + 6, y + nave - 1, south, wall)
    w.fill(cx - 15, y, -76, cx + 15, y + nave - 1, -64, wall)
    w.cylinder(cx, north, y, y + nave - 6, 8.5, wall)
    # Hollow inside
    w.fill(cx - 11, y, north + 1, cx + 11, y + aisle - 2, south - 1, "air")
    w.fill(cx - 5, y, north + 1, cx + 5, y + nave - 2, south - 1, "air")
    w.fill(cx - 14, y, -75, cx + 14, y + nave - 2, -65, "air")
    w.cylinder(cx, north, y, y + nave - 8, 7.4, "air")
    w.fill(cx - 5, y, north - 1, cx + 5, y + nave - 8, north + 1, "air")
    tiles = np.array([w.id("polished_deepslate"), w.id("polished_tuff"), w.id("polished_blackstone")], np.uint16)
    pattern = lambda x, _, z: tiles[np.where((np.abs(x - cx) == 2), 2, (x + z) % 2)]
    w.where((cx - 14, y - 1, north - 8, cx + 14, y - 1, south - 1), lambda x, _, z: w.region(cx - 14, y, north - 8, cx + 14, y, south - 1)[0] == 0, pattern)

    # Roofs
    steep_roof(w, cx - 6, north, cx + 6, south, y + nave, SLATE, wall, "z", rise=2)
    steep_roof(w, cx - 15, -76, cx + 15, -64, y + nave, SLATE, wall, "x", rise=2)
    for k in range(7):
        for s in (-1, 1):
            w.fill(cx + s * (13 - k), y + aisle + k, north, cx + s * (13 - k), y + aisle + k, south, Mix({f"deepslate_tile_stairs[facing={'west' if s > 0 else 'east'}]": 1}, 1), only="air")
            if k:
                w.fill(cx + s * 7, y + aisle + k - 1, north, cx + s * (13 - k), y + aisle + k - 1, south, "deepslate_tiles", only="air")
    w.cone(cx, north, y + nave - 5, y + nave + 11, 9.6, 0.5, SLATE)
    w.fill(cx - 5, y, north + 1, cx + 5, y + nave - 2, north + 6, "air")

    # Bays with flying buttresses and tall windows
    bays = [-50, -57, -83]
    posts = [-46, -53, -60, -80, -87]
    for z in posts:
        for s, side in ((-1, "east"), (1, "west")):
            w.fill(cx + s * 13, y, z, cx + s * 15, y + 5, z, "tuff_bricks")
            w.fill(cx + s * 13, y + 6, z, cx + s * 14, y + aisle + 4, z, "tuff_bricks")
            w.fill(cx + s * 14, y, z - 1, cx + s * 14, y + 9, z + 1, "deepslate_bricks")
            w.fill(cx + s * 16, y, z, cx + s * 16, y + 2, z, "polished_deepslate")
            w.set(cx + s * 16, y + 3, z, f"polished_deepslate_stairs[facing={side}]")
            w.set(cx + s * 15, y + 6, z, f"polished_deepslate_stairs[facing={side}]")
            for k, block in enumerate(("polished_deepslate", "deepslate_bricks", "deepslate_brick_wall", "deepslate_brick_wall", "nether_brick_fence")):
                w.set(cx + s * 14, y + aisle + 5 + k, z, block)
            for k in range(8):  # the flying arch
                rise = round(k * 0.95)
                w.fill(cx + s * (14 - k), y + aisle + 3 + rise, z, cx + s * (14 - k), y + aisle + 4 + rise, z, "polished_tuff", only="air")
            w.fill(cx + s * 7, y + aisle, z, cx + s * 7, y + nave, z, "polished_deepslate")
            for k, block in enumerate(("polished_blackstone", "polished_blackstone_wall", "nether_brick_fence")):
                w.set(cx + s * 7, y + nave + 1 + k, z, block)
    for n, z in enumerate(bays):
        for s, side in ((-1, "west"), (1, "east")):
            window(w, cx + s * 12, y + 3, z, side, 8, 3, glass[(n + (s > 0)) % 5], "polished_tuff", deep=False)
            window(w, cx + s * 6, y + aisle + 5, z, side, 7, 3, glass[(n + 2 + (s > 0)) % 5], "polished_tuff", deep=False)
            for level, x in ((y + 2, cx + s * 11), (y + aisle + 4, cx + s * 5)):
                w.fill(x, level, z - 1, x, level, z + 1, glass[n][1])
            for level, x in ((y + 11, cx + s * 11), (y + nave - 3, cx + s * 5)):
                w.fill(x, level, z - 1, x, level, z + 1, glass[n][1])
    # Transept fronts with a great window each
    for s, side in ((-1, "west"), (1, "east")):
        _great_window(w, cx + s * 15, y + 5, -70, side, 9, 18, glass)
        for z in (-77, -63):
            tower(w, cx + s * 15, z, y, 2.4, nave + 5, wall, SLATE, 15, GOLD)
    for a in range(-6, 7):
        angle = math.pi + (a + 6.0) / 12 * math.pi
        if a % 3 == 0:
            px, pz = round(cx + math.cos(angle) * 9.4), round(north + math.sin(angle) * 9.4)
            w.fill(px, y, pz, px, y + nave - 3, pz, "polished_deepslate")
            w.set(px, y + nave - 2, pz, "nether_brick_fence")
    for angle, color in ((-90, 0), (-135, 1), (-45, 3)):
        a = math.radians(angle)
        for r in (8.4, 7.9):
            for b in (-0.07, 0.07):
                px, pz = round(cx + math.cos(a + b) * r), round(north + math.sin(a + b) * r)
                w.fill(px, y + 5, pz, px, y + 15, pz, glass[color][0])

    # The front: two towers, a deep door and the rose window
    front = south + 1
    w.fill(cx - 7, y, south, cx + 7, y + nave + 2, front, wall)
    w.fill(cx - 5, y, south, cx + 5, y + nave - 3, south, "air")
    for s in (-1, 1):
        x = cx + s * 11
        tower(w, x, south - 2, y, 4, 36, wall, SLATE, 26, GOLD, square=True, rows=[y + 5, y + 14, y + 22])
        for sx in (-1, 1):
            for sz in (-1, 1):
                px, pz = x + sx * 5, south - 2 + sz * 5
                w.fill(px, y, pz, px, y + 29, pz, "tuff_bricks")
                w.fill(x + sx * 5, y, south - 2 + sz * 4, x + sx * 5, y + 20, south - 2 + sz * 4, "deepslate_bricks")
                w.fill(x + sx * 4, y, south - 2 + sz * 5, x + sx * 4, y + 20, south - 2 + sz * 5, "deepslate_bricks")
                spire(w, px, pz, y + 36, 1.2, 8, SLATE, 1)
        for level in (y + 12, y + 21):
            w.walls(x - 5, level, south - 7, x + 5, level, south + 3, "polished_tuff_slab[type=top]")
    ids = {name: w.id(name) for name in ("orange_stained_glass", "purple_stained_glass", "light_blue_stained_glass", "yellow_stained_glass", "magenta_stained_glass", "polished_tuff")}
    ry = y + 19

    def rose(x, py, z):
        d, angle = np.hypot(x - cx, py - ry), np.arctan2(py - ry, x - cx)
        petal = np.floor((angle / math.tau * 12) % 12).astype(int)
        colors = np.array([ids["purple_stained_glass"], ids["light_blue_stained_glass"], ids["magenta_stained_glass"]])[petal % 3]
        out = np.where(d < 1.2, ids["yellow_stained_glass"], np.where(d < 2.6, ids["orange_stained_glass"], colors))
        out = np.where((d >= 2.6) & (d < 3.2) | (d >= 5.4), ids["polished_tuff"], out)
        return out.astype(np.uint16)

    w.where((cx - 6, ry - 6, front, cx + 6, ry + 6, front), lambda x, py, z: np.hypot(x - cx, py - ry) <= 6.3, rose)
    w.where((cx - 5, ry - 5, south, cx + 5, ry + 5, south), lambda x, py, z: np.hypot(x - cx, py - ry) <= 5.2, "air")
    w.where((cx - 5, ry - 5, south, cx + 5, ry + 5, south), lambda x, py, z: (np.hypot(x - cx, py - ry) <= 5.2) & (np.hypot(x - cx, py - ry) > 4.2), "shroomlight")
    w.set(cx, ry, south, "shroomlight")
    for x, py in ((-2, 0), (2, 0), (0, 2), (0, -2)):
        w.set(cx + x, ry + py, south, "pearlescent_froglight")
    # Pointed doorway in steps
    for k, block in enumerate(("polished_tuff", "tuff_bricks", "polished_deepslate")):
        half, z = 5 - k, front + 3 - k
        w.where((cx - 6, y, z, cx + 6, y + 13, z), lambda x, py, _: np.abs(x - cx) <= half + 1 - np.maximum(0, py - y - 5) * 0.75, block)
        w.where((cx - 6, y, z, cx + 6, y + 13, z), lambda x, py, _: np.abs(x - cx) <= half - np.maximum(0, py - y - 4) * 0.75, "air")
    w.where((cx - 3, y, south, cx + 3, y + 8, front), lambda x, py, _: np.abs(x - cx) <= 2 - np.maximum(0, py - y - 4) * 0.75, "air")
    for s in (-1, 1):
        w.set(cx + s * 4, y, front + 4, "polished_blackstone")
        w.set(cx + s * 4, y + 1, front + 4, "polished_blackstone_wall")
        w.set(cx + s * 4, y + 2, front + 4, "lantern[hanging=false]")

    # The great steeple over the crossing
    base = y + nave - 1
    w.fill(cx - 5, base, -75, cx + 5, base + 20, -65, wall)
    w.fill(cx - 4, base - 1, -74, cx + 4, base + 5, -66, "air")
    for sx in (-1, 1):
        for sz in (-1, 1):
            px, pz = cx + sx * 6, -70 + sz * 6
            w.fill(px, base, pz, px, base + 21, pz, "tuff_bricks")
            w.fill(cx + sx * 6, base, -70 + sz * 5, cx + sx * 6, base + 19, -70 + sz * 5, "deepslate_bricks")
            w.fill(cx + sx * 5, base, -70 + sz * 6, cx + sx * 5, base + 19, -70 + sz * 6, "deepslate_bricks")
            spire(w, px, pz, base + 22, 1.6, 11, SLATE, 2)
    for side, (dx, dz) in SIDES.items():
        for a in (-2, 2):
            window(w, cx + dx * 5 + abs(dz) * a, base + 10, -70 + dz * 5 + abs(dx) * a, side, 8, 3, GOLD, "polished_deepslate")
    for level in (base + 7, base + 20):
        w.walls(cx - 6, level, -76, cx + 6, level, -64, "polished_tuff_slab[type=top]")
    w.fill(cx - 5, base + 21, -75, cx + 5, base + 21, -65, wall)

    def needle(x, py, z):
        t = (py - base - 22) / 34
        a, b = np.abs(x - cx), np.abs(z + 70)
        return np.maximum(np.maximum(a, b), (a + b) * 0.72) <= np.maximum(5.6 * (1 - t) ** 1.12, 0.4)

    w.where((cx - 7, base + 22, -77, cx + 7, base + 55, -63), needle, SLATE)
    for side, (dx, dz) in SIDES.items():  # small lights in the needle
        for level, r in ((base + 25, 4), (base + 34, 3)):
            _slit(w, cx + dx * r, level, -70 + dz * r, side, 3, GOLD)
    for k, block in enumerate(("polished_blackstone", "polished_blackstone_wall", "nether_brick_fence", "end_rod[facing=up]")):
        w.set(cx, base + 56 + k, -70, block)

    # Inside: pillars, ribs, benches, an altar in coloured light
    for z in (-50, -57, -63, -77, -83):
        for s in (-1, 1):
            w.fill(cx + s * 5, y, z, cx + s * 5, y + aisle + 3, z, "polished_basalt[axis=y]")
            w.set(cx + s * 5, y, z, "polished_blackstone")
            w.set(cx + s * 5, y + 7, z, "ochre_froglight")
            for k in range(5):  # ribs that meet over the nave
                w.set(cx + s * (5 - k), y + nave - 6 + min(k, 4), z, "polished_deepslate")
        w.set(cx, y + nave - 2, z, "polished_deepslate")
        w.fill(cx, y + 17, z, cx, y + nave - 3, z, "iron_chain[axis=y]")
        w.set(cx, y + 16, z, "lantern[hanging=true]")
    for z in range(-61, -46, 2):
        for s in (-1, 1):
            w.fill(cx + s * 2, y, z, cx + s * 4, y, z, "dark_oak_stairs[facing=south]", only="air")
    w.fill(cx - 1, y, -84, cx + 1, y, south + 2, "purple_carpet", only="air")
    w.cylinder(cx, north, y, y, 6.4, "polished_blackstone_bricks")
    w.fill(cx - 2, y, north + 6, cx + 2, y, north + 6, "polished_blackstone_brick_stairs[facing=north]")
    w.fill(cx - 2, y + 1, north, cx + 2, y + 1, north, "chiseled_polished_blackstone")
    for a in (-2, 0, 2):
        w.set(cx + a, y + 2, north, "candle[candles=4,lit=true]")
    for s in (-1, 1):
        w.fill(cx + s * 4, y + 1, north - 1, cx + s * 4, y + 3, north - 1, "polished_blackstone_wall")
        w.set(cx + s * 4, y + 4, north - 1, "sea_lantern")
        for z in (-54, -81):
            w.set(cx + s * 8, y + aisle - 2, z, "lantern[hanging=true]")


def _great_window(w, x, y, z, side, width, height, glass):
    """A window of three pointed lights and a round one above."""
    dx, dz = SIDES[side]
    half = width // 2
    for a in range(-half, half + 1):
        for k in range(height):
            slope = max(0, k - height + half + 3)
            if abs(a) > half - slope * 0.8:
                continue
            frame = a in (-2, 2) and k < height - 6 or k in (height - 7,) or abs(a) == half
            block = "polished_deepslate" if frame else glass[((a + half) // 3 + k // 5) % 5][0]
            w.set(x, y + k, z + a, block)
    for k in range(0, height - 4, 5):
        w.fill(x - dx, y + k, z - half, x - dx, y + k, z + half, "pearlescent_froglight")
    w.fill(x + dx, y - 1, z - half, x + dx, y - 1, z + half, f"polished_deepslate_stairs[facing={OPPOSITE[side]},half=top]")


# --- the ring and the statue ---

def statue(w):
    cx, cz, y = -66, -112, 87
    w.reserve(cx - 25, cz - 24, cx + 25, cz + 24)
    stone = Mix({"deepslate_bricks": 5, "cracked_deepslate_bricks": 2, "blackstone": 2, "tuff_bricks": 2, "cobbled_deepslate": 2, "mossy_cobblestone": 1}, 41)
    floor = Mix({"polished_tuff": 3, "tuff_bricks": 3, "cobbled_deepslate": 2, "grass_block": 2, "moss_block": 1}, 42)
    w.where((cx - 22, 86, cz - 22, cx + 22, 86, cz + 22), lambda x, _, z: np.hypot(x - cx, z - cz) < 21.6, floor, only="solid")
    w.where((cx - 23, 80, cz - 23, cx + 23, 86, cz + 23), lambda x, _, z: (np.hypot(x - cx, z - cz) < 22.6), stone, only="air")

    openings = [math.atan2(18, -4), math.atan2(-2, 20), math.atan2(-20, 6)]  # to the cathedral, the forge and the hand
    bays = 24

    def ring(x, py, z):
        d, angle = np.hypot(x - cx, z - cz), np.arctan2(z - cz, x - cx)
        turn = angle / math.tau * bays
        bay = np.floor(turn).astype(int) % bays
        across = np.abs(turn % 1 - 0.5) * 2  # 0 in the middle of a bay, 1 at its pillars
        # Each bay is broken off at another height
        height = 4 + 10 * _hash(bay, 1, 7, 3) + 3.0 * _hash(x // 2, 5, z // 2, 8) - 2 + 4.5 * (across > 0.62)
        level = py - y
        solid = (d >= 18.2) & (d < 21.4) & (level < height)
        for foot, tall in ((0, 6), (9, 6)):
            wide = 0.6 - 0.09 * np.maximum(0, level - foot - 3)
            solid = solid & ~((level >= foot) & (level < foot + tall) & (across < wide))
        inner = (d >= 16.6) & (d < 18.2) & (level < np.minimum(3, height))  # a bench all around
        outer = (d >= 21.4) & (d < 22.5) & (across > 0.72) & (level < height * 0.75)
        ledge = (d >= 17.6) & (d < 22.2) & ((level == 8) | (level == 17)) & (level < height)
        solid = solid | inner | outer | ledge
        for opening in openings:
            solid = solid & ~(np.abs(np.angle(np.exp(1j * (angle - opening)))) < 0.19)
        return solid

    w.where((cx - 23, y, cz - 23, cx + 23, y + 26, cz + 23), ring, stone)
    for n in range(26):  # rubble
        a, r = _hash(n, 1, 1, 1) * math.tau, 10 + _hash(n, 2, 1, 1) * 6
        x, z = round(cx + math.cos(a) * r), round(cz + math.sin(a) * r)
        w.set(x, y, z, ("cobbled_deepslate", "deepslate_brick_slab[type=bottom]", "deepslate_brick_stairs[facing=east]", "tuff_brick_wall")[n % 4])
    for opening in openings:
        for s in (-0.25, 0.25):
            x, z = round(cx + math.cos(opening + s) * 16), round(cz + math.sin(opening + s) * 16)
            lamp(w, x, y, z)

    # The plinth
    for k, (radius, block) in enumerate(((8.6, "polished_deepslate"), (7.6, stone), (7.0, stone), (7.0, stone), (7.6, "polished_deepslate"))):
        w.cylinder(cx, cz, y + k, y + k, radius, block)
    base = y + 5
    names = ["waxed_oxidized_copper", "waxed_oxidized_cut_copper", "waxed_weathered_copper", "dark_prismarine", "prismarine_bricks", "waxed_weathered_cut_copper"]
    ids = np.array([w.id(n) for n in names], np.uint16)

    def copper(x, py, z):
        streak = _hash(x // 2, py // 5, z // 2, 9) * 0.7 + _hash(x, py, z, 2) * 0.3
        return ids[np.searchsorted([0.46, 0.6, 0.72, 0.8, 0.92], streak)]

    dark = lambda x, py, z: ids[np.where(_hash(x, py, z, 6) < 0.6, 3, 5)]

    # A robe with folds: wide at the hem, slim at the waist, broad at the shoulders
    def robe(x, py, z):
        level = py - base
        angle = np.arctan2(z - cz, (x - cx))
        waist = np.interp(level, [0, 3, 13, 18, 23, 26, 28], [6.0, 5.4, 3.9, 3.5, 4.6, 4.3, 1.8])
        fold = 1 + 0.12 * np.cos(9 * angle + level * 0.05) * np.clip(1 - level / 20, 0, 1)
        return np.hypot((x - cx) / 1.12, (z - cz) / 0.8) <= waist * fold

    w.where((cx - 9, base, cz - 8, cx + 9, base + 28, cz + 8), robe, copper)
    # The cape falls behind it
    w.where((cx - 9, base, cz - 9, cx + 9, base + 25, cz - 2),
            lambda x, py, z: (np.abs(x - cx) < 7.4 - (py - base) * 0.11) & (np.abs(z - (cz - 6.2 + (py - base) * 0.14 + 0.1 * (x - cx) ** 2 * 0.5)) < 1.1), dark)
    # Stole and belt
    w.where((cx - 2, base + 1, cz, cx + 2, base + 24, cz + 8), lambda x, py, z: (np.abs(np.abs(x - cx) - 1.6) < 0.7) & ~robe(x, py, z + 1) & robe(x, py, z), dark)
    w.where((cx - 6, base + 17, cz - 5, cx + 6, base + 18, cz + 5), robe, dark)
    # Head with hood, beard and crown
    hy = base + 31
    w.ellipsoid(cx, hy, cz - 0.4, 3.4, 4.0, 3.5, dark)
    w.where((cx - 2, hy - 3, cz + 1, cx + 2, hy + 2, cz + 4), lambda x, py, z: np.hypot((x - cx) / 2.3, (py - hy + 0.3) / 3.0) <= 1, "air")
    w.ellipsoid(cx, hy, cz + 0.6, 2.1, 2.9, 2.4, copper)
    for s in (-1, 1):
        w.set(cx + s, hy + 1, cz + 3, "dark_prismarine")
        w.set(cx + s, hy + 1, cz + 2, "verdant_froglight")
    w.set(cx + 1, hy + 1, cz + 3, "air")
    w.set(cx - 1, hy + 1, cz + 3, "air")
    w.tube([(cx, hy - 2, cz + 2.6, 1.5), (cx, hy - 5.5, cz + 3.8, 1.0), (cx, hy - 8, cz + 3.8, 0.5)], copper)
    for n in range(8):
        a = n * math.tau / 8
        px, pz = round(cx + math.cos(a) * 3.1), round(cz - 0.4 + math.sin(a) * 3.1)
        w.fill(px, hy + 2, pz, px, hy + (5 if n % 2 == 0 else 4), pz, "waxed_oxidized_cut_copper")
    # The right arm holds an amulet up to the sky
    shoulder = base + 24
    w.tube([(cx - 4, shoulder, cz, 2.3), (cx - 9, shoulder + 3, cz + 1.5, 2.0), (cx - 11, shoulder + 10, cz + 2.5, 1.3), (cx - 11, shoulder + 12, cz + 2.5, 1.1)], copper)
    w.tube([(cx - 8, shoulder + 2, cz + 1, 2.2), (cx - 9, shoulder - 5, cz + 1, 1.5), (cx - 9, shoulder - 9, cz + 1, 0.6)], dark)  # the sleeve
    ax, ay, az = cx - 11, shoulder + 17, cz + 3
    w.where((ax - 4, ay - 4, az, ax + 4, ay + 4, az), lambda x, py, z: (np.hypot(x - ax, py - ay) <= 3.6) & (np.hypot(x - ax, py - ay) > 2.3), "waxed_oxidized_cut_copper")
    w.where((ax - 1, ay - 1, az, ax + 1, ay + 1, az), lambda x, py, z: np.abs(x - ax) + np.abs(py - ay) <= 1, "verdant_froglight")
    w.fill(ax, ay - 4, az, ax, ay - 3, az, "waxed_oxidized_cut_copper")
    for a, b in ((-2, 0), (2, 0), (0, 2), (0, -2)):
        w.set(ax + a, ay + b, az, "waxed_oxidized_copper_grate")
    # The left hand holds an open book
    w.tube([(cx + 4, shoulder, cz, 2.3), (cx + 7.5, shoulder - 6, cz + 2, 1.9), (cx + 5.5, shoulder - 7, cz + 8, 1.2)], copper)
    w.tube([(cx + 7.5, shoulder - 6, cz + 2, 2.0), (cx + 8, shoulder - 11, cz + 2, 1.3), (cx + 8, shoulder - 14, cz + 2, 0.5)], dark)
    bx, by, bz = cx + 5, shoulder - 6, cz + 9
    for a in range(-5, 6):  # tilted towards those who look up, pages lit by the sky
        for level in range(8):
            z = bz + abs(a) // 2 - level // 3
            page = 0 < abs(a) < 5 and 0 < level < 7
            w.set(bx + a, by + level, z, "calcite" if page and level % 2 else "diorite" if page else "dark_prismarine")
            w.set(bx + a, by + level, z - 1, "dark_prismarine")


def build(world):
    town(world)
    cathedral(world)
    statue(world)
