# Rex Reincarnated in Minecraft

A fan-made Fabric mod for Minecraft 26.3, inspired by the Roblox mining game REx: Reincarnated. It is not affiliated with the game's makers. It has two pickaxes, the **Prism of Chaos** and the **Stone Ravager**, a **pickaxes menu**, a **blacksmith** who makes them, a **gear shop** with the first gear, the **Galedrive**, a **backpack** for everything you mine, a **mine** with 126 ores of the game and its caves, an **ore index** that says where each of them is and what it is for, a **Teleportation Board** that takes you to any of its layers, a **Worldloom** to craft the way there, **settings** for every player and an **admin panel** to change all of it.

![The Prism of Chaos in Minecraft](docs/prism_of_chaos.png)

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.20.1 or newer for Minecraft 26.3.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) and `rex-rmc-<version>.jar` in the `mods` folder.

## The Prism of Chaos

For now it only comes from the Creative inventory (Tools tab), or with `/give @s rex:prism_of_chaos` like any item. In the [pickaxes menu](#the-pickaxes-menu) it is locked until you have had it in your inventory. A way to earn it comes in a later version.

It breaks any breakable block in one hit, from twice as far away as other tools, and has a luck of 2. With every block, however far away, it also mines the block below that one, down to the level of your feet, and the two blocks right in front of you, so that you can walk straight on. When you mine down, only the block you aim at goes. These extra blocks never set off abilities. You can turn them off in the [settings](#the-settings).

Each block you mine can also set off:

| Ability | Chance | Luck | What it does |
|---|---|---|---|
| Light Refraction | 1 in 16 | x2.25 | A ray that bounces up to 7 times, mining what it hits |
| Color Shotgun | 1 in 85 | x2 | Seven glass shards; every 14th time, one thick beam (x2.5). They leave the blocks on your crosshair, so that you can keep mining |
| Prism Burst | 1 in 85 | up to x6.75 | A spinning prism that shoots up to 8 orbs, which fly in straight lines for up to 2.5 seconds, up to about 12 blocks far |
| Pyramidical Rupture | 1 in 135 | x2 | Mines out a pyramid 11 blocks high and 7 wide |

The pickaxe's own luck of 2 multiplies with that of the ability. In the mines it makes [ores](#the-ores) more likely, everywhere else it multiplies ore drops. Every block mined with the pickaxe, by hand or by an ability, charges **Chaotization**: the circle on the right of the screen shows how far along it is. Each charge needs a random number of blocks from 10,000 to 30,000. When it is full, press **X** (changeable in Controls) for 60 to 90 seconds of speed and a 50% chance of an extra block each time you mine one. Press too early and the prism traps you, and the next charge costs more.

Chests and other blocks with contents, bedrock and protected areas are never touched.

All numbers are in [`PrismConfig.java`](src/main/java/io/github/slydera/rex/PrismConfig.java), marked as taken from the REx wiki, guessed, or changed for balance. The [admin panel](#the-admin-panel) changes them in the game.

## The Stone Ravager

![The Stone Ravager in the hand of a player in the smithy](docs/stone_ravager.png)

A tier 2 pickaxe with two blades, the first one that the [blacksmith](#the-blacksmith) makes. It is unbreakable and as fast as a golden pickaxe with Efficiency IV: about 3.6 times as fast as a diamond pickaxe. In [the mines](#pickaxes-in-the-mines) one tap is enough for every block. Its ability is the **tunnel**: every block takes the one behind it along, on the side away from you, and both take the one below. The two blocks right in front of you go too, so that you can walk straight on. When you mine down, only the block you aim at goes. It also brings luck: 1.25 times, so ores in the mines are 25% more likely with it.

Its numbers are in [`StoneRavagerItem.java`](src/main/java/io/github/slydera/rex/StoneRavagerItem.java), and the [admin panel](#the-admin-panel) changes them in the game.

## The pickaxes menu

![The pickaxes menu](docs/pickaxes.png)

Press **P** (changeable in Controls) to see every pickaxe of the mod. Those that you haven't unlocked yet only show a lock and *???*, not what they are, and can't be opened. Click one of the others to see it in 3D: it turns by itself, or drag it to turn it and scroll to zoom. Next to it are its description, its luck and all of its abilities, each with its own chance and luck. All numbers are the ones that hold for you right now, also when the [admin panel](#the-admin-panel) has changed them.

The [blacksmith](#the-blacksmith) unlocks the Stone Ravager by making it. A pickaxe that you have had in your inventory counts as unlocked too, and it stays unlocked if you lose it or die. That is also how the Prism of Chaos is unlocked for now: take it from the Creative inventory once.

**Equip pickaxe**, the button below the model, puts the pickaxe in your hand. You can only have one of each in your inventory, so the button is off while you have it. It needs a free slot, and nothing is lost: if your hotbar is full, what you held moves there.

An equipped pickaxe is bound to you. In anybody else's hands it mines like an empty hand, sets off no abilities, and its name and tooltip say whose it is. There is only ever one: if you drop it, give it away or lose it, you can equip it again, and the one from before disappears. One that lies in a closed chest goes when somebody opens the chest. Pickaxes that come from `/give`, the Creative inventory or the admin panel are bound to nobody.

Minecraft uses P for its *Social Interactions* screen. As long as both are on the same key, the pickaxes menu opens. To use the other one too, give either a different key in Controls.

**In the code:** a new pickaxe needs a line in [`Pickaxe.java`](src/main/java/io/github/slydera/rex/settings/Pickaxe.java) and a page in [`PickaxePage.java`](src/client/java/io/github/slydera/rex/client/pickaxes/PickaxePage.java), which lists its abilities with the settings that they get their numbers from. Its `earnable` in `Pickaxe.java` says whether the game has a way to earn it, or only the Creative inventory has it. The server decides who may equip it in [`EquipPickaxe.java`](src/main/java/io/github/slydera/rex/EquipPickaxe.java), and [`WareBond.java`](src/main/java/io/github/slydera/rex/WareBond.java) binds it to the player. The clover comes from [`art/build_luck.py`](art/build_luck.py). The little moving pictures of the abilities are in [`AbilityModels.java`](src/client/java/io/github/slydera/rex/client/pickaxes/AbilityModels.java).

## The blacksmith

![The blacksmith's house in Natura](docs/blacksmith.png)

Bram Emberroot has his forge in Natura, between the World Tree and the east gate of the old town. Two signposts on the way lead there. Walking in opens a menu: talk to him, look at the recipes, or leave. It can be turned off in the settings (*Gameplay*).

![The talk with the blacksmith](docs/blacksmith_talk.png)

The first talk is a scene with its own camera. He tells about Natura and the World Tree, you choose what to answer, and at the end he shows what he can make. **Esc** skips it. After that, his recipes are open to you, he greets you by how far you are, and he has a few stories to tell. Talks and menus are everybody's own: other players nearby see him working at his anvil.

![The recipe of the Stone Ravager](docs/blacksmith_recipe.png)

The recipe menu shows the pickaxe in 3D, what it can do, and each material with how much you have in backpack and inventory together, where it is found and how rare it is. Press **J** to open it anywhere, also in the mine. The key can be changed in Controls.

- *Pin to screen* puts the list at the right of the screen. Materials are grey and turn green once you have enough. A click on a single material takes it off the screen or puts it back. The list moves out of the way of status effects, the charge circle and scoreboards, and can be hidden in the settings (*Visuals*). The list has **a page for each layer** of the mine, with the ores and the rock that you find there. What is in more than one of these layers, like Copper and Quartz, is on all of their pages. When you get to another layer, its page opens by itself. The **left and right arrow keys** turn the pages, and so do *Previous* and *Next* while the chat or your inventory is open. You can choose other keys in the [settings](#the-settings) (*Visuals*, *Pinned recipe*) or in Controls. Several pinned recipes follow each other.
- *Craft* lights up when everything is there and you are close to the blacksmith. It uses up the materials, Bram forges the pickaxe in front of you, and it is yours in the [pickaxes menu](#the-pickaxes-menu).

The Stone Ravager takes what it takes in REx: 1 Petrified Wood, 2 Chalcedony, 5 Chrysoberyl, 5 Yvonite, 65 Druzurite, 950 Quartz, 650 Copper, 10,000 Basalt and 15,000 Stone. The [admin panel](#the-admin-panel) can make all amounts smaller or larger, and give a player everything that a recipe needs.

**In the code:** every pickaxe that he makes is a line in [`WareRecipe.java`](src/main/java/io/github/slydera/rex/smith/WareRecipe.java). The menus, the list on the screen, the Craft button and the scene work with any of them. The server decides in [`Smith.java`](src/main/java/io/github/slydera/rex/smith/Smith.java) who may craft what. What he says is in [`SmithScript.java`](src/client/java/io/github/slydera/rex/client/smith/SmithScript.java), with the texts in `en_us.json`. He is modelled in Blender by [`art/build_blacksmith.py`](art/build_blacksmith.py), the menus' pictures come from [`art/build_smith_gui.py`](art/build_smith_gui.py), and his voice from [`art/smith/voice.py`](art/smith/voice.py).

## The gear shop

![The gear shop on the hill in Natura](docs/gear_shop.png)

The gear shop, *The Windworks*, is in the red house on the market hill of Natura: up the steps past the colourful houses. Three signposts on the way lead there. It belongs to Juno Quill, a heron who never learned to fly and builds speed instead. It works like the [blacksmith's](#the-blacksmith): walking in opens a menu, the first talk is a scene with answers to choose from, and after that her recipes are open to you, can be pinned to the screen and are also on **J**.

![The recipe of the Galedrive](docs/gear_recipe.png)

### The Galedrive

![The Galedrive on the back of a player](docs/galedrive.png)

Tier 2 gear and our own idea, not from REx: two small turbines on a harness. It gives you the speed of **Speed II** (+40%) wherever you are, on top of potions and of the double speed on the island. It never breaks and stays with you when you die.

It is worn in the **gear slot**, a new slot next to the armor, above the one for the shield. So armor, elytra and shield stay where they are. Put it in by hand or with Shift-click, right-click with it in your hand, or use the button in the shop. Everybody sees it on your back, in your inventory and in third person: the turbines spin up when you run and leave a trail of wind. In first person nothing of it is in the way. Under a cape it takes the place of the cape. Like an equipped pickaxe, it is bound to whoever had it made, and the shop gives you a new one if you lose it.

It takes 1 Tanzanite, 5 Bluesteel, 20 Cobalt, 35 Turquenite, 375 Hemimorphite, 2,050 Iron, 2,800 Copper and 20,000 Basalt. All of that is in the Basalt layer, and in amounts that fill up **at the same pace**: when you have 30% of the basalt, you have about 30% of everything else. Only the Tanzanite, which is Surreal, is a matter of luck. [`GearRecipeGameTest.java`](src/gametest/java/io/github/slydera/rex/test/GearRecipeGameTest.java) checks that with simulated players who mine with the Stone Ravager.

The welcome menu, the sounds and the trail can be turned off in the settings. The [admin panel](#the-admin-panel) can change the speed, and give the gear or its materials to a player.

**In the code:** gear is a line in [`Gear.java`](src/main/java/io/github/slydera/rex/gear/Gear.java) and one in [`WareRecipe.java`](src/main/java/io/github/slydera/rex/smith/WareRecipe.java), the slot is [`GearSlot.java`](src/main/java/io/github/slydera/rex/gear/GearSlot.java), and [`WornGearLayer.java`](src/client/java/io/github/slydera/rex/client/gear/WornGearLayer.java) draws it on players. The models come from Blender: [`build_galedrive.py`](art/build_galedrive.py) and [`gear/build.py`](art/gear/build.py). Juno is made by [`build_tinker.py`](art/build_tinker.py), and what she says is in [`TinkerScript.java`](src/client/java/io/github/slydera/rex/client/smith/TinkerScript.java).

## The backpack

![The backpack](docs/backpack.png)

Everything you mine, with any tool, goes into your backpack instead of your inventory. It has no limit, stays with you when you die and is sorted by the rarity tiers of REx. What you just mined shows up at the left edge of the screen.

Open it with **V** (change it under Controls) or with the button next to the recipe book in your inventory.

- **Take:** pick a row and use the buttons, right-click a row for one, or Shift-click it for a stack.
- **Store:** click a slot of your inventory, Shift-click it for everything of that kind, or press *Store all* for all blocks and ore materials outside the hotbar.
- **Find:** search by name or tier, filter by kind, and sort by rarity, amount, name or most recent.
- **Layer:** the small text below each name says in which layers of the mine it is found, or in which cave.
- **Rarity:** each ore of the mines shows its 1 in X in small letters next to its name, and next to its picture when you pick it. The numbers are for the layers and without luck, and follow what the admin panel has changed.
- **Auto-collect** switches the whole thing off, and mined blocks go to your inventory again.

Tools, renamed items and other things that don't stack as plain items stay out. So do blocks that break on their own, such as the rest of a cactus.

The tier of each item is set by the tags in [`data/rex/tags/item/tier`](src/main/resources/data/rex/tags/item/tier). The tier names and colours are from the REx wiki; which Minecraft item is in which tier was picked for this mod. Nothing is above Mythic yet, the higher tiers are for later. The textures come from [`art/build_backpack_gui.py`](art/build_backpack_gui.py). The font is Montserrat, under the [SIL Open Font License](src/client/resources/assets/rex/font/montserrat_license.txt).

## The way into World 1

![A Worldloom and a gate to Natura](docs/gate.png)

World 1 is locked until you craft your way in. It takes about as much as a first diamond pickaxe, and nothing from the Nether.

**1. Craft a Worldloom** at a crafting table. The recipe is in everyone's recipe book from the start.

| | | |
|---|---|---|
| Copper Ingot | Iron Ingot | Copper Ingot |
| any log | Crafting Table | any log |
| Stone Bricks | Stone Bricks | Stone Bricks |

**2. Weave a Worldknot of Natura** in it. The loom starts empty, and the book on its left lists the worlds. Point at Natura to see what its knot needs, and click it to see where everything goes:

![The screen of the Worldloom](docs/worldloom.png)

- 4 Redstone Dust
- 4 Copper Ingots
- 8 Torches
- any sapling
- 1 Diamond
- 8 Cobbled Deepslate
- a Compass in the middle

Point at a place to see where to find what goes there. Once a world is picked in the book, *Fill* takes everything you have from your inventory and your [backpack](#the-backpack). What is in the loom when you close it comes back to you. The green book button hides the list.

**3. Put the knot on the ground**, somewhere 5 blocks wide and 5 high. The knot rises, a ring of woven gold grows around it, its six gems light up one pair after the other, and with a flash the way is open. That takes about 5 seconds. Through it you look into a meadow of Natura, with a path that leads to the World Tree. Walk through it, and World 1 is open to you for good, also after dying: from then on `/mine join` works from everywhere. If you break the gate, you get the knot back. Friends can walk through your gate too.

Without the knot, the world selector shows a padlock and what to do. This also counts for players who had been to World 1 before version 0.17.0.

**For operators:** `/mine unlock <players>` and `/mine lock <players>` do it without crafting. The [admin panel](#the-admin-panel) has the same as buttons, a button for a Worldknot, and two switches: whether worlds are locked at all, and whether a gate lets everyone through or only those who wove a knot themselves.

The recipe of the knot is in [`Worldknot.java`](src/main/java/io/github/slydera/rex/loom/Worldknot.java), where knots for more worlds can be added. The ring of the gate takes the colour of its world. What grows on it (`world_gate_<world>` and `world_gate_<world>_bloom`) and what you see through it are made for each world: a sky (`sky_<world>.png`) and a landscape of small blocks (`world_view_<world>`, from [`view.py`](art/worldloom/view.py)). [`GateScene`](src/client/java/io/github/slydera/rex/client/loom/GateScene.java) draws that landscape as through a window, so it moves as you walk around the gate. The loom, the knot and the gate are modelled in Blender by [`art/worldloom/build.py`](art/worldloom/build.py) and [`gate.py`](art/worldloom/gate.py), and the screen is drawn by [`art/worldloom/gui.py`](art/worldloom/gui.py).

## The mines

![The world selector](docs/worlds.png)

`/mine join` opens the world selector, once you have [found the way in](#the-way-into-world-1). Each world is an island of its own in a dimension that everyone on the server shares, so friends who join meet there. `/mine leave`, or the button in the selector, takes you back to where you came from, or in front of the gate you went through.

**World 1, Natura** is an old kingdom around the World Tree, modelled on the first world of REx. The mine goes down inside the tree, through nine layers of 128 blocks each, down to 1,152 blocks below the surface, with [ores](#the-ores) in all of them.

- **The layers go on forever to all sides.** Dig out of the island and there is always more of the same rock. It is only made where somebody digs, so from outside you see the tunnels sticking out of the island.
- **The mine resets.** The panel at the top of the screen shows the mine's capacity and how deep you are. Everything that anyone mines fills the capacity, and one player who mines without a break with the Prism of Chaos needs about 10 minutes for the 100,000 blocks. At 100% everyone in the mine goes back to the spawn and the mine is made new, together with whatever was built or left in it. A short beep tells everyone in that world. Operators can do that at any time with `/mine reset`. The number is `capacity` in [`MineWorld.java`](src/main/java/io/github/slydera/rex/mine/MineWorld.java).
- **Pickaxes are stronger in there**, all of them. See [below](#pickaxes-in-the-mines).
- The mine glows by itself, so you don't need torches. Press **N** (changeable in Controls) for night vision, which stays on until you leave the world.
- On the island you run and jump **twice as fast**, and you can **jump again in the air**: press jump a second time for a boost upwards and to where you are walking. Both end at the edge of the mine and don't work in it. The numbers are in [`IslandMovement.java`](src/main/java/io/github/slydera/rex/mine/IslandMovement.java).
- A box above the hotbar shows the name of the block under your crosshair, in the colour of its rarity.
- You don't get hungry there, you always have at least 4 of the 10 drumsticks, and falls don't hurt.
- `/mine join natura` goes there without the selector.
- Only the mine can be dug or built in. The scenery is safe from hands, buckets, abilities and explosions, except in creative mode.
- **World destruction:** operators can turn that protection off with a switch on the *Mine* page of the [admin panel](#the-admin-panel). Then TNT, creepers and abilities break the island too, and players in survival can break and build everywhere on it. It is off at first, and always holds for everyone. *Restore the island*, the button below it, or `/mine restore` puts every block back as it was made, within seconds, and makes the mine new as well. Whatever was built or dropped there is gone. If somebody blows up the spawn, the ground there comes back as soon as the next player arrives.
- Falling off the island puts you back at the spawn, unhurt.
- The islands also appear in worlds that you made before you had the mod.

### The Teleportation Board

![The Teleportation Board beside the entrance of the mine](docs/teleport_board.png)

It stands right of the entrance of the World Tree and has a button for each layer, with its rock and its name. **Look at a button and click**, left or right, with anything in your hand and from up to 9 blocks away. You arrive somewhere in the middle of that layer, in a room of 3x3x3 blocks in rock where nobody has dug yet. It is a new one each time. *Teleport to surface* in the [settings](#the-settings) or `/mine join` brings you back up.

**Back to pre-reset location** takes you to where you were in the mine when it was last made new, so that you can go on there. You get a room there too, as the tunnels are gone. The button is grey as long as there is no such place.

- The rock around a new room is never ore by itself. Ores are rolled as soon as you mine, as everywhere else, so teleporting over and over finds nothing. A room doesn't count towards the mine's capacity.
- The [admin panel](#the-admin-panel) has the size of the rooms (*Mine* page), and the [settings](#the-settings) a switch for the sounds.
- Builders in creative mode can break it while they sneak. All of it goes at once.

The frame is modelled in Blender by [`art/teleport_board/build.py`](art/teleport_board/build.py), and its place on the island is in [`art/natura/teleport_board.py`](art/natura/teleport_board.py). [`TeleportBoard.java`](src/main/java/io/github/slydera/rex/mine/TeleportBoard.java) says which button is where, [`BoardRenderer.java`](src/client/java/io/github/slydera/rex/client/mine/BoardRenderer.java) draws them, and [`MineRooms.java`](src/main/java/io/github/slydera/rex/mine/MineRooms.java) makes the rooms.

### Pickaxes in the mines

In the mine worlds this holds for every pickaxe, also for Minecraft's own ones. Outside it is as it always was.

- **One tap breaks any block**, whatever it is made of. With the button held, they all mine as fast as the Prism of Chaos: 20 blocks a second.
- **Twice the reach.**
- **They don't wear out.** The damage that a pickaxe already has stays.

The [admin panel](#the-admin-panel) can change or turn off each of these. The code is in [`MinePickaxes.java`](src/main/java/io/github/slydera/rex/mine/MinePickaxes.java).

### The music of Natura

The first time you arrive, you complete the challenge *World 1*, with the sound that Minecraft plays for challenges. A few seconds later the music starts. There are five calm songs, about 15 minutes in all:

- *Under the World Tree* (piano, harp, strings and flute)
- *The Mossy Path* (guitar, flute and clarinet)
- *Lanterns of the Old Town* (a slow waltz for celesta, harp and clarinet)
- *Rain on the Leaves* (almost only a piano)
- *Deep Roots* (kalimba, cello and horn)

They come in a random order, each once before any comes again, with a break of 10 to 30 seconds. *Music* on the Sounds page of the [settings](#the-settings) turns them off, and *Music* in Minecraft's own sound options makes them louder or softer. Minecraft's *Music Toast* option shows their names.

The songs were written for this mod, note by note in [`art/music/songs.py`](art/music/songs.py). [`art/music/build.py`](art/music/build.py) plays them with the instruments of the soundfont MuseScore General (MIT licence) and writes them into the mod. [`MineMusic.java`](src/client/java/io/github/slydera/rex/client/mine/MineMusic.java) says which song is next, and is where songs of other worlds go.

The blocks of the island are in `src/main/resources/worlds/natura.bin`, which [`art/natura/build.py`](art/natura/build.py) writes. When a new version of the mod changes them, the island is made again the next time the world is opened, and **what players dug or built there is gone**. The old chunks stay in `dimensions/rex/natura_backup` in the save, until the island changes again. The textures of the selector come from [`art/build_worlds_gui.py`](art/build_worlds_gui.py), and its picture of the island is rendered in Blender by [`art/natura/island_picture.py`](art/natura/island_picture.py). More worlds can be added in [`MineWorld.java`](src/main/java/io/github/slydera/rex/mine/MineWorld.java), with a dimension of the same name in `data/rex`.

The blacksmith's house stands between the World Tree and the east gate of the old town, at -49 67 45. Its blocks are in [`art/natura/smithy.py`](art/natura/smithy.py), which is built last and keeps the rest of the island as it was. The sign on the house, the signposts on the way and the tools inside are modelled in Blender by [`art/smithy/build.py`](art/smithy/build.py), and are blocks of their own without an item ([`SmithBlocks.java`](src/main/java/io/github/slydera/rex/smith/SmithBlocks.java)). Where the blacksmith stands and what counts as inside is in [`Smithy.java`](src/main/java/io/github/slydera/rex/smith/Smithy.java).

## The ores

![Some of the ores](docs/ores.png)

The mine has every ore of REx's World 1 up to the Mythic tier: 121 in the layers and 5 that are only in [caves](#the-caves). Each is in the layers where the [wiki](https://rex-reincarnated.fandom.com/wiki/World_1) has it and as rare as there. Copper, iron, coal, gold, emerald and quartz are Minecraft's blocks. The other 120 are new ones, modelled after their pictures on the wiki, and those that are spheres in REx are spheres here too. They are in a creative tab of their own, and the item shows its tier and rarity.

Rare ones glow, burn, spark and swirl like in REx. These effects are drawn live with a shader, for the ores within 40 blocks that you can see. Minecraft's own **Particles** setting thins out the sparks, and on *Minimal* only the glow and the rings are left.

| Tier | Ores of the layers | 1 in |
|---|---|---|
| Common | 24 | 25 to 750 |
| Uncommon | 23 | 1,000 to 8,500 |
| Rare | 20 | 10,500 to 28,200 |
| Master | 22 | 40,320 to 89,000 |
| Surreal | 17 | 95,500 to 355,555 |
| Mythic | 15 | 500,000 to 900,100 |

Exotic and higher tiers are not in yet. The rock of the layers itself has the tier Layer.

**How a block is rolled**

- Nothing is hidden in the rock beforehand. A block is rolled once, at the moment when you uncover it by mining the block next to it, or when an ability reaches it. So X-ray doesn't help.
- One random number decides between all ores of the layer and plain rock. Each ore has its own share of it, exactly as large as its rarity says. The numbers come from a strong generator that starts from random noise of the computer, not from the world's seed.
- **Luck** multiplies the chances, for Common ores by 3 at most, so that they don't cover everything. The Prism of Chaos has a luck of 2, the Stone Ravager of 1.25, and every other tool of 1.
- **Protection from droughts:** from Uncommon up, each player has a counter for every ore. As long as an ore isn't overdue, its chance stays the same, a bit below the listed one (82%). Once you have been without it for longer than its rarity says, the chance climbs with every block until you find it, and then starts again. Both make up for each other: on average you still find it as often as the wiki says, but endless bad luck can't happen. In 99 of 100 cases it takes no more than about 3 times the listed number of blocks, instead of 4.6 times with plain luck.
- You hear a chime when you uncover an ore from Master up. Surreal and Mythic ones show up in the chat once you have mined them, and Mythic ones for everyone in the mine.
- The Prism of Chaos uncovers about 500 blocks a second with an average luck of 4.6, measured in a minute of mining without a break. At that pace one particular Mythic ore turns up about every 4 to 7 minutes, a Surreal one every 40 seconds to 2.5 minutes.

The ores are listed in [`ores.json`](src/main/resources/ores.json). [`art/ores`](art/ores) has the scripts that model them in Blender and says how to add more.

## The ore index

![The rarest ores in the index](docs/ore_index.png)

Press **M** to see every ore of the mod on the colour of its rarity, with its chance and its layers. The button at the top right sorts them by rarity or by layer and cave. The search finds names, tiers, layers, caves and recipes: *stone ravager* shows the seven ores that it needs.

![The page of an ore](docs/ore_index_page.png)

Click an ore to see it in 3D: it turns by itself, or drag it to turn it and scroll to zoom. Next to it are its rarity, its chance, its world, how many you have, every layer and cave that has it with the chance there, and what it is used for: each recipe, with how much it needs and how much of that you have. The arrow keys go to the next ore, and Escape goes back to the list. The chances are the ones that hold for you right now, also when the [admin panel](#the-admin-panel) has changed them. They don't include your luck.

The key can be changed in the [settings](#the-settings) and in Controls. Some map mods open their map with M as well. If you use one, give either a different key.

**In the code:** the index has no list of its own. [`OreGuide.java`](src/client/java/io/github/slydera/rex/client/index/OreGuide.java) takes the ores from `ores.json`, the caves from `caves.json` and the recipes from [`WareRecipe.java`](src/main/java/io/github/slydera/rex/smith/WareRecipe.java), so new ores and the recipes of new pickaxes show up by themselves. [`DarkStyle.java`](src/client/java/io/github/slydera/rex/client/ui/DarkStyle.java) is the black look that it shares with the blacksmith.

## The caves

![The caves](docs/caves.png)

While you mine, you sometimes break into a cave. It opens from the block you mined and leads away from you, and is anything from a single hall of 450 blocks to a row of halls with 12,000. Most are 9 to 21 blocks high. About half of them are made of the rock of the layers and have their ores. The others are one of the eight special types of World 1, in any layer, with walls of their own block and their own list of ores, many of which are more common there than in the layers. Five ores are found nowhere else.

| Cave | Made of | 1 in | Ores only found there |
|---|---|---|---|
| Frozen | Ice | 8 | Cryotic (Mythic, 1 in 206,000) |
| Metallic | Reflectistone | 11 | Reflectix (Master, 1 in 4,000) |
| Geode | Crystallized Stone | 12 | |
| Elemental | Celestone | 17 | Intoxium (Surreal, 1 in 25,000) |
| Divine | Etherstone | 20 | Divinessence (Surreal, 1 in 16,000) |
| Prismatic | Prismatistone | 27 | Opal (Surreal, 1 in 9,900) |
| Void | Voidstone | 35 | |
| Gilded | Goldstone | 5,700 | none yet, but every ore of all layers is in it, 2.5 times as rare as there |

The other cave ores of World 1 are Exotic or rarer, and those tiers are not in yet: Teslarium, Drusentyl, Altovite, Hallowed Prism, Ophanim, π, Void Reaver, Cerlustrium, Empress of Light and Machina.

**How a cave is rolled**

- Each block that you mine by hand has a chance of 1 in 600 to open a cave, each one mined by an ability 1 in 6,000. The wiki doesn't say how often REx has caves. In a [video](https://www.youtube.com/watch?v=iBR1UJbTwjc), a player counted 6 in about 8,000 blocks. Abilities mine so many blocks that they need a lower chance: together it is a cave about every 35 seconds if you mine without a break with the Prism of Chaos.
- Then the type is rolled, with the rarities of the [wiki](https://rex-reincarnated.fandom.com/wiki/Caves) in the table. Luck changes neither of the two.
- Both have the same protection from droughts as the ores.
- The walls are rolled for ores when the cave opens, with the luck of the block that opened it. More of the cave's rock is behind them, and is rolled when you uncover it, like all rock.
- On top of that, small veins of the layer's Common ores fill the walls until about a quarter of them is ore. REx doesn't have that, but bare walls look dull. They change nothing about the chances of rarer ores.
- Minecraft's own ores are set in the rock of the cave there. They drop the same as elsewhere.
- Caves never run into each other. If there is no room where you found one, it opens as soon as there is.
- A grey line in the chat tells you, and only you, when you open a cave and how far away it is, as abilities often open them out of sight. You can turn it off in the [settings](#the-settings).
- The mine's capacity only counts what you mine, not the caves. A reset removes them.

The numbers are in [`caves.json`](src/main/resources/caves.json), [`CaveRolls.java`](src/main/java/io/github/slydera/rex/cave/CaveRolls.java) and, for the sizes, [`CaveShape.java`](src/main/java/io/github/slydera/rex/cave/CaveShape.java).

## The settings

![The settings](docs/settings.png)

Press **B** (changeable in Controls) or type `/rex settings`. They are for every player, without operator rights or cheats. They only count for whoever changes them:

- **Gameplay:** the speed and the double jump on the island, the menu that opens when you walk into the smithy, and the key of the [ore index](#the-ore-index).
- **Mining:**
  - *Toggle mining* (off at first): one left click starts mining with a pickaxe, axe, shovel, hoe or shears, and the next click stops it. It also stops when you take something else in your hand or are teleported. Clicks on mobs still hit them.
  - *Auto walk* (off at first): press **G** to sprint forward without holding a key, and again to stop. A small box at the top says whether it is on. Click the key in the settings to choose another one, or change it in Controls. It also stops when you are teleported.
  - *Tunnel mining*.
- **Sounds:** each kind has its own switch: the [music of Natura](#the-music-of-natura), breaking blocks, footsteps of players, abilities, experience, rare ores that are uncovered or mined, caves, the double jump, the mine reset, the arrival in the mine world, the Teleportation Board, the Worldloom and gates, the blacksmith, night vision and the backpack.
- **Visuals:** the particles of blocks, the swing of your arm, the pinned recipe, the effects of ores, the pickup list, block names, the panel of the mine and the charge circle. Without the swing, your arm and what you hold stay still while you mine, hit or place something. Other players still see it move. Next to the pinned recipe are the two keys that turn its pages: click one to choose another key.
- **Chat:** the messages about caves and about Surreal and Mythic ores.

Toggle mining and auto walk go on while a screen is open, the game is in the pause menu or you are in another window. A single player world doesn't pause as long as one of them runs. Worlds that are open to LAN never pause.

In a mine world there is also a button that teleports you to the surface, where you arrived.

*All on* and *All off* switch the whole page. Your game keeps what you chose in `config/rex.json`, so it is the same in every world and on every server with the mod. There is nothing in it that makes the game easier than normal, and the server only accepts those switches.

**In the code:** [`Option.java`](src/client/java/io/github/slydera/rex/client/options/Option.java) lists every switch, and [`PlayerChoices.java`](src/main/java/io/github/slydera/rex/settings/PlayerChoices.java) those that the server has to know about. Every sound that the server plays goes through [`RexSounds.java`](src/main/java/io/github/slydera/rex/RexSounds.java), with the setting that turns it off.

## The admin panel

![The admin panel](docs/panel.png)

`/rex panel` opens it for operators and for the owner of a single player world. The first time after joining, a warning comes up. After *Yes, continue*, everyone sees in the chat that the panel is in use, and cheats are turned on if the world didn't have them. They stay on. Friends in a world that is open to LAN don't get them. It has about 200 settings:

- **Abilities:** choose a pickaxe first. Its settings are folded by ability, one of which is open at a time. There are the chance and luck of each ability and how much it mines: bounces, shards, orbs, radius, length, height and time. Also the pickaxe's luck, speed or reach, tunnel mining, what Chaotization needs and does, and what [every pickaxe can do in the mines](#pickaxes-in-the-mines).
- **Ores:** the rarity of every ore, all ores of a tier at once, or all of them, the drought protection and the chat messages.
- **Caves:** how often they open, how often each type and size comes, how many blocks each size has, how tall they are, and how much Common ore is in the walls.
- **Mine:** world destruction and the button that restores the island, how many blocks can be mined before it resets, who may enter, how much the blacksmith needs for his recipes, hunger, fall damage, the sounds, and the speed and double jump on the island.
- **Tools:** set off any ability, fill the charge or start Chaotization, open a cave of any type and size, get the Stone Ravager, what its recipe needs or a Worldknot, unlock or lock World 1, reset the mine, or restore the island. A click on the picture of an ore gives a stack of it.

At the top you choose who a change is for: **Only me**, **Everyone**, or another player who is online. A player's own value goes before the one for everyone. World destruction, the capacity of the mine and the server's limit against lag exist only once, so they are for everyone, whatever you choose.

Drag a slider, or click a number to type one (`10k` works too). The normal value is in the middle of each slider. What is changed turns yellow, and the arrow next to it sets it back. A chance or rarity of 0 means never. Changes count right away and are saved with the world.

**In the code:** [`Settings.java`](src/main/java/io/github/slydera/rex/settings/Settings.java) lists every setting, and [`Pickaxe.java`](src/main/java/io/github/slydera/rex/settings/Pickaxe.java) every pickaxe that can be chosen. The normal values are the constants in `PrismConfig`, `CaveRolls`, `CaveShape` and so on, so change those to change the mod itself. The server checks who may change something and keeps every value within its limits.

## Trying it out

Everything under *Tools* is also a command for operators: `/rex ability refraction|shotgun|prism_beam|burst|pyramid`, `/rex charge` and, in the mine, `/rex cave normal|frozen|metallic|geode|elemental|divine|prismatic|void|gilded` with `small`, `medium`, `large` or `huge` behind it if you like.

## Build

Needs Java 25.

- `./gradlew build` makes the jar in `build/libs` and runs the server tests.
- `./gradlew runClient` starts the game with the mod.
- `./gradlew runClientGameTest` plays through every ability, the pickaxes menu, the blacksmith, the gear shop, the backpack, the Worldloom, the mines and the pickaxes in them, the Teleportation Board, the ores and their index, the caves, the settings and the admin panel, and saves screenshots in `build/run/clientGameTest/screenshots`. Add `-PclientTest=MineClientGameTest` to run only one of the tests.
- With `-Pshaders=Pack.zip -PclientTest=ShaderClientGameTest`, the game runs with Sodium, Iris and that shader pack from `run/shaderpacks`, and takes pictures of a gate, the pickaxes menu, the ore index, the gear shop and ores without and with it. `-Pores=aesthetium,sunstone` picks the ores.

## Shader packs

Iris leaves out everything that has a shader of its own, as the effects of the ores do. It also burns out what shines by itself, such as the view through a [gate](#the-way-into-world-1). So when a shader pack is in use, [`OverShaders`](src/client/java/io/github/slydera/rex/client/OverShaders.java) draws both on top of the pack's finished picture. They look the same with every pack, and the pack's own bloom and reflections don't include them.

## The 3D model

[`art/prism_of_chaos.blend`](art/prism_of_chaos.blend) opens in Blender 5.3. It is generated by [`art/build_prism.py`](art/build_prism.py), which also writes the meshes the game loads (`pip install bpy`, then `python3 art/build_prism.py`). Edit the script rather than the .blend, or the next run overwrites your changes. The Stone Ravager is made the same way by [`art/build_stone_ravager.py`](art/build_stone_ravager.py), with a stouter copy for its icon. `python3 art/check_meshes.py` checks the meshes of both.
