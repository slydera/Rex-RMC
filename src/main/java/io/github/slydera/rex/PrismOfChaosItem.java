package io.github.slydera.rex;

import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public class PrismOfChaosItem extends Item {
	public PrismOfChaosItem(Properties properties) {
		super(properties);
	}

	@Override
	public float getDestroySpeed(ItemStack stack, BlockState state) {
		return PrismConfig.MINING_SPEED;
	}

	@Override
	public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
		return true;
	}

	/** Called right after a player broke a block with this, before vanilla rolls its drops. */
	@Override
	public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity owner) {
		if (owner instanceof ServerPlayer player) {
			BlockMiner.expectVanillaDrops(player, pos, 1.0);
		}

		return true;
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
		builder.accept(Component.translatable("item.rex.prism_of_chaos.desc").withStyle(ChatFormatting.LIGHT_PURPLE));
		builder.accept(Component.translatable("item.rex.prism_of_chaos.use", Component.keybind(Chaotization.KEY)).withStyle(ChatFormatting.GRAY));
	}
}
