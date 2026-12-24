"""The live effects of the ores: how a model describes them, and where their quads are at a moment.

The looks themselves are in src/client/resources/assets/rex/shaders/include/ore_fx.glsl. quads() mirrors OreFx.java.
"""
import math

import numpy as np

LOOKS = {"glow": 0, "star": 1, "orb": 2, "ring": 3, "smoke": 4, "flame": 5, "rays": 6, "bolt": 7, "spark": 8, "bubble": 9, "hexagon": 10, "shard": 11,
         "snowflake": 12, "glyph": 13, "square": 14, "crescent": 15, "leaf": 16, "orbit": 17, "aura": 18, "beam": 19,
         "plasma": 30, "veins": 31, "glitter": 32, "swirl": 33, "rim": 34, "caustic": 35, "sheen": 36, "rainbow": 37, "light": 38}
MOTIONS = ("still", "rise", "fall", "drift", "out", "in", "orbit", "vortex")
AREAS = ("surface", "inside", "center", "top")
SIDES = ("down", "up", "north", "south", "west", "east")
NORMALS = np.array(((0, -1, 0), (0, 1, 0), (0, 0, -1), (0, 0, 1), (-1, 0, 0), (1, 0, 0)), float)
# To the right and up on each side, as seen from outside
RIGHT = np.array(((1, 0, 0), (1, 0, 0), (-1, 0, 0), (1, 0, 0), (0, 0, 1), (0, 0, -1)), float)
UP = np.array(((0, 0, 1), (0, 0, -1), (0, 1, 0), (0, 1, 0), (0, 1, 0), (0, 1, 0)), float)
CORNERS = ((-1, -1), (1, -1), (1, 1), (-1, 1))


def _hex(c):
    c = c.lstrip("#").lower()
    assert len(c) == 6 and int(c, 16) >= 0, c
    return c


class Effects:
    """Mixed into Ore. Every call adds one layer, drawn in this order."""

    def _fx(self, kind, look, a, b, strength, p, forward, **more):
        a = [a] if isinstance(a, str) else list(a)
        b = a if b is None else [b] if isinstance(b, str) else list(b)
        assert 0 < strength <= 1 and all(0 <= x <= 1 for x in p), (strength, p)
        self.fx.append({"kind": kind, "look": LOOKS[look], "a": [_hex(c) for c in a], "b": [_hex(c) for c in b], "strength": float(strength),
                        "p": [float(p[0]), float(p[1])], "forward": float(forward), **more})
        return self

    def flare(self, look, a, b=None, size=0.5, at=(0, 0, 0), p=(0.5, 0.5), strength=1.0, spin=0.0, pulse=0.0, forward=0.95, orbit=None, upright=False, behind=False, angle=0.0):
        """A picture that always faces the player: glow, star, orb, rays, smoke, flame, aura, beam or a small shape.

        size: half its width in blocks, or (half width, half height). at: from the middle of the block. spin: degrees a second, starting at angle.
        pulse: 0 to 1, how much it grows and shrinks. forward: how many blocks closer it counts than it is, so that the rock beside
        the ore doesn't cut it off. orbit: (radius, tilt x, tilt z, seconds) makes it run around `at`.
        upright: stays vertical, for flames and beams. behind: spares the sides of the block, for fog around a full cube. Only at (0, 0, 0).
        """
        size = [float(x) for x in np.broadcast_to(size, 2)]
        return self._fx("flare", look, a, b, strength, p, forward, size=size, at=[float(x) for x in at], spin=float(spin), pulse=float(pulse),
                        orbit=[float(x) for x in orbit] if orbit else None, upright=bool(upright), behind=bool(behind), angle=float(angle))

    def disc(self, look, a, b=None, size=0.95, at=(0, 0, 0), tilt=(0, 0), turn=0.0, p=(0.5, 0.5), strength=1.0, forward=0.95, hide=0.5):
        """A flat picture in space: ring (many streaks) or orbit (one bright spot with a tail), also rays, glow or a shape.

        tilt: degrees about x and then z, from lying flat. turn: degrees a second about the vertical.
        hide: how large the ore is that hides a part of its far half, in blocks from the middle. 0 for see-through ones.
        """
        return self._fx("disc", look, a, b, strength, p, forward, size=float(size), at=[float(x) for x in at], tilt=[float(x) for x in tilt], turn=float(turn), hide=float(hide))

    def sides(self, look, a, b=None, p=(0.5, 0.5), strength=1.0, grow=0.004, half=0.5):
        """On every side of the block that can be seen: plasma, veins, glitter, swirl, rim, caustic, sheen, rainbow or light.

        half: from the middle to the side, for blocks with a smaller cube. grow: how far in front of the side.
        """
        return self._fx("sides", look, a, b, strength, p, 0.0, half=float(half) + float(grow))

    def swarm(self, look, a, b=None, count=6, size=(0.03, 0.07), life=(1.5, 3.0), motion="drift", speed=0.2, area="surface", p=(0.5, 0.5), strength=1.0,
              spin=0.0, stretch=1.0, forward=0.95):
        """Many small ones that come and go: spark, star, glow, smoke, flame or a shape. a and b: one colour or several to pick from.

        life in seconds, speed in blocks a second. stretch: longer along the way they fly, best with spark and p=(x, 1).
        """
        assert motion in MOTIONS and area in AREAS, (motion, area)
        size, life = np.broadcast_to(size, 2), np.broadcast_to(life, 2)
        return self._fx("swarm", look, a, b, strength, p, forward, count=int(count), size=[float(x) for x in size], life=[float(x) for x in life], motion=motion,
                        speed=float(speed), area=area, spin=float(spin), stretch=float(stretch))

    def bolts(self, a, b=None, count=2, reach=(0.5, 0.8), width=0.3, p=(0.6, 0.5), strength=1.0, forward=0.95):
        """Lightning that jumps from the block outwards. reach: how far from the middle it starts and ends."""
        return self._fx("bolts", "bolt", a, b, strength, p, forward, count=int(count), reach=[float(x) for x in reach], width=float(width))


