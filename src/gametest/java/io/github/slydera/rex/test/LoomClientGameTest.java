package io.github.slydera.rex.test;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.client.loom.WorldloomScreen;
import io.github.slydera.rex.loom.Loom;
import io.github.slydera.rex.loom.WorldGateBlockEntity;
import io.github.slydera.rex.loom.Worldknot;
import io.github.slydera.rex.loom.WorldloomMenu;
import io.github.slydera.rex.mine.MineWorld;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.phys.Vec3;

/** The whole way from the crafting table to World 1 and back, as a player does it, with pictures to look at by eye. */
public class LoomClientGameTest implements FabricClientGameTest {
	/** Where the book begins, from the left edge of the loom. */
	private static final int BOOK = -118;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			context.getInput().resizeWindow(1280, 720);
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("gamerule minecraft:spawn_mobs false");
			server.runCommand("kill @e[type=!player]");
			server.runCommand("time set 3000");
			context.waitTicks(20);
			context.takeScreenshot("loom_hint");
			server.runCommand("gamemode survival @a");
			Vec3 ground = context.computeOnClient(c -> Vec3.atBottomCenterOf(c.player.blockPosition()));
			int x = (int) Math.floor(ground.x);
			int y = (int) Math.floor(ground.y);
			int z = (int) Math.floor(ground.z);

			server.runCommand("setblock %d %d %d minecraft:crafting_table".formatted(x, y, z + 2));
			look(context, server, ground, ground.add(0.0, 0.6, 2.0));
			use(context);
			context.waitForScreen(CraftingScreen.class);
			context.waitTicks(5);
			context.takeScreenshot("loom_crafting_table");
			context.runOnClient(c -> c.gui.screen().onClose());

			server.runCommand("setblock %d %d %d rex:worldloom[facing=north]".formatted(x, y, z + 2));
			server.runCommand("item replace entity @a weapon.mainhand with rex:worldloom");
			look(context, server, ground.add(-0.9, 0.0, 0.2), ground.add(0.0, 0.8, 2.0));
			context.runOnClient(c -> c.gui.toastManager().clear());
			context.waitTicks(10);
			context.takeScreenshot("loom_block");
			look(context, server, ground.add(1.1, 0.7, 1.0), ground.add(0.0, 0.9, 2.0));
			context.runOnClient(c -> c.gui.hud.toggle());
			context.takeScreenshot("loom_block_close");
			context.runOnClient(c -> c.gui.hud.toggle());
			server.runCommand("clear @a");
			look(context, server, ground, ground.add(0.0, 0.5, 2.0));

			use(context);
			context.waitForScreen(WorldloomScreen.class);
			context.waitTicks(5);
			context.takeScreenshot("loom_empty");
			// Nothing happens until a world is picked in the book
			fill(context);
			moveTo(context, BOOK + 50, 32);
			context.waitTicks(3);
			context.takeScreenshot("loom_book_tooltip");
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(3);
			context.takeScreenshot("loom_picked");
			hover(context, WorldloomMenu.PLACES[4][0], WorldloomMenu.PLACES[4][1]);
			context.takeScreenshot("loom_tooltip");
			hover(context, WorldloomMenu.RESULT_X, WorldloomMenu.RESULT_Y);
			context.takeScreenshot("loom_result_tooltip");

			server.runCommand("give @a minecraft:redstone 12");
			server.runCommand("give @a minecraft:torch 3");
			server.runCommand("give @a minecraft:compass");
			server.runCommand("give @a minecraft:oak_sapling");
			server.runCommand("give @a minecraft:diamond 5");
			context.waitTicks(3);
			fill(context);
			context.waitTicks(20);
			context.takeScreenshot("loom_half");
			server.runCommand("give @a minecraft:torch 16");
			server.runCommand("give @a minecraft:copper_ingot 9");
			server.runCommand("give @a minecraft:cobbled_deepslate 64");
			context.waitTicks(3);
			fill(context);
			context.waitTicks(4);
			context.takeScreenshot("loom_ready_pop");
			context.runOnClient(c -> c.gui.toastManager().clear());
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(20);
			context.takeScreenshot("loom_ready");
			check(context, "The loom is not ready", context.computeOnClient(c -> c.player.containerMenu instanceof WorldloomMenu menu && menu.getSlot(WorldloomMenu.RESULT).hasItem()));
			context.runOnClient(c -> c.gameMode.handleContainerInput(c.player.containerMenu.containerId, WorldloomMenu.RESULT, 0, ContainerInput.QUICK_MOVE, c.player));
			context.waitTicks(10);
			context.takeScreenshot("loom_woven");
			moveTo(context, 17, 108);
			context.waitTick();
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(3);
			context.takeScreenshot("loom_book_closed");
			context.runOnClient(c -> c.gui.screen().onClose());
			context.waitTicks(2);
			context.takeScreenshot("loom_weaving");
			check(context, "There is no knot", context.computeOnClient(c -> c.player.getInventory().countItem(Loom.item(Worldknot.NATURA)) == 1));

