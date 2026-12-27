"""Pictures of the board as the game would draw it: the light of Minecraft on flat colours, and a sketch of what the client puts on the screen."""
import math

import bpy
from PIL import Image, ImageDraw, ImageFont

from build_prism import V

VIEWS = {  # where the camera is, where it looks, and its angle, in Minecraft axes
    "front": ((0, 2.6, 9.5), (0, 3.15, 0), 52), "side": ((7, 2.4, 7.5), (-.2, 3.0, 0), 50), "far": ((9, 9, 50), (0, 6, 0), 40),
    "back": ((-5.5, 2.6, -8), (0, 3.0, 0), 50), "corner": ((-2.9, 4.4, 3.4), (-3.0, 5.0, 0), 62), "foot": ((-2.6, 1.7, 3.4), (-3.0, .9, 0), 62),
    "near": ((.6, 2.2, 5.2), (0, 3.4, 0), 78)}
SIZES = {"far": (900, 560)}


def light_of_the_game(material):
    """Colours times the two lamps that Minecraft has for entities, and nothing else."""
    nt = material.node_tree
    nt.nodes.clear()
    new, link = nt.nodes.new, nt.links.new
    color, geometry = new("ShaderNodeVertexColor"), new("ShaderNodeNewGeometry")
    color.layer_name = "Color"
    total = None
    for lamp in ((.2, 1, -.7), (-.2, 1, .7)):
        a = V((lamp[0], -lamp[2], lamp[1])).normalized()
        dot = new("ShaderNodeVectorMath")
        dot.operation = "DOT_PRODUCT"
        dot.inputs[1].default_value = a
        link(geometry.outputs["Normal"], dot.inputs[0])
        most = new("ShaderNodeMath")
        most.operation = "MAXIMUM"
        most.inputs[1].default_value = 0
        link(dot.outputs["Value"], most.inputs[0])
        if total is None:
            total = most
        else:
            both = new("ShaderNodeMath")
            both.operation = "ADD"
            link(total.outputs[0], both.inputs[0])
            link(most.outputs[0], both.inputs[1])
            total = both
    scale = new("ShaderNodeMath")
    scale.operation = "MULTIPLY_ADD"
    scale.use_clamp = True
    scale.inputs[1].default_value, scale.inputs[2].default_value = .6, .4
    link(total.outputs[0], scale.inputs[0])
    gamma = new("ShaderNodeMath")
    gamma.operation = "POWER"
    gamma.inputs[1].default_value = 2.2
    link(scale.outputs[0], gamma.inputs[0])
    shine, out = new("ShaderNodeEmission"), new("ShaderNodeOutputMaterial")
    link(color.outputs["Color"], shine.inputs["Color"])
    link(gamma.outputs[0], shine.inputs["Strength"])
    link(shine.outputs[0], out.inputs["Surface"])


