package io.github.slydera.rex.settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.PrismConfig;
import io.github.slydera.rex.StoneRavagerItem;
import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.CaveRolls;
import io.github.slydera.rex.cave.CaveShape;
import io.github.slydera.rex.cave.CaveVeins;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.gear.GearItem;
import io.github.slydera.rex.mine.IslandMovement;
import io.github.slydera.rex.mine.MinePickaxes;
import io.github.slydera.rex.mine.MineRooms;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.OreTable;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.Setting.Kind;
import io.github.slydera.rex.settings.Setting.Page;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

/**
 * Everything that the admin panel can change, in the order in which it is shown. What is normal comes from the constants
 * next to the code that uses it. For a new one, add a line here and its texts, {@code setting.rex.<id>} and
 * {@code setting.rex.<id>.about}, and read it from the {@link SettingValues} of a player.
 */
public final class Settings {
	/** Rarer than any ore of REx. */
	private static final int MAX_RARITY = 100_000_000;
	private static final int TICKS = 20;
	private static final List<Setting> LIST = new ArrayList<>();
	private static final Map<String, Setting> BY_ID = new HashMap<>();

	// The pickaxe
	public static final Setting ABILITY_RATE = times("abilities.rate", Page.ABILITIES, "prism", 1.0, 100.0);
	public static final Setting PICKAXE_LUCK = times("pickaxe.luck", Page.ABILITIES, "prism", PrismConfig.PICKAXE_LUCK, 1000.0);
	public static final Setting PICKAXE_REACH = add("pickaxe.reach", Page.ABILITIES, "prism", Kind.TIMES, 1.0 + PrismConfig.REACH_BONUS, 1.0, 10.0);

	public static final Setting REFRACTION_CHANCE = rarity("refraction.chance", Page.ABILITIES, "refraction", PrismConfig.REFRACTION_CHANCE);
	public static final Setting REFRACTION_LUCK = times("refraction.luck", Page.ABILITIES, "refraction", PrismConfig.REFRACTION_LUCK, 1000.0);
	public static final Setting REFRACTION_BOUNCES = number("refraction.bounces", Page.ABILITIES, "refraction", PrismConfig.REFRACTION_BOUNCES, 0, 60);
	public static final Setting REFRACTION_LENGTH = number("refraction.length", Page.ABILITIES, "refraction", (int) PrismConfig.REFRACTION_SEGMENT_LENGTH, 2, 64);

	public static final Setting SHOTGUN_CHANCE = rarity("shotgun.chance", Page.ABILITIES, "shotgun", PrismConfig.SHOTGUN_CHANCE);
	public static final Setting SHOTGUN_LUCK = times("shotgun.luck", Page.ABILITIES, "shotgun", PrismConfig.SHOTGUN_LUCK, 1000.0);
	public static final Setting SHOTGUN_TIME = seconds("shotgun.time", Page.ABILITIES, "shotgun", PrismConfig.SHOTGUN_TICKS, 0.1, 10.0);
	public static final Setting SHARD_SPEED = decimal("shotgun.speed", Page.ABILITIES, "shotgun", PrismConfig.SHARD_SPEED * TICKS, 1.0, 40.0);
	public static final Setting SHARD_RADIUS = decimal("shotgun.radius", Page.ABILITIES, "shotgun", PrismConfig.SHARD_RADIUS, 0.1, 5.0);
	public static final Setting SHOTGUN_SPREAD = number("shotgun.spread", Page.ABILITIES, "shotgun", (int) PrismConfig.SHOTGUN_SPREAD_DEGREES, 0, 80);

	/** Every so many shotguns, not a chance. */
	public static final Setting BEAM_EVERY = number("beam.every", Page.ABILITIES, "beam", PrismConfig.PRISM_BEAM_EVERY, 0, 1000);
	public static final Setting BEAM_LUCK = times("beam.luck", Page.ABILITIES, "beam", PrismConfig.PRISM_BEAM_LUCK, 1000.0);
	public static final Setting BEAM_RADIUS = decimal("beam.radius", Page.ABILITIES, "beam", PrismConfig.PRISM_BEAM_RADIUS, 0.5, 8.0);
	public static final Setting BEAM_LENGTH = number("beam.length", Page.ABILITIES, "beam", PrismConfig.PRISM_BEAM_LENGTH, 4, 64);

