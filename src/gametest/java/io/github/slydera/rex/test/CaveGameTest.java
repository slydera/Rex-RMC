package io.github.slydera.rex.test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.CaveBuilder;
import io.github.slydera.rex.cave.CaveMessages;
import io.github.slydera.rex.cave.CaveRolls;
import io.github.slydera.rex.cave.CaveShape;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.mine.EndlessRock;
import io.github.slydera.rex.mine.MineCapacity;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.OreDroughts;
import io.github.slydera.rex.ore.OreTable;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.SettingValues;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Rolls for caves by the million, and opens real ones in the mine. */
public class CaveGameTest {
	private static final MineWorld WORLD = MineWorld.NATURA;
	private static final Vec3 EAST = new Vec3(1.0, 0.0, 0.0);
	/** From the wiki: one in how many caves is of this type, its rock, and the ores that only it has. */
	private static final Map<String, Integer> RARITIES = Map.of("frozen", 8, "metallic", 11, "geode", 12, "elemental", 17, "divine", 20, "prismatic", 27, "void", 35, "gilded", 5700);
	private static final Map<String, String> EXCLUSIVES = Map.of("frozen", "cryotic", "metallic", "reflectix", "elemental", "intoxium", "divine", "divinessence", "prismatic", "opal");
	private static final Map<String, Integer> EXCLUSIVE_RARITIES = Map.of("cryotic", 206_000, "reflectix", 4_000, "intoxium", 25_000, "divinessence", 16_000, "opal", 9_900);

	/** What one can see of a cave. */
	private record Look(int air, Map<BlockState, Integer> walls, List<BlockPos> wrong) {
		Set<Block> blocks() {
			return walls.keySet().stream().map(BlockState::getBlock).collect(Collectors.toSet());
		}

		/** Which share of the walls is not bare rock. */
		double ores() {
			int bare = walls.entrySet().stream().filter(wall -> Caves.of(wall.getKey()) != null || WORLD.blueprint().layerOf(wall.getKey()) >= 0).mapToInt(Map.Entry::getValue).sum();
			return 1.0 - (double) bare / walls.values().stream().mapToInt(Integer::intValue).sum();
		}
	}

	@GameTest
	public void cavesMatchTheWiki(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		Map<String, Integer> rarities = new HashMap<>();
		Caves.ALL.forEach(cave -> rarities.put(cave.id(), cave.rarity()));
		helper.assertValueEqual(rarities, RARITIES, "rarities of the caves");
		Set<String> exclusives = new HashSet<>();

		for (Cave cave : Caves.ALL) {
			OreTable table = SettingValues.NORMAL.table(WORLD, cave);
			Set<String> ids = new HashSet<>();
			table.entries.forEach(entry -> ids.add(entry.ore().id()));
			helper.assertTrue(ids.containsAll(cave.ores().keySet()), cave.id() + " has an unknown ore: " + cave.ores().keySet());

			if (cave.others() == 0.0) {
				helper.assertValueEqual(ids, cave.ores().keySet(), "ores of " + cave.id());
			} else {
				long everywhere = Ores.ALL.stream().filter(ore -> !ore.layers().isEmpty()).count();
				helper.assertValueEqual((long) ids.size(), everywhere, "ores of " + cave.id());
			}

			for (OreTable.Entry entry : table.entries) {
				String only = entry.ore().cave();

				if (only != null) {
					helper.assertValueEqual(only, cave.id(), "cave of " + entry.ore().id());
					helper.assertValueEqual(entry.rarity(), EXCLUSIVE_RARITIES.get(entry.ore().id()), "rarity of " + entry.ore().id());
					helper.assertValueEqual(entry.ore().rarity(), entry.rarity(), "listed rarity of " + entry.ore().id());
					exclusives.add(only + " " + entry.ore().id());
				}
			}

			BlockState rock = cave.rock().defaultBlockState();
			helper.assertTrue(Caves.of(rock) == cave && WORLD.blueprint().layerOf(rock) == -1, rock + " belongs to something else");
			helper.assertValueEqual(OreTier.of(cave.rock().asItem()), OreTier.LAYER, "tier of " + rock);
			helper.assertTrue(new ItemStack(Items.IRON_PICKAXE).isCorrectToolForDrops(rock), rock + " needs another tool");
			List<ItemStack> drops = Block.getDrops(rock, helper.getLevel(), player.blockPosition(), null, player, new ItemStack(Items.IRON_PICKAXE));
			helper.assertTrue(drops.size() == 1 && drops.getFirst().is(cave.rock().asItem()), rock + " drops " + drops);
		}

		Set<String> expected = new HashSet<>();
		EXCLUSIVES.forEach((cave, ore) -> expected.add(cave + " " + ore));
		helper.assertValueEqual(exclusives, expected, "ores that are only in caves");
		PrismGameTest.leave(player);
		helper.succeed();
	}

