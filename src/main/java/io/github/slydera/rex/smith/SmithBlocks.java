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
 * The signs of the shops and what stands and hangs in them, from {@code art/smithy/build.py} and {@code art/gear/build.py}. They only come with the
 * island, so there are no items for them.
 */
public final class SmithBlocks {
	/** An anvil and the name over the door, nine blocks wide. */
	public static final Block BOARD = register("smith_board", 9, SoundType.WOOD, Shapes.empty(), Block.box(0, 0, 0, 16, 16, 5));
	/** Shows the way: its arrow points to the left of whoever stands in front of it. */
	public static final Block POST = register("smith_post", 6, SoundType.WOOD, Block.box(6, 0, 6, 10, 24, 10), Block.box(5, 0, 5, 11, 16, 11));
	/** Tools on a wall, four blocks wide. */
	public static final Block RACK = register("smith_rack", 0, SoundType.WOOD, Shapes.empty(), Block.box(0, 0, 0, 16, 16, 5));
	public static final Block INGOTS = register("smith_ingots", 5, SoundType.METAL, Shapes.empty(), Block.box(2, 0, 2, 14, 5, 14));
	public static final Block BELLOWS = register("smith_bellows", 0, SoundType.WOOD, Block.box(1, 0, 1, 15, 16, 15), Block.box(1, 0, 1, 15, 16, 15));

	/** The name over the door of the gear shop, eight blocks wide. */
	public static final Block GEAR_BOARD = register("gear_board", 9, SoundType.WOOD, Shapes.empty(), Block.box(0, 0, 0, 16, 16, 5));
	public static final Block GEAR_POST = register("gear_post", 6, SoundType.WOOD, Block.box(6, 0, 6, 10, 24, 10), Block.box(5, 0, 5, 11, 16, 11));
	/** Where the tinker works. Her own small turbine stands on it. */
	public static final Block BENCH = register("gear_bench", 0, SoundType.WOOD, Shapes.block(), Shapes.block());
	/** Fans, coils and plans on a wall, five blocks wide. */
	public static final Block GEAR_RACK = register("gear_rack", 4, SoundType.WOOD, Shapes.empty(), Block.box(0, 0, 0, 16, 16, 5));
	/** The Galedrive on a stand, which shows what is sold here. */
	public static final Block GEAR_STAND = register("gear_stand", 9, SoundType.METAL, Block.box(3, 0, 3, 13, 16, 13), Block.box(3, 0, 3, 13, 16, 13));

	private static final List<Block> ALL = List.of(BOARD, POST, RACK, INGOTS, BELLOWS, GEAR_BOARD, GEAR_POST, BENCH, GEAR_RACK, GEAR_STAND);
	public static final BlockEntityType<SmithBlockEntity> ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, RexMod.id("smith"),
			FabricBlockEntityTypeBuilder.create(SmithBlockEntity::new, ALL.toArray(Block[]::new)).build());

	private SmithBlocks() {
	}

	/** Must run before anything reads the island, which names these blocks. */
	static void init() {
	}

	private static Block register(String name, int light, SoundType sound, VoxelShape collision, VoxelShape outline) {
		return Blocks.register(ResourceKey.create(Registries.BLOCK, RexMod.id(name)), properties -> new SmithBlock(name, collision, outline, properties),
				BlockBehaviour.Properties.of().strength(2.5F).sound(sound).noOcclusion().noLootTable().lightLevel(state -> light));
	}
}
