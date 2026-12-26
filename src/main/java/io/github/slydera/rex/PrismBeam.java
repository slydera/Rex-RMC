package io.github.slydera.rex;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import com.mojang.math.Transformation;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;

/** Every 14th Color Shotgun: the shards merge into a prism in front of the player, which fires one thick beam around what the player aims at. */
public final class PrismBeam extends ActiveEffect {
	private record Target(BlockPos pos, double distance) {
	}

	private static final double PRISM_DISTANCE = 3.0;
	private static final float PRISM_SIZE = 1.8F;

	private final Vec3 look;
	private final Vec3 center;
	private final double radius;
	private final int length;
	private final List<Display.ItemDisplay> shards = new ArrayList<>();
	private List<Target> targets = List.of();
	private int nextTarget;
	private Set<BlockPos> onCrosshair = Set.of();
	private Display.ItemDisplay prism;
	private Display.ItemDisplay beam;

	PrismBeam(ServerPlayer player, Vec3 look) {
		super(player);
		this.look = look.normalize();
		this.radius = this.settings.get(Settings.BEAM_RADIUS);
		this.length = this.settings.whole(Settings.BEAM_LENGTH);
		this.center = player.getEyePosition().add(this.look.scale(PRISM_DISTANCE));
		Vec3 side = ColorShotgun.sideways(this.look);
		Vec3 up = side.cross(this.look).normalize();

		for (int i = 0; i < PrismVisuals.RAINBOW.length; i++) {
			double angle = i * Math.TAU / PrismVisuals.RAINBOW.length;
			Vec3 offset = side.scale(Math.cos(angle)).add(up.scale(Math.sin(angle))).scale(2.5);
			this.shards.add(this.spawn("shard", PrismVisuals.RAINBOW[i], this.center.add(offset), PrismVisuals.along(offset.reverse(), 0.9F, 0.9F, 0.0F)));
		}

		PrismVisuals.sound(this.level, this.center, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F, 1.2F);
	}

	@Override
	protected boolean spares(BlockPos pos) {
		return this.onCrosshair.contains(pos);
	}

	@Override
	protected boolean tick() {
		int converge = PrismConfig.PRISM_BEAM_CONVERGE_TICKS;

		if (this.age < converge) {
			this.converge(converge);
			return true;
		}

		if (this.age == converge) {
			this.shards.forEach(this::remove);
			this.shards.clear();
			this.targets = this.findTargets();
			this.beam = this.spawn("beam", PrismVisuals.hue(0.0F), this.center, this.beamShape(1.0F, 0.1F));
			PrismVisuals.sound(this.level, this.center, SoundEvents.BEACON_ACTIVATE, 1.0F, 2.0F);
			return true;
		}

		int firing = this.age - converge;

		if (firing <= PrismConfig.PRISM_BEAM_FIRE_TICKS) {
			float reach = (float) firing / PrismConfig.PRISM_BEAM_FIRE_TICKS;
			this.showBeam(1.0F, reach, firing);

			this.onCrosshair = Crosshair.blocksAhead(this.player, PRISM_DISTANCE + this.length);

			while (this.nextTarget < this.targets.size() && this.targets.get(this.nextTarget).distance() <= reach * this.length) {
				this.mine(this.targets.get(this.nextTarget++).pos(), this.settings.get(Settings.BEAM_LUCK));
			}

			return true;
		}

		float left = 1.0F - (float) (firing - PrismConfig.PRISM_BEAM_FIRE_TICKS) / PrismConfig.PRISM_BEAM_FADE_TICKS;
		this.showBeam(Math.max(left, 0.0F), 1.0F, firing);
		PrismVisuals.animate(this.prism, PrismVisuals.spun(PRISM_SIZE * Math.max(left, 0.0F), this.age * 18.0F), 1);
		return left > 0.0F;
	}

	private void converge(int ticks) {
		if (this.age == 1) {
			for (Display.ItemDisplay shard : this.shards) {
				shard.setPosRotInterpolationDuration(ticks - 2);
				shard.setPos(this.center);
			}
		}

		if (this.age == ticks / 2) {
			this.prism = this.spawn("prism", 0xFFFFFF, this.center, PrismVisuals.spun(0.05F, 0.0F));
		} else if (this.age == ticks / 2 + 1) {
			PrismVisuals.animate(this.prism, PrismVisuals.spun(PRISM_SIZE, 0.0F), ticks / 2);
		}
	}

	private void showBeam(float width, float reach, int time) {
		PrismVisuals.recolor(this.beam, "beam", PrismVisuals.hue(time / 12.0F));
		PrismVisuals.animate(this.beam, this.beamShape(width, reach), 1);
	}

	private Transformation beamShape(float width, float reach) {
		return PrismVisuals.along(this.look, (float) this.radius * 2.0F * width, reach * this.length, 0.0F);
	}

	/** All block positions whose centres lie in the beam, nearest first. */
	private List<Target> findTargets() {
		double radius = this.radius;
		Vec3 end = this.center.add(this.look.scale(this.length));
		BlockPos min = BlockPos.containing(Math.min(this.center.x, end.x) - radius, Math.min(this.center.y, end.y) - radius, Math.min(this.center.z, end.z) - radius);
		BlockPos max = BlockPos.containing(Math.max(this.center.x, end.x) + radius, Math.max(this.center.y, end.y) + radius, Math.max(this.center.z, end.z) + radius);
		List<Target> found = new ArrayList<>();

		for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
			Vec3 offset = Vec3.atCenterOf(pos).subtract(this.center);
			double distance = offset.dot(this.look);

			if (distance >= 0.0 && distance <= this.length && offset.lengthSqr() - Mth.square(distance) <= radius * radius) {
				found.add(new Target(pos.immutable(), distance));
			}
		}

		found.sort(Comparator.comparingDouble(Target::distance));
		return found;
	}
}
