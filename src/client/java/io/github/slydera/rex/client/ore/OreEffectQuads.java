package io.github.slydera.rex.client.ore;

import java.util.List;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * Places the quads of the effects for one moment. Nothing is kept between frames: where each spark is follows from the
 * time and the ore's own seed. {@code quads()} in {@code art/ores/fx.py} does the same for the previews.
 */
final class OreEffectQuads {
	private static final Direction[] SIDES = Direction.values();
	/** To the right and up on each side of a block, as seen from outside. */
	private static final Vector3f[] RIGHT = {vec(1, 0, 0), vec(1, 0, 0), vec(-1, 0, 0), vec(1, 0, 0), vec(0, 0, 1), vec(0, 0, -1)};
	private static final Vector3f[] UP = {vec(0, 0, 1), vec(0, 0, -1), vec(0, 1, 0), vec(0, 1, 0), vec(0, 1, 0), vec(0, 1, 0)};
	private static final float BOLTS_PER_SECOND = 2.5F;
	/** Discs are drawn in two halves, first the one behind the ore. The shader finds these above the look. */
	private static final int BACK_HALF = 1 << 6;
	private static final int FRONT_HALF = 2 << 6;
	private static final int BEHIND = 3 << 6;
	private static final int MORE_SHIFT = 8;
	/** Discs that are seen from the side are only a line, so they fade. */
	private static final float LINE = 0.2F;

	private final VertexConsumer buffer;
	private final Vector3f cameraRight;
	private final Vector3f cameraUp;
	private final double seconds;
	private final Vector3f middle = new Vector3f();
	private final Vector3f center = new Vector3f();
	private final Vector3f right = new Vector3f();
	private final Vector3f up = new Vector3f();
	private final Vector3f fly = new Vector3f();
	private final Vector3f away = new Vector3f();
	private final Vector3f cameraForward;
	private long random;
	/** From the camera to the middle of the ore. */
	private float distance;
	private float depth;
	/** How far the right and the upper edge of a disc are behind its middle. */
	private float behindRight;
	private float behindUp;
	/** How far the quad is turned as the camera sees it. */
	private float angle;
	private float fade;

	OreEffectQuads(VertexConsumer buffer, Vector3f cameraRight, Vector3f cameraUp, double seconds) {
		this.buffer = buffer;
		this.cameraRight = cameraRight;
		this.cameraUp = cameraUp;
		this.cameraForward = cameraUp.cross(cameraRight, new Vector3f());
		this.seconds = seconds;
	}

	private static Vector3f vec(float x, float y, float z) {
		return new Vector3f(x, y, z);
	}

	/**
	 * @param middle of the ore, seen from the camera
	 * @param fade   how strong the effects are, 0 to 1
	 * @param share  how many of the small ones there are, 0 to 1
	 */
	void add(OreView ore, Vector3f middle, float fade, float share) {
		List<OreEffect> effects = ore.effects;
		int open = ore.open;
		long seed = ore.seed;
		this.middle.set(middle);
		this.distance = middle.length();
		this.depth = ore.depth(middle, this.cameraForward);
		this.fade = fade;

		for (int i = 0; i < effects.size(); i++) {
			OreEffect effect = effects.get(i);
			this.angle = 0.0F;
			long own = mix(seed + i * 0x9E3779B97F4A7C15L);

			switch (effect.shape()) {
				case OreEffect.Flare flare -> this.flare(effect, flare, open, own);
				case OreEffect.Disc disc -> this.disc(effect, disc, own, BACK_HALF);
				case OreEffect.Sides sides -> this.sides(effect, sides, open, own);
				case OreEffect.Swarm swarm -> this.swarm(effect, swarm, open, own, share);
				case OreEffect.Bolts bolts -> this.bolts(effect, bolts, own);
			}
		}

		this.angle = 0.0F;

		for (int i = 0; i < effects.size(); i++) {
			if (effects.get(i).shape() instanceof OreEffect.Disc disc) {
				this.disc(effects.get(i), disc, mix(seed + i * 0x9E3779B97F4A7C15L), FRONT_HALF);
			}
		}
	}

