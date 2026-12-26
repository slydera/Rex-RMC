package io.github.slydera.rex;

import java.util.ArrayList;
import java.util.List;

import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;

/** A prism that shoots out orbs, which fly in straight lines and mine what they touch. */
public final class PrismBurst extends ActiveEffect {
	private static final float PRISM_SIZE = 1.6F;
	private static final float ORB_SIZE = 1.2F;

	private static final class Orb {
		private Display.ItemDisplay display;
		private int color;
		private double luck;
		private int life;
		private int age;
		private Vec3 pos;
		private Vec3 direction;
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
		boolean shooting = this.shot < this.settings.whole(Settings.BURST_ORBS);

		if (shooting) {
			if (this.age > 0) {
				PrismVisuals.animate(this.prism, PrismVisuals.spun(PRISM_SIZE, this.age * 15.0F), this.age == 1 ? 6 : 2);
			}

			if (this.age > 0 && this.age % PrismConfig.BURST_ORB_INTERVAL == 0) {
				this.shoot();

				if (this.shot == this.settings.whole(Settings.BURST_ORBS)) {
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
		orb.luck = this.settings.get(Settings.BURST_LUCK) * strength(index);
		orb.life = (int) Math.round(this.settings.ticks(Settings.BURST_TIME) * strength(index));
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

		Vec3 next = orb.pos.add(orb.direction.scale(this.settings.perTick(Settings.ORB_SPEED)));

		// Stay out of chunks that aren't loaded
		if (!BlockMiner.isReady(this.level, BlockPos.containing(next))) {
			this.remove(orb.display);
			return false;
		}

		orb.pos = next;
		orb.display.setPos(next);
		this.mineAround(next, this.settings.get(Settings.ORB_RADIUS), orb.luck);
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

	private static Vec3 randomDirection(RandomSource random) {
		double y = random.nextDouble() * 2.0 - 1.0;
		double angle = random.nextDouble() * Math.TAU;
		double flat = Math.sqrt(1.0 - y * y);
		return new Vec3(flat * Math.cos(angle), y, flat * Math.sin(angle));
	}
}
