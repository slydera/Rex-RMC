package io.github.slydera.rex.mine;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.jspecify.annotations.Nullable;

/**
 * Copies the chunks of a {@link WorldBlueprint} into the game, and marks where {@link EndlessRock} may add to them. There is
 * nothing else: no structures, caves or animals.
 */
public final class BlueprintChunkGenerator extends ChunkGenerator {
	public static final MapCodec<BlueprintChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			MineWorld.CODEC.fieldOf("world").forGetter(generator -> generator.world),
			Biome.CODEC.fieldOf("biome").forGetter(generator -> generator.biome)
	).apply(i, i.stable(BlueprintChunkGenerator::new)));

	private final MineWorld world;
	private final Holder<Biome> biome;

	public BlueprintChunkGenerator(MineWorld world, Holder<Biome> biome) {
		super(new FixedBiomeSource(biome));
		this.world = world;
		this.biome = biome;
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	@Override
	public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structureSets, RandomState randomState, long seed) {
		return ChunkGeneratorStructureState.createForFlat(randomState, seed, this.getOrigin(randomState), this.biomeSource, Stream.empty());
	}

	@Override
	public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState randomState, StructureManager structureManager,
			BiomeManager biomeManager, @Nullable WorldGenRegion region, Set<Holder<Biome>> possibleBiomes) {
		return CompletableFuture.supplyAsync(() -> {
			this.fill(chunk);
			return chunk;
		}, Util.backgroundExecutor().forName("rexBlueprint"));
	}

	private void fill(ChunkAccess chunk) {
		WorldBlueprint blueprint = this.world.blueprint();
		ChunkPos pos = chunk.getPos();
		boolean[] empty = {true};
		blueprint.read(pos.x(), pos.z(), (sectionY, blocks) -> {
			empty[0] = false;
			LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sectionY));

			for (int i = 0; i < blocks.length; i++) {
				if (blocks[i] != 0) {
					BlockState state = blueprint.state(Short.toUnsignedInt(blocks[i]));
					section.setBlockState(i & 15, i >> 8, i >> 4 & 15, state, false);

					if (state.hasBlockEntity()) {
						// As the game's own generators do: the block makes its entity once the chunk is in the world
						CompoundTag tag = new CompoundTag();
						tag.putInt("x", pos.getBlockX(i & 15));
						tag.putInt("y", sectionY * 16 + (i >> 8));
						tag.putInt("z", pos.getBlockZ(i >> 4 & 15));
						tag.putString("id", "DUMMY");
						chunk.setBlockEntityNbt(tag);
					}
				}
			}
		});
		markEndlessRock(chunk, blueprint, empty[0]);
		Heightmap.primeHeightmaps(chunk, Set.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG));
	}

	private static void markEndlessRock(ChunkAccess chunk, WorldBlueprint blueprint, boolean emptyChunk) {
		LevelChunkSection[] sections = chunk.getSections();

		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			int minY = chunk.getSectionYFromSectionIndex(index) * 16;

			if (minY + 15 < blueprint.rockBottom() || minY > blueprint.rockTop()) {
				continue;
			}

			if (section.hasOnlyAir() && minY >= blueprint.rockBottom() && minY + 15 < blueprint.rockTop()) {
				PalettedContainer<BlockState> caveAir = new PalettedContainer<>(Blocks.CAVE_AIR.defaultBlockState(), Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY));
				sections[index] = new LevelChunkSection(caveAir, section.getBiomes());
				continue;
			}

			for (int i = 0; i < 4096; i++) {
				if (section.getBlockState(i & 15, i >> 8, i >> 4 & 15).isAir()) {
					section.setBlockState(i & 15, i >> 8, i >> 4 & 15, blueprint.generated(0, minY + (i >> 8), emptyChunk), false);
				}
			}
		}
	}

	/** Connects fences, walls, panes and stairs, now that the chunks around this one have their blocks. */
	@Override
	public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
		connect(level, chunk);
	}

	static void connect(LevelAccessor level, ChunkAccess chunk) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int index = 0; index < chunk.getSectionsCount(); index++) {
			LevelChunkSection section = chunk.getSection(index);

			if (section.hasOnlyAir() || !section.maybeHas(BlueprintChunkGenerator::connects)) {
				continue;
			}

			int minY = chunk.getSectionYFromSectionIndex(index) * 16;

			for (int i = 0; i < 4096; i++) {
				BlockState state = section.getBlockState(i & 15, i >> 8, i >> 4 & 15);

				if (connects(state)) {
					pos.set(chunk.getPos().getBlockX(i & 15), minY + (i >> 8), chunk.getPos().getBlockZ(i >> 4 & 15));
					BlockState connected = Block.updateFromNeighbourShapes(state, level, pos);

					if (connected != state) {
						chunk.setBlockState(pos, connected, Block.UPDATE_NONE);
					}
				}
			}
		}
	}

	/** Whether how this block looks depends on those beside it. The blueprints only say which block it is. */
	static boolean connects(BlockState state) {
		Block block = state.getBlock();
		return block instanceof CrossCollisionBlock || block instanceof WallBlock || block instanceof StairBlock;
	}

	@Override
	public void spawnOriginalMobs(WorldGenRegion region) {
	}

	@Override
	public int getMinY() {
		return this.world.blueprint().minY();
	}

	@Override
	public int getGenDepth() {
		return this.world.blueprint().height();
	}

	@Override
	public int getSeaLevel() {
		return this.getMinY();
	}

	@Override
	public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor heightAccessor, RandomState randomState) {
		NoiseColumn column = this.getBaseColumn(x, z, heightAccessor, randomState);

		for (int y = heightAccessor.getMaxY(); y >= heightAccessor.getMinY(); y--) {
			if (type.isOpaque().test(column.getBlock(y))) {
				return y + 1;
			}
		}

		return heightAccessor.getMinY();
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor heightAccessor, RandomState randomState) {
		WorldBlueprint blueprint = this.world.blueprint();
		BlockState[] states = new BlockState[heightAccessor.getHeight()];
		Arrays.fill(states, Blocks.AIR.defaultBlockState());
		blueprint.read(x >> 4, z >> 4, (sectionY, blocks) -> {
			for (int y = 0; y < 16; y++) {
				int index = sectionY * 16 + y - heightAccessor.getMinY();

				if (index >= 0 && index < states.length) {
					states[index] = blueprint.state(Short.toUnsignedInt(blocks[y << 8 | (z & 15) << 4 | x & 15]));
				}
			}
		});
		return new NoiseColumn(heightAccessor.getMinY(), states);
	}

	@Override
	public void addDebugScreenInfo(List<String> result, RandomState randomState, BlockPos feetPos, SamplerContext samplerContext) {
	}
}
