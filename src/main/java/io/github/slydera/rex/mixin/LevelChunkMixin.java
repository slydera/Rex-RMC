package io.github.slydera.rex.mixin;

import io.github.slydera.rex.mine.MineCapacity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notes which parts of a mine have to be made new when it resets, whatever changed them. */
@Mixin(LevelChunk.class)
abstract class LevelChunkMixin {
	@Shadow
	@Final
	private Level level;

	@Inject(method = "setBlockState", at = @At("HEAD"))
	private void rex$noteChange(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> info) {
		if (this.level instanceof ServerLevel serverLevel) {
			MineCapacity.onBlockChanged(serverLevel, pos);
		}
	}
}
