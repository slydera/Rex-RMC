package io.github.slydera.rex.mixin;

import io.github.slydera.rex.mine.MineProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Where a bucket, picture or item frame would end up, as opposed to the block that was clicked. */
@Mixin(Player.class)
abstract class PlayerMixin {
	@Inject(method = "mayUseItemAt", at = @At("HEAD"), cancellable = true)
	private void rex$protectScenery(BlockPos pos, Direction direction, ItemStack stack, CallbackInfoReturnable<Boolean> info) {
		Player player = (Player) (Object) this;

		if (MineProtection.isProtected(player.level(), player, pos)) {
			info.setReturnValue(false);
		}
	}
}
