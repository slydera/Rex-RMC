package io.github.slydera.rex.test;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.OwnedWares;
import io.github.slydera.rex.client.ChargeCircle;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.options.OptionsScreen;
import io.github.slydera.rex.client.options.PlayerOptions;
import io.github.slydera.rex.client.pickaxes.PickaxesScreen;
import io.github.slydera.rex.client.smith.PinnedRecipe;
import io.github.slydera.rex.client.smith.RecipeScreen;
import io.github.slydera.rex.client.smith.WelcomeScreen;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.Smith;
import io.github.slydera.rex.smith.WareRecipe;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.core.BlockPos;
import net.minecraft.locale.Language;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Walks into the smithy, pins the recipe, brings the materials and has the pickaxe made, with screenshots to look at by eye. */
public class SmithMenuClientGameTest implements FabricClientGameTest {
	private static final WareRecipe RECIPE = WareRecipe.of(Pickaxe.STONE_RAVAGER);
	private static final String OUTSIDE = "-48.5 67 56.5 180 5";
	private static final String DOORWAY = "-48.5 67 52.5 180 5";
	private static final String INSIDE = "-48.5 67 49.5 180 5";
	/** An open place on the island, too far to forge. */
	private static final String FAR = "0.5 65 104.5 180 0";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		for (Smith.Answer answer : Smith.Answer.values()) {
			check(context, Language.getInstance().has("gui.rex.smith.craft." + answer.id), "No text for " + answer);
		}

