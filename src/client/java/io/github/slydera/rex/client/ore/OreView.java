package io.github.slydera.rex.client.ore;

import java.util.List;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * An ore close to the player: which of its sides are open, and whether the player can see it. Effects are drawn over the
 * rock around their ore, so without that check they would shine through walls.
 */
final class OreView {
	private static final Direction[] SIDES = Direction.values();
	/** For each tick, so that effects come and go softly when the player walks around a corner. */
	private static final float FADE = 0.25F;
	/** Of a block, from the middle to where a side is looked at. */
	private static final double[][] SPOTS = {{0.0, 0.0}, {0.42, 0.42}, {-0.42, -0.42}, {0.42, -0.42}, {-0.42, 0.42}};
	/** How far most effects reach. */
	private static final float REACH = 1.25F;

	final BlockPos pos;
	final long seed;
	List<OreEffect> effects = List.of();
	long lastTick;
	/** A bit for each side that has no solid block in front of it. */
	int open;
	/** A bit for each side with rock that reaches past it, towards the player: walls, the floor and the ceiling. */
	private int walls;
	private float seen;
	private float seenBefore;

	OreView(BlockPos pos) {
		this.pos = pos;
		this.seed = Mth.getSeed(pos);
	}

	void tick(ClientLevel level, Vec3 camera, List<OreEffect> effects, long now) {
		this.effects = effects;
		this.lastTick = now;
		this.open = 0;
		this.walls = 0;
		BlockPos.MutableBlockPos beside = new BlockPos.MutableBlockPos();
		Vec3 middle = Vec3.atCenterOf(this.pos);
		boolean visible = false;

		for (Direction side : SIDES) {
			if (level.getBlockState(beside.setWithOffset(this.pos, side)).isSolidRender()) {
				continue;
			}

			this.open |= 1 << side.ordinal();

			if (camera.subtract(middle).get(side.getAxis()) * side.getAxisDirection().getStep() <= 0.5) {
				continue;
			}

			this.walls |= 1 << side.ordinal();

			for (Direction edge : SIDES) {
				if (edge.getAxis() != side.getAxis() && level.getBlockState(beside.setWithOffset(this.pos, side).move(edge)).isSolidRender()) {
					this.walls |= 1 << edge.ordinal();
				}
			}

			visible = visible || sees(level, camera, middle, side);
		}

		this.seenBefore = this.seen;
		this.seen = Math.clamp(this.seen + (visible ? FADE : -FADE), 0.0F, 1.0F);
	}

	float seen(float partialTick) {
		return Mth.lerp(partialTick, this.seenBefore, this.seen);
	}

	private static boolean sees(ClientLevel level, Vec3 camera, Vec3 middle, Direction side) {
		Vec3 front = middle.relative(side, 0.51);
		Vec3 right = (side.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST).getUnitVec3();
		Vec3 up = (side.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.UP).getUnitVec3();

		for (double[] spot : SPOTS) {
			Vec3 place = front.add(right.scale(spot[0])).add(up.scale(spot[1]));

			if (BlockGetter.traverseBlocks(place, camera, level, (blocks, pos) -> blocks.getBlockState(pos).isSolidRender() ? Boolean.FALSE : null, blocks -> Boolean.TRUE)) {
				return true;
			}
		}

		return false;
	}

	/**
	 * How deep in the picture the effects may be at most, so that the rock beside the ore doesn't cut them off. Along a
	 * tunnel that rock is much closer to the player than the ore.
	 *
	 * @param middle  of the ore, seen from the camera
	 * @param forward where the camera looks
	 */
	float depth(Vector3fc middle, Vector3fc forward) {
		float distance = middle.length();
		float depth = middle.dot(forward) * (1.0F - Math.min(0.95F / distance, 0.5F));
		// The outermost line of sight to the effects on each side, and where it meets the wall there
		float sine = Math.min(REACH / distance, 0.95F);
		float cosine = Mth.sqrt(1.0F - sine * sine);
		Vector3f view = middle.div(distance, new Vector3f());
		Vector3f line = new Vector3f();

		for (Direction side : SIDES) {
			if ((this.walls & 1 << side.ordinal()) == 0) {
				continue;
			}

			int axis = side.getAxis().ordinal();
			float plane = middle.get(axis) + 0.5F * side.getAxisDirection().getStep();
			float towards = Math.signum(plane);
			line.zero().setComponent(axis, towards);
			line.fma(-line.dot(view), view);

			if (line.lengthSquared() < 1.0E-4F) {
				continue;
			}

			line.normalize().mul(sine).fma(cosine, view);
			float speed = line.get(axis) * towards;

			if (speed > 1.0E-3F) {
				depth = Math.min(depth, Math.abs(plane) / speed * line.dot(forward) * 0.95F);
			}
		}

		return Math.max(depth, 0.1F);
	}
}
