package io.github.slydera.rex.test;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.OwnedPickaxes;
import io.github.slydera.rex.client.pickaxes.PickaxesKey;
import io.github.slydera.rex.client.pickaxes.PickaxesScreen;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.locale.Language;
import net.minecraft.server.MinecraftServer;

/** Opens the pickaxes menu with its key, before and after the player owns a pickaxe, and takes screenshots to look at by eye. */
public class PickaxesClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		for (Pickaxe pickaxe : Pickaxe.values()) {
			for (String text : new String[] {"about", "get"}) {
				check(context, Language.getInstance().has("pickaxe.rex." + pickaxe.id + "." + text), "No text " + text + " for " + pickaxe);
			}
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamemode survival @a");
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(20);
			singleplayer.getConnection().waitForChunksRender();
			press(context, InputConstants.KEY_P);
			check(context, isOpen(context), "P did not open the menu");
			check(context, !owns(context), "The pickaxe is owned too early");
			context.waitTicks(20);
			context.takeScreenshot("pickaxes_not_owned");

			// The open menu notices when the player gets one
			server.runCommand("give @a rex:prism_of_chaos");
			context.waitTicks(15);
			check(context, owns(context), "The pickaxe is not owned");
			context.takeScreenshot("pickaxes_owned");
			untranslated(context);

			// Further down, and turned by hand
			double[] info = middle(context, "PickaxeInfo");
			context.getInput().setCursorPos(info[0], info[1]);
			context.waitTick();

			for (int i = 1; i <= 3; i++) {
				context.getInput().scroll(-8.0);
				context.waitTicks(8);
				context.takeScreenshot("pickaxes_abilities_" + i);
			}

			double[] stage = middle(context, "PickaxeStage");
			context.getInput().setCursorPos(stage[0], stage[1]);
			context.waitTick();
			context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTick();
			context.getInput().setCursorPos(stage[0] + 60, stage[1] + 60);
			context.waitTick();
			context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.getInput().scroll(3.0);
			context.waitTicks(2);
			context.takeScreenshot("pickaxes_turned");

			// A click on the pickaxe shows it off again
			double[] row = middle(context, "PickaxeRow");
			context.getInput().setCursorPos(row[0], row[1]);
			context.waitTick();
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(4);
			context.takeScreenshot("pickaxes_clicked");

			// What an operator changes shows at once
			server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(player -> {
				RexSettings.setFor(player, Settings.REFRACTION_CHANCE, 5.0);
				RexSettings.setFor(player, Settings.BURST_CHANCE, 0.0);
				RexSettings.setFor(player, Settings.PICKAXE_LUCK, 12.5);
			}));
			context.waitTicks(20);
			context.takeScreenshot("pickaxes_changed");
			press(context, InputConstants.KEY_P);
			check(context, !isOpen(context), "P did not close the menu");

			// Owned for good, also without it and after dying
			server.runCommand("clear @a");
			server.runCommand("gamerule minecraft:immediate_respawn true");
			server.runCommand("kill @a");
			context.waitFor(c -> c.player != null && c.player.isAlive() && c.player.tickCount < 20 && c.gui.screen() == null);
			context.waitTicks(20);
			check(context, owns(context), "The pickaxe is no longer owned after dying");
			check(context, !context.computeOnClient(c -> OwnedPickaxes.carries(c.player, Pickaxe.PRISM_OF_CHAOS)), "The pickaxe is still there");

			// Letters in the chat are only letters
			context.getInput().pressKey(options -> options.keyChat);
			context.waitTicks(3);
			press(context, InputConstants.KEY_P);
			check(context, !isOpen(context), "P opened the menu from the chat");
			context.setScreen(() -> null);

			// In a world that is open to LAN, P would show Minecraft's list of players
			context.runOnClient(c -> c.getSingleplayerServer().publishServer(MinecraftServer.MultiplayerScope.LAN, false, 0));
			context.waitTicks(5);
			press(context, InputConstants.KEY_P);
			check(context, isOpen(context), "P did not open the menu in a world that is open to LAN");
			context.waitTicks(3);
			check(context, isOpen(context), "Something else opened over the menu");
			context.setScreen(() -> null);

			server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(player -> RexSettings.resetFor(player, setting -> true)));
			// The smallest window that Minecraft allows for, and large ones
			resized(context, 640, 480, 2);
			resized(context, 1920, 1080, 2);
			resized(context, 1920, 1080, 4);
			context.runOnClient(c -> c.options.guiScale().set(0));
			context.getInput().resizeWindow(1280, 720);
		}
	}

	private static void resized(ClientGameTestContext context, int width, int height, int scale) {
		context.getInput().resizeWindow(width, height);
		context.runOnClient(c -> c.options.guiScale().set(scale));
		context.waitTicks(3);
		press(context, InputConstants.KEY_P);
		context.waitTicks(20);
		context.takeScreenshot("pickaxes_" + width + "_scale_" + scale);
		context.setScreen(() -> null);
	}

	private static void press(ClientGameTestContext context, int key) {
		context.getInput().pressKey(key);
		context.waitTicks(3);
	}

	private static boolean owns(ClientGameTestContext context) {
		return context.computeOnClient(c -> OwnedPickaxes.has(c.player, Pickaxe.PRISM_OF_CHAOS));
	}

	private static boolean isOpen(ClientGameTestContext context) {
		return context.computeOnClient(c -> c.gui.screen() instanceof PickaxesScreen);
	}

	/** Every text of the menu has to be in the language file. */
	private static void untranslated(ClientGameTestContext context) {
		for (String key : new String[] {"chaotization", "refraction", "shotgun", "prism_beam", "burst", "pyramid"}) {
			check(context, Language.getInstance().has("ability.rex." + key) && Language.getInstance().has("ability.rex." + key + ".about"), "No text for " + key);
		}

		check(context, Language.getInstance().has(PickaxesKey.KEY.getName()), "The key has no name");
	}

	/** Of the first part of the menu of this class, in pixels of the window. */
	private static double[] middle(ClientGameTestContext context, String type) {
		return context.computeOnClient(c -> {
			AbstractWidget widget = find(c.gui.screen().children(), type);
			double scale = c.getWindow().getGuiScale();
			return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
		});
	}

	private static AbstractWidget find(Iterable<? extends GuiEventListener> all, String type) {
		for (GuiEventListener one : all) {
			if (one instanceof AbstractWidget widget && one.getClass().getSimpleName().equals(type)) {
				return widget;
			} else if (one instanceof ContainerEventHandler container) {
				AbstractWidget found = find(container.children(), type);

				if (found != null) {
					return found;
				}
			}
		}

		return null;
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("pickaxes_failed");
			throw new AssertionError(problem);
		}
	}
}
