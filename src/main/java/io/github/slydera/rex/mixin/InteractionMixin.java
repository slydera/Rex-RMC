package io.github.slydera.rex.mixin;

import io.github.slydera.rex.mine.MineProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Buckets, bottles, arrows and spawn eggs ask here whether they may do something to a block. */
@Mixin({Level.class, ServerLevel.class})
abstract class InteractionMixin {
	@Inject(method = "mayInteract", at = @At("HEAD"), cancellable = true)
	private void rex$protectScenery(Entity entity, BlockPos pos, CallbackInfoReturnable<Boolean> info) {
		if (MineProtection.isProtected((Level) (Object) this, entity, pos)) {
			info.setReturnValue(false);
		}
	}
}
