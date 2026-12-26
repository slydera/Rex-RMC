package io.github.slydera.rex.cave;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;

import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The form of one cave: a row of halls that run into each other, with rough walls, a flat floor and sometimes pillars.
 *
 * <p>It gives every place around the mouth a depth: more than 0 well inside of the halls, less outside. The cave is made by
 * always taking the deepest place that touches it already, until it is as large as it should be. So it always hangs
 * together, and when something is in the way it grows around it.
 */
public final class CaveShape {
	public enum Size {
		SMALL("small", 40, 450, 900, 1, 2),
		MEDIUM("medium", 37, 1200, 2400, 2, 4),
		LARGE("large", 18, 3200, 5500, 3, 5),
		HUGE("huge", 5, 8000, 12000, 4, 7);

		public final String id;
		/** How many of 100 caves are this large. */
		public final int percent;
		/** In blocks of air. */
		public final int min;
		public final int max;
		private final int minHalls;
		private final int maxHalls;

		Size(String id, int percent, int min, int max, int minHalls, int maxHalls) {
			this.id = id;
			this.percent = percent;
			this.min = min;
			this.max = max;
			this.minHalls = minHalls;
			this.maxHalls = maxHalls;
		}

		public static Size random(SettingValues settings, RandomGenerator random) {
			int all = 0;

			for (Size size : values()) {
				all += settings.whole(Settings.share(size));
			}

			int number = all == 0 ? 0 : random.nextInt(all);

			for (Size size : values()) {
				number -= settings.whole(Settings.share(size));

				if (number < 0) {
					return size;
				}
			}

			return HUGE;
		}
	}

	private record Hall(Vec3 middle, double width, double height) {
		double depth(double x, double y, double z) {
			double across = 1.0 / (this.width * this.width);
			double up = y - this.middle.y;
			double tall = up < 0.0 ? this.height * FLOOR : this.height;
			double toX = x - this.middle.x;
			double toZ = z - this.middle.z;
			return 1.0 - Math.sqrt((toX * toX + toZ * toZ) * across + up * up / (tall * tall));
		}
	}

	private record Pillar(double x, double z, double radius) {
	}

	private record Place(BlockPos pos, double depth) {
	}

	/** The share of a hall's height that is below its middle. */
	private static final double FLOOR = 0.42;
	private static final double ROUGHNESS = 0.42;
	private static final double FLOOR_ROUGHNESS = 0.2;
	/** Nothing further outside than this becomes part of the cave, even if it has no room elsewhere. */
	private static final double OUTSIDE = -0.45;
	private static final double PILLAR_CHANCE = 0.45;
	/** How high the halls are for their width. Most are about as high as wide. */
	private static final double MIN_TALLNESS = 0.95;
	private static final double MAX_TALLNESS = 1.4;

	/** Larger ones would make the game stop for a moment, and reach further than the world around the player. */
	public static final int MAX_VOLUME = 40_000;
	private static final int MIN_VOLUME = 20;

	/** How many blocks of rock should become air. */
	public final int volume;
	private final BlockPos mouth;
	private final List<Hall> halls = new ArrayList<>();
	private final List<Pillar> pillars = new ArrayList<>();
	private final int seed;

	/**
	 * @param mouth  the block that was mined to find it
	 * @param inward the direction in which it leads away from there
	 */
	public CaveShape(Size size, SettingValues settings, BlockPos mouth, Vec3 inward, RandomGenerator random) {
		this.mouth = mouth;
		this.seed = random.nextInt();
		double least = settings.get(Settings.min(size));
		double most = settings.get(Settings.max(size));
		double volume = least * Math.pow(most / least, random.nextDouble()) * settings.get(Settings.CAVE_SIZE);
		this.volume = (int) Math.round(Mth.clamp(volume, MIN_VOLUME, MAX_VOLUME));
		int count = random.nextInt(size.minHalls, size.maxHalls + 1);
		double tallness = random.nextDouble(MIN_TALLNESS, MAX_TALLNESS) * settings.get(Settings.CAVE_HEIGHT);
		// Halls overlap, so each after the first only adds a part of its volume
		double width = Math.cbrt(this.volume / (4.0 / 3.0 * Math.PI * tallness * (1.0 + FLOOR) / 2.0 * (0.35 + 0.65 * count)));
		double yaw = inward.horizontalDistanceSqr() < 0.01 ? random.nextDouble(Math.TAU) : Math.atan2(inward.z, inward.x);
		Vec3 middle = Vec3.atCenterOf(mouth).add(inward.normalize().multiply(width * 0.75, width * tallness * 0.4, width * 0.75));

		for (int i = 0; i < count; i++) {
			double scale = random.nextDouble(0.8, 1.2);
			this.halls.add(new Hall(middle, width * scale, width * scale * tallness));
			yaw += random.nextDouble(-0.9, 0.9);
			middle = middle.add(Math.cos(yaw) * width, random.nextDouble(-0.3, 0.3) * width, Math.sin(yaw) * width);
		}

		if (size != Size.SMALL && random.nextDouble() < PILLAR_CHANCE) {
			for (Hall hall : this.halls) {
				if (random.nextBoolean()) {
					double angle = random.nextDouble(Math.TAU);
					double away = random.nextDouble(0.1, 0.5) * hall.width;
					Pillar pillar = new Pillar(hall.middle.x + Math.cos(angle) * away, hall.middle.z + Math.sin(angle) * away, random.nextDouble(0.8, 1.2 + hall.width * 0.1));

					// One in front of the mouth would close the cave
					if (Math.hypot(pillar.x - mouth.getX() - 0.5, pillar.z - mouth.getZ() - 0.5) > pillar.radius * 1.5 + 2.0) {
						this.pillars.add(pillar);
					}
				}
			}
		}
	}

