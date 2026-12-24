package io.github.slydera.rex;

import java.util.List;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.Item;

/** What client and server tell each other about the {@link Backpack}. */
public final class BackpackPayloads {
	private static final StreamCodec<RegistryFriendlyByteBuf, Item> ITEM = ByteBufCodecs.registry(Registries.ITEM);

	private BackpackPayloads() {
	}

	/**
	 * @param count how many there are now
	 * @param mined how many of them were just mined, to show on screen
	 */
	public record Change(Item item, long count, int mined) {
		private static final StreamCodec<RegistryFriendlyByteBuf, Change> CODEC = StreamCodec.composite(
				ITEM, Change::item, ByteBufCodecs.VAR_LONG, Change::count, ByteBufCodecs.VAR_INT, Change::mined, Change::new);
	}

	/** To the client. If full, everything that is not listed is gone. */
	public record Update(boolean full, boolean autoCollect, List<Change> changes) implements CustomPacketPayload {
		public static final Type<Update> TYPE = new Type<>(RexMod.id("backpack_update"));
		static final StreamCodec<RegistryFriendlyByteBuf, Update> CODEC = StreamCodec.composite(
				ByteBufCodecs.BOOL, Update::full, ByteBufCodecs.BOOL, Update::autoCollect,
				Change.CODEC.apply(ByteBufCodecs.list()), Update::changes, Update::new);

		@Override
		public Type<Update> type() {
			return TYPE;
		}
	}

	/** To the server: move items to the inventory. */
	public record Take(Item item, int amount) implements CustomPacketPayload {
		public static final Type<Take> TYPE = new Type<>(RexMod.id("backpack_take"));
		static final StreamCodec<RegistryFriendlyByteBuf, Take> CODEC = StreamCodec.composite(
				ITEM, Take::item, ByteBufCodecs.VAR_INT, Take::amount, Take::new);

		@Override
		public Type<Take> type() {
			return TYPE;
		}
	}

	/** To the server: put an inventory slot in, and if wanted all slots with the same item. */
	public record Store(int slot, boolean sameItems) implements CustomPacketPayload {
		public static final Type<Store> TYPE = new Type<>(RexMod.id("backpack_store"));
		static final StreamCodec<RegistryFriendlyByteBuf, Store> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, Store::slot, ByteBufCodecs.BOOL, Store::sameItems, Store::new);

		@Override
		public Type<Store> type() {
			return TYPE;
		}
	}

	/** To the server: put in all blocks and ore materials. */
	public record StoreAll() implements CustomPacketPayload {
		public static final Type<StoreAll> TYPE = new Type<>(RexMod.id("backpack_store_all"));
		static final StreamCodec<RegistryFriendlyByteBuf, StoreAll> CODEC = StreamCodec.unit(new StoreAll());

		@Override
		public Type<StoreAll> type() {
			return TYPE;
		}
	}

	/** To the server: whether mined blocks go into the backpack. */
	public record AutoCollect(boolean enabled) implements CustomPacketPayload {
		public static final Type<AutoCollect> TYPE = new Type<>(RexMod.id("backpack_auto_collect"));
		static final StreamCodec<RegistryFriendlyByteBuf, AutoCollect> CODEC = StreamCodec.composite(
				ByteBufCodecs.BOOL, AutoCollect::enabled, AutoCollect::new);

		@Override
		public Type<AutoCollect> type() {
			return TYPE;
		}
	}
}
