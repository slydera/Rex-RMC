package io.github.slydera.rex.client.smith;

import java.util.List;

import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.smith.PickaxeRecipe;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/**
 * Where a material is in the mine.
 *
 * @param place  the layers
 * @param chance how rare it is there, or null for the rock of a layer
 */
record Whereabouts(Component place, @Nullable Component chance) {
	static Whereabouts of(PickaxeRecipe.Material material) {
		MineWorld world = MineWorld.NATURA;
		Ore ore = Ores.of(material.items().getFirst());

		if (ore != null) {
			Component place = ore.layers().isEmpty() ? Component.translatable("gui.rex.smith.where.caves") : layers(world, ore.layers());
			return new Whereabouts(place, Ores.chance(ore, RexSettings.shown()));
		}

		List<Integer> layers = material.items().stream().map(item -> world.blueprint().layerOf(Block.byItem(item).defaultBlockState())).filter(layer -> layer >= 0).toList();
		return new Whereabouts(layers.isEmpty() ? Component.empty() : Component.translatable("gui.rex.smith.where.rock", world.layerName(layers.getFirst())), null);
	}

	private static Component layers(MineWorld world, List<Integer> layers) {
		Component first = world.layerName(layers.getFirst());
		Component last = world.layerName(layers.getLast());
		int count = layers.size();
		boolean inARow = layers.getLast() - layers.getFirst() == count - 1;

		if (count == 1) {
			return Component.translatable("gui.rex.smith.where.layer", first);
		} else if (count == 2) {
			return Component.translatable("gui.rex.smith.where.layers", first, last);
		}

		return Component.translatable(inARow ? "gui.rex.smith.where.range" : "gui.rex.smith.where.many", first, last, count);
	}

	/** In one line. */
	Component line() {
		return this.chance == null ? this.place : Component.translatable("gui.rex.smith.where.both", this.place, this.chance);
	}
}
