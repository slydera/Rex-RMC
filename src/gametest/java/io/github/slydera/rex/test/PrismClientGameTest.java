package io.github.slydera.rex.test;

import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Function;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import io.github.slydera.rex.Chaotization;
import io.github.slydera.rex.PrismConfig;
import io.github.slydera.rex.PrismState;
import io.github.slydera.rex.PrismVisuals;

/** Takes screenshots of the Prism of Chaos and its effects, to look at by eye. */
public class PrismClientGameTest implements FabricClientGameTest {
	private static final List<String> MESHES = List.of("shard", "orb", "prism", "pyramid", "beam");
	private static final int[] TINTS = {0xFF5577, 0x55CCFF, 0xFFFFFF, 0xBB66FF, 0x66FF99};
	private static final int FLOOR = 100;
	private static final Block[] ORES = {
			Blocks.DIAMOND_ORE, Blocks.GOLD_ORE, Blocks.EMERALD_ORE, Blocks.REDSTONE_ORE, Blocks.LAPIS_ORE, Blocks.AMETHYST_BLOCK
	};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder()
				.adjustSettings(creator -> creator.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE)).create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:show_advancement_messages false");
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

			circle(context, server);
			abilities(context, singleplayer, server);
		}
	}

	/** Every ability at work in a wall of stone and ore, then real mining with the mouse in survival. */
	private static void abilities(ClientGameTestContext context, TestSingleplayerContext singleplayer, TestServerContext server) {
		server.runCommand("kill @e[type=!minecraft:player]");
		server.runCommand("time set 6000");
		server.runCommand("clear @a");
		server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
		server.runCommand("gamemode survival @a");

		wall(context, server);
		context.getInput().pressKey(chaotizeKey());
		context.waitTicks(20);
		camera(context, CameraType.THIRD_PERSON_FRONT);
		screenshot(context, "trapped");
		context.waitTicks(44);
		screenshot(context, "trap_shatters");
		camera(context, CameraType.FIRST_PERSON);

		for (String name : List.of("refraction", "shotgun", "prism_beam", "burst", "pyramid")) {
			wall(context, server);
			assertEffects(server, name + " has not started", false);
			long start = gameTime(server);
			server.runCommand("execute as @p run rex ability " + name);

			for (int shot = 0; shot < 3; shot++) {
				context.waitTicks(name.equals("prism_beam") ? 14 : shot == 0 ? 6 : 10);
				screenshot(context, "ability_" + name + "_" + shot);

				if (shot == 0) {
					assertEffects(server, name + " is running", true);
				}
			}

			// By now every effect must have removed its displays
			int end = name.equals("burst") ? 165 : name.equals("pyramid") ? 40 : 90;
			context.waitTicks((int) Math.max(0, start + end - gameTime(server)));
			assertEffects(server, name + " started " + (gameTime(server) - start) + " ticks ago", false);
			screenshot(context, "ability_" + name + "_after");
		}

		gallery(context, singleplayer, server);

		tunnel(context, server);
		reach(context, server);

		wall(context, server);
		context.getInput().holdKeyFor(options -> options.keyAttack, 60);
		screenshot(context, "mining_survival");
		context.waitTicks(60);

		camera(context, CameraType.THIRD_PERSON_FRONT);
		context.waitTicks(30);
		server.runCommand("execute as @p run rex charge");
		context.waitTicks(10);
		context.getInput().pressKey(chaotizeKey());
		context.waitTicks(30);
		screenshot(context, "chaotized");
		camera(context, CameraType.FIRST_PERSON);
	}

	/** One block mined at eye level opens a way through the wall. */
	private static void tunnel(ClientGameTestContext context, TestServerContext server) {
		wall(context, server);
		server.runCommand("fill -12 %d 6 12 %d 12 minecraft:air".formatted(FLOOR + 1, FLOOR + 9));
		server.runCommand("gamemode survival @a");
		server.runCommand("clear @a");
		server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
		context.waitTicks(20);
		context.getInput().pressKey(options -> options.keyAttack);
		context.waitTicks(3);
		screenshot(context, "tunnel");
		context.getInput().holdKeyFor(options -> options.keyUp, 30);
		assertThat(server.computeOnServer(minecraft -> player(minecraft).getZ()) > 6.3, "The player can walk through after mining one block");
	}

	/** The wall is 8 blocks from the player's eyes: too far for an empty hand, but not for the pickaxe. */
	private static void reach(ClientGameTestContext context, TestServerContext server) {
		wall(context, server);
		server.runCommand("clear @a");
		server.runCommand("tp @a 0.5 %d -3.0 0 0".formatted(FLOOR + 1));
		context.waitTicks(20);
		assertThat(context.computeOnClient(client -> client.hitResult.getType()) == HitResult.Type.MISS, "An empty hand doesn't reach the wall");
		server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
		context.waitTicks(20);
		screenshot(context, "reach");
		context.getInput().pressKey(options -> options.keyAttack);
		context.waitTicks(3);
		assertThat(server.computeOnServer(minecraft -> minecraft.overworld().getBlockState(new BlockPos(0, FLOOR + 2, 5)).isAir()), "The pickaxe mines from 8 blocks away");

		// Looking over a small wall in front of the player
		server.runCommand("fill -1 %d -2 1 %d -2 minecraft:stone".formatted(FLOOR + 1, FLOOR + 1));
		server.runCommand("setblock 0 %d 5 minecraft:stone".formatted(FLOOR + 2));
		context.waitTicks(5);
		screenshot(context, "way_blocked");
		context.getInput().pressKey(options -> options.keyAttack);
		context.waitTicks(3);
		screenshot(context, "way_cleared");
		assertThat(server.computeOnServer(minecraft -> minecraft.overworld().getBlockState(new BlockPos(0, FLOOR + 1, -2)).isAir()), "The way in front of the player is clear");
	}

	/** The charge circle in each of its states, and the key that goes with it. */
	private static void circle(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("kill @e[type=!minecraft:player]");
		server.runCommand("time set 6000");
		server.runCommand("clear @a");
		server.runCommand("gamemode survival @a");
		wall(context, server);

		// An empty hand has no circle and no key
		setState(server, PrismState.INITIAL.withCharge(PrismConfig.CHAOS_REQUIREMENT_MAX));
		context.getInput().pressKey(chaotizeKey());
		context.waitTicks(5);
		assertThat(!state(server).chaotized(), "The key does nothing with an empty hand");
		screenshot(context, "circle_empty_hand");

		setState(server, PrismState.INITIAL);
		context.getInput().pressKey(chaotizeKey());
		context.waitTicks(5);
		assertThat(state(server).penalty() == 0, "The key traps nobody with an empty hand");
		server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
		context.waitTicks(20);
		screenshot(context, "circle_0");

		setState(server, PrismState.INITIAL.withTarget(24_680).withCharge(8_638));
		context.waitTicks(25);
		screenshot(context, "circle_35");

		for (int scale : new int[] {1, 3, 4}) {
			guiScale(context, scale);
			screenshot(context, "circle_35_scale_" + scale);
		}

		guiScale(context, 2);
		server.runCommand("scoreboard objectives add blocks dummy {\"text\":\"Blocks mined\"}");
		server.runCommand("scoreboard objectives setdisplay sidebar blocks");

		for (int i = 1; i <= 15; i++) {
			server.runCommand("scoreboard players set Miner%d blocks %d".formatted(i, i * 137));

			if (i == 4 || i == 15) {
				context.waitTicks(5);
				screenshot(context, "circle_sidebar_" + i);
			}
		}

		server.runCommand("scoreboard objectives remove blocks");
		setState(server, new PrismState(28_345, 30_000, 5_000, 0, 0, 0));
		context.waitTicks(25);
		screenshot(context, "circle_wide");

		setState(server, PrismState.INITIAL);

		// Held for a while: the key repeats, but the prism traps only once
		context.getInput().holdKey(chaotizeKey());
		int penalty = 0;

		for (int i = 0; i < 75; i++) {
			context.waitTick();
			context.runOnClient(client -> KeyMapping.click(chaotizeKey().getDefaultKey()));
			int now = state(server).penalty();
			assertThat(penalty == 0 || penalty == now, "Holding the key traps only once");
			penalty = now;
		}

		context.getInput().releaseKey(chaotizeKey());
		context.waitTick();
		assertThat(penalty > 0, "Pressing the key early traps the player");

		server.runCommand("execute as @p run rex charge");
		context.waitTicks(30);
		screenshot(context, "circle_ready");
		guiScale(context, 3);
		screenshot(context, "circle_ready_scale_3");
		guiScale(context, 2);
		server.runCommand("execute at @p run fill ~-4 ~-1 ~-4 ~4 ~8 ~8 minecraft:snow_block replace minecraft:stone");
		context.waitTicks(10);
		screenshot(context, "circle_ready_bright");

		// Creative mode: X with a number loads a hotbar and does nothing else
		server.runCommand("gamemode creative @a");
		context.waitTicks(5);
		context.getInput().holdKey(chaotizeKey());
		context.waitTicks(3);
		context.getInput().holdKeyFor(options -> options.keyHotbarSlots[8], 2);
		context.getInput().releaseKey(chaotizeKey());
		context.waitTicks(3);
		assertThat(!state(server).chaotized(), "Loading a hotbar does not chaotize");
		server.runCommand("gamemode survival @a");
		server.runCommand("clear @a");
		server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
		context.waitTicks(5);

		context.getInput().pressKey(chaotizeKey());
		context.waitTicks(3);
		assertThat(state(server).chaotized(), "One press chaotizes when charged");
		context.waitTicks(120);
		screenshot(context, "circle_chaotized");
		context.runOnClient(client -> client.player.getInventory().setSelectedSlot(3));
		context.waitTicks(20);
		screenshot(context, "circle_chaotized_other_item");
		context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
		setState(server, PrismState.INITIAL);
		context.waitTicks(20);
		screenshot(context, "circle_after");
	}

	/** In a window that is big enough for the scale. */
	private static void guiScale(ClientGameTestContext context, int scale) {
		context.getInput().resizeWindow(427 * Math.max(scale, 2), 240 * Math.max(scale, 2));
		context.runOnClient(client -> client.options.guiScale().set(scale));
		context.waitTicks(3);
	}

	private static KeyMapping chaotizeKey() {
		return KeyMapping.get(Chaotization.KEY);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static PrismState state(TestServerContext server) {
		return server.computeOnServer(minecraft -> PrismState.get(player(minecraft)));
	}

	private static void setState(TestServerContext server, PrismState state) {
		server.runOnServer(minecraft -> PrismState.set(player(minecraft), state));
	}

	private static void assertThat(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError("Not true: " + message);
		}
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
		context.runOnClient(client -> client.gui.hud.setOverlayMessage(Component.empty(), false));
	}

	/** Posed pictures of three abilities, with a fixed seed so that they come out much the same each time. */
	private static void gallery(ClientGameTestContext context, TestSingleplayerContext singleplayer, TestServerContext server) {
		double gamma = context.computeOnClient(client -> client.options.gamma().get());
		context.runOnClient(client -> {
			client.gui.hud.toggle();
			client.options.gamma().set(1.0);
		});

		// The ray zigzags between the side walls, up from the floor to the ceiling
		cave(server, 6, 7, -9, 9);
		pose(context, singleplayer, server, new Vec3(1.5, FLOOR + 1, -1.5), 68, -6, new Vec3(0.2, FLOOR + 5.1, -6.9), new Vec3(-1.4, FLOOR + 2.9, 4.0));
		start(server, "refraction", 1);
		context.waitTicks(12);
		context.takeScreenshot(galleryShot("gallery_light_refraction"));
		context.waitTicks(20);

		// The last orb is about to leave the prism
		cave(server, 8, 9, -8, 9);
		pose(context, singleplayer, server, new Vec3(0.5, FLOOR + 1, 0.5), 0, -40, new Vec3(-5.0, FLOOR + 5.5, -5.5), new Vec3(1.2, FLOOR + 3.6, 2.5));
		start(server, "burst", 4);
		context.waitTicks(62);
		context.takeScreenshot(galleryShot("gallery_prism_burst"));
		context.waitTicks(100);

		// Full height is reached for a moment only, before it gets narrower again
		cave(server, 12, 15, -11, 6);
		pose(context, singleplayer, server, new Vec3(0.5, FLOOR + 1, 0.5), 0, -35, new Vec3(-9.5, FLOOR + 6.0, -9.5), new Vec3(0.3, FLOOR + 6.3, 2.0));
		start(server, "pyramid", 1);
		context.waitTicks(14);
		context.takeScreenshot(galleryShot("gallery_pyramidical_rupture").withDeltaTicks(0.3F));
		context.waitTicks(20);

		build(server, pos -> Blocks.AIR.defaultBlockState());
		removeMannequins(server);
		context.runOnClient(client -> {
			client.setCameraEntity(client.player);
			client.gui.hud.toggle();
			client.options.gamma().set(gamma);
		});
	}

	/** A mannequin stands in for the player, who isn't drawn while the camera is elsewhere. */
	private static void pose(ClientGameTestContext context, TestSingleplayerContext singleplayer, TestServerContext server,
			Vec3 player, int yaw, int pitch, Vec3 camera, Vec3 target) {
		removeMannequins(server);
		// Drops of the picture before that didn't fit into the inventory
		server.runCommand("clear @a");
		server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
		server.runCommand("kill @e[type=minecraft:item]");
		server.runCommand(String.format(Locale.ROOT, "tp @a %s %s %s %d %d", player.x, player.y, player.z, yaw, pitch));
		server.runCommand(String.format(
				Locale.ROOT, "summon minecraft:mannequin %s %s %s {Rotation:[%df,%df],immovable:1b,hide_description:1b,equipment:{mainhand:{id:\"rex:prism_of_chaos\",count:1}}}",
				player.x, player.y, player.z, yaw, pitch
		));
		context.runOnClient(client -> {
			Vec3 look = target.subtract(camera);
			Entity eye = EntityTypes.MARKER.create(client.level, EntitySpawnReason.LOAD);
			eye.snapTo(camera.x, camera.y, camera.z, (float) Math.toDegrees(Mth.atan2(-look.x, look.z)), (float) Math.toDegrees(Mth.atan2(-look.y, look.horizontalDistance())));
			client.setCameraEntity(eye);
		});
		context.waitTicks(20);
		singleplayer.getConnection().waitForChunksRender();
	}

	/** At once, without the smoke of a dying one. */
	private static void removeMannequins(TestServerContext server) {
		server.runOnServer(minecraft -> minecraft.overworld().getEntities(EntityTypes.MANNEQUIN, mannequin -> true).forEach(Entity::discard));
	}

	private static void start(TestServerContext server, String ability, long seed) {
		server.runOnServer(minecraft -> {
			minecraft.getPlayerList().getPlayers().getFirst().getRandom().setSeed(seed);
			minecraft.getCommands().performPrefixedCommand(minecraft.createCommandSourceStack(), "execute as @p run rex ability " + ability);
		});
	}

	private static TestScreenshotOptions galleryShot(String name) {
		return TestScreenshotOptions.of(name).withSize(1920, 1080).disableCounterPrefix();
	}

	/** A closed cave with veins of ore in its walls and some light. */
	private static void cave(TestServerContext server, int halfWidth, int height, int fromZ, int toZ) {
		build(server, pos -> {
			boolean inside = Math.abs(pos.getX()) <= halfWidth && pos.getY() > FLOOR && pos.getY() <= FLOOR + height && pos.getZ() >= fromZ && pos.getZ() <= toZ;

			if (inside) {
				boolean lamp = pos.getX() % 4 == 0 && pos.getZ() % 4 == 0 && (pos.getY() - FLOOR) % 4 == 3;
				return lamp ? Blocks.LIGHT.defaultBlockState() : Blocks.AIR.defaultBlockState();
			}

			Random vein = new Random(BlockPos.asLong(pos.getX() >> 1, pos.getY() >> 1, pos.getZ() >> 1) * 31);
			vein.nextInt();
			boolean ore = vein.nextInt(100) < 25 && new Random(pos.asLong() * 17).nextInt(100) < 75;
			return ore ? ORES[vein.nextInt(ORES.length)].defaultBlockState() : (pos.getY() <= FLOOR ? Blocks.DEEPSLATE : Blocks.STONE).defaultBlockState();
		});
	}

	private static void build(TestServerContext server, Function<BlockPos, BlockState> blocks) {
		server.runOnServer(minecraft -> {
			for (BlockPos pos : BlockPos.betweenClosed(-18, FLOOR - 4, -14, 18, FLOOR + 17, 21)) {
				minecraft.overworld().setBlock(pos, blocks.apply(pos), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		});
	}

	/** Without what earlier steps left on the screen. */
	private static void screenshot(ClientGameTestContext context, String name) {
		context.runOnClient(client -> {
			client.gui.toastManager().clear();
			client.gui.hud.getChat().clearMessages(true);
		});
		context.takeScreenshot(name);
	}

	private static long gameTime(TestServerContext server) {
		return server.computeOnServer(minecraft -> minecraft.overworld().getGameTime());
	}

	private static void assertEffects(TestServerContext server, String when, boolean expected) {
		int count = server.computeOnServer(minecraft -> minecraft.overworld()
				.getEntities(EntityTypes.ITEM_DISPLAY, display -> display.entityTags().contains(PrismVisuals.TAG)).size());

		if (count > 0 != expected) {
			throw new AssertionError("Expected %s effect displays when %s, found %d".formatted(expected ? "some" : "no", when, count));
		}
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