	/**
	 * Takes places until the cave is large enough or has no more room.
	 *
	 * @param open where there is air already. The cave goes through it, but it doesn't count
	 * @param rock what can be taken away
	 * @return the rock to take away, the deepest places first
	 */
	public List<BlockPos> grow(Predicate<BlockPos> open, Predicate<BlockPos> rock) {
		List<BlockPos> cave = new ArrayList<>();
		LongSet seen = new LongOpenHashSet();
		// Equally deep places never matter, as the noise makes all of them a little different
		PriorityQueue<Place> next = new PriorityQueue<>((a, b) -> Double.compare(b.depth, a.depth));
		next.add(new Place(this.mouth, 1.0));
		seen.add(this.mouth.asLong());

		while (!next.isEmpty() && cave.size() < this.volume) {
			BlockPos pos = next.poll().pos;

			if (rock.test(pos)) {
				cave.add(pos);
			} else if (!open.test(pos)) {
				continue;
			}

			for (Direction direction : Direction.values()) {
				BlockPos side = pos.relative(direction);

				if (seen.add(side.asLong())) {
					double depth = this.depth(side);

					if (depth > OUTSIDE) {
						next.add(new Place(side, depth));
					}
				}
			}
		}

		return cave;
	}

	private double depth(BlockPos pos) {
		double x = pos.getX() + 0.5;
		double y = pos.getY() + 0.5;
		double z = pos.getZ() + 0.5;
		double depth = Double.NEGATIVE_INFINITY;
		double floor = 0.0;

		for (Hall hall : this.halls) {
			double here = hall.depth(x, y, z);

			if (here > depth) {
				depth = here;
				floor = Mth.clamp((hall.middle.y - y) / (hall.height * FLOOR), 0.0, 1.0);
			}
		}

		for (Pillar pillar : this.pillars) {
			double toX = x - pillar.x;
			double toZ = z - pillar.z;

			// Wider where they meet the floor and the ceiling
			if (toX * toX + toZ * toZ < pillar.radius * pillar.radius * (depth < 0.35 ? 2.0 : 1.0)) {
				return Double.NEGATIVE_INFINITY;
			}
		}

		double noise = this.noise(x / 5.5, y / 4.5, z / 5.5) * 0.7 + this.noise(x / 2.4 + 31.0, y / 2.4, z / 2.4) * 0.3;
		return depth + noise * Mth.lerp(floor, ROUGHNESS, FLOOR_ROUGHNESS);
	}

	/** Smooth, from -1 to 1. */
	private double noise(double x, double y, double z) {
		int left = Mth.floor(x);
		int down = Mth.floor(y);
		int back = Mth.floor(z);
		double[] corners = new double[8];

		for (int i = 0; i < 8; i++) {
			corners[i] = this.hash(left + (i & 1), down + (i >> 1 & 1), back + (i >> 2));
		}

		return Mth.lerp3(smooth(x - left), smooth(y - down), smooth(z - back),
				corners[0], corners[1], corners[2], corners[3], corners[4], corners[5], corners[6], corners[7]);
	}

	private static double smooth(double x) {
		return x * x * (3.0 - 2.0 * x);
	}

	private double hash(int x, int y, int z) {
		int hash = this.seed ^ x * 0x27D4EB2D ^ y * 0x165667B1 ^ z * 0x9E3779B1;
		hash = (hash ^ hash >>> 15) * 0x85EBCA6B;
		hash = (hash ^ hash >>> 13) * 0xC2B2AE35;
		return (hash ^ hash >>> 16) / 2147483648.0;
	}
}
