package io.github.slydera.rex.mine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A piece of the Teleportation Board that is only there to bump into. The {@link TeleportBoardBlock} draws all of it. */
public class TeleportBoardPartBlock extends Block {
	/** In blocks, how far the board reaches to both sides of its middle, and how high it is. */
	static final int HALF_WIDTH = 3;
	static final int HEIGHT = 5;
	private static final VoxelShape ALONG_X = Block.box(0, 0, 4, 16, 16, 12);
	private static final VoxelShape ALONG_Z = Block.box(4, 0, 0, 12, 16, 16);

	TeleportBoardPartBlock(Properties properties) {
		super(properties);
		this.registerDefaultState(this.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(HorizontalDirectionalBlock.FACING);
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(HorizontalDirectionalBlock.FACING, rotation.rotate(state.getValue(HorizontalDirectionalBlock.FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(HorizontalDirectionalBlock.FACING)));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(HorizontalDirectionalBlock.FACING).getAxis() == Direction.Axis.Z ? ALONG_X : ALONG_Z;
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.INVISIBLE;
	}

	/** Without one of its blocks nothing of the board stays, or players would bump into something they can't see. */
	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
		Direction right = state.getValue(HorizontalDirectionalBlock.FACING).getCounterClockWise();

		for (int x = -HALF_WIDTH; x <= HALF_WIDTH; x++) {
			for (int y = 0; y < HEIGHT; y++) {
				BlockPos board = pos.relative(right, x).below(y);

				if (level.getBlockState(board).is(MineBlocks.TELEPORT_BOARD)) {
					level.removeBlock(board, false);
				}
			}
		}
	}

	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return false;
	}
}
