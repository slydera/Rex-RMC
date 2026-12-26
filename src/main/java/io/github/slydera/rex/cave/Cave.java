package io.github.slydera.rex.cave;

import java.util.Map;

import io.github.slydera.rex.ore.Ore;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A special type of cave.
 *
 * @param rarity one cave in this many is of this type, as on the REx wiki
 * @param rgb    the colour of its name
 * @param rock   what its walls are made of
 * @param ores   the ids of the ores in it, and that 1 in this many blocks of its walls is one
 * @param others if not 0, the ores of the world's layers are in it too, this many times as rare as there
 */
public record Cave(String id, String name, int rarity, int rgb, Block rock, Map<String, Integer> ores, double others) {
	public MutableComponent displayName() {
		return Component.translatable("cave.rex." + this.id);
	}

	/** Its rock, for this place. */
	public BlockState rockAt(BlockPos pos) {
		return CaveRock.at(this.rock.defaultBlockState(), pos);
	}

	/** What an ore looks like in it, at this place. */
	public BlockState oreAt(Ore ore, BlockPos pos) {
		BlockState state = CaveOre.state(ore, this, pos);
		return state == null ? ore.block().defaultBlockState() : state;
	}
}
