package io.github.slydera.rex.test;

import java.util.List;

import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.options.PlayerOptions;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.smith.BlacksmithEntity;
import io.github.slydera.rex.smith.SmithBlocks;
import io.github.slydera.rex.smith.Smithy;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Walks into the blacksmith's house in Natura, checks the room that the talk and the camera need, and takes pictures. */
public class SmithyClientGameTest implements FabricClientGameTest {
	/** @param look where the camera looks at */
	private record View(String name, Vec3 eye, Vec3 look) {
	}

	private static final Smithy SMITHY = Smithy.ALL.getFirst();
	private static final View[] VIEWS = {
			new View("1_spawn", new Vec3(0.5, 66.6, 104.5), new Vec3(-4.0, 68.0, 90.0)),
			new View("2_plaza", new Vec3(-16.0, 66.6, 93.0), new Vec3(-40.0, 69.5, 68.0)),
			new View("3_road", new Vec3(-33.0, 66.8, 83.0), new Vec3(-52.0, 72.0, 50.0)),
			new View("4_road_near", new Vec3(-46.0, 67.8, 72.0), new Vec3(-52.0, 72.5, 50.0)),
			new View("5_front", new Vec3(-48.5, 69.0, 63.0), new Vec3(-49.0, 73.5, 50.0)),
			new View("6_gate", new Vec3(-68.0, 68.6, 29.0), new Vec3(-55.0, 72.0, 48.0)),
			new View("7_town", new Vec3(-80.0, 68.6, 28.0), new Vec3(-62.0, 68.6, 28.5)),
			new View("8_yard", new Vec3(-64.0, 68.6, 52.0), new Vec3(-55.0, 69.5, 43.0)),
			new View("9_sign", new Vec3(-58.0, 70.0, 61.0), new Vec3(-58.3, 72.5, 54.0)),
			new View("10_post", new Vec3(-3.6, 66.6, 100.0), new Vec3(-4.7, 66.6, 97.5)),
			new View("11_inside", new Vec3(-48.5, 68.62, 50.6), new Vec3(-48.5, 69.0, 38.0)),
			new View("12_inside_west", new Vec3(-45.0, 69.4, 49.5), new Vec3(-54.0, 68.0, 42.0)),
			new View("13_inside_east", new Vec3(-52.0, 69.4, 49.5), new Vec3(-43.0, 68.2, 43.0)),
			new View("14_smith", new Vec3(-48.5, 68.7, 42.4), new Vec3(-48.5, 69.0, 52.0)),
			new View("15_above", new Vec3(-72.0, 92.0, 72.0), new Vec3(-49.0, 74.0, 45.0)),
			new View("16_back", new Vec3(-62.0, 74.0, 22.0), new Vec3(-50.0, 76.0, 42.0)),
			new View("17_far", new Vec3(-40.0, 74.0, 92.0), new Vec3(-54.0, 75.0, 50.0)),
	};
	private static final List<String> NIGHT = List.of("3_road", "4_road_near", "5_front", "6_gate", "11_inside");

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
			server.runCommand("time set 3000");
			server.runCommand("mine unlock @a");
			server.runCommand("execute as @a run mine join natura");
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == MineWorld.NATURA && c.gui.screen() == null, 1200);
			// Close enough for the house to wake up
			server.runCommand("gamemode survival @a");
			teleport(context, server, new Vec3(-48.5, 67.0, 57.5), new Vec3(-48.5, 69.0, 50.0));
			MineClientGameTest.waitForChunks(context, singleplayer.getConnection());
			context.waitTicks(60);
			server.runOnServer(minecraft -> room(minecraft.getLevel(MineWorld.NATURA.level)));

			walkIn(context);

			context.runOnClient(c -> {
				c.options.renderDistance().set(14);
				c.options.broadcastOptions();
				c.gui.hud.toggle();
			});
			server.runCommand("gamemode spectator @a");

			for (View view : VIEWS) {
				shoot(context, singleplayer, server, view, "");
			}

			server.runCommand("time set 18000");

			for (View view : VIEWS) {
				if (NIGHT.contains(view.name)) {
					shoot(context, singleplayer, server, view, "_night");
				}
			}

			context.runOnClient(c -> c.gui.hud.toggle());
			server.runOnServer(minecraft -> room(minecraft.getLevel(MineWorld.NATURA.level)));
		}
	}

	/** What the blacksmith, the talk and its camera rely on. */
	private static void room(Level level) {
		List<BlacksmithEntity> smiths = level.getEntitiesOfClass(BlacksmithEntity.class, SMITHY.inside().inflate(30.0));
		check(smiths.size() == 1, "There are " + smiths.size() + " blacksmiths");
		BlacksmithEntity smith = smiths.getFirst();
		check(smith.position().distanceTo(SMITHY.smith()) < 0.05, "The blacksmith is at " + smith.position());
		check(level.noCollision(smith), "The blacksmith is stuck in a block");
		check(level.getBlockState(BlockPos.containing(SMITHY.smith()).below()).isCollisionShapeFullBlock(level, BlockPos.containing(SMITHY.smith()).below()), "The blacksmith stands on nothing");

		Vec3 forward = Vec3.directionFromRotation(0.0F, SMITHY.yaw());
		Vec3 right = forward.cross(new Vec3(0.0, 1.0, 0.0));
		BlockPos anvil = BlockPos.containing(SMITHY.smith().add(forward));
		check(level.getBlockState(anvil).getBlock() instanceof AnvilBlock, "There is no anvil in front of the blacksmith");

		for (double f = 0.5; f <= 7.0; f += 0.5) {
			for (double r = -3.0; r <= 3.0; r += 0.5) {
				for (double up = 0.0; up <= 4.5; up += 0.5) {
					BlockPos pos = BlockPos.containing(SMITHY.smith().add(forward.scale(f)).add(right.scale(r)).add(0.0, up, 0.0));
					check(pos.equals(anvil) || level.getBlockState(pos).isAir(), level.getBlockState(pos) + " is in the way at " + pos.toShortString());
				}
			}
		}

		// Nobody can get to the fire
		AABB player = new AABB(-0.3, 0.0, -0.3, 0.3, 1.8, 0.3);

		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(SMITHY.inside().getMinPosition()).offset(-9, 0, -6), BlockPos.containing(SMITHY.inside().getMaxPosition()).offset(6, 4, 6))) {
			if (level.getFluidState(pos).is(FluidTags.LAVA)) {
				for (BlockPos beside : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 1, 1))) {
					boolean room = SMITHY.inside().contains(Vec3.atCenterOf(beside)) || beside.getZ() < 36;
					check(!room || !level.noCollision(player.move(Vec3.atBottomCenterOf(beside))), "Players can touch the lava at " + pos.toShortString());
				}
			}
		}

		check(count(level, SmithBlocks.SIGN) == 1 && count(level, SmithBlocks.BOARD) == 1, "A sign is missing");
	}

	private static long count(Level level, Block block) {
		return BlockPos.betweenClosedStream(BlockPos.containing(SMITHY.smith()).offset(-14, 0, -14), BlockPos.containing(SMITHY.smith()).offset(14, 14, 16))
				.filter(pos -> level.getBlockState(pos).is(block) && level.getBlockEntity(pos) != null).count();
	}

	/** From the road, with the real keys. The room begins behind the door and not before. */
	private static void walkIn(ClientGameTestContext context) {
		// The welcome would stop the player
		context.runOnClient(c -> PlayerOptions.choose(List.of(Option.SMITH_WELCOME), false));
		check(!context.computeOnClient(c -> inside(c.player)), "The room reaches out of the house");
		context.getInput().holdKey(options -> options.keyUp);
		context.waitFor(c -> c.player.getZ() < 51.9, 200);
		check(!context.computeOnClient(c -> inside(c.player)), "The room begins in the doorway");
		context.waitFor(c -> inside(c.player), 100);
		double door = context.computeOnClient(c -> c.player.getZ());
		check(door > 50.0, "The room only begins at " + door);
		context.waitFor(c -> c.player.getZ() < 47.0, 100);
		context.getInput().releaseKey(options -> options.keyUp);
		context.runOnClient(c -> PlayerOptions.choose(List.of(Option.SMITH_WELCOME), true));
		check(context.computeOnClient(c -> c.player.getY()) == 67.0, "The floor of the house is not level with the road");
	}

	private static boolean inside(Player player) {
		return Smithy.at(player.level(), player.position()) == SMITHY;
	}

	private static void shoot(ClientGameTestContext context, TestSingleplayerContext singleplayer, TestServerContext server, View view, String suffix) {
		teleport(context, server, view.eye.subtract(0.0, 1.62, 0.0), view.look);
		MineClientGameTest.waitForChunks(context, singleplayer.getConnection());
		context.takeScreenshot("smithy_" + view.name + suffix);
	}

	private static void teleport(ClientGameTestContext context, TestServerContext server, Vec3 feet, Vec3 look) {
		Vec3 way = look.subtract(feet.add(0.0, 1.62, 0.0));
		double yaw = Math.toDegrees(Math.atan2(-way.x, way.z));
		double pitch = Math.toDegrees(-Math.atan2(way.y, way.horizontalDistance()));
		server.runCommand("execute in rex:natura run tp @a %f %f %f %f %f".formatted(feet.x, feet.y, feet.z, yaw, pitch));
		context.waitTicks(10);
	}

	private static void check(boolean condition, String problem) {
		if (!condition) {
			throw new AssertionError(problem);
		}
	}
}