	/** Apart from the rock around them, Minecraft's ores in caves are the same as elsewhere. */
	@GameTest
	public void minecraftsOresKeepTheirDrops(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		ItemStack tool = new ItemStack(Items.NETHERITE_PICKAXE);
		int vanilla = 0;

		for (Ore ore : Ores.ALL) {
			if (ore.isVanilla()) {
				BlockState state = Caves.byId("gilded").oreAt(ore, new BlockPos(5, -6, 7));
				vanilla++;
				helper.assertFalse(state.is(ore.block()), ore.id() + " is in grey stone");
				helper.assertTrue(state.getBlock().asItem() == ore.block().asItem(), ore.id() + " has the item " + state.getBlock().asItem());
				helper.assertValueEqual(state.getBlock().getName(), ore.block().getName(), "name of " + state);
				helper.assertTrue(tool.isCorrectToolForDrops(state), state + " needs another tool");
				Set<Item> drops = new HashSet<>();
				Set<Item> expected = new HashSet<>();
				Block.getDrops(state, helper.getLevel(), player.blockPosition(), null, player, tool).forEach(drop -> drops.add(drop.getItem()));
				Block.getDrops(ore.block().defaultBlockState(), helper.getLevel(), player.blockPosition(), null, player, tool).forEach(drop -> expected.add(drop.getItem()));
				helper.assertTrue(!drops.isEmpty() && drops.equals(expected), ore.id() + " drops " + drops + " instead of " + expected);
			}
		}

		helper.assertValueEqual(vanilla, 6, "ores of Minecraft");
		PrismGameTest.leave(player);
		helper.succeed();
	}

	/** Even with the most luck that there is, no ore takes the place of another. */
	@GameTest
	public void everyOreHasItsPlace(GameTestHelper helper) {
		for (OreTable table : tables()) {
			double sum = table.entries.stream().mapToDouble(entry -> entry.chance(14.0)).sum();
			helper.assertTrue(sum < 0.8, "At luck 14, " + sum + " of all blocks are ore in " + name(table));
		}

		helper.succeed();
	}

	@GameTest
	public void caveRollsAreFair(GameTestHelper helper) {
		double luck = 20.0;
		int rolls = 1_000_000;

		for (Cave cave : Caves.ALL) {
			OreTable table = SettingValues.NORMAL.table(WORLD, cave);
			OreGameTest.Result result = OreGameTest.roll(table, luck, rolls);
			StringBuilder line = new StringBuilder();

			for (OreTable.Entry entry : table.entries) {
				Ore ore = entry.ore();
				double expected = entry.chance(luck) * rolls;
				int found = result.finds().getOrDefault(ore, 0);
				line.append(ore.id()).append(' ').append(found).append('/').append(Math.round(expected)).append(' ');
				helper.assertTrue(Math.abs(found - expected) < 5.0 * Math.sqrt(expected) + expected * entry.chance(luck), ore.id() + " was found " + found + " times instead of " + expected + " in " + cave.id());
			}

			if (cave.others() == 0.0) {
				RexMod.LOGGER.info("[caves] {} found/expected: {}", cave.id(), line);
			}
		}

		helper.succeed();
	}

