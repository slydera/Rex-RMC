package io.github.slydera.rex.mixin.client;

import io.github.slydera.rex.client.mine.MineLight;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lights up the mines, where neither the sky nor torches reach. */
@Mixin(LightmapRenderStateExtractor.class)
abstract class LightmapMixin {
	@Shadow
	@Final
	private GameRenderer renderer;

	@Inject(method = "extract", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
			target = "Lnet/minecraft/client/renderer/state/LightmapRenderState;ambientColor:Lorg/joml/Vector3fc;", shift = At.Shift.AFTER))
	private void rex$lightMines(LightmapRenderState state, float partialTicks, CallbackInfo info) {
		state.ambientColor = MineLight.ambient(state.ambientColor, this.renderer.mainCamera().position());
	}
}
