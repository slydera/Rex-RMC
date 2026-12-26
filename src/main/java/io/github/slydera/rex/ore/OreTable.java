package io.github.slydera.rex.ore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Decides which ore a block of rock in one layer or one type of cave is, if any.
 *
 * <p>One random number decides over all ores of the place together: each has its own slice of the numbers from 0 to 1, as
 * wide as its chance, and what is left is plain rock. So no ore takes chances away from another, and every ore comes as
 * often as its rarity says. Should the slices ever be too wide together, the rarest go first.
 */
public final class OreTable {
	/** Luck helps to find rare ores. More than this would turn whole walls into copper. */
	public static final double MAX_COMMON_LUCK = 3.0;

	/**
	 * An ore, and how rare it is here.
	 *
	 * @param oneIn   it is 1 in this many blocks
	 * @param maxLuck more luck than this is of no use for it
	 */
	public record Entry(Ore ore, double oneIn, double maxLuck) {
		public Entry(Ore ore, double oneIn) {
			this(ore, oneIn, ore.tier() == OreTier.COMMON ? MAX_COMMON_LUCK : Double.MAX_VALUE);
		}

		/** For people. */
		public int rarity() {
			return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, Math.round(this.oneIn)));
		}

		/** The chance for this ore in one block, before {@link OreDroughts} have their say. */
		public double chance(double luck) {
			return Math.min(1.0, Math.min(luck, this.maxLuck) / this.oneIn);
		}

		/** Common ores come so often that they need no help against droughts. */
		private boolean isCommon() {
			return this.ore.tier() == OreTier.COMMON;
		}
	}

	/** Counted from 0, or -1 for a cave. */
	public final int layer;
	/** Null for a layer. */
	public final @Nullable Cave cave;
	public final List<Entry> entries;

	private final boolean helpsInDroughts;

	private OreTable(int layer, @Nullable Cave cave, List<Entry> entries, SettingValues settings) {
		this.layer = layer;
		this.cave = cave;
		this.entries = entries.stream().sorted(Comparator.comparingDouble(Entry::oneIn).reversed()).toList();
		this.helpsInDroughts = settings.on(Settings.DROUGHTS);
	}

	/** The tables of all layers. */
	public static List<OreTable> of(MineWorld world, SettingValues settings) {
		return IntStream.range(0, world.layers())
				.mapToObj(layer -> {
					List<Entry> entries = new ArrayList<>();
					Ores.ALL.stream().filter(ore -> ore.layers().contains(layer)).forEach(ore -> add(entries, ore, ore.rarity(), settings));
					return new OreTable(layer, null, entries, settings);
				})
				.toList();
	}

	public static OreTable of(MineWorld world, Cave cave, SettingValues settings) {
		List<Entry> entries = new ArrayList<>();

		for (Ore ore : Ores.ALL) {
			Integer rarity = cave.ores().get(ore.id());

			if (rarity != null) {
				add(entries, ore, rarity, settings);
			} else if (cave.others() > 0.0 && ore.layers().stream().anyMatch(layer -> layer < world.layers())) {
				add(entries, ore, Math.round(ore.rarity() * cave.others()), settings);
			}
		}

		return new OreTable(-1, cave, entries, settings);
	}

	/** Unless there is none of it with these settings. */
	private static void add(List<Entry> entries, Ore ore, double listed, SettingValues settings) {
		double oneIn = settings.rarity(ore, listed);

		if (oneIn > 0.0) {
			entries.add(new Entry(ore, oneIn, ore.tier() == OreTier.COMMON ? settings.get(Settings.COMMON_LUCK) : Double.MAX_VALUE));
		}
	}

	/** What the ore looks like here. */
	public BlockState state(Ore ore, BlockPos pos) {
		return this.cave == null ? ore.state(this.layer) : this.cave.oreAt(ore, pos);
	}

	/** Which share of the blocks is Common ore, without droughts. */
	public double commonChance(double luck) {
		return this.entries.stream().filter(Entry::isCommon).mapToDouble(entry -> entry.chance(luck)).sum();
	}

	/**
	 * @param luck     1 for ordinary tools
	 * @param droughts how long the player has been without each ore; changed by this
	 * @param random   from 0 to 1, without 1
	 */
	public @Nullable Entry roll(double luck, OreDroughts droughts, double random) {
		double from = 0.0;
		Entry found = null;

		for (Entry entry : this.entries) {
			double chance = entry.chance(luck);

			if (entry.isCommon() || !this.helpsInDroughts) {
				from += chance;

				if (found == null && random < from) {
					found = entry;
				}

				continue;
			}

			String id = entry.ore.id();
			from += chance * droughts.factor(id);

			if (found == null && random < from) {
				found = entry;
				droughts.end(id);
			} else {
				droughts.extend(id, chance);
			}
		}

		return found;
	}
}