def screen():
    """The title and the buttons, where TeleportBoard.java has them."""
    k = 160
    im = Image.new("RGBA", (6 * k, round(3.7 * k)), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    font = lambda s: ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", round(s * k))
    at = lambda x, y: ((x + 3) * k, (4.7 - y) * k)

    def button(x0, y0, x1, y1):
        d.rounded_rectangle([at(x0, y1), at(x1, y0)], 10, (22, 34, 26, 255), (126, 230, 140, 255), 3)

    d.text(at(0, 4.42), "Teleportation Board", (255, 255, 255, 255), font(.27), "mm")
    button(-2.86, 3.8, 2.86, 4.16)
    d.text(at(0, 3.98), "Back to pre-reset location", (255, 255, 255, 255), font(.19), "mm")
    names = [("Grass", (104, 190, 72)), ("Stone", (134, 134, 142)), ("Granite", (168, 104, 76)), ("Diorite", (226, 226, 232)), ("Marble", (240, 236, 230)),
             ("Basalt", (76, 76, 90)), ("Obsidian", (70, 46, 110)), ("Mantle", (196, 64, 52)), ("Core", (255, 150, 40))]
    width, high = (5.72 - .3) / 4, (3.7 - 1.14 - .2) / 3
    for i, (name, c) in enumerate(names):
        row, n = i // 4, 4 if i < 8 else 1
        x0 = -(n * width + (n - 1) * .1) / 2 + i % 4 * (width + .1)
        y1 = 3.7 - row * (high + .1)
        button(x0, y1 - high, x0 + width, y1)
        x, y, s = x0 + width / 2, y1 - high / 2, .26
        for corners, t in (([(0, 1), (.87, .5), (0, 0), (-.87, .5)], 1), ([(-.87, .5), (0, 0), (0, -1), (-.87, -.5)], .8), ([(.87, .5), (0, 0), (0, -1), (.87, -.5)], .62)):
            d.polygon([at(x + a * s, y + b * s) for a, b in corners], tuple(int(v * t) for v in c) + (255,))
        for j, line in enumerate((name, "Layer")):
            d.text(at(x, y + .1 - j * .2), line, (255, 255, 255, 255), font(.17), "mm", stroke_width=4, stroke_fill=(0, 0, 0, 255))
    im.save("/tmp/board_model_screen_sketch.png")
    me = bpy.data.meshes.new("sketch")
    me.from_pydata([(-3, -.16, 1), (3, -.16, 1), (3, -.16, 4.7), (-3, -.16, 4.7)], [], [(0, 1, 2, 3)])
    uv = me.uv_layers.new()
    for i, c in enumerate(((0, 0), (1, 0), (1, 1), (0, 1))):
        uv.data[i].uv = c
    m = bpy.data.materials.new("sketch")
    m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    new, link = nt.nodes.new, nt.links.new
    picture, clear, shine, both, out = (new("ShaderNode" + n) for n in ("TexImage", "BsdfTransparent", "Emission", "MixShader", "OutputMaterial"))
    picture.image = bpy.data.images.load("/tmp/board_model_screen_sketch.png")
    link(picture.outputs["Color"], shine.inputs["Color"])
    link(picture.outputs["Alpha"], both.inputs[0])
    link(clear.outputs[0], both.inputs[1])
    link(shine.outputs[0], both.inputs[2])
    link(both.outputs[0], out.inputs["Surface"])
    me.materials.append(m)
    o = bpy.data.objects.new("sketch", me)
    bpy.context.scene.collection.objects.link(o)
    return o


def ground():
    me = bpy.data.meshes.new("ground")
    me.from_pydata([(-200, -200, 0), (200, -200, 0), (200, 200, 0), (-200, 200, 0)], [], [(0, 1, 2, 3)])
    m = bpy.data.materials.new("ground")
    m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    shine, out = nt.nodes.new("ShaderNodeEmission"), nt.nodes.new("ShaderNodeOutputMaterial")
    shine.inputs["Color"].default_value = (.09, .2, .05, 1)
    nt.links.new(shine.outputs[0], out.inputs["Surface"])
    me.materials.append(m)
    bpy.context.scene.collection.objects.link(bpy.data.objects.new("ground", me))


def render(names):
    sc = bpy.context.scene
    for o in [o for o in bpy.data.objects if o.type == "LIGHT"]:
        bpy.data.objects.remove(o)
    for m in bpy.data.materials:
        kinds = {n.type for n in m.node_tree.nodes}
        if "BSDF_PRINCIPLED" in kinds:
            light_of_the_game(m)
        elif "EMISSION" in kinds:
            next(n for n in m.node_tree.nodes if n.type == "EMISSION").inputs["Strength"].default_value = 1
    ground()
    sketch = screen()
    sc.world.node_tree.nodes["Background"].inputs[0].default_value = (.25, .5, .95, 1)
    sc.cycles.samples, sc.cycles.max_bounces, sc.cycles.pixel_filter_type = 8, 0, "BOX"
    cam = sc.camera
    for name in VIEWS if names in ("1", "all") else names.split(","):
        eye, look, angle = VIEWS[name.removesuffix("_empty")]
        sketch.hide_render = name.endswith("_empty")
        eye, look = (V((p[0], -p[2], p[1])) for p in (eye, look))
        cam.data.type, cam.data.angle = "PERSP", math.radians(angle)
        cam.location, cam.rotation_euler = eye, (look - eye).to_track_quat("-Z", "Y").to_euler()
        sc.render.resolution_x, sc.render.resolution_y = SIZES.get(name, (1200, 960))
        sc.render.filepath = f"/tmp/board_model_{name}.png"
        bpy.ops.render.render(write_still=True)