	public static final Setting BURST_CHANCE = rarity("burst.chance", Page.ABILITIES, "burst", PrismConfig.BURST_CHANCE);
	public static final Setting BURST_LUCK = times("burst.luck", Page.ABILITIES, "burst", PrismConfig.BURST_LUCK, 1000.0);
	public static final Setting BURST_ORBS = number("burst.orbs", Page.ABILITIES, "burst", PrismConfig.BURST_ORBS, 1, 40);
	public static final Setting BURST_TIME = seconds("burst.time", Page.ABILITIES, "burst", PrismConfig.BURST_ORB_TICKS, 0.1, 10.0);
	public static final Setting ORB_SPEED = decimal("burst.speed", Page.ABILITIES, "burst", PrismConfig.ORB_SPEED * TICKS, 1.0, 40.0);
	public static final Setting ORB_RADIUS = decimal("burst.radius", Page.ABILITIES, "burst", PrismConfig.ORB_RADIUS, 0.1, 5.0);

	public static final Setting PYRAMID_CHANCE = rarity("pyramid.chance", Page.ABILITIES, "pyramid", PrismConfig.PYRAMID_CHANCE);
	public static final Setting PYRAMID_LUCK = times("pyramid.luck", Page.ABILITIES, "pyramid", PrismConfig.PYRAMID_LUCK, 1000.0);
	public static final Setting PYRAMID_HEIGHT = number("pyramid.height", Page.ABILITIES, "pyramid", PrismConfig.PYRAMID_HEIGHT, 1, 30);
	public static final Setting PYRAMID_BASE = number("pyramid.base", Page.ABILITIES, "pyramid", PrismConfig.PYRAMID_BASE, 1, 39);

	public static final Setting CHARGE_MIN = number("chaos.charge_min", Page.ABILITIES, "chaos", PrismConfig.CHAOS_REQUIREMENT_MIN, 1, 10_000_000);
	public static final Setting CHARGE_MAX = number("chaos.charge_max", Page.ABILITIES, "chaos", PrismConfig.CHAOS_REQUIREMENT_MAX, 1, 10_000_000);
	public static final Setting CHAOS_MIN = seconds("chaos.time_min", Page.ABILITIES, "chaos", PrismConfig.CHAOS_TICKS_MIN, 1.0, 3600.0);
	public static final Setting CHAOS_MAX = seconds("chaos.time_max", Page.ABILITIES, "chaos", PrismConfig.CHAOS_TICKS_MAX, 1.0, 3600.0);
	public static final Setting CHAOS_EXTRA = percent("chaos.extra", Page.ABILITIES, "chaos", PrismConfig.CHAOS_EXTRA_BLOCK_CHANCE);
	public static final Setting CHAOS_SPEED = add("chaos.speed", Page.ABILITIES, "chaos", Kind.TIMES, 1.0 + PrismConfig.CHAOS_SPEED_BONUS, 1.0, 10.0);
	public static final Setting CHAOS_RECHARGE = toggle("chaos.recharge", Page.ABILITIES, "chaos", PrismConfig.CHARGE_WHILE_CHAOTIZED);
	public static final Setting PENALTY_MIN = number("chaos.penalty_min", Page.ABILITIES, "chaos", PrismConfig.CHAOS_PENALTY_MIN, 0, 1_000_000);
	public static final Setting PENALTY_MAX = number("chaos.penalty_max", Page.ABILITIES, "chaos", PrismConfig.CHAOS_PENALTY_MAX, 0, 1_000_000);
	public static final Setting TRAP_TIME = seconds("chaos.trap", Page.ABILITIES, "chaos", PrismConfig.TRAP_TICKS, 0.0, 60.0);

