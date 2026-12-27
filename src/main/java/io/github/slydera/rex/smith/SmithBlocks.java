package io.github.slydera.rex.smith;

import java.util.List;

import io.github.slydera.rex.RexMod;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The signs of the blacksmith's house and what stands and hangs in it, all from {@code art/smithy/build.py}. They only come with the
 * island, so there are no items for them.
 */
public final class SmithBlocks {
	/** Hangs over the road from an arm, with an anvil and the name on both sides. Goes in front of the post that holds it. */
	public static final Block SIGN = register("smith_sign", 11, SoundType.CHAIN, Shapes.empty(), Block.box(4, 0, 0, 12, 6, 16));
	/** The same over the door, nine blocks wide. */
	public static final Block BOARD = register("smith_board", 9, SoundType.WOOD, Shapes.empty(), Block.box(0, 0, 0, 16, 16, 5));
	/** Shows the way: its arrow points to the left of whoever stands in front of it. */
	public static final Block POST = register("smith_post", 6, SoundType.WOOD, Block.box(6, 0, 6, 10, 24, 10), Block.box(5, 0, 5, 11, 16, 11));
	/** Tools on a wall, four blocks wide. */
	public static final Block RACK = register("smith_rack", 0, SoundType.WOOD, Shapes.empty(), Block.box(0, 0, 0, 16, 16, 5));
	public static final Block INGOTS = register("smith_ingots", 5, SoundType.METAL, Shapes.empty(), Block.box(2, 0, 2, 14, 5, 14));
	public static final Block BELLOWS = register("smith_bellows", 0, SoundType.WOOD, Block.box(1, 0, 1, 15, 16, 15), Block.box(1, 0, 1, 15, 16, 15));

	private static final List<Block> ALL = List.of(SIGN, BOARD, POST, RACK, INGOTS, BELLOWS);
	public static final BlockEntityType<SmithBlockEntity> ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, RexMod.id("smith"),
			FabricBlockEntityTypeBuilder.create(SmithBlockEntity::new, ALL.toArray(Block[]::new)).build());

	private SmithBlocks() {
	}

	/** Must run before anything reads the island, which names these blocks. */
	static void init() {
	}

	private static Block register(String name, int light, SoundType sound, VoxelShape collision, VoxelShape outline) {
		return Blocks.register(ResourceKey.create(Registries.BLOCK, RexMod.id(name)), properties -> new SmithBlock(name, collision, outline, properties),
				BlockBehaviour.Properties.of().strength(2.5F, 1200.0F).sound(sound).noOcclusion().noLootTable().lightLevel(state -> light));
	}
}
