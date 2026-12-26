package io.github.slydera.rex.cave;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.mine.EndlessRock;
import io.github.slydera.rex.mine.MineCapacity;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.mine.WorldBlueprint;
import io.github.slydera.rex.ore.OreDroughts;
import io.github.slydera.rex.ore.OreRolls;
import io.github.slydera.rex.ore.OreTable;
import io.github.slydera.rex.ore.Ores;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Hollows out caves in the rock of the mines, over several ticks so that the game doesn't stop. First the walls are made and
 * rolled for ores, while nobody can see them, and then the cave opens from the mined block onwards.
 */
public final class CaveBuilder {
	private static final long TICK_NANOS = 6_000_000L;
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
	/** The walls are at least one block thick. This share of the blocks behind them belongs to the cave too. */
	private static final double BACKING = 0.6;
	/** How much smaller than planned a cave may turn out when there is little room. */
	private static final double LEAST = 0.6;
	/** So much rock stays between caves and the bedrock, or the scenery at the surface. */
	private static final int MARGIN = 4;
	private static final int SURFACE_MARGIN = 8;
	/** Who else is told of a cave, in blocks. */
	private static final double NEAR = 48.0;
	/** Everybody in the mine hears of caves that are rarer than this. */
	private static final int FAMOUS = 100;

	private static final Map<ServerLevel, Build> BUILDING = new HashMap<>();

	private CaveBuilder() {
	}

