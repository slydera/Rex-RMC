package io.github.slydera.rex.test;

import io.github.slydera.rex.mine.EndlessRock;
import io.github.slydera.rex.mine.MineBlocks;
import io.github.slydera.rex.mine.MineCapacity;
import io.github.slydera.rex.mine.MineRooms;
import io.github.slydera.rex.mine.MineTravel;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.mine.TeleportBoard;
import io.github.slydera.rex.mine.WorldBlueprint;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Presses the buttons of the Teleportation Board, and looks at the rooms that wait in the layers. */
public class TeleportBoardGameTest {
	private static final MineWorld WORLD = MineWorld.NATURA;
	private static final BlockPos BOARD = new BlockPos(8, 65, 46);
	/** Longer than the board waits after a press. */
	private static final int LATER = 15;

	@GameTest
	public void buttonsAreWherePlayersLook(GameTestHelper helper) {
		BlockState state = MineBlocks.TELEPORT_BOARD.defaultBlockState();
		Vec3 eye = Vec3.atBottomCenterOf(BOARD).add(0.0, 1.62, 6.0);
		helper.assertValueEqual(TeleportBoard.buttons(WORLD.layers()).size(), WORLD.layers() + 1, "buttons");

		for (TeleportBoard.Button button : TeleportBoard.buttons(WORLD.layers())) {
			Vec3 middle = Vec3.atBottomCenterOf(BOARD).add((button.x0() + button.x1()) / 2.0, (button.y0() + button.y1()) / 2.0, 0.0);
			Vec3 hit = TeleportBoard.hit(BOARD, state, eye, eye.add(middle.subtract(eye).scale(1.2)));
			helper.assertTrue(hit != null && button.contains(hit.x, hit.y), "Button " + button.target() + " isn't at " + hit);
			helper.assertTrue(TeleportBoard.hit(BOARD, state, middle.add(0.0, 0.0, -3.0), eye) == null, "The board can be pressed from behind");
			helper.assertValueEqual(TeleportBoard.buttons(WORLD.layers()).stream().filter(other -> other.contains(hit.x, hit.y)).count(), 1L, "buttons at one place");
		}

		helper.succeed();
	}

	@GameTest(maxTicks = 400)
	public void everyLayerHasRooms(GameTestHelper helper) {
		ServerPlayer player = join(helper);
		ServerLevel level = player.level();
		double filled = MineCapacity.filled(level, WORLD);

		for (int layer = 0; layer < WORLD.layers(); layer++) {
			for (int i = 0; i < 8; i++) {
				MineRooms.toLayer(player, WORLD, layer);
				player.hasChangedDimension();
				checkRoom(helper, player, layer, 1);
			}
		}

		helper.assertValueEqual(MineCapacity.filled(level, WORLD), filled, "capacity after rooms were made");
		RexSettings.setFor(player, Settings.ROOM, 6.0);
		MineRooms.toLayer(player, WORLD, 4);
		checkRoom(helper, player, 4, 3);
		// The island is narrow down there, so that some of these rooms are where there was no rock yet
		RexSettings.setFor(player, Settings.ROOM, 15.0);

		for (int i = 0; i < 6; i++) {
			MineRooms.toLayer(player, WORLD, 8);
			player.hasChangedDimension();
			checkRoom(helper, player, 8, 7);
		}

		finish(helper, player);
	}

