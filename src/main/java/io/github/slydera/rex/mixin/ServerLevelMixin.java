package io.github.slydera.rex.mixin;

import io.github.slydera.rex.mine.MineProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fire and lava in the mine don't set the scenery on fire. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Inject(method = "canSpreadFireAround", at = @At("HEAD"), cancellable = true)
	private void rex$keepFireInTheMine(BlockPos pos, CallbackInfoReturnable<Boolean> info) {
		if (MineProtection.isScenery((ServerLevel) (Object) this, pos) || MineProtection.isScenery((ServerLevel) (Object) this, pos.above(4))) {
			info.setReturnValue(false);
		}
	}
}