			gate(context, singleplayer, server, ground);
		}
	}

	private static void gate(ClientGameTestContext context, TestSingleplayerContext singleplayer, TestServerContext server, Vec3 ground) {
		// Somewhere else, so that the loom isn't in the picture
		Vec3 floor = ground.add(0.0, 0.0, -8.0);
		server.runCommand("clear @a");
		server.runCommand("item replace entity @a weapon.mainhand with rex:worldknot_natura");
		look(context, server, floor.add(0.0, 0.0, 3.5), floor);
		context.runOnClient(c -> c.gui.toastManager().clear());
		context.waitTicks(5);
		context.takeScreenshot("gate_knot");
		server.runCommand("item replace entity @a weapon.offhand with rex:worldknot_natura");
		context.waitTicks(15);
		context.takeScreenshot("gate_knot_both_hands");
		server.runCommand("item replace entity @a weapon.offhand with minecraft:air");
		context.waitTicks(5);
		use(context);
		look(context, server, floor.add(0.0, 0.0, 4.5), floor.add(0.0, 1.5, 0.0));
		context.waitTicks(10);
		context.takeScreenshot("gate_growing");
		context.waitTicks(20);
		context.takeScreenshot("gate_grown");
		context.waitTicks(15);
		context.takeScreenshot("gate_opening");
		context.waitTicks(WorldGateBlockEntity.OPEN_TICKS);
		context.runOnClient(c -> c.gui.hud.toggle());
		context.takeScreenshot("gate_front");
		Vec3 middle = floor.add(0.0, 1.5, 0.0);
		look(context, server, floor.add(3.2, 0.0, 3.4), middle);
		context.takeScreenshot("gate_side");
		server.runCommand("execute positioned %f %f %f run setblock ~-2 ~ ~1 rex:worldloom[facing=south]".formatted(floor.x, floor.y, floor.z));
		look(context, server, floor.add(-0.6, 0.0, 4.2), floor.add(-0.6, 1.5, 0.0));
		context.takeScreenshot("gate_and_loom");
		server.runCommand("execute positioned %f %f %f run setblock ~-2 ~ ~1 minecraft:air".formatted(floor.x, floor.y, floor.z));
		look(context, server, floor.add(-0.5, 0.0, 1.5), middle);
		context.takeScreenshot("gate_close");
		look(context, server, floor.add(-1.5, 0.0, -4.0), middle);
		context.takeScreenshot("gate_back");
		look(context, server, floor.add(3.0, 0.0, 0.3), middle);
		context.takeScreenshot("gate_edge");
		server.runCommand("time set 18000");
		look(context, server, floor.add(-2.0, 0.0, 4.5), middle);
		context.takeScreenshot("gate_night");
		server.runCommand("time set 3000");
		context.runOnClient(c -> c.gui.hud.toggle());

		look(context, server, floor.add(0.0, 0.0, 2.5), middle);
		context.getInput().holdKeyFor(options -> options.keyUp, 20);
		context.waitFor(c -> c.level != null && MineWorld.of(c.level) == MineWorld.NATURA && c.gui.screen() == null, 1200);
		context.waitTicks(15);
		context.takeScreenshot("gate_arrival");
		context.runOnClient(c -> c.player.connection.sendCommand("mine leave"));
		context.waitFor(c -> c.level != null && MineWorld.of(c.level) == null && c.gui.screen() == null, 600);
		context.waitTicks(40);
		check(context, "The gate took the player again", context.computeOnClient(c -> MineWorld.of(c.level) == null));
		Vec3 back = context.computeOnClient(c -> c.player.position());
		check(context, "Came back to " + back, back.distanceTo(floor.add(0.0, 0.0, 1.6)) < 0.3);
		context.takeScreenshot("gate_back_home");
		context.runOnClient(c -> c.player.connection.sendCommand("mine join natura"));
		context.waitFor(c -> c.level != null && MineWorld.of(c.level) == MineWorld.NATURA && c.gui.screen() == null, 1200);
	}

	private static void use(ClientGameTestContext context) {
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(3);
	}

	private static void look(ClientGameTestContext context, TestServerContext server, Vec3 feet, Vec3 at) {
		Vec3 way = at.subtract(feet.add(0.0, 1.62, 0.0));
		double yaw = Math.toDegrees(Math.atan2(-way.x, way.z));
		double pitch = Math.toDegrees(-Math.atan2(way.y, way.horizontalDistance()));
		server.runCommand("tp @a %f %f %f %f %f".formatted(feet.x, feet.y, feet.z, yaw, pitch));
		context.waitTicks(8);
	}

	private static void hover(ClientGameTestContext context, int slotX, int slotY) {
		moveTo(context, slotX + 8, slotY + 8);
		context.waitTicks(3);
	}

	private static void fill(ClientGameTestContext context) {
		moveTo(context, 142, 96);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
	}

	/** @param x on the screen of the loom, whose size is 176 x 212, with the book open on its left */
	private static void moveTo(ClientGameTestContext context, int x, int y) {
		double[] target = context.computeOnClient(c -> {
			double scale = c.getWindow().getGuiScale();
			return new double[] {((c.gui.screen().width - 176) / 2 + 59 + x) * scale, ((c.gui.screen().height - 212) / 2 + y) * scale};
		});
		context.getInput().setCursorPos(target[0], target[1]);
	}

	private static void check(ClientGameTestContext context, String message, boolean condition) {
		if (!condition) {
			context.takeScreenshot("loom_failed");
			throw new AssertionError(message);
		}
	}
}
