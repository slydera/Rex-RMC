package io.github.slydera.rex.client.smith;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.Shopkeeper;
import io.github.slydera.rex.smith.Shopkeeper.Gesture;
import io.github.slydera.rex.smith.SmithBlocks;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/**
 * What one shopkeeper is doing, in this player's own game: which moves go over into which, where they look, when they
 * blink and when the hammer falls or the wrench clicks. Changes each tick, {@link #show} tells what to draw in between.
 */
public final class SmithAct {
	/** Villagers are a little smaller than their models. */
	static final float SCALE = 0.9375F;
	private static final Map<Shopkeeper, SmithAct> ALL = new HashMap<>();
	private static final List<BlowListener> LISTENERS = new ArrayList<>();

	/** Closer than this he stops working, and starts again when they are a little further away. */
	private static final double CLOSE = 6.0;
	private static final double AWAY = 6.8;
	private static final float TICKS_TO_CHANGE = 9.0F;
	private static final float MOST_YAW = 68.0F;
	private static final float MOST_PITCH = 38.0F;
	private static final int BLINK_TICKS = 5;
	/** How hot the iron stays while it only lies there. */
	private static final float WARM = 0.4F;

	/** Told whenever the hammer falls onto the anvil, or the wrench clicks. */
	@FunctionalInterface
	public interface BlowListener {
		/**
		 * @param where    on the anvil, in the world
		 * @param strength 1 for a good one, less for a tap, more while he forges for a player
		 */
		void onBlow(Shopkeeper smith, Vec3 where, float strength);
	}

	/** Something that changes with the ticks and is smooth in between. */
	private static final class Smooth {
		float now;
		private float before;

		void tick() {
			this.before = this.now;
		}

		float at(float partialTick) {
			return Mth.lerp(partialTick, this.before, this.now);
		}
	}

	private final Shopkeeper smith;
	private final Smooth[] shares = new Smooth[Move.values().length];
	/** When each move began. */
	private final int[] starts = new int[Move.values().length];
	private Move move = Move.REST;
	private int age;
	private boolean started;
	private boolean hasAnvil;
	private boolean close;

	private final Smooth lookX = new Smooth();
	private final Smooth lookY = new Smooth();
	private final Smooth braid = new Smooth();
	private float braidSpeed;
	private float headBefore;
	private final Smooth heat = new Smooth();
	private final Smooth flash = new Smooth();
	/** Of the fan on the tinker's workbench, faster the longer she builds. */
	private final Smooth spin = new Smooth();
	private float spinSpeed;
	private int blink = 40;

	private SmithAct(Shopkeeper smith) {
		this.smith = smith;

		for (int i = 0; i < this.shares.length; i++) {
			this.shares[i] = new Smooth();
		}
	}

	static void init() {
		ClientTickEvents.END_LEVEL_TICK.register(SmithAct::tickAll);
	}

	/** For sounds and shakes that have to come with his blows. */
	public static void onBlow(BlowListener listener) {
		LISTENERS.add(listener);
	}

	static SmithAct of(Shopkeeper smith) {
		// Minecraft calls two of them equal if they have the same number, also in different worlds
		return ALL.compute(smith, (same, act) -> act != null && act.smith == smith ? act : new SmithAct(smith));
	}

	private static void tickAll(ClientLevel level) {
		ALL.values().removeIf(act -> act.smith.isRemoved() || act.smith.level() != level);

		for (Entity entity : level.entitiesForRendering()) {
			if (entity instanceof Shopkeeper smith) {
				of(smith).tick(level);
			}
		}
	}

