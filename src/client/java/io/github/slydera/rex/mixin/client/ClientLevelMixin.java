package io.github.slydera.rex.mixin.client;

import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.ore.OreEffects;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the ore effects about every block that changes, and leaves out the particles and hits of blocks if the player wants that. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@Inject(method = "sendBlockUpdated", at = @At("HEAD"))
	private void rex$findOres(BlockPos pos, BlockState old, BlockState current, int flags, CallbackInfo info) {
		OreEffects.blockChanged((ClientLevel) (Object) this, pos, current);
	}

	/** When a block breaks, and while it is being mined. */
	@Inject(method = {"addDestroyBlockEffect", "addBreakingParticles"}, at = @At("HEAD"), cancellable = true)
	private void rex$leaveOutParticles(CallbackInfo info) {
		if (!Option.BLOCK_PARTICLES.isOn()) {
			info.cancel();
		}
	}

	/** While a block is being mined. {@code LevelEventHandlerMixin} has the sound of it breaking. */
	@Inject(method = "playBreakingSound", at = @At("HEAD"), cancellable = true)
	private void rex$mineQuietly(CallbackInfo info) {
		if (!Option.SOUND_BLOCKS.isOn()) {
			info.cancel();
		}
	}
}
