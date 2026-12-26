package io.github.slydera.rex.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.slydera.rex.client.AutoWalk;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Sprints forward for the player. The other keys still work, so players can steer, jump and sneak. */
@Mixin(KeyboardInput.class)
abstract class KeyboardInputMixin {
	@ModifyExpressionValue(method = "tick", at = {
			@At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z", ordinal = 0),
			@At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z", ordinal = 6)
	}, expect = 2, require = 2)
	private boolean rex$walk(boolean down) {
		return down || AutoWalk.isWalking();
	}
}
