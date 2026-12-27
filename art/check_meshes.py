#!/usr/bin/env python3
"""Checks the exported mesh JSON: format, counts, bounds, normals against winding, closed shapes facing out."""
import json, math, os, sys
D = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/client/resources/assets/rex/prism_meshes")
C = ((-.5,) * 3, (.5,) * 3)
SPEC = {"pickaxe": (3600, None), "shard": (149, C), "orb": (149, C), "prism": (149, C),
        "pyramid": (149, ((-.5, 0, -.5), (.5, 1, .5))), "beam": (149, ((-.5, -.5, 0), (.5, .5, 1))),
        "stone_ravager": (1500, None), "stone_ravager_icon": (1500, None), "stone_block": (149, C)}
KEYS = {"name": str, "layer": str, "tinted": bool, "spin": list, "pivot": list, "rainbow": bool, "quads": list}
bad = 0
def err(*a):
    global bad
    bad += 1
    print("  ERROR", *a)
sub = lambda a, b: [x - y for x, y in zip(a, b)]
dot = lambda a, b: sum(x * y for x, y in zip(a, b))
cross = lambda a, b: [a[1]*b[2]-a[2]*b[1], a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0]]
for name, (limit, box) in SPEC.items():
    parts = json.load(open(os.path.join(D, name + ".json")))["parts"]
    lo, hi, count, closed, opened = [9] * 3, [-9] * 3, 0, 0, 0
    for p in parts:
        w = f"{name}/{p.get('name')}"
        for k, t in KEYS.items():
            if type(p.get(k)) is not t: err(w, "field", k)
        if p["layer"] not in ("solid", "glow", "translucent"): err(w, "layer")
        if len(p["spin"]) != 3 or len(p["pivot"]) != 3: err(w, "spin or pivot")
        parent = {}
        def find(a):
            parent.setdefault(a, a)
            while parent[a] != a: a = parent[a]
            return a
        polys = []
        for q in p["quads"]:
            count += 1
            if len(q) != 40 or not all(math.isfinite(x) for x in q): err(w, "row length/number"); continue
            vs = [q[i:i + 10] for i in range(0, 40, 10)]
            pos = [tuple(v[:3]) for v in vs]
            for v in vs:
                if not all(type(c) is int and 0 <= c <= 255 for c in v[6:]): err(w, "colour", v[6:])
                if p["layer"] != "translucent" and v[9] != 255: err(w, "alpha on an opaque layer")
                lo = [min(a, b) for a, b in zip(lo, v)]; hi = [max(a, b) for a, b in zip(hi, v)]
            g = cross(sub(pos[2], pos[0]), sub(pos[3], pos[1]))
            L = math.sqrt(dot(g, g))
            if L < 1e-9: err(w, "degenerate face"); continue
            for v in vs:
                if abs(math.hypot(*v[3:6]) - 1) > 1e-3: err(w, "normal length")
                if dot(g, v[3:6]) / L < .98: err(w, "normal disagrees with winding", dot(g, v[3:6]) / L)
            ids = [tuple(round(c, 4) for c in a) for a in pos]
            for a in ids[1:]: parent[find(a)] = find(ids[0])
            polys.append((ids, pos))
        shells = {}
        for ids, pos in polys: shells.setdefault(find(ids[0]), []).append((ids, pos))
        for sh in shells.values():
            half, vol = {}, 0
            for ids, pos in sh:
                loop = [a for i, a in enumerate(ids) if a != ids[i - 1]]
                for i in range(len(loop)):
                    e = (loop[i - 1], loop[i]); half[e] = half.get(e, 0) + 1
                for t in ((0, 1, 2), (0, 2, 3)):
                    vol += dot(pos[t[0]], cross(pos[t[1]], pos[t[2]])) / 6
            if all(half.get((b, a), 0) == n for (a, b), n in half.items()):
                closed += 1
                if vol <= 0: err(w, "closed shell faces inward", vol)
            else: opened += 1
    if count > limit: err(name, "too many quads", count)
    if box and any(a < b - 1e-4 for a, b in zip(lo, box[0])) or box and any(a > b + 1e-4 for a, b in zip(hi, box[1])): err(name, "outside its box")
    print(f"{name:8} {count:5} quads  min {[round(x, 3) for x in lo]}  max {[round(x, 3) for x in hi]}  shells: {closed} closed, {opened} open  "
          + ", ".join(f"{p['name']}:{p['layer']}:{len(p['quads'])}" for p in parts))
print("FAILED" if bad else "OK", bad)
sys.exit(bool(bad))
