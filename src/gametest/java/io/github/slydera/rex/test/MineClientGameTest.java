package io.github.slydera.rex.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.Lifecycle;
import io.github.slydera.rex.client.mine.WorldSelectScreen;
import io.github.slydera.rex.mine.MineWorld;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Travels to World 1 through the world selector and takes pictures of the island, to look at by eye. */
public class MineClientGameTest implements FabricClientGameTest {
	/** @param look where the camera looks at */
	private record View(String name, Vec3 eye, Vec3 look) {
	}

	private static final View[] VIEWS = {
			new View("spawn", new Vec3(0.5, 66.6, 104.5), new Vec3(0.5, 88, 0)),
			new View("south", new Vec3(0, 84, 150), new Vec3(0, 84, 0)),
			new View("mine", new Vec3(0, 60, 20), new Vec3(0, 40, -20)),
			new View("mine_up", new Vec3(0, 62, 20), new Vec3(0, 100, 0)),
			new View("town", new Vec3(-80, 69.6, 28), new Vec3(-125, 80, 27)),
			new View("highlands", new Vec3(60, 100, 40), new Vec3(140, 80, -40)),
			new View("village", new Vec3(56, 92, 40), new Vec3(88, 66, 84)),
			new View("aerial", new Vec3(-90, 200, 210), new Vec3(0, 110, 0)),
			new View("below", new Vec3(-230, -300, 230), new Vec3(0, -230, 0)),
			new View("board", new Vec3(0.5, 66.6, 64), new Vec3(7, 67, 47)),
	};
	private static final int RENDER_DISTANCE = 18;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		TestWorldSave save;

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			save = singleplayer.getWorldSave();
			TestServerContext server = singleplayer.getServer();
			check(context, "The game would warn about experimental settings",
					server.computeOnServer(minecraft -> minecraft.getWorldData().worldGenSettingsLifecycle() == Lifecycle.stable()));
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("gamemode survival @a");
			server.runCommand("time set 3000");
			context.waitTicks(20);
			Vec3 origin = context.computeOnClient(c -> c.player.position());

			openSelector(context);
			context.takeScreenshot("mine_selector_locked");
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(10);
			check(context, "Joined a locked world", context.computeOnClient(c -> c.gui.screen() instanceof WorldSelectScreen && MineWorld.of(c.level) == null));
			server.runCommand("mine unlock @a");
			// The selector asks again every two seconds
			context.waitTicks(50);
			context.takeScreenshot("mine_selector");
			selectorSizes(context);
			click(context, "JOIN");
			arrive(context, singleplayer.getConnection());
			context.takeScreenshot("mine_arrival");
			protection(context, server);

			openSelector(context);
			context.takeScreenshot("mine_selector_inside");
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(2);
			check(context, "E did not close the selector", context.computeOnClient(c -> c.gui.screen() == null));

			context.runOnClient(c -> {
				c.options.renderDistance().set(RENDER_DISTANCE);
				c.options.broadcastOptions();
				c.gui.hud.toggle();
			});
			server.runCommand("gamemode spectator @a");

			for (View view : VIEWS) {
				look(context, singleplayer.getConnection(), server, view);
				context.takeScreenshot("mine_" + view.name());
			}

			server.runCommand("time set 18000");

			for (View view : new View[] {VIEWS[0], VIEWS[7]}) {
				look(context, singleplayer.getConnection(), server, view);
				context.takeScreenshot("mine_" + view.name() + "_night");
			}

