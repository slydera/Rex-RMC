package io.github.slydera.rex;

import java.util.ArrayList;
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

/** Seven shards, one of each rainbow colour, that fly out in a cone and mine what they pass through, except what the player aims at. */
public final class ColorShotgun extends ActiveEffect {
	private static final class Shard {
		private final Display.ItemDisplay display;
		private final Vec3 direction;
		private final int color;
		private Vec3 pos;

		private Shard(Display.ItemDisplay display, Vec3 direction, int color, Vec3 pos) {
			this.display = display;
			this.direction = direction;
			this.color = color;
			this.pos = pos;
		}
	}

	private final List<Shard> shards = new ArrayList<>();
	private Set<BlockPos> onCrosshair = Set.of();

	ColorShotgun(ServerPlayer player, Vec3 look) {
		super(player);
		Vec3 start = player.getEyePosition().add(look.scale(0.8)).subtract(0.0, 0.2, 0.0);
		Vec3 side = sideways(look);
		Vec3 up = side.cross(look).normalize();
		int count = PrismVisuals.RAINBOW.length;

		for (int i = 0; i < count; i++) {
			// One shard in the middle, the others around it
			double tilt = i == 0 ? 0.0 : Math.tan(Math.toRadians(this.settings.get(Settings.SHOTGUN_SPREAD)) * Mth.lerp(this.random.nextDouble(), 0.6, 1.0));
			double angle = i * Math.TAU / (count - 1);
			Vec3 direction = look.add(side.scale(tilt * Math.cos(angle))).add(up.scale(tilt * Math.sin(angle))).normalize();
			int color = PrismVisuals.RAINBOW[i];
			this.shards.add(new Shard(this.spawn("shard", color, start, orient(direction, 0)), direction, color, start));
		}

		PrismVisuals.sound(this.level, start, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.0F, 1.4F);
		PrismVisuals.sound(this.level, start, SoundEvents.GLASS_BREAK, 0.4F, 1.8F);
	}

	/** A horizontal unit vector at a right angle to the look direction. */
	static Vec3 sideways(Vec3 look) {
		Vec3 side = look.cross(new Vec3(0.0, 1.0, 0.0));
		return side.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : side.normalize();
	}

	private static Transformation orient(Vec3 direction, int age) {
		return PrismVisuals.along(direction, PrismConfig.SHARD_SIZE, PrismConfig.SHARD_SIZE, age * 24.0F);
	}

	@Override
	protected boolean spares(BlockPos pos) {
		return this.onCrosshair.contains(pos);
	}

	@Override
	protected boolean tick() {
		this.onCrosshair = Crosshair.blocksAhead(this.player, this.settings.perTick(Settings.SHARD_SPEED) * this.settings.ticks(Settings.SHOTGUN_TIME));

		for (int i = this.shards.size() - 1; i >= 0; i--) {
			Shard shard = this.shards.get(i);
			shard.pos = shard.pos.add(shard.direction.scale(this.settings.perTick(Settings.SHARD_SPEED)));
			this.mineAround(shard.pos, this.settings.get(Settings.SHARD_RADIUS), this.settings.get(Settings.SHOTGUN_LUCK));

			if (this.isStopped(BlockPos.containing(shard.pos))) {
				PrismVisuals.dust(this.level, shard.color, shard.pos, 5, 0.2);
				this.remove(shard.display);
				this.shards.remove(i);
				continue;
			}

			shard.display.setPos(shard.pos);

			if (this.age > 0) {
				PrismVisuals.animate(shard.display, orient(shard.direction, this.age), 2);
			}

			if ((this.age + i) % 4 == 0) {
				PrismVisuals.dust(this.level, shard.color, shard.pos, 1, 0.05);
			}
		}

		return this.age < this.settings.ticks(Settings.SHOTGUN_TIME) - 1 && !this.shards.isEmpty();
	}

	/** Bedrock, chests, protected blocks and the edge of the loaded world stop a shard. */
	private boolean isStopped(BlockPos pos) {
		return !BlockMiner.isReady(this.level, pos) || !this.spares(pos) && !this.level.getBlockState(pos).getCollisionShape(this.level, pos).isEmpty();
	}
}
