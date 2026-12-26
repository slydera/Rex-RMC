"""Pictures of the ores drawn by the graphics library, with the shader that the game uses, next to the wiki's animated pictures:

python3 art/ores/preview.py [--against folder] [--out picture.png] [--frames 4] [--wall] [--size 360] [--gif] [id ...]

Needs pip install moderngl and a graphics driver; Mesa's software one (libegl1, libegl-mesa0) is enough.
"""
import argparse
import json
import math
import re
from pathlib import Path

import moderngl
import numpy as np
from PIL import Image, ImageDraw

import fx
from orekit import MODELS, TEXTURES

SHADERS = TEXTURES.parents[2] / "shaders"
ORES = {ore["id"]: ore for ore in json.loads((Path(__file__).resolve().parents[2] / "src/main/resources/ores.json").read_text())}
CAVES = {cave["id"]: cave["rock"] for cave in json.loads((Path(__file__).resolve().parents[2] / "src/main/resources/caves.json").read_text())}
ROCKS = ("stone", "smooth_basalt", "granite", "diorite", "obsidian", "calcite", "netherrack", "red_concrete", "shroomlight")
BODY_V = """#version 330
in vec3 place; in vec2 at; in float light; out vec2 uv; out float shade; uniform mat4 view; uniform mat4 proj;
void main() { gl_Position = proj * view * vec4(place, 1.0); uv = at; shade = light; }"""
BODY_F = """#version 330
in vec2 uv; in float shade; out vec4 color; uniform sampler2D now; uniform sampler2D next; uniform float part;
void main() { vec4 c = mix(texture(now, uv), texture(next, uv), part); if (c.a < 0.02) discard; color = vec4(c.rgb * shade * c.a, c.a); }"""


def look_at(eye, target, fov, size):
    f = np.subtract(target, eye).astype(float)
    f /= np.linalg.norm(f)
    r = np.cross(f, (0, 1, 0))
    r /= np.linalg.norm(r)
    u = np.cross(r, f)
    view = np.eye(4)
    view[0, :3], view[1, :3], view[2, :3] = r, u, -f
    k, near, far = 1 / math.tan(math.radians(fov) / 2), 0.05, 100
    proj = np.array(((k, 0, 0, 0), (0, k, 0, 0), (0, 0, (far + near) / (near - far), 2 * far * near / (near - far)), (0, 0, -1, 0)))
    return view, proj, r, u


def shading(n):
    axis = int(np.argmax(np.abs(n)))
    return (0.6, 1.0 if n[1] > 0 else 0.5, 0.8)[axis]


