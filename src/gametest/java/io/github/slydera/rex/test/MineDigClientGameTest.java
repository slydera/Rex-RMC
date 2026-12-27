package io.github.slydera.rex.test;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.mine.NightVision;
import io.github.slydera.rex.mine.MineCapacity;
import io.github.slydera.rex.mine.MineWorld;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Digs out of the island with the Prism of Chaos, as a player would, and lets the mine reset. Logs how fast it fills. */
public class MineDigClientGameTest implements FabricClientGameTest {
	private static final MineWorld WORLD = MineWorld.NATURA;
	/** In the obsidian, near the outside of the island. */
	private static final BlockPos START = new BlockPos(105, -518, 0);
	private static final int ROUNDS = 6;
	private static final int ROUND_TICKS = 200;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("gamemode survival @a");
			server.runCommand("time set 3000");
			server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
			server.runCommand("mine unlock @a");
			server.runCommand("execute as @a run mine join natura");
			context.runOnClient(c -> {
				c.options.renderDistance().set(8);
				c.options.broadcastOptions();
			});
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == WORLD && c.gui.screen() == null, 1200);
			MineClientGameTest.waitForChunks(context, singleplayer.getConnection());
			context.takeScreenshot("dig_surface");
			blockNames(context, server);

			layers(context, server);
			server.runOnServer(minecraft -> {
				ServerLevel level = minecraft.getLevel(WORLD.level);
				level.getChunk(START);
				level.removeBlock(START, false);
				level.removeBlock(START.above(), false);
			});
			server.runCommand("execute in rex:natura run tp @a %d.5 %d %d.5 -90 0".formatted(START.getX(), START.getY(), START.getZ()));
			context.waitTicks(40);
			pressNightVision(context, true);
			dig(context, server);

			server.runOnServer(minecraft -> MineCapacity.setFilled(minecraft.getLevel(WORLD.level), WORLD, 0.94));
			context.waitTicks(30);
			context.takeScreenshot("dig_nearly_full");
			BlockPos dug = context.computeOnClient(c -> c.player.blockPosition());
			server.runCommand("gamemode spectator @a");
			server.runCommand("execute in rex:natura run tp @a %d %d %d facing %d %d %d".formatted(
					dug.getX() + 40, dug.getY() + 40, dug.getZ() + 70, dug.getX() - 30, dug.getY(), dug.getZ()));
			MineClientGameTest.waitForChunks(context, singleplayer.getConnection());
			context.takeScreenshot("dig_from_outside");
			server.runCommand("execute in rex:natura run tp @a %d %d %d".formatted(dug.getX(), dug.getY(), dug.getZ()));
			context.waitTicks(20);
			server.runCommand("gamemode survival @a");
			context.waitTicks(5);

			server.runOnServer(minecraft -> MineCapacity.setFilled(minecraft.getLevel(WORLD.level), WORLD, 1.0));
			int ticks = 0;
			long slowest = 0;
			context.waitTicks(4);
			context.takeScreenshot("dig_reset");

			while (server.computeOnServer(minecraft -> MineCapacity.isResetting(minecraft.getLevel(WORLD.level)))) {
				context.waitTick();
				slowest = Math.max(slowest, server.computeOnServer(minecraft -> minecraft.getTickTimesNanos()[Math.floorMod(minecraft.getTickCount() - 1, 100)]));

				if (ticks++ > 1200) {
					throw new AssertionError("The reset does not end");
				}
			}

			RexMod.LOGGER.info("[dig] The reset took {} more ticks, the slowest {} ms", ticks, slowest / 1_000_000L);
			Vec3 pos = context.computeOnClient(c -> c.player.position());
			check(pos.distanceTo(WORLD.spawn) < 3.0, "The player is at " + pos + " after the reset");
			check(server.computeOnServer(minecraft -> minecraft.getLevel(WORLD.level).getBlockState(START).is(Blocks.OBSIDIAN)), "The tunnel is still there");
			context.waitTicks(20);
			context.takeScreenshot("dig_after_reset");
			check(context.computeOnClient(c -> NightVision.isOn()), "The reset switched night vision off");
			context.runOnClient(c -> c.player.connection.sendCommand("mine leave"));
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == null && c.gui.screen() == null, 600);
			context.waitTicks(10);
			check(!context.computeOnClient(c -> NightVision.isOn()), "Night vision stayed on after leaving");
			context.runOnClient(c -> c.player.setXRot(60.0F));
			context.waitTicks(20);
			context.takeScreenshot("dig_left");
		}
	}

	/** The box with the block's name, also when the game's own texts are above the hotbar. */
	private static void blockNames(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(c -> c.player.setXRot(70.0F));
		context.waitTicks(60);
		context.takeScreenshot("dig_name");
		context.getInput().pressKey(options -> options.keyHotbarSlots[1]);
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyHotbarSlots[0]);
		context.waitTicks(10);
		context.takeScreenshot("dig_name_item");
		context.getInput().holdKeyFor(options -> options.keyAttack, 2);
		context.waitTicks(10);
		context.takeScreenshot("dig_name_message");
		context.runOnClient(c -> c.player.setXRot(0.0F));
		context.waitTicks(80);
		pressNightVision(context, true);
		context.takeScreenshot("dig_surface_night_vision");
		context.waitTicks(60);
		context.takeScreenshot("dig_surface_night_vision_later");
		pressNightVision(context, false);
	}

	private static void pressNightVision(ClientGameTestContext context, boolean on) {
		context.getInput().pressKey(InputConstants.KEY_N);
		context.waitTicks(5);
		check(context.computeOnClient(c -> NightVision.isOn()) == on, "Night vision is not " + (on ? "on" : "off"));
	}

	/** A small room on the border between each layer and the next. */
	private static void layers(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode spectator @a");

		for (int layer = 0; layer < WORLD.layers(); layer += 2) {
			int y = WORLD.blueprint().layerTop() - (layer + 1) * WORLD.blueprint().layerHeight() + 2;
			server.runOnServer(minecraft -> BlockPos.betweenClosed(-6, y - 3, -6, 6, y + 4, 6).forEach(pos -> minecraft.getLevel(WORLD.level).removeBlock(pos, false)));
			server.runCommand("execute in rex:natura run tp @a -4 %d -4 -45 10".formatted(y));
			context.waitTicks(30);
			context.takeScreenshot("dig_layer_" + (layer + 1));
			pressNightVision(context, true);
			context.takeScreenshot("dig_layer_" + (layer + 1) + "_night_vision");
			pressNightVision(context, false);
		}

		server.runCommand("gamemode survival @a");
	}

	/** Holds the mouse button, walks and looks around. */
	private static void dig(ClientGameTestContext context, TestServerContext server) {
		context.getInput().holdKey(options -> options.keyAttack);
		context.getInput().holdKey(options -> options.keyUp);

		for (int round = 0; round < ROUNDS; round++) {
			int before = mined(server);
			long start = System.nanoTime();
			long slowest = 0;

			for (int tick = 0; tick < ROUND_TICKS; tick++) {
				double time = round * ROUND_TICKS + tick;
				context.runOnClient(c -> {
					c.player.setYRot((float) (-90.0 + 45.0 * Math.sin(time * 0.11)));
					c.player.setXRot((float) (12.0 * Math.sin(time * 0.047)));
				});
				context.waitTick();
			}

			slowest = server.computeOnServer(minecraft -> {
				long most = 0;

				for (long nanos : minecraft.getTickTimesNanos()) {
					most = Math.max(most, nanos);
				}

				return most;
			});
			context.takeScreenshot("dig_" + round);
			RexMod.LOGGER.info("[dig] {} blocks in {} ticks and {} s at {}, the slowest of the last ticks {} ms", mined(server) - before, ROUND_TICKS,
					(System.nanoTime() - start) / 1_000_000_000L, context.computeOnClient(c -> c.player.blockPosition()), slowest / 1_000_000L);
			boolean outside = context.computeOnClient(c -> c.level.canSeeSky(c.player.blockPosition()));
			check(!outside, "The player dug out into the open");
		}

		context.getInput().releaseKey(options -> options.keyAttack);
		context.getInput().releaseKey(options -> options.keyUp);
		check(context.computeOnClient(c -> c.player.getX()) > 150.0, "The player did not get out of the island");
	}

	private static int mined(TestServerContext server) {
		return server.computeOnServer(minecraft -> (int) Math.round(MineCapacity.filled(minecraft.getLevel(WORLD.level), WORLD) * WORLD.capacity));
	}

	private static void check(boolean condition, String problem) {
		if (!condition) {
			throw new AssertionError(problem);
		}
	}
}
