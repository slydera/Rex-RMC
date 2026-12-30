package io.github.slydera.rex.test;

import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.client.index.OreIndexKey;
import io.github.slydera.rex.client.index.OreIndexScreen;
import io.github.slydera.rex.client.options.OptionsScreen;
import io.github.slydera.rex.client.options.PlayerOptions;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.Ores;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;

/** Opens the ore index with its key, looks at every ore, searches, and gives the menu another key, with screenshots to look at by eye. */
public class OreIndexClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			context.getInput().resizeWindow(1920, 1080);
			scale(context, 3);
			server.runCommand("gamemode survival @a");
			server.runCommand("give @a rex:chrysoberyl 3");
			server.runCommand("give @a rex:yvonite 5");
			context.waitTicks(20);
			context.runOnClient(c -> c.gui.toastManager().clear());

			press(context, InputConstants.KEY_M);
			check(context, isOpen(context), "M did not open the index");
			List<String> listed = listed(context);
			check(context, listed.size() == Ores.ALL.size() && new HashSet<>(listed).equals(Ores.ALL.stream().map(Ore::id).collect(Collectors.toSet())), "It lists " + listed.size() + " ores");
			context.takeScreenshot("index_list");
			press(context, InputConstants.KEY_M);
			check(context, !isOpen(context), "M did not close the index");
			press(context, InputConstants.KEY_M);

			// Down to the rarest ones
			int[] mythic = reveal(context, "aesthetium");
			context.getInput().setCursorPos(mythic[0] * 3.0, mythic[1] * 3.0);
			context.waitTicks(12);
			context.takeScreenshot("index_list_mythic");
			click(context, mythic);
			context.waitTicks(20);
			check(context, "aesthetium".equals(shown(context)), "The click opened " + shown(context));
			context.takeScreenshot("index_ore_aesthetium");
			press(context, InputConstants.KEY_ESCAPE);
			check(context, isOpen(context) && shown(context) == null, "Escape did not go back to the list");
			context.takeScreenshot("index_list_back");

			// What it is for: too few of one, enough of the other, and in many places
			for (String ore : List.of("chrysoberyl", "yvonite", "quartz", "copper", "cryotic", "magma")) {
				if (Ores.byId(ore) != null) {
					click(context, reveal(context, ore));
					context.waitTicks(20);
					check(context, ore.equals(shown(context)), "The click on " + ore + " opened " + shown(context));
					context.getInput().setCursorPos(0, 0);
					sizes(context, "index_ore_" + ore, ore.equals("quartz") || ore.equals("yvonite"));
					press(context, InputConstants.KEY_ESCAPE);
				}
			}

			// Through all of them
			click(context, reveal(context, listed.getFirst()));

			for (int i = 0; i < listed.size(); i++) {
				String now = shown(context);
				check(context, listed.get(i).equals(now), "Number " + i + " is " + now + " and not " + listed.get(i));
				context.getInput().pressKey(InputConstants.KEY_RIGHT);
				context.waitTick();
			}

			check(context, listed.getFirst().equals(shown(context)), "After the last ore comes " + shown(context));
			press(context, InputConstants.KEY_ESCAPE);
			sizes(context, "index_list", true);

			// By layer, and searching, where the key is only a letter
			click(context, button(context, "By rarity"));
			context.takeScreenshot("index_by_layer");
			reveal(context, "reflectix");
			context.takeScreenshot("index_by_cave");
			click(context, button(context, "By layer"));
			search(context, "stone ravager");
			check(context, new HashSet<>(listed(context)).equals(new HashSet<>(List.of("petrified_wood", "chalcedony", "chrysoberyl", "yvonite", "druzurite", "quartz", "copper"))), "The recipe has " + listed(context));
			context.takeScreenshot("index_search");
			press(context, InputConstants.KEY_M);
			check(context, isOpen(context), "Typing an M closed the index");
			search(context, "common");
			check(context, listed(context).stream().allMatch(ore -> Ores.byId(ore).tier().id.equals("common")), "Common ores are " + listed(context));
			search(context, "xyz");
			check(context, listed(context).isEmpty(), "Nonsense finds " + listed(context));
			context.takeScreenshot("index_nothing");
			press(context, InputConstants.KEY_ESCAPE);
			check(context, !isOpen(context), "Escape did not close the index");

			settings(context);
		}
	}

	/** Changes the key like a player does, with a click on it. */
	private static void settings(ClientGameTestContext context) {
		context.setScreen(OptionsScreen::new);
		context.waitTicks(3);
		int[] row = button(context, "Ore index, M");
		context.takeScreenshot("index_key");
		click(context, row);
		press(context, InputConstants.KEY_K);
		context.takeScreenshot("index_key_changed");
		check(context, context.computeOnClient(c -> OreIndexKey.KEY.saveString()).equals("key.keyboard.k"), "The key did not change");
		context.setScreen(() -> null);
		press(context, InputConstants.KEY_M);
		check(context, !isOpen(context), "M still opens the index");
		press(context, InputConstants.KEY_K);
		check(context, isOpen(context), "The new key does not open the index");
		press(context, InputConstants.KEY_K);
		check(context, !isOpen(context), "The new key does not close the index");
		context.runOnClient(c -> PlayerOptions.reset());
		press(context, InputConstants.KEY_M);
		check(context, isOpen(context), "Reset did not bring M back");
		context.setScreen(() -> null);
	}

	private static void search(ClientGameTestContext context, String query) {
		context.runOnClient(c -> {
			EditBox box = (EditBox) c.gui.screen().children().stream().filter(EditBox.class::isInstance).findFirst().orElseThrow();
			c.gui.screen().setFocused(box);
			box.setValue(query);
		});
		context.waitTicks(3);
	}

	/** In every size that the window can have. */
	private static void sizes(ClientGameTestContext context, String name, boolean all) {
		context.takeScreenshot(name);

		if (!all) {
			return;
		}

		context.getInput().resizeWindow(640, 480);
		scale(context, 2);
		context.takeScreenshot(name + "_smallest");
		context.getInput().resizeWindow(1920, 1080);

		for (int size : new int[] {2, 4}) {
			scale(context, size);
			context.takeScreenshot(name + "_scale_" + size);
		}

		scale(context, 3);
	}

	private static void scale(ClientGameTestContext context, int scale) {
		context.runOnClient(c -> c.options.guiScale().set(scale));
		context.waitTicks(5);
	}

	private static boolean isOpen(ClientGameTestContext context) {
		return context.computeOnClient(c -> c.gui.screen() instanceof OreIndexScreen);
	}

	private static String shown(ClientGameTestContext context) {
		return context.computeOnClient(c -> ((OreIndexScreen) c.gui.screen()).shown());
	}

	private static List<String> listed(ClientGameTestContext context) {
		return context.computeOnClient(c -> ((OreIndexScreen) c.gui.screen()).listed());
	}

	private static int[] reveal(ClientGameTestContext context, String ore) {
		int[] middle = context.computeOnClient(c -> ((OreIndexScreen) c.gui.screen()).reveal(ore));
		context.waitTicks(3);
		return middle;
	}

	/** The middle of the button or line with this name. */
	private static int[] button(ClientGameTestContext context, String name) {
		return context.computeOnClient(c -> {
			AbstractWidget button = find(c.gui.screen().children(), name);

			if (button == null) {
				throw new AssertionError("There is no " + name);
			}

			return new int[] {button.getX() + button.getWidth() / 2, button.getY() + button.getHeight() / 2};
		});
	}

	private static AbstractWidget find(Iterable<? extends GuiEventListener> all, String name) {
		for (var listener : all) {
			if (listener instanceof AbstractWidget widget && widget.getMessage().getString().equals(name)) {
				return widget;
			}

			if (listener instanceof ContainerEventHandler container) {
				AbstractWidget inside = find(container.children(), name);

				if (inside != null) {
					return inside;
				}
			}
		}

		return null;
	}

	private static void click(ClientGameTestContext context, int[] at) {
		double scale = context.computeOnClient(c -> (double) c.getWindow().getGuiScale());
		context.getInput().setCursorPos((at[0] + 0.5) * scale, (at[1] + 0.5) * scale);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}

	private static void press(ClientGameTestContext context, int key) {
		context.getInput().pressKey(key);
		context.waitTicks(3);
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("index_failed");
			throw new AssertionError(problem);
		}
	}
}
