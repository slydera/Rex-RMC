package io.github.slydera.rex.ore;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A block of one of our ores. What floats around it is up to the client. */
public final class OreBlock extends Block {
	public final String id;

	OreBlock(String id, Properties properties) {
		super(properties);
		this.id = id;
	}

	/** Minecraft shades everything in a full block as if it were in a corner, which is wrong for spheres and crystals. */
	@Override
	protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
		return state.canOcclude() ? super.getShadeBrightness(state, level, pos) : 1.0F;
	}
}
