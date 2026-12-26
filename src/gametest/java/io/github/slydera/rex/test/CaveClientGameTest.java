package io.github.slydera.rex.test;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.mine.EndlessRock;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.Ores;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Opens every kind of cave and takes pictures from its mouth and from inside. {@code -Pcaves=frozen,normal} picks some of them. */
public class CaveClientGameTest implements FabricClientGameTest {
	private static final MineWorld WORLD = MineWorld.NATURA;
	private static final String NORMAL = "normal";
	private static final List<String> SHOWN = Arrays.asList(System.getProperty("rex.caves", "").split(","));
	/** Where each cave is opened, counted from 0. */
	private static final Map<String, Integer> LAYERS = Map.of("frozen", 1, "metallic", 6, "geode", 0, "elemental", 7, "divine", 5, "prismatic", 3, "void", 4, "gilded", 2, NORMAL, 0);
	/** What is found only there. */
	private static final Map<String, String> ORES = Map.of("frozen", "cryotic", "metallic", "reflectix", "elemental", "intoxium", "divine", "divinessence", "prismatic", "opal");
	private static final int MAX_BLOCKS = 60_000;
	private static final int DIRECTIONS = 24;

	/** A place in the cave with room around it, and the angle at which one can see the furthest. */
	private record View(BlockPos eyes, float yaw, int blocks) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:advance_time false");
			context.getInput().resizeWindow(1600, 900);
			context.runOnClient(c -> {
				c.options.renderDistance().set(5);
				c.options.fov().set(70);
			});
			rocksHaveModels(context);
			server.runCommand("mine unlock @a");
			server.runCommand("execute as @a run mine join natura");
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == WORLD && c.gui.screen() == null, 1200);
			server.runCommand("gamemode creative @a");
			context.waitTicks(5);
			context.runOnClient(c -> {
				c.player.getAbilities().flying = true;
				c.player.onUpdateAbilities();
			});
			List<String> ids = LAYERS.keySet().stream().filter(id -> SHOWN.contains("") || SHOWN.contains(id)).sorted().toList();

			for (int i = 0; i < ids.size(); i++) {
				cave(context, server, singleplayer, ids.get(i), i);
			}
		}
	}

	private static void rocksHaveModels(ClientGameTestContext context) {
		List<String> broken = context.computeOnClient(c -> Caves.ALL.stream()
				.filter(cave -> c.getModelManager().getBlockStateModelSet().get(cave.rock().defaultBlockState()) == c.getModelManager().getBlockStateModelSet().missingModel())
				.map(Cave::id).toList());

		if (!broken.isEmpty()) {
			throw new AssertionError("No model for the rock of " + broken);
		}
	}

	private static void cave(ClientGameTestContext context, TestServerContext server, TestSingleplayerContext singleplayer, String id, int number) {
		BlockPos start = new BlockPos(2000 + 200 * number, Math.min(WORLD.blueprint().layerTop() - LAYERS.get(id) * 64 - 32, WORLD.blueprint().rockTop() - 24), 0);
		server.runOnServer(minecraft -> {
			ServerLevel level = minecraft.getLevel(WORLD.level);

			// Two blocks of tunnel, so that the picture is not taken from inside a wall
			for (int x = 0; x < 2; x++) {
				BlockPos pos = start.offset(x, 0, 0);
				level.getChunk(pos);
				EndlessRock.prepare(level, pos);
				EndlessRock.prepare(level, pos.above());
				level.removeBlock(pos, false);
				level.removeBlock(pos.above(), false);
			}
		});
		server.runCommand("execute in rex:natura run tp @a %d.5 %d %d.5 -90 0".formatted(start.getX(), start.getY(), start.getZ()));
		context.waitTicks(20);
		MineClientGameTest.waitForChunks(context, singleplayer.getConnection());
		server.runCommand("execute as @a at @s run rex cave %s large".formatted(id));
		int blocks = waitUntilOpen(context, server, start);
		RexMod.LOGGER.info("[caves] The {} cave has {} blocks of air", id, blocks);

		if (blocks < 100) {
			throw new AssertionError("No " + id + " cave opened: only " + blocks + " blocks of air");
		}

		context.waitTicks(70);
		context.takeScreenshot("cave_" + id);
		View view = server.computeOnServer(minecraft -> inside(minecraft, id, start));
		server.runCommand("execute in rex:natura run tp @a %d.5 %.1f %d.5 %.1f 8".formatted(view.eyes().getX(), view.eyes().getY() - 1.1, view.eyes().getZ(), view.yaw()));
		context.runOnClient(c -> c.gui.hud.toggle());
		// Also gives the motes time to appear
		context.waitTicks(60);
		context.takeScreenshot("cave_" + id + "_inside");
		wallsAreClosed(context, server, id, start);
		context.runOnClient(c -> c.gui.hud.toggle());
	}

	/** Nobody may look through a wall into rock that is not made yet, neither on the server nor in the player's game. */
	private static void wallsAreClosed(ClientGameTestContext context, TestServerContext server, String id, BlockPos start) {
		Map<BlockPos, BlockState> cave = server.computeOnServer(minecraft -> {
			ServerLevel level = minecraft.getLevel(WORLD.level);
			Map<BlockPos, BlockState> states = new HashMap<>();

			for (BlockPos pos : air(level, start)) {
				states.put(pos, level.getBlockState(pos));

				for (Direction direction : Direction.values()) {
					states.computeIfAbsent(pos.relative(direction), level::getBlockState);
				}
			}

			return states;
		});
		List<BlockPos> missing = server.computeOnServer(minecraft -> cave.keySet().stream().filter(pos -> EndlessRock.isMissing(minecraft.getLevel(WORLD.level), pos)).toList());
		List<String> different = context.computeOnClient(c -> cave.entrySet().stream().filter(entry -> c.level.getBlockState(entry.getKey()) != entry.getValue())
				.map(entry -> entry.getKey().toShortString() + ": " + c.level.getBlockState(entry.getKey()) + " instead of " + entry.getValue()).toList());
		RexMod.LOGGER.info("[caves] {}: {} blocks, {} missing {}, {} different {}", id, cave.size(), missing.size(), missing.stream().limit(5).toList(), different.size(), different.stream().limit(5).toList());

		if (!missing.isEmpty() || !different.isEmpty()) {
			throw new AssertionError(missing.size() + " missing and " + different.size() + " different blocks in the " + id + " cave");
		}
	}

	/** Caves open over some ticks. Returns how many blocks of air there are in the end. */
	private static int waitUntilOpen(ClientGameTestContext context, TestServerContext server, BlockPos start) {
		int before = -1;

		for (int i = 0; i < 40; i++) {
			context.waitTicks(10);
			int now = server.computeOnServer(minecraft -> air(minecraft.getLevel(WORLD.level), start).size());

			if (now == before && now > 4) {
				return now;
			}

			before = now;
		}

		return before;
	}

	/** All open blocks that can be reached from here. */
	private static Set<BlockPos> air(ServerLevel level, BlockPos start) {
		Set<BlockPos> found = new HashSet<>(Set.of(start));
		Deque<BlockPos> next = new ArrayDeque<>(found);

		while (!next.isEmpty() && found.size() < MAX_BLOCKS) {
			BlockPos pos = next.poll();

			for (Direction direction : Direction.values()) {
				BlockPos beside = pos.relative(direction);

				if (level.getBlockState(beside).isAir() && found.add(beside)) {
					next.add(beside);
				}
			}
		}

		return found;
	}

	/** Also puts the ore that only this cave has into the wall in view. */
	private static View inside(MinecraftServer minecraft, String id, BlockPos start) {
		ServerLevel level = minecraft.getLevel(WORLD.level);
		Set<BlockPos> air = air(level, start);
		BlockPos eyes = start.above();
		int most = -1;

		for (BlockPos pos : air) {
			int room = 0;

			while (room < 8 && isRoom(air, pos, room + 1)) {
				room++;
			}

			if (room > most) {
				most = room;
				eyes = pos;
			}
		}

		Vec3 from = Vec3.atCenterOf(eyes);
		float yaw = 0.0F;
		double furthest = -1.0;

		for (int i = 0; i < DIRECTIONS; i++) {
			float angle = i * 360.0F / DIRECTIONS;
			double distance = Vec3.atCenterOf(wall(air, from, angle, 8.0F)).distanceTo(from);

			if (distance > furthest) {
				furthest = distance;
				yaw = angle;
			}
		}

		Ore ore = Ores.ALL.stream().filter(one -> one.id().equals(ORES.get(id))).findFirst().orElse(null);

		if (ore != null) {
			for (float side : new float[] {18.0F, -18.0F}) {
				level.setBlock(wall(air, from, yaw + side, 10.0F), ore.block().defaultBlockState(), Block.UPDATE_ALL);
			}
		}

		return new View(eyes, yaw, air.size());
	}

	/** Whether the corners and sides of a cube around the block are open. */
	private static boolean isRoom(Set<BlockPos> air, BlockPos pos, int reach) {
		for (int x = -reach; x <= reach; x += reach) {
			for (int y = -reach; y <= reach; y += reach) {
				for (int z = -reach; z <= reach; z += reach) {
					if (!air.contains(pos.offset(x, y, z))) {
						return false;
					}
				}
			}
		}

		return true;
	}

	/** The first block in this direction that is not open. */
	private static BlockPos wall(Set<BlockPos> air, Vec3 from, float yaw, float pitch) {
		Vec3 step = Vec3.directionFromRotation(pitch, yaw).scale(0.25);
		Vec3 at = from;

		while (air.contains(BlockPos.containing(at))) {
			at = at.add(step);
		}

		return BlockPos.containing(at);
	}
}
