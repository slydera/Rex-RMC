package io.github.slydera.rex.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.OwnedWares;
import io.github.slydera.rex.client.index.OreIndexScreen;
import io.github.slydera.rex.client.pickaxes.PickaxesScreen;
import io.github.slydera.rex.mine.EndlessRock;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.OreBlock;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.Pickaxe;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import io.github.slydera.rex.gear.Gear;
import io.github.slydera.rex.gear.WearGear;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/**
 * Pictures of the Worldloom, a gate, the pickaxes menu, the ore index, the gear shop and ores in the mine without and with a shader pack: {@code -Pshaders=Pack.zip -PclientTest=ShaderClientGameTest}.
 * {@code -Pores=aesthetium,magma} picks the ores. Without a pack, this does nothing.
 */
public class ShaderClientGameTest implements FabricClientGameTest {
	private static final MineWorld WORLD = MineWorld.NATURA;
	static final String PACK = System.getProperty("rex.shaders", "");
	private static final List<String> SHOWN = Arrays.asList(System.getProperty("rex.ores", "").split(","));
	private static final int PER_PICTURE = 3;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this) || PACK.isEmpty()) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			copyPack();
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("time set 5000");
			context.getInput().resizeWindow(1280, 720);
			context.runOnClient(c -> {
				c.options.renderDistance().set(3);
				c.options.fov().set(60);
			});
			loomAndGate(context, server);
			server.runCommand("mine unlock @a");
			server.runCommand("execute as @a run mine join natura");
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == WORLD && c.gui.screen() == null, 1200);
			gear(context, server);
			server.runCommand("gamemode spectator @a");
			List<Ore> ores = Ores.ALL.stream().filter(ore -> ore.block() instanceof OreBlock && SHOWN.contains(ore.id())).toList();

			if (ores.isEmpty()) {
				ores = Ores.ALL.stream().filter(ore -> ore.id().equals("aesthetium")).toList();
			}

			for (int first = 0; first < ores.size(); first += PER_PICTURE) {
				room(context, server, first, ores.subList(first, Math.min(first + PER_PICTURE, ores.size())));
			}

			behindThings(context, server);
		}
	}

	private static void loomAndGate(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode creative @a");
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 180 0");
		server.runCommand("execute as @a at @s run setblock ~1 ~ ~-6 rex:worldknot_natura[facing=south]");
		server.runCommand("execute as @a at @s run setblock ~-2 ~ ~-4 rex:worldloom[facing=south]");
		context.waitTicks(80);
		context.takeScreenshot("shaders_gate_off");
		shaders(context, true);
		context.waitTicks(40);
		context.takeScreenshot("shaders_gate_on");
		server.runOnServer(minecraft -> minecraft.getPlayerList().getPlayers().forEach(player -> OwnedWares.add(player, Pickaxe.STONE_RAVAGER)));
		context.waitTicks(5);
		context.setScreen(PickaxesScreen::new);
		context.waitTicks(20);
		context.takeScreenshot("shaders_pickaxes_on");
		context.setScreen(OreIndexScreen::new);
		context.waitTicks(5);
		int[] ore = context.computeOnClient(c -> ((OreIndexScreen) c.gui.screen()).reveal("aesthetium"));
		context.waitTicks(20);
		context.takeScreenshot("shaders_index_on");
		int scale = context.computeOnClient(c -> c.getWindow().getGuiScale());
		context.getInput().setCursorPos(ore[0] * scale, ore[1] * scale);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(20);
		context.takeScreenshot("shaders_index_ore_on");
		context.setScreen(() -> null);
		server.runCommand("time set 18000");
		context.waitTicks(40);
		context.takeScreenshot("shaders_gate_on_night");
		server.runCommand("time set 5000");
		shaders(context, false);
	}

	/** The shop, and what it makes on somebody's back. */
	private static void gear(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(minecraft -> minecraft.getPlayerList().getPlayers().forEach(player -> {
			OwnedWares.add(player, Gear.GALEDRIVE);
			WearGear.wear(player, Gear.GALEDRIVE);
		}));
		server.runCommand("execute in rex:natura run tp @a 95.0 103.0 -30.0 175 -3");
		context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(100);
		context.takeScreenshot("shaders_gear_off");
		shaders(context, true);
		context.waitTicks(40);
		context.takeScreenshot("shaders_gear_on");
		context.getInput().holdKey(options -> options.keyUp);
		context.waitTicks(12);
		context.takeScreenshot("shaders_gear_running_on");
		context.getInput().releaseKey(options -> options.keyUp);
		context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
		server.runCommand("gamemode spectator @a");
		server.runCommand("execute in rex:natura run tp @a 91.0 104.0 -63.5 200 5");
		context.waitTicks(40);
		context.setScreen(() -> null);
		context.takeScreenshot("shaders_gear_shop_on");
		shaders(context, false);
	}

	private static void room(ClientGameTestContext context, TestServerContext server, int number, List<Ore> ores) {
		int layer = ores.getFirst().layers().getFirst();
		BlockPos corner = new BlockPos(1000 + number * 40, MineGameTest.middleOf(layer), 0);
		server.runOnServer(minecraft -> {
			ServerLevel level = minecraft.getLevel(WORLD.level);

			for (BlockPos pos : BlockPos.betweenClosed(corner.offset(-3, -1, -2), corner.offset(9, 3, 7))) {
				level.getChunk(pos);
				EndlessRock.prepare(level, pos);
				boolean air = pos.getZ() >= corner.getZ() && pos.getZ() < corner.getZ() + 6 && pos.getX() > corner.getX() - 3 && pos.getX() < corner.getX() + 9
						&& pos.getY() >= corner.getY() && pos.getY() < corner.getY() + 3;
				level.setBlockAndUpdate(pos, air ? Blocks.AIR.defaultBlockState() : WORLD.blueprint().rock(corner.getY()));
			}

			for (int i = 0; i < ores.size(); i++) {
				level.setBlockAndUpdate(corner.offset(1 + i * 2, 1, -1), ores.get(i).state(layer));
			}
		});
		server.runCommand("execute in rex:natura run tp @a %d.5 %.1f %d.5 180 0".formatted(corner.getX() + 3, corner.getY() - 0.1, 4));
		String name = ores.getFirst().id();
		shaders(context, false);
		context.waitTicks(60);
		context.takeScreenshot("shaders_" + name + "_off");
		shaders(context, true);
		context.waitTicks(40);
		context.takeScreenshot("shaders_" + name + "_on");
		context.getInput().pressKey(InputConstants.KEY_N);
		context.waitTicks(20);
		context.takeScreenshot("shaders_" + name + "_on_night_vision");
		context.getInput().pressKey(InputConstants.KEY_N);
	}

	/** In the last room: the hand with the pickaxe, a creature and a block have to cover the effects, and glass must not. */
	private static void behindThings(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode creative @a");
		server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
		server.runCommand("execute as @a at @s run summon minecraft:zombie ~-1.7 ~1 ~-3 {NoAI:1b}");
		server.runCommand("execute as @a at @s run setblock ~1 ~1 ~-3 minecraft:glass");
		server.runCommand("execute as @a at @s run tp @s ~-0.6 ~ ~-0.4 185 8");
		context.waitTicks(40);
		context.takeScreenshot("shaders_behind_things");
		shaders(context, false);
		context.waitTicks(40);
		context.takeScreenshot("shaders_behind_things_off");
	}

	static void copyPack() {
		Path pack = Path.of(PACK);

		try {
			Path folder = Files.createDirectories(FabricLoader.getInstance().getGameDir().resolve("shaderpacks"));
			Files.copy(pack, folder.resolve(pack.getFileName()), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static void shaders(ClientGameTestContext context, boolean on) {
		context.runOnClient(c -> {
			Iris.getIrisConfig().setShaderPackName(Path.of(PACK).getFileName().toString());
			IrisApi.getInstance().getConfig().setShadersEnabledAndApply(on);
		});
		context.waitTicks(5);

		if (context.computeOnClient(c -> IrisApi.getInstance().isShaderPackInUse()) != on) {
			throw new AssertionError("The shader pack did not turn " + (on ? "on" : "off"));
		}
	}
}
