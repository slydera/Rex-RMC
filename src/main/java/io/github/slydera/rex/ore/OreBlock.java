package io.github.slydera.rex.ore;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A block of one of our ores. What floats around it is up to the client. */
public final class OreBlock extends Block {
	@FunctionalInterface
	public interface Effects {
		void show(OreBlock block, Level level, BlockPos pos, RandomSource random);
	}

	private static Effects effects = (block, level, pos, random) -> { };

	public final String id;

	OreBlock(String id, Properties properties) {
		super(properties);
		this.id = id;
	}

	public static void setEffects(Effects effects) {
		OreBlock.effects = effects;
	}

	/** Minecraft shades everything in a full block as if it were in a corner, which is wrong for spheres and crystals. */
	@Override
	protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
		return state.canOcclude() ? super.getShadeBrightness(state, level, pos) : 1.0F;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		effects.show(this, level, pos, random);
	}
}
