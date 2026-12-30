package io.github.slydera.rex.gear;

import java.util.Properties;
import java.util.function.Consumer;

import io.github.slydera.rex.WareBond;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** Something for the gear slot. It only does anything while it is worn there, see {@link WornGear}. */
public class GearItem extends Item {
	/** What the effect Speed II adds. */
	public static final double GALEDRIVE_SPEED = 1.4;

	public GearItem(Properties properties) {
		super(properties);
	}

	/** Puts it on, or swaps it with what is worn, as armor does. */
	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack held = player.getItemInHand(hand);

		if (!GearSlot.fits(player, held)) {
			return InteractionResult.FAIL;
		}

		ItemStack before = GearSlot.worn(player);
		GearSlot.wear(player, held.copyWithCount(1));

		if (level instanceof ServerLevel serverLevel) {
			WornGear.playEquip(serverLevel, player);
		}

		return InteractionResult.SUCCESS.heldItemTransformedTo(before.copy());
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
		WareBond.tick(stack, level, owner);
	}

	/** Says whose it is when somebody else has it. */
	@Override
	public Component getName(ItemStack stack) {
		return WareBond.name(stack, super.getName(stack));
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
		Gear gear = Gear.of(stack);

		if (gear == null) {
			return;
		}

		WareBond bond = stack.get(WareBond.TYPE);
		builder.accept(Component.translatable("gear.rex." + gear.id + ".desc").withStyle(ChatFormatting.GRAY));

		if (bond != null && bond.sealed()) {
			builder.accept(Component.translatable("item.rex.bond.sealed", bond.name()).withStyle(ChatFormatting.RED));
			return;
		}

		builder.accept(Component.translatable("gear.rex." + gear.id + ".effect").withStyle(ChatFormatting.AQUA));
		builder.accept(Component.translatable("gear.rex.slot").withStyle(ChatFormatting.DARK_GRAY));

		if (bond != null) {
			builder.accept(Component.translatable("item.rex.bond", bond.name()).withStyle(ChatFormatting.GRAY));
		}
	}
}
