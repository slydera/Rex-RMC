package io.github.slydera.rex.client.ore;

import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** How the graphics card draws the effects: with {@code ore_fx.fsh}, added to what is behind them. */
final class OreEffectType {
	/** The names and types are those that {@code BufferBuilder} can write. {@code ore_fx.vsh} says what we use them for. */
	private static final VertexFormat FORMAT = VertexFormat.builder(0)
			.addAttribute("Position", GpuFormat.RGB32_FLOAT)
			.addAttribute("Color", GpuFormat.RGBA8_UNORM)
			.addAttribute("UV0", GpuFormat.RG32_FLOAT)
			.addAttribute("UV1", GpuFormat.RG16_SINT)
			.addAttribute("UV2", GpuFormat.RG16_SINT)
			.addAttribute("UV3", GpuFormat.RG32_FLOAT)
			.addAttribute("Normal", GpuFormat.RGBA8_SNORM)
			.addAttribute("LineWidth", GpuFormat.R32_FLOAT)
			.build();
	private static final Identifier SHADER = Identifier.fromNamespaceAndPath("rex", "core/ore_fx");
	private static final RenderPipeline.Snippet SNIPPET = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
			.withVertexShader(SHADER)
			.withFragmentShader(SHADER)
			.withVertexBinding(0, FORMAT)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withCull(false)
			.buildSnippet();
	private static final RenderPipeline PIPELINE = RenderPipeline.builder(SNIPPET)
			.withLocation(Identifier.fromNamespaceAndPath("rex", "pipeline/ore_fx"))
			.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
			.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
			.build();
	/** For the setting "improved transparency", which draws everything see-through in three steps. */
	private static final OitPipelineSet OIT = OitPipelineSet.builder("ore_fx", RenderPipeline.builder(SNIPPET).withShaderDefine("OIT_ADDITIVE")).build();
	static final RenderType TYPE = RenderType.create("rex_ore_fx", RenderSetup.builder(PIPELINE).setOitPipelines(OIT).createRenderSetup());

	private OreEffectType() {
	}

	/** Loads this class while the game starts, so that the shader is compiled with all others. */
	static void init() {
	}
}
