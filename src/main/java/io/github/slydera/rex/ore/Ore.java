package io.github.slydera.rex.ore;

import java.util.List;

import io.github.slydera.rex.OreTier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * An ore of the mines.
 *
 * @param rarity    the chance that a block of rock is this ore is 1 in this, as on the REx wiki
 * @param layers    where it can be found, counted from 0. Some are also in caves, see {@code caves.json}
 * @param block     its block, one of ours or one of Minecraft's
 * @param darkBlock what it looks like in dark rock
 * @param cave      the only type of cave that has it, for an ore that is in no layer
 */
public record Ore(String id, String name, OreTier tier, int rarity, List<Integer> layers, Block block, Block darkBlock, @Nullable String cave) {
	private static final List<Integer> DARK_LAYERS = List.of(1, 4, 6, 7, 8);

	public BlockState state(int layer) {
		return (DARK_LAYERS.contains(layer) ? this.darkBlock : this.block).defaultBlockState();
	}

	public boolean isVanilla() {
		return !(this.block instanceof OreBlock);
	}
}
