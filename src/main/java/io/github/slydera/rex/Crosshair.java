package io.github.slydera.rex;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What a player aims at. */
final class Crosshair {
	/** Settings can make abilities fly farther than anybody sees. */
	private static final double MAX_DISTANCE = 96.0;
	/** Small enough that no block is left out. */
	private static final double STEP = 0.5;

	private Crosshair() {
	}

	/**
	 * The blocks that are on the player's crosshair now, and those that will be when the player walks straight on,
	 * with the floor on the way, as a fall would change what the crosshair is on.
	 * The one block that is on it now is not enough: behind it there would be nothing left to mine, and without mining
	 * {@link TunnelMining} doesn't clear the way.
	 */
	static Set<BlockPos> blocksAhead(ServerPlayer player, double distance) {
		Set<BlockPos> blocks = new HashSet<>();
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		Vec3 sight = look.scale(player.blockInteractionRange());
		Vec3 ahead = new Vec3(look.x, 0.0, look.z).normalize();
		AABB body = player.getBoundingBox().deflate(1.0E-3);
		int floor = TunnelMining.feetLevel(player, null) - 1;

		for (double walked = 0.0; walked <= Math.min(distance, MAX_DISTANCE); walked += STEP) {
			Vec3 from = eye.add(ahead.scale(walked));
			BlockGetter.traverseBlocks(from, from.add(sight), blocks, (found, pos) -> {
				found.add(pos.immutable());
				return null;
			}, found -> null);
			AABB there = body.move(ahead.scale(walked));
			BlockPos.betweenClosed(BlockPos.containing(there.minX, floor, there.minZ), BlockPos.containing(there.maxX, floor, there.maxZ)).forEach(pos -> blocks.add(pos.immutable()));
		}

		return blocks;
	}
}
