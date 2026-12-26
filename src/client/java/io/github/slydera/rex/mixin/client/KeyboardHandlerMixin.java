package io.github.slydera.rex.mixin.client;

import io.github.slydera.rex.client.options.OptionsKey;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Minecraft goes on to the key of the settings after the shortcut of the narrator, as both are the letter B. */
@Mixin(KeyboardHandler.class)
abstract class KeyboardHandlerMixin {
	@Inject(method = "keyPress", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/NarratorStatus;byId(I)Lnet/minecraft/client/NarratorStatus;"))
	private void rex$leaveKeyToNarrator(CallbackInfo info) {
		OptionsKey.useForNarrator();
	}
}
