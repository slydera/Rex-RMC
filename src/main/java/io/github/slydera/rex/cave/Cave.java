package io.github.slydera.rex.cave;

import java.util.Map;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.Block;

/**
 * A special type of cave.
 *
 * @param rarity one cave in this many is of this type, as on the REx wiki
 * @param rgb    the colour of its name
 * @param rock   what its walls are made of
 * @param dark   whether the rock is dark, for Minecraft's ores
 * @param ores   the ids of the ores in it, and that 1 in this many blocks of its walls is one
 * @param others if not 0, the ores of the world's layers are in it too, this many times as rare as there
 */
public record Cave(String id, String name, int rarity, int rgb, Block rock, boolean dark, Map<String, Integer> ores, double others) {
	public MutableComponent displayName() {
		return Component.translatable("cave.rex." + this.id);
	}
}
