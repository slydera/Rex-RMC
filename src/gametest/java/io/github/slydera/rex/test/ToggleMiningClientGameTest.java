package io.github.slydera.rex.test;

import com.mojang.blaze3d.platform.InputConstants;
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
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

/** Turns on toggle mining in the settings, then mines with single clicks and looks for everything that has to stop it. */
public class ToggleMiningClientGameTest implements FabricClientGameTest {
	private static final int FLOOR = 100;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamemode survival @a");
			server.runCommand("time set 6000");
			server.runCommand("fill -8 %1$d -8 8 %1$d 24 minecraft:bedrock".formatted(FLOOR));
			server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
			server.runCommand("item replace entity @a hotbar.1 with minecraft:diamond_pickaxe");
			server.runCommand("item replace entity @a hotbar.2 with minecraft:diamond_sword");
			// Only what the player mines counts here
			server.runOnServer(minecraft -> {
				RexSettings.setForEveryone(minecraft, Settings.ABILITY_RATE, 0.0);
				RexSettings.setForEveryone(minecraft, Settings.TUNNEL, 0.0);
			});
			newWall(context, server);
			singleplayer.getConnection().waitForChunksRender();

			check(context, !context.computeOnClient(c -> Option.TOGGLE_MINING.isOn()), "It is on before anyone chose it");
			click(context);
			context.waitTicks(20);
			check(context, mined(server) == 1, "Without it a click mined " + mined(server));

			context.getInput().pressKey(InputConstants.KEY_B);
			context.waitFor(c -> c.gui.screen() instanceof OptionsScreen);
			context.waitTicks(3);
			clickOnScreen(context, 38, 28 + Option.Page.MINING.ordinal() * 19 + 8);
			clickOnScreen(context, 120, 46 + 12);
			context.waitTicks(3);
			context.takeScreenshot("toggle_mining_settings");
			check(context, context.computeOnClient(c -> Option.TOGGLE_MINING.isOn()), "The switch did not move");
			context.getInput().pressKey(InputConstants.KEY_B);
			context.waitTicks(3);

			newWall(context, server);
			click(context);
			context.waitTicks(16);
			int mined = mined(server);
			check(context, mined >= 3, "One click mined only " + mined);
			context.takeScreenshot("toggle_mining");

			// Also when the button stays down for a moment
			context.getInput().holdKeyFor(options -> options.keyAttack, 12);
			context.waitTicks(10);
			check(context, mined(server) <= mined + 1, "It mined " + mined + ", and " + mined(server) + " after the click that stops");
			check(context, !isMining(context), "The second click did not stop it");

			// Blocks that take a while
			newWall(context, server);
			select(context, 1);
			click(context);
			context.waitTicks(40);
			check(context, mined(server) >= 2, "The diamond pickaxe mined " + mined(server));

			select(context, 2);
			check(context, !isMining(context), "It goes on with a sword");
			click(context);
			context.waitTicks(3);
			check(context, !isMining(context), "It starts with a sword");

			select(context, 0);
			start(context, server);
			context.getInput().pressKey(InputConstants.KEY_B);
			context.waitTicks(3);
			mined = mined(server);
			context.waitTicks(15);
			check(context, mined(server) >= mined + 2, "Behind a screen it mined " + (mined(server) - mined));
			context.getInput().pressKey(InputConstants.KEY_B);
			context.waitTicks(3);
			mined = mined(server);
			// Turned, as nothing is left in reach
			server.runCommand("tp @a 0.5 %d 1.5 12 0".formatted(FLOOR + 1));
			context.waitTicks(15);
			check(context, isMining(context) && mined(server) >= mined + 2, "After a screen it mined " + (mined(server) - mined));
			click(context);
			context.waitTicks(3);

			start(context, server);
			server.runCommand("tp @a 0.5 %d 20.5 180 0".formatted(FLOOR + 1));
			context.waitTicks(5);
			check(context, !isMining(context), "It goes on after a teleport");

			// Hitting a mob in between, one as tall as the player
			start(context, server);
			server.runCommand("summon minecraft:villager 0.5 %d 3 {NoAI:1b}".formatted(FLOOR + 1));
			context.waitTicks(10);
			click(context);
			context.waitTicks(5);
			check(context, isMining(context), "Hitting a mob stopped it");
			check(context, server.computeOnServer(minecraft -> minecraft.overworld().getEntitiesOfClass(LivingEntity.class, new AABB(new BlockPos(0, FLOOR + 1, 3)).inflate(3), mob -> mob.getHealth() < mob.getMaxHealth()).size()) == 1, "The mob was not hit");
			server.runCommand("kill @e[type=minecraft:villager]");

			context.runOnClient(c -> PlayerOptions.reset());
			context.waitTicks(3);
			check(context, !isMining(context) && !context.computeOnClient(c -> Option.TOGGLE_MINING.isOn()), "It goes on after it was turned off");
			newWall(context, server);
			context.getInput().holdKeyFor(options -> options.keyAttack, 16);
			context.waitTicks(3);
			check(context, mined(server) >= 3, "Holding the button mined only " + mined(server));
		}
	}

	private static void newWall(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("tp @a 0.5 %d 1.5 0 0".formatted(FLOOR + 1));
		server.runCommand("fill -3 %d 4 3 %d 14 minecraft:stone".formatted(FLOOR + 1, FLOOR + 5));
		context.waitTicks(20);
	}

	private static void start(ClientGameTestContext context, TestServerContext server) {
		newWall(context, server);
		click(context);
		context.waitTicks(3);
		check(context, isMining(context), "A click did not start it");
	}

	private static int mined(TestServerContext server) {
		return server.computeOnServer(minecraft -> {
			int mined = 0;

			for (BlockPos pos : BlockPos.betweenClosed(-3, FLOOR + 1, 4, 3, FLOOR + 5, 14)) {
				mined += minecraft.overworld().getBlockState(pos).isAir() ? 1 : 0;
			}

			return mined;
		});
	}

	private static boolean isMining(ClientGameTestContext context) {
		return context.computeOnClient(c -> ToggleMining.isMining());
	}

	private static void click(ClientGameTestContext context) {
		context.getInput().pressKey(options -> options.keyAttack);
	}

	private static void select(ClientGameTestContext context, int slot) {
		context.getInput().pressKey(options -> options.keyHotbarSlots[slot]);
		context.waitTicks(15);
	}

	/** From the corner of the settings. */
	private static void clickOnScreen(ClientGameTestContext context, int x, int y) {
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
			context.takeScreenshot("toggle_mining_failed");
			throw new AssertionError(problem);
		}
	}
}