		TestWorldSave save;

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			context.getInput().resizeWindow(1920, 1080);
			scale(context, 3);
			server.runCommand("gamemode survival @a");
			server.runCommand("mine unlock @a");
			server.runCommand("execute as @a run mine join natura");
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == MineWorld.NATURA && c.gui.screen() == null, 1200);
			context.waitTicks(20);
			teleport(context, server, OUTSIDE);
			context.waitTicks(40);
			singleplayer.getConnection().waitForChunksRender();
			context.waitTicks(30);

			// A stranger comes in
			check(context, !isOpen(context, WelcomeScreen.class), "The welcome opened outside");
			walkIn(context, server);
			check(context, isOpen(context, WelcomeScreen.class), "The welcome did not open");
			check(context, !button(context, "Recipes").active, "Strangers can look at the recipes");
			context.waitTicks(15);
			sizes(context, "smith_welcome_stranger");
			context.setScreen(() -> null);
			press(context, InputConstants.KEY_J);
			check(context, !isOpen(context, RecipeScreen.class), "Strangers get the recipes with the key");
			context.takeScreenshot("smith_stranger_hint");

			// Once for each visit
			context.waitTicks(10);
			check(context, context.computeOnClient(c -> c.gui.screen() == null), "The welcome opened again");
			walkOut(context, server);
			context.runOnClient(c -> PlayerOptions.choose(List.of(Option.SMITH_WELCOME), false));
			walkIn(context, server);
			check(context, context.computeOnClient(c -> c.gui.screen() == null), "The welcome opened although it is turned off");
			context.runOnClient(c -> PlayerOptions.choose(List.of(Option.SMITH_WELCOME), true));
			walkOut(context, server);

			// Somebody who has met the blacksmith
			onServer(server, player -> Smith.meet(player, Shop.SMITH));
			walkIn(context, server);
			context.waitTicks(15);
			context.takeScreenshot("smith_welcome_met");
			hover(context, "Recipes");
			context.takeScreenshot("smith_welcome_hover");
			click(context, "Recipes");
			check(context, isOpen(context, RecipeScreen.class), "The button did not open the recipes");
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(20);
			sizes(context, "smith_recipe_nothing");
			check(context, !button(context, "CRAFT").active, "One can craft with nothing");

			// Pinned with a click, one material taken off and put back
			click(context, "Pin to screen");
			check(context, pinned(context, server).isPinned(RECIPE), "The recipe was not pinned");
			click(context, "Chalcedony");
			check(context, !pinned(context, server).shows(RECIPE, material("chalcedony")), "The material is still pinned");
			click(context, "Chalcedony");
			check(context, pinned(context, server).shows(RECIPE, material("chalcedony")), "The material did not come back");
			double[] row = hover(context, "Yvonite");
			context.takeScreenshot("smith_recipe_hover");
			context.getInput().setCursorPos(row[0] + row[2] / 2 - 15, row[1]);
			context.waitTicks(2);
			context.takeScreenshot("smith_recipe_tooltip");
			click(context, "Unpin");
			check(context, !pinned(context, server).isPinned(RECIPE), "The recipe is still pinned");
			// From nothing, a click on one material shows only that one
			click(context, "Copper");
			check(context, pinned(context, server).isPinned(RECIPE) && RECIPE.materials().stream().filter(one -> pinned(context, server).shows(RECIPE, one)).toList().equals(List.of(material("copper"))), "Not only copper is pinned");
			context.setScreen(() -> null);
			context.waitTicks(5);
			context.takeScreenshot("smith_panel_one");
			press(context, InputConstants.KEY_J);
			click(context, "Copper");
			check(context, !pinned(context, server).isPinned(RECIPE), "An empty recipe is still pinned");
			click(context, "Pin to screen");
			context.setScreen(() -> null);

			// In the world, grey and then partly green
			teleport(context, server, FAR);
			context.waitTicks(20);
			singleplayer.getConnection().waitForChunksRender();
			sizes(context, "smith_panel_grey");
			pages(context, server);
			keys(context);
			give(server, Items.STONE, 9_480);
			give(server, Items.SMOOTH_BASALT, 10_000);
			give(server, material("druzurite").items().getFirst(), 65);
			give(server, material("copper").items().getFirst(), 212);
			context.waitTicks(3);
			context.takeScreenshot("smith_panel_glow");
			context.waitTicks(60);
			press(context, InputConstants.KEY_RIGHT);
			give(server, material("yvonite").items().getFirst(), 5);
			context.waitTicks(3);
			context.takeScreenshot("smith_panel_glow_one");
			context.waitTicks(60);
			sizes(context, "smith_panel_partly");
			press(context, InputConstants.KEY_J);
			context.waitTicks(20);
			sizes(context, "smith_recipe_some");
			click(context, "Quartz");
			click(context, "Copper");
			click(context, "Petrified");
			context.setScreen(() -> null);
			context.waitTicks(5);
			context.takeScreenshot("smith_panel_unpinned");
			shows(context, "chalcedony", "yvonite", "druzurite", "basalt");
			press(context, InputConstants.KEY_RIGHT);
			shows(context, "chrysoberyl", "stone");

			// With everything else that can be at the right
			server.runCommand("effect give @a minecraft:haste 1000 1");
			server.runCommand("effect give @a minecraft:night_vision 1000 0");
			server.runCommand("effect give @a minecraft:slowness 1000 0");
			context.waitTicks(10);
			apart(context, "effects");
			context.takeScreenshot("smith_panel_effects");
			press(context, InputConstants.KEY_J);
			click(context, "Quartz");
			click(context, "Copper");
			click(context, "Petrified");
			context.setScreen(() -> null);
			server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
			context.getInput().pressKey(options -> options.keyHotbarSlots[0]);
			context.waitTicks(30);
			check(context, context.computeOnClient(c -> ChargeCircle.bounds() != null), "There is no charge circle");
			sizes(context, "smith_panel_circle");
			server.runCommand("scoreboard objectives add test dummy \"Ores mined\"");
			server.runCommand("scoreboard objectives setdisplay sidebar test");

			for (int i = 1; i <= 4; i++) {
				server.runCommand("scoreboard players set Player%d test %d".formatted(i, i * 100));
			}

			context.waitTicks(10);
			sizes(context, "smith_panel_sidebar");
			server.runCommand("scoreboard objectives remove test");
			server.runCommand("effect clear @a");
			server.runCommand("clear @a");
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(5);
			context.takeScreenshot("smith_panel_inventory");
			context.setScreen(() -> null);

			// Not over the debug screen, and not without the HUD
			context.runOnClient(c -> c.debugEntries.setOverlayVisible(true));
			context.waitTicks(3);
			check(context, bounds(context) == null, "The panel is over the debug screen");
			context.runOnClient(c -> c.debugEntries.setOverlayVisible(false));
			context.waitTicks(3);
			check(context, bounds(context) != null, "The panel did not come back");

			// Everything is there, but the blacksmith is not
			onServer(server, player -> Smith.giveMaterials(player, RECIPE.ware()));
			context.waitTicks(4);
			context.takeScreenshot("smith_panel_complete_glow");
			context.waitTicks(60);
			sizes(context, "smith_panel_complete");
			press(context, InputConstants.KEY_J);
			context.waitTicks(20);
			check(context, !button(context, "CRAFT").active, "One can craft far away");
			context.takeScreenshot("smith_recipe_far");
			context.setScreen(() -> null);
			save = singleplayer.getWorldSave();
		}

		try (TestSingleplayerContext singleplayer = save.open()) {
			TestServerContext server = singleplayer.getServer();
			context.waitTicks(20);
			check(context, pinned(context, server).isPinned(RECIPE) && pinned(context, server).hasMet(Shop.SMITH), "The pin did not survive");
			check(context, bounds(context) != null, "The panel did not survive");

			// Back to the blacksmith, and a click on the button
			teleport(context, server, OUTSIDE);
			context.waitTicks(60);
			singleplayer.getConnection().waitForChunksRender();
			walkIn(context, server);
			context.waitTicks(15);
			context.takeScreenshot("smith_welcome_ready");
			click(context, "Recipes");
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(20);
			check(context, button(context, "CRAFT").active, "One can't craft with everything there");
			sizes(context, "smith_recipe_ready");
			click(context, "CRAFT");
			context.waitTicks(5);
			check(context, context.computeOnClient(c -> OwnedWares.has(c.player, RECIPE.ware())), "The pickaxe was not made");
			check(context, server.computeOnServer(s -> RECIPE.materials().stream().allMatch(one -> one.items().stream().allMatch(item -> Backpack.get(s.getPlayerList().getPlayers().getFirst()).count(item) == 0))), "Materials are left");
			check(context, !pinned(context, server).isPinned(RECIPE), "The recipe is still pinned");
			context.setScreen(() -> null);
			press(context, InputConstants.KEY_J);
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(20);
			sizes(context, "smith_recipe_owned");
			check(context, bounds(context) == null, "The panel is still there");

			// More pickaxes than fit
			context.setScreen(() -> new RecipeScreen(Collections.nCopies(12, RECIPE)));
			context.waitTicks(20);
			sizes(context, "smith_recipe_many");
			context.setScreen(() -> null);

			// And into the hand
			press(context, InputConstants.KEY_J);
			press(context, InputConstants.KEY_P);
			check(context, isOpen(context, PickaxesScreen.class), "P did not open the pickaxes");
			click(context, "Stone Ravager");
			context.waitTicks(15);
			context.takeScreenshot("smith_pickaxes");
			click(context, "EQUIP PICKAXE");
			context.waitTicks(5);
			check(context, context.computeOnClient(c -> c.player.getMainHandItem().is(RECIPE.ware().item())), "The pickaxe can't be equipped");
			context.setScreen(() -> null);
			scale(context, 0);
			context.getInput().resizeWindow(1280, 720);
		}
	}

	/** In steps, as somebody who is teleported into the room is not welcomed. */
	private static void walkIn(ClientGameTestContext context, TestServerContext server) {
		teleport(context, server, DOORWAY);
		teleport(context, server, INSIDE);
	}

	private static void walkOut(ClientGameTestContext context, TestServerContext server) {
		context.setScreen(() -> null);
		teleport(context, server, DOORWAY);
		teleport(context, server, OUTSIDE);
	}

	private static void teleport(ClientGameTestContext context, TestServerContext server, String where) {
		server.runCommand("execute in rex:natura run tp @a " + where);
		context.waitTicks(4);
	}

	private static void give(TestServerContext server, Item item, int amount) {
		onServer(server, player -> Backpack.get(player).add(item, amount));
	}

	private static void onServer(TestServerContext server, Consumer<ServerPlayer> action) {
		server.runOnServer(s -> action.accept(s.getPlayerList().getPlayers().getFirst()));
	}

	private static WareRecipe.Material material(String id) {
		return RECIPE.materials().stream().filter(one -> one.id().equals(id)).findFirst().orElseThrow();
	}

	/** What the server and the player's game both have. */
	private static Smith.State pinned(ClientGameTestContext context, TestServerContext server) {
		Smith.State state = server.computeOnServer(s -> Smith.state(s.getPlayerList().getPlayers().getFirst()));
		check(context, state.equals(context.computeOnClient(c -> Smith.state(c.player))), "Server and client don't agree");
		return state;
	}

	/** One page for each layer of the mine. The key turns them, and so do the buttons and the way down. */
	private static void pages(ClientGameTestContext context, TestServerContext server) {
		String[] stone = {"petrified_wood", "chrysoberyl", "quartz", "copper", "stone"};
		String[] basalt = {"chalcedony", "yvonite", "druzurite", "quartz", "copper", "basalt"};
		shows(context, stone);
		ScreenRectangle panel = bounds(context);
		press(context, InputConstants.KEY_RIGHT);
		shows(context, basalt);
		check(context, panel.equals(bounds(context)), "The panel is at " + bounds(context) + " and was at " + panel);
		context.waitTicks(10);
		sizes(context, "smith_panel_grey_second");
		press(context, InputConstants.KEY_LEFT);
		shows(context, stone);

		context.getInput().pressKey(options -> options.keyChat);
		context.waitTicks(3);
		context.takeScreenshot("smith_panel_pages_chat");
		press(context, InputConstants.KEY_RIGHT);
		shows(context, stone);
		panel = bounds(context);
		clickAt(context, panel.right() - panel.width() / 4, panel.bottom() - 7);
		shows(context, basalt);
		clickAt(context, panel.left() + panel.width() / 4, panel.bottom() - 7);
		shows(context, stone);
		context.setScreen(() -> null);

		// A page that the player chose stays until they get to another layer
		int top = MineWorld.NATURA.blueprint().layerTop();
		int second = top - MineWorld.NATURA.blueprint().layerHeight();
		inTheRock(context, server, second - 20);
		shows(context, basalt);
		context.takeScreenshot("smith_panel_in_basalt");
		press(context, InputConstants.KEY_RIGHT);
		shows(context, stone);
		inTheRock(context, server, second - 30);
		shows(context, stone);
		inTheRock(context, server, top - 20);
		shows(context, stone);
		inTheRock(context, server, second - 20);
		shows(context, basalt);
		inTheRock(context, server, top - 20);
		shows(context, stone);
		teleport(context, server, FAR);
		context.waitTicks(20);
		shows(context, stone);
	}

	/** Both keys can be chosen in the settings, and are back to the arrows after a reset. */
	private static void keys(ClientGameTestContext context) {
		press(context, InputConstants.KEY_B);
		check(context, isOpen(context, OptionsScreen.class), "B did not open the settings");
		click(context, "Visuals");
		AbstractWidget row = button(context, "Pinned recipe");
		// Next to each other, left of the word and the switch
		int next = row.getRight() - 24 - 6 - 5 - 24 - 8;
		int y = row.getY() + 12;
		clickAt(context, next, y);
		context.takeScreenshot("smith_keys_choosing");
		press(context, InputConstants.KEY_K);
		clickAt(context, next - 18, y);
		press(context, InputConstants.KEY_G);
		context.takeScreenshot("smith_keys_chosen");
		check(context, context.computeOnClient(c -> Option.PINNED_RECIPE.isOn()), "A click on a key also moved the switch");
		check(context, boundTo(context, "G", "K"), "The keys were not changed");
		context.setScreen(() -> null);
		context.waitTicks(5);
		context.takeScreenshot("smith_panel_other_keys");
		List<String> first = context.computeOnClient(c -> PinnedRecipe.shown());
		press(context, InputConstants.KEY_RIGHT);
		shows(context, first.toArray(String[]::new));
		press(context, InputConstants.KEY_K);
		check(context, !first.equals(context.computeOnClient(c -> PinnedRecipe.shown())), "The new key does nothing");
		press(context, InputConstants.KEY_G);
		shows(context, first.toArray(String[]::new));

		press(context, InputConstants.KEY_B);
		hover(context, "Reset");
		// Again, as it asks whether one is sure
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		check(context, boundTo(context, "Left Arrow", "Right Arrow"), "The keys are not back to the arrows");
		context.getInput().setCursorPos(2, 2);
		context.waitTicks(3);
		context.takeScreenshot("smith_keys");
		context.setScreen(() -> null);
		context.waitTicks(3);
	}

	private static boolean boundTo(ClientGameTestContext context, String previous, String next) {
		return context.computeOnClient(c -> PinnedRecipe.PREVIOUS.getTranslatedKeyMessage().getString().equals(previous) && PinnedRecipe.NEXT.getTranslatedKeyMessage().getString().equals(next));
	}

	private static void inTheRock(ClientGameTestContext context, TestServerContext server, int y) {
		onServer(server, player -> {
			ServerLevel level = player.level();
			BlockPos feet = new BlockPos(108, y, 0);
			level.getChunk(feet);
			level.removeBlock(feet, false);
			level.removeBlock(feet.above(), false);
		});
		teleport(context, server, "108.5 %d 0.5 -90 0".formatted(y));
		context.waitTicks(15);
	}

	/** Checks what the panel lists, by the ids of the materials. */
	private static void shows(ClientGameTestContext context, String... materials) {
		List<String> shown = context.computeOnClient(c -> PinnedRecipe.shown());
		check(context, shown.equals(List.of(materials)), "The panel shows " + shown + " and not " + List.of(materials));
	}

	private static ScreenRectangle bounds(ClientGameTestContext context) {
		return context.computeOnClient(c -> PinnedRecipe.bounds());
	}

	private static void apart(ClientGameTestContext context, String name) {
		ScreenRectangle panel = bounds(context);
		check(context, panel != null, "There is no panel with " + name);
		context.runOnClient(c -> {
			int width = c.getWindow().getGuiScaledWidth();
			int height = c.getWindow().getGuiScaledHeight();
			ScreenRectangle circle = ChargeCircle.bounds();
			ScreenRectangle sidebar = ChargeCircle.sidebar(c, width, height);

			if (panel.left() < width / 2 || panel.top() < 0 || panel.bottom() > height || circle != null && circle.overlaps(panel) || sidebar != null && sidebar.overlaps(panel)) {
				throw new AssertionError("The panel " + panel + " is over something with " + name + ": " + circle + ", " + sidebar);
			}
		});
	}

	private static void scale(ClientGameTestContext context, int scale) {
		context.runOnClient(c -> c.options.guiScale().set(scale));
		context.waitTicks(3);
	}

	/** A picture in each size, from the smallest window that Minecraft allows for. */
	private static void sizes(ClientGameTestContext context, String name) {
		for (int scale = 2; scale <= 4; scale++) {
			scale(context, scale);
			// Away from everything that would light up
			context.getInput().setCursorPos(2, 2);
			context.waitTicks(8);
			context.takeScreenshot(name + "_scale_" + scale);

			if (bounds(context) != null) {
				apart(context, name + " at scale " + scale);
			}
		}

		context.getInput().resizeWindow(640, 480);
		scale(context, 2);
		context.getInput().setCursorPos(2, 2);
		context.waitTicks(8);
		context.takeScreenshot(name + "_small");
		context.getInput().resizeWindow(1920, 1080);
		scale(context, 3);
	}

	private static void press(ClientGameTestContext context, int key) {
		context.getInput().pressKey(key);
		context.waitTicks(3);
	}

	private static boolean isOpen(ClientGameTestContext context, Class<?> type) {
		return context.computeOnClient(c -> type.isInstance(c.gui.screen()));
	}

	/** Returns the middle of it and its width. */
	private static double[] hover(ClientGameTestContext context, String label) {
		double[] middle = context.computeOnClient(c -> {
			AbstractWidget widget = find(c.gui.screen().children(), label);
			double scale = c.getWindow().getGuiScale();
			return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale, widget.getWidth() * scale};
		});
		context.getInput().setCursorPos(middle[0], middle[1]);
		context.waitTicks(2);
		return middle;
	}

	private static void click(ClientGameTestContext context, String label) {
		hover(context, label);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
	}

	private static void clickAt(ClientGameTestContext context, double x, double y) {
		double scale = context.computeOnClient(c -> (double) c.getWindow().getGuiScale());
		context.getInput().setCursorPos(x * scale, y * scale);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}

	private static AbstractWidget button(ClientGameTestContext context, String label) {
		return context.computeOnClient(c -> find(c.gui.screen().children(), label));
	}

	/** The button whose text starts like this. */
	private static AbstractWidget find(Iterable<? extends GuiEventListener> all, String label) {
		AbstractWidget found = search(all, label);

		if (found == null) {
			throw new AssertionError("There is no button " + label);
		}

		return found;
	}

	private static AbstractWidget search(Iterable<? extends GuiEventListener> all, String label) {
		for (GuiEventListener one : all) {
			if (one instanceof ContainerEventHandler container) {
				AbstractWidget found = search(container.children(), label);

				if (found != null) {
					return found;
				}
			} else if (one instanceof AbstractWidget widget && (widget.getClass().getSimpleName().matches(".*(Button|Row)")) && widget.getMessage().getString().startsWith(label)) {
				return widget;
			}
		}

		return null;
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("smith_failed");
			throw new AssertionError(problem);
		}
	}
}
