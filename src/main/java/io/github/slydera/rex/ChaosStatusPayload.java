package io.github.slydera.rex;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Tells a player's client what to show in the charge circle.
 *
 * @param charge      blocks mined by hand and by abilities so far
 * @param requirement charge needed for Chaotization
 * @param chaosTicks  ticks of Chaotization left, or 0; the client counts down between updates
 * @param chaosLength how long the running Chaotization lasts in all
 */
public record ChaosStatusPayload(int charge, int requirement, int chaosTicks, int chaosLength) implements CustomPacketPayload {
	public static final Type<ChaosStatusPayload> TYPE = new Type<>(RexMod.id("chaos_status"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ChaosStatusPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, ChaosStatusPayload::charge,
			ByteBufCodecs.VAR_INT, ChaosStatusPayload::requirement,
			ByteBufCodecs.VAR_INT, ChaosStatusPayload::chaosTicks,
			ByteBufCodecs.VAR_INT, ChaosStatusPayload::chaosLength,
			ChaosStatusPayload::new
	);

	static ChaosStatusPayload of(PrismState state) {
		return new ChaosStatusPayload(state.charge(), state.requirement(), state.chaosTicks(), state.chaosLength());
	}

	@Override
	public Type<ChaosStatusPayload> type() {
		return TYPE;
	}
}
