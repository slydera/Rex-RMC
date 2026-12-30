package io.github.slydera.rex.mixin.client;

import io.github.slydera.rex.client.gear.GearClient;
import io.github.slydera.rex.gear.GearSlot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** The creative inventory has its own places for all slots. Minecraft would put one that it doesn't know below the hotbar. */
@Mixin(CreativeModeInventoryScreen.class)
abstract class CreativeModeInventoryScreenMixin extends AbstractContainerScreen<CreativeModeInventoryScreen.ItemPickerMenu> {
	@Shadow
	private static CreativeModeTab selectedTab;

	private CreativeModeInventoryScreenMixin(CreativeModeInventoryScreen.ItemPickerMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
	}

	@ModifyArgs(method = "selectTab", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen$SlotWrapper;<init>(Lnet/minecraft/world/inventory/Slot;III)V"))
	private void rex$placeGearSlot(Args args) {
		if (args.get(0) instanceof GearSlot) {
			args.set(2, GearClient.CREATIVE_X);
			args.set(3, GearClient.CREATIVE_Y);
		}
	}

	@Inject(method = "extractBackground", at = @At("TAIL"))
	private void rex$drawGearSlot(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo info) {
		if (selectedTab.getType() == CreativeModeTab.Type.INVENTORY) {
			GearClient.frame(graphics, this.leftPos + GearClient.CREATIVE_X, this.topPos + GearClient.CREATIVE_Y);
		}
	}
}
