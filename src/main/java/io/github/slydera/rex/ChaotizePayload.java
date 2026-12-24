package io.github.slydera.rex;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sent when the player presses the Chaotize key. */
public record ChaotizePayload() implements CustomPacketPayload {
	public static final Type<ChaotizePayload> TYPE = new Type<>(RexMod.id("chaotize"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ChaotizePayload> CODEC = StreamCodec.unit(new ChaotizePayload());

	@Override
	public Type<ChaotizePayload> type() {
		return TYPE;
	}
}