	/** Players' games can send anything. */
	@GameTest(maxTicks = 200)
	public void onlyRealPressesCount(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		helper.assertFalse(MineRooms.press(player, BOARD, 0), "Went into the mine from another world");
		helper.assertTrue(MineTravel.join(player, WORLD), "Could not join");
		player.hasChangedDimension();
		helper.assertFalse(MineRooms.press(player, BOARD, 0), "Pressed the board from the spawn");
		player.snapTo(Vec3.atBottomCenterOf(BOARD.south(5)));
		helper.assertFalse(MineRooms.press(player, BOARD.south(5).below(), 0), "Pressed the ground");
		helper.assertFalse(MineRooms.press(player, BOARD, WORLD.layers()), "Went to a layer that isn't there");
		helper.assertFalse(MineRooms.press(player, BOARD, -2), "Pressed a button that isn't there");
		player.setGameMode(GameType.SPECTATOR);
		helper.assertFalse(MineRooms.press(player, BOARD, 0), "A spectator pressed the board");
		player.setGameMode(GameType.SURVIVAL);
		helper.assertTrue(MineRooms.press(player, BOARD, 2), "The board does nothing");
		player.hasChangedDimension();
		checkRoom(helper, player, 2, 1);

		player.snapTo(Vec3.atBottomCenterOf(BOARD.south(5)));
		helper.assertFalse(MineRooms.press(player, BOARD, 3), "Pressed twice at once");
		helper.runAfterDelay(LATER, () -> {
			player.snapTo(Vec3.atBottomCenterOf(BOARD.south(5)));
			helper.assertTrue(MineRooms.press(player, BOARD, 3), "The second press does nothing");
			finish(helper, player);
		});
	}

	/** Alone, as everybody has to leave the mine. */
	@GameTest(maxTicks = 800, environment = "rex-gametest:alone_on_the_way_back")
	public void theWayBackAfterAReset(GameTestHelper helper) {
		ServerPlayer digger = join(helper);
		ServerPlayer visitor = join(helper);
		ServerLevel level = digger.level();
		digger.snapTo(Vec3.atBottomCenterOf(BOARD.south(5)));
		helper.assertFalse(MineRooms.press(digger, BOARD, TeleportBoard.BACK), "There was a way back without a reset");
		MineRooms.toLayer(digger, WORLD, 5);
		digger.hasChangedDimension();
		BlockPos place = digger.blockPosition();
		MineCapacity.reset(WORLD);

		helper.runAfterDelay(3, () -> {
			helper.assertTrue(digger.position().distanceTo(WORLD.spawn) < 1.0, "The digger is still in the mine");
			helper.assertTrue(MineRooms.canGoBack(digger, WORLD), "The place is forgotten");
			helper.assertFalse(MineRooms.canGoBack(visitor, WORLD), "There is a way back for somebody who wasn't in the mine");
		});
		helper.runAfterDelay(200, () -> {
			helper.assertFalse(MineCapacity.isResetting(level), "The reset does not end");
			helper.assertFalse(level.getBlockState(place).is(Blocks.AIR), "The room is still there after the reset");
			digger.snapTo(Vec3.atBottomCenterOf(BOARD.south(5)));
			helper.assertTrue(MineRooms.press(digger, BOARD, TeleportBoard.BACK), "There is no way back");
			digger.hasChangedDimension();
			helper.assertValueEqual(digger.blockPosition(), place, "place");
			checkRoom(helper, digger, 5, 1);
			level.setBlockAndUpdate(place.east(), Blocks.CHEST.defaultBlockState());
			level.setBlockAndUpdate(place.west(), Blocks.TORCH.defaultBlockState());
			helper.runAfterDelay(LATER, () -> {
				digger.snapTo(Vec3.atBottomCenterOf(BOARD.south(5)));
				helper.assertTrue(MineRooms.press(digger, BOARD, TeleportBoard.BACK), "There is no second way back");
				digger.hasChangedDimension();
				helper.assertTrue(level.getBlockState(place.east()).is(Blocks.CHEST) && level.getBlockState(place.west()).is(Blocks.TORCH), "What was built in the room is gone");
				PrismGameTest.leave(visitor);
				finish(helper, digger);
			});
		});
	}

	/** Whoever stood in a deep shaft or high up in the funnel comes back to a place where they can stand and breathe. */
	@GameTest(maxTicks = 800, environment = "rex-gametest:alone_at_the_edges")
	public void theWayBackIsSafeAtTheEdges(GameTestHelper helper) {
		ServerPlayer player = join(helper);
		WorldBlueprint blueprint = WORLD.blueprint();
		BlockPos[] places = {new BlockPos(3, blueprint.rockBottom() + 2, 3), new BlockPos(3, blueprint.layerTop() - 14, 3), new BlockPos(3, blueprint.layerTop() - 1, 3),
				// Far outside of the island, in the middle of a chunk that nobody has loaded, also not in an earlier run
				new BlockPos(16 * (100 + player.getRandom().nextInt(100_000)) + 8, MineGameTest.middleOf(7), 8)};
		goBackTo(helper, player, places, 0);
	}

