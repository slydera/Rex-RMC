package io.github.slydera.rex.cave;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import io.github.slydera.rex.BlockMiner;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.OreDroughts;
import io.github.slydera.rex.ore.OreRolls;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Decides when mining breaks into a cave, and into which type. The game's wiki only knows the types and their rarities, not
 * how often there is a cave at all. A player who counted in a video met 6 in about 8,000 blocks. Here they come about twice
 * as often. With the Prism of Chaos, which mines about 170 blocks a second, that is a cave about every 35 seconds.
 */
public final class CaveRolls {
	/** One in this many blocks that a player mines by hand opens a cave. */
	public static final int BY_HAND = 600;
	/** The same for blocks mined by abilities. As they mine so many more, there would be nothing but caves otherwise. */
	public static final int BY_ABILITY = 6_000;
	/** How long to wait when there is no room for a cave, in ticks. */
	private static final int RETRY = 20;
	private static final String ANY = "cave";

	/**
	 * A type of cave and how often it comes.
	 *
	 * @param base see {@link OreDroughts#base}
	 */
	public record Type(Cave cave, String id, double chance, double base) {
	}

	/** A cave that a player has found, but that had no room yet. */
	private static final class Due {
		private final @Nullable Cave cave;
		private final CaveShape.Size size;
		private long nextTry;

		private Due(@Nullable Cave cave, CaveShape.Size size) {
			this.cave = cave;
			this.size = size;
		}
	}

	private static final Map<ServerPlayer, Due> DUE = new WeakHashMap<>();
	/** Tests that count blocks can do without surprises. */
	public static boolean enabled = true;

	private CaveRolls() {
	}

	/** Must come after the ores are rolled, as a cave changes the rock around the block, and before the abilities. */
	static void init() {
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			MineWorld world = MineWorld.of(level);

			if (enabled && world != null && player instanceof ServerPlayer serverPlayer && !player.isSpectator()) {
				mined(serverPlayer, world, pos, !BlockMiner.isMining(), OreRolls.luck(serverPlayer));
			}
		});
	}

	/** Those that there are with these settings, the rarest first. */
	public static List<Type> types(SettingValues settings) {
		return Caves.ALL.stream().filter(cave -> settings.chance(Settings.of(cave)) > 0.0).map(cave -> {
			double chance = settings.chance(Settings.of(cave));
			return new Type(cave, ANY + "/" + cave.id(), chance, OreDroughts.base(chance));
		}).sorted(Comparator.comparingDouble(Type::chance)).toList();
	}

	private static void mined(ServerPlayer player, MineWorld world, BlockPos pos, boolean byHand, double luck) {
		SettingValues settings = RexSettings.of(player);
		OreDroughts droughts = OreDroughts.get(player);
		Due due = DUE.get(player);

		if (due == null) {
			if (!isFound(settings, byHand, droughts, OreRolls.RANDOM.nextDouble())) {
				return;
			}

			due = new Due(rollType(settings, droughts, OreRolls.RANDOM.nextDouble()), CaveShape.Size.random(settings, OreRolls.RANDOM));
			DUE.put(player, due);
		}

		long now = player.level().getGameTime();

		if (now >= due.nextTry) {
			due.nextTry = now + RETRY;

			if (CaveBuilder.open(player, world, pos, inward(player, pos), due.cave, due.size, luck)) {
				DUE.remove(player);
			}
		}
	}

	/** Counts the block, and says whether there is a cave behind it. */
	public static boolean isFound(SettingValues settings, boolean byHand, OreDroughts droughts, double random) {
		double chance = settings.chance(byHand ? Settings.CAVE_BY_HAND : Settings.CAVE_BY_ABILITY);

		if (random < chance * droughts.factor(ANY)) {
			droughts.end(ANY);
			return true;
		}

		droughts.extend(ANY, chance);
		return false;
	}

	/** As with the ores, each type has its own slice of the numbers from 0 to 1. What is left are normal caves: null. */
	public static @Nullable Cave rollType(SettingValues settings, OreDroughts droughts, double random) {
		double from = 0.0;
		Cave found = null;

		for (Type type : settings.caveTypes()) {
			from += type.chance * droughts.factor(type.id, type.base);

			if (found == null && random < from) {
				found = type.cave;
				droughts.end(type.id);
			} else {
				droughts.extend(type.id, type.chance);
			}
		}

		return found;
	}

	/** Away from the player, so that the cave lies behind the block. */
	public static Vec3 inward(ServerPlayer player, BlockPos pos) {
		Vec3 away = Vec3.atCenterOf(pos).subtract(player.getEyePosition());
		return away.lengthSqr() < 0.01 ? player.getLookAngle() : away.normalize();
	}
}
