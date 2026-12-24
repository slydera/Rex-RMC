# Rex Reincarnated in Minecraft

A fan-made Fabric mod for Minecraft 26.3, inspired by the Roblox mining game REx: Reincarnated. It is not affiliated with the game's makers. It has the **Prism of Chaos** pickaxe and a **backpack** for everything you mine.

![The Prism of Chaos in Minecraft](docs/prism_of_chaos.png)

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.20.1 or newer for Minecraft 26.3.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) and `rex-rmc-<version>.jar` in the `mods` folder.

## The Prism of Chaos

Get it from the Tools tab, with `/give @s rex:prism_of_chaos`, or by crafting it: a netherite pickaxe in the centre, a nether star above, an echo shard below, prismarine crystals at the sides and amethyst shards in the corners.

It breaks any breakable block in one hit, from twice as far away as other tools, and doubles ore drops. With every block, however far away, it also mines the block below that one, down to the level of your feet, and the two blocks right in front of you, so that you can walk straight on. These extra blocks never set off abilities. `/rex tunnel` turns them on or off for you.

Each block you mine can also set off:

| Ability | Chance | Luck | What it does |
|---|---|---|---|
| Light Refraction | 1 in 16 | x2.25 | A ray that bounces up to 7 times, mining what it hits |
| Color Shotgun | 1 in 85 | x2 | Seven glass shards; every 14th time, one thick beam (x2.5) |
| Prism Burst | 1 in 85 | up to x6.75 | A spinning prism that shoots up to 8 orbs, which fly in straight lines for up to 2.5 seconds, up to about 12 blocks far |
| Pyramidical Rupture | 1 in 135 | x2 | Mines out a pyramid 7 blocks high and 13 wide |

Luck multiplies ore drops. Every block mined with the pickaxe, by hand or by an ability, charges **Chaotization**: the circle on the right of the screen shows how far along it is. Each charge needs a random number of blocks from 10,000 to 30,000. When it is full, press **X** (changeable in Controls) for 60 to 90 seconds of speed and a 50% chance of an extra block each time you mine one. Press too early and the prism traps you, and the next charge costs more.

Chests and other blocks with contents, bedrock and protected areas are never touched.

All numbers are in [`PrismConfig.java`](src/main/java/io/github/slydera/rex/PrismConfig.java), marked as taken from the REx wiki, guessed, or changed for balance.

## The backpack

![The backpack](docs/backpack.png)

Everything you mine, with any tool, goes into your backpack instead of your inventory. It has no limit, stays with you when you die and is sorted by the rarity tiers of REx. What you just mined shows up at the left edge of the screen.

Open it with **V** (change it under Controls) or with the button next to the recipe book in your inventory.

- **Take:** pick a row and use the buttons, right-click a row for one, or Shift-click it for a stack.
- **Store:** click a slot of your inventory, Shift-click it for everything of that kind, or press *Store all* for all blocks and ore materials outside the hotbar.
- **Find:** search by name or tier, filter by kind, and sort by rarity, amount, name or most recent.
- **Auto-collect** switches the whole thing off, and mined blocks go to your inventory again.

Tools, renamed items and other things that don't stack as plain items stay out. So do blocks that break on their own, such as the rest of a cactus.

The tier of each item is set by the tags in [`data/rex/tags/item/tier`](src/main/resources/data/rex/tags/item/tier). The tier names and colours are from the REx wiki; which Minecraft item is in which tier was picked for this mod. The textures come from [`art/build_backpack_gui.py`](art/build_backpack_gui.py). The font is Montserrat, under the [SIL Open Font License](src/client/resources/assets/rex/font/montserrat_license.txt).

## Block names

A box above the hotbar shows the name of the block under your crosshair, in the colour of its rarity. It works in every world.

## The mines

![The world selector](docs/worlds.png)

`/mine join` opens the world selector. Each world is an island of its own in a dimension that everyone on the server shares, so friends who join meet there. `/mine leave`, or the button in the selector, takes you back to where you came from.

**World 1, Natura** is an old kingdom around the World Tree, modelled on the first world of REx. The mine goes down inside the tree, through nine layers of 64 blocks each. There are no ores in it yet.

- **The layers go on forever to all sides.** Dig out of the island and there is always more of the same rock. It is only made where somebody digs, so from outside you see the tunnels sticking out of the island.
- **The mine resets.** The panel at the top of the screen shows the mine's capacity and how deep you are. Everything that anyone mines fills the capacity, and one player who mines without a break with the Prism of Chaos needs about 10 minutes for the 100,000 blocks. At 100% everyone in the mine goes back to the spawn and the mine is made new, together with whatever was built or left in it. Operators can do that at any time with `/mine reset`. The number is `capacity` in [`MineWorld.java`](src/main/java/io/github/slydera/rex/mine/MineWorld.java).
- The mine glows by itself, so you don't need torches. Press **N** (changeable in Controls) for night vision, which stays on until you leave the world.
- You don't get hungry there, you always have at least 4 of the 10 drumsticks, and falls don't hurt.
- `/mine join natura` goes there without the selector.
- Only the mine can be dug or built in. The scenery is safe from hands, buckets, abilities and explosions, except in creative mode.
- Falling off the island puts you back at the spawn, unhurt.
- The islands also appear in worlds that you made before you had the mod.

The blocks of the island are in `src/main/resources/worlds/natura.bin`, which [`art/natura/build.py`](art/natura/build.py) writes. When a new version of the mod changes them, the island is made again the next time the world is opened, and **what players dug or built there is gone**. The old chunks stay in `dimensions/rex/natura_backup` in the save, until the island changes again. The textures of the selector come from [`art/build_worlds_gui.py`](art/build_worlds_gui.py), and its picture of the island is rendered in Blender by [`art/natura/island_picture.py`](art/natura/island_picture.py). More worlds can be added in [`MineWorld.java`](src/main/java/io/github/slydera/rex/mine/MineWorld.java), with a dimension of the same name in `data/rex`.

## Trying it out

Operators can use `/rex ability refraction|shotgun|prism_beam|burst|pyramid` and `/rex charge`.

## Build

Needs Java 25.

- `./gradlew build` makes the jar in `build/libs` and runs the server tests.
- `./gradlew runClient` starts the game with the mod.
- `./gradlew runClientGameTest` plays through every ability, the backpack and the mines, and saves screenshots in `build/run/clientGameTest/screenshots`. Add `-PclientTest=MineClientGameTest` to run only one of the tests.

## The 3D model

[`art/prism_of_chaos.blend`](art/prism_of_chaos.blend) opens in Blender 5.3. It is generated by [`art/build_prism.py`](art/build_prism.py), which also writes the meshes the game loads (`pip install bpy`, then `python3 art/build_prism.py`). Edit the script rather than the .blend, or the next run overwrites your changes.
