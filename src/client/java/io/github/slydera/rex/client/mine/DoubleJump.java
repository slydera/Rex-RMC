package io.github.slydera.rex.client.mine;

import io.github.slydera.rex.mine.IslandMovement;
import io.github.slydera.rex.mine.MinePayloads;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/** The second jump on the islands: pressing jump again in the air boosts the player up and to where they are walking. */
final class DoubleJump {
	/** As of the last tick. */
	private static boolean jumpHeld;
	private static boolean inAir;
	/** Until the player touches the ground, water or a ladder again. */
	private static boolean used;

	private DoubleJump() {
	}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(DoubleJump::tick);
	}

	private static void tick(Minecraft client) {
		LocalPlayer player = client.player;

		if (player == null) {
			jumpHeld = false;
			inAir = false;
			return;
		}

		boolean wasHeld = jumpHeld;
		boolean wasInAir = inAir;
		jumpHeld = player.input.keyPresses.jump();
		inAir = !player.onGround() && !player.isInWater() && !player.isInLava() && !player.onClimbable() && !player.isPassenger();

		if (!inAir) {
			used = false;
		} else if (wasInAir && jumpHeld && !wasHeld && !used && canJump(player)) {
			used = true;
			boost(player);
		}
	}

	private static boolean canJump(LocalPlayer player) {
		// Creative players fly when they press jump twice, and the Prism of Chaos can hold a player where they are
		return strength() > 0.0 && IslandMovement.isFast(player) && IslandMovement.isOnIsland(player) && !player.getAbilities().mayfly
				&& !player.isFallFlying() && player.getAttributeValue(Attributes.JUMP_STRENGTH) > 0.0;
	}

	private static double strength() {
		return RexSettings.shown().get(Settings.DOUBLE_JUMP);
	}

	private static void boost(LocalPlayer player) {
		Vec2 keys = player.input.getMoveVector();
		Vec3 direction = new Vec3(keys.x, 0.0, keys.y).normalize().yRot(-player.getYRot() * Mth.DEG_TO_RAD);
		Vec3 before = player.getDeltaMovement();
		// Straight up if they don't walk anywhere
		double strength = strength();
		Vec3 along = direction.scale(Math.max(IslandMovement.DOUBLE_JUMP_FORWARD * strength, before.horizontalDistance()));
		player.setDeltaMovement(along.x, IslandMovement.DOUBLE_JUMP_UP * strength, along.z);
		ClientPlayNetworking.send(new MinePayloads.DoubleJump());
	}
}
