package io.github.slydera.rex.mixin.client;

import java.util.function.Supplier;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import io.github.slydera.rex.client.mine.BoardFont;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Letters are made for screens, where each of their pixels is one on the screen. Those on the Teleportation Board can be any size, and would look torn. */
@Mixin(FontTexture.class)
abstract class FontTextureMixin extends AbstractTexture {
	@Inject(method = "<init>", at = @At("TAIL"))
	private void rex$smoothBoard(Supplier<String> name, GlyphRenderTypes renderTypes, boolean colored, CallbackInfo info) {
		if (BoardFont.owns(name.get())) {
			this.sampler = RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR);
		}
	}
}
