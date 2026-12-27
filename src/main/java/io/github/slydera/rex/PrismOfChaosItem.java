package io.github.slydera.rex;

import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public class PrismOfChaosItem extends Item {
	public PrismOfChaosItem(Properties properties) {
		super(properties);
	}

	@Override
	public float getDestroySpeed(ItemStack stack, BlockState state) {
		return PickaxeBond.isSealed(stack) ? 1.0F : PrismConfig.MINING_SPEED;
	}

	@Override
	public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
		return !PickaxeBond.isSealed(stack);
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
		PickaxeBond.tick(stack, level, owner);
	}

	/** Says whose it is when somebody else has it. */
	@Override
	public Component getName(ItemStack stack) {
		PickaxeBond bond = stack.get(PickaxeBond.TYPE);
		return bond != null && bond.sealed() ? Component.translatable("item.rex.bond.name", bond.name(), super.getName(stack)) : super.getName(stack);
	}

	/** Called right after a player broke a block with this, before vanilla rolls its drops. */
	@Override
	public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity owner) {
		if (owner instanceof ServerPlayer player && PickaxeBond.works(player, stack)) {
			BlockMiner.expectVanillaDrops(player, pos, 1.0);
		}

		return true;
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
		builder.accept(Component.translatable("item.rex.prism_of_chaos.desc").withStyle(ChatFormatting.LIGHT_PURPLE));
		PickaxeBond bond = stack.get(PickaxeBond.TYPE);

		if (bond != null && bond.sealed()) {
			builder.accept(Component.translatable("item.rex.bond.sealed", bond.name()).withStyle(ChatFormatting.RED));
			return;
		}

		builder.accept(Component.translatable("item.rex.prism_of_chaos.use", Component.keybind(Chaotization.KEY)).withStyle(ChatFormatting.GRAY));

		if (bond != null) {
			builder.accept(Component.translatable("item.rex.bond", bond.name()).withStyle(ChatFormatting.GRAY));
		}
	}
}
