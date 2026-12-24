package io.github.slydera.rex.test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.slydera.rex.Ability;
import io.github.slydera.rex.mine.MineSaves;
import io.github.slydera.rex.mine.MineTravel;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.mine.WorldBlueprint;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
					wrong[0] += level.getBlockState(pos).is(blueprint.state(blocks[i]).getBlock()) ? 0 : 1;
				}
			});
			helper.assertTrue(wrong[0] < 50, wrong[0] + " blocks differ from the blueprint");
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
		helper.assertTrue(MineTravel.join(player, WORLD), "Could not join");
		// What the player's game answers
		player.hasChangedDimension();
		helper.assertValueEqual(player.position(), WORLD.spawn, "arrival");
		helper.assertValueEqual(player.fallDistance, 0.0, "fall distance");

		// Again, while already there: must not forget where they came from
		player.snapTo(player.position().add(3.0, 1.0, 0.0));
		helper.assertTrue(MineTravel.join(player, WORLD), "Could not go back to the spawn");
		helper.assertValueEqual(player.position(), WORLD.spawn, "back at the spawn");

		helper.assertTrue(MineTravel.leave(player), "Could not leave");
		helper.assertTrue(player.level() == helper.getLevel(), "Came back to another dimension");
		helper.assertValueEqual(player.position(), origin, "position");
		helper.assertValueEqual(player.getYRot(), 37.0F, "yaw");
		helper.assertValueEqual(player.getXRot(), 12.0F, "pitch");
		finish(helper, player);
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
