package io.github.slydera.rex.mine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Only there so that the {@link TeleportBoardBlock} gets drawn. */
public final class TeleportBoardBlockEntity extends BlockEntity {
	TeleportBoardBlockEntity(BlockPos pos, BlockState state) {
		super(MineBlocks.TELEPORT_BOARD_ENTITY, pos, state);
	}
}