			context.runOnClient(c -> {
				c.gui.hud.toggle();
				c.options.renderDistance().set(8);
				c.options.broadcastOptions();
			});
			server.runCommand("gamemode survival @a");
			server.runCommand("execute as @a run mine join natura");
			context.waitTicks(10);
			openSelector(context);
			click(context, "Leave the mine");
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == null && c.gui.screen() == null, 600);
			context.waitTicks(10);
			Vec3 back = context.computeOnClient(c -> c.player.position());
			check(context, "Came back to " + back + " instead of " + origin, back.distanceTo(origin) < 1.0);

			server.runCommand("execute as @a run mine join natura");
			context.waitTicks(10);
			server.runCommand("execute in rex:natura run setblock 0 0 0 minecraft:gold_block");
			context.waitTicks(10);
		}

		newIsland(context, save);
		dedicatedServer(context);
	}

	/** Opens the save as if its island was from an older version of the mod. */
	private static void newIsland(ClientGameTestContext context, TestWorldSave save) {
		Path folder = save.getSaveDirectory().resolve("dimensions/rex/natura");

		try {
			Files.writeString(folder.resolve("rex_blueprint.txt"), "old");
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		try (TestSingleplayerContext singleplayer = save.open()) {
			context.waitTicks(20);
			check(context, "The player is not in the mine world any more", context.computeOnClient(c -> MineWorld.of(c.level) == MineWorld.NATURA));
			check(context, "The old island is still there", singleplayer.getServer().computeOnServer(
					server -> !server.getLevel(MineWorld.NATURA.level).getBlockState(BlockPos.ZERO).is(Blocks.GOLD_BLOCK)));
			check(context, "There is no backup of the old island", Files.isDirectory(folder.resolveSibling("natura_backup").resolve("region")));
		}
	}

	private static void dedicatedServer(ClientGameTestContext context) {
		Properties properties = new Properties();
		properties.setProperty("online-mode", "false");

		try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties); var connection = server.connect()) {
			context.waitTicks(20);
			server.runCommand("mine unlock @a");
			openSelector(context);
			click(context, "JOIN");
			arrive(context, connection);
			context.takeScreenshot("mine_dedicated");
			context.runOnClient(c -> c.player.connection.sendCommand("mine leave"));
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == null && c.gui.screen() == null, 600);
		}
	}

	private static void openSelector(ClientGameTestContext context) {
		context.runOnClient(c -> {
			c.gui.toastManager().clear();
			c.player.connection.sendCommand("mine join");
		});
		context.waitForScreen(WorldSelectScreen.class);
		context.getInput().setCursorPos(0, 0);
		context.waitTicks(5);
	}

	private static void selectorSizes(ClientGameTestContext context) {
		context.getInput().resizeWindow(640, 480);
		context.runOnClient(c -> c.options.guiScale().set(2));
		context.waitTicks(5);
		context.takeScreenshot("mine_selector_smallest");
		context.getInput().resizeWindow(1440, 900);

		for (int scale = 1; scale <= 4; scale++) {
			int guiScale = scale;
			context.runOnClient(c -> c.options.guiScale().set(guiScale));
			context.waitTicks(5);
			context.takeScreenshot("mine_selector_scale_" + guiScale);
		}

		// The mouse on the island
		context.getInput().setCursorPos(500, 420);
		context.waitTicks(20);
		context.takeScreenshot("mine_selector_hovered");
		context.runOnClient(c -> c.options.guiScale().set(0));
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(5);
	}

	private static void arrive(ClientGameTestContext context, TestServerConnection connection) {
		context.waitFor(c -> c.level != null && MineWorld.of(c.level) == MineWorld.NATURA && c.gui.screen() == null, 1200);
		waitForChunks(context, connection);
		check(context, "Did not arrive at the spawn", context.computeOnClient(c -> c.player.position().distanceTo(MineWorld.NATURA.spawn) < 2.0));
	}

	/** Breaking scenery must do nothing on the client either, not even for a moment. */
	private static void protection(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
		context.runOnClient(c -> c.player.setXRot(90.0F));
		context.waitTicks(5);
		BlockPos below = context.computeOnClient(c -> c.player.blockPosition().below());

		for (int i = 0; i < 5; i++) {
			context.getInput().holdKeyFor(options -> options.keyAttack, 2);
			check(context, "The scenery vanished on the client", context.computeOnClient(c -> !c.level.getBlockState(below).isAir()));
		}

		context.takeScreenshot("mine_protected");
		context.runOnClient(c -> c.player.setXRot(0.0F));
	}

	private static void look(ClientGameTestContext context, TestServerConnection connection, TestServerContext server, View view) {
		Vec3 feet = view.eye().subtract(0.0, 1.62, 0.0);
		server.runCommand("execute in rex:natura run tp @a %f %f %f facing %f %f %f".formatted(
				feet.x, feet.y, feet.z, view.look().x, view.look().y, view.look().z));
		waitForChunks(context, connection);
	}

	/** Until no more of them come in. How many there will be is up to the server too. */
	static void waitForChunks(ClientGameTestContext context, TestServerConnection connection) {
		for (int before = -1, now = 0, ticks = 0; before != now && ticks < 1200; ticks += 30) {
			before = now;
			context.waitTicks(30);
			now = context.computeOnClient(c -> c.level.getChunkSource().getLoadedChunksCount());
		}

		connection.waitForChunksRender(false, 2400);
		context.waitTicks(5);
	}

	private static void click(ClientGameTestContext context, String label) {
		int[] middle = context.computeOnClient(c -> c.gui.screen().children().stream()
				.filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
				.filter(widget -> widget.getMessage().getString().equals(label)).findFirst()
				.map(widget -> new int[] {widget.getX() + widget.getWidth() / 2, widget.getY() + widget.getHeight() / 2}).orElse(null));
		check(context, "There is no button " + label, middle != null);
		double scale = context.computeOnClient(c -> (double) c.getWindow().getGuiScale());
		context.getInput().setCursorPos(middle[0] * scale, middle[1] * scale);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static void check(ClientGameTestContext context, String problem, boolean condition) {
		if (!condition) {
			context.takeScreenshot("mine_failed");
			throw new AssertionError(problem);
		}
	}
}
