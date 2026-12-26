package io.github.slydera.rex;

import java.util.ArrayList;
import java.util.List;

import io.github.slydera.rex.settings.Settings;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;

/** The price of using the pickaxe too early: a prism that holds the player, then shatters. */
final class PrismTrap extends ActiveEffect {
	private static final float SIZE = 3.2F;
	private static final int SHATTER_TICKS = 10;

	private final Vec3 anchor;
	private final Vec3 center;
	private final Display.ItemDisplay prism;
	private final List<Display.ItemDisplay> shards = new ArrayList<>();

	PrismTrap(ServerPlayer player) {
		super(player);
		this.anchor = player.position();
		this.center = this.anchor.add(0.0, 1.0, 0.0);
		player.stopRiding();
		player.stopFallFlying();
		this.stop();
		this.prism = this.spawn("prism", 0xFFFFFF, this.center, PrismVisuals.spun(0.1F, 0.0F));
		PrismVisuals.sound(this.level, this.center, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F, 0.6F);
	}

	@Override
	protected boolean isAbility() {
		return false;
	}

	@Override
	protected boolean tick() {
		if (this.age == 1) {
			PrismVisuals.animate(this.prism, PrismVisuals.spun(SIZE, 0.0F), 6);
		}

		if (this.age < this.settings.ticks(Settings.TRAP_TIME)) {
			this.player.resetFallDistance();
			this.player.connection.resetFlyingTicks();

			// The attributes stop walking; this stops flight, pushes and pearls
			if (this.player.position().distanceToSqr(this.anchor) > 0.09) {
				this.player.stopRiding();
				this.player.teleportTo(this.anchor.x, this.anchor.y, this.anchor.z);
				this.stop();
			}

			return true;
		}

		int step = this.age - this.settings.ticks(Settings.TRAP_TIME);

		if (step == 0) {
			this.shatter();
		} else if (step == 1) {
			for (int i = 0; i < this.shards.size(); i++) {
				Vec3 direction = shardDirection(i);
				Display.ItemDisplay shard = this.shards.get(i);
				shard.setPosRotInterpolationDuration(SHATTER_TICKS - 2);
				shard.setPos(this.center.add(direction.scale(2.5)));
				PrismVisuals.animate(shard, PrismVisuals.along(direction, 0.05F, 0.1F, 180.0F), SHATTER_TICKS - 2);
			}
		}

		return step < SHATTER_TICKS;
	}

	/** Also stops the player on their own client, which otherwise keeps falling or drifting. */
	private void stop() {
		this.player.setDeltaMovement(Vec3.ZERO);
		this.player.connection.send(new ClientboundSetEntityMotionPacket(this.player));
	}

	private void shatter() {
		this.remove(this.prism);

		for (int i = 0; i < PrismVisuals.RAINBOW.length; i++) {
			Vec3 direction = shardDirection(i);
			this.shards.add(this.spawn("shard", PrismVisuals.RAINBOW[i], this.center.add(direction.scale(0.6)), PrismVisuals.along(direction, 0.7F, 0.7F, 0.0F)));
			PrismVisuals.dust(this.level, PrismVisuals.RAINBOW[i], this.center, 3, 0.7);
		}

		PrismVisuals.sound(this.level, this.center, SoundEvents.GLASS_BREAK, 1.0F, 0.8F);
		PrismVisuals.sound(this.level, this.center, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.8F, 1.2F);
		this.player.sendOverlayMessage(Component.translatable("message.rex.shattered", PrismState.get(this.player).requirement()));
	}

	/** Whether the prism is still whole. */
	boolean isHolding() {
		return this.age < this.settings.ticks(Settings.TRAP_TIME);
	}

	private static Vec3 shardDirection(int index) {
		double angle = index * Math.TAU / PrismVisuals.RAINBOW.length;
		return new Vec3(Math.cos(angle), index % 2 == 0 ? 0.5 : -0.2, Math.sin(angle)).normalize();
	}
}
