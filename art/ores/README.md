# The ore blocks

Every ore of World 1 up to Mythic, modelled in Blender after its picture on the [REx wiki](https://rex-reincarnated.fandom.com/wiki/World_1). Iron, copper, coal, gold, emerald and quartz are Minecraft's own blocks.

- `stone.py`, `basalt.py` ... `core.py`: one function for each ore of a layer. An ore that is in several layers is in the file of the first one.
- `orekit.py`: the tools for them. Colours, patterns, meshes, and Blender's unwrapping and shadows.
- `build.py`: writes the models and textures. `python3 art/ores/build.py ruby` makes one ore, without a name it makes everything.
- `preview.py`: draws finished ores as the game shows them, in a second.
- `finish.py`: writes everything else that a block needs, from `src/main/resources/ores.json`, and `ores.blend` with all models.
- `sprites.py`: the particles.

Needs `pip install bpy numpy pillow`, with bpy 5.3.

## A new ore

1. Add it to `src/main/resources/ores.json`: id, name, tier, "1 in" rarity and layers, counted from 0.
2. Write its function. This is a cube with a painted texture:

```python
@ore("ruby")
def ruby(o):
    def paint(s):
        _, edge, shade = cells(s.p, 6, seed=3)
        return ramp(shade, (0, "#7a0c14"), (1, "#e02838")) * (0.7 + 0.3 * smooth(edge, 0, 0.1))[..., None]
    o.cube(paint)
```

3. Run `build.py ruby`, look at `preview.py ruby`, then run `finish.py` and start the game.

`o.mesh` takes any shape and paints it by the point and direction of the surface. `o.flat` gives a shape one colour. `o.picture` puts a see-through picture on a `panel`. With `frames`, a paint function is called for each frame with `s.t` from 0 to 1; use `loop(s.t)` and `wave(s.t)` so that the end meets the start.

Common ores are plain cubes, because thousands of them can be on screen. The rarer an ore, the more it may have: moving textures, glow, spheres, rings, crystals and particles.
