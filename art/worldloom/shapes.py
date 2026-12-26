"""Colours and shapes that the knot and the gate share."""
import build_prism as kit
from build_prism import Part, V

# The six threads, the same as in the screen of the loom: clockwise from the top
THREADS = [(255, 74, 74), (255, 163, 58), (255, 226, 74), (91, 215, 91), (74, 168, 255), (180, 92, 255)]
WHITE, GOLD, GOLD_LIGHT, GOLD_DARK = (255, 255, 255), (217, 160, 58), (247, 215, 116), (138, 90, 28)


class Crisp(Part):
    """A part in which faces of the same direction have exactly the same shade. Lift makes all of them lighter."""
    def __init__(self, name, layer, pulse=False, lift=0.0, **options):
        super().__init__(name, layer, **options)
        if pulse:  # light runs through it, in the order in which its faces appear
            self.meta["pulse"] = True
        self.rng.uniform = lambda low, high: lift


def voxels(part, blocks, size, offset=(0, 0, 0)):
    """Small blocks from a dictionary of places and colours, without the faces that nobody can see."""
    for (x, y, z), color in blocks.items():
        middle = V((x, y, z)) * size + V(offset)
        for axis in range(3):
            for sign in (1, -1):
                out, a, b = V(), V(), V()
                out[axis], a[(axis + 1) % 3], b[(axis + 2) % 3] = sign, 1, 1
                if (x + int(out.x), y + int(out.y), z + int(out.z)) not in blocks:
                    part.face([middle + (out + a * i + b * j) * size / 2 for i, j in ((1, 1), (-1, 1), (-1, -1), (1, -1))], color, middle)
