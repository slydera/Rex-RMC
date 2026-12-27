#!/usr/bin/env python3
"""Builds the Prism of Chaos pickaxe and the five effect meshes.

Run with no arguments:  python3 art/build_prism.py
Writes art/prism_of_chaos.blend and src/client/resources/assets/rex/prism_meshes/*.json.
Set PREVIEW=1 to also render previews to /tmp/preview_*.png.

Shapes are described in Minecraft axes (Y up, in blocks), stored in Blender as
(x, -z, y) and exported from the Blender objects as (x, z, -y). That is a pure
rotation, so nothing is mirrored and the winding is kept.
"""
import json, math, os, random
import bpy
from mathutils import Matrix, Vector as V

ART = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(ART, "../src/client/resources/assets/rex/prism_meshes")
NAME = "prism_of_chaos"
TAU = math.tau

def mix(a, b, t):
    return tuple(x + (y - x) * t for x, y in zip(a, b))


class Part:
    def __init__(self, name, layer, tinted=False, spin=(0, 0, 0), pivot=(0, 0, 0), rainbow=False, seed=1):
        self.meta = dict(name=name, layer=layer, tinted=tinted, spin=list(spin), pivot=list(pivot), rainbow=rainbow)
        self.v, self.f, self.c = [], [], []
        self.rng = random.Random(seed)

    def face(self, pts, col, away=None):
        """col: one RGB(A) or one per vertex. The face is turned to point away from `away`."""
        pts = [V(p) for p in pts]
        cols = list(col) if isinstance(col[0], (tuple, list)) else [col] * len(pts)
        n = (pts[1] - pts[0]).cross(pts[2] - pts[0])
        if len(pts) == 4:
            n = (pts[2] - pts[0]).cross(pts[3] - pts[1])
        if n.length < 1e-9:
            return
        if away is not None and n.dot(sum(pts, V()) / len(pts) - V(away)) < 0:
            pts.reverse(); cols.reverse(); n = -n
        n.normalize()
        k = 1.0
        if self.meta["layer"] == "solid":  # baked facet shading
            k = self.shade(n)
        out = []
        for c in cols:
            a = c[3] if len(c) > 3 else 255
            out.append(tuple(max(0, min(255, x * k)) for x in c[:3]) + (a,))
        i = len(self.v)
        self.v += pts
        self.f.append(tuple(range(i, i + len(pts))))
        self.c.append(out)

    def shade(self, n):
        """How light a solid face with this normal is."""
        return 0.86 + 0.16 * n.y + 0.07 * n.x + self.rng.uniform(-.06, .06)

    def loft(self, rings, col, caps=(True, True)):
        """Skin between rings of equal size. col(i, j) -> colour(s) of a face."""
        mids = [sum((V(p) for p in r), V()) / len(r) for r in rings]
        get = col if callable(col) else (lambda i, j: col)
        for i in range(len(rings) - 1):
            a, b, n = rings[i], rings[i + 1], len(rings[i])
            mid = (mids[i] + mids[i + 1]) / 2
            for j in range(n):
                q = [a[j], a[(j + 1) % n], b[(j + 1) % n], b[j]]
                c = get(i, j)
                if (V(q[0]) - V(q[1])).length < 1e-6:
                    q = [q[0], q[2], q[3]]
                elif (V(q[2]) - V(q[3])).length < 1e-6:
                    q = q[:3]
                self.face(q, c if not isinstance(c[0], (tuple, list)) else c[:len(q)], mid)
        for on, r, m, o in ((caps[0], rings[0], mids[0], mids[1]), (caps[1], rings[-1], mids[-1], mids[-2])):
            if on and max((V(p) - m).length for p in r) > 1e-5:
                c = get(0 if r is rings[0] else len(rings) - 2, 0)
                c = c[0] if isinstance(c[0], (tuple, list)) else c
                for j in range(len(r)):
                    self.face([m, r[j], r[(j + 1) % len(r)]], c, o)

    def lathe(self, prof, n, col, at=(0, 0, 0), m=None, twist=0, caps=(True, True)):
        """Turn (y, radius) pairs round Y, then apply matrix m and move to `at`."""
        rings = []
        for i, (y, r) in enumerate(prof):
            ring = []
            for j in range(n):
                t = TAU * (j + .5) / n + i * twist
                p = V((r * math.cos(t), y, r * math.sin(t)))
                ring.append((m @ p if m else p) + V(at))
            rings.append(ring)
        self.loft(rings, col, caps)

    def tube(self, pts, r, n, col, flat=1.0):
        """Tube along a polyline lying in any plane; r may be a list."""
        pts = [V(p) for p in pts]
        rs = r if isinstance(r, list) else [r] * len(pts)
        rings = []
        for i, p in enumerate(pts):
            d = (pts[min(i + 1, len(pts) - 1)] - pts[max(i - 1, 0)]).normalized()
            s = d.cross(V((0, 0, 1)))
            s = (s if s.length > .05 else d.cross(V((1, 0, 0)))).normalized()
            u = s.cross(d)
            rings.append([p + s * rs[i] * math.cos(TAU * j / n) + u * rs[i] * flat * math.sin(TAU * j / n) for j in range(n)])
        self.loft(rings, col)

    def torus(self, R, r, n, k, col, m, at):
        at = V(at)
        ring = lambda i: [m @ V(((R + r * math.cos(TAU * j / k)) * math.cos(TAU * i / n), r * math.sin(TAU * j / k),
                                 (R + r * math.cos(TAU * j / k)) * math.sin(TAU * i / n))) + at for j in range(k)]
        for i in range(n):
            self.loft([ring(i), ring(i + 1)], (lambda _i, j, i=i: col(i, j)) if callable(col) else col, (False, False))

    def ico(self, r, col, at=(0, 0, 0), sub=1, squash=1.0):
        import bmesh
        bm = bmesh.new()
        bmesh.ops.create_icosphere(bm, subdivisions=sub, radius=r)
        for f in bm.faces:
            ps = [V((v.co.x, v.co.z * squash, -v.co.y)) + V(at) for v in f.verts]
            self.face(ps, [col(p - V(at)) for p in ps] if callable(col) else col, at)
        bm.free()

    def gem(self, at, h, r, n, col, m=None):
        self.lathe([(-h, 0), (0, r), (h, 0)], n, col, at, m)