def _color(c):
    return [int(c[i:i + 2], 16) / 255 for i in (0, 2, 4)]


def _random(*key):
    return np.random.default_rng([int(k) & 0xFFFFFFFF for k in key])


def _turn(v, axis, degrees):
    angle = math.radians(degrees)
    c, s = math.cos(angle), math.sin(angle)
    x, y, z = v
    return np.array({"x": (x, c * y - s * z, s * y + c * z), "y": (c * x + s * z, y, -s * x + c * z), "z": (c * x - s * y, s * x + c * y, z)}[axis])


def quads(layers, block, eye, right, up, t, open_=range(6), seed=1):
    """All quads as rows of 19 numbers for each corner: position, colour, uv, look and seed, size and forward, settings, second colour.

    block: the middle of the ore. Everything is relative to eye. right and up are those of the camera.
    """
    rows = []
    middle = np.asarray(block, float) - eye
    distance = np.linalg.norm(middle)

    def quad(layer, center, r, u, seed_, a, b, strength, size=0.0, half=0, angle=0.0):
        depth = max(int(middle @ np.cross(up, right) * (1 - min(layer["forward"] / distance, 0.5)) * 100), 6) if layer["forward"] else 0
        view = center / np.linalg.norm(center)
        for x, y in CORNERS:
            rows.append([*(center + x * r + y * u), *a, strength, x, y, layer["look"] | half, int(seed_ * 100), int(size * 1000), depth, *layer["p"], *b,
                         view @ (x * r + y * u) if layer["kind"] in ("disc", "front") else angle])

    def not_behind(place):
        behind = place @ middle / distance
        beside = math.sqrt(max(place @ place - behind * behind, 0))
        return 1 if behind <= 0 else min(max((beside - 0.35) / 0.15, 0), 1)

    for index, layer in [*enumerate(layers), *((i, {**layer, "kind": "front"}) for i, layer in enumerate(layers) if layer["kind"] == "disc")]:
        rng = _random(seed, index)
        phase = rng.random() * 100
        a, b, strength, kind = _color(layer["a"][0]), _color(layer["b"][0]), layer["strength"], layer["kind"]
        if kind == "flare":
            place = np.array(layer["at"], float)
            if layer["orbit"]:
                radius, tx, tz, seconds = layer["orbit"]
                angle = (t / seconds + phase) * math.tau
                place = place + _turn(_turn((radius * math.cos(angle), 0, -radius * math.sin(angle)), "x", tx), "z", tz)
            center = middle + place
            w, h = np.array(layer["size"]) * (1 + layer["pulse"] * 0.35 * math.sin(t * 2.4 + phase))
            r, u = right, up
            if layer["upright"]:
                r = np.cross(center, (0, 1, 0)) if abs(center[0]) + abs(center[2]) > 1e-3 else right
                r, u = r / np.linalg.norm(r), np.array((0, 1.0, 0))
            angle = math.radians(layer["angle"] + layer["spin"] * t)
            c, s = math.cos(angle), math.sin(angle)
            quad(layer, center, (r * c + u * s) * w, (u * c - r * s) * h, phase % 40, a, b, strength * (not_behind(place) if layer["orbit"] else 1), w,
                 sum(1 << side for side in open_) << 8 | (3 << 6 if layer["behind"] else 0), angle)
        elif kind in ("disc", "front"):
            x, z = (_turn(_turn(_turn(v, "x", layer["tilt"][0]), "z", layer["tilt"][1]), "y", layer["turn"] * t) * layer["size"] for v in ((1, 0, 0), (0, 0, -1)))
            center = middle + layer["at"]
            facing = abs(np.cross(x, z) @ center) / np.linalg.norm(center) / layer["size"] ** 2
            half = 2 << 6 if kind == "front" else 1 << 6 | int(layer["hide"] * 100) << 8
            quad(layer, center, x, z, phase % 40, a, b, strength * min(facing / 0.2, 1), layer["size"], half)
        elif kind == "sides":
            for side in open_:
                quad(layer, middle + NORMALS[side] * layer["half"], RIGHT[side] * layer["half"], UP[side] * layer["half"], side + 6 * int(phase % 40), a, b, strength)
        elif kind == "swarm":
            for i in range(layer["count"]):
                own = _random(seed, index, i)
                life = layer["life"][0] + own.random() * (layer["life"][1] - layer["life"][0])
                run = t / life + own.random()
                now = _random(seed, index, i, math.floor(run))
                part = run % 1
                age = part * life
                side = list(open_)[now.integers(len(open_))]
                away = NORMALS[side]
                place = now.random(3) - 0.5
                if layer["area"] == "surface":
                    place = place - away * (place @ away) + away * 0.52
                elif layer["area"] == "center":
                    place = place * 0
                elif layer["area"] == "top":
                    place[1], away = 0.52, NORMALS[1]
                way = now.normal(size=3)
                way /= np.linalg.norm(way)
                speed = layer["speed"]
                fly = {"rise": (0, speed, 0), "fall": (0, -speed, 0), "out": away * speed, "in": -away * speed, "drift": way * speed}.get(layer["motion"], (0, 0, 0))
                fly = np.array(fly, float)
                if layer["area"] == "center" and layer["motion"] in ("out", "in"):
                    fly = way * speed * (1 if layer["motion"] == "out" else -1)
                if layer["motion"] in ("orbit", "vortex"):
                    radius = 0.62 + 0.4 * now.random()
                    if layer["motion"] == "vortex":
                        radius *= 1 - 0.65 * part
                    angle = now.random() * math.tau + speed / 0.8 * age
                    lift = speed * 0.5 * age if layer["motion"] == "vortex" else 0
                    place = np.array((radius * math.cos(angle), place[1] + lift, -radius * math.sin(angle)))
                    fly = np.array((-math.sin(angle), 0.4 if lift else 0, -math.cos(angle))) * speed
                elif layer["motion"] == "in":
                    place = place - fly * (life - age)
                else:
                    place = place + fly * age
                if layer["motion"] == "rise":
                    place = place + np.array((math.sin(age * 2 + i), 0, math.cos(age * 1.7 + i))) * 0.06
                center = middle + place
                size = layer["size"][0] + now.random() * (layer["size"][1] - layer["size"][0])
                fade = min(part / 0.2, (1 - part) / 0.35, 1) * not_behind(place)
                r, u = right, up
                if layer["stretch"] > 1 and np.linalg.norm(fly) > 1e-6:
                    view = center / np.linalg.norm(center)
                    r = fly - view * (fly @ view)
                    if np.linalg.norm(r) > 1e-6:
                        r = r / np.linalg.norm(r)
                        u = np.cross(view, r)
                        r = r * layer["stretch"]
                    else:
                        r = right
                else:
                    angle = math.radians(layer["spin"] * age * (1 if i % 2 else -1)) + (now.random() * math.tau if layer["spin"] else 0)
                    r, u = right * math.cos(angle) + up * math.sin(angle), up * math.cos(angle) - right * math.sin(angle)
                pick = now.integers(1 << 16)
                quad(layer, center, r * size, u * size, now.random() * 40, _color(layer["a"][pick % len(layer["a"])]), _color(layer["b"][pick % len(layer["b"])]), strength * fade, size)
        elif kind == "bolts":
            for i in range(layer["count"]):
                now = _random(seed, index, i, math.floor(t * 2.5 + i * 0.37))
                way = now.normal(size=3)
                way /= np.linalg.norm(way)
                end = way + 0.6 * now.normal(size=3)
                end /= np.linalg.norm(end)
                from_, to = middle + way * layer["reach"][0], middle + end * layer["reach"][1]
                center = (from_ + to) / 2
                r = (to - from_) / 2
                u = np.cross(center, r)
                u = u / max(np.linalg.norm(u), 1e-6) * layer["width"]
                quad(layer, center, r, u, now.random() * 40, a, b, strength)
    return np.array(rows, np.float32).reshape(-1, 19)