class Studio:
    def __init__(self, size):
        self.size = size
        self.gl = moderngl.create_standalone_context(backend="egl", require=330)
        self.target = self.gl.framebuffer(self.gl.texture((size, size), 4), self.gl.depth_renderbuffer((size, size)))
        self.body = self.gl.program(vertex_shader=BODY_V, fragment_shader=BODY_F)
        self.fx = self.gl.program(vertex_shader=self.source("core/ore_fx.vsh"), fragment_shader=self.source("core/ore_fx.fsh"))
        self.textures = {}

    def source(self, name):
        """Minecraft's own includes are replaced by the few things that are used from them."""
        text = (SHADERS / name).read_text().replace("#include <rex:ore_fx.glsl>", (SHADERS / "include/ore_fx.glsl").read_text())
        stand_in = "uniform mat4 ModelViewMat; uniform mat4 ProjMat; uniform float GameTime; const float FogEnvironmentalStart = 1.0, FogEnvironmentalEnd = 1.0," \
                   " FogRenderDistanceStart = 1.0, FogRenderDistanceEnd = 1.0;\nfloat fog_spherical_distance(vec3 p) { return length(p); }\n" \
                   "float fog_cylindrical_distance(vec3 p) { return length(p); }\nfloat total_fog_value(float a, float b, float c, float d, float e, float f) { return 0.0; }\n"
        text = re.sub(r"#include <minecraft:.*>\n", "", text)
        return re.sub(r"(#extension GL_ARB_separate_shader_objects : require\n)", lambda m: m[1] + stand_in, text)

    def texture(self, path):
        if path not in self.textures:
            image = Image.open(path).convert("RGBA")
            frames = []
            for i in range(image.height // image.width):
                t = self.gl.texture((image.width, image.width), 4, image.crop((0, i * image.width, image.width, (i + 1) * image.width)).tobytes())
                t.filter = (moderngl.NEAREST, moderngl.NEAREST)
                frames.append(t)
            self.textures[path] = frames
        return self.textures[path]

    def quads(self, corners, path, t, frametime, view, proj):
        """corners: rows of place, uv and light."""
        v = np.asarray(corners, np.float32).reshape(-1, 4, 6)[:, (0, 1, 2, 0, 2, 3)].reshape(-1, 6)
        frames = self.texture(path)
        at = t * 20 / frametime
        frames[int(at) % len(frames)].use(0)
        frames[(int(at) + 1) % len(frames)].use(1)
        for name, value in (("now", 0), ("next", 1), ("part", at % 1)):
            if name in self.body:
                self.body[name] = value
        self.body["view"].write(view.T.astype("f4").tobytes())
        self.body["proj"].write(proj.T.astype("f4").tobytes())
        self.gl.vertex_array(self.body, [(self.gl.buffer(v.tobytes()), "3f 2f 1f", "place", "at", "light")]).render()

    def model(self, name, offset, view, proj, t, brightness):
        model = json.loads((MODELS / f"{name}.json").read_text())
        for part in model["parts"]:
            path = TEXTURES / f"{part['texture'][1:]}.png"
            meta = Path(f"{path}.mcmeta")
            frametime = json.loads(meta.read_text())["animation"]["frametime"] if meta.exists() else 1
            q = np.array(part["quads"], float).reshape(-1, 4, 5)
            n = np.cross(q[:, 2, :3] - q[:, 0, :3], q[:, 3, :3] - q[:, 1, :3])
            light = np.array([1.0 if part["glow"] else shading(x) * brightness for x in n])
            rows = np.concatenate([q[..., :3] + offset, q[..., 3:], np.repeat(light, 4).reshape(-1, 4, 1)], -1)
            self.quads(rows, path, t, frametime, view, proj)
        return model["rex"].get("fx", [])

    def draw(self, name, t, wall=False, brightness=1.0, rock=None, effects=True, closer=1.0):
        """One ore, alone from above its corner, or in the wall of a tunnel."""
        self.target.use()
        self.gl.clear(*((0.0, 0.0, 0.0) if wall else (0.1, 0.095, 0.125)), 1.0)
        self.gl.enable(moderngl.DEPTH_TEST | moderngl.CULL_FACE | moderngl.BLEND)
        self.gl.blend_func = (moderngl.ONE, moderngl.ONE_MINUS_SRC_ALPHA)
        eye = np.array((0.95, 0.55, 2.75) if wall else (1.75, 1.35, 2.2)) * (closer, closer, closer)
        view, proj, right, up = look_at(eye, (0, 0, 0.35) if wall else (0, 0.02, 0), 56 if wall else 46, self.size)
        open_ = range(6)
        if wall:
            open_ = (3,)
            jar = Path("/tmp/w/mcs/assets/minecraft/textures/block")
            layers = ORES[name]["layers"]
            path = jar / f"{rock or ROCKS[layers[0]]}.png" if rock or layers else TEXTURES.parent / f"cave/{CAVES[ORES[name]['cave']]}.png"
            rows = []
            for x in range(-4, 5):
                for y in range(-3, 4):
                    if (x, y) != (0, 0):
                        rows += self.side((x, y, 0), 3, brightness)
            for side, place in ((1, (0, -1, 0)), (0, (0, 1, 0)), (5, (-1, 0, 0)), (4, (1, 0, 0))):
                rows += self.side(place, side, brightness * 0.6)
            rows += self.side((0, 0, -1), 3, brightness * 0.6)
            for x in range(-4, 5):
                for z in range(1, 4):
                    rows += self.side((x, -2, z), 1, brightness)
            self.quads(np.array(rows) - (*eye, 0, 0, 0), path, t, 1, view, proj)
        layers = self.model(name, -0.5 - eye, view, proj, t, brightness)
        if layers and effects:
            self.effects(fx.quads(layers, (0, 0, 0), eye, right, up, t, open_), view, proj, t)
        return Image.frombytes("RGB", (self.size, self.size), self.target.read(components=3)).transpose(Image.Transpose.FLIP_TOP_BOTTOM)

    def effects(self, rows, view, proj, t):
        v = rows.reshape(-1, 4, 19)[:, (0, 1, 2, 0, 2, 3)].reshape(-1, 19)
        floats = v[:, (0, 1, 2, 3, 4, 5, 6, 7, 8, 13, 14, 15, 16, 17, 18)].astype("f4")
        ints = v[:, 9:13].astype("i4")
        self.gl.disable(moderngl.CULL_FACE)
        self.target.depth_mask = False
        self.fx["ModelViewMat"].write(view.T.astype("f4").tobytes())
        self.fx["ProjMat"].write(proj.T.astype("f4").tobytes())
        self.fx["GameTime"] = t / 1200
        self.gl.vertex_array(self.fx, [(self.gl.buffer(floats.tobytes()), "3f 4f 2f 2f 3f 1f", "Position", "Color", "UV0", "UV3", "Normal", "LineWidth"),
                                       (self.gl.buffer(ints.tobytes()), "2i 2i", "UV1", "UV2")]).render()
        self.target.depth_mask = True

    @staticmethod
    def side(place, side, light):
        n, r, u = fx.NORMALS[side], fx.RIGHT[side], fx.UP[side]
        c = np.array(place, float) + n * 0.5
        return [[*(c + x * r / 2 + y * u / 2), (x + 1) / 2, (1 - y) / 2, light * shading(n)] for x, y in fx.CORNERS]


def reference(folder, name, t, size):
    image = Image.open(Path(folder) / name)
    count = getattr(image, "n_frames", 1)
    image.seek(int(t / 0.04) % count)
    return image.convert("RGB").resize((size, size), Image.Resampling.LANCZOS)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("ids", nargs="*")
    parser.add_argument("--against")
    parser.add_argument("--out", default="/tmp/ores.png")
    parser.add_argument("--frames", type=int, default=3)
    parser.add_argument("--size", type=int, default=360)
    parser.add_argument("--time", type=float, default=2.0)
    parser.add_argument("--columns", type=int, default=1, help="ores beside each other")
    parser.add_argument("--no-wall", action="store_true")
    parser.add_argument("--rock", help="the block around it, if not that of its first layer")
    parser.add_argument("--gif", action="store_true", help="3 seconds, moving")
    options = parser.parse_args()
    studio = Studio(options.size)
    names = options.ids or list(ORES)
    s = options.size

    def row(name, times):
        pictures = [reference(options.against, name, times[0], s)] if options.against else []
        pictures += [studio.draw(name, t) for t in times]
        if not options.no_wall:
            pictures.append(studio.draw(name, times[0], wall=True, rock=options.rock))
        strip = Image.new("RGB", (len(pictures) * s, s))
        for i, picture in enumerate(pictures):
            strip.paste(picture, (i * s, 0))
        ImageDraw.Draw(strip).text((6, 4), name, fill="white")
        return strip

    def sheet(rows):
        w = rows[0].width
        out = Image.new("RGB", (w * options.columns, s * -(-len(rows) // options.columns)))
        for i, r in enumerate(rows):
            out.paste(r, (i % options.columns * w, i // options.columns * s))
        return out
    if options.gif:
        frames = [sheet([row(name, [options.time + i / 20]) for name in names]) for i in range(60)]
        frames[0].save(options.out, save_all=True, append_images=frames[1:], duration=50, loop=0)
    else:
        sheet([row(name, [options.time + i * 0.7 for i in range(options.frames)]) for name in names]).save(options.out)
    print(options.out)


if __name__ == "__main__":
    main()
