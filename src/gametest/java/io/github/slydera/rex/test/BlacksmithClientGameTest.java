package io.github.slydera.rex.test;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.slydera.rex.client.smith.SmithAct;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.smith.BlacksmithEntity;
import io.github.slydera.rex.smith.BlacksmithEntity.Gesture;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The blacksmith in front of a small forge: everything he does, from near and far, to look at by eye. */
public class BlacksmithClientGameTest implements FabricClientGameTest {
	/** Of the eyes of a player who stands there. */
	private static final double EYES = 1.62;
	private static final int BLEND_TICKS = 14;

	/** Where he stands. He looks along the Z axis. */
	private Vec3 smith;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		AtomicInteger blows = new AtomicInteger();
		SmithAct.onBlow((smith, where, strength) -> blows.addAndGet(strength > 0.9F ? 1 : 0));

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			context.getInput().resizeWindow(1280, 720);

			for (String command : new String[] {"gamerule minecraft:send_command_feedback false", "gamerule minecraft:advance_time false", "gamerule minecraft:spawn_mobs false",
					"kill @e[type=!player]", "time set 13500", "gamemode creative @a", "clear @a", "attribute @p minecraft:gravity base set 0"}) {
				server.runCommand(command);
			}

			context.waitTicks(20);
			this.smith = context.computeOnClient(c -> Vec3.atBottomCenterOf(c.player.blockPosition())).add(0.0, 0.0, -10.0);
			this.build(server);
			server.runCommand("summon rex:blacksmith %f %f %f {Rotation:[0f,0f]}".formatted(this.smith.x, this.smith.y, this.smith.z));
			this.stand(context, server, 0.0, 0.0, 5.0, 1.2, 70);
			context.takeScreenshot("smith_name");
			this.stand(context, server, 0.0, 0.1, 9.5, 1.2, 70);
			context.takeScreenshot("smith_no_name");
			context.runOnClient(c -> c.gui.hud.toggle());

			// Nobody is close: he works
			this.stand(context, server, 4.0, 0.6, 6.5, 0.95, 30);
			this.waitForBlow(context, blows);
			context.takeScreenshot("smith_hammer_hit");
			context.waitTicks(1);
			context.takeScreenshot("smith_hammer_after");
			context.waitTicks(3);
			context.takeScreenshot("smith_hammer_sparks");
			context.waitTicks(11);
			context.takeScreenshot("smith_hammer_up");
			this.stand(context, server, 7.5, 0.0, 0.8, 1.1, 30);
			this.waitForBlow(context, blows);
			context.takeScreenshot("smith_hammer_side");
			this.stand(context, server, 1.5, 0.2, 7.0, 1.2, 30);
			this.waitForBlow(context, blows);
			context.waitTicks(15);
			context.takeScreenshot("smith_hammer_front_up");

			// A player comes close: he looks up
			this.stand(context, server, 0.15, 0.25, 2.1, 1.42, 55);
			context.waitTicks(20);
			int before = blows.get();
			context.takeScreenshot("smith_rest_portrait");
			context.waitTicks(60);
			check(blows.get() == before, "He goes on hammering although a player is close");
			this.stand(context, server, 2.6, 0.0, 2.6, 1.0, 60);
			context.takeScreenshot("smith_rest_side");
			this.stand(context, server, 0.0, 0.2, 4.6, 1.0, 45);
			context.takeScreenshot("smith_rest");

			for (Gesture gesture : new Gesture[] {Gesture.LISTEN, Gesture.TALK, Gesture.EXPLAIN, Gesture.LAUGH, Gesture.THINK, Gesture.POINT, Gesture.FORGE, Gesture.GIVE}) {
				String name = "smith_" + gesture.name().toLowerCase(Locale.ROOT);
				context.runOnClient(c -> {
					find(c).show(gesture == Gesture.GIVE ? Pickaxe.STONE_RAVAGER.stack() : ItemStack.EMPTY);
					find(c).gesture(gesture);
				});
				this.stand(context, server, 0.5, 0.2, 2.3, 1.4, 60);
				context.waitTicks(BLEND_TICKS);
				context.takeScreenshot(name + "_portrait");
				this.stand(context, server, 1.7, 0.3, 3.6, 1.05, 45);
				context.takeScreenshot(name);
			}

