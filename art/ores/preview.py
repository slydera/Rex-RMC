"""Pictures of finished ores as the game shows them, next to pictures to compare with:

python3 art/ores/preview.py [--against folder] [--out picture.png] [--layer basalt] [id ...]

It draws exactly the quads and textures that the game loads, with the game's shading, and guesses at the particles.
"""
import argparse
import json
import math

import numpy as np
from PIL import Image, ImageDraw

from orekit import MODELS, TEXTURES, rgb

SIZE = 320
OVER = 2
SPRITES = TEXTURES.parents[1] / "particle/ore"
EYE = np.array((1.75, 1.5, 2.3))
MIDDLE = np.array((0.5, 0.47, 0.5))
BACKGROUND = np.array((0.16, 0.15, 0.2))


def camera():
    forward = MIDDLE - EYE
    forward = forward / np.linalg.norm(forward)
    right = np.cross(forward, (0, 1, 0))
    right /= np.linalg.norm(right)
    return np.stack([right, np.cross(right, forward), forward])


VIEW = camera()


def project(p, zoom):
    q = (np.asarray(p, float) - EYE) @ VIEW.T
    depth = q[..., 2]
    s = SIZE * OVER
    return s / 2 + q[..., 0] / depth * s * zoom, s / 2 - q[..., 1] / depth * s * zoom, depth


def texture(name):
    image = Image.open(TEXTURES / f"{name}.png").convert("RGBA")
    a = np.asarray(image, float) / 255
    frames = a.shape[0] // a.shape[1]
    return a.reshape(frames, a.shape[1], a.shape[1], 4)


def shading(normal):
    n = np.abs(normal)
    axis = int(np.argmax(n))
    return (0.6, 1.0 if normal[1] > 0 else 0.5, 0.8)[axis]


def draw(name, time=0.0, zoom=1.05, particles=True):
    model = json.loads((MODELS / f"{name}.json").read_text())
    s = SIZE * OVER
    color = np.broadcast_to(BACKGROUND, (s, s, 3)).copy()
    depth = np.full((s, s), 1e9)
    see_through = []
    for part in model["parts"]:
        frames = texture(part["texture"][1:])
        position = time * len(frames)
        a, b = frames[int(position) % len(frames)], frames[(int(position) + 1) % len(frames)]
        image = a + (b - a) * (position % 1)
        for quad in part["quads"]:
            q = np.array(quad).reshape(4, 5)
            normal = np.cross(q[1, :3] - q[0, :3], q[2, :3] - q[0, :3])
            if np.linalg.norm(normal) < 1e-9:
                normal = np.cross(q[2, :3] - q[0, :3], q[3, :3] - q[0, :3])
            if normal @ (EYE - q[:, :3].mean(0)) <= 0:
                continue
            light = 1.0 if part["glow"] else shading(normal)
            for tri in (q[[0, 1, 2]], q[[0, 2, 3]]):
                see_through += triangle(tri, image, light, color, depth, zoom)
    for _, mask, y, x, rgba in sorted(see_through, key=lambda hit: -hit[0]):
        visible = mask & (hit_depth(rgba) < depth[y, x])
        a = (rgba[..., 3] * visible)[..., None]
        color[y, x] = color[y, x] * (1 - a) + rgba[..., :3] * a
    if particles:
        float_around(name, model["rex"]["particles"], color, depth, zoom)
    return color.reshape(SIZE, OVER, SIZE, OVER, 3).mean((1, 3))


def hit_depth(rgba):
    return rgba[..., 4]


def triangle(tri, image, light, color, depth, zoom):
    x, y, d = project(tri[:, :3], zoom)
    area = (x[1] - x[0]) * (y[2] - y[0]) - (x[2] - x[0]) * (y[1] - y[0])
    if abs(area) < 1e-6 or d.min() <= 0.01:
        return []
    s = SIZE * OVER
    x0, x1 = max(0, int(x.min())), min(s, int(x.max()) + 2)
    y0, y1 = max(0, int(y.min())), min(s, int(y.max()) + 2)
    if x0 >= x1 or y0 >= y1:
        return []
    gx, gy = np.meshgrid(np.arange(x0, x1) + 0.5, np.arange(y0, y1) + 0.5)
    b = ((gx - x[0]) * (y[2] - y[0]) - (x[2] - x[0]) * (gy - y[0])) / area
    c = ((x[1] - x[0]) * (gy - y[0]) - (gx - x[0]) * (y[1] - y[0])) / area
    a = 1 - b - c
    mask = (a >= -1e-6) & (b >= -1e-6) & (c >= -1e-6)
    if not mask.any():
        return []
    w = np.stack([a / d[0], b / d[1], c / d[2]], -1)
    at = 1 / w.sum(-1)
    uv = (w @ tri[:, 3:]) * at[..., None]
    size = image.shape[0]
    pixel = image[np.clip((uv[..., 1] * size).astype(int), 0, size - 1), np.clip((uv[..., 0] * size).astype(int), 0, size - 1)]
    area_ = (slice(y0, y1), slice(x0, x1))
    shaded = pixel[..., :3] * light
    solid = mask & (pixel[..., 3] > 0.99) & (at < depth[area_])
    color[area_][solid] = shaded[solid]
    depth[area_][solid] = at[solid]
    veil = mask & (pixel[..., 3] > 0.01) & (pixel[..., 3] <= 0.99)
    if not veil.any():
        return []
    return [(float(d.mean()), veil, slice(y0, y1), slice(x0, x1), np.concatenate([shaded, pixel[..., 3:], at[..., None]], -1))]


