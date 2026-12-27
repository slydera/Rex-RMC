package io.github.slydera.rex.mine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Teleportation Board. This block is in the middle of its lowest row and draws all of it. What the buttons do is up to the
 * client, as they can be pressed from further away than blocks: see {@link TeleportBoard}.
 */
public final class TeleportBoardBlock extends TeleportBoardPartBlock implements EntityBlock {
	TeleportBoardBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		Direction right = state.getValue(HorizontalDirectionalBlock.FACING).getCounterClockWise();

		for (BlockPos part : BlockPos.betweenClosed(pos.relative(right, -HALF_WIDTH), pos.relative(right, HALF_WIDTH).above(HEIGHT - 1))) {
			if (level.getBlockState(part).is(MineBlocks.TELEPORT_BOARD_PART)) {
				level.removeBlock(part, false);
			}
		}
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new TeleportBoardBlockEntity(pos, state);
	}
}
