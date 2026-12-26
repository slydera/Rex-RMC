package io.github.slydera.rex.cave;

import io.github.slydera.rex.RexMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What the server tells players about caves. */
public final class CavePayloads {
	private static final int MAX_ID = 64;

	private CavePayloads() {
	}

	static void init() {
		PayloadTypeRegistry.clientboundPlay().register(Opened.TYPE, Opened.CODEC);
	}

	/**
	 * A cave has opened close to the player.
	 *
	 * @param cave its id, as the other side may not know it
	 * @param mine whether this player's mining opened it
	 */
	public record Opened(String cave, boolean mine) implements CustomPacketPayload {
		public static final Type<Opened> TYPE = new Type<>(RexMod.id("cave_opened"));
		static final StreamCodec<RegistryFriendlyByteBuf, Opened> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(MAX_ID), Opened::cave, ByteBufCodecs.BOOL, Opened::mine, Opened::new);

		@Override
		public Type<Opened> type() {
			return TYPE;
		}
	}
}
