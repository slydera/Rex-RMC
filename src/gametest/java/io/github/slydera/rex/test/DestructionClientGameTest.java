package io.github.slydera.rex.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.panel.AdminScreen;
import io.github.slydera.rex.client.panel.WarningScreen;
import io.github.slydera.rex.client.ui.StyledButton;
import io.github.slydera.rex.mine.MineCapacity;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Turns world destruction on in the admin panel, wrecks the island in survival, by hand and with TNT, and restores it with the button. */
public class DestructionClientGameTest implements FabricClientGameTest {
	/** On the road, in front of the smithy. */
	private static final String VIEW = "-48.5 72 76.5 facing -48.5 68 48.5";
	private static final BlockPos FROM = new BlockPos(-70, 47, 25);
	private static final BlockPos TO = new BlockPos(-25, 95, 80);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().adjustSettings(creator -> creator.setAllowCommands(true)).create()) {
			TestServerContext server = singleplayer.getServer();
			context.getInput().resizeWindow(1280, 720);
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamemode survival @a");
			server.runCommand("time set 6000");
			server.runCommand("effect give @a minecraft:resistance infinite 4 true");
			server.runCommand("mine unlock @a");
			server.runCommand("execute as @a run mine join natura");
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == MineWorld.NATURA && c.gui.screen() == null, 1200);
			server.runCommand("item replace entity @a hotbar.0 with minecraft:iron_pickaxe");
			server.runCommand("item replace entity @a hotbar.1 with minecraft:tnt 64");
			server.runCommand("item replace entity @a hotbar.2 with minecraft:flint_and_steel");
			BlockPos ground = BlockPos.containing(MineWorld.NATURA.spawn).below().north(3);
			view(context, singleplayer, server, VIEW);
			List<BlockState> before = blocks(context);
			context.takeScreenshot("destruction_before");

			// Off at first
			aim(context, singleplayer, server, ground);
			context.getInput().holdKeyFor(options -> options.keyAttack, 5);
			context.waitTicks(5);
			check(context, isThere(context, server, ground), "The island could be broken with the switch off");

			// The panel opens with "Only me", and the switch is there all the same
			context.runOnClient(c -> c.player.connection.sendCommand("rex panel"));
			context.waitFor(c -> c.gui.screen() instanceof WarningScreen);
			context.waitTicks(3);
			int[] yes = context.computeOnClient(c -> c.gui.screen().children().stream().filter(StyledButton.class::isInstance).map(StyledButton.class::cast)
					.skip(1).findFirst().map(b -> new int[] {b.getX() + b.getWidth() / 2, b.getY() + b.getHeight() / 2}).orElseThrow());
			click(context, yes[0], yes[1]);
			context.waitFor(c -> c.gui.screen() instanceof AdminScreen);
			mineTab(context);
			clickSwitch(context);
			context.takeScreenshot("destruction_tooltip");
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(3);
			context.takeScreenshot("destruction_switch");
			check(context, server.computeOnServer(minecraft -> RexSettings.everyone(minecraft).equals(Map.of(Settings.DESTRUCTION.id, 1.0))), "The switch did not turn it on for everyone");
			context.setScreen(() -> null);

			// By hand
			aim(context, singleplayer, server, ground);
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(5);
			check(context, !isThere(context, server, ground), "The island can't be broken by hand");

			// TNT that the player places and lights
			BlockPos second = ground.west(2);
			aim(context, singleplayer, server, second);
			context.getInput().pressKey(options -> options.keyHotbarSlots[1]);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(5);
			check(context, server.computeOnServer(minecraft -> minecraft.getLevel(MineWorld.NATURA.level).getBlockState(second.above()).is(Blocks.TNT)), "TNT can't be placed on the island");
			context.takeScreenshot("destruction_tnt");
			context.getInput().pressKey(options -> options.keyHotbarSlots[2]);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(100);
			context.takeScreenshot("destruction_crater");
			check(context, !isThere(context, server, second), "The TNT did not break the ground below it");

			// More of it around the smithy
			view(context, singleplayer, server, VIEW);

			for (String place : List.of("-53 68 46", "-48 68 46", "-44 68 46", "-53 73 50", "-46 73 50", "-49 78 46", "-40 67 52", "-57 67 54")) {
				server.runCommand("execute in rex:natura run summon minecraft:tnt %s {fuse:20,explosion_power:6.0f}".formatted(place));
			}

			context.waitTicks(100);
			view(context, singleplayer, server, VIEW);
			context.takeScreenshot("destruction_after");
			int broken = different(before, blocks(context));
			RexMod.LOGGER.info("[test] TNT broke {} blocks in the village", broken);
			check(context, broken > 100, "TNT only broke " + broken + " blocks");

			// The button below the switch, clicked twice
			context.runOnClient(c -> c.player.connection.sendCommand("rex panel"));
			context.waitFor(c -> c.gui.screen() instanceof AdminScreen);
			mineTab(context);
			clickRestore(context);
			context.takeScreenshot("destruction_restore_sure");
			check(context, context.computeOnClient(c -> c.gui.screen() instanceof AdminScreen), "One click was enough");
			clickRestore(context);
			context.waitTicks(3);
			context.takeScreenshot("destruction_restoring");

			for (int i = 0; i < 100 && server.computeOnServer(minecraft -> MineCapacity.isResetting(minecraft.getLevel(MineWorld.NATURA.level))); i++) {
				context.waitTicks(20);
			}

			context.waitTicks(60);
			view(context, singleplayer, server, VIEW);
			context.takeScreenshot("destruction_restored");
			int left = different(before, blocks(context));
			check(context, left == 0, left + " blocks still look different to the player");
			check(context, isThere(context, server, ground) && isThere(context, server, second), "The ground at the spawn is not back");
		}
	}

	private static void view(ClientGameTestContext context, TestSingleplayerContext singleplayer, TestServerContext server, String view) {
		server.runCommand("execute in rex:natura run setblock -49 71 76 minecraft:barrier");
		server.runCommand("execute in rex:natura run tp @a " + view);
		MineClientGameTest.waitForChunks(context, singleplayer.getConnection());
	}

	/** Two blocks away from it, looking at its top. */
	private static void aim(ClientGameTestContext context, TestSingleplayerContext singleplayer, TestServerContext server, BlockPos pos) {
		context.getInput().pressKey(options -> options.keyHotbarSlots[0]);
		server.runCommand("execute in rex:natura run tp @a %f %d %f 180 39".formatted(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 2.5));
		MineClientGameTest.waitForChunks(context, singleplayer.getConnection());
		check(context, context.computeOnClient(c -> c.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(pos)), "The player does not look at " + pos);
	}

	/** For the player and for the server. */
	private static boolean isThere(ClientGameTestContext context, TestServerContext server, BlockPos pos) {
		boolean shown = context.computeOnClient(c -> !c.level.getBlockState(pos).isAir());
		boolean real = server.computeOnServer(minecraft -> !minecraft.getLevel(MineWorld.NATURA.level).getBlockState(pos).isAir());
		check(context, shown == real, "The player sees " + shown + " and the server " + real);
		return real;
	}

	/** The village as the player sees it, without the barrier to stand on. Grass grows and withers all the time. */
	private static List<BlockState> blocks(ClientGameTestContext context) {
		return context.computeOnClient(c -> {
			List<BlockState> blocks = new ArrayList<>();
			BlockPos.betweenClosed(FROM, TO).forEach(pos -> {
				BlockState state = c.level.getBlockState(pos);
				blocks.add(state.is(Blocks.BARRIER) ? Blocks.AIR.defaultBlockState() : state.is(Blocks.GRASS_BLOCK) ? Blocks.DIRT.defaultBlockState() : state);
			});
			return blocks;
		});
	}

	private static int different(List<BlockState> before, List<BlockState> after) {
		int count = 0;

		for (int i = 0; i < before.size(); i++) {
			count += before.get(i) == after.get(i) ? 0 : 1;
		}

		return count;
	}

	private record Panel(int left, int top, int right) {
	}

	private static Panel panel(ClientGameTestContext context) {
		return context.computeOnClient(c -> {
			int width = c.getWindow().getGuiScaledWidth();
			int height = c.getWindow().getGuiScaledHeight();
			int w = Math.clamp(width - 16, 304, 450);
			int h = Math.clamp(height - 16, 224, 300);
			return new Panel((width - w) / 2, (height - h) / 2, (width - w) / 2 + w);
		});
	}

	private static void mineTab(ClientGameTestContext context) {
		context.waitTicks(3);
		click(context, panel(context).left + 38, panel(context).top + 28 + 3 * 19 + 8);
	}

	/** The first setting of the page, below a heading. */
	private static void clickSwitch(ClientGameTestContext context) {
		click(context, panel(context).right - 6 - 6 - 13 - 14, panel(context).top + 46 + 16 + 11);
	}

	private static void clickRestore(ClientGameTestContext context) {
		click(context, panel(context).left + 200, panel(context).top + 46 + 16 + 24 + 10);
	}

	private static void click(ClientGameTestContext context, int x, int y) {
		double scale = context.computeOnClient(c -> (double) c.getWindow().getGuiScale());
		context.getInput().setCursorPos((x + 0.5) * scale, (y + 0.5) * scale);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("destruction_failed");
			throw new AssertionError(problem);
		}
	}
}