			// The way from one move to the next
			for (int i = 0; i < 5; i++) {
				if (i == 0) {
					context.runOnClient(c -> find(c).gesture(Gesture.LISTEN));
				}

				context.waitTicks(2);
				context.takeScreenshot("smith_change_" + i);
			}

			context.runOnClient(c -> find(c).gesture(Gesture.WORK));
			this.stand(context, server, 2.0, 0.3, -2.0, 1.1, 70);
			context.takeScreenshot("smith_back");
			server.runCommand("summon minecraft:mannequin %f %f %f {Rotation:[0f,0f]}".formatted(this.smith.x - 1.6, this.smith.y, this.smith.z + 0.2));
			this.stand(context, server, -0.8, 0.0, 5.0, 1.0, 50);
			context.waitTicks(10);
			context.takeScreenshot("smith_scale");
		}
	}

	private void build(TestServerContext server) {
		for (String command : new String[] {
				"fill ~-5 ~-1 ~-3 ~5 ~-1 ~8 minecraft:spruce_planks", "fill ~-5 ~ ~-4 ~5 ~5 ~-3 minecraft:stone_bricks", "fill ~-1 ~ ~-3 ~1 ~1 ~-3 minecraft:blast_furnace[facing=south,lit=true]",
				"fill ~-2 ~2 ~-3 ~2 ~2 ~-3 minecraft:polished_andesite", "setblock ~ ~ ~1 minecraft:anvil[facing=west]", "setblock ~-3 ~2 ~-2 minecraft:lantern[hanging=false]",
				"setblock ~-3 ~1 ~-2 minecraft:spruce_log", "setblock ~-3 ~ ~-2 minecraft:spruce_log", "setblock ~3 ~1 ~-2 minecraft:lantern", "setblock ~3 ~ ~-2 minecraft:barrel",
				"setblock ~-2 ~3 ~2 minecraft:lantern", "setblock ~2 ~3 ~2 minecraft:lantern"}) {
			server.runCommand("execute positioned %f %f %f run ".formatted(this.smith.x, this.smith.y, this.smith.z) + command);
		}
	}

	/** Goes there and looks at him. All in blocks from where he stands: to his left, above the floor, in front of him. */
	private void stand(ClientGameTestContext context, TestServerContext server, double x, double y, double z, double atHeight, int fov) {
		Vec3 feet = this.smith.add(x, y, z);
		Vec3 way = this.smith.add(0.0, atHeight, 0.25).subtract(feet.add(0.0, EYES, 0.0));
		double yaw = Math.toDegrees(Math.atan2(-way.x, way.z));
		double pitch = Math.toDegrees(-Math.atan2(way.y, way.horizontalDistance()));
		server.runCommand("tp @a %f %f %f %f %f".formatted(feet.x, feet.y, feet.z, yaw, pitch));
		context.runOnClient(c -> c.options.fov().set(fov));
		context.waitTicks(16);
	}

	private void waitForBlow(ClientGameTestContext context, AtomicInteger blows) {
		int before = blows.get();
		context.waitFor(c -> blows.get() > before, 200);
	}

	private static BlacksmithEntity find(Minecraft client) {
		for (var entity : client.level.entitiesForRendering()) {
			if (entity instanceof BlacksmithEntity smith) {
				return smith;
			}
		}

		throw new AssertionError("There is no blacksmith");
	}

	private static void check(boolean good, String problem) {
		if (!good) {
			throw new AssertionError(problem);
		}
	}
}
