package io.github.slydera.rex.smith;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Only there so that the {@link SmithBlock} gets drawn. */
public final class SmithBlockEntity extends BlockEntity {
	SmithBlockEntity(BlockPos pos, BlockState state) {
		super(SmithBlocks.ENTITY, pos, state);
	}
}
