package io.github.slydera.rex.test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.slydera.rex.Ability;
import io.github.slydera.rex.PickaxeBond;
import io.github.slydera.rex.RexItems;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.mine.EndlessRock;
import io.github.slydera.rex.mine.MineBlocks;
import io.github.slydera.rex.mine.MineCapacity;
import io.github.slydera.rex.mine.MineSaves;
import io.github.slydera.rex.mine.MineTravel;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.mine.TeleportBoard;
import io.github.slydera.rex.mine.WorldBlueprint;
import io.github.slydera.rex.ore.OreRolls;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import io.github.slydera.rex.smith.Smithy;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Travels to the mine worlds and back, and tries to break what is protected. */
public class MineGameTest {
	private static final MineWorld WORLD = MineWorld.NATURA;

	@GameTest
	public void everyWorldLoads(GameTestHelper helper) {
		for (MineWorld world : MineWorld.values()) {
			WorldBlueprint blueprint = world.blueprint();
			helper.assertTrue(blueprint.paletteSize() > 1, world.id + " has no blocks");
			ServerLevel level = helper.getLevel().getServer().getLevel(world.level);
			helper.assertTrue(level != null, "There is no dimension for " + world.id);
			helper.assertValueEqual(level.getMinY(), blueprint.minY(), "lowest block");
			helper.assertValueEqual(level.getHeight(), blueprint.height(), "height");
			helper.assertFalse(blueprint.inMine(BlockPos.containing(world.spawn)), "The spawn is in the mine");

			// The chunk in the middle has every block where the blueprint has it, apart from fences and the like
			level.getChunk(0, 0);
			int[] wrong = {0};
			blueprint.read(0, 0, (section, blocks) -> {
				for (int i = 0; i < blocks.length; i++) {
					BlockPos pos = new BlockPos(i & 15, section * 16 + (i >> 8), i >> 4 & 15);
					BlockState state = blueprint.state(blocks[i]);
					wrong[0] += state.isAir() ? level.getBlockState(pos).isAir() ? 0 : 1 : level.getBlockState(pos).is(state.getBlock()) ? 0 : 1;
				}
			});
			helper.assertTrue(wrong[0] < 50, wrong[0] + " blocks differ from the blueprint");
		}

		helper.succeed();
	}

	/** The Teleportation Board is whole, and players can see and click all of its screen from as far away as they may. */
	@GameTest
	public void nothingIsBeforeTheBoard(GameTestHelper helper) {
		ServerLevel level = helper.getLevel().getServer().getLevel(WORLD.level);
		BlockPos board = new BlockPos(8, 65, 46);
		helper.assertTrue(level.getBlockState(board).is(MineBlocks.TELEPORT_BOARD), "There is " + level.getBlockState(board) + " instead of the board");

		for (BlockPos pos : BlockPos.betweenClosed(board.offset(-3, 0, 0), board.offset(3, 4, 0))) {
			helper.assertTrue(pos.equals(board) || level.getBlockState(pos).is(MineBlocks.TELEPORT_BOARD_PART), "A part of the board is missing at " + pos);
		}

		// One block higher than its feet, as the land climbs a little behind the paved ground
		for (BlockPos pos : BlockPos.betweenClosed(board.offset(-4, 1, 1), board.offset(4, 6, (int) TeleportBoard.REACH))) {
			helper.assertTrue(level.getBlockState(pos).isAir(), level.getBlockState(pos) + " is before the board at " + pos);
		}

		helper.succeed();
	}

	@GameTest
	public void handsOnlyDigInTheMine(GameTestHelper helper) {
		ServerPlayer player = join(helper);
		ServerLevel level = player.level();
		BlockPos scenery = BlockPos.containing(WORLD.spawn).below();
		BlockState before = level.getBlockState(scenery);
		BlockState above = level.getBlockState(scenery.above());
		helper.assertFalse(before.isAir(), "The spawn is in the air");
		helper.assertFalse(player.gameMode.destroyBlock(scenery), "The scenery could be broken");
		helper.assertValueEqual(level.getBlockState(scenery), before, "block below the spawn");

		use(player, scenery, new ItemStack(Items.STONE, 5));
		use(player, scenery, new ItemStack(Items.WATER_BUCKET));
		helper.assertValueEqual(level.getBlockState(scenery.above()), above, "block at the spawn");

		BlockPos mine = mineBlock(level, 0, 0);
		BlockState ground = level.getBlockState(mine);
		helper.assertTrue(player.gameMode.destroyBlock(mine), "The mine could not be broken");
		helper.assertTrue(level.getBlockState(mine).isAir(), "The mined block is still there");
		player.snapTo(Vec3.atBottomCenterOf(mine.above()));
		use(player, mine.below(), new ItemStack(Items.STONE, 5));
		helper.assertTrue(level.getBlockState(mine).is(Blocks.STONE), "Nothing could be placed in the mine");
		level.setBlockAndUpdate(mine, ground);

		player.setGameMode(GameType.CREATIVE);
		player.snapTo(WORLD.spawn);
		helper.assertTrue(player.gameMode.destroyBlock(scenery), "Builders could not break the scenery");
		level.setBlockAndUpdate(scenery, before);
		finish(helper, player);
	}