	@GameTest
	public void typesComeAsOftenAsOnTheWiki(GameTestHelper helper) {
		RandomGenerator random = RandomGeneratorFactory.of("Xoshiro256PlusPlus").create(5);
		OreDroughts droughts = new OreDroughts();
		int caves = 1_000_000;
		Map<String, Integer> finds = new HashMap<>();
		Map<String, Integer> last = new HashMap<>();
		Map<String, Integer> longest = new HashMap<>();

		for (int i = 0; i < caves; i++) {
			Cave cave = CaveRolls.rollType(SettingValues.NORMAL, droughts, random.nextDouble());
			String id = cave == null ? "normal" : cave.id();
			finds.merge(id, 1, Integer::sum);
			longest.merge(id, i - last.getOrDefault(id, 0), Math::max);
			last.put(id, i);
		}

		RexMod.LOGGER.info("[caves] {} in {} caves, the longest waits: {}", finds, caves, longest);

		for (Cave cave : Caves.ALL) {
			double expected = (double) caves / cave.rarity();
			helper.assertTrue(Math.abs(finds.getOrDefault(cave.id(), 0) - expected) < 5.0 * Math.sqrt(expected), cave.id() + " came " + finds.get(cave.id()) + " times instead of " + expected);
			helper.assertTrue(longest.get(cave.id()) < 6.5 * cave.rarity(), "No " + cave.id() + " in " + longest.get(cave.id()) + " caves");
		}

		helper.succeed();
	}

	@GameTest
	public void cavesComeAsOftenAsPlanned(GameTestHelper helper) {
		RandomGenerator random = RandomGeneratorFactory.of("Xoshiro256PlusPlus").create(6);

		for (boolean byHand : new boolean[] {true, false}) {
			OreDroughts droughts = new OreDroughts();
			int planned = byHand ? CaveRolls.BY_HAND : CaveRolls.BY_ABILITY;
			int blocks = planned * 3000;
			int caves = 0;
			int last = 0;
			int longest = 0;

			for (int i = 0; i < blocks; i++) {
				if (CaveRolls.isFound(SettingValues.NORMAL, byHand, droughts, random.nextDouble())) {
					caves++;
					longest = Math.max(longest, i - last);
					last = i;
				}
			}

			RexMod.LOGGER.info("[caves] One cave in {} blocks {}, at most after {}", blocks / caves, byHand ? "by hand" : "by abilities", longest);
			helper.assertTrue(Math.abs(caves - 3000) < 5.0 * Math.sqrt(3000), caves + " caves instead of 3000");
			helper.assertTrue(longest < planned * 6, "No cave in " + longest + " blocks");
		}

		helper.succeed();
	}

	@GameTest
	public void shapesHangTogether(GameTestHelper helper) {
		for (CaveShape.Size size : CaveShape.Size.values()) {
			long start = System.nanoTime();
			int seeds = 300;
			int[] volume = new int[seeds];
			int[] width = new int[seeds];
			int[] height = new int[seeds];
			List<String> broken = IntStream.range(0, seeds).parallel().mapToObj(seed -> {
				RandomGenerator random = RandomGeneratorFactory.of("Xoshiro256PlusPlus").create(seed);
				CaveShape shape = new CaveShape(size, SettingValues.NORMAL, BlockPos.ZERO, EAST, random);
				List<BlockPos> cave = shape.grow(pos -> false, pos -> true);
				LongSet all = new LongOpenHashSet();
				cave.forEach(pos -> all.add(pos.asLong()));
				volume[seed] = cave.size();
				width[seed] = span(cave, Direction.Axis.X) + span(cave, Direction.Axis.Z);
				height[seed] = span(cave, Direction.Axis.Y);
				double east = cave.stream().mapToInt(BlockPos::getX).average().orElse(0.0);
				return cave.size() < size.min || cave.size() > size.max ? "volume " + cave.size() + " of " + shape.volume
						: !all.contains(BlockPos.ZERO.asLong()) ? "does not reach the mouth"
						: connected(all) != all.size() ? "falls apart"
						: size == CaveShape.Size.SMALL && east < 0.5 ? "leads the wrong way: " + east : null;
			}).filter(problem -> problem != null).toList();
			helper.assertTrue(broken.isEmpty(), size + ": " + broken);
			double wide = IntStream.of(width).average().orElse(0.0) / 2.0;
			double high = IntStream.of(height).average().orElse(0.0);
			RexMod.LOGGER.info("[caves] {}: {} blocks, {} wide, {} high, {} ms each", size.id, IntStream.of(volume).average().orElse(0.0), Math.round(wide), Math.round(high),
					(System.nanoTime() - start) / 1_000_000L * Math.min(4, Runtime.getRuntime().availableProcessors()) / seeds);
			helper.assertTrue(high >= 7.0 && high > wide * 0.35 && high < wide * 1.3, size + " caves are " + wide + " wide and " + high + " high");
		}

		helper.succeed();
	}

