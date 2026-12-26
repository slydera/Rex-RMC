# The ore blocks

Every ore of World 1 up to Mythic, modelled in Blender after its picture on the [REx wiki](https://rex-reincarnated.fandom.com/wiki/World_1). Iron, copper, coal, gold, emerald and quartz are Minecraft's own blocks.

- `stone.py`, `basalt.py` ... `core.py`: one function for each ore of a layer. An ore that is in several layers is in the file of the first one.
- `caves.py`: the ores that are only in caves. In `ores.json` they have `cave` and an empty `layers`.
- `cave_rocks.py`: what the walls of the special caves are made of, and Minecraft's own ores in these rocks. Each rock is one large picture over 4 x 4 blocks, so that cracks and veins run on from block to block. These are plain Minecraft cubes and need none of the tools below.
- `orekit.py`: the tools for them. Colours, patterns, meshes, and Blender's unwrapping and shadows.
- `build.py`: writes the models and textures. `python3 art/ores/build.py ruby` makes one ore, without a name it makes everything.
- `fx.py`: the live effects: glow, fog, rings, sparks, flames, lightning. The looks are drawn by `src/client/resources/assets/rex/shaders/include/ore_fx.glsl`.
- `preview.py`: draws finished ores with the game's own shader, alone and in a wall of their rock. `--gif` makes them move, `--against <folder>` puts the wiki's picture beside them.
- `icons.py`: draws the pictures for the inventory of ores with effects, because only still pictures fit there.
- `finish.py`: writes everything else that a block needs, from `src/main/resources/ores.json`, and `ores.blend` with all models.

Needs `pip install bpy numpy pillow moderngl`, with bpy 5.3.

## A new ore

1. Add it to `src/main/resources/ores.json`: id, name, tier, "1 in" rarity and layers, counted from 0.
   To put an ore into a cave as well, add it to `ores` in `src/main/resources/caves.json`, with its rarity there. An ore that is only in one type of cave needs both.
2. Write its function. This is a cube with a painted texture:

```python
@ore("ruby")
def ruby(o):
    def paint(s):
        _, edge, shade = cells(s.p, 6, seed=3)
        return ramp(shade, (0, "#7a0c14"), (1, "#e02838")) * (0.7 + 0.3 * smooth(edge, 0, 0.1))[..., None]
    o.cube(paint)
```

3. Run `build.py ruby`, look at `preview.py ruby`, then run `icons.py ruby` if it has effects, and `finish.py`. Start the game.

`o.mesh` takes any shape and paints it by the point and direction of the surface. `o.flat` gives a shape one colour. With `frames`, a paint function is called for each frame with `s.t` from 0 to 1; use `loop(s.t)` and `wave(s.t)` so that the end meets the start.

Textures become 16 pixels wide with a few colours and hard steps, like Minecraft's own, so that the ores fit the rock around them. Paint large, clear shapes: anything finer than a sixteenth of a block only becomes noise.

## Effects

Everything that shines, burns or moves is drawn live and smooth instead of being painted on. Each call adds a layer:

```python
o.flare("glow", "#7a30ff", "#5a20ff", size=1.5)                                    # faces the player
o.disc("ring", "#ffe24a", "#a060ff", size=1.1, tilt=(16, -9), p=(0.4, 1))          # lies flat around the ore
o.sides("veins", "#ff9a30", "#ff3010", p=(0.3, 0.4))                               # on the sides of the cube
o.swarm("spark", ["#c8a0ff", "#fff27a"], count=10, motion="orbit", speed=0.8)      # many small ones
o.bolts("#ffffff", "#60a0ff", count=2, reach=(0.45, 0.9))                          # lightning
```

`fx.py` explains the settings, and the comments in `ore_fx.glsl` say what the two numbers in `p` do for each look. In the game, `OreEffects.java` draws them for the closest ores; further away they fade.

Common ores have next to none, because thousands of them can be on screen. The rarer an ore, the more it may have.
