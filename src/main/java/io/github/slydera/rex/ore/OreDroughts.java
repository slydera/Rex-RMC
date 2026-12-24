package io.github.slydera.rex.ore;

import java.util.HashMap;
import java.util.Map;

import com.mojang.serialization.Codec;
import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.RexMod;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/**
 * Keeps bad luck from going on forever, without making ores more common than their rarity says.
 *
 * <p>For each player and each ore it adds up the chances that did not work out. After 1.0 of them, one find was to be
 * expected. Up to there the chance stays the same, a little below the listed one, so every block is as good as any other.
 * From there on it climbs, and falls back with the next find. {@link #BASE} is the number for which both make up for each
 * other: on average an ore is still found once in as many blocks as its rarity says. Only the very long droughts are gone:
 * one in 20 would last three times as long as expected with plain luck, and only one in 87 does with this.
 */
public final class OreDroughts {
	/** The share of the listed chance before the climb. Solves: integral of exp(-B x) from 0 to 1 + integral of exp(-B x - (x - 1)^2 / 2) from 1 on = 1. */
	static final double BASE = 0.8211029716562734;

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

	/** Common ores come so often that they need no help. */
	private static boolean counts(Ore ore) {
		return ore.tier() != OreTier.COMMON;
	}

	/** What to multiply the chance with. */
	double factor(Ore ore) {
		return counts(ore) ? BASE + Math.max(0.0, this.missed.getOrDefault(ore.id(), 0.0) - 1.0) : 1.0;
	}

	void extend(Ore ore, double chance) {
		if (counts(ore)) {
			this.missed.merge(ore.id(), chance, Double::sum);
		}
	}

	void end(Ore ore) {
		this.missed.remove(ore.id());
	}
}