	private static void goBackTo(GameTestHelper helper, ServerPlayer player, BlockPos[] places, int next) {
		if (next == places.length) {
			finish(helper, player);
			return;
		}

		ServerLevel level = player.level();
		BlockPos place = places[next];
		player.snapTo(Vec3.atBottomCenterOf(place));
		MineCapacity.reset(WORLD);
		// Falling in again while the mine is being made new doesn't count
		helper.runAfterDelay(1, () -> {
			if (MineCapacity.isResetting(level)) {
				player.snapTo(new Vec3(5.5, 40.0, 5.5));
			}
		});
		helper.runAfterDelay(150, () -> {
			helper.assertFalse(MineCapacity.isResetting(level), "The reset does not end");
			player.snapTo(Vec3.atBottomCenterOf(BOARD.south(5)));
			BlockPos below = place.below();

			if (next == 2) {
				// Somebody has dug at the entrance since then
				level.removeBlock(below, false);
			}

			helper.assertTrue(MineRooms.press(player, BOARD, TeleportBoard.BACK), "There is no way back to " + place);
			player.hasChangedDimension();
			helper.assertValueEqual(player.blockPosition(), place, "place");
			helper.assertFalse(next == 2 && level.getBlockState(below).is(Blocks.BEDROCK), "There is bedrock in the entrance");
			helper.assertTrue(level.noBlockCollision(player, player.getBoundingBox()), "Stuck at " + place);
			helper.assertFalse(level.getBlockState(place.below()).isAir(), "Nothing to stand on at " + place);
			goBackTo(helper, player, places, next + 1);
		});
	}

	/** Far away from the one on the island. */
	@GameTest
	public void theBoardBreaksAsAWhole(GameTestHelper helper) {
		ServerLevel level = helper.getLevel().getServer().getLevel(WORLD.level);
		BlockPos middle = new BlockPos(-150, 200, 0);

		for (BlockPos broken : new BlockPos[] {middle, middle.offset(-3, 4, 0), middle.offset(2, 0, 0)}) {
			for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-3, 0, 0), middle.offset(3, 4, 0))) {
				level.setBlockAndUpdate(pos, (pos.equals(middle) ? MineBlocks.TELEPORT_BOARD : MineBlocks.TELEPORT_BOARD_PART).defaultBlockState());
			}

			level.removeBlock(broken, false);
			BlockPos.betweenClosed(middle.offset(-3, 0, 0), middle.offset(3, 4, 0)).forEach(pos -> helper.assertTrue(level.getBlockState(pos).isAir(), "Something is left at " + pos + " after " + broken + " was broken"));
		}

		helper.succeed();
	}

	private static void checkRoom(GameTestHelper helper, ServerPlayer player, int layer, int reach) {
		ServerLevel level = player.level();
		BlockPos feet = player.blockPosition();
		helper.assertValueEqual(WORLD.blueprint().layer(feet.getY()), layer, "layer at " + feet);
		int around = reach + 1;

		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-around, -1, -around), feet.offset(around, reach * 2 + 1, around))) {
			boolean isRoom = Math.abs(pos.getX() - feet.getX()) <= reach && Math.abs(pos.getZ() - feet.getZ()) <= reach && pos.getY() >= feet.getY() && pos.getY() <= feet.getY() + reach * 2;
			BlockState state = level.getBlockState(pos);
			helper.assertTrue(isRoom ? state.is(Blocks.AIR) : MineGameTest.isRockOrOre(level, pos, layer) && !EndlessRock.isMissing(level, pos), state + " at " + pos + " around the room at " + feet);
		}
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
}
