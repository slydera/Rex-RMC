package io.github.slydera.rex.test;

import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.RexItems;
import io.github.slydera.rex.mine.MinePickaxes;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Mines in World 1 with Minecraft's own pickaxes and those of the mod: one tap for each block, twice the reach, and no wear. */
public class MinePickaxesClientGameTest implements FabricClientGameTest {
	private static final List<Item> PICKAXES = List.of(Items.WOODEN_PICKAXE, Items.IRON_PICKAXE, Items.NETHERITE_PICKAXE, RexItems.STONE_RAVAGER, RexItems.PRISM_OF_CHAOS);
	/** Where the player's eyes are, deep in the rock. */
	private static final BlockPos EYES = new BlockPos(108, MineWorld.NATURA.blueprint().layerTop() - 29, 0);
	/** Blocks that are in reach from {@link #EYES}, straight ahead. */
	private static final int REACH = 8;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			context.getInput().resizeWindow(1280, 720);
			server.runCommand("gamemode survival @a");
			server.runCommand("effect give @a minecraft:night_vision infinite 0 true");
			double usual = context.computeOnClient(c -> c.player.blockInteractionRange());
			server.runCommand("mine unlock @a");
			server.runCommand("execute as @a run mine join natura");
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == MineWorld.NATURA && c.gui.screen() == null, 1200);

			for (int i = 0; i < PICKAXES.size(); i++) {
				ItemStack stack = new ItemStack(PICKAXES.get(i));
				int slot = i;
				server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().getInventory().setItem(slot, stack));
			}

			// Only what the player aims at counts here
			server.runOnServer(s -> {
				RexSettings.setForEveryone(s, Settings.ABILITY_RATE, 0.0);
				RexSettings.setForEveryone(s, Settings.TUNNEL, 0.0);
				RexSettings.setForEveryone(s, Settings.CAVE_BY_HAND, 0.0);
			});

			for (int i = 0; i < PICKAXES.size(); i++) {
				Item pickaxe = PICKAXES.get(i);
				select(context, i);
				fill(context, server);
				context.takeScreenshot("mine_pickaxe_" + i);
				check(context, context.computeOnClient(c -> c.player.blockInteractionRange()) == usual * 2.0, pickaxe + " reaches " + context.computeOnClient(c -> c.player.blockInteractionRange()));

				for (int taps = 1; taps <= 4; taps++) {
					context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
					context.waitTicks(3);
					check(context, mined(server) == taps, pickaxe + " mined " + mined(server) + " blocks with " + taps + " taps");
				}

				// Held: one block at once, and the next ones when it is their turn
				fill(context, server);
				int ticks = pickaxe == RexItems.PRISM_OF_CHAOS ? 1 : pickaxe == RexItems.STONE_RAVAGER ? MinePickaxes.RAVAGER_TICKS : MinePickaxes.TICKS;
				int time = Math.min(20, ticks * (REACH - 1));
				context.getInput().holdKeyFor(options -> options.keyAttack, time);
				context.waitTicks(3);
				int mined = mined(server);
				check(context, Math.abs(mined - time / ticks) <= 1, pickaxe + " mined " + mined + " blocks in " + time + " ticks");
				check(context, context.computeOnClient(c -> c.player.getMainHandItem().getDamageValue()) == 0, pickaxe + " wears out");
			}

			// The whole way through, from nearly as far as one can reach
			select(context, 2);
			fill(context, server);
			context.getInput().holdKeyFor(options -> options.keyAttack, 60);
			context.waitTicks(3);
			context.takeScreenshot("mine_pickaxe_reach");
			check(context, mined(server) == REACH, "Only " + mined(server) + " blocks are in reach");

			server.runCommand("execute as @a run mine leave");
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == null && c.gui.screen() == null, 1200);
			context.waitTicks(10);
			check(context, context.computeOnClient(c -> c.player.blockInteractionRange()) == usual, "The reach is still doubled outside");
			check(context, !context.computeOnClient(c -> MinePickaxes.breaksWithOneTap(c.player)), "One tap is still enough outside");
		}
	}

	private static void select(ClientGameTestContext context, int slot) {
		context.getInput().pressKey(options -> options.keyHotbarSlots[slot]);
	}

	/** Nothing but rock around the player. */
	private static void fill(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.getLevel(MineWorld.NATURA.level);
			level.getChunk(EYES);

			for (BlockPos pos : BlockPos.betweenClosed(EYES.offset(-1, -2, -2), EYES.offset(REACH + 3, 2, 2))) {
				level.setBlockAndUpdate(pos, MineWorld.NATURA.blueprint().rock(EYES.getY()));
			}

			level.removeBlock(EYES, false);
			level.removeBlock(EYES.below(), false);
		});
		server.runCommand("execute in rex:natura run tp @a %d.5 %d %d.5 -90 0".formatted(EYES.getX(), EYES.getY() - 1, EYES.getZ()));
		context.waitTicks(30);
	}

	/** How many blocks are gone in front of the player's eyes. */
	private static int mined(TestServerContext server) {
		return server.computeOnServer(s -> {
			ServerLevel level = s.getLevel(MineWorld.NATURA.level);
			int count = 0;

			for (int i = 1; i <= REACH + 3; i++) {
				count += level.getBlockState(EYES.east(i)).isAir() ? 1 : 0;
			}

			return count;
		});
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("mine_pickaxe_failed");
			throw new AssertionError(problem);
		}
	}
}
