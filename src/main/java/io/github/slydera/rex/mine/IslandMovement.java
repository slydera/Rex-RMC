package io.github.slydera.rex.mine;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.RexSounds;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Players run twice as fast on the islands and can jump a second time in the air, as the islands are large. All of that is
 * gone at the mine and in it. The second jump itself is in the client's {@code DoubleJump}, as players move themselves.
 */
public final class IslandMovement {
	// What is normal: the admin panel can change the speed, and the strength of the second jump
	/** How many times as fast as elsewhere, on the ground and in the air. */
	public static final double SPEED = 2.0;
	/** Blocks per tick. A usual jump starts with 0.42 upwards, and this one gets about 4 blocks higher. */
	public static final double DOUBLE_JUMP_UP = 0.8;
	/** Blocks per tick to where the player is walking. */
	public static final double DOUBLE_JUMP_FORWARD = 1.0;

	private static final Identifier SPEED_ID = RexMod.id("island_speed");

	private IslandMovement() {
	}

	static void init() {
		PayloadTypeRegistry.serverboundPlay().register(MinePayloads.DoubleJump.TYPE, MinePayloads.DoubleJump.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(MinePayloads.DoubleJump.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();

			if (isFast(player) && isOnIsland(player) && !player.onGround()) {
				showDoubleJump(player);
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(IslandMovement::updateSpeed));
	}

	/** Whether they are on or above an island, but not at its mine, in it or below the ground. */
	public static boolean isOnIsland(Player player) {
		MineWorld world = MineWorld.of(player.level());
		return world != null && world.blueprint().onIsland(player.position());
	}

	/** How strong the second jump is with these settings, or 0 if there is none. */
	public static double doubleJump(SettingValues settings) {
		return settings.on(Settings.ISLAND_JUMPS) ? settings.get(Settings.DOUBLE_JUMP) : 0.0;
	}

	/** Whether the speed of the islands holds for this player, even if it is no faster than usual. The client knows it too. */
	public static boolean isFast(Player player) {
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		return speed != null && speed.hasModifier(SPEED_ID);
	}

	/** How many times as fast this player is right now, as {@link #isFast}. */
	public static double speed(Player player) {
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		AttributeModifier modifier = speed == null ? null : speed.getModifier(SPEED_ID);
		return modifier == null ? 1.0 : 1.0 + modifier.amount();
	}

	/** Runs every tick, so that it also ends when a player is teleported or changes worlds. */
	private static void updateSpeed(ServerPlayer player) {
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);

		if (speed == null) {
			return;
		}

		if (!isOnIsland(player)) {
			speed.removeModifier(SPEED_ID);
			return;
		}

		SettingValues settings = RexSettings.of(player);
		double bonus = settings.on(Settings.ISLAND_FAST) ? settings.get(Settings.ISLAND_SPEED) - 1.0 : 0.0;
		AttributeModifier modifier = speed.getModifier(SPEED_ID);

		if (modifier == null || modifier.amount() != bonus) {
			// Transient: never saved with the player
			speed.addOrUpdateTransientModifier(new AttributeModifier(SPEED_ID, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	/** For everybody nearby. */
	private static void showDoubleJump(ServerPlayer player) {
		Vec3 feet = player.position();
		player.level().sendParticles(ParticleTypes.CLOUD, feet.x, feet.y, feet.z, 14, 0.3, 0.05, 0.3, 0.06);
		player.level().sendParticles(ParticleTypes.SMALL_GUST, feet.x, feet.y, feet.z, 3, 0.25, 0.05, 0.25, 0.0);
		RexSounds.playAt(player.level(), feet, Settings.SOUND_JUMP, SoundEvents.BREEZE_JUMP, 0.5F, 1.3F);
	}
}