def float_around(name, effects, color, depth, zoom):
    """One random moment of the particles. Mirrors OreParticle.java."""
    rng = np.random.default_rng(sum(map(ord, name)))
    s = SIZE * OVER
    for effect in effects:
        sprite = np.asarray(Image.open(SPRITES / f"{effect['sprite']}.png"), float)[..., 3] / 255
        life = sum(effect["life"]) / 2
        for _ in range(max(1, round(effect["count"] * life / 45))):
            age, life = rng.random() if effect["motion"] != "still" else 0.4, rng.uniform(*effect["life"])
            p, away = start(effect["area"], rng)
            ticks, v = age * life, effect["speed"]
            motion = effect["motion"]
            if motion in ("rise", "fall"):
                p = p + (0, ticks * v * (1 if motion == "rise" else -1), 0)
            elif motion == "drift":
                p = p + rng.normal(size=3) * 0.6 * v * ticks
            elif motion in ("out", "in"):
                p = p + away * v * ticks * (1 if motion == "out" else -1) + (away * v * life if motion == "in" else 0)
            elif motion == "orbit":
                angle = rng.random() * math.tau
                p = np.array((0.5 + 0.85 * math.cos(angle), p[1], 0.5 + 0.85 * math.sin(angle)))
            fade = min(1, age / 0.2, (1 - age) / 0.35)
            x, y, d = project(p, zoom)
            half = rng.uniform(*effect["size"]) / d * s * zoom
            x0, x1, y0, y1 = max(0, int(x - half)), min(s, int(x + half) + 1), max(0, int(y - half)), min(s, int(y + half) + 1)
            if x0 >= x1 or y0 >= y1:
                continue
            u = np.clip(((np.arange(x0, x1) + 0.5 - x + half) / (2 * half) * len(sprite)).astype(int), 0, len(sprite) - 1)
            w = np.clip(((np.arange(y0, y1) + 0.5 - y + half) / (2 * half) * len(sprite)).astype(int), 0, len(sprite) - 1)
            a = (sprite[w][:, u] * fade * (d < depth[y0:y1, x0:x1]))[..., None]
            color[y0:y1, x0:x1] = color[y0:y1, x0:x1] * (1 - a) + rgb(effect["colors"][rng.integers(len(effect["colors"]))]) * a


def start(area, rng):
    direction = rng.normal(size=3)
    direction /= np.linalg.norm(direction)
    if area == "center":
        return np.full(3, 0.5), direction
    if area == "inside":
        return rng.random(3), direction
    if area == "top":
        return np.array((rng.random(), 1.02, rng.random())), np.array((0.0, 1.0, 0.0))
    p, axis, side = rng.random(3), rng.integers(3), rng.integers(2)
    p[axis] = 1.05 if side else -0.05
    away = np.zeros(3)
    away[axis] = 1 if side else -1
    return p, away


def reference(folder, name):
    try:
        image = Image.open(f"{folder}/{name}")
    except FileNotFoundError:
        return None
    image.seek(getattr(image, "n_frames", 1) // 2)
    return image.convert("RGB").resize((SIZE, SIZE))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("ids", nargs="*")
    parser.add_argument("--against")
    parser.add_argument("--out", default="/tmp/ores.png")
    parser.add_argument("--columns", type=int, default=3)
    parser.add_argument("--time", type=float, default=0.0)
    parser.add_argument("--zoom", type=float, default=1.05)
    args = parser.parse_args()
    ids = args.ids or sorted(f.stem for f in MODELS.glob("*.json"))
    wide = SIZE * (2 if args.against else 1)
    columns = min(args.columns, len(ids))
    sheet = Image.new("RGB", (columns * (wide + 8), -(-len(ids) // columns) * (SIZE + 20)), "white")
    pen = ImageDraw.Draw(sheet)
    for i, name in enumerate(ids):
        x, y = i % columns * (wide + 8), i // columns * (SIZE + 20)
        pen.text((x + 4, y + 4), name + ("  (left: reference, right: ours)" if args.against else ""), fill="black")
        if args.against and (picture := reference(args.against, name)):
            sheet.paste(picture, (x, y + 20))
        ours = Image.fromarray((np.clip(draw(name, args.time, args.zoom), 0, 1) * 255).astype(np.uint8))
        sheet.paste(ours, (x + wide - SIZE, y + 20))
    sheet.save(args.out)


if __name__ == "__main__":
    main()