	private void tick(ClientLevel level) {
		this.age++;

		if (!this.started || this.age % 10 == 0) {
			Vec3 forward = Vec3.directionFromRotation(0.0F, this.smith.getYRot());
			this.hasAnvil = level.getBlockState(BlockPos.containing(this.smith.position().add(forward).add(0.0, 0.5, 0.0))).getBlock() instanceof Block block
					&& (this.smith.shop() == Shop.SMITH ? block instanceof AnvilBlock : block == SmithBlocks.BENCH);
		}

		Player player = level.getNearestPlayer(this.smith.getX(), this.smith.getY(), this.smith.getZ(), AWAY, false);
		this.close = player != null && this.smith.distanceToSqr(player) < Mth.square(this.close ? AWAY : CLOSE);
		Move move = this.wanted();

		if (move != this.move) {
			this.move = move;
			this.starts[move.ordinal()] = this.age;
		}

		for (Move one : Move.values()) {
			Smooth share = this.shares[one.ordinal()];
			share.tick();
			float to = one == move ? 1.0F : 0.0F;
			share.now = this.started ? Mth.approach(share.now, to, 1.0F / TICKS_TO_CHANGE) : to;

			if (!this.started) {
				share.tick();
			}
		}

		this.look(player);
		this.blink = this.blink <= -BLINK_TICKS ? this.nextBlink() : this.blink - 1;
		this.swingBraid();
		this.spinSpeed = Mth.approach(this.spinSpeed, move == Move.BUILD ? 1.3F : move == Move.TINKER ? 0.35F : 0.1F, 0.015F);
		this.spin.tick();
		this.spin.now += this.spinSpeed;
		this.strike(level);
		this.started = true;
	}

	private boolean isSmith() {
		return this.smith.shop() == Shop.SMITH;
	}

	private Move wanted() {
		return switch (this.smith.gesture()) {
			case WORK -> this.close || !this.hasAnvil ? Move.REST : this.isSmith() ? Move.HAMMER : Move.TINKER;
			case LISTEN -> Move.LISTEN;
			case TALK -> Move.TALK;
			case EXPLAIN -> Move.EXPLAIN;
			case LAUGH -> Move.LAUGH;
			case THINK -> Move.THINK;
			case POINT -> Move.POINT;
			case FORGE -> this.isSmith() ? Move.FORGE : Move.BUILD;
			case GIVE -> Move.GIVE;
		};
	}

	/** Mostly every few seconds, sometimes twice in a row. */
	private int nextBlink() {
		return this.smith.getRandom().nextInt(6) == 0 ? 3 : 35 + this.smith.getRandom().nextInt(70);
	}

	/**
	 * At the player, or in a talk at the camera, as long as it is about in front of him: then he looks the player in the eye who
	 * sits at the screen.
	 */
	private void look(Player player) {
		Vec3 eyes = this.smith.position().add(0.0, 1.62, 0.0);
		Vec3 to = player == null ? null : player.getEyePosition();

		if (this.smith.gesture() != Gesture.WORK) {
			Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();

			if (to == null || camera.distanceToSqr(eyes) < 64.0 && Math.abs(this.yawTo(camera.subtract(eyes))) < 60.0F) {
				to = camera;
			}
		}

		float yaw = to == null ? 0.0F : this.yawTo(to.subtract(eyes));
		float pitch = 0.0F;

		if (to != null && Math.abs(yaw) < 125.0F) {
			Vec3 way = to.subtract(eyes);
			pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
		} else {
			yaw = 0.0F;
		}

		this.lookX.tick();
		this.lookY.tick();
		this.lookX.now += (Mth.clamp(pitch, -MOST_PITCH, MOST_PITCH) - this.lookX.now) * 0.28F;
		this.lookY.now += (Mth.clamp(yaw, -MOST_YAW, MOST_YAW) - this.lookY.now) * 0.28F;
	}

	/** From straight ahead to there, positive to his right. */
	private float yawTo(Vec3 way) {
		return Mth.wrapDegrees((float) -Math.toDegrees(Math.atan2(way.x, way.z)) - this.smith.getYRot());
	}

	/** The end of his beard is a little behind whatever his head does. */
	private void swingBraid() {
		SmithPose pose = this.pose(1.0F);
		float head = pose.get(SmithPose.Joint.HEAD_X) + pose.get(SmithPose.Joint.LEAN) - pose.get(SmithPose.Joint.SINK) * 8.0F;
		this.braidSpeed += (head - this.headBefore) * 0.55F - this.braid.now * 0.22F;
		this.braidSpeed *= 0.8F;
		this.headBefore = head;
		this.braid.tick();
		this.braid.now = Mth.clamp(this.braid.now + this.braidSpeed, -22.0F, 22.0F);
	}

