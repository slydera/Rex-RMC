package io.github.slydera.rex.test;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.OwnedWares;
import io.github.slydera.rex.client.smith.PinnedRecipe;
import io.github.slydera.rex.client.smith.RecipeScreen;
import io.github.slydera.rex.client.smith.SmithTalk;
import io.github.slydera.rex.client.smith.WelcomeScreen;
import io.github.slydera.rex.gear.Gear;
import io.github.slydera.rex.gear.WornGear;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.ShopRoom;
import io.github.slydera.rex.smith.Shopkeeper;
import io.github.slydera.rex.smith.Smith;
import io.github.slydera.rex.smith.SmithBlocks;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** The gear shop on the hill: the house, the tinker, the first talk, building a Galedrive and running away with it. */
public class GearShopClientGameTest implements FabricClientGameTest {
	private static final ShopRoom ROOM = ShopRoom.ALL.stream().filter(room -> room.shop() == Shop.GEAR).findFirst().orElseThrow();
	private static final Vec3 KEEPER = ROOM.keeper();

	private record View(String name, Vec3 eye, Vec3 look) {
	}

	private static final View[] VIEWS = {
			new View("1_hill", new Vec3(104.0, 107.0, -30.0), new Vec3(94.0, 108.0, -62.0)),
			new View("2_front", new Vec3(92.5, 105.5, -41.0), new Vec3(92.5, 108.5, -57.0)),
			new View("3_porch", new Vec3(97.0, 104.8, -49.0), new Vec3(91.0, 107.5, -56.0)),
			new View("4_inside", new Vec3(92.5, 105.0, -59.6), new Vec3(92.5, 104.8, -70.0)),
			new View("5_inside_west", new Vec3(99.0, 105.6, -61.0), new Vec3(86.0, 103.8, -69.0)),
			new View("6_inside_east", new Vec3(86.0, 105.6, -61.0), new Vec3(99.0, 103.8, -69.0)),
			new View("7_rack", new Vec3(94.4, 105.2, -65.5), new Vec3(92.3, 105.2, -71.5)),
			new View("8_bench", new Vec3(94.2, 105.0, -65.8), new Vec3(92.4, 103.9, -68.3)),
			new View("9_stand", new Vec3(94.4, 104.6, -61.2), new Vec3(96.6, 104.2, -63.6)),
			new View("10_sign_plaza", new Vec3(20.0, 66.6, 89.0), new Vec3(29.5, 66.6, 95.5)),
			new View("11_sign_village", new Vec3(85.0, 67.6, 60.0), new Vec3(79.5, 67.6, 51.5)),
			new View("12_sign_hill", new Vec3(92.0, 95.5, -14.0), new Vec3(85.5, 97.0, -23.5)),
	};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			context.getInput().resizeWindow(1920, 1080);
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("gamemode survival @a");
			server.runCommand("time set 3000");
			server.runCommand("mine unlock @a");
			server.runCommand("execute as @a run mine join natura");
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == MineWorld.NATURA && c.gui.screen() == null, 1200);
			teleport(context, server, new Vec3(KEEPER.x, KEEPER.y, -50.0), new Vec3(KEEPER.x, 105.0, -60.0));
			MineClientGameTest.waitForChunks(context, singleplayer.getConnection());
			context.waitTicks(40);
			server.runOnServer(minecraft -> room(minecraft.getLevel(MineWorld.NATURA.level)));
			context.takeScreenshot("gear_01_outside");

			walkIn(context);
			context.waitTicks(15);
			check(context, !SmithJourneyClientGameTest.button(context, "Recipes").active, "Strangers can look at the recipes");
			context.takeScreenshot("gear_02_welcome");
			SmithJourneyClientGameTest.click(context, "Talk to Juno");
			check(context, context.computeOnClient(c -> SmithTalk.isRunning()), "The button did not start the talk");

			for (int line = 1; context.computeOnClient(c -> SmithTalk.isRunning()); line++) {
				check(context, line < 40, "The talk never ends");
				context.waitFor(c -> SmithTalk.moment() == null || SmithTalk.moment().complete(), 300);

				if (!context.computeOnClient(c -> SmithTalk.isRunning())) {
					break;
				}

				context.waitTicks(10);
				context.takeScreenshot("gear_03_talk_%02d".formatted(line));
				boolean asked = context.computeOnClient(c -> !SmithTalk.moment().answers().isEmpty());
				context.getInput().pressKey(asked ? InputConstants.KEY_1 : InputConstants.KEY_RETURN);
				context.waitTicks(25);
			}

			check(context, context.computeOnClient(c -> c.gui.screen() instanceof RecipeScreen), "The recipes did not open after the talk");
			context.waitTicks(20);
			context.takeScreenshot("gear_04_recipe");
			SmithJourneyClientGameTest.click(context, "Pin to screen");
			context.setScreen(() -> null);
			context.waitTicks(10);
			check(context, context.computeOnClient(c -> PinnedRecipe.bounds() != null), "The recipe is not on the screen");
			context.takeScreenshot("gear_05_pinned");

			// With everything there
			server.runOnServer(s -> Smith.giveMaterials(s.getPlayerList().getPlayers().getFirst(), Gear.GALEDRIVE));
			context.waitTicks(4);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitTicks(20);
			context.takeScreenshot("gear_06_ready");
			SmithJourneyClientGameTest.click(context, "CRAFT");
			context.waitFor(c -> SmithTalk.isRunning(), 40);
			check(context, context.computeOnClient(c -> OwnedWares.has(c.player, Gear.GALEDRIVE)), "The gear was not made");

			for (int i = 1; i <= 6; i++) {
				context.waitTicks(22);
				context.takeScreenshot("gear_07_building_" + i);
			}

			context.waitTicks(60);
			context.takeScreenshot("gear_08_built");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(c -> !SmithTalk.isRunning(), 100);
			context.waitTicks(10);
			check(context, context.computeOnClient(c -> WornGear.of(c.player) == Gear.GALEDRIVE), "The new gear is not worn");
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitTicks(20);
			context.takeScreenshot("gear_09_recipe_worn");
			SmithJourneyClientGameTest.click(context, "TAKE OFF");
			context.waitTicks(5);
			check(context, context.computeOnClient(c -> WornGear.of(c.player) == null), "The gear can't be taken off");
			SmithJourneyClientGameTest.click(context, "WEAR");
			context.waitTicks(5);
			check(context, context.computeOnClient(c -> WornGear.of(c.player) == Gear.GALEDRIVE), "The gear can't be put on again");
			context.setScreen(() -> null);

			// Outside, on the way home
			teleport(context, server, new Vec3(92.5, 103.0, -53.0), new Vec3(98.0, 104.0, -30.0));
			context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.waitTicks(20);
			context.takeScreenshot("gear_10_third_person");

			// Running up to the shop, closer
			context.runOnClient(c -> c.gui.hud.toggle());
			int fov = context.computeOnClient(c -> c.options.fov().get());
			context.runOnClient(c -> c.options.fov().set(40));
			teleport(context, server, new Vec3(95.0, 103.0, -30.0), new Vec3(92.5, 105.0, -57.0));
			context.waitTicks(20);
			context.takeScreenshot("gear_11_standing");
			context.getInput().holdKey(options -> options.keyUp);
			context.getInput().holdKey(options -> options.keySprint);
			context.waitTicks(12);
			context.takeScreenshot("gear_12_running");
			context.waitTicks(3);
			context.takeScreenshot("gear_13_running");
			context.getInput().releaseKey(options -> options.keyUp);
			context.getInput().releaseKey(options -> options.keySprint);
			context.runOnClient(c -> {
				c.options.fov().set(fov);
				c.options.setCameraType(CameraType.FIRST_PERSON);
			});
			server.runCommand("gamemode spectator @a");

			for (View view : VIEWS) {
				teleport(context, server, view.eye.subtract(0.0, 1.62, 0.0), view.look);
				MineClientGameTest.waitForChunks(context, singleplayer.getConnection());
				context.takeScreenshot("gearshop_" + view.name);
			}

			server.runCommand("time set 18000");

			for (View view : VIEWS) {
				if (view.name.startsWith("2_") || view.name.startsWith("4_")) {
					teleport(context, server, view.eye.subtract(0.0, 1.62, 0.0), view.look);
					context.waitTicks(20);
					context.takeScreenshot("gearshop_" + view.name + "_night");
				}
			}

			context.runOnClient(c -> c.gui.hud.toggle());
		}
	}

	/** What the tinker, the talk and its camera rely on. */
	private static void room(Level level) {
		var keepers = level.getEntitiesOfClass(Shopkeeper.class, ROOM.inside().inflate(30.0));
		check(keepers.size() == 1 && keepers.getFirst().shop() == Shop.GEAR, "In the shop are " + keepers);
		Shopkeeper keeper = keepers.getFirst();
		check(keeper.position().distanceTo(KEEPER) < 0.05, "The tinker is at " + keeper.position());
		check(level.noCollision(keeper), "The tinker is stuck in a block");
		BlockPos feet = BlockPos.containing(KEEPER);
		check(level.getBlockState(feet.below()).isCollisionShapeFullBlock(level, feet.below()), "The tinker stands on nothing");
		BlockPos bench = BlockPos.containing(KEEPER.add(Vec3.directionFromRotation(0.0F, ROOM.yaw())));
		check(level.getBlockState(bench).is(SmithBlocks.BENCH), "There is no workbench in front of the tinker");

		// Above the counter, nothing is in the way of the camera
		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-3, 1, 1), feet.offset(3, 3, 7))) {
			check(level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() || pos.getX() == feet.getX() - 4, level.getBlockState(pos) + " is in the way at " + pos.toShortString());
		}

		check(count(level, SmithBlocks.GEAR_BOARD) == 1 && count(level, SmithBlocks.GEAR_RACK) == 1 && count(level, SmithBlocks.GEAR_STAND) == 2, "Something is missing in the shop");
	}

	private static long count(Level level, Block block) {
		return BlockPos.betweenClosedStream(BlockPos.containing(KEEPER).offset(-14, 0, -14), BlockPos.containing(KEEPER).offset(14, 14, 16))
				.filter(pos -> level.getBlockState(pos).is(block) && level.getBlockEntity(pos) != null).count();
	}

	private static void walkIn(ClientGameTestContext context) {
		context.getInput().holdKey(options -> options.keyUp);
		context.waitFor(c -> c.gui.screen() instanceof WelcomeScreen, 200);
		context.getInput().releaseKey(options -> options.keyUp);
		double y = context.computeOnClient(c -> c.player.getY());
		check(context, y == KEEPER.y, "The floor of the shop is not level with the way in, " + y);
	}

	private static void teleport(ClientGameTestContext context, TestServerContext server, Vec3 feet, Vec3 look) {
		Vec3 way = look.subtract(feet.add(0.0, 1.62, 0.0));
		double yaw = Math.toDegrees(Math.atan2(-way.x, way.z));
		double pitch = Math.toDegrees(-Math.atan2(way.y, way.horizontalDistance()));
		server.runCommand("execute in rex:natura run tp @a %f %f %f %f %f".formatted(feet.x, feet.y, feet.z, yaw, pitch));
		context.waitTicks(10);
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("gear_failed");
			throw new AssertionError(problem);
		}
	}

	private static void check(boolean good, String problem) {
		if (!good) {
			throw new AssertionError(problem);
		}
	}
}
