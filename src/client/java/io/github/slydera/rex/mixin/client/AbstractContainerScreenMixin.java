package io.github.slydera.rex.mixin.client;

import io.github.slydera.rex.client.gear.GearClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Players don't know the slot for gear from anywhere else, so it says what it is as long as it is empty. */
@Mixin(AbstractContainerScreen.class)
abstract class AbstractContainerScreenMixin {
	@Shadow
	protected @Nullable Slot hoveredSlot;

	@Inject(method = "extractTooltip", at = @At("RETURN"))
	private void rex$explainGearSlot(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo info) {
		GearClient.explain(graphics, this.hoveredSlot, mouseX, mouseY);
	}
}
