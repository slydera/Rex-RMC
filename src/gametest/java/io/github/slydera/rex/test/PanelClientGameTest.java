package io.github.slydera.rex.test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.Ability;
import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.PrismState;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.cave.CaveShape;
import io.github.slydera.rex.client.panel.AdminScreen;
import io.github.slydera.rex.client.panel.WarningScreen;
import io.github.slydera.rex.client.ui.StyledButton;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.PanelPayloads;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.Settings;
import io.github.slydera.rex.smith.PickaxeRecipe;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.locale.Language;
import net.minecraft.server.level.ServerPlayer;

/** Uses the admin panel with mouse and keyboard, checks that the server goes by it and takes screenshots to look at by eye. */
public class PanelClientGameTest implements FabricClientGameTest {
	private static final int FLOOR = 100;
	private static final String[] TABS = {"abilities", "ores", "caves", "mine", "tools"};
	/** The first setting that a search finds is below one heading. */
	private static final int FIRST_ROW = 16 + 11;
	/** The middle of the first pickaxe to choose. */
	private static final int CARD = 16 + 20;

	/** From there to the next one. */
	private static final int NEXT_CARD = 42;

	/** The panel on the screen. */
	private record Window(int left, int top, int right, int bottom) {
		int listTop() {
			return this.top + 46;
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		checkTexts();
		TestWorldSave save;
		Set<String> before;

		try (TestSingleplayerContext singleplayer = context.worldBuilder().adjustSettings(creator -> creator.setAllowCommands(true)).create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamemode survival @a");
			server.runCommand("time set 6000");
			server.runCommand("fill -16 %1$d -8 16 %1$d 24 minecraft:bedrock".formatted(FLOOR));
			server.runCommand("fill -16 %d 4 16 %d 24 minecraft:stone".formatted(FLOOR + 1, FLOOR + 10));
			server.runCommand("tp @a 0.5 %d 1.5 0 0".formatted(FLOOR + 1));
			server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
			context.waitTicks(20);
			singleplayer.getConnection().waitForChunksRender();
			context.runOnClient(c -> c.player.connection.sendCommand("rex panel"));
			context.waitFor(c -> c.gui.screen() instanceof WarningScreen);
			context.waitTicks(3);
			context.takeScreenshot("panel_warning_cheats_on");
			answer(context, true);
			context.waitFor(c -> c.gui.screen() instanceof AdminScreen);
			context.setScreen(() -> null);
			context.waitTicks(3);
			context.takeScreenshot("panel_chat");
			// Only the first time
			open(context);

			for (int i = 0; i < TABS.length; i++) {
				tab(context, i);
				context.takeScreenshot("panel_" + TABS[i]);
			}

			// A pickaxe has to be chosen before its abilities show
			tab(context, 0);
			Window window = window(context);
			click(context, window.left + 150, window.listTop() + CARD);
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(2);
			context.takeScreenshot("panel_pickaxe");
			// The headings open one at a time
			click(context, window.left + 150, window.listTop() + 22 + 8);
			click(context, window.left + 150, window.listTop() + 22 + 16 + 3 * 24 + 8);
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(2);
			context.takeScreenshot("panel_pickaxe_unfolded");
			// The first setting of the second section
			click(context, valueX(window), window.listTop() + 22 + 16 + FIRST_ROW);
			context.getInput().typeChars("8");
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(4);
			context.takeScreenshot("panel_pickaxe_changed");
			check(context, value(server, Settings.REFRACTION_CHANCE) == 8.0, "The unfolded setting did not change");
			click(context, window.left + 76 + 37, window.listTop() + 9);
			context.waitTicks(2);
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(2);
			context.takeScreenshot("panel_pickaxe_back");
			// Reset page of the pickaxe
			click(context, window.left + 150, window.listTop() + CARD);
			click(context, window.left + 38, window.bottom - 6 - 24);
			click(context, window.left + 38, window.bottom - 6 - 24);
			context.waitTicks(4);
			check(context, value(server, Settings.REFRACTION_CHANCE) == Settings.REFRACTION_CHANCE.normal, "Reset page did not reset the pickaxe");

			// The Stone Ravager has a page of its own, and what holds for all pickaxes is below both
			tab(context, 0);
			context.getInput().setCursorPos((window.left + 200) * scale(context), (window.bottom - 60) * scale(context));
			context.getInput().scroll(-20);
			context.waitTicks(2);
			context.takeScreenshot("panel_all_pickaxes");
			context.getInput().scroll(100);
			click(context, window.left + 150, window.listTop() + CARD + NEXT_CARD);
			context.waitTicks(2);
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(2);
			context.takeScreenshot("panel_ravager");
			click(context, valueX(window), window.listTop() + 22 + FIRST_ROW);
			context.getInput().typeChars("0.5");
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(4);
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(2);
			context.takeScreenshot("panel_ravager_changed");
			check(context, value(server, Settings.RAVAGER_LUCK) == 0.5 && value(server, Settings.PICKAXE_LUCK) == Settings.PICKAXE_LUCK.normal, "The luck of the wrong pickaxe changed");
			click(context, window.left + 38, window.bottom - 6 - 24);
			click(context, window.left + 38, window.bottom - 6 - 24);
			context.waitTicks(4);
			check(context, value(server, Settings.RAVAGER_LUCK) == Settings.RAVAGER_LUCK.normal, "Reset page did not reset the Stone Ravager");

			for (String words : List.of("tunnel", "blacksmith", "ravager")) {
				search(context, words);
				context.getInput().setCursorPos(0, 0);
				context.waitTicks(2);
				context.takeScreenshot("panel_search_" + words);
			}

			search(context, "");

			// The sliders of a page, further down
			tab(context, 2);
			context.getInput().setCursorPos((window.left + 200) * scale(context), (window.bottom - 60) * scale(context));
			context.getInput().scroll(-10);
			context.waitTicks(2);
			context.takeScreenshot("panel_scrolled");
			context.getInput().scroll(100);
			tab(context, 1);
			context.getInput().setCursorPos((window.left + 85) * scale(context), (window.bottom - 60) * scale(context));
			context.getInput().scroll(-38);
			context.waitTicks(2);
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(2);
			context.takeScreenshot("panel_ores_scrolled");

			// Typing a number, only for this player
			search(context, "pyramidical");
			context.takeScreenshot("panel_search");
			click(context, valueX(window), window.listTop() + FIRST_ROW);
			context.takeScreenshot("panel_typing");
			context.getInput().typeChars("1");
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(4);
			context.takeScreenshot("panel_changed");
			check(context, server.computeOnServer(minecraft -> own(minecraft.getPlayerList().getPlayers().getFirst()).equals(Map.of("pyramid.chance", 1.0))), "A typed number did not arrive");
			search(context, "charge");
			click(context, valueX(window), window.listTop() + FIRST_ROW);
			context.getInput().typeChars("2.5k");
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(4);
			check(context, value(server, Settings.CHARGE_MIN) == 2500.0, "2.5k is not 2500");
			// Its arrow sets it back
			click(context, window.right - 6 - 6 - 8, window.listTop() + FIRST_ROW);
			context.waitTicks(4);
			check(context, value(server, Settings.CHARGE_MIN) == Settings.CHARGE_MIN.normal, "The arrow did not set the charge back");

			// Dragging a slider, for everyone. The scope is next to the right end of the title
			click(context, window.right - 6 - 27, window.top + 11);
			context.waitTicks(4);
			search(context, "cave size");
			int sliderWidth = Math.clamp((window.right - 12 - window.left - 6 - 64 - 6) / 2 - 64, 40, 100);
			int sliderRight = valueX(window) - 31 - 6;
			drag(context, sliderRight - sliderWidth / 2, sliderRight - 1, window.listTop() + FIRST_ROW, "panel_slider");
			context.waitTicks(4);
			context.takeScreenshot("panel_everyone");
			double size = server.computeOnServer(minecraft -> RexSettings.everyone(minecraft).getOrDefault(Settings.CAVE_SIZE.id, 0.0));
			RexMod.LOGGER.info("[test] The slider made caves {} times as large", size);
			check(context, size > 5.0, "The slider did not make caves larger for everyone, but " + size);

			// Rarities of ores show on the ores at once
			search(context, "amber");
			click(context, valueX(window), window.listTop() + FIRST_ROW);
			context.getInput().typeChars("50");
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(4);
			click(context, window.left + 76 + 10, window.listTop() + FIRST_ROW);
			context.waitTicks(4);
			context.takeScreenshot("panel_ore");
			check(context, context.computeOnClient(c -> RexSettings.shown().rarity(Ores.byId("amber"), Ores.byId("amber").rarity())) == 50.0, "The ore does not know its new rarity");
			check(context, server.computeOnServer(minecraft -> Backpack.get(minecraft.getPlayerList().getPlayers().getFirst()).count(Ores.byId("amber").block().asItem())) == 64, "Clicking an ore gave none");

			// Mining one block now builds a pyramid, every time
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(3);
			context.getInput().holdKeyFor(options -> options.keyAttack, 6);
			context.waitTicks(30);
			context.takeScreenshot("panel_effect");
			check(context, server.computeOnServer(minecraft -> minecraft.overworld().getBlockState(new BlockPos(2, FLOOR + 1, 5)).isAir()), "A chance of 1 in 1 did not set off the ability");

			// Tools: a full charge
			open(context);
			tab(context, 4);
			click(context, window.left + 110, window.listTop() + 16 + 42 + 10);
			context.waitTicks(4);
			context.takeScreenshot("panel_tools_used");
			check(context, server.computeOnServer(minecraft -> PrismState.get(minecraft.getPlayerList().getPlayers().getFirst()).ready()), "The charge is not full");

			// Everything for the Stone Ravager. its heading comes after that of the Prism of Chaos and three rows of buttons
			int ravager = window.listTop() + 16 + 3 * 21 + 16;
			click(context, window.left + 180, ravager + 21 + 10);
			context.waitTicks(4);
			context.takeScreenshot("panel_tools_materials");
			PickaxeRecipe recipe = PickaxeRecipe.of(Pickaxe.STONE_RAVAGER);
			check(context, server.computeOnServer(minecraft -> {
				ServerPlayer player = minecraft.getPlayerList().getPlayers().getFirst();
				return recipe.isComplete(RexSettings.of(player), player.getInventory(), Backpack.get(player)::count);
			}), "The materials are not all there");
			click(context, window.left + 180, ravager + 10);
			context.waitTicks(4);
			check(context, server.computeOnServer(minecraft -> minecraft.getPlayerList().getPlayers().getFirst().getInventory().countItem(Pickaxe.STONE_RAVAGER.item())) == 1, "There is no Stone Ravager");

			// With somebody else in the world there is a button for them
			UUID friend = new UUID(1, 2);
			context.setScreen(() -> new AdminScreen(new PanelPayloads.State(true, Optional.of(friend),
					Map.of(Settings.ABILITY_RATE.id, 2.0), Map.of(Settings.PICKAXE_LUCK.id, 10.0), List.of(new PanelPayloads.Person(friend, "SomeLongFriend16")))));
			tab(context, 0);
			context.takeScreenshot("panel_friend");
			context.setScreen(() -> null);
			open(context);

			context.getInput().resizeWindow(640, 480);
			context.runOnClient(c -> c.options.guiScale().set(2));

			for (int i = 0; i < TABS.length; i += 2) {
				tab(context, i);
				context.takeScreenshot("panel_smallest_" + TABS[i]);
			}

			tab(context, 0);
			click(context, window(context).left + 150, window(context).listTop() + CARD);
			context.waitTicks(2);
			context.takeScreenshot("panel_smallest_pickaxe");
			context.getInput().resizeWindow(1440, 900);

			for (int guiScale = 1; guiScale <= 4; guiScale++) {
				int next = guiScale;
				context.runOnClient(c -> c.options.guiScale().set(next));
				context.waitTicks(5);
				context.takeScreenshot("panel_scale_" + guiScale);
			}

			context.runOnClient(c -> c.options.guiScale().set(0));
			context.waitTicks(3);
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(3);
			check(context, context.computeOnClient(c -> c.gui.screen() == null), "The inventory key did not close the panel");

			before = saved(server);
			save = singleplayer.getWorldSave();
		}

		// Everything is still there when the world is opened again
		try (TestSingleplayerContext singleplayer = save.open()) {
			TestServerContext server = singleplayer.getServer();
			Set<String> after = saved(server);
			check(context, before.size() == 3 && after.equals(before), "After opening the world again " + before + " was " + after);
			context.waitTicks(20);
			check(context, context.computeOnClient(c -> RexSettings.shown().rarity(Ores.byId("amber"), Ores.byId("amber").rarity())) == 50.0, "The ore forgot its rarity");
			context.runOnClient(c -> c.player.connection.sendCommand("rex panel"));
			context.waitFor(c -> c.gui.screen() instanceof WarningScreen);
			answer(context, true);
			context.waitFor(c -> c.gui.screen() instanceof AdminScreen);
			context.waitTicks(3);

			// All back to normal takes two clicks
			Window window = window(context);
			click(context, window.right - 6 - 27, window.top + 11);
			click(context, window.left + 38, window.bottom - 13);
			context.takeScreenshot("panel_sure");
			check(context, saved(server).size() == 3, "One click reset everything");
			click(context, window.left + 38, window.bottom - 13);
			context.waitTicks(4);
			check(context, saved(server).equals(Set.of("me pyramid.chance=1.0")), "Reset all for everyone left " + saved(server));
			context.setScreen(() -> null);
		}

		// A world without cheats gets them only after a yes
		try (TestSingleplayerContext singleplayer = context.worldBuilder().adjustSettings(creator -> creator.setAllowCommands(false)).create()) {
			TestServerContext server = singleplayer.getServer();
			context.waitTicks(20);

			for (boolean yes : new boolean[] {false, true}) {
				context.runOnClient(c -> c.player.connection.sendCommand("rex panel"));
				context.waitFor(c -> c.gui.screen() instanceof WarningScreen);
				context.waitTicks(3);
				context.takeScreenshot("panel_warning_" + yes);
				check(context, !server.computeOnServer(minecraft -> minecraft.getWorldData().isAllowCommands()), "Cheats are on before the answer");
				answer(context, yes);
				context.waitTicks(10);
				check(context, server.computeOnServer(minecraft -> minecraft.getWorldData().isAllowCommands()) == yes, "Cheats don't follow the answer " + yes);
				check(context, context.computeOnClient(c -> c.gui.screen() instanceof AdminScreen) == yes, "The panel doesn't follow the answer " + yes);
			}

			context.setScreen(() -> null);
			context.runOnClient(c -> c.player.connection.sendCommand("gamemode creative"));
			context.waitTicks(10);
			context.takeScreenshot("panel_cheats_enabled");
			check(context, context.computeOnClient(c -> c.player.isCreative()), "Other cheats don't work");
		}
	}

