"""A big grid of Minecraft blocks, and simple tools to build in it.

Coordinates are world coordinates: x grows east, y up, z south. The World Tree stands at x = z = 0.
Blocks are written as in commands without the namespace, such as "stone" or "oak_stairs[facing=east,half=top]".
Those of the mod have it: "rex:smith_post[rotation=4]".
Fences, walls, panes, bars and stair corners connect by themselves when the game loads the world.
"""
import math

import numpy as np

MIN_X = MIN_Z = -208
SIZE = 416
MIN_Y = -1136
HEIGHT = 1456
MAX_Y = MIN_Y + HEIGHT - 1
GROUND = 64
AIR = 0

_TURN = {"north": "east", "east": "south", "south": "west", "west": "north"}


def parse(block):
    """"oak_stairs[facing=east]" -> ("oak_stairs", {"facing": "east"})"""
    if "[" not in block:
        return block, {}
    name, rest = block[:-1].split("[", 1)
    return name, dict(part.split("=") for part in rest.split(","))


def unparse(name, properties):
    return name + ("[" + ",".join(f"{k}={v}" for k, v in sorted(properties.items())) + "]" if properties else "")


def turned(block, turns):
    """The block turned clockwise (seen from above) by a number of quarter turns."""
    name, properties = parse(block)
    for _ in range(turns % 4):
        if properties.get("facing") in _TURN:
            properties["facing"] = _TURN[properties["facing"]]
        if properties.get("axis") in ("x", "z"):
            properties["axis"] = "z" if properties["axis"] == "x" else "x"
        if any(side in properties for side in _TURN):
            properties = {_TURN.get(k, k): v for k, v in properties.items()}
        if "rotation" in properties:
            properties["rotation"] = str((int(properties["rotation"]) + 4) % 16)
    return unparse(name, properties)


@np.errstate(over="ignore")
def _hash(x, y, z, seed=0):
    """A repeatable random number from 0 to 1 for each position. Takes numbers or arrays."""
    h = (np.asarray(x, np.int64) * 73856093) ^ (np.asarray(y, np.int64) * 19349663) ^ (np.asarray(z, np.int64) * 83492791) ^ (seed * 2654435761)
    h = (h ^ (h >> 13)) * 1274126177 & 0x7FFFFFFF
    h = (h ^ (h >> 16)) * 69069 & 0x7FFFFFFF
    return (h ^ (h >> 11)) % 100003 / 100003.0


class Mix:
    """Several blocks mixed at random: Mix({"stone": 3, "andesite": 1})."""

    def __init__(self, weights, seed=0):
        self.blocks = list(weights)
        self.edges = np.cumsum(list(weights.values())) / sum(weights.values())
        self.seed = seed


