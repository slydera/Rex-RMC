package io.github.slydera.rex;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.slydera.rex.mine.EndlessRock;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.OreRolls;
import io.github.slydera.rex.settings.Pickaxe;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Breaks blocks on behalf of abilities, and delivers what players mine, with luck for the pickaxe. */
public final class BlockMiner {
	private static final int BREAK_EFFECT = 2001;

	/** Which break hooks a block class overrides. Only those blocks need the vanilla calls, which can't be made quiet. */
	private record Hooks(boolean willDestroy, boolean playerDestroy) {
	}

	private static final ClassValue<Hooks> HOOKS = new ClassValue<>() {
		@Override
		protected Hooks computeValue(Class<?> type) {
			return new Hooks(
					overrides(type, "playerWillDestroy", Level.class, BlockPos.class, BlockState.class, Player.class),
					overrides(type, "playerDestroy", ServerLevel.class, ServerPlayer.class, BlockPos.class, BlockState.class, BlockEntity.class, ItemStack.class));
		}
	};

	/** A block whose loot, rolled by vanilla code in this tick, belongs to the player. */
	private record VanillaDrops(ServerPlayer player, BlockPos pos, long gameTime, double luck, boolean byPickaxe) {
	}

	private static @Nullable VanillaDrops vanillaDrops;
	private static boolean mining;
	private static double miningLuck;
	private static int breakEffects;
	private static final Map<ServerPlayer, List<ItemStack>> PENDING = new HashMap<>();

	private BlockMiner() {
	}

	static void init() {
		LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> takeVanillaDrops(context, drops));
		// Tall plants roll their loot before the block is gone, other blocks after it
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
			if (player instanceof ServerPlayer serverPlayer && !mining) {
				vanillaDrops = new VanillaDrops(serverPlayer, pos.immutable(), level.getGameTime(), Pickaxe.luck(serverPlayer, serverPlayer.getMainHandItem()), AbilityManager.holdsPickaxe(serverPlayer));
			}

