package io.github.slydera.rex;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/**
 * What the pickaxe remembers about a player. Saved with the player and kept on death.
 *
 * @param charge      blocks mined by hand and by abilities since the last Chaotization
 * @param target      charge that this Chaotization needs, or 0 until {@link #get} picks it
 * @param penalty     extra charge needed for the next Chaotization, from trying too early
 * @param shotguns    Color Shotgun activations so far
 * @param chaosTicks  ticks of Chaotization left; only counts down while the player is online
 * @param chaosLength how long the running Chaotization lasts in all
 */
public record PrismState(int charge, int target, int penalty, int shotguns, int chaosTicks, int chaosLength) {
	public static final PrismState INITIAL = new PrismState(0, 0, 0, 0, 0, 0);

	private static final Codec<PrismState> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("charge", 0).forGetter(PrismState::charge),
			Codec.INT.optionalFieldOf("target", 0).forGetter(PrismState::target),
			Codec.INT.optionalFieldOf("penalty", 0).forGetter(PrismState::penalty),
			Codec.INT.optionalFieldOf("shotguns", 0).forGetter(PrismState::shotguns),
			Codec.INT.optionalFieldOf("chaos_ticks", 0).forGetter(PrismState::chaosTicks),
			Codec.INT.optionalFieldOf("chaos_length", PrismConfig.CHAOS_TICKS_MAX).forGetter(PrismState::chaosLength)
	).apply(i, PrismState::new));

	private static final AttachmentType<PrismState> TYPE = AttachmentRegistry.create(
			RexMod.id("prism_state"), builder -> builder.persistent(CODEC).copyOnDeath());

	static void init() {
		// Loads the class, which registers the attachment
	}

	public static PrismState get(ServerPlayer player) {
		PrismState state = player.getAttachedOrElse(TYPE, INITIAL);

		SettingValues settings = RexSettings.of(player);
		int least = settings.whole(Settings.CHARGE_MIN);
		int most = settings.whole(Settings.CHARGE_MAX);

		// Also when an operator has just changed how many it takes
		if (state.target < Math.min(least, most) || state.target > Math.max(least, most)) {
			state = state.withTarget(settings.between(player.getRandom(), Settings.CHARGE_MIN, Settings.CHARGE_MAX));
			set(player, state);
		}

		return state;
	}

	public static void set(ServerPlayer player, PrismState state) {
		player.setAttached(TYPE, state);
	}

	/** Charge needed for Chaotization. */
	public int requirement() {
		return this.target + this.penalty;
	}

	public boolean ready() {
		return this.charge >= this.requirement();
	}

	public boolean chaotized() {
		return this.chaosTicks > 0;
	}

	public PrismState withCharge(int value) {
		return new PrismState(value, this.target, this.penalty, this.shotguns, this.chaosTicks, this.chaosLength);
	}

	public PrismState withTarget(int value) {
		return new PrismState(this.charge, value, this.penalty, this.shotguns, this.chaosTicks, this.chaosLength);
	}

	public PrismState withPenalty(int value) {
		return new PrismState(this.charge, this.target, value, this.shotguns, this.chaosTicks, this.chaosLength);
	}

	public PrismState withShotguns(int value) {
		return new PrismState(this.charge, this.target, this.penalty, value, this.chaosTicks, this.chaosLength);
	}

	public PrismState withChaosTicks(int value) {
		return new PrismState(this.charge, this.target, this.penalty, this.shotguns, value, this.chaosLength);
	}

	/** Uses up the charge and the penalty and starts a Chaotization of this many ticks. The next charge gets a new target. */
	public PrismState chaotize(int ticks) {
		return new PrismState(0, 0, 0, this.shotguns, ticks, ticks);
	}
}
