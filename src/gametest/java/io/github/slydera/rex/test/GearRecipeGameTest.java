package io.github.slydera.rex.test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.StoneRavagerItem;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.OreDroughts;
import io.github.slydera.rex.ore.OreTable;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.WareRecipe;
import io.github.slydera.rex.smith.WareRecipe.Material;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import org.jspecify.annotations.Nullable;

/**
 * The recipes of the gear shop: whoever mines in the right layer fills up everything at about the same pace. A block is rolled when it is
 * uncovered, not when it is mined. So how much rock comes with the ores depends on how somebody digs: here with the Stone Ravager, the best
 * pickaxe that players can get so far, whose tunnel is one block wide and two high.
 */
public class GearRecipeGameTest {
	/** How far one thing may be ahead of what mining gives on average: 1.15 times is 34% instead of 30%. */
	private static final double UNEVEN = 1.15;
	private static final int PLAYERS = 40;
	private static final double LUCK = StoneRavagerItem.LUCK;
	/** Two blocks mined for each step, and eight uncovered: two in front, two on each side, one above and one below. */
	private static final double ROLLS_PER_BLOCK = 4.0;

	@GameTest
	public void everythingFillsUpAtTheSamePace(GameTestHelper helper) {
		for (WareRecipe recipe : WareRecipe.of(Shop.GEAR)) {
			OreTable table = layer(recipe);

			double rock = rolls(recipe, table, null);

			for (Material material : recipe.materials()) {
				double needed = rolls(recipe, table, entry(table, material) == null ? null : material);
				RexMod.LOGGER.info("[gear] {}: all {} ({}) after digging {} blocks", recipe.ware(), material.id(), material.tier(), Math.round(needed / ROLLS_PER_BLOCK));
				// Surreal and Mythic ones too, on average, or they would be what everybody waits for
				double most = isLucky(material) ? 2.0 : UNEVEN;
				helper.assertTrue(needed < rock * most && needed > rock / most,
						"%s of %s takes %.0f blocks, and the rock %.0f".formatted(material.id(), recipe.ware(), needed, rock));
			}
		}

		helper.succeed();
	}

	/** Not only on average: with the real rolls, everything stands at about the same part all the way. */
	@GameTest(maxTicks = 200)
	public void realPlayersSeeItFillUpEvenly(GameTestHelper helper) {
		for (WareRecipe recipe : WareRecipe.of(Shop.GEAR)) {
			OreTable table = layer(recipe);
			RandomGenerator random = RandomGeneratorFactory.of("Xoshiro256PlusPlus").create(7L);
			Map<String, List<Double>> parts = new HashMap<>();
			int end = (int) (rolls(recipe, table, null) * 0.3);

			for (int i = 0; i < PLAYERS; i++) {
				Map<String, Integer> found = mine(table, random, end);

				for (Material material : recipe.materials()) {
					if (entry(table, material) != null) {
						parts.computeIfAbsent(material.id(), _ -> new ArrayList<>()).add(found.getOrDefault(material.id(), 0) / (double) material.amount());
					}
				}
			}

			for (Material material : recipe.materials()) {
				List<Double> all = parts.get(material.id());

				if (all == null) {
					continue;
				}

				all.sort(null);
				double middle = all.get(PLAYERS / 2);
				RexMod.LOGGER.info(String.format(Locale.ROOT, "[gear] %s when the rock is at 30%%: most players have %.0f%% to %.0f%% of %s, %.0f%% in the middle", recipe.ware(),
						all.get(PLAYERS / 10) * 100.0, all.get(PLAYERS * 9 / 10) * 100.0, material.id(), middle * 100.0));
				// Five of something can only be at 20% or 40%
				double step = 0.05 + 1.0 / material.amount();
				helper.assertTrue(isLucky(material) || Math.abs(middle - 0.3) <= step, "At 30%% of the rock, %s of %s is at %.0f%%".formatted(material.id(), recipe.ware(), middle * 100.0));
			}
		}

		helper.succeed();
	}

	private static Map<String, Integer> mine(OreTable table, RandomGenerator random, int blocks) {
		OreDroughts droughts = new OreDroughts();
		Map<String, Integer> found = new HashMap<>();

		for (int i = 0; i < blocks; i++) {
			OreTable.Entry entry = table.roll(LUCK, droughts, random.nextDouble());

			if (entry != null) {
				found.merge(entry.ore().id(), 1, Integer::sum);
			}
		}

		return found;
	}

	/** Blocks to uncover for all of this material, or for all of the rock if it is null. */
	private static double rolls(WareRecipe recipe, OreTable table, @Nullable Material material) {
		if (material != null) {
			return material.amount() / entry(table, material).chance(LUCK);
		}

		Material rock = recipe.materials().stream().filter(other -> entry(table, other) == null).findFirst().orElseThrow();
		return rock.amount() * ROLLS_PER_BLOCK / (1.0 - table.entries.stream().mapToDouble(entry -> entry.chance(LUCK)).sum());
	}

	/** The layer where the player gets everything. */
	private static OreTable layer(WareRecipe recipe) {
		long ores = recipe.materials().size() - 1;
		return OreTable.of(MineWorld.NATURA, SettingValues.NORMAL).stream()
				.filter(table -> recipe.materials().stream().filter(material -> entry(table, material) != null).count() == ores)
				.findFirst().orElseThrow(() -> new AssertionError(recipe.ware() + " can't be mined in one layer"));
	}

	private static OreTable.Entry entry(OreTable table, Material material) {
		return table.entries.stream().filter(entry -> entry.ore().id().equals(material.id())).findFirst().orElse(null);
	}

	private static boolean isLucky(Material material) {
		return material.tier().compareTo(OreTier.SURREAL) >= 0;
	}
}