	/** Clicks one of the two buttons of the warning. */
	private static void answer(ClientGameTestContext context, boolean yes) {
		int[] button = context.computeOnClient(c -> c.gui.screen().children().stream().filter(StyledButton.class::isInstance).map(StyledButton.class::cast)
				.skip(yes ? 1 : 0).findFirst().map(b -> new int[] {b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2}).orElseThrow());
		click(context, button[0], button[1]);
	}

	/** Every setting needs a name, and what it does. Only the client has the texts. */
	private static void checkTexts() {
		Set<String> missing = new HashSet<>();
		Predicate<String> has = Language.getInstance()::has;

		for (Setting setting : Settings.ALL) {
			boolean listed = setting.id.startsWith("ore.") || setting.id.startsWith("tier.") || setting.id.startsWith("cave.");

			for (String key : listed ? List.<String>of() : List.of("setting.rex." + setting.id, "setting.rex." + setting.id + ".about")) {
				if (!has.test(key)) {
					missing.add(key);
				}
			}

			String name = setting.name().getString();

			if (name.contains("rex.")) {
				missing.add(name);
			}

			if (!setting.section.startsWith("tier.") && !has.test("gui.rex.panel.section." + setting.section)) {
				missing.add("gui.rex.panel.section." + setting.section);
			}
		}

		for (Ability ability : Ability.values()) {
			if (!has.test("ability.rex." + ability.id)) {
				missing.add(ability.id);
			}
		}

		for (CaveShape.Size size : CaveShape.Size.values()) {
			if (!has.test("gui.rex.panel.size." + size.id)) {
				missing.add(size.id);
			}
		}

		if (!missing.isEmpty()) {
			throw new AssertionError("There are no texts for " + missing);
		}
	}

