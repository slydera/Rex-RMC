package io.github.slydera.rex.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.slydera.rex.mine.MinePickaxes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** How much of a block is mined in a tick. The game and the server both ask here, and 1 or more breaks it at once. */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
	@ModifyReturnValue(method = "getDestroyProgress", at = @At("RETURN"))
	private float rex$breakWithOneTap(float progress, Player player, BlockGetter level, BlockPos pos) {
		return progress < 1.0F && MinePickaxes.breaksWithOneTap(player, (BlockState) (Object) this, level, pos) ? 1.0F : progress;
	}
}
