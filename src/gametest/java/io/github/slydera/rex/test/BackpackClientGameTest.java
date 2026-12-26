package io.github.slydera.rex.test;

import java.util.function.BooleanSupplier;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.client.backpack.BackpackClient;
import io.github.slydera.rex.client.backpack.BackpackScreen;
import io.github.slydera.rex.client.backpack.ClientBackpack;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Uses the backpack with mouse and keyboard, checks what happens and takes screenshots to look at by eye. */
public class BackpackClientGameTest implements FabricClientGameTest {
	private static final int FLOOR = 100;
	private static final String[] LOOT = {"diamond 37", "emerald 12", "raw_gold 64", "redstone 64", "lapis_lazuli 48", "raw_iron 64", "coal 64",
			"raw_copper 64", "cobblestone 64", "cobbled_deepslate 64", "dirt 64", "gravel 40", "oak_log 32", "ancient_debris 3", "obsidian 20",
			"echo_shard 2", "stick 9", "granite 64", "tuff 64", "waxed_weathered_cut_copper_stairs 11", "amethyst_shard 33"};
	/** With long names and large numbers. */
	private static final String[] ORES = {"viscriol 2", "cryotic 1", "opal 5", "divinessence 7", "intoxium 3", "reflectix 21", "aesthetium 4", "amber 64", "chroma_contaris 33", "petrified_wood 9"};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamemode survival @a");
			server.runCommand("time set 6000");
			server.runCommand("fill -8 %1$d -8 8 %1$d 8 minecraft:bedrock".formatted(FLOOR));
			server.runCommand("fill -8 %d 4 8 %d 9 minecraft:deepslate".formatted(FLOOR + 1, FLOOR + 8));

			for (int i = 0; i < 24; i++) {
				String[] ores = {"diamond_ore", "gold_ore", "emerald_ore", "redstone_ore", "iron_ore", "coal_ore"};
				server.runCommand("setblock %d %d %d minecraft:%s".formatted(-4 + i * 5 % 9, FLOOR + 1 + i * 3 % 5, 4 + i % 3, ores[i % ores.length]));
			}

			server.runCommand("tp @a 0.5 %d 1.5 0 0".formatted(FLOOR + 1));
			context.waitTicks(20);
			singleplayer.getConnection().waitForChunksRender();

			context.getInput().pressKey(BackpackClient.KEY);
			context.waitTicks(3);
			check(context, "The key did not open the backpack", () -> context.computeOnClient(c -> c.gui.screen() instanceof BackpackScreen));
			context.takeScreenshot("backpack_empty");
			context.getInput().pressKey(BackpackClient.KEY);
			context.waitTicks(3);
			check(context, "The key did not close the backpack", () -> context.computeOnClient(c -> c.gui.screen() == null));

			// Real mining fills it, and the inventory stays empty
			server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
			context.waitTicks(5);
			context.getInput().holdKeyFor(options -> options.keyAttack, 30);
			server.runCommand("execute as @p run rex ability pyramid");
			context.waitTicks(16);
			context.takeScreenshot("backpack_feed");
			check(context, "Mining did not fill the backpack", () -> count(context, Items.COBBLED_DEEPSLATE) > 50);
			check(context, "Mined blocks went to the inventory", () -> inventory(context, Items.COBBLED_DEEPSLATE) == 0);
			context.waitTicks(100);
			server.runCommand("tp @a 0.5 %d -4.5 0 0".formatted(FLOOR + 1));
			server.runCommand("effect give @a minecraft:resistance infinite 5 true");

			// The rest comes in through the inventory
			for (int i = 0; i < LOOT.length; i++) {
				server.runCommand("item replace entity @a inventory.%d with minecraft:%s".formatted(i, LOOT[i]));
			}