	// The Stone Ravager
	public static final Setting RAVAGER_LUCK = times("ravager.luck", Page.ABILITIES, "ravager", StoneRavagerItem.LUCK, 1000.0);
	public static final Setting RAVAGER_SPEED = add("ravager.speed", Page.ABILITIES, "ravager", Kind.TIMES, 1.0, 0.1, 20.0);

	// All pickaxes
	public static final Setting TUNNEL = toggle("pickaxe.tunnel", Page.ABILITIES, "tunnel", true);
	/** Whether all pickaxes break blocks with one tap in the mine worlds. */
	public static final Setting MINE_TAP = toggle("pickaxe.mine_tap", Page.ABILITIES, "in_mine", true);
	public static final Setting MINE_REACH = add("pickaxe.mine_reach", Page.ABILITIES, "in_mine", Kind.TIMES, MinePickaxes.REACH, 1.0, 10.0);
	public static final Setting MINE_LASTING = toggle("pickaxe.mine_lasting", Page.ABILITIES, "in_mine", true);
	public static final Setting MAX_ABILITIES = number("limits.abilities", Page.ABILITIES, "limits", PrismConfig.MAX_ACTIVE_ABILITIES, 1, 50);
	public static final Setting MAX_BLOCKS = number("limits.blocks", Page.ABILITIES, "limits", PrismConfig.MAX_BLOCKS_PER_TICK, 10, 5000);
	public static final Setting MAX_BLOCKS_SERVER = forEveryone("limits.server", Page.ABILITIES, "limits", PrismConfig.MAX_BLOCKS_PER_TICK_SERVER, 10, 20_000);

	// Ores
	public static final Setting ORE_RATE = times("ores.rate", Page.ORES, "rolls", 1.0, 1000.0);
	public static final Setting COMMON_LUCK = add("ores.common_luck", Page.ORES, "rolls", Kind.TIMES, OreTable.MAX_COMMON_LUCK, 1.0, 100.0);
	public static final Setting DROUGHTS = toggle("ores.droughts", Page.ORES, "rolls", true);
	public static final Setting TELL_SURREAL = toggle("ores.tell_surreal", Page.ORES, "rolls", true);
	public static final Setting TELL_MYTHIC = toggle("ores.tell_mythic", Page.ORES, "rolls", true);
	/** How much more often all ores of a tier come. */
	private static final Map<OreTier, Setting> TIERS = new EnumMap<>(OreTier.class);
	private static final Map<String, Setting> ORES = new HashMap<>();

	// Caves
	public static final Setting CAVE_BY_HAND = rarity("caves.by_hand", Page.CAVES, "chance", CaveRolls.BY_HAND);
	public static final Setting CAVE_BY_ABILITY = rarity("caves.by_ability", Page.CAVES, "chance", CaveRolls.BY_ABILITY);
	public static final Setting CAVE_ORES = percent("caves.common_ores", Page.CAVES, "chance", CaveVeins.COMMON);
	public static final Setting CAVE_MESSAGES = toggle("caves.messages", Page.CAVES, "chance", true);
	public static final Setting CAVE_SIZE = add("caves.size", Page.CAVES, "size", Kind.TIMES, 1.0, 0.1, 10.0);
	public static final Setting CAVE_HEIGHT = add("caves.height", Page.CAVES, "size", Kind.TIMES, 1.0, 0.3, 4.0);
	private static final Map<CaveShape.Size, Setting> SIZE_SHARES = new EnumMap<>(CaveShape.Size.class);
	private static final Map<CaveShape.Size, Setting> SIZE_MIN = new EnumMap<>(CaveShape.Size.class);
	private static final Map<CaveShape.Size, Setting> SIZE_MAX = new EnumMap<>(CaveShape.Size.class);
	private static final Map<String, Setting> CAVES = new HashMap<>();

