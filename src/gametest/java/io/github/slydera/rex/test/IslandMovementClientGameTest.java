package io.github.slydera.rex.test;

import java.util.Map;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.mine.IslandMovement;
import io.github.slydera.rex.settings.PlayerChoices;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import io.github.slydera.rex.mine.MineWorld;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.world.phys.Vec3;

/** Runs and jumps with the real keys: on the island, into the mine and outside of the mine worlds. Logs how fast and high. */
public class IslandMovementClientGameTest implements FabricClientGameTest {
	private static final MineWorld WORLD = MineWorld.NATURA;
	/** Flat ground made for the test, high above the island and above the mine. */
	private static final int ISLAND_FLOOR = 200;
	private static final int MINE_FLOOR = 30;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamemode survival @a");
			server.runCommand("time set 3000");
			server.runCommand("fill -3 199 -3 3 199 60 minecraft:stone");
			double usualSpeed = run(context, server, "minecraft:overworld", ISLAND_FLOOR, false);
			double usualHeight = doubleJump(context, server, "minecraft:overworld", ISLAND_FLOOR);

			server.runCommand("mine unlock @a");
			server.runCommand("execute as @a run mine join natura");
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == WORLD && c.gui.screen() == null, 1200);
			MineClientGameTest.waitForChunks(context, singleplayer.getConnection());
			view(context);
			// Out of the crown of the World Tree
			server.runCommand("execute in rex:natura run fill -3 200 -3 3 212 60 minecraft:air");
			server.runCommand("execute in rex:natura run fill -3 199 -3 3 199 60 minecraft:stone");
			server.runCommand("execute in rex:natura run fill -3 30 -3 3 34 60 minecraft:air");
			server.runCommand("execute in rex:natura run fill -3 29 -3 3 29 60 minecraft:stone");
			double islandSpeed = run(context, server, "rex:natura", ISLAND_FLOOR, false);
			double islandJumping = run(context, server, "rex:natura", ISLAND_FLOOR, true);
			double islandHeight = doubleJump(context, server, "rex:natura", ISLAND_FLOOR);
			double mineSpeed = run(context, server, "rex:natura", MINE_FLOOR, false);
			double mineHeight = doubleJump(context, server, "rex:natura", MINE_FLOOR);
			server.runOnServer(minecraft -> {
				RexSettings.setFor(minecraft.getPlayerList().getPlayers().getFirst(), Settings.ISLAND_SPEED, 3.0);
				RexSettings.setFor(minecraft.getPlayerList().getPlayers().getFirst(), Settings.DOUBLE_JUMP, 0.0);
			});
			double changedSpeed = run(context, server, "rex:natura", ISLAND_FLOOR, false);
			double changedHeight = doubleJump(context, server, "rex:natura", ISLAND_FLOOR);
			check(Math.abs(changedSpeed / usualSpeed - 3.0) < 0.1, "The admin panel makes players " + changedSpeed / usualSpeed + " times as fast instead of 3");
			check(changedHeight < 1.3, "The admin panel can't turn the second jump off");
			server.runOnServer(minecraft -> RexSettings.resetFor(minecraft.getPlayerList().getPlayers().getFirst(), setting -> true));
			// The switches of /rex settings
			server.runOnServer(minecraft -> PlayerChoices.choose(minecraft.getPlayerList().getPlayers().getFirst(), Map.of(Settings.ISLAND_FAST.id, false, Settings.ISLAND_JUMPS.id, false)));
			double slowSpeed = run(context, server, "rex:natura", ISLAND_FLOOR, false);
			double lowHeight = doubleJump(context, server, "rex:natura", ISLAND_FLOOR);
			check(Math.abs(slowSpeed / usualSpeed - 1.0) < 0.05, "Players who turned the speed off are " + slowSpeed / usualSpeed + " times as fast");
			check(lowHeight < 1.3, "Players who turned the second jump off get " + lowHeight + " blocks high");
			server.runOnServer(minecraft -> PlayerChoices.choose(minecraft.getPlayerList().getPlayers().getFirst(), Map.of(Settings.ISLAND_FAST.id, true, Settings.ISLAND_JUMPS.id, true)));

			RexMod.LOGGER.info("[island] Blocks per second: {} usually, {} on the island, {} there while jumping, {} in the mine. Height of two jumps: {}, {}, {}",
					usualSpeed, islandSpeed, islandJumping, mineSpeed, usualHeight, islandHeight, mineHeight);

			check(Math.abs(islandSpeed / usualSpeed - 2.0) < 0.05, "The island is not twice as fast");
			check(islandJumping > islandSpeed, "Jumping slows players down");
			check(Math.abs(mineSpeed - usualSpeed) < 0.1, "Players are fast in the mine");
			check(usualHeight < 1.3 && mineHeight < 1.3, "Players can jump twice outside of the island");
			check(islandHeight > 4.0, "The second jump does nothing");

			walkIntoTheMine(context, server);
			boostAtTheSpawn(context, server);
		}
	}

	/** The speed on the island must not zoom the view out. */
	private static void view(ClientGameTestContext context) {
		context.waitTicks(10);
		check(context.computeOnClient(c -> IslandMovement.isFast(c.player)), "The player is not fast at the spawn");
		check(context.computeOnClient(c -> Math.abs(c.player.getFieldOfViewModifier(true, 1.0F) - 1.0F)) < 0.001F, "The view is stretched");
	}

	/** @return blocks per second */
	private static double run(ClientGameTestContext context, TestServerContext server, String dimension, int y, boolean jumping) {
		teleport(context, server, dimension, y);
		context.getInput().holdKey(options -> options.keySprint);
		context.getInput().holdKey(options -> options.keyUp);

		if (jumping) {
			context.getInput().holdKey(options -> options.keyJump);
		}

		context.waitTicks(20);
		Vec3 start = position(context);
		context.waitTicks(40);
		Vec3 end = position(context);
		context.getInput().releaseKey(options -> options.keyUp);
		context.getInput().releaseKey(options -> options.keySprint);

		if (jumping) {
			context.getInput().releaseKey(options -> options.keyJump);
		}

		return end.subtract(start).horizontalDistance() / 2.0;
	}

	/** Presses jump three times, as the third one must do nothing. @return how high the player got */
	private static double doubleJump(ClientGameTestContext context, TestServerContext server, String dimension, int y) {
		teleport(context, server, dimension, y);
		double highest = y;

		for (int press = 0; press < 3; press++) {
			context.getInput().holdKeyFor(options -> options.keyJump, 2);

			for (int tick = 0; tick < (press == 2 ? 20 : 3); tick++) {
				context.waitTick();
				highest = Math.max(highest, position(context).y);
			}
		}

		context.waitTicks(30);
		return highest - y;
	}

	/** From the island over the kerb: everything must be gone at the edge, also in the air. */
	private static void walkIntoTheMine(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("execute in rex:natura run tp @a 0.5 67 34.5 180 10");
		context.waitTicks(20);
		context.takeScreenshot("island_before_the_mine");
		context.getInput().holdKey(options -> options.keySprint);
		context.getInput().holdKey(options -> options.keyUp);
		context.waitFor(c -> c.player.getZ() < 25.0, 100);
		check(context.computeOnClient(c -> IslandMovement.isFast(c.player)), "The speed ended before the mine");
		context.waitFor(c -> c.player.getZ() < 18.6, 100);
		context.waitTicks(3);
		context.getInput().releaseKey(options -> options.keyUp);
		context.getInput().releaseKey(options -> options.keySprint);
		check(context.computeOnClient(c -> !IslandMovement.isFast(c.player)), "Still fast at the mine, at " + position(context));
		context.takeScreenshot("island_at_the_mine");
		context.waitTicks(20);
		double floor = position(context).y;
		context.getInput().holdKeyFor(options -> options.keyJump, 2);
		context.waitTicks(3);
		context.getInput().holdKeyFor(options -> options.keyJump, 2);
		context.waitTicks(4);
		check(position(context).y - floor < 1.3, "The second jump works at the mine");
	}

	/** For the picture: the puff under the player, seen from behind. */
	private static void boostAtTheSpawn(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("mine unlock @a");
		server.runCommand("execute as @a run mine join natura");
		// Until the welcome is gone
		context.waitTicks(120);
		context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.runOnClient(c -> c.player.setXRot(20.0F));
		context.getInput().holdKeyFor(options -> options.keyJump, 2);
		context.waitTicks(3);
		context.getInput().holdKeyFor(options -> options.keyJump, 2);
		context.waitTicks(1);
		context.takeScreenshot("island_double_jump");
		context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
	}

	private static void teleport(ClientGameTestContext context, TestServerContext server, String dimension, int y) {
		server.runCommand("execute in %s run tp @a 0.5 %d 0.5 0 0".formatted(dimension, y));
		context.waitTicks(20);
		check(Math.abs(position(context).y - y) < 0.01, "The player fell to " + position(context));
	}

	private static Vec3 position(ClientGameTestContext context) {
		return context.computeOnClient(c -> c.player.position());
	}

	private static void check(boolean condition, String problem) {
		if (!condition) {
			throw new AssertionError(problem);
		}
	}
}
