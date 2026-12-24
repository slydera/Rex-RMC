package io.github.slydera.rex.client.ore;

import java.util.function.Predicate;

import io.github.slydera.rex.ore.OreBlock;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

/** Knows where the ores around the player are, without looking at every block in every frame. */
final class OreFinder {
	/** In sections, 16 blocks each. */
	private static final int RANGE = 3;
	private static final int WIDTH = RANGE * 2 + 1;
	private static final int SECTIONS = WIDTH * WIDTH * WIDTH;
	/** Everything is looked at again this often, for chunks that have just arrived. */
	private static final int TICKS = 10;
	private static final Predicate<BlockState> IS_ORE = state -> state.getBlock() instanceof OreBlock;

	private final Long2ObjectMap<LongSet> sections = new Long2ObjectOpenHashMap<>();
	private @Nullable ClientLevel level;
	private int next;

	Iterable<LongSet> ores() {
		return this.sections.values();
	}

	void tick(@Nullable ClientLevel level, BlockPos center) {
		if (this.level != level) {
			this.level = level;
			this.sections.clear();
		}

		if (level == null) {
			return;
		}

		int middleX = SectionPos.blockToSectionCoord(center.getX());
		int middleY = SectionPos.blockToSectionCoord(center.getY());
		int middleZ = SectionPos.blockToSectionCoord(center.getZ());

		for (int i = 0; i < SECTIONS / TICKS + 1; i++) {
			this.next = (this.next + 1) % SECTIONS;
			this.look(level, middleX + this.next % WIDTH - RANGE, middleY + this.next / WIDTH % WIDTH - RANGE, middleZ + this.next / WIDTH / WIDTH - RANGE);
		}

		if (this.next < SECTIONS / TICKS + 1) {
			this.sections.keySet().removeIf(section -> Math.abs(SectionPos.x(section) - middleX) > RANGE || Math.abs(SectionPos.y(section) - middleY) > RANGE
					|| Math.abs(SectionPos.z(section) - middleZ) > RANGE);
		}
	}

	/** A block changed, so new ores shine at once. */
	void changed(ClientLevel level, BlockPos pos, BlockState state) {
		if (this.level != level) {
			return;
		}

		long section = SectionPos.asLong(pos);

		if (state.getBlock() instanceof OreBlock) {
			this.sections.computeIfAbsent(section, key -> new LongOpenHashSet()).add(pos.asLong());
		} else {
			LongSet ores = this.sections.get(section);

			if (ores != null) {
				ores.remove(pos.asLong());
			}
		}
	}

	private void look(ClientLevel level, int x, int y, int z) {
		long key = SectionPos.asLong(x, y, z);
		LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
		int index = level.getSectionIndexFromSectionY(y);
		LevelChunkSection section = chunk == null || index < 0 || index >= chunk.getSectionsCount() ? null : chunk.getSection(index);

		if (section == null || section.hasOnlyAir() || !section.maybeHas(IS_ORE)) {
			this.sections.remove(key);
			return;
		}

		LongSet ores = new LongOpenHashSet();

		for (int i = 0; i < 4096; i++) {
			if (IS_ORE.test(section.getBlockState(i & 15, i >> 8, i >> 4 & 15))) {
				ores.add(BlockPos.asLong((x << 4) + (i & 15), (y << 4) + (i >> 8), (z << 4) + (i >> 4 & 15)));
			}
		}

		this.sections.put(key, ores);
	}
}
