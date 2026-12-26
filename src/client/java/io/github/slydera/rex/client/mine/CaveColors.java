package io.github.slydera.rex.client.mine;

import java.util.List;

import io.github.slydera.rex.cave.CaveOre;
import io.github.slydera.rex.cave.Caves;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/** The gems of the Prismatic Cave: their colour goes through the whole rainbow from one end of the cave to the other. */
final class CaveColors {
	private static final float SATURATION = 0.58F;

	private CaveColors() {
	}

	static void init() {
		List<BlockTintSource> rainbow = List.of(new BlockTintSource() {
			@Override
			public int color(BlockState state) {
				return -1;
			}

			@Override
			public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
				return rainbow(pos.getX(), pos.getY(), pos.getZ());
			}
		});
		BlockColorRegistry.register(rainbow, Caves.byId("prismatic").rock());
		// Only their models with this rock ask for a colour
		BlockColorRegistry.register(rainbow, CaveOre.blocks());
	}

	/** Neighbours are nearly the same colour, and the waves keep the bands from being straight. */
	private static int rainbow(int x, int y, int z) {
		float hue = x / 46.0F + y / 34.0F + z / 40.0F + 0.07F * Mth.sin(x / 7.0F) + 0.07F * Mth.sin(z / 8.0F + y / 5.0F);
		return 0xFF000000 | Mth.hsvToRgb(Mth.positiveModulo(hue, 1.0F), SATURATION, 1.0F);
	}
}
