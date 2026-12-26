package io.github.slydera.rex.test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.slydera.rex.Ability;
import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.RexItems;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.TunnelMining;
import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.mine.EndlessRock;
import io.github.slydera.rex.mine.MineTravel;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.mine.WorldBlueprint;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.OreDroughts;
import io.github.slydera.rex.ore.OreFinds;
import io.github.slydera.rex.ore.OreRolls;
import io.github.slydera.rex.ore.OreTable;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.SettingValues;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Rolls ores by the million, and digs for them. */
public class OreGameTest {
	private static final MineWorld WORLD = MineWorld.NATURA;
	private static final int ROLLS = 1_000_000;

	/** What rolling one layer brought. The times between two finds are in units of the time that was to be expected. */
	record Result(Map<Ore, Integer> finds, Map<Ore, Double> longest) {
	}

	@GameTest
	public void tablesMatchTheSheet(GameTestHelper helper) throws IOException {
		Map<Integer, Set<String>> layers = new HashMap<>();

		try (Reader reader = Files.newBufferedReader(FabricLoader.getInstance().getModContainer(RexMod.MOD_ID).orElseThrow().findPath("ores.json").orElseThrow())) {
			for (JsonElement element : JsonParser.parseReader(reader).getAsJsonArray()) {
				JsonObject ore = element.getAsJsonObject();
				ore.getAsJsonArray("layers").forEach(layer -> layers.computeIfAbsent(layer.getAsInt(), l -> new HashSet<>()).add(ore.get("id").getAsString()));
			}
		}

		helper.assertValueEqual(layers.keySet(), Set.of(0, 1, 2, 3, 4, 5, 6, 7, 8), "layers with ores");

		for (OreTable table : SettingValues.NORMAL.tables(WORLD)) {
			Set<String> ids = new HashSet<>();
			table.entries.forEach(entry -> ids.add(entry.ore().id()));
			helper.assertValueEqual(ids, layers.get(table.layer), "ores of layer " + table.layer);
		}

		helper.succeed();
	}

	@GameTest
	public void oresHaveTheirTier(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);

		for (Ore ore : Ores.ALL) {
			helper.assertTrue(ore.tier().compareTo(OreTier.LAYER) > 0 && ore.tier().compareTo(OreTier.EXOTIC) < 0, ore.id() + " is " + ore.tier());

			for (int layer : ore.layers()) {
				BlockState state = ore.state(layer);
				helper.assertValueEqual(OreTier.of(state.getBlock().asItem()), ore.tier(), "tier of " + state);
				List<ItemStack> drops = Block.getDrops(state, helper.getLevel(), player.blockPosition(), null, player, new ItemStack(Items.DIAMOND_PICKAXE));
				helper.assertFalse(drops.isEmpty(), ore.id() + " drops nothing");
				drops.forEach(drop -> helper.assertValueEqual(OreTier.of(drop.getItem()), ore.tier(), "tier of " + drop));
				// The backpack tells the rarity of what is in it
				drops.forEach(drop -> helper.assertTrue(Ores.of(drop.getItem()) == ore, drop + " is not known to be from " + ore.id()));
				helper.assertTrue(Ores.of(state.getBlock().asItem()) == ore, state + " is not known to be " + ore.id());
				helper.assertTrue(new ItemStack(Items.IRON_PICKAXE).isCorrectToolForDrops(state), ore.id() + " needs another tool");
			}
		}

		for (int layer = 0; layer < WORLD.layers(); layer++) {
			BlockState rock = WORLD.blueprint().rock(WORLD.blueprint().layerTop() - layer * 64 - 32);
			helper.assertValueEqual(WORLD.blueprint().layerOf(rock), layer, "layer of " + rock);
			helper.assertValueEqual(OreTier.of(rock.getBlock().asItem()), OreTier.LAYER, "tier of " + rock);

			for (ItemStack drop : Block.getDrops(rock, helper.getLevel(), player.blockPosition(), null, player, new ItemStack(Items.DIAMOND_PICKAXE))) {
				helper.assertValueEqual(OreTier.of(drop.getItem()), OreTier.LAYER, "tier of " + drop);
			}
		}