	private void flare(OreEffect effect, OreEffect.Flare flare, int open, long seed) {
		float phase = this.start(seed) * 40.0F;
		this.center.set(flare.at());

		if (flare.orbit() != null) {
			float[] orbit = flare.orbit();
			float angle = (float) ((this.seconds / orbit[3] + phase) % 1.0) * Mth.TWO_PI;
			this.center.add(new Vector3f(orbit[0] * Mth.cos(angle), 0.0F, -orbit[0] * Mth.sin(angle)).rotateX(orbit[1] * Mth.DEG_TO_RAD).rotateZ(orbit[2] * Mth.DEG_TO_RAD));
		}

		float shown = flare.orbit() == null ? 1.0F : this.notBehind(this.center);
		this.center.add(this.middle);
		float grow = 1.0F + flare.pulse() * 0.35F * (float) Math.sin(this.seconds * 2.4 + phase);
		this.right.set(this.cameraRight);
		this.up.set(this.cameraUp);

		if (flare.upright() && this.center.x * this.center.x + this.center.z * this.center.z > 1.0E-6F) {
			this.right.set(-this.center.z, 0.0F, this.center.x).normalize();
			this.up.set(0.0F, 1.0F, 0.0F);
		}

		this.spin((float) ((flare.angle() + flare.spin() * this.seconds) % 360.0) * Mth.DEG_TO_RAD);
		this.right.mul(flare.width() * grow);
		this.up.mul(flare.height() * grow);
		this.quad(effect, open << MORE_SHIFT | (flare.behind() ? BEHIND : 0), phase, effect.a()[0], effect.b()[0], shown, flare.width() * grow);
	}

	private void disc(OreEffect effect, OreEffect.Disc disc, long seed, int half) {
		float turn = (float) (disc.turn() * this.seconds % 360.0) * Mth.DEG_TO_RAD;
		this.center.set(disc.at()).add(this.middle);
		this.right.set(1.0F, 0.0F, 0.0F).rotateX(disc.tiltX() * Mth.DEG_TO_RAD).rotateZ(disc.tiltZ() * Mth.DEG_TO_RAD).rotateY(turn);
		this.up.set(0.0F, 0.0F, -1.0F).rotateX(disc.tiltX() * Mth.DEG_TO_RAD).rotateZ(disc.tiltZ() * Mth.DEG_TO_RAD).rotateY(turn);
		Vector3f view = this.away.set(this.center).normalize();
		float facing = Math.abs(this.right.cross(this.up, this.fly).dot(view));
		this.behindRight = view.dot(this.right) * disc.size();
		this.behindUp = view.dot(this.up) * disc.size();
		this.right.mul(disc.size());
		this.up.mul(disc.size());
		int look = half == BACK_HALF ? half | (int) (disc.hide() * 100.0F) << MORE_SHIFT : half;
		this.quad(effect, look, this.start(seed) * 40.0F, effect.a()[0], effect.b()[0], Math.min(facing / LINE, 1.0F), disc.size());
		this.behindRight = 0.0F;
		this.behindUp = 0.0F;
	}

	private void sides(OreEffect effect, OreEffect.Sides sides, int open, long seed) {
		int phase = (int) (this.start(seed) * 40.0F);

		for (int side = 0; side < SIDES.length; side++) {
			if ((open & 1 << side) != 0) {
				this.center.set(SIDES[side].getUnitVec3f()).mul(sides.half()).add(this.middle);
				this.right.set(RIGHT[side]).mul(sides.half());
				this.up.set(UP[side]).mul(sides.half());
				this.quad(effect, side + 6 * phase, effect.a()[0], effect.b()[0], 1.0F, 0.0F);
			}
		}
	}