	/** One of every type, and one in plain rock on the border between two layers. */
	@GameTest(maxTicks = 2400)
	public void cavesOpen(GameTestHelper helper) {
		ServerPlayer player = OreGameTest.join(helper);
		List<@Nullable Cave> types = new ArrayList<>(Caves.ALL);
		types.add(null);
		helper.runAfterDelay(20, () -> this.openNext(helper, player, types, 0));
	}

	private void openNext(GameTestHelper helper, ServerPlayer player, List<@Nullable Cave> types, int index) {
		if (index == types.size()) {
			PrismGameTest.leave(player);
			helper.succeed();
			return;
		}

		Cave type = types.get(index);
		CaveShape.Size size = index % 3 == 0 ? CaveShape.Size.LARGE : index == 4 ? CaveShape.Size.HUGE : CaveShape.Size.MEDIUM;
		BlockPos start = OreGameTest.farAway(player.level(), type == null ? 3 : index).below(type == null ? WORLD.blueprint().layerHeight() / 2 : 0);
		// Enough for the ores that only this cave has, but not so much that no rock is left
		double luck = type == null || !EXCLUSIVES.containsKey(type.id()) ? 2.0 : type.id().equals("frozen") ? 2000.0 : 300.0;
		long planned = start(helper, player, start, type, size, luck);
		long[] slowest = {0L};
		int[] ticks = {0};
		afterBuilding(helper, player.level(), slowest, ticks, () -> {
			Look look = look(player.level(), start, type);
			String name = type == null ? "normal" : type.id();
			RexMod.LOGGER.info("[caves] A {} {} cave: {} blocks of air, {} of wall. Planned in {} ms, built in {} ticks, the slowest took {} ms", size.id, name, look.air,
					look.walls.values().stream().mapToInt(Integer::intValue).sum(), planned / 1_000_000L, ticks[0], slowest[0] / 1_000_000L);
			helper.assertTrue(look.air >= size.min * 0.6 && look.air <= size.max + 2, name + " has " + look.air + " blocks of air");
			RexMod.LOGGER.info("[caves] {}% of the walls of {} are ores: {}", Math.round(look.ores() * 100.0), name, look.blocks());
			// With the luck of 300 for the rarest ores there are more
			helper.assertTrue(look.ores() > 0.12 && (luck > 2.0 || look.ores() < 0.45), look.ores() + " of the walls of " + name + " are ores");
			helper.assertTrue(look.wrong.isEmpty(), look.wrong.size() + " wrong walls in " + name + ", such as " + (look.wrong.isEmpty() ? "" : player.level().getBlockState(look.wrong.getFirst()) + " at " + look.wrong.getFirst()));

			if (type != null) {
				helper.assertTrue(look.blocks().contains(type.rock()), "No " + type.rock());
				String exclusive = EXCLUSIVES.get(type.id());
				helper.assertTrue(exclusive == null || look.blocks().contains(OreGameTest.ore(exclusive).block()), "No " + exclusive + " in " + look.walls);
			}

			this.openNext(helper, player, types, index + 1);
		});
	}

