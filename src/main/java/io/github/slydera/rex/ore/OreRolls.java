package io.github.slydera.rex.ore;

import java.security.SecureRandom;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import io.github.slydera.rex.AbilityManager;
import io.github.slydera.rex.BlockMiner;
import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.PrismConfig;
import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.mine.EndlessRock;
import io.github.slydera.rex.mine.MineWorld;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Turns rock into ore, as REx does it: nothing is hidden in the rock beforehand. A block is rolled at the moment when a
 * player uncovers it, with the luck of whatever uncovered it, and never again.
 */
public final class OreRolls {
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
	/** Seeded with noise from the computer itself, so that neither the world's seed nor the time tell what comes next. */
	public static final RandomGenerator RANDOM = RandomGeneratorFactory.of("Xoshiro256PlusPlus").create(new SecureRandom().generateSeed(32));
	private static final Map<MineWorld, List<OreTable>> TABLES = new EnumMap<>(MineWorld.class);
	private static final Map<MineWorld, Map<Cave, OreTable>> CAVE_TABLES = new EnumMap<>(MineWorld.class);

	private OreRolls() {
	}

	/** Must come before the abilities, as they mine on in the same event. */
	public static void init() {
		OreDroughts.init();
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			MineWorld world = MineWorld.of(level);

			if (world != null && player instanceof ServerPlayer serverPlayer) {
				OreFinds.onMined(serverPlayer, pos, state);
				double luck = luck(serverPlayer);

				for (Direction direction : Direction.values()) {
					roll(serverPlayer, world, pos.relative(direction), pos, luck);
				}
			}
		});
	}

	public static List<OreTable> tables(MineWorld world) {
		return TABLES.computeIfAbsent(world, OreTable::of);
	}

	public static OreTable table(MineWorld world, Cave cave) {
		return CAVE_TABLES.computeIfAbsent(world, w -> new HashMap<>()).computeIfAbsent(cave, c -> OreTable.of(world, c));
	}

	/** The luck of the block that is just being mined. */
	public static double luck(ServerPlayer player) {
		return BlockMiner.isMining() ? BlockMiner.miningLuck() : AbilityManager.holdsPickaxe(player) ? PrismConfig.PICKAXE_LUCK : 1.0;
	}

	/** For abilities, which also reach blocks that nobody has seen yet. */
	public static void beforeMining(ServerPlayer player, BlockPos pos, double luck) {
		MineWorld world = MineWorld.of(player.level());

		if (world != null) {
			roll(player, world, pos, null, luck);
		}
	}

	/** Rolls the block if it is rock that nobody could see, apart from the side that was mined just now. */
	private static void roll(ServerPlayer player, MineWorld world, BlockPos pos, @Nullable BlockPos mined, double luck) {
		ServerLevel level = player.level();

		if (!world.blueprint().inMine(pos) || level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) {
			return;
		}

		OreTable table = tableOf(world, level.getBlockState(pos));

		if (table == null || !isHidden(level, pos, mined)) {
			return;
		}

		OreTable.Entry entry = table.roll(luck, OreDroughts.get(player), RANDOM.nextDouble());

		if (entry != null) {
			level.setBlock(pos, table.state(entry.ore(), pos), QUIETLY);
			OreFinds.add(level, pos, entry, table.cave);

			// An ability mines it right away, and then the chat has more to say
			if (OreFinds.isRare(entry.ore()) && (mined != null || entry.ore().tier() == OreTier.MASTER)) {
				OreFinds.chime(player);
			}
		}
	}

	/** The rock itself tells which ores can be in it. Null if this isn't rock. */
	private static @Nullable OreTable tableOf(MineWorld world, BlockState state) {
		int layer = world.blueprint().layerOf(state);

		if (layer >= 0) {
			return tables(world).get(layer);
		}

		Cave cave = Caves.of(state);
		return cave == null ? null : table(world, cave);
	}

	/** Puts the ore there, as if it had been found. */
	public static void reveal(ServerPlayer finder, BlockPos pos, Ore ore, int layer) {
		finder.level().setBlock(pos, ore.state(layer), QUIETLY);
		OreFinds.add(finder.level(), pos, new OreTable.Entry(ore, ore.rarity()), null);

		if (OreFinds.isRare(ore)) {
			OreFinds.chime(finder);
		}
	}

	/** Whether nobody could see this block, apart from the side that was mined just now. */
	public static boolean isHidden(ServerLevel level, BlockPos pos, @Nullable BlockPos mined) {
		for (Direction direction : Direction.values()) {
			BlockPos side = pos.relative(direction);

			if (!side.equals(mined) && EndlessRock.isOpen(level, side)) {
				return false;
			}
		}

		return true;
	}

	/** Only for this player. */
	public static void play(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.PLAYERS,
				player.getX(), player.getY(), player.getZ(), volume, pitch, player.getRandom().nextLong()));
	}
}