class World:
    def __init__(self):
        self.a = np.zeros((SIZE, HEIGHT, SIZE), np.uint16)  # [x, y, z]
        self.palette = ["air"]
        self._ids = {"air": 0}
        # The y of the top terrain block of each column, or MIN_Y where there is no land
        self.height = np.full((SIZE, SIZE), MIN_Y, np.int32)
        # Columns where the scenery (trees, flowers, grass) must not go
        self.reserved = np.zeros((SIZE, SIZE), bool)

    # --- single blocks ---

    def id(self, block):
        if isinstance(block, (int, np.integer)):
            return int(block)
        name, properties = parse(block)
        key = unparse(name, properties)
        if key not in self._ids:
            self._ids[key] = len(self.palette)
            self.palette.append(key)
        return self._ids[key]

    def ids(self, block, x, y, z):
        """The palette index for each position. The block can be a name, a Mix or a function of (x, y, z) arrays."""
        if isinstance(block, Mix):
            numbers = np.array([self.id(b) for b in block.blocks], np.uint16)
            return numbers[np.minimum(np.searchsorted(block.edges, _hash(x, y, z, block.seed)), len(numbers) - 1)]
        if callable(block):
            return block(x, y, z)
        return np.uint16(self.id(block))

    @staticmethod
    def inside(x, y, z):
        return MIN_X <= x < MIN_X + SIZE and MIN_Y <= y <= MAX_Y and MIN_Z <= z < MIN_Z + SIZE

    def set(self, x, y, z, block):
        x, y, z = int(x), int(y), int(z)
        if self.inside(x, y, z):
            self.a[x - MIN_X, y - MIN_Y, z - MIN_Z] = self.ids(block, x, y, z)

    def get(self, x, y, z):
        """The block's name with its properties."""
        x, y, z = int(x), int(y), int(z)
        return self.palette[self.a[x - MIN_X, y - MIN_Y, z - MIN_Z]] if self.inside(x, y, z) else "air"

    def is_air(self, x, y, z):
        return self.get(x, y, z) == "air"

    def ground(self, x, z):
        """The y of the top terrain block. Things stand at ground + 1."""
        return int(self.height[int(x) - MIN_X, int(z) - MIN_Z])

    # --- shapes; every range includes both ends ---

    def region(self, x0, y0, z0, x1, y1, z1):
        """A view of the blocks in a box, cut to the world, and the coordinates of each (x, y, z arrays)."""
        x0, x1 = max(int(min(x0, x1)), MIN_X), min(int(max(x0, x1)), MIN_X + SIZE - 1)
        y0, y1 = max(int(min(y0, y1)), MIN_Y), min(int(max(y0, y1)), MAX_Y)
        z0, z1 = max(int(min(z0, z1)), MIN_Z), min(int(max(z0, z1)), MIN_Z + SIZE - 1)
        view = self.a[x0 - MIN_X:x1 + 1 - MIN_X, y0 - MIN_Y:y1 + 1 - MIN_Y, z0 - MIN_Z:z1 + 1 - MIN_Z]
        grid = np.meshgrid(np.arange(x0, x0 + view.shape[0]), np.arange(y0, y0 + view.shape[1]), np.arange(z0, z0 + view.shape[2]), indexing="ij")
        return view, grid

    def where(self, box, test, block, only=None):
        """Sets the blocks of box = (x0, y0, z0, x1, y1, z1) for which test(x, y, z) is true.

        only: None for all, "air" to keep what is there, or "solid" to replace only what is there.
        """
        view, (x, y, z) = self.region(*box)
        if view.size == 0:
            return
        mask = np.broadcast_to(test(x, y, z), view.shape)
        if only == "air":
            mask = mask & (view == 0)
        elif only == "solid":
            mask = mask & (view != 0)
        chosen = self.ids(block, x, y, z)
        view[mask] = chosen[mask] if np.ndim(chosen) else chosen

    def fill(self, x0, y0, z0, x1, y1, z1, block, only=None):
        self.where((x0, y0, z0, x1, y1, z1), lambda x, y, z: np.True_, block, only)

    def walls(self, x0, y0, z0, x1, y1, z1, block):
        """The four sides of a box, without floor and ceiling."""
        x0, x1, z0, z1 = min(x0, x1), max(x0, x1), min(z0, z1), max(z0, z1)
        self.where((x0, y0, z0, x1, y1, z1), lambda x, y, z: (x == x0) | (x == x1) | (z == z0) | (z == z1), block)

    def cylinder(self, cx, cz, y0, y1, radius, block, inner=0.0, only=None):
        """An upright cylinder, or a ring if inner is more than 0."""
        def test(x, y, z):
            d = np.hypot(x - cx, z - cz)
            return (d <= radius) & (d >= inner)
        r = math.ceil(radius)
        self.where((cx - r, y0, cz - r, cx + r, y1, cz + r), test, block, only)

    def cone(self, cx, cz, y0, y1, radius0, radius1, block, hollow=None, only=None):
        """An upright cone from radius0 at y0 to radius1 at y1. hollow is the thickness of its shell."""
        def test(x, y, z):
            t = (y - y0) / max(1, y1 - y0)
            d = np.hypot(x - cx, z - cz)
            r = radius0 + (radius1 - radius0) * t
            return (d <= r) & (True if hollow is None else d > r - hollow)
        r = math.ceil(max(radius0, radius1))
        self.where((cx - r, y0, cz - r, cx + r, y1, cz + r), test, block, only)

    def ellipsoid(self, cx, cy, cz, rx, ry, rz, block, only=None):
        self.where((cx - rx - 1, cy - ry - 1, cz - rz - 1, cx + rx + 1, cy + ry + 1, cz + rz + 1),
                   lambda x, y, z: ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 + ((z - cz) / rz) ** 2 <= 1.0, block, only)

    def tube(self, points, block, only=None, square=False):
        """A bent tube through points of (x, y, z, radius). square gives it an angular cross-section."""
        for (ax, ay, az, ar), (bx, by, bz, br) in zip(points, points[1:]):
            r = max(ar, br) + 1
            d = np.array([bx - ax, by - ay, bz - az], float)
            length2 = max(1e-6, float(d @ d))

            def test(x, y, z):
                t = np.clip(((x - ax) * d[0] + (y - ay) * d[1] + (z - az) * d[2]) / length2, 0, 1)
                dx, dy, dz = x - ax - t * d[0], y - ay - t * d[1], z - az - t * d[2]
                radius = np.maximum(ar + (br - ar) * t, 0.5)
                distance = np.maximum(np.maximum(np.abs(dx), np.abs(dy)), np.abs(dz)) if square else np.sqrt(dx * dx + dy * dy + dz * dz)
                return distance <= radius

            self.where((math.floor(min(ax, bx) - r), math.floor(min(ay, by) - r), math.floor(min(az, bz) - r),
                        math.ceil(max(ax, bx) + r), math.ceil(max(ay, by) + r), math.ceil(max(az, bz) + r)), test, block, only)

    def foundation(self, x0, z0, x1, z1, y, block):
        """Fills from y down to the land, so that nothing floats where the ground falls away."""
        for x in range(int(min(x0, x1)), int(max(x0, x1)) + 1):
            for z in range(int(min(z0, z1)), int(max(z0, z1)) + 1):
                if self.inside(x, y, z) and self.height[x - MIN_X, z - MIN_Z] > MIN_Y and self.ground(x, z) < y:
                    self.fill(x, self.ground(x, z) + 1, z, x, y, z, block)

    def reserve(self, x0, z0, x1, z1):
        """Keeps trees and plants out."""
        x0, x1, z0, z1 = min(x0, x1), max(x0, x1), min(z0, z1), max(z0, z1)
        self.reserved[max(0, int(x0) - MIN_X):max(0, int(x1) + 1 - MIN_X), max(0, int(z0) - MIN_Z):max(0, int(z1) + 1 - MIN_Z)] = True

    def local(self, x, y, z, turns=0):
        return Local(self, x, y, z, turns)


