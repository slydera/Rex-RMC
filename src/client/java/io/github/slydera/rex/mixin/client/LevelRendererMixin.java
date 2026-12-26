package io.github.slydera.rex.mixin.client;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import io.github.slydera.rex.client.ore.OreEffects;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Iris puts the finished picture of a shader pack on the screen in the middle of this method, so its end is after that. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Inject(method = "render", at = @At("TAIL"))
	private void rex$drawOverShaders(GraphicsResourceAllocator allocator, boolean outline, CameraRenderState camera, GpuBufferSlice fog, Vector4f fogColor,
			boolean sky, boolean consistentDepth, CallbackInfo info) {
		OreEffects.drawOverShaders(camera, fog);
	}
}