	private void swarm(OreEffect effect, OreEffect.Swarm swarm, int open, long seed, float share) {
		int count = Mth.ceil(swarm.count() * share);
		float speed = swarm.speed();

		for (int i = 0; i < count; i++) {
			long own = mix(seed + i);
			float life = swarm.minLife() + this.start(own) * (swarm.maxLife() - swarm.minLife());
			double run = this.seconds / life + this.next();
			float part = (float) Mth.frac(run);
			float age = part * life;
			this.start(own + Mth.lfloor(run) * 31L);
			Direction side = this.side(open);
			Vector3f place = this.center.set(this.next() - 0.5F, this.next() - 0.5F, this.next() - 0.5F);
			this.away.set(side.getUnitVec3f());

			switch (swarm.area()) {
				case SURFACE -> place.fma(0.52F - place.dot(this.away), this.away);
				case CENTER -> {
					place.zero();
					this.direction(this.away);
				}
				case TOP -> {
					place.y = 0.52F;
					this.away.set(0.0F, 1.0F, 0.0F);
				}
				case INSIDE -> {
				}
			}

			switch (swarm.motion()) {
				case STILL -> this.fly.zero();
				case RISE -> this.fly.set(0.0F, speed, 0.0F);
				case FALL -> this.fly.set(0.0F, -speed, 0.0F);
				case DRIFT -> this.direction(this.fly).mul(speed);
				case OUT -> this.fly.set(this.away).mul(speed);
				case IN -> this.fly.set(this.away).mul(-speed);
				case ORBIT, VORTEX -> {
					boolean vortex = swarm.motion() == OreEffect.Motion.VORTEX;
					float radius = (0.62F + 0.4F * this.next()) * (vortex ? 1.0F - 0.65F * part : 1.0F);
					float angle = this.next() * Mth.TWO_PI + speed / 0.8F * age;
					place.set(radius * Mth.cos(angle), place.y + (vortex ? speed * 0.5F * age : 0.0F), -radius * Mth.sin(angle));
					this.fly.set(-Mth.sin(angle), vortex ? 0.4F : 0.0F, -Mth.cos(angle)).mul(speed);
				}
			}

			if (swarm.motion() == OreEffect.Motion.IN) {
				place.fma(age - life, this.fly);
			} else if (swarm.motion() != OreEffect.Motion.ORBIT && swarm.motion() != OreEffect.Motion.VORTEX) {
				place.fma(age, this.fly);
			}

			if (swarm.motion() == OreEffect.Motion.RISE) {
				place.add(Mth.sin(age * 2.0F + i) * 0.06F, 0.0F, Mth.cos(age * 1.7F + i) * 0.06F);
			}

			float shown = Math.min(Math.min(part / 0.2F, (1.0F - part) / 0.35F), 1.0F) * this.notBehind(place);
			place.add(this.middle);
			float size = swarm.minSize() + this.next() * (swarm.maxSize() - swarm.minSize());
			this.right.set(this.cameraRight);
			this.up.set(this.cameraUp);

			if (swarm.stretch() <= 1.0F || !this.along(this.fly, swarm.stretch())) {
				this.spin(swarm.spin() == 0.0F ? 0.0F : (swarm.spin() * age * (i % 2 == 0 ? -1 : 1)) * Mth.DEG_TO_RAD + this.next() * Mth.TWO_PI);
			}

			this.right.mul(size);
			this.up.mul(size);
			int pick = (int) (this.next() * 65536.0F);
			this.quad(effect, this.next() * 40.0F, effect.a()[pick % effect.a().length], effect.b()[pick % effect.b().length], shown, size);
		}
	}

	private void bolts(OreEffect effect, OreEffect.Bolts bolts, long seed) {
		for (int i = 0; i < bolts.count(); i++) {
			this.start(seed + i * 131L + Mth.lfloor(this.seconds * BOLTS_PER_SECOND + i * 0.37) * 31L);
			Vector3f from = this.direction(new Vector3f());
			Vector3f to = this.direction(new Vector3f()).mul(0.8F).add(from).normalize().mul(bolts.to());
			from.mul(bolts.from());
			this.center.set(from).add(to).mul(0.5F).add(this.middle);
			this.right.set(to).sub(from).mul(0.5F);
			this.center.cross(this.right, this.up);

			if (this.up.lengthSquared() > 1.0E-9F) {
				this.up.normalize().mul(bolts.width());
				this.quad(effect, this.next() * 40.0F, effect.a()[0], effect.b()[0], 1.0F, 0.0F);
			}
		}
	}

	private void spin(float angle) {
		this.angle = angle;

		if (angle != 0.0F) {
			float cos = Mth.cos(angle);
			float sin = Mth.sin(angle);
			float x = this.right.x;
			float y = this.right.y;
			float z = this.right.z;
			this.right.mul(cos).fma(sin, this.up);
			this.up.mul(cos).sub(x * sin, y * sin, z * sin);
		}
	}