	// The mine
	/** Whether the islands can be broken like any other world. */
	public static final Setting DESTRUCTION = add("mine.destruction", Page.MINE, "destruction", Kind.SWITCH, 0.0, 0.0, 1.0, false, Component.translatable("setting.rex.mine.destruction"));
	/** Whether players have to go through a gate before they can travel to a mine world. */
	public static final Setting NEEDS_GATE = toggle("gates.needed", Page.MINE, "gates", true);
	/** Whether players can also go through gates that others have opened. */
	public static final Setting SHARED_GATES = toggle("gates.shared", Page.MINE, "gates", true);
	/** Of everything in the recipes of the blacksmith and the gear shop. */
	public static final Setting RECIPE_AMOUNTS = times("smith.amounts", Page.MINE, "smith", 1.0, 100.0);
	/** How many times as fast players are with the Galedrive. */
	public static final Setting GEAR_SPEED = add("gear.speed", Page.MINE, "gear", Kind.TIMES, GearItem.GALEDRIVE_SPEED, 1.0, 10.0);
	/** 0 if it never fills up. */
	public static final Setting CAPACITY = forEveryone("mine.capacity", Page.MINE, "mine", MineWorld.NATURA.capacity, 0, 100_000_000);
	/** How wide and high the room is that waits for players who come with the Teleportation Board. */
	public static final Setting ROOM = number("mine.room", Page.MINE, "mine", MineRooms.SIZE, 3, 15);
	public static final Setting RESET_BEEP = toggle("mine.reset_beep", Page.MINE, "mine", true);
	// What players hear. RexSounds plays them
	public static final Setting SOUND_ABILITIES = toggle("sounds.abilities", Page.MINE, "sounds", true);
	public static final Setting SOUND_UNCOVERED = toggle("sounds.uncovered", Page.MINE, "sounds", true);
	public static final Setting SOUND_MINED = toggle("sounds.mined", Page.MINE, "sounds", true);
	public static final Setting SOUND_CAVES = toggle("sounds.caves", Page.MINE, "sounds", true);
	public static final Setting SOUND_JUMP = toggle("sounds.double_jump", Page.MINE, "sounds", true);
	public static final Setting SOUND_WELCOME = toggle("sounds.welcome", Page.MINE, "sounds", true);
	public static final Setting SOUND_BOARD = toggle("sounds.board", Page.MINE, "sounds", true);
	public static final Setting SOUND_GATES = toggle("sounds.gates", Page.MINE, "sounds", true);
	public static final Setting SOUND_SMITH = toggle("sounds.smith", Page.MINE, "sounds", true);
	public static final Setting SOUND_GEAR = toggle("sounds.gear", Page.MINE, "sounds", true);
	public static final Setting NO_HUNGER = toggle("mine.no_hunger", Page.MINE, "comforts", true);
	public static final Setting NO_FALL_DAMAGE = toggle("mine.no_fall_damage", Page.MINE, "comforts", true);
	/** Whether {@link #ISLAND_SPEED} holds, so that players can turn it off without choosing how fast they are. */
	public static final Setting ISLAND_FAST = toggle("island.fast", Page.MINE, "island", true);
	public static final Setting ISLAND_SPEED = add("island.speed", Page.MINE, "island", Kind.TIMES, IslandMovement.SPEED, 1.0, 10.0);
	/** Whether {@link #DOUBLE_JUMP} holds, like {@link #ISLAND_FAST}. */
	public static final Setting ISLAND_JUMPS = toggle("island.jumps", Page.MINE, "island", true);
	/** Of the second jump. 0 if there is none. */
	public static final Setting DOUBLE_JUMP = add("island.double_jump", Page.MINE, "island", Kind.TIMES, 1.0, 0.0, 5.0);

