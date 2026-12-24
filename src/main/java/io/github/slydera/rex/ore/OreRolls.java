package io.github.slydera.rex.ore;

import java.security.SecureRandom;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import io.github.slydera.rex.AbilityManager;
import io.github.slydera.rex.BlockMiner;
import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.PrismConfig;
import io.github.slydera.rex.mine.EndlessRock;
import io.github.slydera.rex.mine.MineWorld;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/**
 * Turns rock into ore, as REx does it: nothing is hidden in the rock beforehand. A block is rolled at the moment when a
 * player uncovers it, with the luck of whatever uncovered it, and never again.
 */
public final class OreRolls {
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
	/** Seeded with noise from the computer itself, so that neither the world's seed nor the time tell what comes next. */
	private static final RandomGenerator RANDOM = RandomGeneratorFactory.of("Xoshiro256PlusPlus").create(new SecureRandom().generateSeed(32));
	private static final Map<MineWorld, List<OreTable>> TABLES = new EnumMap<>(MineWorld.class);

	private OreRolls() {
	}

	/** Must come before the abilities, as they mine on in the same event. */
	public static void init() {
		OreDroughts.init();
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			MineWorld world = MineWorld.of(level);

			if (world != null && player instanceof ServerPlayer serverPlayer) {
				double luck = BlockMiner.isMining() ? BlockMiner.miningLuck() : AbilityManager.holdsPickaxe(serverPlayer) ? PrismConfig.PICKAXE_LUCK : 1.0;

				for (Direction direction : Direction.values()) {
					roll(serverPlayer, world, pos.relative(direction), pos, luck);
				}
			}
		});
	}

	public static List<OreTable> tables(MineWorld world) {
		return TABLES.computeIfAbsent(world, OreTable::of);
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

		int layer = world.blueprint().layerOf(level.getBlockState(pos));

		if (layer < 0 || !isHidden(level, pos, mined)) {
			return;
		}

		Ore ore = tables(world).get(layer).roll(luck, OreDroughts.get(player), RANDOM.nextDouble());

		if (ore != null) {
			reveal(player, pos, ore, layer);
		}
	}

	/** Puts the ore there, and tells of it if it is a rare one. */
	public static void reveal(ServerPlayer finder, BlockPos pos, Ore ore, int layer) {
		finder.level().setBlock(pos, ore.state(layer), QUIETLY);
		announce(finder, ore);
	}

	private static boolean isHidden(ServerLevel level, BlockPos pos, @Nullable BlockPos mined) {
		for (Direction direction : Direction.values()) {
			BlockPos side = pos.relative(direction);

			if (!side.equals(mined) && EndlessRock.isOpen(level, side)) {
				return false;
			}
		}

		return true;
	}

	/**
	 * A Master ore only chimes, as the Prism of Chaos finds several a minute. A Surreal one also tells the finder in the
	 * chat, and a Mythic one everybody in the mine.
	 */
	private static void announce(ServerPlayer finder, Ore ore) {
		if (ore.tier().compareTo(OreTier.MASTER) < 0) {
			return;
		}

		for (ServerPlayer player : ore.tier().compareTo(OreTier.MYTHIC) >= 0 ? finder.level().players() : List.of(finder)) {
			if (ore.tier() != OreTier.MASTER) {
				Component name = ore.block().getName().withColor(ore.tier().rgb);
				Component chance = Ores.chance(ore.rarity());
				player.sendSystemMessage(player == finder ? Component.translatable("message.rex.ore.found", name, chance)
						: Component.translatable("message.rex.ore.found_by", finder.getDisplayName(), name, chance));
			}

			sound(player, ore.tier());
		}
	}

	private static void sound(ServerPlayer player, OreTier tier) {
		SoundEvent sound = switch (tier) {
			case MASTER -> SoundEvents.AMETHYST_BLOCK_CHIME;
			case SURREAL -> SoundEvents.TOTEM_USE;
			default -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
		};
		player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.PLAYERS,
				player.getX(), player.getY(), player.getZ(), tier == OreTier.SURREAL ? 0.5F : 0.8F, 1.0F, player.getRandom().nextLong()));
	}
}
