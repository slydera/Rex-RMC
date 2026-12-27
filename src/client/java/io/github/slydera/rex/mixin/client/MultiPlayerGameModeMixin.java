package io.github.slydera.rex.mixin.client;

import io.github.slydera.rex.mine.MinePickaxes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Minecraft goes on to the next block in the next tick when one breaks at once. Most pickaxes take a little longer in the mine. */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	/** Ticks that a held button waits. A new click doesn't. */
	@Shadow
	private int destroyDelay;

	@Inject(method = "destroyBlock", at = @At("RETURN"))
	private void rex$waitForNextBlock(BlockPos pos, CallbackInfoReturnable<Boolean> info) {
		if (info.getReturnValue() && MinePickaxes.breaksWithOneTap(this.minecraft.player)) {
			this.destroyDelay = MinePickaxes.ticks(this.minecraft.player) - 1;
		}
	}
}
