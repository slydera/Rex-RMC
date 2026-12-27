package io.github.slydera.rex.client.ore;

import java.util.List;

import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.RexSettings;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Where something is in the mine.
 *
 * @param place  the layers, or the cave of what is in no layer
 * @param chance how rare it is there, or null for rock
 */
public record Whereabouts(Component place, @Nullable Component chance) {
	private static final MineWorld WORLD = MineWorld.NATURA;

	/** Null for what the mines don't have. */
	public static @Nullable Whereabouts of(Item item) {
		Ore ore = Ores.of(item);
		List<Integer> layers = layers(item);

		if (ore != null) {
			return new Whereabouts(layers.isEmpty() ? Component.translatable("cave.rex." + ore.cave()) : names(layers), Ores.chance(ore, RexSettings.shown()));
		} else if (!layers.isEmpty()) {
			return new Whereabouts(names(layers), null);
		}

		Cave cave = Caves.of(state(item));
		return cave == null ? null : new Whereabouts(cave.displayName(), null);
	}

	/** The layers that an ore or a rock is in, from the top and counted from 0. None for what is only in caves, or nowhere. */
	public static List<Integer> layers(Item item) {
		Ore ore = Ores.of(item);

		if (ore != null) {
			return ore.layers();
		}

		int layer = WORLD.blueprint().layerOf(state(item));
		return layer < 0 ? List.of() : List.of(layer);
	}

	private static BlockState state(Item item) {
		// The only rock of a layer that drops something else
		return Block.byItem(item == Items.COBBLESTONE ? Items.STONE : item).defaultBlockState();
	}

	private static Component names(List<Integer> layers) {
		Component first = WORLD.layerName(layers.getFirst());
		Component last = WORLD.layerName(layers.getLast());
		int count = layers.size();
		boolean inARow = layers.getLast() - layers.getFirst() == count - 1;

		if (count == 1) {
			return Component.translatable("gui.rex.where.layer", first);
		} else if (count == 2) {
			return Component.translatable("gui.rex.where.layers", first, last);
		}

		return Component.translatable(inARow ? "gui.rex.where.range" : "gui.rex.where.many", first, last, count);
	}

	/** In one line, with what it is there. */
	public Component line() {
		return this.chance == null ? Component.translatable("gui.rex.where.rock", this.place) : Component.translatable("gui.rex.where.both", this.place, this.chance);
	}
}
