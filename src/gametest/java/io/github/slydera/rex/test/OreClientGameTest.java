package io.github.slydera.rex.test;

import java.util.Comparator;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.mine.EndlessRock;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.OreBlock;
import io.github.slydera.rex.ore.OreRolls;
import io.github.slydera.rex.ore.OreTable;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.SettingValues;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Puts every ore on a stand, a picture for each layer, and digs tunnels to see them in the rock. */
public class OreClientGameTest implements FabricClientGameTest {
	private static final MineWorld WORLD = MineWorld.NATURA;
	private static final int COLUMNS = 7;
	private static final int[] TUNNELS = {0, 2, 5, 7};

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
			context.getInput().resizeWindow(1600, 900);
			context.runOnClient(c -> {
				c.options.renderDistance().set(8);
				c.options.fov().set(50);
			});
			modelsLoad(context);
			gallery(context, server);
			creativeTab(context, server);
			tunnels(context, server, singleplayer);
		}
	}

	private static void modelsLoad(ClientGameTestContext context) {
		List<String> broken = context.computeOnClient(c -> Ores.ALL.stream().filter(ore -> ore.block() instanceof OreBlock)
				.filter(ore -> c.getModelManager().getBlockStateModelSet().get(ore.block().defaultBlockState()) == c.getModelManager().getBlockStateModelSet().missingModel())
				.map(Ore::id).toList());

		if (!broken.isEmpty()) {
			throw new AssertionError("No model for " + broken);
		}
	}

	private static void gallery(ClientGameTestContext context, TestServerContext server) {
		for (int layer = 0; layer < WORLD.layers(); layer++) {
			int number = layer;
			BlockPos corner = new BlockPos(200 * layer, 100, 0);
			server.runCommand("tp @a %d.5 %.1f %d.5 180 17".formatted(corner.getX() + COLUMNS - 1, corner.getY() + 3.0, 9));
			context.waitTicks(20);
			server.runOnServer(minecraft -> {
				ServerLevel level = minecraft.overworld();
				List<Ore> ores = Ores.ALL.stream().filter(ore -> ore.layers().contains(number)).sorted(Comparator.comparingInt(Ore::rarity)).toList();
				BlockPos.betweenClosed(corner.offset(-6, -1, -14), corner.offset(COLUMNS * 2 + 4, -1, 10)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.POLISHED_DEEPSLATE.defaultBlockState()));

				for (int i = 0; i < ores.size(); i++) {
					int row = i / COLUMNS;
					BlockPos pos = corner.offset(i % COLUMNS * 2, row, -row * 3);

					for (int down = 1; down <= row; down++) {
						level.setBlockAndUpdate(pos.below(down), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
					}

					level.setBlockAndUpdate(pos, ores.get(i).state(number));
				}
			});
			server.runCommand("time set 5000");
			context.waitTicks(120);
			context.takeScreenshot("ores_" + (layer + 1));
			server.runCommand("time set 18000");
			context.waitTicks(20);
			context.takeScreenshot("ores_" + (layer + 1) + "_night");
		}
	}

	private static void creativeTab(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode creative @a");
		server.runOnServer(minecraft -> {
			ServerPlayer player = minecraft.getPlayerList().getPlayers().getFirst();
			List<Ore> rarest = Ores.ALL.stream().sorted(Comparator.comparingInt(Ore::rarity).reversed()).toList();

			for (int i = 0; i < 36; i++) {
				player.getInventory().setItem(i, new ItemStack(rarest.get(i).block()));
			}
		});
		context.waitTicks(10);
		context.getInput().pressKey(options -> options.keyInventory);
		context.waitTicks(10);
		context.getInput().setCursorPos(612, 606);
		context.waitTicks(5);
		context.takeScreenshot("ores_inventory");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(5);
	}

	private static void tunnels(ClientGameTestContext context, TestServerContext server, TestSingleplayerContext singleplayer) {
		server.runCommand("mine unlock @a");
		server.runCommand("execute as @a run mine join natura");
		context.waitFor(c -> c.level != null && MineWorld.of(c.level) == WORLD && c.gui.screen() == null, 1200);
		server.runCommand("gamemode survival @a");
		server.runCommand("clear @a");
		context.runOnClient(c -> c.options.fov().set(70));

		for (int layer : TUNNELS) {
			BlockPos start = new BlockPos(1000 + 200 * layer, Math.min(WORLD.blueprint().layerTop() - layer * 64 - 32, WORLD.blueprint().rockTop() - 8), 0);
			server.runOnServer(minecraft -> {
				ServerLevel level = minecraft.getLevel(WORLD.level);
				level.getChunk(start);
				EndlessRock.prepare(level, start);
				EndlessRock.prepare(level, start.above());
				level.removeBlock(start, false);
				level.removeBlock(start.above(), false);
			});
			server.runCommand("execute in rex:natura run tp @a %d.5 %d %d.5 -90 0".formatted(start.getX(), start.getY(), start.getZ()));
			context.waitTicks(20);
			MineClientGameTest.waitForChunks(context, singleplayer.getConnection());
			int ores = server.computeOnServer(minecraft -> dig(minecraft.getPlayerList().getPlayers().getFirst(), start, layer));
			RexMod.LOGGER.info("[ores] {} ores around a tunnel in layer {}", ores, layer + 1);
			context.waitTicks(100);
			context.takeScreenshot("ores_tunnel_" + (layer + 1));
			context.getInput().pressKey(InputConstants.KEY_N);
			context.waitTicks(100);
			context.takeScreenshot("ores_tunnel_" + (layer + 1) + "_night_vision");
			context.getInput().pressKey(InputConstants.KEY_N);
			context.waitTicks(5);
		}
	}

	/** A tunnel 3 wide and 3 high, and a few of the rarest ores in its walls. */
	private static int dig(ServerPlayer player, BlockPos start, int layer) {
		ServerLevel level = player.level();
		player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_PICKAXE));

		for (int x = 0; x <= 18; x++) {
			for (int y = 0; y <= 2; y++) {
				for (int z = -1; z <= 1; z++) {
					BlockPos pos = start.offset(x, y, z);

					if (!level.getBlockState(pos).isAir()) {
						player.gameMode.destroyBlock(pos);
					}
				}
			}
		}

		int count = 0;

		for (BlockPos pos : BlockPos.betweenClosed(start.offset(0, -1, -2), start.offset(19, 3, 2))) {
			count += level.getBlockState(pos).isAir() || WORLD.blueprint().layerOf(level.getBlockState(pos)) >= 0 ? 0 : 1;
		}

		List<Ore> rarest = SettingValues.NORMAL.tables(WORLD).get(layer).entries.stream().map(OreTable.Entry::ore).filter(ore -> ore.tier() != OreTier.COMMON).toList();

		for (int i = 0; i < 6; i++) {
			OreRolls.reveal(player, start.offset(4 + i * 2, i % 3, i % 2 == 0 ? -2 : 2), rarest.get(i), layer);
		}

		return count;
	}
}
