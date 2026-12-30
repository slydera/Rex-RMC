package io.github.slydera.rex.test;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.OwnedWares;
import io.github.slydera.rex.RexItems;
import io.github.slydera.rex.client.gear.GearClient;
import io.github.slydera.rex.gear.Gear;
import io.github.slydera.rex.gear.GearSlot;
import io.github.slydera.rex.gear.WearGear;
import io.github.slydera.rex.gear.WornGear;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** The slot for gear in both inventories, and the Galedrive on a player's back: in third person, but not in first. */
public class GearClientGameTest implements FabricClientGameTest {
	/** Of the inventory, without the tabs of the creative one. */
	private static final int WIDTH = 176;
	private static final int HEIGHT = 166;
	private static final int CREATIVE_WIDTH = 195;
	private static final int CREATIVE_HEIGHT = 136;
	private static final int SCALE = 4;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			context.getInput().resizeWindow(1920, 1080);
			context.runOnClient(c -> {
				c.options.guiScale().set(SCALE);
				c.resizeGui();
			});
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("time set 3000");
			server.runCommand("gamemode survival @a");
			singleplayer.getConnection().waitForChunksRender();
			context.takeScreenshot("worn_00_first_person_before");

			// An empty slot says what it is for
			server.runCommand("item replace entity @a inventory.0 with rex:galedrive");
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(5);
			point(context, WIDTH, HEIGHT, GearSlot.X, GearSlot.Y);
			context.takeScreenshot("worn_01_slot_empty");
			point(context, WIDTH, HEIGHT, 8, 84);
			context.takeScreenshot("worn_02_tooltip");

			// Shift-click puts it on and takes it off, and so does carrying it. The test's own mouse knows no shift
			shiftClick(context, InventoryMenu.INV_SLOT_START);
			check(context, worn(context), "Shift-click did not put it on");
			shiftClick(context, context.computeOnClient(c -> GearSlot.of(c.player.inventoryMenu).index));
			check(context, !worn(context), "Shift-click did not take it off");
			point(context, WIDTH, HEIGHT, 8, 84);
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(3);
			point(context, WIDTH, HEIGHT, GearSlot.X, GearSlot.Y);
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(3);
			check(context, worn(context), "It can't be put into the slot");
			context.getInput().setCursorPos(700, 200);
			context.waitTicks(20);
			context.takeScreenshot("worn_03_slot_full");
			context.setScreen(() -> null);

			// Nothing of it in first person
			context.waitTicks(20);
			context.takeScreenshot("worn_04_first_person");
			speed(context, 1.4);

			context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.waitTicks(10);
			context.takeScreenshot("worn_05_back");
			context.getInput().holdKey(options -> options.keyUp);
			context.getInput().holdKey(options -> options.keySprint);
			context.waitTicks(30);
			context.takeScreenshot("worn_06_running");
			context.waitTicks(3);
			context.takeScreenshot("worn_07_running");
			context.getInput().releaseKey(options -> options.keyUp);
			context.getInput().releaseKey(options -> options.keySprint);
			context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(30);
			context.takeScreenshot("worn_08_front");
			context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.getInput().holdKey(options -> options.keyShift);
			context.waitTicks(10);
			context.takeScreenshot("worn_09_sneaking");
			context.getInput().releaseKey(options -> options.keyShift);
			server.runCommand("item replace entity @a armor.chest with minecraft:diamond_chestplate");
			context.waitTicks(10);
			context.takeScreenshot("worn_10_armor");
			server.runCommand("item replace entity @a armor.chest with minecraft:elytra");
			context.waitTicks(10);
			context.takeScreenshot("worn_11_elytra");
			server.runCommand("item replace entity @a armor.chest with minecraft:air");

			// The hand of somebody who carries one, and one that lies around
			server.runCommand("item replace entity @a weapon.mainhand with rex:galedrive");
			server.runCommand("execute at @p run summon minecraft:item ~1 ~ ~3 {Item:{id:\"rex:galedrive\"},PickupDelay:32767,NoGravity:1b}");
			context.waitTicks(10);
			context.takeScreenshot("worn_12_hand");
			context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
			context.waitTicks(10);
			context.takeScreenshot("worn_13_hand_first_person");
			server.runCommand("item replace entity @a weapon.mainhand with minecraft:air");

			// The creative inventory has the slot in another place
			server.runCommand("gamemode creative @a");
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(5);
			// The tab in the lower right corner
			point(context, CREATIVE_WIDTH, CREATIVE_HEIGHT, CREATIVE_WIDTH - 22, CREATIVE_HEIGHT + 4);
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(5);
			point(context, CREATIVE_WIDTH, CREATIVE_HEIGHT, GearClient.CREATIVE_X, GearClient.CREATIVE_Y);
			context.takeScreenshot("worn_14_creative");
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(3);
			check(context, !worn(context), "It can't be taken out of the slot in creative");
			check(context, server.computeOnServer(s -> WornGear.of(s.getPlayerList().getPlayers().getFirst()) == null), "The server did not hear that it was taken off in creative");
			context.takeScreenshot("worn_15_creative_empty");
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(3);
			check(context, worn(context), "It can't be put on in creative");
			check(context, server.computeOnServer(s -> WornGear.of(s.getPlayerList().getPlayers().getFirst()) == Gear.GALEDRIVE), "The server did not hear that it was put on in creative");
			context.setScreen(() -> null);
			server.runCommand("gamemode survival @a");

			// Without it, players are as fast as before
			server.runOnServer(s -> WearGear.takeOff(s.getPlayerList().getPlayers().getFirst(), Gear.GALEDRIVE));
			context.waitTicks(5);
			check(context, !worn(context), "It was not taken off");
			speed(context, 1.0);
			check(context, server.computeOnServer(s -> !OwnedWares.has(s.getPlayerList().getPlayers().getFirst(), Gear.GALEDRIVE)
					|| s.getPlayerList().getPlayers().getFirst().getInventory().contains(stack -> stack.is(RexItems.GALEDRIVE))), "It is gone");
			context.runOnClient(c -> {
				c.options.guiScale().set(0);
				c.resizeGui();
			});
		}
	}

	private static boolean worn(ClientGameTestContext context) {
		return context.computeOnClient(c -> WornGear.of(c.player) == Gear.GALEDRIVE);
	}

	private static void speed(ClientGameTestContext context, double times) {
		double speed = context.computeOnClient(c -> c.player.getAttributeValue(Attributes.MOVEMENT_SPEED) / c.player.getAttributeBaseValue(Attributes.MOVEMENT_SPEED));
		check(context, Math.abs(speed - times) < 1.0E-4, "They are " + speed + " times as fast");
	}

	/** At the middle of a slot of a menu of that size. */
	private static void shiftClick(ClientGameTestContext context, int slot) {
		context.runOnClient(c -> c.gameMode.handleContainerInput(c.player.inventoryMenu.containerId, slot, 0, ContainerInput.QUICK_MOVE, c.player));
		context.waitTicks(3);
	}

	private static void point(ClientGameTestContext context, int width, int height, int x, int y) {
		double[] corner = context.computeOnClient(c -> new double[] {(c.getWindow().getGuiScaledWidth() - width) / 2, (c.getWindow().getGuiScaledHeight() - height) / 2});
		check(context, context.computeOnClient(c -> c.gui.screen() instanceof AbstractContainerScreen<?>), "The inventory is not open");
		context.getInput().setCursorPos((corner[0] + x + 8) * SCALE, (corner[1] + y + 8) * SCALE);
		context.waitTicks(3);
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("worn_failed");
			throw new AssertionError(problem);
		}
	}
}
