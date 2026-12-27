package io.github.slydera.rex.mixin;

import io.github.slydera.rex.mine.MinePickaxes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pickaxes don't wear out in the mine worlds. They can still be repaired there. */
@Mixin(ItemStack.class)
abstract class ItemStackMixin {
	@Inject(method = "processDurabilityChange", at = @At("HEAD"), cancellable = true)
	private void rex$lastInTheMine(int amount, ServerLevel level, @Nullable ServerPlayer player, CallbackInfoReturnable<Integer> info) {
		if (amount > 0 && MinePickaxes.lasts((ItemStack) (Object) this, level, player)) {
			info.setReturnValue(0);
		}
	}
}
