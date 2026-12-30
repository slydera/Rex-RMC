package io.github.slydera.rex.mixin;

import io.github.slydera.rex.gear.GearSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every player's inventory has a slot for gear. */
@Mixin(InventoryMenu.class)
abstract class InventoryMenuMixin extends AbstractContainerMenu {
	/** Of the main inventory and the hotbar. */
	@Unique
	private static final int REX$FIRST = InventoryMenu.INV_SLOT_START;
	@Unique
	private static final int REX$END = InventoryMenu.USE_ROW_SLOT_END;

	@Unique
	private GearSlot rex$gear;

	private InventoryMenuMixin(@Nullable MenuType<?> type, int id) {
		super(type, id);
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void rex$addGearSlot(Inventory inventory, boolean active, Player owner, CallbackInfo info) {
		this.rex$gear = new GearSlot(owner);
		this.addSlot(this.rex$gear);
	}

	/** Shift-click puts gear on, or takes it off. */
	@Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
	private void rex$moveGear(Player player, int index, CallbackInfoReturnable<ItemStack> info) {
		Slot slot = this.slots.get(index);
		ItemStack stack = slot.getItem();

		if (stack.isEmpty()) {
			return;
		}

		if (slot == this.rex$gear) {
			ItemStack moved = stack.copy();
			ItemStack left = stack.copy();

			if (this.moveItemStackTo(left, REX$FIRST, REX$END, false)) {
				slot.setByPlayer(left, moved);
				slot.onTake(player, left);
				info.setReturnValue(moved);
			} else {
				info.setReturnValue(ItemStack.EMPTY);
			}
		} else if (index >= REX$FIRST && index < REX$END && !this.rex$gear.hasItem() && this.rex$gear.mayPlace(stack)) {
			ItemStack moved = stack.copy();
			this.rex$gear.setByPlayer(stack.split(1));
			slot.setByPlayer(stack.isEmpty() ? ItemStack.EMPTY : stack, moved);
			info.setReturnValue(moved);
		}
	}
}