			return true;
		});
		// Again, as an extra block from Chaotization may have come between. Other tools only fill the backpack:
		// they give no luck, and what does not fit drops at the block.
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (player instanceof ServerPlayer serverPlayer && !mining && !AbilityManager.holdsPickaxe(serverPlayer)) {
				vanillaDrops = new VanillaDrops(serverPlayer, pos.immutable(), level.getGameTime(), 1.0, false);
			}
		});
	}

	/** True while an ability breaks a block, so that its break events don't roll for abilities again. */
	public static boolean isMining() {
		return mining;
	}

	/** The luck of whatever is mining, with the pickaxe's own. */
	public static double miningLuck() {
		return miningLuck;
	}

	/** Whether the chunk is there right now, so that reading it can't make the server wait for world generation. */
	static boolean isReady(ServerLevel level, BlockPos pos) {
		return level.isInWorldBounds(pos) && level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
	}

	public static boolean canMine(ServerPlayer player, BlockPos pos) {
		ServerLevel level = player.level();

		if (!isReady(level, pos)) {
			return false;
		}

		BlockState state = level.getBlockState(pos);
		return !state.isAir()
				&& !(state.getBlock() instanceof LiquidBlock)
				&& !(state.getBlock() instanceof BubbleColumnBlock)
				&& !(state.getBlock() instanceof GameMasterBlock)
				&& !state.hasBlockEntity()
				&& state.getDestroySpeed(level, pos) >= 0.0F
				&& !player.isSpectator()
				&& level.mayInteract(player, pos)
				&& !player.blockActionRestricted(level, pos, player.gameMode());
	}

	/**
	 * Mines one block for the player.
	 *
	 * @param abilityLuck the ability's luck; that of the tool is added here
	 * @return whether the block was broken
	 */
	static boolean mine(ServerPlayer player, BlockPos target, ItemStack tool, double abilityLuck) {
		if (mining) {
			return false;
		}

		BlockPos pos = target.immutable();
		ServerLevel level = player.level();

		if (level.mayInteract(player, pos) && !EndlessRock.isOutside(level, player)) {
			// Abilities reach further than there is rock
			EndlessRock.prepare(level, pos);
		}

		if (!canMine(player, pos)) {
			return false;
		}

		double luck = Pickaxe.luck(player, tool) * abilityLuck;
		miningLuck = luck;
		OreRolls.beforeMining(player, pos, luck);
		BlockState state = level.getBlockState(pos);
		mining = true;

		try {
			if (!PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, null)) {
				PlayerBlockBreakEvents.CANCELED.invoker().onBlockBreakCanceled(level, player, pos, state, null);
				return false;
			}

			Block block = state.getBlock();
			Hooks hooks = HOOKS.get(block.getClass());

			if (hooks.willDestroy()) {
				expectVanillaDrops(player, pos, luck);
				state = block.playerWillDestroy(level, pos, state, player);
			} else {
				if (breakEffects++ < PrismConfig.MAX_BREAK_EFFECTS_PER_TICK) {
					level.levelEvent(null, BREAK_EFFECT, pos, Block.getId(state));
				}

				if (state.is(BlockTags.GUARDED_BY_PIGLINS)) {
					PiglinAi.angerNearbyPiglins(level, player, false);
				}

				level.gameEvent(GameEvent.BLOCK_DESTROY, pos, GameEvent.Context.of(player, state));
			}

			if (!level.removeBlock(pos, false)) {
				return false;
			}

			PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, player, pos, state, null);
			block.destroy(level, pos, state);

			if (!player.preventsBlockDrops()) {
				if (hooks.playerDestroy()) {
					expectVanillaDrops(player, pos, luck);
					block.playerDestroy(level, player, pos, state, null, tool);
				} else {
					player.awardStat(Stats.BLOCK_MINED.get(block));
					dropLoot(player, level, pos, state, tool, luck);
				}
			}

			return true;
		} finally {
			mining = false;
		}
	}

	private static void dropLoot(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, ItemStack tool, double luck) {
		if (level.getGameRules().get(GameRules.BLOCK_DROPS)) {
			for (ItemStack drop : Block.getDrops(state, level, pos, null, player, tool)) {
				collect(player, luckyDrop(level, state, drop, luck));
			}
		}

		// Ore experience appears at the player; other blocks may spawn mobs here, which belong at the block
		boolean ore = state.is(ConventionalBlockTags.ORES);
		state.spawnAfterBreak(level, ore ? player.blockPosition() : pos, tool, true);
	}

	/** Announces that vanilla code is about to roll the loot of a block that the pickaxe broke. @param luck of the pickaxe and the ability together */
	static void expectVanillaDrops(ServerPlayer player, BlockPos pos, double luck) {
		vanillaDrops = new VanillaDrops(player, pos.immutable(), player.level().getGameTime(), luck, true);
	}

	private static void takeVanillaDrops(LootContext context, List<ItemStack> drops) {
		VanillaDrops expected = vanillaDrops;

		if (expected == null || drops.isEmpty()) {
			return;
		}

		ServerLevel level = context.getLevel();
		BlockState state = context.getOptional(LootContextParams.BLOCK_STATE);
		Vec3 origin = context.getOptional(LootContextParams.ORIGIN);

		if (state == null || origin == null || context.getOptional(LootContextParams.THIS_ENTITY) != expected.player()
				|| level != expected.player().level() || level.getGameTime() != expected.gameTime()
				|| !BlockPos.containing(origin).equals(expected.pos()) || !level.getGameRules().get(GameRules.BLOCK_DROPS)) {
			return;
		}

		if (!expected.byPickaxe()) {
			Backpack backpack = Backpack.get(expected.player());
			drops.removeIf(drop -> backpack.collect(expected.player(), drop));
			return;
		}

		for (ItemStack drop : drops) {
			collect(expected.player(), luckyDrop(level, state, drop, expected.luck()));
		}

		drops.clear();
	}

	/** In the mines luck helps to find ores instead, and one block is one ore. */
	private static ItemStack luckyDrop(ServerLevel level, BlockState state, ItemStack drop, double luck) {
		return MineWorld.of(level) == null ? applyLuck(state, drop, luck, level.getRandom()) : drop;
	}

	/** Multiplies ore drops by the luck, the pickaxe's own included. The fractional part is an extra item by chance. Bad luck never takes the last one. */
	public static ItemStack applyLuck(BlockState state, ItemStack drop, double luck, RandomSource random) {
		if (drop.isEmpty() || !state.is(ConventionalBlockTags.ORES) || !PrismConfig.LUCK_ON_SELF_DROPS && drop.is(state.getBlock().asItem())) {
			return drop;
		}

		double expected = drop.getCount() * luck;
		int count = Mth.floor(expected);

		if (random.nextDouble() < expected - count) {
			count++;
		}

		if (luck > 0.0) {
			count = Math.max(count, 1);
		}

		return drop.copyWithCount(count);
	}

	/** Remembers a drop, merged with equal ones, until the end of the tick. */
	private static void collect(ServerPlayer player, ItemStack drop) {
		if (drop.isEmpty()) {
			return;
		}

		List<ItemStack> stacks = PENDING.computeIfAbsent(player, p -> new ArrayList<>());

		for (ItemStack stack : stacks) {
			if (ItemStack.isSameItemSameComponents(stack, drop)) {
				stack.grow(drop.getCount());
				return;
			}
		}

		stacks.add(drop.copy());
	}

	/** Hands out what was collected in this tick. */
	static void deliverAll() {
		breakEffects = 0;
		vanillaDrops = null;

		if (!PENDING.isEmpty()) {
			Map<ServerPlayer, List<ItemStack>> pending = Map.copyOf(PENDING);
			PENDING.clear();
			pending.forEach(BlockMiner::deliver);
		}
	}

	static void deliver(ServerPlayer player) {
		List<ItemStack> stacks = PENDING.remove(player);

		if (stacks != null) {
			deliver(player, stacks);
		}
	}

	private static void deliver(ServerPlayer player, List<ItemStack> stacks) {
		// A dead or disconnected player's inventory is already dropped or saved
		boolean canCarry = player.isAlive() && !player.hasDisconnected();

		for (ItemStack stack : stacks) {
			if (canCarry) {
				Backpack.get(player).collect(player, stack);
			}

			while (!stack.isEmpty()) {
				ItemStack part = stack.split(stack.getMaxStackSize());

				if (canCarry) {
					player.getInventory().add(part);
				}

				if (!part.isEmpty()) {
					player.level().addFreshEntity(new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), part));
				}
			}
		}
	}

	private static boolean overrides(Class<?> type, String method, Class<?>... parameters) {
		try {
			return type.getMethod(method, parameters).getDeclaringClass() != Block.class;
		} catch (NoSuchMethodException e) {
			throw new IllegalStateException("Block." + method + " has changed", e);
		}
	}
}
