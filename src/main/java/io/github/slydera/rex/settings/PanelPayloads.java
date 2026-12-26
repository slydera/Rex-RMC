package io.github.slydera.rex.settings;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import io.github.slydera.rex.RexMod;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What client and server tell each other about the settings and the admin panel. */
public final class PanelPayloads {
	private static final int MAX_NAME = 64;
	/** From the id of a setting to its value. */
	private static final StreamCodec<RegistryFriendlyByteBuf, Map<String, Double>> CHANGES = ByteBufCodecs.map(HashMap::new, ByteBufCodecs.stringUtf8(MAX_NAME), ByteBufCodecs.DOUBLE);
	/** Whose settings: a player's, or everyone's if there is none. */
	private static final StreamCodec<RegistryFriendlyByteBuf, Optional<UUID>> TARGET = ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC).cast();

	private PanelPayloads() {
	}

	/** To every client: what is different from normal for this player. */
	public record Values(Map<String, Double> changed) implements CustomPacketPayload {
		public static final Type<Values> TYPE = new Type<>(RexMod.id("settings"));
		static final StreamCodec<RegistryFriendlyByteBuf, Values> CODEC = StreamCodec.composite(CHANGES, Values::changed, Values::new);

		@Override
		public Type<Values> type() {
			return TYPE;
		}
	}

	public record Person(UUID id, String name) {
		private static final StreamCodec<RegistryFriendlyByteBuf, Person> CODEC = StreamCodec.composite(
				UUIDUtil.STREAM_CODEC, Person::id, ByteBufCodecs.stringUtf8(MAX_NAME), Person::name, Person::new);
	}

	/**
	 * To the client: what the panel shows.
	 *
	 * @param open     whether to open it, or only to bring it up to date
	 * @param target   whose settings these are
	 * @param everyone what is different from normal for everyone
	 * @param personal what is different for the target alone
	 * @param players  everybody who is online
	 */
	public record State(boolean open, Optional<UUID> target, Map<String, Double> everyone, Map<String, Double> personal, List<Person> players) implements CustomPacketPayload {
		public static final Type<State> TYPE = new Type<>(RexMod.id("panel_state"));
		static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(
				ByteBufCodecs.BOOL, State::open, TARGET, State::target, CHANGES, State::everyone, CHANGES, State::personal,
				Person.CODEC.apply(ByteBufCodecs.list()), State::players, State::new);

		@Override
		public Type<State> type() {
			return TYPE;
		}
	}

	/** To the client: ask whether to go on, before the panel opens. @param enables whether that turns cheats on */
	public record Warning(boolean enables) implements CustomPacketPayload {
		public static final Type<Warning> TYPE = new Type<>(RexMod.id("panel_warning"));
		static final StreamCodec<RegistryFriendlyByteBuf, Warning> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Warning::enables, Warning::new);

		@Override
		public Type<Warning> type() {
			return TYPE;
		}
	}

	/** To the server: yes, open the panel. */
	public record Accept() implements CustomPacketPayload {
		public static final Type<Accept> TYPE = new Type<>(RexMod.id("panel_accept"));
		static final StreamCodec<RegistryFriendlyByteBuf, Accept> CODEC = StreamCodec.unit(new Accept());

		@Override
		public Type<Accept> type() {
			return TYPE;
		}
	}

	/** To the server: show the settings of somebody else. */
	public record View(Optional<UUID> target) implements CustomPacketPayload {
		public static final Type<View> TYPE = new Type<>(RexMod.id("panel_view"));
		static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.composite(TARGET, View::target, View::new);

		@Override
		public Type<View> type() {
			return TYPE;
		}
	}

	/** To the server: change a setting, or set it back if there is no value. */
	public record Change(Optional<UUID> target, String setting, Optional<Double> value) implements CustomPacketPayload {
		public static final Type<Change> TYPE = new Type<>(RexMod.id("panel_change"));
		static final StreamCodec<RegistryFriendlyByteBuf, Change> CODEC = StreamCodec.composite(
				TARGET, Change::target, ByteBufCodecs.stringUtf8(MAX_NAME), Change::setting, ByteBufCodecs.optional(ByteBufCodecs.DOUBLE), Change::value, Change::new);

		@Override
		public Type<Change> type() {
			return TYPE;
		}
	}

	/** To the server: set back all settings of a page, or of all pages if it is empty. */
	public record Reset(Optional<UUID> target, String page) implements CustomPacketPayload {
		public static final Type<Reset> TYPE = new Type<>(RexMod.id("panel_reset"));
		static final StreamCodec<RegistryFriendlyByteBuf, Reset> CODEC = StreamCodec.composite(
				TARGET, Reset::target, ByteBufCodecs.stringUtf8(MAX_NAME), Reset::page, Reset::new);

		@Override
		public Type<Reset> type() {
			return TYPE;
		}
	}

	/** To the server: do something right away, see {@link AdminPanel}. */
	public record Act(Optional<UUID> target, String action, String detail) implements CustomPacketPayload {
		public static final Type<Act> TYPE = new Type<>(RexMod.id("panel_act"));
		static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.composite(
				TARGET, Act::target, ByteBufCodecs.stringUtf8(MAX_NAME), Act::action, ByteBufCodecs.stringUtf8(MAX_NAME), Act::detail, Act::new);

		@Override
		public Type<Act> type() {
			return TYPE;
		}
	}

	/** To the server: the panel was closed. */
	public record Close() implements CustomPacketPayload {
		public static final Type<Close> TYPE = new Type<>(RexMod.id("panel_close"));
		static final StreamCodec<RegistryFriendlyByteBuf, Close> CODEC = StreamCodec.unit(new Close());

		@Override
		public Type<Close> type() {
			return TYPE;
		}
	}
}
