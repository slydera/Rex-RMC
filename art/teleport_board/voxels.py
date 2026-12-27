"""Small blocks on a grid, and wood that grows along lines. For the Teleportation Board, see build.py."""
import math

import numpy as np

from build_prism import V


def rects(cells):
    """Joins cells of the same colour to rectangles x0, y0, x1, y1, colour."""
    left, out = dict(cells), []
    for x, y in sorted(cells, key=lambda p: (p[1], p[0])):
        if (x, y) not in left:
            continue
        color, x1 = left[x, y], x
        while left.get((x1 + 1, y)) == color:
            x1 += 1
        y1 = y
        while all(left.get((i, y1 + 1)) == color for i in range(x, x1 + 1)):
            y1 += 1
        for i in range(x, x1 + 1):
            for j in range(y, y1 + 1):
                del left[i, j]
        out.append((x, y, x1 + 1, y1 + 1, color))
    return out


class Grid:
    """Blocks by their place, all of the same size. The block (0, 0, 0) starts at the origin."""
    def __init__(self, size):
        self.size, self.blocks = size, {}

    def box(self, a, b, color):
        """From one corner to another, without the last ones, in blocks of the grid. color can depend on the place."""
        for x in range(a[0], b[0]):
            for y in range(a[1], b[1]):
                for z in range(a[2], b[2]):
                    c = color(x, y, z) if callable(color) else color
                    if c:
                        self.blocks[x, y, z] = c

    def limb(self, points, radii, color, keep=None, over=False, steps=22, flat=1.0):
        """Wood along a smooth line through these points, in blocks of the world.

        color(o, along) gets the way out from the middle of the wood, 1 long at its skin, and how far along it is in blocks.
        """
        s = self.size
        line, rad = curve(points, radii, steps)
        length = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(line, axis=0), axis=1))])
        low = np.floor((line - rad[:, None]).min(axis=0) / s).astype(int) - 1
        high = np.ceil((line + rad[:, None]).max(axis=0) / s).astype(int) + 1
        for x in range(low[0], high[0]):
            near = np.abs(line[:, 0] - (x + .5) * s) < rad + s
            if not near.any():
                continue
            at, r, far = line[near], rad[near], length[near]
            for y in range(low[1], high[1]):
                for z in range(low[2], high[2]):
                    p = (x, y, z)
                    if keep and not keep(p) or not over and p in self.blocks:
                        continue
                    away = np.array([(x + .5) * s, (y + .5) * s, (z + .5) * s]) - at
                    away[:, 2] /= flat
                    d = np.sqrt((away ** 2).sum(axis=1)) / r
                    i = int(d.argmin())
                    if d[i] <= 1:
                        self.blocks[p] = color(away[i] / r[i], far[i])

    def mirror(self, axis=0):
        for p, c in list(self.blocks.items()):
            q = list(p)
            q[axis] = -1 - q[axis]
            self.blocks.setdefault(tuple(q), c)
        return self

    def without(self, *others):
        for other in others:
            for p in other.blocks:
                self.blocks.pop(p, None)
        return self

    def add_to(self, part, hidden=(), most=None, before=(), shift=(0, 0, 0)):
        """Adds the faces that show. hidden are other grids of the same size, whose blocks also hide faces. most is the longest side of a face.

        Faces that look at something close behind them, which is in before, are left out as well.
        """
        s, sides = self.size, {}
        for p, color in self.blocks.items():
            for axis in range(3):
                for sign in (1, -1):
                    q = list(p)
                    q[axis] += sign
                    q = tuple(q)
                    if q in self.blocks or any(q in g.blocks for g in hidden):
                        continue
                    if before and axis == 2 and sign * p[2] < 0 and any((p[0], p[1], p[2] + sign * k) in g.blocks for g in before for k in (2, 3, 4)):
                        continue
                    a, b = p[(axis + 1) % 3], p[(axis + 2) % 3]
                    # A wall is joined along y first
                    where = (a, b) if (axis + 1) % 3 == 1 else (b, a)
                    split = (where[0] // most, where[1] // most) if most else 0
                    sides.setdefault((axis, sign, p[axis], split), {})[where] = color
        for (axis, sign, at, _), cells in sides.items():
            up_first = (axis + 1) % 3 == 1
            for a0, b0, a1, b1, color in rects(cells):
                points = []
                for a, b in ((a0, b0), (a1, b0), (a1, b1), (a0, b1)):
                    p = V()
                    p[axis] = (at + (sign > 0)) * s
                    p[(axis + 1) % 3], p[(axis + 2) % 3] = (a * s, b * s) if up_first else (b * s, a * s)
                    points.append(p + V(shift))
                out = V()
                out[axis] = sign
                part.face(points, color, sum(points, V()) / 4 - out)


def curve(points, radii, steps):
    """A smooth line through points, and how thick it is."""
    p = np.array(points, float)
    p = np.vstack([2 * p[0] - p[1], p, 2 * p[-1] - p[-2]])
    line, rad = [], []
    for k in range(len(points) - 1):
        a, b, c, d = p[k:k + 4]
        for u in np.arange(0, 1, 1 / steps):
            line.append((b * 2 + (c - a) * u + (a * 2 - b * 5 + c * 4 - d) * u * u + (b * 3 - a - c * 3 + d) * u ** 3) / 2)
            rad.append(radii[k] + (radii[k + 1] - radii[k]) * u)
    return np.array(line + [p[-2]]), np.array(rad + [radii[-1]])


def bark(tones, grooves=3, light=(.1, .62, .78)):
    """Wood in clear bands: tones go from dark, away from the light, to light. A few grooves run along it, and always stay at their side."""
    def color(o, along):
        r = math.sqrt((o ** 2).sum()) + 1e-6
        lit = (o[0] * light[0] + o[1] * light[1] + o[2] * light[2]) / r
        turn = (math.atan2(o[2], o[0] + o[1] * .5) / math.tau + .04 * math.sin(along * 4)) * grooves % 1
        band = 0 if lit < -.2 else 1 if lit < .3 else 2 if lit < .82 else 3
        return tones[max(0, band - (turn < .16 * grooves / 3))]
    return color
