package io.github.slydera.rex.client.ore;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A glowing picture that floats around an ore. {@code art/ores/preview.py} shows the same. */
final class OreParticle extends SingleQuadParticle {
	private static final int FULL_BRIGHT = 15728880;
	private static final double ORBIT = 0.85;
	/** The first and the last part of its life, in which it appears and disappears. */
	private static final float FADE_IN = 0.2F;
	private static final float FADE_OUT = 0.35F;

	private final OreEffect.Motion motion;
	private final Vec3 middle;
	private final double speed;
	private final float spin;
	private double angle;
	private int delay;

	/**
	 * @param middle of the block
	 * @param away   from the block, at the place where the particle starts
	 * @param delay  ticks until it appears
	 */
	OreParticle(ClientLevel level, OreEffect effect, TextureAtlasSprite sprite, Vec3 middle, Vec3 pos, Vec3 away, int delay) {
		super(level, pos.x, pos.y, pos.z, sprite);
		this.motion = effect.motion();
		this.middle = middle;
		this.delay = delay;
		this.speed = effect.speed();
		this.lifetime = this.random.nextIntBetweenInclusive(effect.minLife(), effect.maxLife());
		this.quadSize = Mth.lerp(this.random.nextFloat(), effect.minSize(), effect.maxSize());
		this.spin = (this.random.nextBoolean() ? 1 : -1) * effect.spin() * Mth.DEG_TO_RAD;
		this.roll = this.spin == 0.0F ? 0.0F : this.random.nextFloat() * Mth.TWO_PI;
		this.oRoll = this.roll;
		this.alpha = 0.0F;
		this.hasPhysics = false;
		int color = effect.colors().getInt(this.random.nextInt(effect.colors().size()));
		this.setColor((color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F);
		Vec3 move = switch (this.motion) {
			case STILL, ORBIT -> Vec3.ZERO;
			case RISE -> new Vec3(0.0, this.speed, 0.0);
			case FALL -> new Vec3(0.0, -this.speed, 0.0);
			case DRIFT -> new Vec3(this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian()).scale(0.6 * this.speed);
			case OUT -> away.scale(this.speed);
			case IN -> away.scale(-this.speed);
		};
		this.xd = move.x;
		this.yd = move.y;
		this.zd = move.z;

		if (this.motion == OreEffect.Motion.IN) {
			// Comes to rest where it would have started
			this.setPos(pos.x - move.x * this.lifetime, pos.y - move.y * this.lifetime, pos.z - move.z * this.lifetime);
		} else if (this.motion == OreEffect.Motion.ORBIT) {
			this.angle = this.random.nextDouble() * Mth.TWO_PI;
			this.orbit();
		}

		this.xo = this.x;
		this.yo = this.y;
		this.zo = this.z;
	}

	private void orbit() {
		this.setPos(this.middle.x + ORBIT * Math.cos(this.angle), this.y, this.middle.z + ORBIT * Math.sin(this.angle));
	}

	@Override
	public void tick() {
		if (this.delay > 0) {
			this.delay--;
			return;
		}

		this.xo = this.x;
		this.yo = this.y;
		this.zo = this.z;
		this.oRoll = this.roll;

		if (this.age++ >= this.lifetime) {
			this.remove();
			return;
		}

		this.roll += this.spin;

		if (this.motion == OreEffect.Motion.ORBIT) {
			this.angle += this.speed / ORBIT;
			this.orbit();
		} else {
			this.setPos(this.x + this.xd, this.y + this.yd, this.z + this.zd);
		}
	}

	@Override
	public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
		if (this.delay == 0) {
			float part = (this.age + partialTick) / this.lifetime;
			this.alpha = Mth.clamp(Math.min(part / FADE_IN, (1.0F - part) / FADE_OUT), 0.0F, 1.0F);
			super.extract(state, camera, partialTick);
		}
	}

	@Override
	protected Layer getLayer() {
		return Layer.TRANSLUCENT;
	}

	@Override
	protected int getLightCoords(float partialTick) {
		return FULL_BRIGHT;
	}
}
