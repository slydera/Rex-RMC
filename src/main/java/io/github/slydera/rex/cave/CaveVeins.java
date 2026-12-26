package io.github.slydera.rex.cave;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.OreRolls;
import io.github.slydera.rex.ore.OreTable;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * Fills the walls of caves with the Common ores of the layer around them, in small groups, as walls of bare rock look dull.
 * The rolls for all other ores stay as they are.
 */
public final class CaveVeins {
	/** This share of the walls is Common ore in the end, together with what the rolls bring. */
	public static final double COMMON = 0.26;
	/** At least this share comes from here, even where the rolls bring enough. */
	static final double LEAST = 0.08;
	private static final int MAX_SIZE = 5;
	/** Smooth white blocks, which don't look like an ore in plain rock. The rolls bring plenty of them. */
	private static final String QUARTZ = "quartz";

	private CaveVeins() {
	}

	/** Which walls get which ore. */
	static Map<BlockPos, Ore> grow(SettingValues settings, MineWorld world, List<BlockPos> walls, @Nullable Cave cave, double luck) {
		RandomGenerator random = OreRolls.RANDOM;
		Map<BlockPos, Ore> veins = new HashMap<>();
		Map<Integer, List<Ore>> ores = new HashMap<>();
		Set<BlockPos> free = new HashSet<>(walls);
		double common = settings.get(Settings.CAVE_ORES);

		for (BlockPos start : walls) {
			int layer = world.blueprint().layer(start.getY());
			OreTable table = cave == null ? settings.tables(world).get(layer) : settings.table(world, cave);
			double share = Math.max(Math.min(LEAST, common), common - table.commonChance(luck));

			// A vein has 1 to MAX_SIZE blocks
			if (random.nextDouble() >= share / ((1 + MAX_SIZE) / 2.0) || !free.remove(start)) {
				continue;
			}

			List<Ore> here = ores.computeIfAbsent(layer, l -> Ores.ALL.stream().filter(ore -> ore.tier() == OreTier.COMMON && ore.layers().contains(l) && !(cave == null && ore.id().equals(QUARTZ))).toList());

			if (here.isEmpty()) {
				continue;
			}

			Ore ore = pick(here, random);
			List<BlockPos> vein = new ArrayList<>(List.of(start));
			int size = 1 + random.nextInt(MAX_SIZE);
			veins.put(start, ore);

			for (int tries = 0; vein.size() < size && tries < 40; tries++) {
				BlockPos next = vein.get(random.nextInt(vein.size())).offset(random.nextInt(3) - 1, random.nextInt(3) - 1, random.nextInt(3) - 1);

				if (world.blueprint().layer(next.getY()) == layer && free.remove(next)) {
					vein.add(next);
					veins.put(next, ore);
				}
			}
		}

		return veins;
	}

	/** The rarer ones come less often, but not as much less as in the layer, so that no cave is full of a single ore. */
	private static Ore pick(List<Ore> ores, RandomGenerator random) {
		double left = random.nextDouble() * ores.stream().mapToDouble(CaveVeins::weight).sum();

		for (Ore ore : ores) {
			left -= weight(ore);

			if (left < 0.0) {
				return ore;
			}
		}

		return ores.getLast();
	}

	private static double weight(Ore ore) {
		return 1.0 / Math.sqrt(ore.rarity());
	}
}
