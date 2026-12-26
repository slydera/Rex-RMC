package io.github.slydera.rex.test;

import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.client.AutoWalk;
import io.github.slydera.rex.client.ToggleMining;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.options.OptionsScreen;
import io.github.slydera.rex.client.options.PlayerOptions;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.PauseScreen;

/** Chooses a key for auto walk in the settings, walks with it, and walks and mines while the game is paused, alone and open to LAN. */
public class AutoWalkClientGameTest implements FabricClientGameTest {
	private static final int FLOOR = 100;
	/** Blocks in 2 seconds, for which walking without sprinting is too slow. */
	private static final double SPRINTED = 9.5;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamemode survival @a");
			server.runCommand("time set 6000");
			server.runCommand("forceload add -3 -8 3 100");
			context.waitTicks(40);
			server.runCommand("fill -3 %1$d -8 3 %1$d 100 minecraft:bedrock".formatted(FLOOR));
			server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
			server.runOnServer(minecraft -> RexSettings.setForEveryone(minecraft, Settings.ABILITY_RATE, 0.0));
			toStart(context, server);
			singleplayer.getConnection().waitForChunksRender();

			pressKey(context);
			check(context, !isWalking(context), "It walks although it is off");
			settings(context);

			pressKey(context);
			context.takeScreenshot("auto_walk_on");
			walks(context, "with the key");
			check(context, context.computeOnClient(c -> c.player.isSprinting()), "It doesn't sprint");
			pressKey(context);
			context.takeScreenshot("auto_walk_off");
			context.waitTicks(15);
			double stopped = z(context);
			context.waitTicks(10);
			check(context, Math.abs(z(context) - stopped) < 0.01, "It doesn't stop");

			// A single player world pauses only when nothing goes on by itself
			paused(context, server, "in a single player world");
			context.runOnClient(c -> c.pauseGame(false));
			context.waitTicks(5);
			check(context, context.computeOnClient(c -> c.isPaused()), "The game doesn't pause any more");
			context.setScreen(() -> null);

			server.runCommand("publish");
			context.waitTicks(5);
			paused(context, server, "in a world that is open to LAN");

			// In another window, with the pause menu turned off
			toStart(context, server);
			pressKey(context);
			context.runOnClient(c -> c.mouseHandler.releaseMouse());
			walks(context, "without the mouse");

			server.runCommand("tp @a 0.5 %d 60.5 0 0".formatted(FLOOR + 1));
			context.waitTicks(5);
			check(context, !isWalking(context), "It goes on after a teleport");
			context.runOnClient(c -> {
				c.mouseHandler.grabMouse();
				PlayerOptions.reset();
			});
		}
	}

	/** Through 12 blocks of stone, which only works if both go on. */
	private static void paused(ClientGameTestContext context, TestServerContext server, String where) {
		context.runOnClient(c -> PlayerOptions.choose(List.of(Option.TOGGLE_MINING), true));
		server.runCommand("fill -3 %d 6 3 %d 17 minecraft:stone".formatted(FLOOR + 1, FLOOR + 4));
		toStart(context, server);
		pressKey(context);
		context.getInput().pressKey(options -> options.keyAttack);
		context.runOnClient(c -> c.pauseGame(false));
		context.waitTicks(5);
		check(context, context.computeOnClient(c -> c.gui.screen() instanceof PauseScreen), "There is no pause menu " + where);
		context.takeScreenshot("auto_walk_paused");
		context.waitTicks(200);
		check(context, isWalking(context) && context.computeOnClient(c -> ToggleMining.isMining()), "Something stopped " + where);
		double there = server.computeOnServer(minecraft -> minecraft.getPlayerList().getPlayers().getFirst().getZ());
		check(context, there > 18, "Paused " + where + ", the player only came to " + there);
		context.setScreen(() -> null);
		context.waitTicks(3);
		check(context, isWalking(context) && context.computeOnClient(c -> ToggleMining.isMining()), "Closing the menu stopped it " + where);
		context.getInput().pressKey(options -> options.keyAttack);
		pressKey(context);
		check(context, !isWalking(context) && !context.computeOnClient(c -> ToggleMining.isMining()), "It can't be stopped " + where);
	}

	private static void settings(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_B);
		context.waitFor(c -> c.gui.screen() instanceof OptionsScreen);
		context.waitTicks(3);
		click(context, 38, 28 + Option.Page.MINING.ordinal() * 19 + 8);
		int row = 46 + 25 + 12;
		// The key is left of the word and the switch
		int key = context.computeOnClient(c -> Math.clamp(c.getWindow().getGuiScaledWidth() - 16, 304, 400)) - 6 - 24 - 6 - 5 - 24 - 6;
		click(context, key, row);
		context.takeScreenshot("auto_walk_choosing");
		context.getInput().pressKey(InputConstants.KEY_B);
		context.waitTicks(2);
		check(context, context.computeOnClient(c -> c.gui.screen() instanceof OptionsScreen && AutoWalk.KEY.getTranslatedKeyMessage().getString().equals("B")), "B is not the key now");
		check(context, !context.computeOnClient(c -> Option.AUTO_WALK.isOn()), "A click on the key also moved the switch");
		click(context, key, row);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		check(context, context.computeOnClient(c -> c.gui.screen() instanceof OptionsScreen && AutoWalk.KEY.getTranslatedKeyMessage().getString().equals("B")), "Escape did not keep the key");
		click(context, key, row);
		context.getInput().pressKey(InputConstants.KEY_G);
		context.waitTicks(2);
		check(context, context.computeOnClient(c -> AutoWalk.KEY.isDefault()), "G is not the key now");
		click(context, 120, row);
		context.waitTicks(3);
		context.takeScreenshot("auto_walk_settings");
		check(context, context.computeOnClient(c -> Option.AUTO_WALK.isOn()), "The switch did not move");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
	}

	private static void walks(ClientGameTestContext context, String how) {
		double before = z(context);
		context.waitTicks(40);
		check(context, z(context) - before > SPRINTED, "It walked " + (z(context) - before) + " blocks " + how);
	}

	private static void toStart(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("tp @a 0.5 %d 1.5 0 0".formatted(FLOOR + 1));
		context.waitTicks(20);
	}

	private static double z(ClientGameTestContext context) {
		return context.computeOnClient(c -> c.player.getZ());
	}

	private static boolean isWalking(ClientGameTestContext context) {
		return context.computeOnClient(c -> AutoWalk.isWalking());
	}

	private static void pressKey(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_G);
		context.waitTicks(3);
	}

	/** From the corner of the settings. */
	private static void click(ClientGameTestContext context, int x, int y) {
		double[] at = context.computeOnClient(c -> {
			int width = c.getWindow().getGuiScaledWidth();
			int height = c.getWindow().getGuiScaledHeight();
			double scale = c.getWindow().getGuiScale();
			return new double[] {((width - Math.clamp(width - 16, 304, 400)) / 2 + x + 0.5) * scale, ((height - Math.clamp(height - 16, 200, 240)) / 2 + y + 0.5) * scale};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("auto_walk_failed");
			throw new AssertionError(problem);
		}
	}
}