	static {
		for (OreTier tier : OreTier.values()) {
			List<Ore> ores = Ores.ALL.stream().filter(ore -> ore.tier() == tier).toList();

			if (ores.isEmpty()) {
				continue;
			}

			String section = "tier." + tier.id;
			TIERS.put(tier, add(section, Page.ORES, section, Kind.TIMES, 1.0, 0.0, 1000.0, true, Component.translatable("setting.rex.tier", tier.displayName())));

			for (Ore ore : ores) {
				ORES.put(ore.id(), add("ore." + ore.id(), Page.ORES, section, Kind.RARITY, ore.rarity(), 0, MAX_RARITY, true, ore.block().getName()));
			}
		}

		for (CaveShape.Size size : CaveShape.Size.values()) {
			SIZE_SHARES.put(size, number("caves.share." + size.id, Page.CAVES, "size", size.percent, 0, 1000));
		}

		for (CaveShape.Size size : CaveShape.Size.values()) {
			SIZE_MIN.put(size, number("caves.min." + size.id, Page.CAVES, "size", size.min, 20, CaveShape.MAX_VOLUME));
			SIZE_MAX.put(size, number("caves.max." + size.id, Page.CAVES, "size", size.max, 20, CaveShape.MAX_VOLUME));
		}

		for (Cave cave : Caves.ALL) {
			CAVES.put(cave.id(), add("cave." + cave.id(), Page.CAVES, "types", Kind.RARITY, cave.rarity(), 0, MAX_RARITY, true, cave.displayName()));
		}
	}

	public static final List<Setting> ALL = Collections.unmodifiableList(LIST);

	private Settings() {
	}

	public static @Nullable Setting byId(String id) {
		return BY_ID.get(id);
	}

	public static Setting of(Ore ore) {
		return ORES.get(ore.id());
	}

	public static Setting of(OreTier tier) {
		return TIERS.get(tier);
	}

	public static Setting of(Cave cave) {
		return CAVES.get(cave.id());
	}

	/** How often this size comes, compared with the others. */
	public static Setting share(CaveShape.Size size) {
		return SIZE_SHARES.get(size);
	}

	public static Setting min(CaveShape.Size size) {
		return SIZE_MIN.get(size);
	}

	public static Setting max(CaveShape.Size size) {
		return SIZE_MAX.get(size);
	}

	private static Setting rarity(String id, Page page, String section, int normal) {
		return add(id, page, section, Kind.RARITY, normal, 0, MAX_RARITY);
	}

	private static Setting times(String id, Page page, String section, double normal, double max) {
		return add(id, page, section, Kind.TIMES, normal, 0.0, max);
	}

	private static Setting number(String id, Page page, String section, int normal, int min, int max) {
		return add(id, page, section, Kind.NUMBER, normal, min, max);
	}

	private static Setting decimal(String id, Page page, String section, double normal, double min, double max) {
		return add(id, page, section, Kind.DECIMAL, normal, min, max);
	}

	private static Setting percent(String id, Page page, String section, double normal) {
		return add(id, page, section, Kind.PERCENT, normal, 0.0, 1.0);
	}

	private static Setting seconds(String id, Page page, String section, int normalTicks, double min, double max) {
		return add(id, page, section, Kind.SECONDS, (double) normalTicks / TICKS, min, max);
	}

	private static Setting toggle(String id, Page page, String section, boolean normal) {
		return add(id, page, section, Kind.SWITCH, normal ? 1.0 : 0.0, 0.0, 1.0);
	}

	/** Something that can't differ between players. */
	private static Setting forEveryone(String id, Page page, String section, int normal, int min, int max) {
		return add(id, page, section, Kind.NUMBER, normal, min, max, false, Component.translatable("setting.rex." + id));
	}

	private static Setting add(String id, Page page, String section, Kind kind, double normal, double min, double max) {
		return add(id, page, section, kind, normal, min, max, true, Component.translatable("setting.rex." + id));
	}

	private static Setting add(String id, Page page, String section, Kind kind, double normal, double min, double max, boolean personal, MutableComponent name) {
		Setting setting = new Setting(id, page, section, kind, normal, min, max, personal, LIST.size(), name);
		LIST.add(setting);

		if (BY_ID.put(id, setting) != null) {
			throw new IllegalStateException("Two settings are called " + id);
		}

		return setting;
	}
}
