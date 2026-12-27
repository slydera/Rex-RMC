package io.github.slydera.rex;

import java.util.List;
import java.util.function.Consumer;

import io.github.slydera.rex.settings.Pickaxe;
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

/** One of the mod's pickaxes. It mines everything, and works only for the player it is bound to, see {@link PickaxeBond}. */
public abstract class PickaxeItem extends Item {
	protected PickaxeItem(Properties properties) {
		super(properties);
	}

	/** How fast it is in the right hands. */
	protected abstract float speed(BlockState state);

	/** What it is good for, one line each. */
	protected abstract List<Component> description();

	@Override
	public float getDestroySpeed(ItemStack stack, BlockState state) {
		return PickaxeBond.isSealed(stack) ? 1.0F : this.speed(state);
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
			BlockMiner.expectVanillaDrops(player, pos, Pickaxe.luck(player, stack));
		}

		return true;
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
		List<Component> description = this.description();
		builder.accept(description.getFirst());
		PickaxeBond bond = stack.get(PickaxeBond.TYPE);

		if (bond != null && bond.sealed()) {
			builder.accept(Component.translatable("item.rex.bond.sealed", bond.name()).withStyle(ChatFormatting.RED));
			return;
		}

		description.stream().skip(1).forEach(builder);

		if (bond != null) {
			builder.accept(Component.translatable("item.rex.bond", bond.name()).withStyle(ChatFormatting.GRAY));
		}
	}
}
