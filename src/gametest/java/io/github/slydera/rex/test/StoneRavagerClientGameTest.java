package io.github.slydera.rex.test;

import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.options.PlayerOptions;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

/** Takes screenshots of the Stone Ravager from every side, to look at by eye, and mines with it. */
public class StoneRavagerClientGameTest implements FabricClientGameTest {
	private static final int FLOOR = 100;
	private static final String ITEM = "rex:stone_ravager";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			context.getInput().resizeWindow(1280, 720);
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:show_advancement_messages false");
			server.runCommand("time set 3000");
			server.runCommand("gamemode survival @a");
			server.runCommand("item replace entity @a hotbar.0 with " + ITEM);
			context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
			scene(context, server);
			singleplayer.getConnection().waitForChunksRender();
			mines(context, server);
			looks(context, server);
			grips(context, server);
			still(context);
			menu(context);
		}
	}

	/** A floor of grass and a wall of stone, 3 blocks in front of the player. */
	private static void scene(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("fill -12 %1$d -12 12 %1$d 12 minecraft:grass_block".formatted(FLOOR));
		server.runCommand("fill -12 %d 3 12 %d 8 minecraft:stone".formatted(FLOOR + 1, FLOOR + 7));
		server.runCommand("tp @a 0.5 %d 0.5 0 0".formatted(FLOOR + 1));
		context.waitTicks(20);
	}

	private static void looks(ClientGameTestContext context, TestServerContext server) {
		scene(context, server);
		screenshot(context, "ravager_hand");
		// It breaks stone in between, as players see it
		context.getInput().holdKey(options -> options.keyAttack);

		for (int i = 1; i <= 5; i++) {
			context.waitTick();
			screenshot(context, "ravager_swing_" + i);
		}

		context.getInput().releaseKey(options -> options.keyAttack);
		server.runCommand("item replace entity @a weapon.offhand with " + ITEM);
		server.runCommand("item replace entity @a hotbar.1 with minecraft:diamond_pickaxe");
		context.waitTicks(20);
		screenshot(context, "ravager_off_hand");
		context.runOnClient(client -> client.player.getInventory().setSelectedSlot(1));
		server.runCommand("item replace entity @a weapon.offhand with minecraft:air");
		context.waitTicks(20);
		screenshot(context, "ravager_vanilla_hand");
		context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
		context.waitTicks(20);
		server.runCommand("tp @a 0.5 %d -3.5 0 0".formatted(FLOOR + 1));

		for (CameraType type : new CameraType[] {CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_FRONT}) {
			context.runOnClient(client -> client.options.setCameraType(type));
			context.waitTicks(15);
			screenshot(context, "ravager_" + type.name().toLowerCase(Locale.ROOT));
		}

		context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
		server.runCommand("clear @a");

		// Held by others, on the ground and in an item frame
		mannequin(server, 2.0, 90);
		mannequin(server, -0.3, 135);
		mannequin(server, -2.0, 180);
		server.runCommand("summon minecraft:item 3.7 %d 0.5 {Item:{id:\"%s\",count:1},PickupDelay:32767s}".formatted(FLOOR + 1, ITEM));
		server.runCommand("summon minecraft:item_frame 0 %1$d 2 {Facing:2b,block_pos:[I;0,%1$d,2],Item:{id:\"%2$s\",count:1}}".formatted(FLOOR + 4, ITEM));
		context.waitTicks(20);
		screenshot(context, "ravager_around");
		server.runCommand("kill @e[type=!minecraft:player]");

		server.runCommand("item replace entity @a hotbar.0 with " + ITEM);
		server.runCommand("item replace entity @a hotbar.1 with minecraft:diamond_pickaxe");
		server.runCommand("item replace entity @a hotbar.2 with rex:prism_of_chaos");
		context.waitTicks(10);
		context.getInput().pressKey(options -> options.keyInventory);
		context.waitTicks(5);

		for (int scale : new int[] {2, 3}) {
			context.runOnClient(client -> client.options.guiScale().set(scale));
			context.waitTicks(5);
			screenshot(context, "ravager_inventory_scale_" + scale);
		}

		context.setScreen(() -> null);
	}

	/** With the attack key held: stone takes more than a tick, but not many, and the tunnel goes along. */
	private static void mines(ClientGameTestContext context, TestServerContext server) {
		// Low enough to look over it. Nothing was mined before, as Minecraft waits for 5 ticks after each block
		server.runCommand("setblock 0 %d 1 minecraft:stone".formatted(FLOOR + 1));
		context.waitTicks(10);
		BlockPos aimed = new BlockPos(0, FLOOR + 2, 3);
		context.getInput().holdKey(options -> options.keyAttack);
		int ticks = 0;

		while (!gone(server, aimed)) {
			context.waitTick();
			ticks++;
			check(context, ticks <= 4, "Stone takes too long");
		}

		context.getInput().releaseKey(options -> options.keyAttack);
		check(context, ticks > 1, "Stone breaks at a touch");
		context.waitTicks(3);
		screenshot(context, "ravager_mined");
		check(context, gone(server, aimed.below()), "The block below is still there");
		check(context, gone(server, aimed.south()) && gone(server, aimed.below().south()), "The blocks behind are still there");
		check(context, gone(server, new BlockPos(0, FLOOR + 1, 1)), "The block in front is still there");
		check(context, !gone(server, aimed.above()) && !gone(server, aimed.south().above()) && !gone(server, aimed.south(2)) && !gone(server, aimed.below().south(2)) && !gone(server, aimed.east()), "It mines too much");

		// On and on, through six blocks of stone
		scene(context, server);
		context.getInput().holdKey(options -> options.keyAttack);
		context.getInput().holdKeyFor(options -> options.keyUp, 60);
		context.getInput().releaseKey(options -> options.keyAttack);
		double z = context.computeOnClient(client -> client.player.getZ());
		check(context, z > 8.0, "The player only got to " + z);
	}

	/** Next to a diamond pickaxe: it has to be held the same way, in both hands, and from inside and outside. */
	private static void grips(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("clear @a");
		scene(context, server);

		for (String item : new String[] {"minecraft:diamond_pickaxe", ITEM}) {
			String name = item.substring(item.indexOf(':') + 1);

			for (String hand : new String[] {"mainhand", "offhand"}) {
				server.runCommand("tp @a 0.5 %d 0.5 0 0".formatted(FLOOR + 1));
				server.runCommand("clear @a");
				server.runCommand("item replace entity @a weapon." + hand + " with " + item);
				// An item comes up slowly after it was changed
				context.waitTicks(40);
				screenshot(context, "grip_" + name + "_" + hand);
				server.runCommand("tp @a 0.5 %d -3.5 0 0".formatted(FLOOR + 1));

				for (CameraType type : new CameraType[] {CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_FRONT}) {
					context.runOnClient(client -> client.options.setCameraType(type));
					context.waitTicks(10);
					screenshot(context, "grip_" + name + "_" + hand + "_" + type.name().toLowerCase(Locale.ROOT));
				}

				context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
			}

			// From the side
			server.runCommand("summon minecraft:mannequin 0.5 %d 1.5 {Rotation:[90f,0f],NoGravity:1b,equipment:{mainhand:{id:\"%s\",count:1}}}".formatted(FLOOR + 1, item));
			server.runCommand("clear @a");
			context.waitTicks(10);
			screenshot(context, "grip_" + name + "_side");
			server.runCommand("kill @e[type=!minecraft:player]");
			context.waitTicks(25);
		}

		server.runCommand("tp @a 0.5 %d 0.5 0 0".formatted(FLOOR + 1));
		server.runCommand("item replace entity @a hotbar.0 with " + ITEM);
		context.waitTicks(20);
	}

	/** The arm swings, unless the player doesn't want it to. */
	private static void still(ClientGameTestContext context) {
		check(context, swing(context) > 0.0F, "The arm doesn't swing");
		context.runOnClient(client -> PlayerOptions.choose(List.of(Option.SWING), false));
		check(context, swing(context) == 0.0F, "The arm still swings");
		screenshot(context, "ravager_still");
		context.runOnClient(client -> PlayerOptions.choose(List.of(Option.SWING), true));
	}

	/** The most that the arm has swung while mining. */
	private static float swing(ClientGameTestContext context) {
		float most = 0.0F;
		context.waitTicks(10);
		context.getInput().holdKey(options -> options.keyAttack);

		for (int i = 0; i < 8; i++) {
			context.waitTick();
			most = Math.max(most, context.computeOnClient(client -> client.player.getSwingAnimation(1.0F)));
		}

		screenshot(context, "ravager_swing_" + (most > 0.0F ? "on" : "off"));
		context.getInput().releaseKey(options -> options.keyAttack);
		return most;
	}

	private static void menu(ClientGameTestContext context) {
		context.runOnClient(client -> client.options.guiScale().set(3));
		context.getInput().pressKey(InputConstants.KEY_P);
		context.waitTicks(20);
		screenshot(context, "ravager_menu");

		// The picture of Tunnel through one round
		for (int i = 0; i < 8; i++) {
			context.waitTicks(5);
			screenshot(context, "ravager_menu_tunnel_" + i);
		}

		context.setScreen(() -> null);
	}

	private static boolean gone(TestServerContext server, BlockPos pos) {
		return !server.computeOnServer(minecraft -> minecraft.overworld().getBlockState(pos).is(Blocks.STONE));
	}

	private static void mannequin(TestServerContext server, double x, int yaw) {
		server.runCommand(String.format(Locale.ROOT, "summon minecraft:mannequin %s %d 0.5 {Rotation:[%df,0f],NoGravity:1b,equipment:{mainhand:{id:\"%s\",count:1}}}", x, FLOOR + 1, yaw, ITEM));
	}

	/** Without what earlier steps left on the screen. */
	private static void screenshot(ClientGameTestContext context, String name) {
		context.runOnClient(client -> {
			client.gui.toastManager().clear();
			client.gui.hud.getChat().clearMessages(true);
		});
		context.takeScreenshot(name);
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("ravager_failed");
			throw new AssertionError(problem);
		}
	}
}