	private void strike(ClientLevel level) {
		Hammering rhythm = switch (this.move) {
			case HAMMER -> Hammering.WORK;
			case FORGE -> Hammering.FORGE;
			case TINKER -> Hammering.TINKER;
			case BUILD -> Hammering.BUILD;
			default -> null;
		};
		Hammering.Blow blow = rhythm == null ? null : rhythm.blow(this.age - this.starts[this.move.ordinal()]);
		this.heat.tick();
		this.flash.tick();
		this.flash.now *= 0.35F;
		this.heat.now = Mth.approach(this.heat.now, rhythm == null ? WARM : 0.8F, rhythm == null ? 0.006F : 0.04F);

		if (blow == null || !this.hasAnvil && this.smith.gesture() == Gesture.WORK) {
			return;
		}

		Vec3 where = this.smith.position().add(Vec3.directionFromRotation(0.0F, this.smith.getYRot())).add(0.0, 1.0 + (this.isSmith() ? 1.6 : 4.0) / 16.0, 0.0);
		this.heat.now = 1.0F;
		this.flash.now = Math.min(blow.strength(), 1.3F);
		// Full at once, not on the way
		this.flash.tick();
		SmithSpark.burst(level, where, this.smith.getYRot(), this.isSmith() ? blow.strength() : blow.strength() * 0.4F, ShopLook.of(this.smith.shop()));
		LISTENERS.forEach(listener -> listener.onBlow(this.smith, where, blow.strength()));

		if (this.smith.gesture() == Gesture.WORK && ShopLook.of(this.smith.shop()).sounds()) {
			boolean tap = blow.strength() < 0.9F;
			float pitch = (tap ? 0.98F : 0.74F) + this.smith.getRandom().nextFloat() * 0.05F;
			SoundEvent sound = this.isSmith() ? SoundEvents.ANVIL_LAND : SoundEvents.CHAIN_PLACE;
			float volume = this.isSmith() ? tap ? 0.05F : 0.11F : 0.3F;
			level.playLocalSound(where.x, where.y, where.z, sound, SoundSource.NEUTRAL, volume, this.isSmith() ? pitch : pitch + 0.75F, false);
		}
	}

	private float share(Move move, float partialTick) {
		return Mth.smoothstep(this.shares[move.ordinal()].at(partialTick));
	}

	private float ticks(Move move, float partialTick) {
		return this.age - this.starts[move.ordinal()] - 1.0F + partialTick;
	}

	/** All moves that he is in the middle of, mixed. */
	private SmithPose pose(float partialTick) {
		SmithPose mixed = SmithPose.empty();
		float all = 0.0F;

		for (Move one : Move.values()) {
			all += this.share(one, partialTick);
		}

		if (all <= 0.0F) {
			Move.REST.pose(mixed = new SmithPose(), new Move.Moment(0.0F, 0.0F, 0.0F, 0.0F));
			return mixed;
		}

		for (Move one : Move.values()) {
			float share = this.share(one, partialTick) / all;

			if (share > 0.0F) {
				SmithPose pose = new SmithPose();
				one.pose(pose, new Move.Moment(this.age + partialTick, this.ticks(one, partialTick), this.lookX.at(partialTick), this.lookY.at(partialTick)));
				mixed.mix(pose, share);
			}
		}

		mixed.right.turn.normalize();
		mixed.left.turn.normalize();
		return mixed;
	}

	void show(KeeperRenderState state, float partialTick) {
		SmithPose pose = this.pose(partialTick);
		float gaze = pose.get(SmithPose.Joint.GAZE);
		float yaw = this.lookY.at(partialTick) * gaze;
		// The shoulders turn a little too
		pose.add(SmithPose.Joint.TWIST, yaw * 0.22F).add(SmithPose.Joint.HEAD_Y, yaw - pose.get(SmithPose.Joint.TWIST) * gaze);
		pose.add(SmithPose.Joint.HEAD_X, (this.lookX.at(partialTick) - pose.get(SmithPose.Joint.LEAN)) * gaze);

		if (this.blink <= 0) {
			float way = (-this.blink + partialTick) / BLINK_TICKS;
			pose.set(SmithPose.Joint.LIDS, Math.max(pose.get(SmithPose.Joint.LIDS), Mth.sin(Mth.clamp(way, 0.0F, 1.0F) * Mth.PI) * 1.3F));
		}

		state.hold = pose;
		state.braid = this.braid.at(partialTick);
		state.heat = this.heat.at(partialTick);
		state.flash = this.flash.at(partialTick);
		state.hasIron = this.hasAnvil;
		state.spin = this.spin.at(partialTick);
		state.inTongs = this.share(Move.HAMMER, partialTick) * Hammering.WORK.pause(this.ticks(Move.HAMMER, partialTick));
		state.giving = this.share(Move.GIVE, partialTick);
	}
}
