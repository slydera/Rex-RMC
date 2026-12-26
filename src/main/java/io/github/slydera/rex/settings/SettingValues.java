package io.github.slydera.rex.settings;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.CaveRolls;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.OreTable;
import net.minecraft.util.RandomSource;
import org.jspecify.annotations.Nullable;

/** What all {@link Settings} are for somebody. This never changes: when a setting does, there is a new one of these. */
public final class SettingValues {
	/** As if nobody had ever changed anything. */
	public static final SettingValues NORMAL = new SettingValues(Map.of(), Map.of());
	private static final int TICKS = 20;

	private final double[] values = new double[Settings.ALL.size()];
	// Made when they are first needed, as they take a moment to work out
	private final Map<MineWorld, List<OreTable>> layerTables = new EnumMap<>(MineWorld.class);
	private final Map<MineWorld, Map<Cave, OreTable>> caveTables = new EnumMap<>(MineWorld.class);
	private @Nullable List<CaveRolls.Type> caveTypes;

	/** @param personal goes before what is for everyone */
	SettingValues(Map<String, Double> everyone, Map<String, Double> personal) {
		for (Setting setting : Settings.ALL) {
			Double value = setting.personal ? personal.get(setting.id) : null;

			if (value == null) {
				value = everyone.get(setting.id);
			}

			this.values[setting.index] = value == null ? setting.normal : setting.clamp(value);
		}
	}

	public double get(Setting setting) {
		return this.values[setting.index];
	}

	public int whole(Setting setting) {
		return (int) Math.round(this.get(setting));
	}

	public boolean on(Setting setting) {
		return this.get(setting) > 0.0;
	}

	/** Of a setting in seconds. */
	public int ticks(Setting setting) {
		return (int) Math.round(this.get(setting) * TICKS);
	}

	/** Blocks per tick, of a setting in blocks per second. */
	public double perTick(Setting setting) {
		return this.get(setting) / TICKS;
	}

	/** Also when somebody has set the least higher than the most. */
	public int between(RandomSource random, Setting least, Setting most) {
		return between(random, this.whole(least), this.whole(most));
	}

	public int ticksBetween(RandomSource random, Setting least, Setting most) {
		return between(random, this.ticks(least), this.ticks(most));
	}

	private static int between(RandomSource random, int least, int most) {
		return random.nextIntBetweenInclusive(Math.min(least, most), Math.max(least, most));
	}

	/** From 0 to 1, of a setting that is a rarity. */
	public double chance(Setting setting) {
		double rarity = this.get(setting);
		return rarity <= 0.0 ? 0.0 : 1.0 / rarity;
	}

	/**
	 * How rare an ore is with these settings: 1 in this many blocks, or 0 if there is none.
	 *
	 * @param listed how rare it is normally. In caves that can be another number than elsewhere, and changes as much
	 */
	public double rarity(Ore ore, double listed) {
		Setting setting = Settings.of(ore);
		double times = this.get(Settings.of(ore.tier())) * this.get(Settings.ORE_RATE);
		return times <= 0.0 ? 0.0 : listed * this.get(setting) / setting.normal / times;
	}

	/** The ores of each layer. */
	public List<OreTable> tables(MineWorld world) {
		return this.layerTables.computeIfAbsent(world, w -> OreTable.of(w, this));
	}

	public OreTable table(MineWorld world, Cave cave) {
		return this.caveTables.computeIfAbsent(world, w -> new HashMap<>()).computeIfAbsent(cave, c -> OreTable.of(world, c, this));
	}

	public List<CaveRolls.Type> caveTypes() {
		if (this.caveTypes == null) {
			this.caveTypes = CaveRolls.types(this);
		}

		return this.caveTypes;
	}

	/** Everything that isn't normal. */
	Map<String, Double> changed() {
		Map<String, Double> changed = new HashMap<>();

		for (Setting setting : Settings.ALL) {
			if (this.get(setting) != setting.normal) {
				changed.put(setting.id, this.get(setting));
			}
		}

		return changed;
	}
}
