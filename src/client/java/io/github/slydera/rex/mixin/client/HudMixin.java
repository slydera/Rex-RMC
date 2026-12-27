package io.github.slydera.rex.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.slydera.rex.client.smith.SmithTalk;
import net.minecraft.client.gui.Hud;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A talk with the blacksmith hides the same as F1: the bars, the hand, names and everything that mods add. */
@Mixin(Hud.class)
abstract class HudMixin {
	@ModifyReturnValue(method = "isHidden", at = @At("RETURN"))
	private boolean rex$hideFromOthers(boolean hidden) {
		return hidden || SmithTalk.isRunning();
	}

	@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/Hud;isHidden:Z", opcode = Opcodes.GETFIELD))
	private boolean rex$hide(boolean hidden) {
		return hidden || SmithTalk.isRunning();
	}
}
