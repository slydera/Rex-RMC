package io.github.slydera.rex.mine;

import io.github.slydera.rex.RexMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The blocks that only the mine worlds use. */
final class MineBlocks {
	/** Can't be seen or touched, and keeps the light of the sky out of the emptiness around the islands. */
	static final Block SHADE = Blocks.register(ResourceKey.create(Registries.BLOCK, RexMod.id("mine_shade")), Shade::new, BlockBehaviour.Properties.of()
			.noCollision().noOcclusion().noLootTable().noTerrainParticles().strength(-1.0F, 3600000.0F));

	private MineBlocks() {
	}

	static void init() {
		// Loads the class, which registers the blocks
	}

	private static final class Shade extends Block {
		private Shade(Properties properties) {
			super(properties);
		}

		@Override
		protected RenderShape getRenderShape(BlockState state) {
			return RenderShape.INVISIBLE;
		}

		@Override
		protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
			return Shapes.empty();
		}

		@Override
		protected boolean propagatesSkylightDown(BlockState state) {
			return false;
		}

		@Override
		protected int getLightDampening(BlockState state) {
			return 15;
		}
	}
}
