package io.github.slydera.rex.client.smith;

import java.util.List;

import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.smith.BlacksmithEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A scene with the blacksmith: the camera leaves the player's eyes, black bars come in, and everything else is off the screen.
 * It is a screen, so the player can't move, no other key does anything, and whatever closes or replaces it, such as death or
 * a trip to another world, also ends the scene. The camera asks for it with every frame, so nothing has to be put back.
 */
abstract class SceneScreen extends Screen {
	/** @param body whether the player's body is seen, which it isn't from its own eyes */
	record Pose(Vec3 pos, float yaw, float pitch, boolean body) {
	}

	/** In ticks: how long the camera takes to the blacksmith, and back. */
	private static final float OPENING = 22.0F;
	private static final float CLOSING = 13.0F;
	/** From further away, the camera doesn't fly but the picture fades. */
	private static final double FLIES = 7.5;
	/** How long the camera moves within a shot. */
	private static final float SHOT_TICKS = 150.0F;
	/** How far the two can be pushed without an end to the talk. */
	private static final double PUSHED = 3.0;
	/** How close the camera can be to the middle of the player before their body would be in its way. */
	private static final double INSIDE = 0.8;
	/** Between the camera and a wall. */
	private static final float WALL = 0.14F;
	private static final float BARS = 0.105F;

	protected final BlacksmithEntity smith;
	protected final LocalPlayer player;
	private final ClientLevel world;
	private final Vec3 start;
	private final Vec3 smithStart;
	private float health;
	private final boolean cutsIn;
	private int ticks;
	private Pose first;
	private Shot shot = Shot.ARRIVE;
	private float shotStart;
	private int side = 1;
	private float fov = 70.0F;
	private float closingAt = -1.0F;
	/** How much of the way the camera had come when the scene began to close. */
	private float closingFrom;
	private float shake;

	/** @param cutsIn whether it begins in the dark instead of flying there */
	SceneScreen(Component title, BlacksmithEntity smith, LocalPlayer player, boolean cutsIn) {
		super(title);
		this.smith = smith;
		this.player = player;
		this.world = (ClientLevel) player.level();
		this.start = player.position();
		this.smithStart = smith.position();
		this.health = player.getHealth();
		this.cutsIn = cutsIn || player.distanceTo(smith) > FLIES;
	}

	/** After the camera is back at the player. The screen is gone by then. */
	protected abstract void ended();

	protected void sceneTick() {
	}

	/** How far up in the picture what matters is, as a part of its height, to make room for text below. */
	protected float lift() {
		return 0.0F;
	}

	/** For the tests. */
	SmithTalk.Moment moment() {
		return new SmithTalk.Moment(this.ticks, "", false, List.of());
	}

	/** Whether the scene has to stay a bit longer, though the camera is back. */
	protected boolean waits() {
		return false;
	}

	/** In ticks, since the scene began. */
	protected final float now(float partialTick) {
		return this.ticks + partialTick;
	}

	/** Same as {@link #now} at the last tick. */
	protected final int ticks() {
		return this.ticks;
	}

	protected final void film(Shot shot) {
		if (this.shot != shot || this.ticks == 0) {
			this.shot = shot;
			this.shotStart = this.ticks;
			this.side = this.betterSide(shot);
		}
	}

	/** Lets the picture jump, as after a blow with a hammer. */
	protected final void shake(float strength) {
		this.shake = strength;
	}

	protected final boolean isClosing() {
		return this.closingAt >= 0.0F;
	}

	/** For how many ticks the scene has been closing. */
	protected final float closingFor() {
		return this.ticks - this.closingAt;
	}

	/** Sends the camera back to the player. */
	protected final void close() {
		if (!this.isClosing()) {
			this.closingFrom = this.weight(0.0F);
			this.closingAt = this.ticks;
			this.smith.gesture(BlacksmithEntity.Gesture.WORK);
		}
	}

	@Override
	public final void tick() {
		this.ticks++;
		this.shake *= 0.6F;

		if (this.minecraft.player != this.player || this.minecraft.level != this.world) {
			// Minecraft is about to show another screen
			return;
		}

		boolean hurt = this.player.getHealth() < this.health;
		this.health = this.player.getHealth();

		if (hurt || !this.player.isAlive() || !this.smith.isAlive() || this.smith.isRemoved() || this.player.position().distanceToSqr(this.start) > PUSHED * PUSHED
				|| this.smith.position().distanceToSqr(this.smithStart) > PUSHED * PUSHED) {
			this.minecraft.gui.setScreen(null);
			return;
		}

		if (this.isClosing()) {
			if (this.ticks >= this.closingAt + CLOSING && !this.waits()) {
				this.minecraft.gui.setScreen(null);
				this.ended();
			}

			return;
		}

		if (this.ticks <= OPENING) {
			// So that they look at the blacksmith, also in the pictures from the side and when the camera comes back
			Vec3 way = this.smith.getEyePosition().subtract(this.player.getEyePosition());
			this.player.setYRot(this.player.getYRot() + 0.25F * Mth.wrapDegrees(yaw(way) - this.player.getYRot()));
			this.player.setXRot(this.player.getXRot() + 0.25F * (pitch(way) - this.player.getXRot()));
		}

		this.sceneTick();
	}

	@Override
	public void removed() {
		this.smith.gesture(BlacksmithEntity.Gesture.WORK);
	}

	/** From 0 at the player's eyes to 1 in the scene. */
	private float weight(float partialTick) {
		float now = this.now(partialTick);

		if (this.isClosing()) {
			float back = (now - this.closingAt) / CLOSING;
			return this.cutsIn ? (back < 0.5F ? 1.0F : 0.0F) : this.closingFrom * (1.0F - smooth(back));
		}

		return this.cutsIn ? 1.0F : smooth(now / OPENING);
	}