	static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> BUILDING.values().removeIf(build -> build.work(System.nanoTime() + TICK_NANOS, false)));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			BUILDING.values().forEach(build -> build.work(Long.MAX_VALUE, true));
			BUILDING.clear();
		});
	}

	public static boolean isBuilding(Level level) {
		return BUILDING.containsKey(level);
	}

	/** Leaves the cave that is being made as it is, for a reset, which makes everything new that has changed so far. */
	public static void stop(Level level) {
		BUILDING.remove(level);
	}

	/**
	 * Starts to make a cave, if there is room for one. If not for one of this size, it gets smaller.
	 *
	 * @param mouth  the block where it was found
	 * @param inward where it leads from there
	 * @param cave   its type, or null for one in the layers' own rock
	 * @param luck   for the ores in its walls
	 */
	public static boolean open(ServerPlayer finder, MineWorld world, BlockPos mouth, Vec3 inward, @Nullable Cave cave, CaveShape.Size size, double luck) {
		ServerLevel level = finder.level();

		if (isBuilding(level) || MineCapacity.isResetting(level)) {
			return false;
		}

		Site site = new Site(level, world.blueprint());

		if (!site.isOpen(mouth) && !site.isRock(mouth)) {
			return false;
		}

		for (int i = size.ordinal(); i >= 0; i--) {
			CaveShape shape = new CaveShape(CaveShape.Size.values()[i], mouth.immutable(), inward, OreRolls.RANDOM);
			List<BlockPos> hollow = shape.grow(site::isOpen, site::isRock);

			if (hollow.size() >= shape.volume * LEAST) {
				BUILDING.put(level, new Build(finder, world, site, mouth.immutable(), hollow, cave, luck));
				return true;
			}
		}

		return false;
	}

	/** What a block is to a cave. */
	private enum Kind {
		ROCK, UNMADE_ROCK, AIR, CAVE_ROCK, OTHER, OUTSIDE
	}

	/** The surroundings as they are now. Remembers what it has looked at. */
	private static final class Site {
		private final ServerLevel level;
		private final WorldBlueprint blueprint;
		private final Long2ObjectOpenHashMap<Kind> kinds = new Long2ObjectOpenHashMap<>();
		private @Nullable LevelChunk chunk;

		private Site(ServerLevel level, WorldBlueprint blueprint) {
			this.level = level;
			this.blueprint = blueprint;
		}

		boolean isOpen(BlockPos pos) {
			return this.kind(pos) == Kind.AIR && this.hasRoom(pos);
		}

		boolean isRock(BlockPos pos) {
			return this.isPlainRock(pos) && this.hasRoom(pos);
		}

		boolean isPlainRock(BlockPos pos) {
			Kind kind = this.kind(pos);
			return kind == Kind.ROCK || kind == Kind.UNMADE_ROCK;
		}

		/** Far enough from the ends of the mine, and from other caves: REx doesn't let them run into each other either. */
		private boolean hasRoom(BlockPos pos) {
			if (pos.getY() < this.blueprint.rockBottom() + MARGIN || pos.getY() > Math.min(this.blueprint.rockTop() - MARGIN, this.blueprint.layerTop() - SURFACE_MARGIN)) {
				return false;
			}

			for (Direction direction : Direction.values()) {
				Kind kind = this.kind(pos.relative(direction));

				if (kind == Kind.CAVE_ROCK || kind == Kind.OUTSIDE) {
					return false;
				}
			}

			return true;
		}

		Kind kind(BlockPos pos) {
			Kind known = this.kinds.get(pos.asLong());

			if (known == null) {
				known = this.look(pos);
				this.kinds.put(pos.asLong(), known);
			}

			return known;
		}

		private Kind look(BlockPos pos) {
			if (!this.level.isInWorldBounds(pos) || !this.blueprint.inMine(pos)) {
				return Kind.OUTSIDE;
			}

			int x = pos.getX() >> 4;
			int z = pos.getZ() >> 4;

			if (this.chunk == null || this.chunk.getPos().x() != x || this.chunk.getPos().z() != z) {
				LevelChunk there = this.level.getChunkSource().getChunkNow(x, z);

				if (there == null) {
					return Kind.OUTSIDE;
				}

				this.chunk = there;
			}

			BlockState state = EndlessRock.blockAt(this.chunk, pos);
			return EndlessRock.isUnmade(state) ? Kind.UNMADE_ROCK
					: state.isAir() ? Kind.AIR
					: this.blueprint.layerOf(state) >= 0 ? Kind.ROCK
					: Caves.of(state) != null ? Kind.CAVE_ROCK : Kind.OTHER;
		}
	}

	/** A cave that is being made. */
	private static final class Build {
		private final ServerPlayer finder;
		private final ServerLevel level;
		private final MineWorld world;
		private final BlockPos mouth;
		private final @Nullable Cave cave;
		private final double luck;
		/** The places that become air, those closest to the mouth first. */
		private final List<BlockPos> hollow;
		/** Those of them where the rock must be made first. Players' games ignore new air where everything is air already. */
		private final List<BlockPos> unmade = new ArrayList<>();
		/** The blocks that one will see. */
		private final List<BlockPos> walls = new ArrayList<>();
		private final List<BlockPos> backing = new ArrayList<>();
		private final List<OreTable.Entry> finds = new ArrayList<>();
		private int step;
		private int next;

		private Build(ServerPlayer finder, MineWorld world, Site site, BlockPos mouth, List<BlockPos> hollow, @Nullable Cave cave, double luck) {
			this.finder = finder;
			this.level = finder.level();
			this.world = world;
			this.mouth = mouth;
			this.cave = cave;
			this.luck = luck;
			this.hollow = hollow;
			hollow.sort(Comparator.comparingDouble(pos -> pos.distSqr(mouth)));
			LongSet seen = new LongOpenHashSet();

			for (BlockPos pos : hollow) {
				seen.add(pos.asLong());

				if (site.kind(pos) == Kind.UNMADE_ROCK) {
					this.unmade.add(pos);
				}
			}

			around(hollow, site, seen, this.walls);

			if (cave != null) {
				around(this.walls, site, seen, this.backing);
				this.backing.removeIf(pos -> OreRolls.RANDOM.nextDouble() >= BACKING);
			}
		}

		/** Collects the rock that touches these places. */
		private static void around(List<BlockPos> places, Site site, LongSet seen, List<BlockPos> result) {
			for (BlockPos pos : places) {
				for (Direction direction : Direction.values()) {
					BlockPos side = pos.relative(direction);

					if (seen.add(side.asLong()) && site.isPlainRock(side)) {
						result.add(side);
					}
				}
			}
		}

		/**
		 * Goes on for a while.
		 *
		 * @param all don't stop before it is done
		 * @return whether it is done
		 */
		boolean work(long end, boolean all) {
			while (true) {
				List<BlockPos> places = switch (this.step) {
					case 0 -> this.unmade;
					case 1 -> this.backing;
					case 2 -> this.walls;
					default -> this.hollow;
				};

				while (this.next < places.size()) {
					this.change(places.get(this.next++));

					if (this.next % 16 == 0 && System.nanoTime() > end) {
						return false;
					}
				}

				this.next = 0;

				if (this.step == 3) {
					this.tellOfOres();
					return true;
				}

				if (++this.step == 3) {
					this.tellOfCave();

					if (!all) {
						// Players must get to know the walls before they are uncovered
						return false;
					}
				}
			}
		}

		/** Whatever somebody has changed since the cave was planned stays. */
		private void change(BlockPos pos) {
			BlockState state = EndlessRock.blockAt(this.level.getChunkAt(pos), pos);
			boolean isUnmade = EndlessRock.isUnmade(state);
			int layer = isUnmade ? this.world.blueprint().layer(pos.getY()) : this.world.blueprint().layerOf(state);

			if (layer < 0) {
				return;
			}

			switch (this.step) {
				case 0 -> {
					if (isUnmade) {
						this.set(pos, this.world.blueprint().rock(pos.getY()));
					}
				}
				case 1 -> {
					if (OreRolls.isHidden(this.level, pos, null)) {
						this.set(pos, this.cave.rock().defaultBlockState());
					}
				}
				case 2 -> {
					BlockState wall = this.cave != null ? this.cave.rock().defaultBlockState() : isUnmade ? this.world.blueprint().rock(pos.getY()) : state;

					// What somebody could see already was rolled when it was uncovered
					if (OreRolls.isHidden(this.level, pos, null)) {
						OreTable table = this.cave != null ? OreRolls.table(this.world, this.cave) : OreRolls.tables(this.world).get(layer);
						OreTable.Entry entry = table.roll(this.luck, OreDroughts.get(this.finder), OreRolls.RANDOM.nextDouble());

						if (entry != null) {
							wall = table.state(entry.ore());
							this.finds.add(entry);
						}
					}

					if (wall != state) {
						this.set(pos, wall);
					}
				}
				default -> this.set(pos, Blocks.AIR.defaultBlockState());
			}
		}

		private void set(BlockPos pos, BlockState state) {
			this.level.setBlock(pos, state, QUIETLY);
		}

		/** At the moment when it opens. */
		private void tellOfCave() {
			if (this.cave == null) {
				OreRolls.play(this.finder, SoundEvents.AMBIENT_CAVE.value(), 0.7F, 1.0F);
				return;
			}

			boolean famous = this.cave.rarity() > FAMOUS;

			for (ServerPlayer player : this.level.players()) {
				boolean mine = player == this.finder;

				if ((mine || player.distanceToSqr(Vec3.atCenterOf(this.mouth)) < NEAR * NEAR) && ServerPlayNetworking.canSend(player, CavePayloads.Opened.TYPE)) {
					ServerPlayNetworking.send(player, new CavePayloads.Opened(this.cave.id(), mine));
				}

				if (famous) {
					player.sendSystemMessage(Component.translatable("message.rex.cave.found_by", this.finder.getDisplayName(),
							this.cave.displayName().withColor(this.cave.rgb()), Ores.chance(this.cave.rarity())));
					OreRolls.play(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 0.8F);
				}
			}

			OreRolls.play(this.finder, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F, 0.6F);
			OreRolls.play(this.finder, SoundEvents.BEACON_ACTIVATE, this.cave.rarity() >= 20 ? 0.8F : 0.45F, this.cave.rarity() >= 20 ? 0.7F : 1.1F);
		}

		/** A large cave can have many Master ores. One chime is enough for them. */
		private void tellOfOres() {
			boolean chimed = false;

			for (OreTable.Entry find : this.finds) {
				if (find.ore().tier() != OreTier.MASTER || !chimed) {
					OreRolls.announce(this.finder, find, this.cave);
					chimed |= find.ore().tier() == OreTier.MASTER;
				}
			}
		}
	}
}