class Local:
    """Builds around an origin with its own directions, so that one house can face any way.

    turns are clockwise quarter turns: local south (+z) points south, west, north or east for 0, 1, 2 or 3.
    Facings in block names turn along.
    """

    def __init__(self, world, x, y, z, turns=0):
        self.w, self.x, self.y, self.z, self.turns = world, x, y, z, turns % 4

    def at(self, x, y, z):
        for _ in range(self.turns):
            x, z = -z, x
        return self.x + x, self.y + y, self.z + z

    def _block(self, block):
        if isinstance(block, Mix):
            mix = Mix({turned(b, self.turns): 1 for b in block.blocks}, block.seed)
            mix.blocks, mix.edges = [turned(b, self.turns) for b in block.blocks], block.edges
            return mix
        return turned(block, self.turns) if isinstance(block, str) else block

    def set(self, x, y, z, block):
        self.w.set(*self.at(x, y, z), self._block(block))

    def get(self, x, y, z):
        return self.w.get(*self.at(x, y, z))

    def fill(self, x0, y0, z0, x1, y1, z1, block, only=None):
        self.w.fill(*self.at(x0, y0, z0), *self.at(x1, y1, z1), self._block(block), only)

    def walls(self, x0, y0, z0, x1, y1, z1, block):
        a, b = self.at(x0, y0, z0), self.at(x1, y1, z1)
        self.w.walls(*a, *b, self._block(block))

    def gable(self, x0, z0, x1, z1, y, stairs, full, gable_wall=None, overhang=1):
        """A gable roof over a box whose ridge runs along local z. y is the first roof layer.

        stairs: name of the stairs without properties. full: the block for the ridge. gable_wall fills both ends.
        Returns the y of the ridge.
        """
        left, right, layer = x0 - overhang, x1 + overhang, y
        while left < right:
            for z in range(z0 - overhang, z1 + overhang + 1):
                self.set(left, layer, z, f"{stairs}[facing=east,half=bottom]")
                self.set(right, layer, z, f"{stairs}[facing=west,half=bottom]")
            if gable_wall is not None and right - left > 1:
                self.fill(left + 1, layer, z0, right - 1, layer, z0, gable_wall)
                self.fill(left + 1, layer, z1, right - 1, layer, z1, gable_wall)
            left, right, layer = left + 1, right - 1, layer + 1
        if left == right:
            self.fill(left, layer, z0 - overhang, left, layer, z1 + overhang, full)
            return layer
        return layer - 1
