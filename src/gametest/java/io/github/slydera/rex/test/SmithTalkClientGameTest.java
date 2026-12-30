package io.github.slydera.rex.test;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.client.smith.SmithTalk;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.smith.BlacksmithEntity;
import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.Smith;
import io.github.slydera.rex.smith.SmithPayloads;
import io.github.slydera.rex.smith.WareRecipe;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.locale.Language;
import net.minecraft.world.phys.Vec3;

/** Talks with the blacksmith as a player does, in a room like theirs, with pictures of every shot to look at by eye. */
public class SmithTalkClientGameTest implements FabricClientGameTest {
	/** Longer than any line takes to type. */
	private static final int TYPED = 190;

	private int x;
	private int y;
	private int z;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		texts();

		// The first talk is only once in every world
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			this.prepare(context, singleplayer);
			this.firstTalk(context, singleplayer.getServer());
			this.visits(context, singleplayer.getServer());
			this.forging(context, singleplayer.getServer());
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			this.prepare(context, singleplayer);
			this.windows(context, singleplayer.getServer());
			this.endings(context, singleplayer.getServer());
		}
	}

	private void prepare(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		TestServerContext server = singleplayer.getServer();
		context.getInput().resizeWindow(1280, 720);

		for (String rule : new String[] {"send_command_feedback false", "advance_time false", "spawn_mobs false", "immediate_respawn false", "fire_spread_radius_around_player 0"}) {
			server.runCommand("gamerule minecraft:" + rule);
		}

		server.runCommand("kill @e[type=!player]");
		server.runCommand("gamemode survival @a");
		context.waitTicks(20);
		this.room(context, server);
		singleplayer.getConnection().waitForChunksRender();
	}

	/** Every line and answer is in the language file, with names of materials that exist, and the talk never leads nowhere. */
	private static void texts() {
		for (String key : SmithTalk.texts()) {
			if (!Language.getInstance().has(key)) {
				throw new AssertionError("No text " + key);
			}

			Matcher marks = Pattern.compile("\\{@(\\w+)}").matcher(Language.getInstance().getOrDefault(key));

			while (marks.find()) {
				String material = marks.group(1);

				if (WareRecipe.ALL.stream().flatMap(recipe -> recipe.materials().stream()).noneMatch(one -> one.id().equals(material))) {
					throw new AssertionError("No material " + material + " in " + key);
				}
			}
		}
	}

	/** One as the blacksmith has it: the anvil in front of them, the fire behind, 7 blocks to the door. They look to the east. */
	private void room(ClientGameTestContext context, TestServerContext server) {
		Vec3 ground = context.computeOnClient(c -> Vec3.atBottomCenterOf(c.player.blockPosition()));
		this.x = (int) Math.floor(ground.x);
		this.y = (int) Math.floor(ground.y);
		this.z = (int) Math.floor(ground.z);
		this.fill(server, -5, -1, -5, 9, 6, 5, "stone_bricks");
		this.fill(server, -4, 0, -4, 8, 4, 4, "air");
		this.fill(server, -4, -1, -4, 8, -1, 4, "spruce_planks");
		this.fill(server, -4, 5, -4, 8, 5, 4, "dark_oak_planks");
		this.fill(server, -4, 0, -2, -3, 4, 2, "deepslate_bricks");
		this.fill(server, -3, 1, -1, -3, 2, 1, "air");
		this.fill(server, -4, 1, -1, -4, 2, 1, "magma_block");
		this.fill(server, -3, 0, -1, -3, 0, 1, "netherrack");
		this.fill(server, -3, 1, -1, -3, 1, 1, "fire");
		this.fill(server, -3, 0, -3, -3, 1, -3, "blast_furnace[facing=east,lit=true]");
		this.fill(server, 2, 0, 4, 2, 1, 4, "barrel");
		this.fill(server, 0, 4, -3, 0, 4, -3, "lantern[hanging=true]");
		this.fill(server, 4, 4, 3, 4, 4, 3, "lantern[hanging=true]");
		this.fill(server, 4, 4, -3, 4, 4, -3, "lantern[hanging=true]");
		this.fill(server, 1, 0, 0, 1, 0, 0, "anvil[facing=north]");
		this.fill(server, 9, 0, 0, 9, 1, 0, "air");
		server.runCommand("summon rex:blacksmith %d.5 %d %d.5 {Rotation:[-90f,0f]}".formatted(this.x, this.y, this.z));
		context.waitTicks(5);

		if (context.computeOnClient(c -> c.getEntityRenderDispatcher().getRenderer(c.level.getEntitiesOfClass(BlacksmithEntity.class, c.player.getBoundingBox().inflate(20.0)).getFirst()) instanceof NoopRenderer)) {
			// Nobody has drawn the blacksmith yet
			server.runCommand("summon villager %d.45 %d %d.5 {Rotation:[-90f,0f],NoAI:1b,Silent:1b,Invulnerable:1b,VillagerData:{profession:\"minecraft:weaponsmith\",level:5,type:\"minecraft:plains\"}}".formatted(this.x, this.y, this.z));
		}

		context.waitTicks(10);
	}

	private void fill(TestServerContext server, int x1, int y1, int z1, int x2, int y2, int z2, String block) {
		server.runCommand("fill %d %d %d %d %d %d minecraft:%s".formatted(this.x + x1, this.y + y1, this.z + z1, this.x + x2, this.y + y2, this.z + z2, block));
	}

	private void firstTalk(ClientGameTestContext context, TestServerContext server) {
		this.stand(context, server, 2.9, 0.4);
		context.takeScreenshot("smith_talk_00_before");
		Look before = look(context);
		this.use(context);
		check(context, running(context), "The talk did not start");
		check(context, context.computeOnClient(c -> c.gui.hud.isHidden() && !c.isPaused()), "The HUD is there, or the game is paused");

		for (int i = 1; i <= 4; i++) {
			context.waitTicks(5);
			context.takeScreenshot("smith_talk_01_flight_" + i);
		}

		context.waitTicks(20);
		context.takeScreenshot("smith_talk_02_typing");
		// The first click completes the line, the second goes on
		click(context);
		context.waitTicks(4);
		context.takeScreenshot("smith_talk_03_complete");
		click(context);
		this.readAll(context, "04_glow");
		context.takeScreenshot("smith_talk_04_answers");
		// The mouse on the second one
		int[] place = context.computeOnClient(c -> SmithTalk.moment().answers().get(1));
		int scale = context.computeOnClient(c -> c.getWindow().getGuiScale());
		context.getInput().setCursorPos(place[0] * scale, place[1] * scale);
		context.waitTicks(3);
		context.takeScreenshot("smith_talk_05_hover");
		click(context);
		check(context, "hello.work.1".equals(line(context)), "The answer led to " + line(context));
		this.readAll(context, "06_name");
		press(context, InputConstants.KEY_SPACE);

		for (int i = 1; i <= 3; i++) {
			this.readAll(context, "07_kingdom_" + i);

			if (i < 3) {
				press(context, InputConstants.KEY_SPACE);
			}
		}

		press(context, InputConstants.KEY_1);
		this.readAll(context, "08_where");
		press(context, InputConstants.KEY_RETURN);
		this.readAll(context, "09_fire");
		press(context, InputConstants.KEY_RETURN);

		for (int i = 1; i <= 3; i++) {
			this.readAll(context, "10_ravager_" + i);

			if (i < 3) {
				press(context, InputConstants.KEY_RETURN);
			}
		}

		// With the arrow keys
		press(context, InputConstants.KEY_DOWN);
		press(context, InputConstants.KEY_DOWN);
		context.waitTicks(2);
		press(context, InputConstants.KEY_RETURN);
		check(context, line(context).startsWith("ravager."), "The arrow keys led to " + line(context));
		this.readAll(context, "11_answer");
		press(context, InputConstants.KEY_RETURN);

		for (int i = 1; i <= 3; i++) {
			this.readAll(context, "12_materials_" + i);
			check(context, !met(context), "The blacksmith knows the player too early");
			press(context, InputConstants.KEY_RETURN);
		}

		context.waitTicks(4);
		context.takeScreenshot("smith_talk_13_flight_back");
		context.waitFor(c -> !SmithTalk.isRunning());
		context.runOnClient(c -> c.gui.setScreen(null));
		context.waitTicks(2);
		context.takeScreenshot("smith_talk_14_after");
		check(context, met(context), "The blacksmith does not know the player");
		this.normal(context);
		Look after = look(context);
		check(context, before.eyes.distanceTo(after.eyes) < 0.01, "The player has moved");
	}

	private void visits(ClientGameTestContext context, TestServerContext server) {
		// Nothing in the bag
		this.stand(context, server, 2.8, -0.8);
		this.use(context);
		check(context, line(context).startsWith("greet.empty"), "The greeting is " + line(context));
		context.waitTicks(16);
		this.readAll(context, "20_greeting_empty");
		press(context, InputConstants.KEY_2);
		this.readAll(context, "21_topics");

		// All of the stories
		for (int topic = 0; topic < 4; topic++) {
			press(context, InputConstants.KEY_1 + topic);

			for (int i = 1; i <= 3; i++) {
				this.readAll(context, "22_topic_" + (topic + 1) + "_" + i);
				press(context, InputConstants.KEY_RETURN);
			}

			check(context, line(context).equals("again.1"), "After the story comes " + line(context));

			if (topic < 3) {
				this.readAll(context, null);
				press(context, InputConstants.KEY_2);
				this.readAll(context, null);
			}
		}

		this.readAll(context, "23_again");
		press(context, InputConstants.KEY_3);
		this.readAll(context, "24_bye");
		// It ends by itself
		context.waitFor(c -> !SmithTalk.isRunning());
		this.normal(context);

		// Esc leaves
		server.runCommand("give @a minecraft:cobblestone 3");
		server.runCommand("give @a minecraft:quartz_block");
		this.use(context);
		check(context, line(context).startsWith("greet.plain"), "The greeting is " + line(context));
		context.waitTicks(20);
		press(context, InputConstants.KEY_ESCAPE);
		context.waitFor(c -> !SmithTalk.isRunning());
		this.normal(context);

		server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(player -> Smith.giveMaterials(player, Pickaxe.STONE_RAVAGER)));
		context.waitTicks(5);
		this.use(context);
		check(context, line(context).startsWith("greet.complete"), "The greeting is " + line(context));
		press(context, InputConstants.KEY_ESCAPE);
		context.waitFor(c -> !SmithTalk.isRunning());
	}

	private void forging(ClientGameTestContext context, TestServerContext server) {
		this.stand(context, server, 2.9, 0.4);
		server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(player -> Smith.forge(player, Pickaxe.STONE_RAVAGER.id)));
		context.waitFor(c -> SmithTalk.isRunning());

		for (int tick : new int[] {8, 6, 11, 11, 13, 4, 10, 10, 20, 40}) {
			context.waitTicks(tick);
			int at = context.computeOnClient(c -> SmithTalk.moment().ticks());
			context.takeScreenshot("smith_forge_%03d".formatted(at));
		}

		context.waitFor(c -> !SmithTalk.isRunning());
		this.normal(context);

		// Two clicks skip it
		server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(player -> ServerPlayNetworking.send(player, new SmithPayloads.Forged(Pickaxe.STONE_RAVAGER.id))));
		context.waitFor(c -> SmithTalk.isRunning());
		context.waitTicks(10);
		click(context);
		context.waitTicks(20);
		click(context);
		context.waitTicks(20);
		check(context, !running(context), "The clicks did not end the scene");
	}

	/** Small and large windows, also while a talk is on. */
	private void windows(ClientGameTestContext context, TestServerContext server) {
		this.stand(context, server, 2.9, 0.4);
		int[][] sizes = {{640, 480, 2}, {1920, 1080, 2}, {1920, 1080, 3}, {1920, 1080, 4}};
		context.getInput().resizeWindow(1280, 720);

		for (int[] size : sizes) {
			String name = size[0] + "_scale_" + size[2];
			this.use(context);
			context.waitTicks(20);
			context.getInput().resizeWindow(size[0], size[1]);
			context.runOnClient(c -> c.options.guiScale().set(size[2]));
			context.waitTicks(2);
			check(context, running(context), "Another size of the window ended the talk");
			press(context, InputConstants.KEY_RETURN);
			press(context, InputConstants.KEY_RETURN);
			this.readAll(context, "30_answers_" + name);
			press(context, InputConstants.KEY_1);
			// On to the longest line
			for (int i = 0; i < 12 && !line(context).equals("ravager.2"); i++) {
				this.readAll(context, null);
				press(context, InputConstants.KEY_RETURN);

				if (line(context).equals("kingdom.3")) {
					this.readAll(context, null);
					press(context, InputConstants.KEY_2);
				}
			}

			this.readAll(context, "31_long_" + name);
			context.runOnClient(c -> c.gui.setScreen(null));
			context.waitTicks(2);
			this.normal(context);
			server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(player -> ServerPlayNetworking.send(player, new SmithPayloads.Forged(Pickaxe.STONE_RAVAGER.id))));
		context.waitFor(c -> SmithTalk.isRunning());
			context.waitTicks(118);
			context.takeScreenshot("smith_forge_" + name);
			context.runOnClient(c -> c.gui.setScreen(null));
		}

		context.runOnClient(c -> c.options.guiScale().set(0));
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(2);
	}

	private void endings(ClientGameTestContext context, TestServerContext server) {
		// Skipped: the blacksmith knows the player anyway
		check(context, !met(context), "The test is wrong");
		this.use(context);
		context.waitTicks(6);
		press(context, InputConstants.KEY_ESCAPE);
		context.waitFor(c -> !SmithTalk.isRunning());
		context.runOnClient(c -> c.gui.setScreen(null));
		check(context, met(context), "A skipped talk does not count");
		this.normal(context);

		// Seen from behind, the view is the same again
		context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(3);
		context.takeScreenshot("smith_talk_40_behind_before");
		this.use(context);
		context.waitTicks(60);
		press(context, InputConstants.KEY_ESCAPE);
		context.waitFor(c -> !SmithTalk.isRunning());
		context.waitTicks(2);
		context.takeScreenshot("smith_talk_41_behind_after");
		check(context, context.computeOnClient(c -> c.options.getCameraType() == CameraType.THIRD_PERSON_BACK && c.gameRenderer.mainCamera().isDetached()), "The view is another one");
		context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));

		// Close to a wall and beside the smith
		this.stand(context, server, 0.4, 2.2);
		this.use(context);
		context.waitTicks(60);
		context.takeScreenshot("smith_talk_42_beside");
		press(context, InputConstants.KEY_ESCAPE);
		context.waitFor(c -> !SmithTalk.isRunning());

		// Sent away
		this.stand(context, server, 2.9, 0.4);
		this.use(context);
		context.waitTicks(30);
		server.runCommand("tp @a %d %d %d".formatted(this.x + 40, this.y + 3, this.z));
		context.waitTicks(4);
		check(context, !running(context), "The talk goes on far away");
		this.normal(context);

		// Hurt
		this.stand(context, server, 2.9, 0.4);
		this.use(context);
		context.waitTicks(30);
		server.runCommand("damage @p 2");
		context.waitTicks(4);
		check(context, !running(context), "The talk goes on while the player is hurt");
		this.normal(context);

		// The blacksmith is gone
		this.stand(context, server, 2.9, 0.4);
		this.use(context);
		context.waitTicks(10);
		server.runCommand("kill @e[type=rex:blacksmith]");
		context.waitTicks(8);
		check(context, !running(context), "The talk goes on without the blacksmith");
		this.normal(context);

		// Dead
		server.runCommand("summon rex:blacksmith %d.5 %d %d.5 {Rotation:[-90f,0f]}".formatted(this.x, this.y, this.z));
		context.waitTicks(5);
		this.stand(context, server, 2.9, 0.4);
		this.use(context);
		context.waitTicks(30);
		server.runCommand("kill @a");
		context.waitForScreen(DeathScreen.class);
		check(context, !running(context), "The talk goes on after death");
		context.runOnClient(c -> c.player.respawn());
		context.waitFor(c -> c.player != null && c.player.isAlive() && c.gui.screen() == null);
		context.waitTicks(5);
		this.normal(context);
	}

	/** Waits until the line is there, and takes a picture. */
	private void readAll(ClientGameTestContext context, String picture) {
		context.waitFor(c -> SmithTalk.moment().complete(), TYPED);
		context.waitTicks(9);

		if (picture != null) {
			context.takeScreenshot("smith_talk_" + picture);
		}
	}

	/** Nothing of the scene is left: the camera is in the player's eyes, and the HUD is back. */
	private void normal(ClientGameTestContext context) {
		context.waitTicks(2);
		check(context, context.computeOnClient(c -> !c.gui.hud.isHidden() && c.options.getCameraType() == CameraType.FIRST_PERSON
				&& !c.gameRenderer.mainCamera().isDetached() && c.gui.screen() == null), "The HUD or the view is not back");
		Look look = look(context);
		check(context, look.camera.distanceTo(look.eyes) < 0.35, "The camera is " + look.camera + " and the eyes " + look.eyes);
		check(context, Math.abs(look.fov - context.computeOnClient(c -> c.options.fov().get())) < 8.0F, "The angle of view is " + look.fov);
		check(context, context.computeOnClient(c -> c.level.getEntitiesOfClass(BlacksmithEntity.class, c.player.getBoundingBox().inflate(20.0)).stream()
				.allMatch(smith -> smith.gesture() == BlacksmithEntity.Gesture.WORK)), "The blacksmith does not work again");
	}

	private record Look(Vec3 camera, Vec3 eyes, float fov) {
	}

	private static Look look(ClientGameTestContext context) {
		return context.computeOnClient(c -> new Look(c.gameRenderer.mainCamera().position(), c.player.getEyePosition(), c.gameRenderer.mainCamera().getFov()));
	}

	/** So many blocks in front of the blacksmith and to their right, with the eyes on them. */
	private void stand(ClientGameTestContext context, TestServerContext server, double forward, double right) {
		Vec3 at = new Vec3(this.x + 0.5 + forward, this.y, this.z + 0.5 + right);
		Vec3 way = new Vec3(this.x + 0.5, this.y + 1.35, this.z + 0.5).subtract(at.add(0.0, 1.62, 0.0));
		server.runCommand("tp @a %.2f %.2f %.2f %.2f %.2f".formatted(at.x, at.y, at.z, Math.toDegrees(Math.atan2(-way.x, way.z)), -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()))));
		context.waitTicks(6);
	}

	private void use(ClientGameTestContext context) {
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(1);
		check(context, running(context), "A click on the blacksmith does nothing");
	}

	private static boolean running(ClientGameTestContext context) {
		return context.computeOnClient(c -> SmithTalk.isRunning());
	}

	private static String line(ClientGameTestContext context) {
		return context.computeOnClient(c -> SmithTalk.moment().line());
	}

	private static boolean met(ClientGameTestContext context) {
		return context.computeOnClient(c -> Smith.state(c.player).hasMet(Shop.SMITH));
	}

	private static void press(ClientGameTestContext context, int key) {
		context.getInput().pressKey(key);
		context.waitTick();
	}

	private static void click(ClientGameTestContext context) {
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTick();
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("smith_talk_failed");
			throw new AssertionError(problem);
		}
	}
}