		helper.assertTrue(WORLD.blueprint().layerOf(Blocks.DIRT.defaultBlockState()) == -1, "Dirt is a layer");
		PrismGameTest.leave(player);
		helper.succeed();
	}

	/** Every ore is found as often as its rarity says, and nobody waits forever. */
	@GameTest
	public void rollsAreFair(GameTestHelper helper) {
		// Enough for a few hundred finds of the rarest. Common ores only take 3 of it.
		double luck = 200.0;

		for (OreTable table : SettingValues.NORMAL.tables(WORLD)) {
			Result result = roll(table, luck, ROLLS);
			StringBuilder line = new StringBuilder();

			for (OreTable.Entry entry : table.entries) {
				Ore ore = entry.ore();
				double chance = entry.chance(luck);
				double expected = chance * ROLLS;
				int found = result.finds.getOrDefault(ore, 0);
				line.append(ore.id()).append(' ').append(found).append('/').append(Math.round(expected)).append(' ');
				// 5 standard errors, and a little for ores that luck makes so common that a single block counts
				double tolerance = 5.0 * Math.sqrt(expected) + expected * chance;
				helper.assertTrue(Math.abs(found - expected) < tolerance, ore.id() + " was found " + found + " times instead of " + expected + " in layer " + table.layer);

				if (ore.tier() != OreTier.COMMON) {
					double longest = result.longest.getOrDefault(ore, 0.0);
					helper.assertTrue(longest < 6.0, ore.id() + " took " + longest + " times as long as expected in layer " + table.layer);
				}
			}

			RexMod.LOGGER.info("[ores] layer {} found/expected: {}", table.layer + 1, line);
		}

		helper.succeed();
	}

	@GameTest
	public void luckFindsMore(GameTestHelper helper) {
		OreTable table = SettingValues.NORMAL.tables(WORLD).getFirst();
		OreTable.Entry iron = entry(table, "iron");
		OreTable.Entry amber = entry(table, "amber");
		helper.assertValueEqual(iron.chance(2.0), 2.0 / 55.0, "chance of iron at luck 2");
		helper.assertValueEqual(iron.chance(40.0), 3.0 / 55.0, "chance of iron at luck 40");
		helper.assertValueEqual(amber.chance(40.0), 40.0 / 1000.0, "chance of amber at luck 40");
		Result plain = roll(table, 1.0, ROLLS);
		Result lucky = roll(table, 9.0, ROLLS);
		double ironRatio = (double) lucky.finds.get(iron.ore()) / plain.finds.get(iron.ore());
		double amberRatio = (double) lucky.finds.get(amber.ore()) / plain.finds.get(amber.ore());
		helper.assertTrue(Math.abs(ironRatio - 3.0) < 0.15, "Luck 9 finds " + ironRatio + " times as much iron");
		helper.assertTrue(Math.abs(amberRatio - 9.0) < 1.2, "Luck 9 finds " + amberRatio + " times as much amber");
		helper.succeed();
	}

	/** Without a prism, so that no ability gets in the way. */
	@GameTest(maxTicks = 200)
	public void rockIsRolledOnceWhenUncovered(GameTestHelper helper) {
		ServerPlayer player = join(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
		ServerLevel level = player.level();
		BlockPos start = farAway(level, 0);
		player.snapTo(Vec3.atBottomCenterOf(start));

		helper.runAfterDelay(60, () -> {
			enter(level, start);
			int length = 40;
			int ores = 0;
			Map<BlockPos, BlockState> walls = new HashMap<>();

			for (int i = 1; i <= length; i++) {
				BlockPos pos = start.east(i);
				player.snapTo(Vec3.atBottomCenterOf(pos.west()));
				helper.assertTrue(MineGameTest.isRockOrOre(level, pos.east(), 0), "No rock at " + pos.east());
				helper.assertTrue(level.getBlockState(pos.east()).is(Blocks.STONE), "The block behind the end of the tunnel was rolled too early: " + level.getBlockState(pos.east()));
				helper.assertTrue(player.gameMode.destroyBlock(pos), "Could not dig");

				for (Direction side : new Direction[] {Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH}) {
					BlockState wall = level.getBlockState(pos.relative(side));
					helper.assertTrue(MineGameTest.isRockOrOre(level, pos.relative(side), 0), wall + " in the first layer");
					ores += wall.is(Blocks.STONE) ? 0 : 1;
					walls.put(pos.relative(side), wall);
					// Not uncovered yet
					helper.assertTrue(level.getBlockState(pos.relative(side, 2)).is(Blocks.STONE), "A hidden block was rolled: " + level.getBlockState(pos.relative(side, 2)));
				}
			}

			RexMod.LOGGER.info("[ores] {} ores around a tunnel of {} blocks without luck", ores, length);
			helper.assertTrue(ores > 0, "No ores in " + walls.size() + " blocks of wall");
			// From the other side, the same blocks are uncovered again
			enter(level, start.north(2));

			for (int i = 1; i <= length; i++) {
				BlockPos pos = start.offset(i, 0, -2);
				player.snapTo(Vec3.atBottomCenterOf(pos.west()));
				player.gameMode.destroyBlock(pos);
			}

			walls.forEach((pos, state) -> helper.assertTrue(level.getBlockState(pos) == state, state + " became " + level.getBlockState(pos)));
			PrismGameTest.leave(player);
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 300)
	public void abilitiesRollWhatTheyMine(GameTestHelper helper) {
		ServerPlayer player = join(helper);
		ServerLevel level = player.level();
		BlockPos start = farAway(level, 0);
		player.setNoGravity(true);
		player.snapTo(Vec3.atBottomCenterOf(start));

		helper.runAfterDelay(60, () -> {
			enter(level, start);
			var pyramid = Ability.PYRAMIDICAL_RUPTURE.start(player, start);
			helper.runAfterDelay(60, () -> {
				Backpack backpack = Backpack.get(player);
				long ores = backpack.count(Items.RAW_IRON) + backpack.count(Items.QUARTZ_BLOCK);
				long stone = backpack.count(Items.COBBLESTONE);
				RexMod.LOGGER.info("[ores] A pyramid in the stone layer brought {} iron and quartz and {} stone from {} blocks", ores, stone, pyramid.minedBlocks());
				// 3 in 50 and 3 in 55 of them, and no more, as luck does not multiply what drops
				double expected = pyramid.minedBlocks() * (3.0 / 50.0 + 3.0 / 55.0);
				helper.assertTrue(expected > 10.0, "Only " + pyramid.minedBlocks() + " blocks mined");
				helper.assertTrue(Math.abs(ores - expected) < 5.0 * Math.sqrt(expected), ores + " ores instead of " + expected);
				PrismGameTest.leave(player);
				helper.succeed();
			});
		});
	}

	@GameTest(maxTicks = 200)
	public void luckDoesNotMultiplyInTheMine(GameTestHelper helper) {
		ServerPlayer player = join(helper);
		ServerLevel level = player.level();
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RexItems.PRISM_OF_CHAOS));
		TunnelMining.setEnabled(player, false);
		BlockPos start = farAway(level, 0);
		player.setNoGravity(true);
		player.snapTo(Vec3.atBottomCenterOf(start));

		helper.runAfterDelay(60, () -> {
			enter(level, start);
			BlockPos pos = start.east();
			Ore rare = ore("unobtainium");

			for (int i = 0; i < 10; i++) {
				// Neither is ever found here by chance: diamonds not at all, the other once in 600,000 blocks
				level.setBlock(pos, Blocks.DIAMOND_ORE.defaultBlockState(), Block.UPDATE_CLIENTS);
				helper.assertTrue(player.gameMode.destroyBlock(pos), "Could not mine");
				OreRolls.reveal(player, pos, rare, 0);
				helper.assertTrue(player.gameMode.destroyBlock(pos), "Could not mine");
			}

			helper.runAfterDelay(3, () -> {
				helper.assertValueEqual(Backpack.get(player).count(Items.DIAMOND), 10L, "diamonds");
				helper.assertValueEqual(Backpack.get(player).count(rare.block().asItem()), 10L, rare.id());
				PrismGameTest.leave(player);
				helper.succeed();
			});
		});
	}

	/** The chat hears of an ore when it is mined, not when it comes to light, and only once. */
	@GameTest(maxTicks = 200)
	public void rareOresAreToldOfWhenMined(GameTestHelper helper) {
		List<Component> chat = new ArrayList<>();
		List<Component> othersChat = new ArrayList<>();
		ServerPlayer player = join(helper, chat);
		ServerPlayer other = join(helper, othersChat);
		ServerLevel level = player.level();
		TunnelMining.setEnabled(player, false);
		BlockPos start = farAway(level, 0);
		player.snapTo(Vec3.atBottomCenterOf(start));

		helper.runAfterDelay(60, () -> {
			enter(level, start);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
			BlockPos pos = start.east();
			Ore surreal = Ores.ALL.stream().filter(ore -> ore.tier() == OreTier.SURREAL && ore.layers().contains(0)).findFirst().orElseThrow();
			Ore mythic = Ores.ALL.stream().filter(ore -> ore.tier() == OreTier.MYTHIC && ore.layers().contains(0)).findFirst().orElseThrow();
			chat.clear();
			othersChat.clear();

			OreRolls.reveal(player, pos, surreal, 0);
			helper.assertTrue(keys(chat).isEmpty(), "Told before it was mined: " + chat);
			helper.assertTrue(player.gameMode.destroyBlock(pos), "Could not mine");
			helper.assertValueEqual(keys(chat), List.of("message.rex.ore.found"), "chat after a Surreal ore");
			helper.assertTrue(keys(othersChat).isEmpty(), "Others were told of a Surreal ore: " + othersChat);

			// Put back by the player, it is no find
			level.setBlockAndUpdate(pos, surreal.state(0));
			helper.assertTrue(player.gameMode.destroyBlock(pos), "Could not mine");
			helper.assertValueEqual(keys(chat).size(), 1, "messages after mining it again");

			OreRolls.reveal(player, pos, mythic, 0);
			helper.assertTrue(keys(chat).size() == 1 && keys(othersChat).isEmpty(), "Told before it was mined: " + chat + othersChat);
			helper.assertTrue(player.gameMode.destroyBlock(pos), "Could not mine");
			helper.assertValueEqual(keys(chat), List.of("message.rex.ore.found", "message.rex.ore.found"), "chat after a Mythic ore");
			helper.assertValueEqual(keys(othersChat), List.of("message.rex.ore.found_by"), "chat of the others");

			// In a cave, where the pickaxe mines the block below as well, in the same way as abilities do
			Cave cave = Caves.byId("frozen");
			Ore cryotic = ore("cryotic");
			level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
			level.setBlockAndUpdate(pos, cave.oreAt(cryotic, pos));
			OreFinds.add(level, pos, new OreTable.Entry(cryotic, cryotic.rarity()), cave);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RexItems.PRISM_OF_CHAOS));
			TunnelMining.setEnabled(player, true);
			chat.clear();
			othersChat.clear();
			helper.assertTrue(player.gameMode.destroyBlock(pos.above()) && level.getBlockState(pos).isAir(), "Could not mine the ore below");
			helper.assertTrue(keys(chat).contains("message.rex.ore.found_cave"), "chat in a cave: " + chat);
			helper.assertTrue(keys(othersChat).contains("message.rex.ore.found_by_cave"), "chat of the others: " + othersChat);

			// The save keeps those that nobody has mined
			OreRolls.reveal(player, pos, surreal, 0);
			helper.assertTrue(OreFinds.isSaved(level, pos), "The save forgets the ore");
			level.removeBlock(pos, false);
			PrismGameTest.leave(player);
			PrismGameTest.leave(other);
			helper.succeed();
		});
	}

	/** What the chat says about ores. */
	private static List<String> keys(List<Component> chat) {
		return keys(chat, "message.rex.ore");
	}

	static List<String> keys(List<Component> chat, String start) {
		return chat.stream().map(message -> message.getContents() instanceof TranslatableContents text ? text.getKey() : message.getString()).filter(key -> key.startsWith(start)).toList();
	}

	static Result roll(OreTable table, double luck, int rolls) {
		// Always the same numbers, so that the test can't fail by chance
		RandomGenerator random = RandomGeneratorFactory.of("Xoshiro256PlusPlus").create(table.cave == null ? table.layer + 1 : table.cave.rarity() * 100L);
		OreDroughts droughts = new OreDroughts();
		Map<Ore, Integer> finds = new HashMap<>();
		Map<Ore, Double> longest = new HashMap<>();
		Map<Ore, Integer> last = new HashMap<>();

		for (int i = 0; i < rolls; i++) {
			OreTable.Entry entry = table.roll(luck, droughts, random.nextDouble());

			if (entry != null) {
				Ore ore = entry.ore();
				finds.merge(ore, 1, Integer::sum);
				longest.merge(ore, (i - last.getOrDefault(ore, 0)) * entry.chance(luck), Math::max);
				last.put(ore, i);
			}
		}

		return new Result(finds, longest);
	}

	static Ore ore(String id) {
		return Ores.ALL.stream().filter(ore -> ore.id().equals(id)).findFirst().orElseThrow();
	}

	private static OreTable.Entry entry(OreTable table, String id) {
		return table.entries.stream().filter(entry -> entry.ore().id().equals(id)).findFirst().orElseThrow();
	}

	static ServerPlayer join(GameTestHelper helper) {
		return join(helper, new ArrayList<>());
	}

	static ServerPlayer join(GameTestHelper helper, List<Component> chat) {
		ServerPlayer player = PrismGameTest.player(helper, chat);
		helper.assertTrue(MineTravel.join(player, WORLD), "Could not join");
		player.hasChangedDimension();
		player.setNoGravity(true);
		return player;
	}

	/** In the middle of a layer, where nothing was ever dug, also not by an earlier run. */
	static BlockPos farAway(ServerLevel level, int layer) {
		WorldBlueprint blueprint = WORLD.blueprint();
		return new BlockPos(5000 + 64 * level.getRandom().nextInt(10_000), Math.min(blueprint.layerTop() - layer * 64 - 32, blueprint.rockTop() - 8), 5000);
	}

	/** Makes a room for the player in rock that nobody has seen. */
	static void enter(ServerLevel level, BlockPos pos) {
		// The world may not have caught up with the player yet
		for (int x = -16; x <= 64; x += 16) {
			for (int z = -16; z <= 16; z += 16) {
				level.getChunk(pos.offset(x, 0, z));
			}
		}

		EndlessRock.prepare(level, pos);
		EndlessRock.prepare(level, pos.above());
		level.removeBlock(pos, false);
		level.removeBlock(pos.above(), false);
	}
}
