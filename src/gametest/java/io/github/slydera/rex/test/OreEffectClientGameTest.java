package io.github.slydera.rex.test;

import java.util.Arrays;
import java.util.List;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.OreBlock;
import io.github.slydera.rex.ore.Ores;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Close pictures of ores in the wall of a tunnel, with their effects, and how long a frame takes with a wall full of them.
 * {@code -Pores=aesthetium,magma} picks the ores.
 */
public class OreEffectClientGameTest implements FabricClientGameTest {
	private static final MineWorld WORLD = MineWorld.NATURA;
	private static final List<String> SHOWN = Arrays.asList(System.getProperty("rex.ores", "").split(","));
	private static final int PER_PICTURE = 3;
	private static final int HEIGHT = 100;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("gamemode spectator @a");
			server.runCommand("effect give @a minecraft:night_vision infinite 0 true");
			context.getInput().resizeWindow(1600, 900);
			context.runOnClient(c -> {
				c.options.renderDistance().set(4);
				c.options.fov().set(60);
			});
			List<Ore> ores = Ores.ALL.stream().filter(ore -> ore.block() instanceof OreBlock && SHOWN.contains(ore.id())).toList();
			closeUps(context, server, ores.isEmpty() ? Ores.ALL.stream().filter(ore -> ore.id().equals("aesthetium")).toList() : ores);
			crowd(context, server);
		}
	}

	private static void closeUps(ClientGameTestContext context, TestServerContext server, List<Ore> ores) {
		for (int first = 0; first < ores.size(); first += PER_PICTURE) {
			List<Ore> now = ores.subList(first, Math.min(first + PER_PICTURE, ores.size()));
			BlockPos corner = new BlockPos(0, HEIGHT, first * 100);
			server.runCommand("tp @a 3.5 %.1f %d.5 180 0".formatted(HEIGHT - 0.6, corner.getZ() + 4));
			context.waitTicks(20);
			server.runOnServer(minecraft -> {
				ServerLevel level = minecraft.overworld();

				for (BlockPos pos : BlockPos.betweenClosed(corner.offset(-5, -2, -1), corner.offset(11, 3, 5))) {
					boolean air = pos.getZ() > corner.getZ() && pos.getY() > HEIGHT - 2 && pos.getY() < HEIGHT + 3;
					level.setBlockAndUpdate(pos, air ? Blocks.AIR.defaultBlockState() : rock(now.get(Math.clamp((pos.getX() - corner.getX() + 1) / 3, 0, now.size() - 1))));
				}

				for (int i = 0; i < now.size(); i++) {
					level.setBlockAndUpdate(corner.offset(1 + i * 2, 1, 0), now.get(i).state(now.get(i).layers().getFirst()));
				}
			});
			context.waitTicks(60);
			context.takeScreenshot("fx_" + now.getFirst().id() + "_1");
			context.waitTicks(17);
			context.takeScreenshot("fx_" + now.getFirst().id() + "_2");
		}
	}

	/** From the middle of its first layer. */
	private static BlockState rock(Ore ore) {
		return WORLD.blueprint().rock(WORLD.blueprint().layerTop() - 64 * ore.layers().getFirst() - 32);
	}

	/** 144 ores in view, more than a player finds. */
	private static void crowd(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("tp @a 6.5 %d 5012.5 180 0".formatted(HEIGHT + 3));
		context.waitTicks(20);
		// Ores that are only in caves have no layer to show them in.
		List<Ore> ores = Ores.ALL.stream().filter(ore -> ore.block() instanceof OreBlock && !ore.layers().isEmpty()).toList();
		measure(context, "empty");
		server.runOnServer(minecraft -> {
			for (int i = 0; i < 144; i++) {
				Ore ore = ores.get(ores.size() - 1 - i % ores.size());
				minecraft.overworld().setBlockAndUpdate(new BlockPos(i % 16 - 2, HEIGHT + i / 16, 5000), ore.state(ore.layers().getFirst()));
			}
		});
		context.waitTicks(40);
		measure(context, "144 ores");
		context.takeScreenshot("fx_crowd");
		context.runOnClient(c -> c.options.improvedTransparency().set(!c.options.improvedTransparency().get()));
		context.waitTicks(20);
		measure(context, "144 ores, other transparency");
		context.takeScreenshot("fx_crowd_other_transparency");
	}

	private static void measure(ClientGameTestContext context, String what) {
		long start = System.nanoTime();
		context.waitTicks(40);
		RexMod.LOGGER.info("[ores] {}: {} ms for a tick with its frame", what, (System.nanoTime() - start) / 40_000_000.0);
	}
}
