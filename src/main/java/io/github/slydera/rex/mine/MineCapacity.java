package io.github.slydera.rex.mine;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.slydera.rex.AbilityManager;
import io.github.slydera.rex.cave.CaveBuilder;
import io.github.slydera.rex.ore.OreFinds;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

/**
 * Each block that anybody mines fills up the mine's capacity. When it is full, everybody in the mine goes back to the spawn
 * and the mine is made new, so that the tunnels never become so many that the game slows down.
 */
public final class MineCapacity {
	/** How long one tick may work on a reset. The rest waits for the next one, so that the game runs on. */
	private static final long RESET_NANOS = 25_000_000L;
	private static final int STATUS_INTERVAL = 5;
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS
			| Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS | Block.UPDATE_SKIP_ON_PLACE;

	/** The blueprint of one chunk. A section that is missing there is empty. */
	private record ChunkBlueprint(ServerLevel level, int x, int z, Map<Integer, short[]> sections) {
	}

	private static final Map<ServerPlayer, MinePayloads.Status> SENT = new HashMap<>();
	private static final Set<MineWorld> RESET_DUE = EnumSet.noneOf(MineWorld.class);
	private static boolean refilling;
	private static @Nullable ChunkBlueprint current;

	private MineCapacity() {
	}

	static void init() {
		PayloadTypeRegistry.clientboundPlay().register(MinePayloads.Status.TYPE, MinePayloads.Status.CODEC);
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			MineWorld world = MineWorld.of(level);

			if (world != null && level instanceof ServerLevel serverLevel && !player.isCreative() && world.blueprint().inMine(pos)) {
				MineState mine = MineState.of(serverLevel, world);
				mine.setMined(mine.mined() + 1);
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(MineCapacity::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			SENT.clear();
			RESET_DUE.clear();
			current = null;
		});
	}

	/** From 0 to 1. */
	public static double filled(ServerLevel level, MineWorld world) {
		int capacity = capacity(level);
		return capacity == 0 ? 0.0 : Math.min(1.0, (double) MineState.of(level, world).mined() / capacity);
	}

	/** How many blocks can be mined until the mine resets, or 0 if it never does by itself. */
	private static int capacity(ServerLevel level) {
		return RexSettings.of(level.getServer()).whole(Settings.CAPACITY);
	}

	/** Makes the mine new at the end of this tick, however full it is. */
	public static void reset(MineWorld world) {
		RESET_DUE.add(world);
	}

	public static boolean isResetting(Level level) {
		MineWorld world = MineWorld.of(level);
		return world != null && level instanceof ServerLevel serverLevel && MineState.of(serverLevel, world).resetting();
	}

	/** As if this share of the capacity was mined. At 1, the mine resets at the end of this tick. */
	public static void setFilled(ServerLevel level, MineWorld world, double share) {
		MineState.of(level, world).setMined((int) Math.ceil(capacity(level) * share));
	}

	/** Every block that changes in a mine world comes through here. */
	public static void onBlockChanged(ServerLevel level, BlockPos pos) {
		if (refilling) {
			return;
		}

		MineWorld world = MineWorld.of(level);

		if (world != null && belongsToMine(world.blueprint(), pos)) {
			MineState.of(level, world).addChanged(SectionPos.asLong(pos));
		}
	}

	/** Where a reset puts the blueprint's blocks back: what players can dig, and the bedrock around the endless rock. */
	private static boolean belongsToMine(WorldBlueprint blueprint, BlockPos pos) {
		return blueprint.inMine(pos) || pos.getY() >= blueprint.rockBottom() && pos.getY() <= blueprint.rockTop();
	}

	private static void tick(MinecraftServer server) {
		for (MineWorld world : MineWorld.values()) {
			ServerLevel level = server.getLevel(world.level);

			if (level == null) {
				continue;
			}

			MineState state = MineState.of(level, world);

			int capacity = capacity(level);
			boolean isDue = RESET_DUE.remove(world) || capacity > 0 && state.mined() >= capacity;

			boolean isStarting = !state.resetting() && isDue;

			if (isStarting) {
				state.startReset();
				CaveBuilder.stop(level);
				OreFinds.clear(level);
			}

			if (state.resetting()) {
				clear(level, world);

				if (isStarting) {
					// Only now that everybody is where they stay, or they would hear it from far away
					level.players().forEach(MineTravel::announceReset);
				}

				refill(level, world, state);
			} else {
				EndlessRock.tick(level, world);
			}
		}

		if (server.getTickCount() % STATUS_INTERVAL == 0) {
			sendStatus(server);
		}
	}