	private static Map<String, Double> own(ServerPlayer player) {
		return RexSettings.personal(player);
	}

	private static double value(TestServerContext server, Setting setting) {
		return server.computeOnServer(minecraft -> RexSettings.of(minecraft.getPlayerList().getPlayers().getFirst()).get(setting));
	}

	private static Set<String> saved(TestServerContext server) {
		return server.computeOnServer(minecraft -> {
			Set<String> all = new HashSet<>();
			own(minecraft.getPlayerList().getPlayers().getFirst()).forEach((id, value) -> all.add("me " + id + "=" + value));
			RexSettings.everyone(minecraft).forEach((id, value) -> all.add("everyone " + id + "=" + value));
			return all;
		});
	}

	private static void open(ClientGameTestContext context) {
		context.runOnClient(c -> c.player.connection.sendCommand("rex panel"));
		context.waitFor(c -> c.gui.screen() instanceof AdminScreen);
		context.runOnClient(c -> c.gui.toastManager().clear());
		context.waitTicks(3);
	}

	private static void tab(ClientGameTestContext context, int index) {
		context.waitTicks(3);
		Window window = window(context);
		click(context, window.left + 38, window.top + 28 + index * 19 + 8);
		context.getInput().setCursorPos(0, 0);
		context.waitTicks(3);
	}

