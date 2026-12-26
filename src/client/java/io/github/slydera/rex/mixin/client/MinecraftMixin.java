package io.github.slydera.rex.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.slydera.rex.client.ToggleMining;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/** Lets one click mine until the next one. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;startAttack()Z"))
	private boolean rex$toggleMining(Minecraft client, Operation<Boolean> startAttack) {
		return ToggleMining.click(client) && startAttack.call(client);
	}

	@ModifyExpressionValue(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z"),
			slice = @Slice(from = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;rightClickDelay:I")))
	private boolean rex$goOnMining(boolean down) {
		return ToggleMining.holds(down);
	}
}
