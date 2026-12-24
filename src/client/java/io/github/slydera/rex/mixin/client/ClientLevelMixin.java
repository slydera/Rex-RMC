package io.github.slydera.rex.mixin.client;

import io.github.slydera.rex.client.ore.OreEffects;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the ore effects about every block that changes. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@Inject(method = "sendBlockUpdated", at = @At("HEAD"))
	private void rex$findOres(BlockPos pos, BlockState old, BlockState current, int flags, CallbackInfo info) {
		OreEffects.blockChanged((ClientLevel) (Object) this, pos, current);
	}
}