	private static void search(ClientGameTestContext context, String text) {
		Window window = window(context);
		click(context, window.left + 76 + 60, window.top + 34);

		for (int i = 0; i < 15; i++) {
			context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
		}

		context.getInput().typeChars(text);
		context.waitTicks(2);
	}

	/** The middle of the numbers. */
	private static int valueX(Window window) {
		return window.right - 6 - 6 - 13 - 64 + 31;
	}

	private static Window window(ClientGameTestContext context) {
		return context.computeOnClient(c -> {
			int width = c.getWindow().getGuiScaledWidth();
			int height = c.getWindow().getGuiScaledHeight();
			int w = Math.clamp(width - 16, 304, 450);
			int h = Math.clamp(height - 16, 224, 300);
			return new Window((width - w) / 2, (height - h) / 2, (width - w) / 2 + w, (height - h) / 2 + h);
		});
	}

	private static double scale(ClientGameTestContext context) {
		return context.computeOnClient(c -> (double) c.getWindow().getGuiScale());
	}

	private static void click(ClientGameTestContext context, int x, int y) {
		double scale = scale(context);
		context.getInput().setCursorPos((x + 0.5) * scale, (y + 0.5) * scale);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static void drag(ClientGameTestContext context, int fromX, int toX, int y, String screenshot) {
		double scale = scale(context);
		context.getInput().setCursorPos((fromX + 0.5) * scale, (y + 0.5) * scale);
		context.waitTick();
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);

		for (int i = 1; i <= 5; i++) {
			context.getInput().setCursorPos((fromX + (toX - fromX) * i / 5.0) * scale, (y + 0.5) * scale);
			context.waitTick();
		}

		context.takeScreenshot(screenshot);
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("panel_failed");
			throw new AssertionError(problem);
		}
	}
}
