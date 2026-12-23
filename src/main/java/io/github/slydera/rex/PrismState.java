package io.github.slydera.rex;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/**
 * What the pickaxe remembers about a player. Saved with the player and kept on death.
 *
 * @param charge      blocks mined by abilities since the last Chaotization
 * @param requirement charge needed for Chaotization
 * @param shotguns    Color Shotgun activations so far
 * @param chaosTicks  ticks of Chaotization left; only counts down while the player is online
 */
public record PrismState(int charge, int requirement, int shotguns, int chaosTicks) {
	public static final PrismState INITIAL = new PrismState(0, PrismConfig.CHAOS_REQUIREMENT, 0, 0);

	private static final Codec<PrismState> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("charge", 0).forGetter(PrismState::charge),
			Codec.INT.optionalFieldOf("requirement", PrismConfig.CHAOS_REQUIREMENT).forGetter(PrismState::requirement),
			Codec.INT.optionalFieldOf("shotguns", 0).forGetter(PrismState::shotguns),
			Codec.INT.optionalFieldOf("chaos_ticks", 0).forGetter(PrismState::chaosTicks)
	).apply(i, PrismState::new));

	private static final AttachmentType<PrismState> TYPE = AttachmentRegistry.create(
			RexMod.id("prism_state"), builder -> builder.persistent(CODEC).copyOnDeath());

	static void init() {
		// Loads the class, which registers the attachment
	}

	public static PrismState get(ServerPlayer player) {
		return player.getAttachedOrElse(TYPE, INITIAL);
	}

	public static void set(ServerPlayer player, PrismState state) {
		player.setAttached(TYPE, state);
	}

	public boolean ready() {
		return this.charge >= this.requirement;
	}

	public boolean chaotized() {
		return this.chaosTicks > 0;
	}

	public PrismState withCharge(int value) {
		return new PrismState(value, this.requirement, this.shotguns, this.chaosTicks);
	}

	public PrismState withRequirement(int value) {
		return new PrismState(this.charge, value, this.shotguns, this.chaosTicks);
	}

	public PrismState withShotguns(int value) {
		return new PrismState(this.charge, this.requirement, value, this.chaosTicks);
	}

	public PrismState withChaosTicks(int value) {
		return new PrismState(this.charge, this.requirement, this.shotguns, value);
	}
}
