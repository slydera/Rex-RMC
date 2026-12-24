package io.github.slydera.rex;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** A prism that shoots out orbs, which wander along curves and mine what they touch. */
public final class PrismBurst extends ActiveEffect {
	private static final float PRISM_SIZE = 1.6F;
	private static final float ORB_SIZE = 1.2F;
	private static final int TURN_TICKS = 12;
	private static final double MAX_TURN_DEGREES = 14.0;

	private static final class Orb {
		private Display.ItemDisplay display;
		private int color;
		private double luck;
		private int life;
		private int age;
		private Vec3 pos;
		private Vec3 direction;
		private Vec3 turnAxis;
		private double turnRadians;
	}

	private final Vec3 center;
	private final List<Orb> orbs = new ArrayList<>();
	private final Display.ItemDisplay prism;
	private int shot;

	PrismBurst(ServerPlayer player, BlockPos origin) {
		super(player);
		this.center = Vec3.atCenterOf(origin);
		this.prism = this.spawn("prism", 0xFFFFFF, this.center, PrismVisuals.spun(0.05F, 0.0F));
		PrismVisuals.sound(this.level, this.center, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F, 1.0F);
	}

	/** How much of the base luck and life an orb keeps; 0 is red, 6 is violet. */
	static double strength(int colorIndex) {
		return 1.0 - PrismConfig.BURST_LOSS_PER_COLOR * colorIndex;
	}

	@Override
	protected boolean tick() {
		boolean shooting = this.shot < PrismConfig.BURST_ORBS;

		if (shooting) {
			if (this.age > 0) {
				PrismVisuals.animate(this.prism, PrismVisuals.spun(PRISM_SIZE, this.age * 15.0F), this.age == 1 ? 6 : 2);
			}

			if (this.age > 0 && this.age % PrismConfig.BURST_ORB_INTERVAL == 0) {
				this.shoot();

				if (this.shot == PrismConfig.BURST_ORBS) {
					this.remove(this.prism);
					PrismVisuals.sound(this.level, this.center, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.8F, 1.2F);
					PrismVisuals.dust(this.level, 0xFFFFFF, this.center, 8, 0.4);
				}
			}
		}

		this.orbs.removeIf(orb -> !this.move(orb));
		return shooting || !this.orbs.isEmpty();
	}

	private void shoot() {
		int index = this.random.nextInt(PrismVisuals.RAINBOW.length);
		Orb orb = new Orb();
		orb.color = PrismVisuals.RAINBOW[index];
		orb.luck = PrismConfig.BURST_LUCK * strength(index);
		orb.life = (int) Math.round(PrismConfig.BURST_ORB_TICKS * strength(index));
		orb.pos = this.center;
		orb.direction = randomDirection(this.random);
		orb.display = this.spawn("orb", orb.color, orb.pos, PrismVisuals.scale(ORB_SIZE, ORB_SIZE, ORB_SIZE));
		this.orbs.add(orb);
		this.shot++;
		PrismVisuals.sound(this.level, this.center, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F, 1.6F - 0.1F * index);
	}

	private boolean move(Orb orb) {
		if (orb.age >= orb.life) {
			PrismVisuals.dust(this.level, orb.color, orb.pos, 5, 0.2);
			this.remove(orb.display);
			return false;
		}

		if (orb.age % TURN_TICKS == 0) {
			orb.turnAxis = randomDirection(this.random);
			orb.turnRadians = Math.toRadians(this.random.nextDouble() * MAX_TURN_DEGREES);
		}

		orb.direction = rotate(orb.direction, orb.turnAxis, orb.turnRadians);
		Vec3 home = this.center.subtract(orb.pos);

		if (home.length() > PrismConfig.ORB_LEASH) {
			orb.direction = this.turnTowards(orb.direction, home.normalize());
		}

		Vec3 next = orb.pos.add(orb.direction.scale(PrismConfig.ORB_SPEED));

		// Stay out of chunks that aren't loaded
		if (BlockMiner.isReady(this.level, BlockPos.containing(next))) {
			orb.pos = next;
			orb.display.setPos(next);
			this.mineAround(next, PrismConfig.ORB_RADIUS, orb.luck);
		} else {
			orb.direction = orb.direction.reverse();
		}

		int left = orb.life - orb.age;

		if (left == 5) {
			PrismVisuals.animate(orb.display, PrismVisuals.scale(0.0F, 0.0F, 0.0F), 5);
		}

		if (orb.age % 5 == 0) {
			PrismVisuals.dust(this.level, orb.color, orb.pos, 1, 0.1);
		}

		orb.age++;
		return true;
	}

	private Vec3 turnTowards(Vec3 direction, Vec3 target) {
		double limit = Math.toRadians(PrismConfig.ORB_RETURN_DEGREES);

		if (Math.acos(Math.clamp(direction.dot(target), -1.0, 1.0)) <= limit) {
			return target;
		}

		Vec3 axis = direction.cross(target);

		// An orb that flies straight away can turn either way
		while (axis.lengthSqr() < 1.0E-6) {
			axis = direction.cross(randomDirection(this.random));
		}

		return rotate(direction, axis.normalize(), limit);
	}

	private static Vec3 rotate(Vec3 direction, Vec3 axis, double radians) {
		Vector3d turned = new Quaterniond().rotationAxis(radians, axis.x, axis.y, axis.z).transform(new Vector3d(direction.x, direction.y, direction.z));
		return new Vec3(turned.x, turned.y, turned.z).normalize();
	}

	private static Vec3 randomDirection(RandomSource random) {
		double y = random.nextDouble() * 2.0 - 1.0;
		double angle = random.nextDouble() * Math.TAU;
		double flat = Math.sqrt(1.0 - y * y);
		return new Vec3(flat * Math.cos(angle), y, flat * Math.sin(angle));
	}
}