	/** Of the bars and the text, from 0 to 1. */
	protected final float shown(float partialTick) {
		float now = this.now(partialTick);
		return smooth(now / 12.0F) * (this.isClosing() ? 1.0F - smooth((now - this.closingAt) / (CLOSING * 0.7F)) : 1.0F);
	}

	/** Called for every frame. @param natural where the camera would be without the scene */
	final Pose film(Pose natural, float partialTick) {
		if (this.first == null) {
			this.first = natural;
		}

		float weight = this.weight(partialTick);
		float now = this.now(partialTick);
		Shot.Stage stage = this.stage(partialTick, this.side);
		Shot.View view = this.shot.view(stage, smooth((now - this.shotStart) / SHOT_TICKS));
		this.fov = view.fov();
		Vec3 pos = view.from().add(view.pos().subtract(view.from()).scale(this.free(view.from(), view.pos())));
		Vec3 way = view.target().subtract(pos);
		float hand = this.minecraft.options.screenEffectScale().get().floatValue();
		float seconds = now / 20.0F;
		float yaw = yaw(way) + hand * (0.32F * Mth.sin(seconds * 0.83F) + 0.16F * Mth.sin(seconds * 2.1F + 1.0F));
		float pitch = pitch(way) + this.lift() * view.fov() + hand * (0.24F * Mth.sin(seconds * 1.07F + 2.0F) + 0.12F * Mth.sin(seconds * 2.6F) + this.shake * Mth.cos(now * 2.4F));

		if (weight < 1.0F) {
			Pose from = this.isClosing() ? natural : this.first;
			pos = from.pos().lerp(pos, weight);
			yaw = from.yaw() + weight * Mth.wrapDegrees(yaw - from.yaw());
			pitch = Mth.lerp(weight, from.pitch(), pitch);
		}

		Vec3 feet = this.player.getPosition(partialTick);
		boolean outside = pos.subtract(feet).horizontalDistance() > INSIDE || pos.y > stage.eyes().y + INSIDE;
		return new Pose(pos, yaw, pitch, weight > 0.0F ? outside && this.shot.showsPlayer() : natural.body());
	}

	final float fov(float natural, float partialTick) {
		return Mth.lerp(this.weight(partialTick), natural, this.fov);
	}

	private Shot.Stage stage(float partialTick, int side) {
		Vec3 feet = this.smith.getPosition(partialTick);
		return new Shot.Stage(feet, feet.add(0.0, this.smith.getEyeHeight(), 0.0), Vec3.directionFromRotation(0.0F, this.smith.getYRot()), this.player.getEyePosition(partialTick), side);
	}

	/** The better one for the shot, unless a wall is there. */
	private int betterSide(Shot shot) {
		Shot.Stage stage = this.stage(1.0F, 1);
		double playerRight = stage.eyes().subtract(stage.feet()).dot(new Vec3(-stage.forward().z, 0.0, stage.forward().x));
		boolean left = !shot.hasNoSide() || playerRight > 0.0;
		Shot.View one = shot.view(left ? stage.mirrored() : stage, 0.0F);
		Shot.View other = shot.view(left ? stage : stage.mirrored(), 0.0F);
		boolean swap = this.free(other.from(), other.pos()) > this.free(one.from(), one.pos()) + 0.1;
		return left != swap ? -1 : 1;
	}

	/** How much of the way there no block is in between, as a part of 1. */
	private double free(Vec3 from, Vec3 to) {
		double length = from.distanceTo(to);
		double free = 1.0;

		for (int corner = 0; corner < 8; corner++) {
			Vec3 offset = new Vec3((corner & 1) == 0 ? -WALL : WALL, (corner & 2) == 0 ? -WALL : WALL, (corner & 4) == 0 ? -WALL : WALL);
			HitResult hit = this.world.clip(new ClipContext(from.add(offset), to.add(offset), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, this.player));

			if (hit.getType() != HitResult.Type.MISS) {
				free = Math.min(free, hit.getLocation().distanceTo(from.add(offset)) / length);
			}
		}

		return free;
	}

	/** Below everything else. */
	@Override
	public final void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		if (this.cutsIn) {
			float partialTick = this.partialTick();
			float now = this.now(partialTick);
			float dark = this.isClosing() ? 1.0F - Math.abs((now - this.closingAt) / CLOSING * 2.0F - 1.0F) : 1.0F - now / 9.0F;

			if (dark > 0.0F) {
				graphics.fill(0, 0, this.width, this.height, ARGB.color(Math.min(1.0F, dark), 0x000000));
			}
		}

		int bar = Math.round(this.bar() * this.shown(this.partialTick()));
		graphics.fill(0, 0, this.width, bar, 0xFF000000);
		graphics.fill(0, this.height - bar, this.width, this.height, 0xFF000000);
	}

	/** The height of a black bar. */
	protected final int bar() {
		return Math.round(this.height * BARS);
	}

	protected final float partialTick() {
		return this.minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	protected static void play(SoundEvent sound, float pitch, float volume) {
		if (Option.SOUND_SMITH.isOn()) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
		}
	}

	/** From 0 to 1, slow at both ends. */
	static float smooth(float part) {
		float x = Mth.clamp(part, 0.0F, 1.0F);
		return x * x * (3.0F - 2.0F * x);
	}

	private static float yaw(Vec3 way) {
		return (float) (Mth.atan2(-way.x, way.z) * Mth.RAD_TO_DEG);
	}

	private static float pitch(Vec3 way) {
		return (float) (-Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
