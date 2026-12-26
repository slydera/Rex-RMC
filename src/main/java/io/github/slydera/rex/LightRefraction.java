package io.github.slydera.rex;

import java.util.ArrayList;
import java.util.List;

import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A light ray that mines each block it bounces off. */
public final class LightRefraction extends ActiveEffect {
	private record Segment(Display.ItemDisplay display, Vec3 direction, float length, int start) {
	}

	private final List<Segment> segments = new ArrayList<>();
	private Vec3 from;
	private Vec3 direction;
	private int fired;
	private boolean ended;

	LightRefraction(ServerPlayer player, BlockPos origin, Vec3 look) {
		super(player);
		this.from = Vec3.atCenterOf(origin);
		this.direction = look.normalize();
	}

	@Override
	protected boolean tick() {
		this.fade();

		if (!this.ended && this.age % PrismConfig.REFRACTION_SEGMENT_TICKS == 0) {
			this.fire();
		}

		return !this.ended || !this.segments.isEmpty();
	}

	private void fire() {
		Vec3 to = this.reachable(this.direction);
		BlockHitResult hit = this.level.clip(new ClipContext(this.from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, this.player));
		boolean blocked = hit.getType() == HitResult.Type.BLOCK;
		Vec3 end = blocked ? hit.getLocation() : to;
		float length = (float) end.distanceTo(this.from);

		if (length > 0.01F) {
			float width = PrismConfig.REFRACTION_BEAM_WIDTH;
			Display.ItemDisplay beam = this.spawn("beam", this.color(this.fired, 0), this.from, PrismVisuals.along(this.direction, width, length, 0.0F));
			this.segments.add(new Segment(beam, this.direction, length, this.age));
		}

		this.ended = !blocked || this.fired >= this.settings.whole(Settings.REFRACTION_BOUNCES);
		this.fired++;

		if (blocked) {
			PrismVisuals.dust(this.level, this.color(this.fired, 0), end, 3, 0.1);
			PrismVisuals.sound(this.level, end, SoundEvents.AMETHYST_BLOCK_CHIME, 0.5F, 0.9F + 0.12F * this.fired);

			if (!this.isBelowPlayer(hit.getBlockPos())) {
				this.mine(hit.getBlockPos(), this.settings.get(Settings.REFRACTION_LUCK));
			}

			Vec3 normal = hit.getDirection().getUnitVec3();
			this.from = end.add(normal.scale(0.01));
			this.direction = this.bounce(this.direction.subtract(normal.scale(2.0 * this.direction.dot(normal))).normalize(), normal);
		}
	}

	/**
	 * Scatters the mirrored ray, preferring directions that reach another block. A ray fired straight at a wall
	 * would otherwise go straight back past the player and leave the mine after one bounce.
	 */
	private Vec3 bounce(Vec3 mirrored, Vec3 normal) {
		RandomSource random = this.player.getRandom();

		for (int i = 0; i < PrismConfig.REFRACTION_BOUNCE_TRIES; i++) {
			double spread = 2.0 * i / PrismConfig.REFRACTION_BOUNCE_TRIES;
			Vec3 candidate = mirrored.add(
					(random.nextDouble() * 2.0 - 1.0) * spread, (random.nextDouble() * 2.0 - 1.0) * spread, (random.nextDouble() * 2.0 - 1.0) * spread
			).normalize();

			if (candidate.dot(normal) < 0.1) {
				continue;
			}

			BlockHitResult hit = this.level.clip(new ClipContext(
					this.from, this.reachable(candidate), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, this.player
			));

			if (hit.getType() == HitResult.Type.BLOCK && !this.isBelowPlayer(hit.getBlockPos()) && BlockMiner.canMine(this.player, hit.getBlockPos())) {
				return candidate;
			}
		}

		return mirrored;
	}

	/** Beams run through the rainbow while they get thinner. */
	private void fade() {
		for (int i = this.segments.size() - 1; i >= 0; i--) {
			Segment segment = this.segments.get(i);
			int shown = this.age - segment.start();

			if (shown >= PrismConfig.REFRACTION_FADE_TICKS) {
				this.remove(segment.display());
				this.segments.remove(i);
			} else {
				float width = PrismConfig.REFRACTION_BEAM_WIDTH * (1.0F - (float) shown / PrismConfig.REFRACTION_FADE_TICKS);
				PrismVisuals.recolor(segment.display(), "beam", this.color(segment.start() / PrismConfig.REFRACTION_SEGMENT_TICKS, shown));
				PrismVisuals.animate(segment.display(), PrismVisuals.along(segment.direction(), width, segment.length(), 0.0F), 1);
			}
		}
	}

	private int color(int segment, int shown) {
		return PrismVisuals.hue(segment / 8.0F - shown / 48.0F);
	}

	/** The farthest point of the segment before a chunk that isn't loaded. */
	private Vec3 reachable(Vec3 direction) {
		Vec3 end = this.from;
		double length = this.settings.get(Settings.REFRACTION_LENGTH);

		for (double distance = 0.0; distance < length; distance += 1.0) {
			Vec3 next = this.from.add(direction.scale(Math.min(distance + 1.0, length)));

			if (!BlockMiner.isReady(this.level, BlockPos.containing(next))) {
				break;
			}

			end = next;
		}

		return end;
	}

	private boolean isBelowPlayer(BlockPos pos) {
		AABB box = this.player.getBoundingBox();
		return pos.getY() < Mth.floor(box.minY + 1.0E-4)
				&& pos.getX() + 1 > box.minX && pos.getX() < box.maxX && pos.getZ() + 1 > box.minZ && pos.getZ() < box.maxZ;
	}
}