	/** Turns the quad so that its long side is along the way it moves. */
	private boolean along(Vector3f way, float stretch) {
		Vector3f view = this.away.set(this.center).normalize();
		float towards = way.dot(view);
		float x = way.x - view.x * towards;
		float y = way.y - view.y * towards;
		float z = way.z - view.z * towards;

		if (x * x + y * y + z * z < 1.0E-8F) {
			return false;
		}

		this.right.set(x, y, z).normalize();
		view.cross(this.right, this.up);
		this.right.mul(stretch);
		return true;
	}

	private Direction side(int open) {
		int pick = (int) (this.next() * Integer.bitCount(open));

		for (Direction side : SIDES) {
			if ((open & 1 << side.ordinal()) != 0 && pick-- == 0) {
				return side;
			}
		}

		return Direction.UP;
	}

	private Vector3f direction(Vector3f to) {
		float y = this.next() * 2.0F - 1.0F;
		float angle = this.next() * Mth.TWO_PI;
		float flat = Mth.sqrt(1.0F - y * y);
		return to.set(flat * Mth.cos(angle), y, flat * Mth.sin(angle));
	}

	/** Starts a new row of random numbers, and gives the first. */
	private float start(long seed) {
		this.random = seed;
		return this.next();
	}

	private float next() {
		this.random += 0x9E3779B97F4A7C15L;
		return (mix(this.random) >>> 40) * 0x1.0p-24F;
	}

	private static long mix(long z) {
		z = (z ^ z >>> 30) * 0xBF58476D1CE4E5B9L;
		z = (z ^ z >>> 27) * 0x94D049BB133111EBL;
		return z ^ z >>> 31;
	}

	/** 0 if the ore is in front of this place, which is seen from the middle of the ore, otherwise 1. */
	private float notBehind(Vector3f place) {
		float behind = place.dot(this.middle) / this.distance;
		float beside = Mth.sqrt(Math.max(place.lengthSquared() - behind * behind, 0.0F));
		return behind <= 0.0F ? 1.0F : Math.clamp((beside - 0.35F) / 0.15F, 0.0F, 1.0F);
	}

	private void quad(OreEffect effect, float seed, int a, int b, float strength, float size) {
		this.quad(effect, 0, seed, a, b, strength, size);
	}

	/** @param size half the width, if the look needs it */
	private void quad(OreEffect effect, int half, float seed, int a, int b, float strength, float size) {
		int alpha = Math.round(effect.strength() * strength * this.fade * 255.0F);

		if (alpha > 0) {
			// All on one plane in front of the ore
			float own = this.middle.dot(this.cameraForward) * (1.0F - Math.min(effect.forward() / this.distance, 0.5F));
			int depth = effect.forward() == 0.0F ? 0 : Math.max((int) (Math.min(own, this.depth) * 100.0F), 6);
			this.corner(effect, half, seed, a, b, alpha, size, depth, -1.0F, -1.0F);
			this.corner(effect, half, seed, a, b, alpha, size, depth, 1.0F, -1.0F);
			this.corner(effect, half, seed, a, b, alpha, size, depth, 1.0F, 1.0F);
			this.corner(effect, half, seed, a, b, alpha, size, depth, -1.0F, 1.0F);
		}
	}

	private void corner(OreEffect effect, int half, float seed, int a, int b, int alpha, float size, int depth, float x, float y) {
		this.buffer.addVertex(this.center.x + x * this.right.x + y * this.up.x, this.center.y + x * this.right.y + y * this.up.y,
						this.center.z + x * this.right.z + y * this.up.z)
				.setColor(alpha << 24 | a)
				.setUv(x, y)
				.setUv1(effect.look() | half, (int) (seed * 100.0F))
				.setUv2((int) (size * 1000.0F), depth)
				.setUv3(effect.p()[0], effect.p()[1])
				.setNormal((b >> 16 & 255) / 255.0F, (b >> 8 & 255) / 255.0F, (b & 255) / 255.0F)
				.setLineWidth(this.angle + x * this.behindRight + y * this.behindUp);
	}
}
