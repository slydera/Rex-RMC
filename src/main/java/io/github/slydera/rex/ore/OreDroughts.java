package io.github.slydera.rex.ore;

import java.util.HashMap;
import java.util.Map;

import com.mojang.serialization.Codec;
import io.github.slydera.rex.RexMod;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/**
 * Keeps bad luck from going on forever, without making ores more common than their rarity says.
 *
 * <p>For each player and each ore, wherever it is looked for, it adds up the chances that did not work out. After 1.0 of them, one find was to be
 * expected. Up to there the chance stays the same, a little below the listed one, so every block is as good as any other.
 * From there on it climbs, and falls back with the next find. {@link #BASE} is the number for which both make up for each
 * other: on average an ore is still found once in as many blocks as its rarity says. Only the very long droughts are gone:
 * one in 20 would last three times as long as expected with plain luck, and only one in 87 does with this.
 *
 * <p>The caves do the same, for coming across one at all and for each type.
 */
public final class OreDroughts {
	/** The share of the listed chance before the climb. Solves: integral of exp(-B x) from 0 to 1 + integral of exp(-B x - (x - 1)^2 / 2) from 1 on = 1. */
	static final double BASE = 0.8211029716562734;
	private static final double SMALL = 1.0E-4;

	private static final Codec<OreDroughts> CODEC = Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).xmap(OreDroughts::new, droughts -> droughts.missed);
	private static final AttachmentType<OreDroughts> TYPE = AttachmentRegistry.create(
			RexMod.id("ore_droughts"), builder -> builder.persistent(CODEC).copyOnDeath());

	private final Map<String, Double> missed;

	private OreDroughts(Map<String, Double> missed) {
		this.missed = new HashMap<>(missed);
	}

	public OreDroughts() {
		this(Map.of());
	}

	static void init() {
		// Loads the class, which registers the attachment
	}

	public static OreDroughts get(ServerPlayer player) {
		return player.getAttachedOrCreate(TYPE, OreDroughts::new);
	}

	/** What to multiply the chance with. */
	public double factor(String id) {
		return this.factor(id, BASE);
	}

	/** The same with another number in place of {@link #BASE}, see {@link #base}. */
	public double factor(String id, double base) {
		return base + Math.max(0.0, this.missed.getOrDefault(id, 0.0) - 1.0);
	}

	/** {@link #BASE} takes blocks for endlessly small steps. This is the exact number for chances such as 1 in 8, where one try more counts. */
	public static double base(double chance) {
		// By then the difference is lost in the rounding, and working it out takes too long
		if (chance < SMALL) {
			return BASE;
		}

		double low = 0.5;
		double high = 1.0;

		for (int i = 0; i < 50; i++) {
			double middle = (low + high) / 2.0;
			double expected = 0.0;
			double without = 1.0;

			for (int tries = 0; without > 1.0E-12; tries++) {
				expected += without;
				without *= 1.0 - Math.min(1.0, chance * (middle + Math.max(0.0, tries * chance - 1.0)));
			}

			if (expected > 1.0 / chance) {
				low = middle;
			} else {
				high = middle;
			}
		}

		return high;
	}

	/** Another try that failed, and the chance that it had. */
	public void extend(String id, double chance) {
		this.missed.merge(id, chance, Double::sum);
	}

	public void end(String id) {
		this.missed.remove(id);
	}
}
