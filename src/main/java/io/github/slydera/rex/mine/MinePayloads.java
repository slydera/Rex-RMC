package io.github.slydera.rex.mine;

import java.util.List;

import io.github.slydera.rex.RexMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What client and server tell each other about the mine worlds. Worlds go by their id, as the other side may not know them. */
public final class MinePayloads {
	private static final int MAX_ID = 64;

	private MinePayloads() {
	}

	/**
	 * @param locked  whether the player still has to open it
	 * @param players how many players are there
	 * @param names   the names of the first few
	 */
	public record WorldInfo(String world, boolean locked, int players, List<String> names) {
		private static final StreamCodec<RegistryFriendlyByteBuf, WorldInfo> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(MAX_ID), WorldInfo::world, ByteBufCodecs.BOOL, WorldInfo::locked, ByteBufCodecs.VAR_INT, WorldInfo::players,
				ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), WorldInfo::names, WorldInfo::new);
	}

	/**
	 * To the client: the worlds to choose from.
	 *
	 * @param open    whether to open the world selector, or only to update it if it is open
	 * @param current the world that the player is in, or an empty text
	 */
	public record Worlds(boolean open, String current, List<WorldInfo> worlds) implements CustomPacketPayload {
		public static final Type<Worlds> TYPE = new Type<>(RexMod.id("mine_worlds"));
		static final StreamCodec<RegistryFriendlyByteBuf, Worlds> CODEC = StreamCodec.composite(
				ByteBufCodecs.BOOL, Worlds::open, ByteBufCodecs.stringUtf8(MAX_ID), Worlds::current,
				WorldInfo.CODEC.apply(ByteBufCodecs.list()), Worlds::worlds, Worlds::new);

		@Override
		public Type<Worlds> type() {
			return TYPE;
		}
	}

	/**
	 * To the client, while in a mine world.
	 *
	 * @param permille  how full the mine is, in thousandths
	 * @param resetting whether it is being made new
	 * @param canGoBack whether the player was in the mine when it was last made new, and can go back there
	 */
	public record Status(String world, int permille, boolean resetting, boolean canGoBack) implements CustomPacketPayload {
		public static final Type<Status> TYPE = new Type<>(RexMod.id("mine_status"));
		static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(MAX_ID), Status::world, ByteBufCodecs.VAR_INT, Status::permille, ByteBufCodecs.BOOL, Status::resetting,
				ByteBufCodecs.BOOL, Status::canGoBack, Status::new);

		@Override
		public Type<Status> type() {
			return TYPE;
		}
	}

	/** To the server: asks for {@link Worlds} again, while the world selector is open. */
	public record Refresh() implements CustomPacketPayload {
		public static final Type<Refresh> TYPE = new Type<>(RexMod.id("mine_refresh"));
		static final StreamCodec<RegistryFriendlyByteBuf, Refresh> CODEC = StreamCodec.unit(new Refresh());

		@Override
		public Type<Refresh> type() {
			return TYPE;
		}
	}

	/** To the server: take me to this world. */
	public record Join(String world) implements CustomPacketPayload {
		public static final Type<Join> TYPE = new Type<>(RexMod.id("mine_join"));
		static final StreamCodec<RegistryFriendlyByteBuf, Join> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(MAX_ID), Join::world, Join::new);

		@Override
		public Type<Join> type() {
			return TYPE;
		}
	}

	/** To the server: take me back to where I came from. */
	public record Leave() implements CustomPacketPayload {
		public static final Type<Leave> TYPE = new Type<>(RexMod.id("mine_leave"));
		static final StreamCodec<RegistryFriendlyByteBuf, Leave> CODEC = StreamCodec.unit(new Leave());

		@Override
		public Type<Leave> type() {
			return TYPE;
		}
	}

	/** To the server: take me out of the mine, to the spawn of the world I am in. */
	public record Surface() implements CustomPacketPayload {
		public static final Type<Surface> TYPE = new Type<>(RexMod.id("mine_surface"));
		static final StreamCodec<RegistryFriendlyByteBuf, Surface> CODEC = StreamCodec.unit(new Surface());

		@Override
		public Type<Surface> type() {
			return TYPE;
		}
	}

	/**
	 * To the server: a button of the Teleportation Board was pressed.
	 *
	 * @param board  the {@link MineBlocks#TELEPORT_BOARD}
	 * @param target the {@link TeleportBoard.Button#target}
	 */
	public record PressBoard(BlockPos board, int target) implements CustomPacketPayload {
		public static final Type<PressBoard> TYPE = new Type<>(RexMod.id("press_board"));
		static final StreamCodec<RegistryFriendlyByteBuf, PressBoard> CODEC = StreamCodec.composite(
				BlockPos.STREAM_CODEC, PressBoard::board, ByteBufCodecs.VAR_INT, PressBoard::target, PressBoard::new);

		@Override
		public Type<PressBoard> type() {
			return TYPE;
		}
	}

	/** To the server: I have jumped a second time in the air. */
	public record DoubleJump() implements CustomPacketPayload {
		public static final Type<DoubleJump> TYPE = new Type<>(RexMod.id("double_jump"));
		static final StreamCodec<RegistryFriendlyByteBuf, DoubleJump> CODEC = StreamCodec.unit(new DoubleJump());

		@Override
		public Type<DoubleJump> type() {
			return TYPE;
		}
	}
}
