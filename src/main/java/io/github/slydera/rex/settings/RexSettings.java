package io.github.slydera.rex.settings;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.function.Predicate;

import com.mojang.serialization.Codec;
import io.github.slydera.rex.RexMod;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/**
 * Keeps what operators have changed: for everyone with the world, and for single players with the player, where it survives
 * death. Only changes are kept, so what nobody touched follows the mod when a new version balances it. Server thread only.
 */
public final class RexSettings {
	private static final Codec<Map<String, Double>> CHANGES = Codec.unboundedMap(Codec.STRING, Codec.DOUBLE);

	/** What is different for everyone. */
	private static final class Shared extends SavedData {
		private static final SavedDataType<Shared> TYPE = new SavedDataType<>(RexMod.id("settings"), Shared::new,
				CHANGES.fieldOf("changes").codec().xmap(Shared::new, shared -> shared.changes), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

		private final Map<String, Double> changes;

		private Shared() {
			this(Map.of());
		}

		private Shared(Map<String, Double> changes) {
			this.changes = new TreeMap<>(changes);
		}

		private static Shared of(MinecraftServer server) {
			return server.overworld().getDataStorage().computeIfAbsent(TYPE);
		}
	}

	private static final AttachmentType<Map<String, Double>> PERSONAL = AttachmentRegistry.create(
			RexMod.id("settings"), builder -> builder.persistent(CHANGES).copyOnDeath());

	private static final Map<ServerPlayer, SettingValues> VALUES = new WeakHashMap<>();
	private static @Nullable SettingValues shared;

	/** In a player's own game: what the server says that holds for them. */
	private static volatile @Nullable SettingValues shown;

	private RexSettings() {
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(PanelPayloads.Values.TYPE, PanelPayloads.Values.CODEC);
		// Another world has other settings, but the numbers that players are known by start again
		ServerLifecycleEvents.SERVER_STARTING.register(server -> forget());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> forget());
		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> {
			VALUES.remove(listener.getPlayer());
			tell(listener.getPlayer());
		});
	}

	private static void forget() {
		VALUES.clear();
		shared = null;
	}

	/** What holds for this player. Cheap enough to ask for every block. */
	public static SettingValues of(ServerPlayer player) {
		SettingValues values = VALUES.get(player);

		if (values == null) {
			Map<String, Double> personal = personal(player);
			SettingValues everyone = of(player.level().getServer());
			values = personal.isEmpty() ? everyone : new SettingValues(everyone(player.level().getServer()), personal);
			VALUES.put(player, values);
		}

		return values;
	}

	/** What holds for this player, on the server or in their own game. */
	public static SettingValues known(Player player) {
		return player instanceof ServerPlayer serverPlayer ? of(serverPlayer) : shown();
	}

	/** What holds for everyone who has nothing of their own. */
	public static SettingValues of(MinecraftServer server) {
		if (shared == null) {
			shared = new SettingValues(everyone(server), Map.of());
		}

		return shared;
	}

	/** Only what is different from normal. */
	public static Map<String, Double> everyone(MinecraftServer server) {
		return Map.copyOf(Shared.of(server).changes);
	}

	/** Only what is different for this player. */
	public static Map<String, Double> personal(ServerPlayer player) {
		return player.getAttachedOrElse(PERSONAL, Map.of());
	}

	/** @param value null for whatever is normal */
	public static void setForEveryone(MinecraftServer server, Setting setting, @Nullable Double value) {
		Shared state = Shared.of(server);

		if (value == null || setting.clamp(value) == setting.normal) {
			state.changes.remove(setting.id);
		} else {
			state.changes.put(setting.id, setting.clamp(value));
		}

		state.setDirty();
		changed(server);
	}

	/** @param value null for whatever holds for everyone */
	public static void setFor(ServerPlayer player, Setting setting, @Nullable Double value) {
		if (!setting.personal) {
			return;
		}

		Map<String, Double> changes = new HashMap<>(personal(player));

		if (value == null) {
			changes.remove(setting.id);
		} else {
			changes.put(setting.id, setting.clamp(value));
		}

		keep(player, changes);
	}

	public static void resetForEveryone(MinecraftServer server, Predicate<Setting> which) {
		Shared state = Shared.of(server);
		state.changes.keySet().removeIf(id -> matches(id, which));
		state.setDirty();
		changed(server);
	}

	public static void resetFor(ServerPlayer player, Predicate<Setting> which) {
		Map<String, Double> changes = new HashMap<>(personal(player));
		changes.keySet().removeIf(id -> matches(id, which));
		keep(player, changes);
	}

	/** For a switch that players may use themselves. If they choose what is usual, they go along when an operator changes that. */
	public static void choose(ServerPlayer player, Setting setting, boolean on) {
		choose(player, Map.of(setting, on));
	}

	/** Several at once. */
	static void choose(ServerPlayer player, Map<Setting, Boolean> choices) {
		SettingValues everyone = of(player.level().getServer());
		Map<String, Double> changes = new HashMap<>(personal(player));
		choices.forEach((setting, on) -> {
			if (everyone.on(setting) == on) {
				changes.remove(setting.id);
			} else {
				changes.put(setting.id, on ? 1.0 : 0.0);
			}
		});
		keep(player, changes);
	}

	/** Moves what versions before 0.13.0 kept in an attachment of its own over to the settings. */
	public static void replace(Identifier old, Setting setting) {
		AttachmentType<Boolean> type = AttachmentRegistry.create(old, builder -> builder.persistent(Codec.BOOL).copyOnDeath());
		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> {
			Boolean on = listener.getPlayer().removeAttached(type);

			if (on != null) {
				choose(listener.getPlayer(), setting, on);
			}
		});
	}

	private static boolean matches(String id, Predicate<Setting> which) {
		Setting setting = Settings.byId(id);
		return setting != null && which.test(setting);
	}

	private static void keep(ServerPlayer player, Map<String, Double> changes) {
		if (changes.isEmpty()) {
			player.removeAttached(PERSONAL);
		} else {
			player.setAttached(PERSONAL, Map.copyOf(changes));
		}

		VALUES.remove(player);
		tell(player);
	}

	private static void changed(MinecraftServer server) {
		forget();
		server.getPlayerList().getPlayers().forEach(RexSettings::tell);
	}

	/** The game of a player needs this for what it writes on ores and for the second jump on the islands. */
	private static void tell(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, PanelPayloads.Values.TYPE)) {
			ServerPlayNetworking.send(player, new PanelPayloads.Values(of(player).changed()));
		}
	}

	/** For a player's own game: what the server says that holds for them. */
	public static SettingValues shown() {
		return Objects.requireNonNullElse(shown, SettingValues.NORMAL);
	}

	/** Only for a player's own game: what they have just chosen, until the server says so too. */
	public static void show(Setting setting, boolean on) {
		Map<String, Double> values = new HashMap<>(shown().changed());
		values.put(setting.id, on ? 1.0 : 0.0);
		shown = new SettingValues(values, Map.of());
	}

	/** Only for a player's own game. @param values null after leaving the server */
	public static void show(PanelPayloads.@Nullable Values values) {
		shown = values == null ? null : new SettingValues(values.changed(), Map.of());
	}
}
