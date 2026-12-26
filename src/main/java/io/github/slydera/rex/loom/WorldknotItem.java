package io.github.slydera.rex.loom;

import java.util.function.Consumer;

import io.github.slydera.rex.mine.MineWorld;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** Grows into a gate where it is put down. It says why if that isn't possible, instead of just doing nothing. */
final class WorldknotItem extends BlockItem {
	WorldknotItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Override
	public InteractionResult place(BlockPlaceContext context) {
		String problem = problem(context);

		if (problem == null) {
			return super.place(context);
		}

		if (context.getLevel().isClientSide() && context.getPlayer() instanceof Player player) {
			player.sendOverlayMessage(Component.translatable("message.rex.gate." + problem));
		}

		return InteractionResult.FAIL;
	}

	private static @Nullable String problem(BlockPlaceContext context) {
		Level level = context.getLevel();

		if (MineWorld.of(level) != null) {
			return "not_here";
		}

		return context.canPlace() && hasRoom(context, context.getClickedPos(), context.getHorizontalDirection()) ? null : "no_room";
	}

	/** The gate is three blocks wide and three high, and its roots need something to hold on to. */
	private static boolean hasRoom(BlockPlaceContext context, BlockPos pos, Direction ahead) {
		Level level = context.getLevel();

		if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
			return false;
		}

		for (int side = -1; side <= 1; side++) {
			for (int up = 0; up < 3; up++) {
				if (!level.getBlockState(pos.relative(ahead.getClockWise(), side).above(up)).canBeReplaced()) {
					return false;
				}
			}
		}

		return true;
	}

	@Override
	public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		super.appendHoverText(stack, context, display, lines, flag);
		lines.accept(Component.translatable("item.rex.worldknot.use").withStyle(ChatFormatting.GRAY));
	}
}
