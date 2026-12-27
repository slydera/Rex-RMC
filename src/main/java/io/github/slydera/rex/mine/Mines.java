package io.github.slydera.rex.mine;

import io.github.slydera.rex.RexMod;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.storage.LevelResource;

/** Sets up the mine worlds. */
public final class Mines {
	private Mines() {
	}

	/** Must come before everything else that listens to mined blocks, as it says which ones may be mined at all. */
	public static void init() {
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, RexMod.id("blueprint"), BlueprintChunkGenerator.CODEC);
		MineBlocks.init();
		MineProtection.init();
		MineCapacity.init();
		MineAccess.init();
		MineTravel.init();
		MineRooms.init();
		IslandMovement.init();
		MineCommand.init();
		ServerLifecycleEvents.SERVER_STARTING.register(server -> MineSaves.updateAll(server.getWorldPath(LevelResource.ROOT)));
	}
}
