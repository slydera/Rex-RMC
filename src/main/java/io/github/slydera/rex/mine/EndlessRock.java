package io.github.slydera.rex.mine;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Makes the layers go on forever to all sides. A world full of rock would hide the island, so outside of it the rock is
 * only made where somebody digs, always a little ahead of them. Until then its place is taken by cave air, which looks like
 * any air, but never comes from mining a block. So the blocks themselves say where there is rock to make.
 */
public final class EndlessRock {
	/** How far around a mined block there must be rock. One block would do, but players' games are a little behind. */
	private static final int AROUND_BLOCKS = 2;
	/** The same around players in the mine, so that they see walls wherever they are about to dig. */
	private static final int AROUND_PLAYERS = 12;
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
	/** The falling water of the blueprints, which the game itself never makes. */
	private static final int WATERFALL_LEVEL = 9;
	/** Where the rock around each player is done. */
	private static final Map<ServerPlayer, BlockPos> DONE = new WeakHashMap<>();

	private EndlessRock() {
	}

	/** Call this before the block is mined. */
	public static void prepare(ServerLevel level, BlockPos pos) {
		MineWorld world = MineWorld.of(level);

		if (world != null && world.blueprint().inMine(pos)) {
			fill(level, world.blueprint(), pos, AROUND_BLOCKS);
		}
	}

	/** Makes the rock around a player who is about to come to this place, and all of it from one corner to the other. */
	static void surround(ServerLevel level, WorldBlueprint blueprint, BlockPos pos, BlockPos from, BlockPos to) {
		// Only chunks that are there get rock
		for (int x = SectionPos.blockToSectionCoord(pos.getX() - AROUND_PLAYERS); x <= SectionPos.blockToSectionCoord(pos.getX() + AROUND_PLAYERS); x++) {
			for (int z = SectionPos.blockToSectionCoord(pos.getZ() - AROUND_PLAYERS); z <= SectionPos.blockToSectionCoord(pos.getZ() + AROUND_PLAYERS); z++) {
				level.getChunk(x, z);
			}
		}

		fill(level, blueprint, pos, AROUND_PLAYERS);

		for (BlockPos other : BlockPos.betweenClosed(from, to)) {
			if (other.getY() >= blueprint.rockBottom() && other.getY() <= blueprint.rockTop() && isMissing(level, other)) {
				level.setBlock(other, blueprint.rock(other.getY()), QUIETLY);
			}
		}
	}

	static void tick(ServerLevel level, MineWorld world) {
		for (ServerPlayer player : level.players()) {
			BlockPos pos = player.blockPosition();

			if (!pos.equals(DONE.get(player)) && !player.isSpectator()) {
				DONE.put(player, pos);

				if (world.blueprint().inMine(pos) && !isOutside(level, player)) {
					fill(level, world.blueprint(), pos, AROUND_PLAYERS);
				}
			}
		}
	}

	/** Whether they are where there would be rock if somebody had dug there, so next to the island or below it. */
	public static boolean isOutside(Level level, Entity entity) {
		BlockPos eyes = BlockPos.containing(entity.getEyePosition());
		return level.isInWorldBounds(eyes) && isMissing(level, eyes);
	}

	/** Whether this is in the mine or in a tunnel that leads out of it, and not next to the island or on top of it. */
	public static boolean isInside(Level level, BlockPos pos) {
		MineWorld world = MineWorld.of(level);
		return world != null && level.isInWorldBounds(pos) && world.blueprint().inMine(pos) && !isMissing(level, pos);
	}

	/** Whether there would be rock here if somebody had dug nearby. */
	public static boolean isMissing(Level level, BlockPos pos) {
		return isUnmade(blockAt(level.getChunkAt(pos), pos));
	}

	/** Whether one can see through this block to those beside it. Not where there is rock to make, or no chunk yet. */
	public static boolean isOpen(ServerLevel level, BlockPos pos) {
		if (!level.isInWorldBounds(pos)) {
			return false;
		}

		LevelChunk chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));

		if (chunk == null) {
			return false;
		}

		BlockState state = blockAt(chunk, pos);
		return !isUnmade(state) && (state.isAir() || !state.getFluidState().isEmpty() || state.getCollisionShape(level, pos).isEmpty());
	}

	/** Makes the missing rock in a ball, or in a cube if it is small. */
	private static void fill(ServerLevel level, WorldBlueprint blueprint, BlockPos middle, int reach) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int minY = Math.max(middle.getY() - reach, blueprint.rockBottom());
		int maxY = Math.min(middle.getY() + reach, blueprint.rockTop());
		int limit = reach > AROUND_BLOCKS ? reach * reach : Integer.MAX_VALUE;

		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(middle.getX() + x), SectionPos.blockToSectionCoord(middle.getZ() + z));

				if (chunk == null) {
					continue;
				}

				for (int y = minY; y <= maxY; y++) {
					int up = y - middle.getY();

					if (x * x + z * z + up * up <= limit) {
						pos.set(middle.getX() + x, y, middle.getZ() + z);

						if (isUnmade(blockAt(chunk, pos))) {
							level.setBlock(pos, blueprint.rock(y), QUIETLY);
						}
					}
				}
			}
		}
	}

	/** Unlike the game's own methods, this knows the difference between cave air and other air in sections that have only air. */
	public static BlockState blockAt(LevelChunk chunk, BlockPos pos) {
		return chunk.getSection(chunk.getSectionIndex(pos.getY())).getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
	}

	/** Whether this only holds the place of rock. What hangs from the island gives way to rock too. */
	public static boolean isUnmade(BlockState state) {
		return state.is(Blocks.CAVE_AIR) || state.is(Blocks.CAVE_VINES) || state.is(Blocks.CAVE_VINES_PLANT)
				|| state.is(Blocks.WATER) && state.getValue(LiquidBlock.LEVEL) == WATERFALL_LEVEL;
	}
}
