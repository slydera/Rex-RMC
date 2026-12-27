package io.github.slydera.rex.mine;

import io.github.slydera.rex.PickaxeBond;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * What every pickaxe can do in the mine worlds, also Minecraft's own ones: it breaks blocks with one tap, as fast as the Prism
 * of Chaos, reaches further and doesn't wear out. Nothing of that is saved on the pickaxe, so it is as it was once the player has left.
 */
public final class MinePickaxes {
	/** Times the usual reach, as the Prism of Chaos has it everywhere. */
	public static final double REACH = 2.0;

	private MinePickaxes() {
	}

	/** Whether they are in a mine world with a pickaxe in their hand. One of the mod's has to work for them. Also works in a player's own game. */
	public static boolean holds(Player player) {
		if (MineWorld.of(player.level()) == null) {
			return false;
		}

		ItemStack held = player.getMainHandItem();
		return Pickaxe.of(held) == null ? held.is(ItemTags.PICKAXES) : PickaxeBond.works(player, held);
	}

	/** Whether one tap is enough, whatever the block is made of. While the button is held, Minecraft then breaks one in each tick. Also works in a player's own game. */
	public static boolean breaksWithOneTap(Player player) {
		return holds(player) && RexSettings.known(player).on(Settings.MINE_TAP);
	}

	/** The same for this block. Bedrock and the like stay. */
	public static boolean breaksWithOneTap(Player player, BlockState state, BlockGetter level, BlockPos pos) {
		return state.getDestroySpeed(level, pos) >= 0.0F && breaksWithOneTap(player);
	}

	/** What is added to the reach of their hands, as a share of it. The Prism of Chaos brings its own. */
	public static double extraReach(ServerPlayer player) {
		return holds(player) && Pickaxe.of(player.getMainHandItem()) != Pickaxe.PRISM_OF_CHAOS ? RexSettings.of(player).get(Settings.MINE_REACH) - 1.0 : 0.0;
	}

	/** Whether this doesn't wear out here. */
	public static boolean lasts(ItemStack stack, ServerLevel level, @Nullable ServerPlayer player) {
		SettingValues settings = player == null ? RexSettings.of(level.getServer()) : RexSettings.of(player);
		return MineWorld.of(level) != null && stack.is(ItemTags.PICKAXES) && settings.on(Settings.MINE_LASTING);
	}
}
