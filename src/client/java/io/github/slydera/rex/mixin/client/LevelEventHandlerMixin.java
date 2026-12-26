package io.github.slydera.rex.mixin.client;

import io.github.slydera.rex.client.options.Option;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelEventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Breaks blocks quietly for players who don't want to hear it. */
@Mixin(LevelEventHandler.class)
abstract class LevelEventHandlerMixin {
	/** A block breaks: its sound and its particles. */
	private static final int BLOCK_BREAKS = 2001;

	@Shadow
	@Final
	private ClientLevel level;

	@Inject(method = "levelEvent", at = @At("HEAD"), cancellable = true)
	private void rex$breakQuietly(int type, BlockPos pos, int data, CallbackInfo info) {
		if (type == BLOCK_BREAKS && !Option.SOUND_BLOCKS.isOn()) {
			this.level.addDestroyBlockEffect(pos, Block.stateById(data));
			info.cancel();
		}
	}
}
