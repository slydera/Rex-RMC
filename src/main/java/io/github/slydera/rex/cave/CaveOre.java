package io.github.slydera.rex.cave;

import java.util.HashMap;
import java.util.Map;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.Ores;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.jspecify.annotations.Nullable;

/**
 * One of Minecraft's own ores in the rock of a special cave, as grey stone would look out of place there. Apart from the
 * rock around it, it is the same: it has the name and the item of Minecraft's block and drops the same things.
 */
public final class CaveOre extends Block {
	/** Counted as in {@link Caves#ALL}. */
	public static final IntegerProperty CAVE = IntegerProperty.create("cave", 0, Caves.ALL.size() - 1);
	/** By the id of the ore. */
	private static final Map<String, CaveOre> ALL = new HashMap<>();

	private final Block original;

	private CaveOre(Block original, Properties properties) {
		super(properties);
		this.original = original;
	}

	static void init() {
		for (Ore ore : Ores.ALL) {
			if (ore.isVanilla()) {
				BlockBehaviour.Properties properties = BlockBehaviour.Properties.of().strength(1.5F, 6.0F).requiresCorrectToolForDrops()
						.overrideLootTable(ore.block().getLootTable()).lightLevel(state -> cave(state).rock().defaultBlockState().getLightEmission());
				CaveOre block = (CaveOre) Blocks.register(ResourceKey.create(Registries.BLOCK, RexMod.id("cave_" + ore.id())), p -> new CaveOre(ore.block(), p), properties);
				Item.BY_BLOCK.put(block, ore.block().asItem());
				ALL.put(ore.id(), block);
			}
		}
	}

	/** All of them, for the client. */
	public static Block[] blocks() {
		return ALL.values().toArray(Block[]::new);
	}

	/** What the ore looks like in this cave, or null if it brings no rock with it and looks the same everywhere. */
	static @Nullable BlockState state(Ore ore, Cave cave, BlockPos pos) {
		CaveOre block = ALL.get(ore.id());
		return block == null ? null : CaveRock.at(block.defaultBlockState().setValue(CAVE, Caves.ALL.indexOf(cave)), pos);
	}

	private static Cave cave(BlockState state) {
		return Caves.ALL.get(state.getValue(CAVE));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(CAVE, CaveRock.X, CaveRock.Y, CaveRock.Z);
	}

	@Override
	public MutableComponent getName() {
		return this.original.getName();
	}

	@Override
	protected SoundType getSoundType(BlockState state) {
		return cave(state).rock().defaultBlockState().getSoundType();
	}

	/** The experience. */
	@Override
	protected void spawnAfterBreak(BlockState state, ServerLevel level, BlockPos pos, ItemStack tool, boolean dropExperience) {
		this.original.defaultBlockState().spawnAfterBreak(level, pos, tool, dropExperience);
	}
}
