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
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Each block that anybody mines fills up the mine's capacity. When it is full, everybody in the mine goes back to the spawn
 * and the mine is made new, so that the tunnels never become so many that the game slows down. Operators can have the island
 * around it put back in the same way.
 */
public final class MineCapacity {
	/** How long one tick may work on a reset. The rest waits for the next one, so that the game runs on. */
	private static final long RESET_NANOS = 25_000_000L;
	private static final int STATUS_INTERVAL = 5;
	/** How far around the spawn it is repaired. */
	private static final int ARRIVAL = 2;
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS
			| Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS | Block.UPDATE_SKIP_ON_PLACE;

	/** The blueprint of one chunk. A section that is missing there is empty. */
	private record ChunkBlueprint(ServerLevel level, int x, int z, Map<Integer, short[]> sections) {
	}

	private static final Map<ServerPlayer, MinePayloads.Status> SENT = new HashMap<>();
	private static final Set<MineWorld> RESET_DUE = EnumSet.noneOf(MineWorld.class);
	private static final Set<MineWorld> RESTORE_DUE = EnumSet.noneOf(MineWorld.class);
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
			RESTORE_DUE.clear();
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

	/** The same for the whole world: puts back every block of the island and takes away what is not from there. */
	public static void restore(MineWorld world) {
		RESTORE_DUE.add(world);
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

		if (world != null) {
			MineState.of(level, world).addChanged(SectionPos.asLong(pos), belongsToMine(world.blueprint(), pos));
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
			boolean isRestoreDue = RESTORE_DUE.remove(world);
			boolean isDue = RESET_DUE.remove(world) || isRestoreDue || capacity > 0 && state.mined() >= capacity;

			boolean isStarting = !state.resetting() && isDue;

			if (isStarting) {
				state.startReset();
				CaveBuilder.stop(level);
				OreFinds.clear(level);
			}

			if (isRestoreDue) {
				state.startRestore(world.blueprint().chunks());
			}

			if (state.resetting()) {
				clear(level, world, state.restoring());

				if (isStarting) {
					// Only now that everybody is where they stay, or they would hear it from far away
					level.players().forEach(player -> MineTravel.announceReset(player, state.restoring()));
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

	/** Gets everything out of the way of the new blocks. */
	private static void clear(ServerLevel level, MineWorld world, boolean everywhere) {
		for (ServerPlayer player : List.copyOf(level.players())) {
			// On the island they can stay and watch, unless a block comes back where they are
			boolean isInTheWay = world.blueprint().inMine(player.blockPosition()) || everywhere && !level.noBlockCollision(player, player.getBoundingBox());

			if (!player.isSpectator() && isInTheWay) {
				AbilityManager.endAll(player);

				if (world.blueprint().inMine(player.blockPosition())) {
					MineRooms.remember(player, world);
				}

				MineTravel.toSpawn(player);
			}
		}

		List<Entity> left = new ArrayList<>();
		level.getAllEntities().forEach(entity -> {
			boolean isDebris = entity instanceof ItemEntity || entity instanceof PrimedTnt || entity instanceof FallingBlockEntity;

			if (!(entity instanceof ServerPlayer) && (world.blueprint().inMine(entity.blockPosition()) || everywhere && isDebris)) {
				left.add(entity);
			}
		});
		left.forEach(Entity::discard);
	}

	private static void refill(ServerLevel level, MineWorld world, MineState state) {
		long end = System.nanoTime() + RESET_NANOS;
		refilling = true;

		try {
			while (!state.isRefilled() && System.nanoTime() < end) {
				if (!state.changed().isEmpty()) {
					long section = next(state, level);
					refill(level, world.blueprint(), state, SectionPos.of(section));
					state.remove(state.changed(), section);
				} else if (!state.unchecked().isEmpty()) {
					long chunk = state.unchecked().iterator().nextLong();
					check(level, world.blueprint(), state, ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
					state.remove(state.unchecked(), chunk);
				} else {
					long chunk = state.unconnected().iterator().nextLong();
					connect(level, world.blueprint(), ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
					state.remove(state.unconnected(), chunk);
				}
			}
		} finally {
			refilling = false;
		}

		if (state.isRefilled()) {
			current = null;
			state.finishReset();
			MineRooms.onceReset(world);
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

	private static Map<Integer, short[]> unpack(ServerLevel level, WorldBlueprint blueprint, int chunkX, int chunkZ) {
		if (current == null || current.level() != level || current.x() != chunkX || current.z() != chunkZ) {
			Map<Integer, short[]> sections = new HashMap<>();
			blueprint.read(chunkX, chunkZ, (y, blocks) -> sections.put(y, blocks.clone()));
			current = new ChunkBlueprint(level, chunkX, chunkZ, sections);
		}

		return current.sections();
	}

	/** Has the sections of a chunk refilled that are not only mine. What changed in the mine is known. */
	private static void check(ServerLevel level, WorldBlueprint blueprint, MineState state, int chunkX, int chunkZ) {
		for (int y : unpack(level, blueprint, chunkX, chunkZ).keySet()) {
			if (SectionPos.sectionToBlockCoord(y, 15) > blueprint.rockTop()) {
				state.add(state.changed(), SectionPos.asLong(chunkX, y, chunkZ));
			}
		}
	}

	private static void refill(ServerLevel level, WorldBlueprint blueprint, MineState state, SectionPos sectionPos) {
		Map<Integer, short[]> sections = unpack(level, blueprint, sectionPos.x(), sectionPos.z());
		LevelChunk chunk = level.getChunk(sectionPos.x(), sectionPos.z());
		LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sectionPos.y()));
		short @Nullable [] blocks = sections.get(sectionPos.y());
		boolean emptyChunk = sections.isEmpty();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		if (state.restoring()) {
			// Water that was about to flow into a hole has none anymore
			BoundingBox box = BoundingBox.fromCorners(sectionPos.origin(), sectionPos.origin().offset(15, 15, 15));
			level.getFluidTicks().clearArea(box);
			level.getBlockTicks().clearArea(box);
		}

		for (int i = 0; i < 4096; i++) {
			int x = i & 15;
			int y = i >> 8;
			int z = i >> 4 & 15;
			pos.set(sectionPos.minBlockX() + x, sectionPos.minBlockY() + y, sectionPos.minBlockZ() + z);

			if (!state.restoring() && !belongsToMine(blueprint, pos)) {
				continue;
			}

			BlockState before = section.getBlockState(x, y, z);
			BlockState after = blueprint.generated(blocks == null ? 0 : Short.toUnsignedInt(blocks[i]), pos.getY(), emptyChunk);

			if (BlueprintChunkGenerator.connects(after)) {
				state.add(state.unconnected(), chunk.getPos().pack());

				if (before.is(after.getBlock())) {
					continue;
				}
			}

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

	/**
	 * Connects fences, walls, panes and stairs again, in the same way as {@link BlueprintChunkGenerator} does in a new world:
	 * starting from the blueprint, as how a wall looks also depends on whether the one above it is already connected.
	 */
	private static void connect(ServerLevel level, WorldBlueprint blueprint, int chunkX, int chunkZ) {
		LevelChunk chunk = level.getChunk(chunkX, chunkZ);
		Map<BlockPos, BlockState> before = new HashMap<>();
		unpack(level, blueprint, chunkX, chunkZ).forEach((sectionY, blocks) -> {
			for (int i = 0; i < blocks.length; i++) {
				BlockState state = blueprint.state(Short.toUnsignedInt(blocks[i]));

				if (BlueprintChunkGenerator.connects(state)) {
					BlockPos pos = chunk.getPos().getBlockAt(i & 15, SectionPos.sectionToBlockCoord(sectionY, i >> 8), i >> 4 & 15);
					before.put(pos, chunk.getBlockState(pos));
					chunk.setBlockState(pos, state, Block.UPDATE_NONE);
				}
			}
		});
		BlueprintChunkGenerator.connect(level, chunk);
		before.forEach((pos, state) -> {
			if (chunk.getBlockState(pos) != state) {
				level.getChunkSource().blockChanged(pos);
			}
		});
	}

	/** Gives whoever arrives ground to stand on and room, if somebody has blown up or built over the spawn. */
	static void repairArrival(ServerLevel level, MineWorld world) {
		AABB room = EntityTypes.PLAYER.getDimensions().makeBoundingBox(world.spawn);

		if (level.noBlockCollision(null, room) && !level.containsAnyLiquid(room) && !level.noBlockCollision(null, room.move(0.0, -0.5, 0.0))) {
			return;
		}

		BlockPos feet = BlockPos.containing(world.spawn);

		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-ARRIVAL, -1, -ARRIVAL), feet.offset(ARRIVAL, 3, ARRIVAL))) {
			SectionPos section = SectionPos.of(pos);
			short @Nullable [] blocks = unpack(level, world.blueprint(), section.x(), section.z()).get(section.y());
			int index = (pos.getY() & 15) << 8 | (pos.getZ() & 15) << 4 | pos.getX() & 15;
			level.setBlock(pos, world.blueprint().state(blocks == null ? 0 : Short.toUnsignedInt(blocks[index])), QUIETLY);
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
				MinePayloads.Status status = new MinePayloads.Status(world.id, permille, state.resetting(), MineRooms.canGoBack(player, world));

				if (!status.equals(SENT.put(player, status))) {
					ServerPlayNetworking.send(player, status);
				}
			}
		}
	}
}
