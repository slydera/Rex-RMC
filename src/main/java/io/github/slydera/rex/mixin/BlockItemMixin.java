package io.github.slydera.rex.mixin;

import io.github.slydera.rex.mine.MineProtection;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Scaffolding and the like choose their place themselves, away from the clicked block. */
@Mixin(BlockItem.class)
abstract class BlockItemMixin {
	@Inject(method = "canPlace", at = @At("HEAD"), cancellable = true)
	private void rex$protectScenery(BlockPlaceContext context, BlockState state, CallbackInfoReturnable<Boolean> info) {
		if (MineProtection.isProtected(context.getLevel(), context.getPlayer(), context.getClickedPos())) {
			info.setReturnValue(false);
		}
	}
}
