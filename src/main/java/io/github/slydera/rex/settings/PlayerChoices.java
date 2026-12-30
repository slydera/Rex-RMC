package io.github.slydera.rex.settings;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.slydera.rex.RexMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * The settings that all players may change for themselves with {@code /rex settings}, without being operators. These are only
 * switches that give nobody more than the game normally does. What just changes the picture or the sound of a player's own
 * game isn't here, as the server has nothing to do with it.
 */
public final class PlayerChoices {
	public static final List<Setting> ALL = List.of(
			Settings.TUNNEL, Settings.ISLAND_FAST, Settings.ISLAND_JUMPS,
			Settings.CAVE_MESSAGES, Settings.TELL_SURREAL, Settings.TELL_MYTHIC,
			Settings.SOUND_ABILITIES, Settings.SOUND_UNCOVERED, Settings.SOUND_MINED, Settings.SOUND_CAVES, Settings.SOUND_JUMP, Settings.SOUND_WELCOME, Settings.SOUND_BOARD, Settings.SOUND_GATES, Settings.SOUND_SMITH, Settings.SOUND_GEAR, Settings.RESET_BEEP);

	/** To the client: open the settings. */
	public record Open() implements CustomPacketPayload {
		public static final Type<Open> TYPE = new Type<>(RexMod.id("open_settings"));
		static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.unit(new Open());

		@Override
		public Type<Open> type() {
			return TYPE;
		}
	}

	/** To the server: from the ids of settings to whether the player wants them on. */
	public record Choose(Map<String, Boolean> choices) implements CustomPacketPayload {
		public static final Type<Choose> TYPE = new Type<>(RexMod.id("choose_settings"));
		private static final int MOST = 64;
		static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC = StreamCodec.composite(
				ByteBufCodecs.map(HashMap::new, ByteBufCodecs.stringUtf8(MOST), ByteBufCodecs.BOOL, MOST), Choose::choices, Choose::new);

		@Override
		public Type<Choose> type() {
			return TYPE;
		}
	}

	private PlayerChoices() {
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(Open.TYPE, Open.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Choose.TYPE, Choose.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Choose.TYPE, (payload, context) -> choose(context.player(), payload.choices()));
	}

	/** Returns false if the player's game doesn't know the screen. */
	public static boolean open(ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, Open.TYPE)) {
			return false;
		}

		ServerPlayNetworking.send(player, new Open());
		return true;
	}

	/** Trusts nothing: whatever players may not change is left out. */
	public static void choose(ServerPlayer player, Map<String, Boolean> choices) {
		Map<Setting, Boolean> allowed = new HashMap<>();

		for (Setting setting : ALL) {
			Boolean on = choices.get(setting.id);

			if (on != null) {
				allowed.put(setting, on);
			}
		}

		if (!allowed.isEmpty()) {
			RexSettings.choose(player, allowed);
		}
	}
}