	@GameTest(maxTicks = 200)
	public void abilitiesOnlyDigInTheMine(GameTestHelper helper) {
		ServerPlayer player = join(helper);
		ServerLevel level = player.level();
		BlockPos spawn = BlockPos.containing(WORLD.spawn);
		int before = solid(level, spawn, 8);

		for (Ability ability : Ability.values()) {
			ability.start(player, spawn);
		}

		level.explode(null, spawn.getX(), spawn.getY(), spawn.getZ(), 6.0F, Level.ExplosionInteraction.TNT);

		helper.runAfterDelay(120, () -> {
			helper.assertValueEqual(solid(level, spawn, 8), before, "blocks around the spawn");
			BlockPos mine = mineBlock(level, 5, 5).below(8);
			int ground = solid(level, mine, 8);
			// The world stays between runs, so the hole must not
			Map<BlockPos, BlockState> old = new HashMap<>();
			around(mine, 24).forEach(pos -> old.put(pos.immutable(), level.getBlockState(pos)));
			player.snapTo(Vec3.atBottomCenterOf(mine));
			Ability.PYRAMIDICAL_RUPTURE.start(player, mine);
			helper.runAfterDelay(40, () -> {
				int left = solid(level, mine, 8);
				old.forEach((pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
				helper.assertTrue(left < ground - 100, "The ability mined nothing in the mine");
				finish(helper, player);
			});
		});
	}

	@GameTest(maxTicks = 200)
	public void friendsShareTheWorld(GameTestHelper helper) {
		ServerPlayer first = join(helper);
		ServerPlayer second = join(helper);
		helper.assertTrue(first.level() == second.level() && first.level().dimension().equals(WORLD.level), "The players are in different worlds");
		helper.assertTrue(first.level().players().contains(second), "The second player is missing");
		BlockPos mine = mineBlock(first.level(), -5, -5);
		BlockState ground = first.level().getBlockState(mine);
		first.snapTo(Vec3.atBottomCenterOf(mine.above()));
		second.snapTo(Vec3.atBottomCenterOf(mine.above()));

		helper.runAfterDelay(100, () -> {
			helper.assertTrue(first.gameMode.destroyBlock(mine), "The mine could not be broken");
			helper.assertTrue(second.level().getBlockState(mine).isAir(), "The second player sees the old block");
			helper.assertTrue(first.level().getChunkSource().chunkMap.getPlayers(ChunkPos.containing(mine), false).contains(second), "The second player gets no block updates");
			first.level().setBlockAndUpdate(mine, ground);
			PrismGameTest.leave(second);
			finish(helper, first);
		});
	}

	@GameTest
	public void leavingGoesBack(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		player.snapTo(player.position(), 37.0F, 12.0F);
		Vec3 origin = player.position();
		player.fallDistance = 50.0;
		helper.assertFalse(MineTravel.leave(player), "Left without being there");
		MineTravel.toSpawn(player);
		helper.assertValueEqual(player.position(), origin, "position after asking for the surface outside of the mines");
		helper.assertTrue(MineTravel.join(player, WORLD), "Could not join");
		// What the player's game answers
		player.hasChangedDimension();
		helper.assertValueEqual(player.position(), WORLD.spawn, "arrival");
		helper.assertValueEqual(player.fallDistance, 0.0, "fall distance");

		// Again, while already there: must not forget where they came from
		player.snapTo(player.position().add(3.0, 1.0, 0.0));
		helper.assertTrue(MineTravel.join(player, WORLD), "Could not go back to the spawn");
		helper.assertValueEqual(player.position(), WORLD.spawn, "back at the spawn");

		player.snapTo(player.position().add(0.0, -100.0, 60.0));
		MineTravel.toSpawn(player);
		helper.assertValueEqual(player.position(), WORLD.spawn, "back at the surface");

		helper.assertTrue(MineTravel.leave(player), "Could not leave");
		helper.assertTrue(player.level() == helper.getLevel(), "Came back to another dimension");
		helper.assertValueEqual(player.position(), origin, "position");
		helper.assertValueEqual(player.getYRot(), 37.0F, "yaw");
		helper.assertValueEqual(player.getXRot(), 12.0F, "pitch");
		finish(helper, player);
	}

	@GameTest(maxTicks = 400)
	public void layersGoOnForever(GameTestHelper helper) {
		WorldBlueprint blueprint = WORLD.blueprint();
		ServerPlayer player = join(helper);
		ServerLevel level = player.level();
		// Far outside of the island, where nothing was ever dug, also not by this test in an earlier run
		BlockPos start = new BlockPos(3000 + 64 * level.getRandom().nextInt(10_000), middleOf(4), 40);
		player.setNoGravity(true);
		player.snapTo(Vec3.atBottomCenterOf(start), -90.0F, 0.0F);

		helper.runAfterDelay(60, () -> {
			helper.assertTrue(EndlessRock.isMissing(level, start), "There is something in the void: " + level.getBlockState(start));
			helper.assertFalse(player.gameMode.destroyBlock(start.east()), "Rock could be made out of the void");

			for (int layer = 0; layer < WORLD.layers(); layer++) {
				int y = middleOf(layer);
				BlockPos pos = start.atY(y);
				BlockState rock = blueprint.rock(y);
				helper.assertValueEqual(blueprint.layer(y), layer, "layer at " + y);
				EndlessRock.prepare(level, pos);
				EndlessRock.prepare(level, pos.above());
				level.removeBlock(pos, false);
				level.removeBlock(pos.above(), false);

				for (int i = 1; i <= 24; i++) {
					player.snapTo(Vec3.atBottomCenterOf(pos.east(i - 1)), -90.0F, 0.0F);
					helper.assertTrue(isRockOrOre(level, pos.east(i), layer), "No rock " + i + " blocks along layer " + layer + " but " + level.getBlockState(pos.east(i)) + (EndlessRock.isMissing(level, pos.east(i)) ? " (not made)" : " (mined)"));
					helper.assertTrue(player.gameMode.destroyBlock(pos.east(i)), "Could not dig on in layer " + layer);
					level.removeBlock(pos.east(i).above(), false);
				}

				for (int i = 0; i <= 24; i++) {
					for (Direction side : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.DOWN}) {
						helper.assertTrue(isRockOrOre(level, pos.east(i).relative(side), layer), "A hole beside the tunnel in layer " + layer);
					}
				}

				helper.assertTrue(level.getBlockState(pos.east(26)) == rock, "Too little rock ahead of the tunnel");
				helper.assertTrue(EndlessRock.isMissing(level, pos.east(30)), "Too much rock ahead of the tunnel");
			}

			helper.assertTrue(level.getBlockState(start.atY(blueprint.rockTop())).getLightDampening() == 15, "The sky shines into the endless rock");
			finish(helper, player);
		});
	}

	@GameTest(maxTicks = 200)
	public void endlessRockEndsAtBedrock(GameTestHelper helper) {
		WorldBlueprint blueprint = WORLD.blueprint();
		ServerPlayer player = join(helper);
		ServerLevel level = player.level();
		BlockPos top = new BlockPos(-2000, blueprint.rockTop() - 2, 0);
		BlockPos bottom = top.atY(blueprint.rockBottom() + 2);
		level.getChunk(top);
		EndlessRock.prepare(level, top);
		EndlessRock.prepare(level, bottom);
		helper.assertTrue(level.getBlockState(top) == blueprint.rock(top.getY()) && !level.getBlockState(top).is(Blocks.BEDROCK), "No rock at the top");
		helper.assertTrue(level.getBlockState(top.above()).is(Blocks.BEDROCK), "No bedrock above the layers");
		helper.assertTrue(level.getBlockState(bottom).is(Blocks.SHROOMLIGHT), "No rock at the bottom");
		helper.assertTrue(level.getBlockState(bottom.below()).is(Blocks.BEDROCK), "No bedrock below the layers");
		helper.assertFalse(blueprint.inMine(top.above()) || blueprint.inMine(bottom.below()), "The bedrock can be mined");
		// Nothing leads from the mine into the scenery above it
		helper.assertTrue(level.getBlockState(new BlockPos(60, blueprint.rockTop(), 60)).is(Blocks.BEDROCK), "No bedrock under the island");
		finish(helper, player);
	}

	/** Alone, as everybody has to leave the mine. */
	@GameTest(maxTicks = 800, environment = "rex-gametest:alone")
	public void fullMinesAreMadeNew(GameTestHelper helper) {
		ServerPlayer digger = join(helper);
		ServerPlayer visitor = join(helper);
		ServerLevel level = digger.level();
		MineCapacity.setFilled(level, WORLD, 1.0);

		// Whatever other tests have left behind is gone after the first reset
		helper.runAfterDelay(200, () -> {
			helper.assertFalse(MineCapacity.isResetting(level), "The first reset does not end");
			helper.assertValueEqual(MineCapacity.filled(level, WORLD), 0.0, "capacity after the first reset");
			BlockPos inside = mineBlock(level, 3, 3).below(4);
			BlockPos outside = new BlockPos(1000, -100, 1000);
			BlockPos scenery = BlockPos.containing(WORLD.spawn).below();
			BlockState ground = level.getBlockState(scenery);
			level.getChunk(outside);
			Map<BlockPos, BlockState> old = new HashMap<>();
			around(inside, 10).forEach(pos -> old.put(pos.immutable(), level.getBlockState(pos)));
			around(outside, 24).forEach(pos -> old.put(pos.immutable(), level.getBlockState(pos)));

			digger.snapTo(Vec3.atBottomCenterOf(inside));
			helper.assertTrue(digger.gameMode.destroyBlock(inside.above()), "Could not dig");
			level.setBlockAndUpdate(inside, Blocks.CHEST.defaultBlockState());
			OreRolls.reveal(digger, inside.south(), Ores.ALL.getLast(), 0);
			level.setBlockAndUpdate(inside.north(), Blocks.WATER.defaultBlockState());
			EndlessRock.prepare(level, outside);
			// Everything in one section, which then has only air
			BlockPos.betweenClosed(SectionPos.of(outside).origin(), SectionPos.of(outside).origin().offset(15, 15, 15)).forEach(pos -> level.removeBlock(pos, false));
			level.setBlockAndUpdate(scenery, Blocks.GOLD_BLOCK.defaultBlockState());
			helper.assertTrue(MineCapacity.filled(level, WORLD) > 0.0, "Mining did not count");
			visitor.snapTo(WORLD.spawn.add(2.0, 0.0, 0.0));
			MineCapacity.setFilled(level, WORLD, 1.0);
			PrismGameTest.sent(digger).clear();
			PrismGameTest.sent(visitor).clear();

			helper.runAfterDelay(3, () -> {
				helper.assertValueEqual(beeps(digger), 1L, "beeps where the digger is now");
				helper.assertValueEqual(beeps(visitor), 1L, "beeps where the visitor is");
				helper.assertTrue(digger.position().distanceTo(WORLD.spawn) < 1.0, "The digger is still in the mine at " + digger.position());
				helper.assertTrue(visitor.position().distanceTo(WORLD.spawn) > 1.0, "The visitor was moved too");
			});
			helper.runAfterDelay(100, () -> {
				helper.assertFalse(MineCapacity.isResetting(level), "The reset does not end");
				helper.assertValueEqual(MineCapacity.filled(level, WORLD), 0.0, "capacity");
				old.forEach((pos, state) -> helper.assertTrue(level.getBlockState(pos) == state, pos + " is " + level.getBlockState(pos) + " instead of " + state));
				around(outside, 24).forEach(pos -> helper.assertTrue(EndlessRock.isMissing(level, pos), "The rock at " + pos + " can't be made again"));
				helper.assertTrue(level.getBlockState(scenery).is(Blocks.GOLD_BLOCK), "The scenery was reset");
				helper.assertTrue(level.getEntities(EntityTypes.ITEM, new AABB(inside).inflate(8.0), entity -> true).isEmpty(), "Something dropped");
				level.setBlockAndUpdate(scenery, ground);
				PrismGameTest.leave(visitor);
				finish(helper, digger);
			});
		});
	}

	/** Alone, as the switch is for everyone and as it takes everything on the island back. */
	@GameTest(maxTicks = 6000, environment = "rex-gametest:alone_on_the_island")
	public void theIslandCanBeDestroyedAndRestored(GameTestHelper helper) {
		ServerPlayer player = join(helper);
		ServerLevel level = player.level();
		MinecraftServer server = level.getServer();
		BlockPos ground = BlockPos.containing(WORLD.spawn).below();
		Vec3 smithy = Smithy.ALL.getFirst().smith();
		// The spawn, the village with its fences, walls and stairs, and the castle
		Island island = Island.of(level);

		restore(helper, level, () -> {
			// Nothing was broken, so nothing may be different
			island.check(helper, level, "after restoring the island as it was made");

			helper.assertFalse(player.gameMode.destroyBlock(ground.north(3)), "The scenery could be broken with the switch off");
			RexSettings.setForEveryone(server, Settings.DESTRUCTION, 1.0);
			helper.assertTrue(player.gameMode.destroyBlock(ground.north(3)), "The scenery could not be broken with the switch on");
			player.snapTo(WORLD.spawn.add(0.0, 0.0, -4.0));
			use(player, ground.east(3), new ItemStack(Items.GOLD_BLOCK));
			helper.assertTrue(level.getBlockState(ground.east(3).above()).is(Blocks.GOLD_BLOCK), "Players could not build on the island");
			// Far from every block of the island
			level.setBlockAndUpdate(new BlockPos(0, 200, 300), Blocks.GOLD_BLOCK.defaultBlockState());

			player.snapTo(0.5, 130.0, 0.5);

			for (Vec3 pos : List.of(WORLD.spawn, smithy, smithy.add(6.0, 0.0, 4.0), new Vec3(40.0, 66.0, 60.0), new Vec3(0.0, 70.0, 80.0))) {
				level.explode(null, pos.x, pos.y, pos.z, 8.0F, Level.ExplosionInteraction.TNT);
			}

			int broken = island.different(level);
			RexMod.LOGGER.info("[test] {} blocks of the island are different", broken);
			helper.assertTrue(broken > 400, "Explosions only broke " + broken + " blocks");
			helper.assertTrue(level.getBlockState(ground).isAir(), "The spawn is still there");

			// There is always something to stand on for those who arrive
			MineTravel.toSpawn(player);
			player.hasChangedDimension();
			helper.assertFalse(level.getBlockState(ground).isAir(), "Players arrive in the air");

			RexSettings.setForEveryone(server, Settings.DESTRUCTION, null);
			helper.assertFalse(player.gameMode.destroyBlock(ground), "The scenery could be broken after the switch was off again");
			int left = island.different(level);
			level.explode(null, 20.0, 66.0, 90.0, 8.0F, Level.ExplosionInteraction.TNT);
			helper.assertValueEqual(island.different(level), left, "different blocks after an explosion with the switch off");

			// So that water has the time to flow into the holes
			helper.runAfterDelay(60, () -> restore(helper, level, () -> helper.runAfterDelay(60, () -> {
				island.check(helper, level, "after restoring a broken island");
				helper.assertTrue(level.getBlockState(new BlockPos(0, 200, 300)).isAir(), "What was built away from the island is still there");
				helper.assertTrue(level.getEntities(EntityTypes.ITEM, new AABB(ground).inflate(60.0), entity -> true).isEmpty(), "Items are still lying around");
				finish(helper, player);
			})));
		});
	}

	private static void restore(GameTestHelper helper, ServerLevel level, Runnable then) {
		MineCapacity.restore(WORLD);
		long start = level.getGameTime();
		helper.runAfterDelay(2, () -> whenRestored(helper, level, start, then));
	}

	private static void whenRestored(GameTestHelper helper, ServerLevel level, long start, Runnable then) {
		if (MineCapacity.isResetting(level)) {
			helper.runAfterDelay(1, () -> whenRestored(helper, level, start, then));
		} else {
			RexMod.LOGGER.info("[test] Restoring the island took {} ticks", level.getGameTime() - start);
			then.run();
		}
	}

	/** What a large part of the island looked like. */
	private record Island(List<BlockState> blocks) {
		private static final BlockPos FROM = new BlockPos(-90, 47, -90);
		private static final BlockPos TO = new BlockPos(90, 120, 120);

		private static Island of(ServerLevel level) {
			List<BlockState> blocks = new ArrayList<>();
			BlockPos.betweenClosed(FROM, TO).forEach(pos -> blocks.add(look(level, pos)));
			return new Island(blocks);
		}

		/** In the mine there may be ores that other tests have found, and grass grows and withers all the time. */
		private static BlockState look(ServerLevel level, BlockPos pos) {
			BlockState state = level.getBlockState(pos);
			return WORLD.blueprint().inMine(pos) ? Blocks.AIR.defaultBlockState() : state.is(Blocks.GRASS_BLOCK) ? Blocks.DIRT.defaultBlockState() : state;
		}

		private int different(ServerLevel level) {
			int count = 0;
			int i = 0;

			for (BlockPos pos : BlockPos.betweenClosed(FROM, TO)) {
				BlockState before = this.blocks.get(i++);
				BlockState now = look(level, pos);

				if (now != before && count++ < 5) {
					RexMod.LOGGER.info("[test] {} was {} and is {}", pos.toShortString(), before, now);
				}
			}

			return count;
		}

		private void check(GameTestHelper helper, ServerLevel level, String when) {
			helper.assertValueEqual(this.different(level), 0, "different blocks " + when);
		}
	}

	private static long beeps(ServerPlayer player) {
		return PrismGameTest.sent(player).stream().filter(packet -> packet instanceof ClientboundSoundPacket sound && sound.getSound().value() == SoundEvents.NOTE_BLOCK_BIT.value()
				&& player.position().distanceTo(new Vec3(sound.getX(), sound.getY(), sound.getZ())) < 1.0).count();
	}

	@GameTest
	public void nobodyStarvesOrBreaksTheirLegs(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		FoodData food = player.getFoodData();
		helper.assertTrue(player.causeFallDamage(8.0, 1.0F, player.damageSources().fall()), "No fall damage outside of the mine");
		food.setFoodLevel(3);
		food.tick(player);
		helper.assertValueEqual(food.getFoodLevel(), 3, "food outside of the mine");

		helper.assertTrue(MineTravel.join(player, WORLD), "Could not join");
		player.hasChangedDimension();
		player.setHealth(player.getMaxHealth());
		helper.assertFalse(player.causeFallDamage(200.0, 1.0F, player.damageSources().fall()), "Fall damage in the mine");
		helper.assertValueEqual(player.getHealth(), player.getMaxHealth(), "health after the fall");
		food.tick(player);
		helper.assertTrue(food.getFoodLevel() > 6, "Only " + food.getFoodLevel() + " food in the mine");

		food.setFoodLevel(15);
		food.setSaturation(0.0F);

		for (int i = 0; i < 200; i++) {
			food.addExhaustion(4.0F);
			food.tick(player);
		}

		helper.assertValueEqual(food.getFoodLevel(), 15, "food after hard work");
		finish(helper, player);
	}

	@GameTest(maxTicks = 200)
	public void playersAreOnlyFastOnTheIsland(GameTestHelper helper) {
		ServerPlayer player = join(helper);
		double usual = player.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
		int top = WORLD.blueprint().layerTop();
		player.setNoGravity(true);
		Map<Vec3, Boolean> places = new LinkedHashMap<>();
		places.put(WORLD.spawn, true);
		places.put(new Vec3(0.5, top + 1, 22.0), true);
		places.put(new Vec3(0.5, top + 1, 18.0), false);
		places.put(new Vec3(-12.0, top, 12.0), false);
		places.put(new Vec3(0.5, top + 10, 0.5), false);
		places.put(new Vec3(100.5, 150.0, 100.5), true);
		places.put(new Vec3(0.5, top - 30, 0.5), false);
		places.put(new Vec3(300.5, top - 200, 0.5), false);
		places.put(WORLD.spawn.add(1.0, 0.0, 0.0), true);
		int delay = 0;

		for (Map.Entry<Vec3, Boolean> place : places.entrySet()) {
			helper.runAfterDelay(delay, () -> player.snapTo(place.getKey()));
			helper.runAfterDelay(delay + 3, () -> helper.assertValueEqual(
					player.getAttributeValue(Attributes.MOVEMENT_SPEED), place.getValue() ? usual * 2.0 : usual, "speed at " + place.getKey()));
			delay += 5;
		}

		helper.runAfterDelay(delay, () -> {
			helper.assertTrue(MineTravel.leave(player), "Could not leave");
			player.hasChangedDimension();
		});
		helper.runAfterDelay(delay + 3, () -> {
			helper.assertValueEqual(player.getAttributeValue(Attributes.MOVEMENT_SPEED), usual, "speed after leaving");
			finish(helper, player);
		});
	}

	/** One tap for every block, twice the reach and no wear, also for Minecraft's own pickaxes. None of that outside. */
	@GameTest(maxTicks = 200)
	public void everyPickaxeIsStrongInTheMine(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		List<Item> pickaxes = List.of(Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.COPPER_PICKAXE, Items.IRON_PICKAXE, Items.GOLDEN_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE, RexItems.STONE_RAVAGER);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
		pickaxes.forEach(item -> helper.assertFalse(isStrong(player, item), item + " is strong outside of the mine"));
		helper.assertTrue(MineTravel.join(player, WORLD), "Could not join");
		player.hasChangedDimension();
		ServerLevel level = player.level();
		BlockPos far = mineBlock(level, 6, 4);
		BlockState ground = level.getBlockState(far);
		player.setNoGravity(true);
		player.snapTo(Vec3.atBottomCenterOf(far.above(7)));

		for (Item item : pickaxes) {
			helper.assertTrue(isStrong(player, item), item + " is weak in the mine");
			Ores.ALL.forEach(ore -> helper.assertTrue(progress(player, ore.block()) >= 1.0F, ore.id() + " needs more than a tap with " + item));
			helper.assertValueEqual(progress(player, Blocks.BEDROCK), 0.0F, "progress for bedrock with " + item);
		}

		helper.assertFalse(isStrong(player, Items.NETHERITE_AXE), "An axe is as strong as a pickaxe");
		// Somebody else's
		ItemStack sealed = new ItemStack(RexItems.STONE_RAVAGER);
		sealed.set(PickaxeBond.TYPE, new PickaxeBond(UUID.randomUUID(), "SomeFriend", 0, true));
		player.setItemInHand(InteractionHand.MAIN_HAND, sealed);
		helper.assertTrue(progress(player, Blocks.OBSIDIAN) < 1.0F, "Somebody else's pickaxe is strong");
		// The admin panel can turn it off
		RexSettings.setFor(player, Settings.MINE_TAP, 0.0);
		RexSettings.setFor(player, Settings.MINE_LASTING, 0.0);
		helper.assertFalse(isStrong(player, Items.NETHERITE_PICKAXE), "It can't be turned off");
		RexSettings.resetFor(player, setting -> true);

		ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
		player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
		double normal = player.getAttributeBaseValue(Attributes.BLOCK_INTERACTION_RANGE);
		helper.runAfterDelay(3, () -> {
			helper.assertValueEqual(player.blockInteractionRange(), normal * 2.0, "reach in the mine");
			// One tap, from further away than usual
			helper.assertFalse(player.getEyePosition().closerThan(Vec3.atCenterOf(far), normal + 2.0), "The block is too near for this test");
			player.gameMode.handleBlockBreakAction(far, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.UP, level.getMaxY(), 1);
			helper.assertTrue(level.getBlockState(far).isAir(), "The block is still there after one tap");
			level.setBlockAndUpdate(far, ground);
			helper.assertValueEqual(pickaxe.getDamageValue(), 0, "damage of the pickaxe");
			player.setItemInHand(InteractionHand.MAIN_HAND, RexItems.PRISM_OF_CHAOS.getDefaultInstance());
		});
		helper.runAfterDelay(6, () -> {
			// It brings its own reach, which players in these tests don't get from it
			helper.assertValueEqual(player.blockInteractionRange(), normal, "reach that the Prism of Chaos gets on top of its own");
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
			helper.assertTrue(MineTravel.leave(player), "Could not leave");
			player.hasChangedDimension();
		});
		helper.runAfterDelay(9, () -> {
			helper.assertValueEqual(player.blockInteractionRange(), normal, "reach after leaving");
			helper.assertFalse(isStrong(player, Items.DIAMOND_PICKAXE), "Still strong after leaving");
			finish(helper, player);
		});
	}

	/** Whether this breaks obsidian at once and doesn't wear out. Fails if it is only one of the two. */
	private static boolean isStrong(ServerPlayer player, Item item) {
		ItemStack stack = new ItemStack(item);
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		boolean fast = progress(player, Blocks.OBSIDIAN) >= 1.0F;
		stack.hurtAndBreak(3, player, EquipmentSlot.MAINHAND);

		if (stack.isDamageableItem() && fast == (stack.getDamageValue() > 0)) {
			throw new IllegalStateException(item + (fast ? " wears out" : " doesn't wear out"));
		}

		return fast;
	}

	private static float progress(ServerPlayer player, Block block) {
		return block.defaultBlockState().getDestroyProgress(player, player.level(), player.blockPosition());
	}

	@GameTest
	public void theVoidBringsPlayersBack(GameTestHelper helper) {
		ServerPlayer player = join(helper);
		player.snapTo(new Vec3(0.5, WORLD.blueprint().minY() + 3, 200.5));
		player.fallDistance = 300.0;
		helper.runAfterDelay(3, () -> {
			helper.assertTrue(player.position().distanceTo(WORLD.spawn) < 2.0, "Still falling at " + player.position());
			helper.assertValueEqual(player.getHealth(), player.getMaxHealth(), "health");
			finish(helper, player);
		});
	}

	@GameTest
	public void unknownWorldsAreRefused(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		var commands = helper.getLevel().getServer().getCommands().getDispatcher();
		var source = player.createCommandSourceStack();

		for (String command : new String[] {"mine join nowhere", "mine join World1", "mine leave"}) {
			try {
				commands.execute(command, source);
				helper.fail("/" + command + " worked");
			} catch (CommandSyntaxException e) {
				helper.assertTrue(player.level() == helper.getLevel(), "The player was moved");
			}
		}

		try {
			commands.execute("mine join " + WORLD.id, source);
		} catch (CommandSyntaxException e) {
			helper.fail(e.getMessage());
		}

		helper.assertTrue(player.level().dimension().equals(WORLD.level), "The player was not moved");
		finish(helper, player);
	}

	@GameTest
	public void newBlueprintsReplaceSavedChunks(GameTestHelper helper) {
		try {
			Path folder = Files.createTempDirectory("rex").resolve("natura");
			helper.assertFalse(MineSaves.update(folder, "a"), "There was nothing to move");
			Files.createDirectories(folder.resolve("region"));
			Files.writeString(folder.resolve("region/r.0.0.mca"), "first");
			helper.assertFalse(MineSaves.update(folder, "a"), "The same blueprint moved the chunks");
			helper.assertTrue(Files.exists(folder.resolve("region/r.0.0.mca")), "The chunks are gone");
			helper.assertTrue(MineSaves.update(folder, "b"), "The new blueprint kept the old chunks");
			helper.assertFalse(Files.exists(folder.resolve("region")), "The old chunks are still there");
			Files.createDirectories(folder.resolve("region"));
			Files.writeString(folder.resolve("region/r.0.0.mca"), "second");
			helper.assertTrue(MineSaves.update(folder, "c"), "The third blueprint kept the old chunks");
			helper.assertValueEqual(Files.readString(folder.resolveSibling("natura_backup").resolve("region/r.0.0.mca")), "second", "chunks in the backup");
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}

		helper.succeed();
	}

	private static ServerPlayer join(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		helper.assertTrue(MineTravel.join(player, WORLD), "Could not join");
		player.hasChangedDimension();
		return player;
	}

	private static void finish(GameTestHelper helper, ServerPlayer player) {
		PrismGameTest.leave(player);
		helper.succeed();
	}

	/** What digging uncovers is rock, or one of the ores of its layer. */
	static boolean isRockOrOre(ServerLevel level, BlockPos pos, int layer) {
		BlockState state = level.getBlockState(pos);
		return WORLD.blueprint().layerOf(state) == layer || SettingValues.NORMAL.tables(WORLD).get(layer).entries.stream().anyMatch(entry -> entry.ore().state(layer) == state);
	}

	/** The height in the middle of a layer. */
	static int middleOf(int layer) {
		WorldBlueprint blueprint = WORLD.blueprint();
		return blueprint.layerTop() - layer * blueprint.layerHeight() - blueprint.layerHeight() / 2;
	}

	/** The top of the ground in the mine. */
	private static BlockPos mineBlock(ServerLevel level, int x, int z) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 80, z);

		while (!WORLD.blueprint().inMine(pos) || !level.getBlockState(pos).isSolidRender()) {
			pos.move(Direction.DOWN);
		}

		return pos.immutable();
	}

	private static void use(ServerPlayer player, BlockPos pos, ItemStack stack) {
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0.0, 0.5, 0.0), Direction.UP, pos, false);
		player.gameMode.useItemOn(player, player.level(), stack, InteractionHand.MAIN_HAND, hit);
		player.setXRot(90.0F);
		player.gameMode.useItem(player, player.level(), stack, InteractionHand.MAIN_HAND);
	}

	private static int solid(ServerLevel level, BlockPos middle, int reach) {
		int count = 0;

		for (BlockPos pos : around(middle, reach)) {
			count += level.getBlockState(pos).isAir() ? 0 : 1;
		}

		return count;
	}

	private static Iterable<BlockPos> around(BlockPos middle, int reach) {
		return BlockPos.betweenClosed(middle.offset(-reach, -reach, -reach), middle.offset(reach, reach, reach));
	}
}
