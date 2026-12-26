package io.github.slydera.rex;

import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Setting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Every sound that the mod plays on the server. Each kind has a switch, and players only hear those that they have on. */
public final class RexSounds {
	private RexSounds() {
	}

	/** Only for this player. @param kind the switch for this kind of sound */
	public static void play(ServerPlayer player, Setting kind, SoundEvent sound, float volume, float pitch) {
		if (RexSettings.of(player).on(kind)) {
			send(player, player.position(), sound, volume, pitch, player.getRandom().nextLong());
		}
	}

	/** For everybody who is close enough. @param kind the switch for this kind of sound */
	public static void playAt(ServerLevel level, Vec3 pos, Setting kind, SoundEvent sound, float volume, float pitch) {
		double range = sound.getRange(volume);
		long seed = level.getRandom().nextLong();

		for (ServerPlayer player : level.players()) {
			if (player.position().distanceToSqr(pos) < range * range && RexSettings.of(player).on(kind)) {
				send(player, pos, sound, volume, pitch, seed);
			}
		}
	}

	private static void send(ServerPlayer player, Vec3 pos, SoundEvent sound, float volume, float pitch, long seed) {
		player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.PLAYERS, pos.x, pos.y, pos.z, volume, pitch, seed));
	}
}
