package io.github.slydera.rex.test;

import java.util.List;
import java.util.Locale;

import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.world.entity.EntityTypes;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Takes screenshots of the Prism of Chaos and its effects, to look at by eye. */
public class PrismClientGameTest implements FabricClientGameTest {
	private static final List<String> MESHES = List.of("shard", "orb", "prism", "pyramid", "beam");
	private static final int[] TINTS = {0xFF5577, 0x55CCFF, 0xFFFFFF, 0xBB66FF, 0x66FF99};
	private static final int FLOOR = 100;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder()
				.adjustSettings(creator -> creator.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE)).create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("time set 2000");
			server.runCommand("fill -12 %1$d -12 12 %1$d 12 minecraft:gray_concrete".formatted(FLOOR));
			server.runCommand("fill -12 %d 9 12 %d 9 minecraft:gray_concrete".formatted(FLOOR, FLOOR + 7));
			server.runCommand("tp @a 0.5 %d 0.5 0 0".formatted(FLOOR + 1));
			server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
			server.runCommand("item replace entity @a hotbar.1 with minecraft:diamond_pickaxe");
			context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
			context.waitTicks(40);
			singleplayer.getConnection().waitForChunksRender();
			context.runOnClient(client -> client.gui.hud.getChat().clearMessages(true));

			context.takeScreenshot("prism_first_person");
			camera(context, CameraType.THIRD_PERSON_BACK);
			context.takeScreenshot("prism_third_person_back");
			camera(context, CameraType.THIRD_PERSON_FRONT);
			context.takeScreenshot("prism_third_person_front");

			// The same view with a vanilla pickaxe, to compare size and grip
			context.runOnClient(client -> client.player.getInventory().setSelectedSlot(1));
			context.waitTicks(20);
			context.takeScreenshot("vanilla_third_person_front");
			camera(context, CameraType.FIRST_PERSON);

			// Mannequins hold both tools the way players do, seen from the side and at an angle
			server.runCommand("item replace entity @a hotbar.0 with minecraft:air");
			context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
			mannequin(server, 2.4, 90, "rex:prism_of_chaos");
			mannequin(server, 0.5, 90, "minecraft:diamond_pickaxe");
			mannequin(server, -1.4, 135, "rex:prism_of_chaos");
			context.waitTicks(20);
			context.takeScreenshot("prism_held_side");
			server.runCommand("kill @e[type=minecraft:mannequin]");
			context.waitTicks(60);
			server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");

			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(5);
			context.takeScreenshot("prism_inventory");
			// Over the first hotbar slot
			context.getInput().setCursorPos(265, 342);
			context.waitTicks(2);
			context.takeScreenshot("prism_tooltip");
			context.setScreen(() -> null);

			server.runCommand("item replace entity @a weapon.offhand with rex:prism_of_chaos");
			context.waitTicks(20);
			context.takeScreenshot("prism_off_hand");
			server.runCommand("item replace entity @a weapon.offhand with minecraft:air");
			server.runCommand("clear @a");

			// Each effect sits exactly in a one block box above a pillar
			for (int i = 0; i < MESHES.size(); i++) {
				int x = 4 - i * 2;
				server.runCommand("setblock %d %d 5 minecraft:black_concrete".formatted(x, FLOOR + 1));
				boolean fromFloor = MESHES.get(i).equals("pyramid");
				summon(server, MESHES.get(i), TINTS[i], x + 0.5, FLOOR + (fromFloor ? 2.0 : 2.5), MESHES.get(i).equals("beam") ? 5.0 : 5.5, 1.0F, 1.0F, 1.0F);
			}

			// A stretched beam must run from the face of the near block to the face of the far one
			server.runCommand("setblock 5 %d 2 minecraft:gold_block".formatted(FLOOR + 1));
			server.runCommand("setblock 5 %d 6 minecraft:gold_block".formatted(FLOOR + 1));
			summon(server, "beam", 0xFF66FF, 5.5, FLOOR + 1.5, 3.0, 0.3F, 0.3F, 3.0F);
			// An unknown mesh must draw nothing
			summon(server, "no_such_mesh", 0xFFFFFF, 0.5, FLOOR + 3.5, 5.5, 1.0F, 1.0F, 1.0F);
			server.runCommand("summon minecraft:item -3 %d 3 {Item:{id:\"rex:prism_of_chaos\",count:1},PickupDelay:32767s}".formatted(FLOOR + 1));
			server.runCommand("summon minecraft:item_frame 0 %1$d 8 {Facing:2b,block_pos:[I;0,%1$d,8],Item:{id:\"rex:prism_of_chaos\",count:1}}".formatted(FLOOR + 5));
			singleplayer.getConnection().waitForClientboundEntityUpdates(EntityTypes.ITEM_DISPLAY);
			context.waitTicks(20);
			context.takeScreenshot("prism_effects");
			server.runCommand("tp @a 0.5 %d 1.5 0 25".formatted(FLOOR + 3));
			context.waitTicks(20);
			context.takeScreenshot("prism_effects_above");

			server.runCommand("tp @a 9.5 %d 4.5 90 10".formatted(FLOOR + 1));
			context.waitTicks(20);
			context.takeScreenshot("prism_beam_span");

			// Lit layers must darken at night while the glowing ones do not
			server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos[minecraft:enchantment_glint_override=true]");
			server.runCommand("time set 18000");
			context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
			context.waitTicks(20);
			camera(context, CameraType.THIRD_PERSON_FRONT);
			context.takeScreenshot("prism_night_enchanted");
			camera(context, CameraType.FIRST_PERSON);

			abilities(context, server);
		}
	}

	/** Every ability at work in a wall of stone and ore, then real mining with the mouse in survival. */
	private static void abilities(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("kill @e[type=!minecraft:player]");
		server.runCommand("time set 6000");
		server.runCommand("clear @a");
		server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
		server.runCommand("gamemode survival @a");

		wall(context, server);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(20);
		camera(context, CameraType.THIRD_PERSON_FRONT);
		context.takeScreenshot("trapped");
		context.waitTicks(44);
		context.takeScreenshot("trap_shatters");
		camera(context, CameraType.FIRST_PERSON);

		for (String name : List.of("refraction", "shotgun", "prism_beam", "burst", "pyramid")) {
			wall(context, server);
			server.runCommand("execute as @p run rex ability " + name);

			for (int shot = 0; shot < 3; shot++) {
				context.waitTicks(name.equals("prism_beam") ? 14 : shot == 0 ? 6 : 10);
				context.takeScreenshot("ability_" + name + "_" + shot);
			}

			context.waitTicks(name.equals("burst") ? 180 : 60);
			context.takeScreenshot("ability_" + name + "_after");
		}

		wall(context, server);
		context.getInput().holdKeyFor(options -> options.keyAttack, 60);
		context.takeScreenshot("mining_survival");
		context.waitTicks(60);

		camera(context, CameraType.THIRD_PERSON_FRONT);
		context.waitTicks(30);
		server.runCommand("execute as @p run rex charge");
		context.waitTicks(10);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(30);
		context.takeScreenshot("chaotized");
		camera(context, CameraType.FIRST_PERSON);
	}

	private static void wall(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("fill -12 %d -12 12 %d 12 minecraft:air".formatted(FLOOR - 4, FLOOR + 12));
		server.runCommand("fill -12 %d -12 12 %d 4 minecraft:deepslate".formatted(FLOOR - 4, FLOOR));
		server.runCommand("fill -12 %d 5 12 %d 12 minecraft:stone".formatted(FLOOR - 4, FLOOR + 9));

		for (int i = 0; i < 14; i++) {
			server.runCommand("setblock %d %d 5 minecraft:%s".formatted(-6 + i * 5 % 13, FLOOR + 1 + i * 3 % 7, i % 2 == 0 ? "diamond_ore" : "gold_ore"));
		}

		server.runCommand("tp @a 0.5 %d 1.5 0 -5".formatted(FLOOR + 1));
		context.waitTicks(20);
	}

	private static void camera(ClientGameTestContext context, CameraType type) {
		context.runOnClient(client -> client.options.setCameraType(type));
		context.waitTicks(2);
	}

	private static void mannequin(TestServerContext server, double x, int yaw, String item) {
		server.runCommand(String.format(
				Locale.ROOT, "summon minecraft:mannequin %s %d 3.5 {Rotation:[%df,0f],NoGravity:1b,equipment:{mainhand:{id:\"%s\",count:1}}}", x, FLOOR + 1, yaw, item
		));
	}

	private static void summon(TestServerContext server, String mesh, int tint, double x, double y, double z, float scaleX, float scaleY, float scaleZ) {
		server.runCommand(String.format(
				Locale.ROOT,
				"summon minecraft:item_display %s %s %s {item:{id:\"rex:prism_effect\",count:1,components:{\"minecraft:custom_model_data\":"
						+ "{strings:[\"%s\"],colors:[%d]}}},item_display:\"none\",transformation:{translation:[0f,0f,0f],"
						+ "left_rotation:[0f,0f,0f,1f],scale:[%sf,%sf,%sf],right_rotation:[0f,0f,0f,1f]}}",
				x, y, z, mesh, tint, scaleX, scaleY, scaleZ
		));
	}
}
