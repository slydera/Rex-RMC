package io.github.slydera.rex;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/** Rolls for abilities, ticks the running ones and ends them when their player goes away. Server thread only. */
public final class AbilityManager {
	private static final List<ActiveEffect> ACTIVE = new ArrayList<>();
	/** Blocks mined by abilities in this tick. */
	private static final Map<ServerPlayer, Integer> MINED_THIS_TICK = new HashMap<>();
	private static int minedThisTick;

	private AbilityManager() {
	}

	static void init() {
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (player instanceof ServerPlayer serverPlayer && !BlockMiner.isMining() && holdsPickaxe(serverPlayer)) {
				Chaotization.charge(serverPlayer);
				TunnelMining.mineExtraBlocks(serverPlayer, pos, serverPlayer.getMainHandItem());
				rollAbilities(serverPlayer, pos);
				chaosExtraBlock(serverPlayer, pos, serverPlayer.getMainHandItem());
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(AbilityManager::tick);
		// No disconnect event: it runs off the server thread. The next tick ends the effects of players who left.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			ACTIVE.forEach(ActiveEffect::discardDisplays);
			ACTIVE.clear();
			BlockMiner.deliverAll();
		});
	}

	/** One that works for them. */
	public static boolean holdsPickaxe(ServerPlayer player) {
		return player.getMainHandItem().is(RexItems.PRISM_OF_CHAOS) && PickaxeBond.works(player, player.getMainHandItem());
	}

	static ActiveEffect add(ActiveEffect effect) {
		ACTIVE.add(effect);
		return effect;
	}

	public static boolean isActive(ActiveEffect effect) {
		return ACTIVE.contains(effect);
	}

	static boolean isTrapped(ServerPlayer player) {
		for (ActiveEffect effect : ACTIVE) {
			if (effect instanceof PrismTrap trap && trap.isHolding() && effect.player == player) {
				return true;
			}
		}

		return false;
	}

	public static void endAll(ServerPlayer player) {
		ACTIVE.removeIf(effect -> {
			if (effect.player != player) {
				return false;
			}

			effect.discardDisplays();
			return true;
		});
	}

	/** Each ability has its own independent chance. */
	private static void rollAbilities(ServerPlayer player, BlockPos pos) {
		SettingValues settings = RexSettings.of(player);

		for (Ability ability : Ability.values()) {
			if (player.getRandom().nextDouble() < settings.chance(ability.chance) * settings.get(Settings.ABILITY_RATE)
					&& runningAbilities(player) < settings.whole(Settings.MAX_ABILITIES)) {
				ability.start(player, pos);
			}
		}
	}

	private static int runningAbilities(ServerPlayer player) {
		int count = 0;

		for (ActiveEffect effect : ACTIVE) {
			if (effect.player == player && effect.isAbility()) {
				count++;
			}
		}

		return count;
	}

	/**
	 * While chaotized, a block mined by hand may take a neighbour with it, which rolls for abilities too.
	 * Blocks mined by abilities never do, or the abilities would keep each other going after the player stops mining.
	 */
	private static void chaosExtraBlock(ServerPlayer player, BlockPos pos, ItemStack tool) {
		if (!PrismState.get(player).chaotized() || player.getRandom().nextDouble() >= RexSettings.of(player).get(Settings.CHAOS_EXTRA)) {
			return;
		}

		for (Direction direction : Util.shuffledCopy(Direction.values(), player.getRandom())) {
			BlockPos neighbour = pos.relative(direction);

			if (mineByAbility(player, neighbour, tool, 1.0)) {
				if (holdsPickaxe(player)) {
					rollAbilities(player, neighbour);
				}

				return;
			}
		}
	}

	static boolean mineByAbility(ServerPlayer player, BlockPos pos, ItemStack tool, double luck) {
		if (!BlockMiner.mine(player, pos, tool, luck)) {
			return false;
		}

		minedThisTick++;
		MINED_THIS_TICK.merge(player, 1, Integer::sum);
		Chaotization.charge(player);
		return true;
	}

	private static boolean overBudget(ServerPlayer player) {
		return minedThisTick >= RexSettings.of(player).whole(Settings.MAX_BLOCKS_SERVER)
				|| MINED_THIS_TICK.getOrDefault(player, 0) >= RexSettings.of(player).whole(Settings.MAX_BLOCKS);
	}

	private static void tick(MinecraftServer server) {
		minedThisTick = 0;
		MINED_THIS_TICK.clear();

		// Effects started by these ones wait for the next tick
		for (ActiveEffect effect : List.copyOf(ACTIVE)) {
			if (effect.isAbility() && effect.canContinue() && overBudget(effect.player)) {
				continue;
			}

			boolean running = false;

			try {
				running = effect.canContinue() && effect.tick();
			} catch (RuntimeException e) {
				RexMod.LOGGER.error("Stopped {} after an error", effect.getClass().getSimpleName(), e);
			}

			if (running) {
				effect.age++;
			} else {
				effect.discardDisplays();
				ACTIVE.remove(effect);
			}
		}

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Chaotization.tick(player);
		}

		BlockMiner.deliverAll();
	}
}
