package io.github.slydera.rex.ore;

import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.mine.MineWorld;
import org.jspecify.annotations.Nullable;

/**
 * Decides which ore a block of rock in one layer is, if any.
 *
 * <p>One random number decides over all ores of the layer together: each has its own slice of the numbers from 0 to 1, as
 * wide as its chance, and what is left is plain rock. So no ore takes chances away from another, and every ore comes as
 * often as its rarity says. Should the slices ever be too wide together, the rarest go first.
 */
public final class OreTable {
	/** Luck helps to find rare ores. More than this would turn whole walls into copper. */
	static final double MAX_COMMON_LUCK = 3.0;

	public final int layer;
	public final List<Ore> ores;

	private OreTable(int layer, List<Ore> ores) {
		this.layer = layer;
		this.ores = ores;
	}

	public static List<OreTable> of(MineWorld world) {
		return IntStream.range(0, world.layers())
				.mapToObj(layer -> new OreTable(layer, Ores.ALL.stream().filter(ore -> ore.layers().contains(layer))
						.sorted(Comparator.comparingInt(Ore::rarity).reversed()).toList()))
				.toList();
	}

	/** The chance for this ore in one block, before {@link OreDroughts} have their say. */
	public static double chance(Ore ore, double luck) {
		return Math.min(1.0, (ore.tier() == OreTier.COMMON ? Math.min(luck, MAX_COMMON_LUCK) : luck) / ore.rarity());
	}

	/**
	 * @param luck     1 for ordinary tools
	 * @param droughts how long the player has been without each ore; changed by this
	 * @param random   from 0 to 1, without 1
	 */
	public @Nullable Ore roll(double luck, OreDroughts droughts, double random) {
		double from = 0.0;
		Ore found = null;

		for (Ore ore : this.ores) {
			double chance = chance(ore, luck);
			from += chance * droughts.factor(ore);

			if (found == null && random < from) {
				found = ore;
				droughts.end(ore);
			} else {
				droughts.extend(ore, chance);
			}
		}

		return found;
	}
}