# ---------------------------------------------------------------- the pick
BLACK = (34, 37, 47)
PLATE = (50, 55, 69)
GREY = (104, 108, 118)
LILAC = (156, 144, 222)
WHITE = (255, 255, 255)
RED, GREEN, BLUE, YELLOW = (255, 34, 38), (40, 255, 70), (44, 70, 255), (255, 226, 50)


def frame(deg):
    """Outward and sideways directions at an angle round the Y axis."""
    a = math.radians(deg)
    return V((math.cos(a), 0, math.sin(a))), V((-math.sin(a), 0, math.cos(a)))


def build_pick():
    solid, glow, glass = Part("body", "solid", seed=3), Part("lights", "glow"), Part("starlight", "translucent")
    UP = V((0, 1, 0))
    dark = lambda i, j: PLATE if (i + j) % 3 == 0 else BLACK

    # forked pommel with a grey collar
    solid.lathe([(-.30, .062), (-.27, .078), (-.215, .076), (-.18, .056)], 8, GREY)
    for s in (-1, 1):
        def ring(y, x0, x1, z):
            return [V((s * x0, y, z)), V((s * x1, y, z * .55)), V((s * x1, y, -z * .55)), V((s * x0, y, -z))]
        solid.loft([ring(-.2, .012, .078, .05), ring(-.27, .008, .102, .066), ring(-.4, .02, .108, .05),
                    ring(-.5, .045, .092, .026), ring(-.585, .066, .07, .002)], dark)

    # lilac grip, mottled like the original
    solid.lathe([(-.2 + .42 * i / 9, .05) for i in range(10)], 10,
                lambda i, j: mix(LILAC, (124, 112, 188), ((i * 7 + j * 5) % 6) / 6))

    # chunky angular collar, black neck and white ring
    solid.lathe([(.19, .062), (.205, .098), (.275, .115), (.325, .082), (.345, .05)], 6, dark)
    for k in range(3):
        o, t = frame(90 + 120 * k)
        solid.loft([[o * r + t * w * a + UP * (y + b) for a, b in ((-1, -.02), (1, -.02), (1, .02), (-1, .02))]
                    for r, w, y in ((.07, .05, .25), (.13, .042, .27), (.15, .02, .325))], dark)
    solid.lathe([(.34, .034), (.425, .034)], 8, BLACK)
    glow.lathe([(.362, .036), (.366, .052), (.382, .052), (.386, .036)], 12, (232, 236, 246))

    # marbled sphere with four striped spikes, turning together
    SY = .52
    spin = dict(spin=(0, 40, 0), pivot=(0, SY, 0))
    ball, stripes = Part("prism_core", "glow", **spin), Part("spike_stripes", "solid", seed=8, **spin)
    def marble(p):
        w = math.sin(p.x * 61 + 2 * math.sin(p.y * 57)) + math.sin(p.z * 67 + p.y * 49)
        return mix((30, 96, 245), (50, 255, 165), max(0, min(1, .5 + w * .55))) if w < 1.2 else (225, 255, 255)
    ball.ico(.108, marble, (0, SY, 0), 2)
    for k, col in enumerate((GREEN, RED, YELLOW, BLUE)):
        o, _ = frame(180 + 90 * k)
        m = UP.rotation_difference(o).to_matrix()
        for i in range(5):  # glowing bands parted by black rings
            a = .085 + i * .036
            r = .036 + .007 * math.sin((i + .5) / 5 * math.pi)
            ball.lathe([(a, r), (a + .024, r)], 8, mix(col, WHITE, .12 * (i % 2)), (0, SY, 0), m)
            stripes.lathe([(a + .024, r + .003), (a + .036, r + .003)], 8, BLACK, (0, SY, 0), m)
        stripes.lathe([(.265, .037), (.3, .03), (.35, .001)], 8, BLACK, (0, SY, 0), m)

    # crown: a square bowl whose corners point along X and Z
    sq = lambda y, r: [frame(90 * k)[0] * r + UP * y for k in range(4)]
    solid.loft([sq(.625, .03), sq(.67, .085), sq(.75, .15), (sq(.84, .27)), sq(.86, .325), sq(.945, .335)], dark)
    for y, r in ((.948, .336), (.905, .338)):
        c = sq(y, r)
        edges_of(glow, [(c[k], c[(k + 1) % 4]) for k in range(4)], .0055, WHITE)

    # armoured side panels carrying the angular light markings
    marks = ((RED, YELLOW), (BLUE, WHITE), (GREEN, YELLOW), (YELLOW, GREEN))
    for k, (col, accent) in enumerate(marks):
        o, t = frame(45 + 90 * k)
        at = lambda r, x, y: o * r + t * x + UP * y
        rows = ((.915, .225, .275, .15), (.84, .19, .305, .16), (.755, .13, .275, .125), (.69, .07, .19, .06))
        solid.loft([[at(b, -w, y), at(f, -w * .72, y), at(f, w * .72, y), at(b, w, y)] for y, b, f, w in rows], dark)
        def face_at(x, y):  # a point just proud of the panel front
            for (y1, _, f1, _), (y0, _, f0, _) in zip(rows, rows[1:]):
                if y0 <= y <= y1:
                    return at(f0 + (f1 - f0) * (y - y0) / (y1 - y0) + .005, x, y)
        for a, b in (((-.1, .765), (-.07, .895)), ((-.07, .895), (.035, .765)), ((-.045, .862), (.085, .885)), ((.085, .885), (.075, .79))):
            mid = ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2)
            glow.tube([face_at(*a), face_at(*mid), face_at(*b)], .0075, 4, col)
        glow.tube([face_at(-.02, .9), face_at(.025, .91), face_at(.05, .893)], .005, 4, accent)

    # four horned claws that hang over the corners like folded wings
    lights = ((RED, BLUE), (BLUE, GREEN), (GREEN, YELLOW), (YELLOW, RED))
    for k in range(4):
        o, t = frame(90 * k)
        at = lambda r, x, y: o * r + t * x + UP * y
        spine = ((.315, .985, .085, .058), (.37, .955, .108, .075), (.43, .885, .116, .075), (.485, .80, .1, .064),
                 (.525, .735, .072, .046))
        rows = []
        for i, (r, y, w, th) in enumerate(spine):
            p, q = spine[max(i - 1, 0)], spine[min(i + 1, 4)]
            d = V((q[0] - p[0], q[1] - p[1], 0)).normalized()
            nr, ny = -d.y, d.x  # outward normal of the spine in the (r, y) plane
            hi = lambda x, e: at(r + nr * th * e, x, y + ny * th * e)
            rows.append([hi(-w, -.4), hi(-w, .25), hi(-w * .45, .75), hi(w * .45, .75), hi(w, .25), hi(w, -.4)])
        solid.loft(rows, dark)
        for s in (-1, 1):
            # horn at the top, ragged talons at the bottom
            solid.gem(at(.325, s * .058, 1.0), .075, .026, 4, PLATE, Matrix.Rotation(0, 3, 'X'))
            solid.loft([[at(.515, s * .056, .755), at(.555, s * .03, .75), at(.525, s * .002, .725)],
                        [at(.575 - .015 * s, s * .045, .655 + .02 * s)] * 3], BLACK)
            for i, (r, y, e) in enumerate(((.416, .988, .017), (.472, .915, .014), (.522, .83, .012))):
                glow.ico(e, lights[k][(s + 1) // 2], at(r, s * .043, y), 1)
        # a plate that ties the claw to the bowl
        solid.loft([[at(r, x * w, y + b) for x, b in ((-1, -.03), (1, -.03), (1, .03), (-1, .03))]
                    for r, y, w in ((.2, .8, .05), (.44, .845, .06))], BLACK)

    # the pyramid of light: colour-shifting faces, white edges with a halo
    TOP, R = V((0, 1.37, 0)), .315
    faces = Part("light_faces", "translucent", rainbow=True)
    base = sq(.95, R)
    for k in range(4):
        a, b = base[k], base[(k + 1) % 4]
        q = [a.lerp(TOP, .5), b.lerp(TOP, .5)]
        faces.face([a, b, q[1], q[0]], [(74, 20, 190, 150)] * 2 + [(170, 46, 240, 165)] * 2, (0, 1, 0))
        faces.face([q[0], q[1], TOP], [(170, 46, 240, 165)] * 2 + [(255, 190, 255, 215)], (0, 1, 0))
        glow.tube([a, TOP], [.012, .017], 5, WHITE)
        glass.tube([a, TOP], [.024, .05], 6, (238, 226, 255, 70))

    # the star at the tip and its rays
    glow.ico(.04, WHITE, TOP, 2)
    glass.ico(.07, (255, 255, 255, 110), TOP, 2)
    glass.ico(.105, (232, 214, 255, 55), TOP, 2)
    rays = Part("star_rays", "translucent", spin=(0, 25, 0), pivot=tuple(TOP))
    for deg, tilt, ln in ((10, 62, .22), (75, 20, .27), (140, 48, .2), (200, 8, .3), (255, 55, .24), (320, 28, .22), (35, -14, .2), (170, -20, .17)):
        o, _ = frame(deg)
        d = (o * math.cos(math.radians(tilt)) + UP * math.sin(math.radians(tilt))).normalized()
        rays.lathe([(0, .012), (ln * .5, .007), (ln, .0005)], 4, lambda i, j: (255, 255, 255, 190 - 90 * i), TOP,
                   UP.rotation_difference(d).to_matrix())

    # loose triangles of coloured glass drifting round the head
    bits = Part("glass_triangles", "translucent", spin=(0, -18, 0), pivot=(0, .95, 0))
    rng = random.Random(4)
    for k in range(9):
        o, t = frame(40 * k + rng.uniform(-9, 9))
        c, s, turn = o * rng.uniform(.5, .64) + UP * rng.uniform(.62, 1.3), rng.uniform(.03, .07), rng.uniform(0, TAU)
        ps = [c + t * s * math.cos(turn + TAU * j / 3) + UP * s * math.sin(turn + TAU * j / 3) for j in range(3)]
        col = (GREEN, RED, YELLOW, BLUE, (220, 60, 230))[k % 5]
        if k % 3 == 2:  # outline only
            edges_of(bits, [(ps[j], ps[(j + 1) % 3]) for j in range(3)], .003, col + (190,), 3)
        else:
            bits.face(ps, col + (150,))
    return [solid, stripes, glow, ball, faces, glass, rays, bits]


# ---------------------------------------------------------------- effects (white = takes the tint)
def build_shard():
    g, c = Part("glass", "translucent", tinted=True), Part("core", "glow", tinted=True)
    rot = Matrix.Rotation(math.pi / 2, 3, 'X')
    def splinter(p, prof, n, col, bend):
        rings = [[rot @ V((r * math.cos(TAU * j / n + .3), z, .7 * r * math.sin(TAU * j / n + .3))) + V((bend * (z + .1) ** 2, 0, 0))
                  for j in range(n)] for z, r in prof]
        p.loft(rings, col)
    splinter(g, [(-.5, 0), (-.34, .1), (-.1, .15), (.2, .085), (.5, 0)], 6,
             lambda i, j: ((255, 255, 255, 170) if j % 2 else (205, 215, 225, 105)), .12)
    splinter(c, [(-.38, 0), (-.1, .042), (.4, 0)], 4, (255, 255, 255), .12)
    return [g, c]


def build_orb():
    g, c = Part("shell", "translucent", tinted=True), Part("core", "glow", tinted=True)
    g.ico(.5, lambda p: (255, 255, 255, 60 + 70 * abs(p.y) * 2), sub=2)
    c.ico(.27, (255, 255, 255), sub=1)
    return [g, c]


def edges_of(part, pairs, r, col, k=4):
    for a, b in pairs:
        part.tube([a, b], r, k, col)


def build_prism():
    sp = dict(spin=(0, 45, 0))
    g = Part("faces", "translucent", rainbow=True, **sp)
    e = Part("edges", "glow", **sp)
    top, bot = V((0, .47, 0)), V((0, -.47, 0))
    mid = [V((.4 * math.cos(TAU * j / 3), 0, .4 * math.sin(TAU * j / 3))) for j in range(3)]
    hues = [(255, 90, 120, 110), (110, 255, 150, 110), (110, 150, 255, 110)]
    pairs = []
    for j in range(3):
        a, b = mid[j], mid[(j + 1) % 3]
        for q in (top, bot):
            g.face([q, a, b], [(255, 255, 255, 150), hues[j], hues[(j + 1) % 3]], (0, 0, 0))
            pairs.append((q, a))
        pairs.append((a, b))
    edges_of(e, pairs, .016, (255, 255, 255))
    return [g, e]


def build_pyramid():
    g, e = Part("faces", "translucent", tinted=True), Part("edges", "glow", tinted=True)
    r = .022
    b = [V((x * (.5 - r), r, z * (.5 - r))) for x, z in ((1, 1), (1, -1), (-1, -1), (-1, 1))]
    top = V((0, 1 - r, 0))
    for j in range(4):
        p, q = b[j], b[(j + 1) % 4]
        g.face([p, q, top], [(170, 170, 190, 80), (170, 170, 190, 80), (255, 255, 255, 170)], (0, .3, 0))
        edges_of(e, [(p, q), (p, top)], .02, (255, 255, 255))
    g.face(b, (150, 150, 170, 60), (0, .5, 0))
    e.ico(.0219, (255, 255, 255), top, 1)
    return [g, e]


def build_beam():
    g, c = Part("sheath", "translucent", tinted=True), Part("core", "glow")
    sq = lambda s, z: [V((x * s, y * s, z)) for x, y in ((1, 1), (-1, 1), (-1, -1), (1, -1))]
    g.loft([sq(.5, 0), sq(.5, 1)], (255, 255, 255, 80), (False, False))
    g.loft([sq(.32, 0), sq(.32, 1)], (255, 255, 255, 110), (False, False))
    c.loft([sq(.16, 0), sq(.16, 1)], (255, 255, 255))
    return [g, c]


# ---------------------------------------------------------------- Blender side
def material(layer):
    name = "Prism_" + layer
    if name in bpy.data.materials:
        return bpy.data.materials[name]
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    N, L = nt.nodes.new, nt.links.new
    out, col = N("ShaderNodeOutputMaterial"), N("ShaderNodeVertexColor")
    col.layer_name = "Color"
    if layer == "solid":
        s = N("ShaderNodeBsdfPrincipled")
        s.inputs["Roughness"].default_value = .45
        s.inputs["Metallic"].default_value = .25
        L(col.outputs["Color"], s.inputs["Base Color"])
    else:
        s = N("ShaderNodeEmission")
        s.inputs["Strength"].default_value = 1.6 if layer == "glow" else 1.0
        L(col.outputs["Color"], s.inputs["Color"])
        if layer == "translucent":
            t, x = N("ShaderNodeBsdfTransparent"), N("ShaderNodeMixShader")
            L(col.outputs["Alpha"], x.inputs[0]); L(t.outputs[0], x.inputs[1]); L(s.outputs[0], x.inputs[2])
            s = x
            m.surface_render_method = "BLENDED"
    L(s.outputs[0], out.inputs["Surface"])
    return m


def lin(c):
    c /= 255
    return c / 12.92 if c <= .04045 else ((c + .055) / 1.055) ** 2.4


def srgb(c):
    c = c * 12.92 if c <= .0031308 else 1.055 * c ** (1 / 2.4) - .055
    return max(0, min(255, round(c * 255)))


def to_blender(mesh_name, parts, offset):
    coll = bpy.data.collections.new(mesh_name)
    bpy.context.scene.collection.children.link(coll)
    objs = []
    for p in parts:
        me = bpy.data.meshes.new(f"{mesh_name}_{p.meta['name']}")
        me.from_pydata([(v.x, -v.z, v.y) for v in p.v], [], p.f)
        at = me.color_attributes.new("Color", "FLOAT_COLOR", "CORNER")
        i = 0
        for cs in p.c:
            for c in cs:
                at.data[i].color = (lin(c[0]), lin(c[1]), lin(c[2]), c[3] / 255)
                i += 1
        me.materials.append(material(p.meta["layer"]))
        o = bpy.data.objects.new(me.name, me)
        o.location = offset
        o["rex"] = json.dumps(p.meta)
        coll.objects.link(o)
        objs.append(o)
    return objs


def export(mesh_name, objs):
    parts, total = [], 0
    for o in objs:
        me, meta = o.data, json.loads(o["rex"])
        cols, quads = me.color_attributes["Color"].data, []
        for poly in me.polygons:
            n, row = poly.normal, []
            ids = list(poly.loop_indices)
            for li in ids + ids[-1:] * (4 - len(ids)):
                c, w = me.vertices[me.loops[li].vertex_index].co, cols[li].color
                row += [round(x, 5) + 0.0 for x in (c.x, c.z, -c.y, n.x, n.z, -n.y)]
                row += [srgb(w[0]), srgb(w[1]), srgb(w[2]), round(w[3] * 255)]
            quads.append(row)
        total += len(quads)
        parts.append({**meta, "quads": quads})
    with open(os.path.join(OUT, mesh_name + ".json"), "w") as f:
        json.dump({"parts": parts}, f, separators=(",", ":"))
    print(f"{mesh_name}: {total} quads")


def render(path, eye, look, scale, res):
    sc = bpy.context.scene
    cam = sc.camera
    cam.data.type, cam.data.ortho_scale = "ORTHO", scale
    cam.location = V(eye)
    cam.rotation_euler = (V(look) - V(eye)).to_track_quat("-Z", "Y").to_euler()
    sc.render.resolution_x, sc.render.resolution_y = res
    sc.render.filepath = path
    bpy.ops.render.render(write_still=True)


def save(title, name):
    """Adds lights and a camera to the scene and saves it as art/<name>.blend."""
    sc = bpy.context.scene
    sc.name = title
    sc.world = bpy.data.worlds.new("World")
    sc.world.use_nodes = True
    sc.world.node_tree.nodes["Background"].inputs[0].default_value = (.16, .17, .2, 1)
    sc.view_settings.view_transform = "Standard"
    for loc, e in (((3, -4, 5), 3.0), ((-4, -2, 1), 1.2)):
        l = bpy.data.lights.new("Sun", "SUN")
        l.energy = e
        o = bpy.data.objects.new("Sun", l)
        o.rotation_euler = (-V(loc)).to_track_quat("-Z", "Y").to_euler()
        sc.collection.objects.link(o)
    cam = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
    sc.collection.objects.link(cam)
    sc.camera = cam
    cam.location = (0, -5, .35)
    cam.rotation_euler = (math.pi / 2, 0, 0)
    sc.render.engine = "CYCLES"
    sc.cycles.device, sc.cycles.samples = "CPU", 32
    sc.cycles.transparent_max_bounces = 24
    sc.cycles.use_denoising = False
    sc.render.threads_mode, sc.render.threads = "FIXED", 2
    bpy.context.preferences.filepaths.save_version = 0
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(ART, name + ".blend"))


def main():
    os.makedirs(OUT, exist_ok=True)
    bpy.ops.wm.read_factory_settings(use_empty=True)
    x = 1.6
    export("pickaxe", to_blender("pickaxe", build_pick(), (0, 0, 0)))
    for name, fn in (("shard", build_shard), ("orb", build_orb), ("prism", build_prism), ("pyramid", build_pyramid), ("beam", build_beam)):
        export(name, to_blender(name, fn(), (x, 0, 0)))
        x += 1.3
    save("Prism of Chaos", NAME)
    if os.environ.get("PREVIEW"):
        render("/tmp/preview_side.png", (0, -5, .45), (0, 0, .45), 2.3, (900, 1000))
        render("/tmp/preview_angle.png", (-2.6, -4, 2.2), (0, 0, .45), 2.3, (900, 1000))
        render("/tmp/preview_head.png", (1.8, -4, 1.9), (0, 0, .9), 1.7, (1100, 800))
        render("/tmp/preview_effects.png", (4.2 - 1.5, -6, 3), (4.2, 0, .15), 7, (1400, 420))


if __name__ == "__main__":
    main()
