package io.github.slydera.rex.smith;

import io.github.slydera.rex.RexMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What client and server tell each other about the shops. Everything goes by its id. */
public final class SmithPayloads {
	private static final int MAX_ID = 64;

	private SmithPayloads() {
	}

	/** To the server: the player has heard the shopkeeper out. */
	public record Met(String shop) implements CustomPacketPayload {
		public static final Type<Met> TYPE = new Type<>(RexMod.id("smith_met"));
		static final StreamCodec<RegistryFriendlyByteBuf, Met> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(MAX_ID), Met::shop, Met::new);

		@Override
		public Type<Met> type() {
			return TYPE;
		}
	}

	/** To the server: pin a recipe to the screen or take it off, or only one of its materials. @param material empty for the whole recipe */
	public record Pin(String ware, String material, boolean on) implements CustomPacketPayload {
		public static final Type<Pin> TYPE = new Type<>(RexMod.id("smith_pin"));
		static final StreamCodec<RegistryFriendlyByteBuf, Pin> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(MAX_ID), Pin::ware, ByteBufCodecs.stringUtf8(MAX_ID), Pin::material, ByteBufCodecs.BOOL, Pin::on, Pin::new);

		@Override
		public Type<Pin> type() {
			return TYPE;
		}
	}

	/** To the server: make this. */
	public record Forge(String ware) implements CustomPacketPayload {
		public static final Type<Forge> TYPE = new Type<>(RexMod.id("smith_forge"));
		static final StreamCodec<RegistryFriendlyByteBuf, Forge> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(MAX_ID), Forge::ware, Forge::new);

		@Override
		public Type<Forge> type() {
			return TYPE;
		}
	}

	/** To the client: this is made, and theirs. */
	public record Forged(String ware) implements CustomPacketPayload {
		public static final Type<Forged> TYPE = new Type<>(RexMod.id("smith_forged"));
		static final StreamCodec<RegistryFriendlyByteBuf, Forged> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(MAX_ID), Forged::ware, Forged::new);

		@Override
		public Type<Forged> type() {
			return TYPE;
		}
	}
}
