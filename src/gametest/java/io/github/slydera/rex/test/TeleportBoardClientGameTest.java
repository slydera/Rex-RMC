package io.github.slydera.rex.test;

import java.util.List;

import io.github.slydera.rex.client.ToggleMining;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.options.PlayerOptions;
import io.github.slydera.rex.mine.MineBlocks;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.mine.TeleportBoard;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Looks at the Teleportation Board from near and far, and takes trips with it. */
public class TeleportBoardClientGameTest implements FabricClientGameTest {
	private static final MineWorld WORLD = MineWorld.NATURA;
	private static final int GRANITE = 2;
	private static final int DAY = 4000;
	private static final int NIGHT = 18000;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("time set " + DAY);
			server.runCommand("mine unlock @a");
			server.runCommand("execute as @a run mine join natura");
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == WORLD && c.gui.screen() == null, 1200);
			context.getInput().resizeWindow(1280, 720);
			context.runOnClient(c -> {
				c.options.renderDistance().set(8);
				c.options.broadcastOptions();
			});
			BlockPos board = server.computeOnServer(minecraft -> place(minecraft.getLevel(WORLD.level)));
			server.runCommand("gamemode creative @a");
			stand(context, server, board, 0.0, 9.0, 0.0, 2.85);
			MineClientGameTest.waitForChunks(context, singleplayer.getConnection());
			pictures(context, server, board);
			trips(context, server, board);
		}
	}

	/** Beside the path to the World Tree, unless the island already has one. */
	private static BlockPos place(ServerLevel level) {
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 11, 58);

		for (BlockPos pos : BlockPos.betweenClosed(-40, ground - 8, 30, 40, ground + 12, 70)) {
			if (level.getBlockState(pos).is(MineBlocks.TELEPORT_BOARD)) {
				return pos.immutable();
			}
		}

		BlockPos board = new BlockPos(11, ground, 50);

		for (BlockPos pos : BlockPos.betweenClosed(board.offset(-5, -1, -1), board.offset(5, 6, 22))) {
			level.setBlockAndUpdate(pos, pos.getY() < ground ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState());
		}

		for (BlockPos pos : BlockPos.betweenClosed(board.offset(-3, 0, 0), board.offset(3, 4, 0))) {
			BlockState part = MineBlocks.TELEPORT_BOARD_PART.defaultBlockState();
			level.setBlockAndUpdate(pos, pos.equals(board) ? MineBlocks.TELEPORT_BOARD.defaultBlockState() : part);
		}

		return board;
	}

	private static void pictures(ClientGameTestContext context, TestServerContext server, BlockPos board) {
		context.runOnClient(c -> c.gui.hud.toggle());

		for (int time : new int[] {DAY, NIGHT}) {
			String when = time == DAY ? "day" : "night";
			server.runCommand("time set " + time);

			for (int distance : new int[] {4, 9, 20, 50}) {
				stand(context, server, board, 0.0, distance, 0.0, 2.85);
				context.waitTicks(distance == 50 ? 60 : 10);
				context.takeScreenshot("board_" + when + "_" + distance);
			}

			stand(context, server, board, 6.0, 5.0, 0.0, 2.85);
			context.takeScreenshot("board_" + when + "_side");
		}

		context.runOnClient(c -> c.gui.hud.toggle());
		server.runCommand("time set " + DAY);

		for (int layer : new int[] {GRANITE, 7}) {
			lookAt(context, server, board, layer, 5.0);
			context.waitTicks(25);
			context.takeScreenshot("board_hover_" + layer);
		}
	}

	private static void trips(ClientGameTestContext context, TestServerContext server, BlockPos board) {
		server.runCommand("gamemode survival @a");
		server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
		lookAt(context, server, board, TeleportBoard.BACK, 8.0);
		context.takeScreenshot("board_hover_back");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		check(context, onIsland(context), "The way back leads somewhere without a reset");
		context.takeScreenshot("board_nowhere");

		// Held for longer than the trip takes, with a pickaxe that breaks rock at once
		lookAt(context, server, board, GRANITE, 6.0);
		context.getInput().holdKeyFor(options -> options.keyAttack, 25);
		arrived(context, server, GRANITE);
		context.waitTicks(80);
		context.takeScreenshot("board_room");

		lookAt(context, server, board, 7, 8.5);
		context.getInput().holdKeyFor(options -> options.keyUse, 25);
		arrived(context, server, 7);

		// The empty hand, and the last button
		server.runCommand("clear @a");
		lookAt(context, server, board, WORLD.layers() - 1, 3.0);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(25);
		arrived(context, server, WORLD.layers() - 1);

		server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
		context.runOnClient(c -> PlayerOptions.choose(List.of(Option.TOGGLE_MINING), true));
		lookAt(context, server, board, 0, 4.0);
		context.getInput().pressKey(options -> options.keyAttack);
		context.waitTicks(25);
		check(context, !context.computeOnClient(c -> ToggleMining.isMining()), "A click on the board started mining");
		arrived(context, server, 0);
		context.runOnClient(c -> PlayerOptions.reset());

		lookAt(context, server, board, GRANITE, 11.0);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		check(context, onIsland(context), "The buttons work from too far away");

		lookAt(context, server, board, GRANITE, 5.0);
		server.runCommand("execute in rex:natura run fill %d %d %d %d %d %d minecraft:glass".formatted(
				board.getX() - 3, board.getY(), board.getZ() + 3, board.getX() + 3, board.getY() + 4, board.getZ() + 3));
		context.waitTicks(3);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		check(context, onIsland(context), "The buttons work through a wall");
		server.runCommand("execute in rex:natura run fill %d %d %d %d %d %d minecraft:air".formatted(
				board.getX() - 3, board.getY(), board.getZ() + 3, board.getX() + 3, board.getY() + 4, board.getZ() + 3));

		lookAt(context, server, board, GRANITE, 5.0);
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		context.getInput().releaseKey(options -> options.keyShift);
		check(context, onIsland(context), "The buttons work while sneaking");
		context.waitTicks(5);

		// After a reset, the wide button leads back
		lookAt(context, server, board, GRANITE, 5.0);
		context.getInput().pressKey(options -> options.keyAttack);
		context.waitTicks(25);
		BlockPos before = context.computeOnClient(c -> c.player.blockPosition());
		server.runCommand("execute in rex:natura run mine reset natura");
		context.waitFor(c -> c.player.getY() > WORLD.blueprint().layerTop(), 600);
		context.waitTicks(100);
		lookAt(context, server, board, TeleportBoard.BACK, 6.0);
		context.waitTicks(20);
		context.takeScreenshot("board_can_go_back");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(25);
		BlockPos after = context.computeOnClient(c -> c.player.blockPosition());
		check(context, after.closerThan(before, 2.0), "The way back led to " + after + " instead of " + before);
	}

	private static boolean onIsland(ClientGameTestContext context) {
		return context.computeOnClient(c -> c.player.getY() > WORLD.blueprint().layerTop());
	}

	private static void arrived(ClientGameTestContext context, TestServerContext server, int layer) {
		BlockPos feet = context.computeOnClient(c -> c.player.blockPosition());
		check(context, !onIsland(context) && WORLD.blueprint().layer(feet.getY()) == layer, "The button for layer " + layer + " led to " + feet);
		int air = server.computeOnServer(minecraft -> {
			int open = 0;

			for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-3, -2, -3), feet.offset(3, 4, 3))) {
				open += minecraft.getLevel(WORLD.level).getBlockState(pos).isAir() ? 1 : 0;
			}

			return open;
		});
		check(context, air == 27, "The room has " + air + " blocks of air");
	}

	private static void lookAt(ClientGameTestContext context, TestServerContext server, BlockPos board, int target, double distance) {
		TeleportBoard.Button button = TeleportBoard.buttons(WORLD.layers()).stream().filter(any -> any.target() == target).findFirst().orElseThrow();
		stand(context, server, board, 0.0, distance, (button.x0() + button.x1()) / 2.0, (button.y0() + button.y1()) / 2.0);
	}

	/** Puts the player in front of the board, which looks south. */
	private static void stand(ClientGameTestContext context, TestServerContext server, BlockPos board, double x, double distance, double lookX, double lookY) {
		Vec3 middle = Vec3.atBottomCenterOf(board);
		server.runCommand("execute in rex:natura run tp @a %f %f %f facing %f %f %f".formatted(middle.x + x, middle.y, middle.z + distance,
				middle.x + lookX, middle.y + lookY, middle.z + TeleportBoard.SCREEN_FRONT));
		context.waitTicks(3);
		// Where the eyes are, and not the feet
		context.runOnClient((Minecraft c) -> {
			Vec3 eye = c.player.getEyePosition();
			Vec3 to = middle.add(lookX, lookY, TeleportBoard.SCREEN_FRONT).subtract(eye);
			c.player.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
			c.player.setXRot((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
		});
		context.waitTicks(20);
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("board_failed");
			throw new AssertionError(problem);
		}
	}
}