	/** Gets everything out of the way of the new rock. */
	private static void clear(ServerLevel level, MineWorld world) {
		for (ServerPlayer player : List.copyOf(level.players())) {
			if (!player.isSpectator() && world.blueprint().inMine(player.blockPosition())) {
				AbilityManager.endAll(player);
				MineTravel.toSpawn(player);
			}
		}

		List<Entity> left = new ArrayList<>();
		level.getAllEntities().forEach(entity -> {
			if (!(entity instanceof ServerPlayer) && world.blueprint().inMine(entity.blockPosition())) {
				left.add(entity);
			}
		});
		left.forEach(Entity::discard);
	}

	private static void refill(ServerLevel level, MineWorld world, MineState state) {
		long end = System.nanoTime() + RESET_NANOS;
		refilling = true;

		try {
			while (!state.changed().isEmpty() && System.nanoTime() < end) {
				long section = next(state, level);
				refill(level, world.blueprint(), SectionPos.of(section));
				state.removeChanged(section);
			}
		} finally {
			refilling = false;
		}

		if (state.changed().isEmpty()) {
			current = null;
			state.finishReset();
		}
	}

	/** Chunk by chunk, as unpacking their blueprints takes the longest. */
	private static long next(MineState state, ServerLevel level) {
		if (current != null && current.level() == level) {
			for (int y = level.getMinSectionY(); y <= level.getMaxSectionY(); y++) {
				long section = SectionPos.asLong(current.x(), y, current.z());

				if (state.changed().contains(section)) {
					return section;
				}
			}
		}

		return state.changed().iterator().nextLong();
	}

	private static void refill(ServerLevel level, WorldBlueprint blueprint, SectionPos sectionPos) {
		if (current == null || current.level() != level || current.x() != sectionPos.x() || current.z() != sectionPos.z()) {
			Map<Integer, short[]> sections = new HashMap<>();
			blueprint.read(sectionPos.x(), sectionPos.z(), (y, blocks) -> sections.put(y, blocks.clone()));
			current = new ChunkBlueprint(level, sectionPos.x(), sectionPos.z(), sections);
		}

		LevelChunk chunk = level.getChunk(sectionPos.x(), sectionPos.z());
		LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sectionPos.y()));
		short @Nullable [] blocks = current.sections().get(sectionPos.y());
		boolean emptyChunk = current.sections().isEmpty();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int i = 0; i < 4096; i++) {
			int x = i & 15;
			int y = i >> 8;
			int z = i >> 4 & 15;
			pos.set(sectionPos.minBlockX() + x, sectionPos.minBlockY() + y, sectionPos.minBlockZ() + z);

			if (!belongsToMine(blueprint, pos)) {
				continue;
			}

			BlockState before = section.getBlockState(x, y, z);
			BlockState after = blueprint.generated(blocks == null ? 0 : Short.toUnsignedInt(blocks[i]), pos.getY(), emptyChunk);

			if (before == after) {
				continue;
			}

			if (before.isAir() && after.isAir()) {
				// Nobody can see it, and the level would ignore it in a section that has only air
				section.setBlockState(x, y, z, after);
				chunk.markUnsaved();
			} else {
				level.setBlock(pos, after, QUIETLY);
			}
		}
	}

	/** Tells players in mine worlds how full the mine is, whenever that changes. */
	private static void sendStatus(MinecraftServer server) {
		SENT.keySet().removeIf(player -> player.hasDisconnected() || player.isRemoved() || MineWorld.of(player.level()) == null);

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			MineWorld world = MineWorld.of(player.level());

			if (world != null && ServerPlayNetworking.canSend(player, MinePayloads.Status.TYPE)) {
				MineState state = MineState.of(player.level(), world);
				int permille = (int) (1000.0 * filled(player.level(), world));
				MinePayloads.Status status = new MinePayloads.Status(world.id, permille, state.resetting());

				if (!status.equals(SENT.put(player, status))) {
					ServerPlayNetworking.send(player, status);
				}
			}
		}
	}
}