			server.runCommand("item replace entity @a hotbar.1 with minecraft:torch 32");
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(5);
			context.runOnClient(c -> c.gui.toastManager().clear());
			context.takeScreenshot("backpack_button");
			int[] button = context.computeOnClient(c -> new int[] {(c.getWindow().getGuiScaledWidth() - 176) / 2 + 104 + 20 + 14, c.getWindow().getGuiScaledHeight() / 2 - 14});
			click(context, button[0], button[1], 1);
			check(context, "The button did not open the backpack", () -> context.computeOnClient(c -> c.gui.screen() instanceof BackpackScreen));
			int[] window = window(context);
			context.runOnClient(c -> c.gui.toastManager().clear());
			context.takeScreenshot("backpack_before_store");

			// Store all
			click(context, window[2] - 35, window[3] - 108, 1);
			context.waitTicks(4);
			check(context, "Store all took no diamonds", () -> count(context, Items.DIAMOND) >= 37 && inventory(context, Items.DIAMOND) == 0);
			check(context, "Store all emptied the hotbar", () -> inventory(context, Items.TORCH) == 32);
			check(context, "Store all took sticks", () -> inventory(context, Items.STICK) == 9);
			context.takeScreenshot("backpack_rarity");

			// The first rows are Mythic: diamonds, ancient debris and echo shards. A right click takes one, a shift click the rest
			click(context, window[0] + 60, window[1] + 110, 3);
			context.waitTicks(3);
			check(context, "A right click did not take one", () -> inventory(context, Items.ECHO_SHARD) == 1 && count(context, Items.ECHO_SHARD) == 1);
			// The test input can't tell the mouse that shift is held
			context.runOnClient(c -> c.gui.screen().mouseClicked(
					new MouseButtonEvent(window[0] + 60, window[1] + 110, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 1)), false));
			context.waitTicks(3);
			check(context, "A shift click did not take the rest", () -> inventory(context, Items.ECHO_SHARD) == 2 && count(context, Items.ECHO_SHARD) == 0);

			// Typing searches, also with the letter of the backpack key
			click(context, window[0] + 30, window[1] + 50, 1);
			context.getInput().typeChars("cobb");
			context.getInput().pressKey(BackpackClient.KEY);
			context.waitTicks(3);
			context.takeScreenshot("backpack_search");
			check(context, "Typing closed the backpack", () -> context.computeOnClient(c -> c.gui.screen() instanceof BackpackScreen));

			// Fill, with 30 or so slots free
			click(context, window[2] - 30, window[3] - 130, 1);
			context.waitTicks(4);
			check(context, "Fill took nothing", () -> inventory(context, Items.COBBLED_DEEPSLATE) + inventory(context, Items.COBBLESTONE) > 64);
			context.getInput().setCursorPos(0, 0);
			context.takeScreenshot("backpack_filled");

			// Taking all of one item must not make the next click take another
			click(context, window[2] - 30, window[3] - 130, 1);
			context.waitTicks(3);
			check(context, "Another item was selected", () -> inventory(context, Items.COBBLESTONE) == 0);

			// An empty search shows everything again
			click(context, window[0] + 100, window[1] + 50, 1);

			for (int i = 0; i < 4; i++) {
				context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
			}

			click(context, window[0] + 60, window[1] + 90, 1);
			context.getInput().resizeWindow(640, 480);
			context.runOnClient(c -> c.options.guiScale().set(2));
			context.waitTicks(5);
			context.takeScreenshot("backpack_smallest");
			context.getInput().resizeWindow(1440, 900);

			for (int scale = 1; scale <= 4; scale++) {
				int guiScale = scale;
				context.runOnClient(c -> c.options.guiScale().set(guiScale));
				context.waitTicks(5);
				context.takeScreenshot("backpack_scale_" + guiScale);
			}

			// Closing goes back to the inventory it was opened from
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(3);
			check(context, "Closing did not go back to the inventory", () -> context.computeOnClient(c -> c.gui.screen() instanceof InventoryScreen));
			context.runOnClient(c -> c.options.guiScale().set(3));
			context.waitTicks(2);
			click(context, 480 / 2 - 88 + 114, 300 / 2 - 13, 1);
			context.takeScreenshot("backpack_button_recipe_book");
			context.setScreen(() -> null);
			context.runOnClient(c -> c.options.guiScale().set(0));
			rarities(context, server);
		}
	}

	/** Each ore of the mines tells how rare it is, in the list and next to its picture. */
	private static void rarities(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("clear @a");

		for (int i = 0; i < ORES.length; i++) {
			server.runCommand("item replace entity @a inventory.%d with rex:%s".formatted(i, ORES[i]));
		}

		context.waitTicks(5);
		context.getInput().pressKey(BackpackClient.KEY);
		context.waitTicks(3);
		int[] window = window(context);
		click(context, window[2] - 35, window[3] - 108, 1);
		context.waitTicks(4);
		check(context, "Store all took no ores", () -> count(context, Ores.byId("viscriol").block().asItem()) == 2);
		// Opened again, it starts with the rarest
		context.getInput().pressKey(BackpackClient.KEY);
		context.waitTicks(3);
		context.getInput().pressKey(BackpackClient.KEY);
		context.waitTicks(3);
		context.getInput().setCursorPos(0, 0);
		context.takeScreenshot("backpack_ore_rarity");
		click(context, window[0] + 60, window[1] + 90, 1);
		context.getInput().setCursorPos(0, 0);
		context.takeScreenshot("backpack_ore_rarity_picked");

		// An operator changes them while the screen is open
		Setting tier = Settings.of(OreTier.MYTHIC);
		Setting ore = Settings.of(Ores.byId("opal"));
		server.runOnServer(minecraft -> {
			RexSettings.setForEveryone(minecraft, tier, 100.0);
			RexSettings.setForEveryone(minecraft, ore, 0.0);
		});
		context.waitTicks(5);
		context.takeScreenshot("backpack_ore_rarity_changed");
		server.runOnServer(minecraft -> {
			RexSettings.setForEveryone(minecraft, tier, null);
			RexSettings.setForEveryone(minecraft, ore, null);
		});

		context.getInput().resizeWindow(640, 480);
		context.runOnClient(c -> c.options.guiScale().set(2));
		context.waitTicks(5);
		context.takeScreenshot("backpack_ore_rarity_smallest");
		context.getInput().resizeWindow(1440, 900);
		context.setScreen(() -> null);
		context.runOnClient(c -> c.options.guiScale().set(0));
	}

	private static int[] window(ClientGameTestContext context) {
		return context.computeOnClient(c -> {
			int width = c.getWindow().getGuiScaledWidth();
			int height = c.getWindow().getGuiScaledHeight();
			int w = Math.clamp(width - 16, 304, 400);
			int h = Math.clamp(height - 16, 224, 268);
			int left = (width - w) / 2;
			int top = (height - h) / 2;
			return new int[] {left, top, left + w, top + h};
		});
	}

	private static void click(ClientGameTestContext context, int x, int y, int button) {
		double scale = context.computeOnClient(c -> (double) c.getWindow().getGuiScale());
		context.getInput().setCursorPos((x + 0.5) * scale, (y + 0.5) * scale);
		context.waitTick();
		context.getInput().pressMouse(button);
		context.waitTicks(2);
	}

	private static long count(ClientGameTestContext context, Item item) {
		return context.computeOnClient(c -> ClientBackpack.count(item));
	}

	private static int inventory(ClientGameTestContext context, Item item) {
		return context.computeOnClient(c -> c.player.getInventory().countItem(item));
	}

	private static void check(ClientGameTestContext context, String problem, BooleanSupplier condition) {
		if (!condition.getAsBoolean()) {
			context.takeScreenshot("backpack_failed");
			throw new AssertionError(problem);
		}
	}
}