	/** The rock behind the walls is rolled like that of the layers: when it is uncovered, and only then. */
	@GameTest(maxTicks = 200)
	public void rockBehindTheWallsHasOres(GameTestHelper helper) {
		ServerPlayer player = OreGameTest.join(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
		ServerLevel level = player.level();
		BlockPos start = OreGameTest.farAway(level, 0);
		player.snapTo(Vec3.atBottomCenterOf(start));

		helper.runAfterDelay(60, () -> {
			Cave cave = Caves.byId("metallic");
			OreTable table = SettingValues.NORMAL.table(WORLD, cave);
			OreGameTest.enter(level, start);
			int length = 60;
			BlockPos.betweenClosed(start.offset(1, -3, -3), start.offset(length + 2, 3, 3)).forEach(pos -> level.setBlock(pos, cave.rock().defaultBlockState(), Block.UPDATE_CLIENTS));
			int ores = 0;

			for (int i = 1; i <= length; i++) {
				BlockPos pos = start.east(i);
				player.snapTo(Vec3.atBottomCenterOf(pos.west()));
				helper.assertTrue(level.getBlockState(pos.east()).is(cave.rock()), "The block behind the end was rolled too early");
				helper.assertTrue(player.gameMode.destroyBlock(pos), "Could not dig");

				for (Direction side : new Direction[] {Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH}) {
					BlockState wall = level.getBlockState(pos.relative(side));
					helper.assertTrue(wall.is(cave.rock()) || isOre(table, wall), wall + " in the wall");
					ores += wall.is(cave.rock()) ? 0 : 1;
					helper.assertTrue(level.getBlockState(pos.relative(side, 2)).is(cave.rock()), "A hidden block was rolled");
				}
			}

			RexMod.LOGGER.info("[caves] {} ores around a tunnel of {} blocks in reflectistone without luck", ores, length);
			helper.assertTrue(ores >= 4 && ores <= 48, ores + " ores");
			PrismGameTest.leave(player);
			helper.succeed();
		});
	}

	/** One line in the chat for whoever opened the cave, and none for those who don't want it. Alone, as only one cave can be made at a time. */
	@GameTest(maxTicks = 600, environment = "rex-gametest:alone_with_cave_messages")
	public void theChatTellsOfCaves(GameTestHelper helper) {
		List<Component> chat = new ArrayList<>();
		ServerPlayer player = OreGameTest.join(helper, chat);
		helper.runAfterDelay(20, () -> this.openWithMessage(helper, player, chat, Caves.byId("void"), List.of("message.rex.cave.opened_type"), () -> {
			this.openWithMessage(helper, player, chat, null, List.of("message.rex.cave.opened"), () -> {
				CaveMessages.setEnabled(player, false);
				this.openWithMessage(helper, player, chat, Caves.byId("void"), List.of(), () -> {
					PrismGameTest.leave(player);
					helper.succeed();
				});
			});
		}));
	}

	private int chatCaves;

	private void openWithMessage(GameTestHelper helper, ServerPlayer player, List<Component> chat, @Nullable Cave type, List<String> expected, Runnable next) {
		chat.clear();
		start(helper, player, OreGameTest.farAway(player.level(), 1).east(100 * this.chatCaves++), type, CaveShape.Size.SMALL, 1.0);
		afterBuilding(helper, player.level(), new long[1], new int[1], () -> {
			helper.assertValueEqual(OreGameTest.keys(chat, "message.rex.cave"), expected, "chat");
			next.run();
		});
	}

	/** Alone, as only one cave can be made at a time, and as resets concern everybody. */
	@GameTest(maxTicks = 2400, environment = "rex-gametest:alone_with_caves")
	public void cavesKeepApartAndVanishWithTheMine(GameTestHelper helper) {
		ServerPlayer player = OreGameTest.join(helper);
		ServerLevel level = player.level();
		BlockPos first = OreGameTest.farAway(level, 2);

		helper.runAfterDelay(20, () -> {
			start(helper, player, first, Caves.byId("frozen"), CaveShape.Size.LARGE, 2.0);
			helper.assertFalse(CaveBuilder.open(player, WORLD, first, EAST, null, CaveShape.Size.SMALL, 1.0), "Two caves at once");
			afterBuilding(helper, level, new long[1], new int[1], () -> {
				BlockPos inside = middle(level, first);
				helper.assertFalse(CaveBuilder.open(player, WORLD, inside.east(), EAST, null, CaveShape.Size.SMALL, 1.0), "A cave in the wall of a cave");
				// From the far side towards the first one
				BlockPos second = inside.east(60);
				OreGameTest.enter(level, second);
				load(level, second);
				helper.assertTrue(CaveBuilder.open(player, WORLD, second, EAST.scale(-1.0), Caves.byId("void"), CaveShape.Size.HUGE, 2.0), "No room beside a cave");
				afterBuilding(helper, level, new long[1], new int[1], () -> {
					Look look = look(level, second, Caves.byId("void"));
					helper.assertTrue(look.wrong.isEmpty(), "The caves run into each other at " + look.wrong);
					// The third one is caught by the reset while it is being made
					BlockPos third = OreGameTest.farAway(level, 4);
					start(helper, player, third, Caves.byId("gilded"), CaveShape.Size.HUGE, 2.0);
					MineCapacity.setFilled(level, WORLD, 1.0);
					helper.runAfterDelay(3, () -> afterReset(helper, level, () -> {
						for (BlockPos place : List.of(inside, second, third)) {
							for (BlockPos pos : BlockPos.betweenClosed(place.offset(-20, -8, -20), place.offset(20, 8, 20))) {
								helper.assertTrue(EndlessRock.isMissing(level, pos), level.getBlockState(pos) + " is left of a cave at " + pos);
							}
						}

						this.digUntilThereIsACave(helper, player);
					}));
				});
			});
		});
	}

	/** By mining alone, for a player who has waited long enough. */
	private void digUntilThereIsACave(GameTestHelper helper, ServerPlayer player) {
		ServerLevel level = player.level();
		BlockPos start = OreGameTest.farAway(level, 3);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
		OreGameTest.enter(level, start);
		load(level, start);
		OreDroughts.get(player).extend("cave", 200.0);
		CaveRolls.enabled = true;

		try {
			int blocks = 0;

			while (!CaveBuilder.isBuilding(level)) {
				BlockPos pos = start.east(++blocks);
				player.snapTo(Vec3.atBottomCenterOf(pos.west()));
				helper.assertTrue(blocks < 60 && player.gameMode.destroyBlock(pos), "No cave after " + blocks + " blocks");
			}

			RexMod.LOGGER.info("[caves] Broke into a cave after {} blocks", blocks);
		} finally {
			CaveRolls.enabled = false;
		}

		afterBuilding(helper, level, new long[1], new int[1], () -> {
			PrismGameTest.leave(player);
			helper.succeed();
		});
	}

	private static long start(GameTestHelper helper, ServerPlayer player, BlockPos start, @Nullable Cave type, CaveShape.Size size, double luck) {
		ServerLevel level = player.level();
		load(level, start);
		OreGameTest.enter(level, start);
		long time = System.nanoTime();
		helper.assertTrue(CaveBuilder.open(player, WORLD, start, EAST, type, size, luck), "No room for a cave in untouched rock");
		return System.nanoTime() - time;
	}

	private static void load(ServerLevel level, BlockPos pos) {
		for (int x = -7; x <= 7; x++) {
			for (int z = -7; z <= 7; z++) {
				level.getChunk(pos.offset(x * 16, 0, z * 16));
			}
		}
	}

	private static void afterBuilding(GameTestHelper helper, ServerLevel level, long[] slowest, int[] ticks, Runnable next) {
		helper.runAfterDelay(1, () -> {
			// The first one was busy with loading the place
			if (ticks[0]++ > 1) {
				slowest[0] = Math.max(slowest[0], level.getServer().getTickTimesNanos()[Math.floorMod(level.getServer().getTickCount() - 1, 100)]);
			}

			if (CaveBuilder.isBuilding(level)) {
				helper.assertTrue(ticks[0] < 400, "The cave does not get done");
				afterBuilding(helper, level, slowest, ticks, next);
			} else {
				next.run();
			}
		});
	}

	private static void afterReset(GameTestHelper helper, ServerLevel level, Runnable next) {
		helper.runAfterDelay(1, () -> {
			if (MineCapacity.isResetting(level)) {
				afterReset(helper, level, next);
			} else {
				next.run();
			}
		});
	}

	/** Walks through all the air that hangs together with the mouth. */
	private static Look look(ServerLevel level, BlockPos mouth, @Nullable Cave cave) {
		LongSet seen = new LongOpenHashSet();
		List<BlockPos> air = new ArrayList<>(List.of(mouth));
		Map<BlockState, Integer> walls = new HashMap<>();
		List<BlockPos> wrong = new ArrayList<>();
		seen.add(mouth.asLong());

		for (int i = 0; i < air.size() && air.size() < 16_000; i++) {
			// The room in which the player stood keeps its walls
			boolean room = air.get(i).equals(mouth) || air.get(i).equals(mouth.above());

			for (Direction direction : Direction.values()) {
				BlockPos side = air.get(i).relative(direction);

				if (!seen.add(side.asLong())) {
					continue;
				}

				BlockState state = level.getBlockState(side);

				if (state.isAir()) {
					air.add(side);

					if (EndlessRock.isMissing(level, side)) {
						wrong.add(side);
					}

					continue;
				}

				walls.merge(state, 1, Integer::sum);
				int layer = WORLD.blueprint().layer(side.getY());
				boolean plain = state == WORLD.blueprint().rock(side.getY()) || isOre(SettingValues.NORMAL.tables(WORLD).get(layer), state);

				if (cave == null ? !plain || state.is(Blocks.BEDROCK) : !state.is(cave.rock()) && !isOre(SettingValues.NORMAL.table(WORLD, cave), state) && !isVein(layer, cave, state) && !(room && plain)) {
					wrong.add(side);
				}
			}
		}

		return new Look(air.size(), walls, wrong);
	}

	/** Somewhere well inside of the cave. */
	private static BlockPos middle(ServerLevel level, BlockPos mouth) {
		BlockPos pos = mouth;

		while (level.getBlockState(pos.east()).isAir()) {
			pos = pos.east();
		}

		return pos;
	}

	private static int connected(LongSet all) {
		LongSet seen = new LongOpenHashSet();
		List<BlockPos> next = new ArrayList<>(List.of(BlockPos.ZERO));
		seen.add(BlockPos.ZERO.asLong());

		for (int i = 0; i < next.size(); i++) {
			for (Direction direction : Direction.values()) {
				BlockPos side = next.get(i).relative(direction);

				if (all.contains(side.asLong()) && seen.add(side.asLong())) {
					next.add(side);
				}
			}
		}

		return seen.size();
	}

	private static int span(List<BlockPos> cave, Direction.Axis axis) {
		var numbers = cave.stream().mapToInt(pos -> pos.get(axis)).summaryStatistics();
		return numbers.getMax() - numbers.getMin() + 1;
	}

	private static boolean isOre(OreTable table, BlockState state) {
		return table.entries.stream().anyMatch(entry -> table.state(entry.ore(), BlockPos.ZERO).is(state.getBlock()));
	}

	/** The Common ores of a layer are in the walls of its caves too, in the rock of the cave. */
	private static boolean isVein(int layer, Cave cave, BlockState state) {
		return SettingValues.NORMAL.tables(WORLD).get(layer).entries.stream().filter(entry -> entry.ore().tier() == OreTier.COMMON).anyMatch(entry -> cave.oreAt(entry.ore(), BlockPos.ZERO).is(state.getBlock()));
	}

	private static List<OreTable> tables() {
		List<OreTable> tables = new ArrayList<>(SettingValues.NORMAL.tables(WORLD));
		Caves.ALL.forEach(cave -> tables.add(SettingValues.NORMAL.table(WORLD, cave)));
		return tables;
	}

	private static String name(OreTable table) {
		return table.cave == null ? "layer " + (table.layer + 1) : table.cave.id();
	}
}
