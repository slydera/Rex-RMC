package io.github.slydera.rex.loom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * The gate to a world. It is one block in the middle of the threshold, and all else is only drawn, so that it can't be
 * broken in part. Breaking it gives the knot back.
 */
public final class WorldGateBlock extends BaseEntityBlock {
	private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 16, 13);

	public final Worldknot knot;

	WorldGateBlock(Worldknot knot, Properties properties) {
		super(properties);
		this.knot = knot;
		this.registerDefaultState(this.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(HorizontalDirectionalBlock.FACING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return this.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
		if (level.getBlockEntity(pos) instanceof WorldGateBlockEntity gate) {
			gate.open(by);
		}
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
		return SHAPE;
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.INVISIBLE;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new WorldGateBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide() ? null : createTickerHelper(type, Loom.GATE_ENTITY, WorldGateBlockEntity::tick);
	}

	/** Petals that fall from the crown, and sparks from the other side. */
	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		Direction across = state.getValue(HorizontalDirectionalBlock.FACING).getClockWise();
		double side = (random.nextDouble() - 0.5) * 2.4;
		double x = pos.getX() + 0.5 + across.getStepX() * side;
		double z = pos.getZ() + 0.5 + across.getStepZ() * side;

		if (random.nextInt(3) == 0) {
			level.addParticle(ParticleTypes.CHERRY_LEAVES, x + (random.nextDouble() - 0.5) * 0.7, pos.getY() + 2.5, z + (random.nextDouble() - 0.5) * 0.7, 0.0, 0.0, 0.0);
		}

		if (random.nextInt(2) == 0) {
			level.addParticle(ParticleTypes.HAPPY_VILLAGER, x, pos.getY() + 0.3 + random.nextDouble() * 2.0, z, 0.0, 0.0, 0.0);
		}
	}
}
