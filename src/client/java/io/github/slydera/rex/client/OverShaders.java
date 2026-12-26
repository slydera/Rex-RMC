package io.github.slydera.rex.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4fStack;

/**
 * With a shader pack, Iris draws the world with the pack's own shaders. It leaves out everything that has another one, and
 * packs change the colours of what shines by itself as they like. What should look as we made it goes on top of the pack's
 * finished picture instead. The depth of the world is still there, and hides it behind blocks, creatures and the player's
 * hand as usual.
 */
public final class OverShaders {
	private static final SubmitNodeStorage NODES = new SubmitNodeStorage();
	/** For this frame, in the order in which they are drawn. */
	private static final List<CustomFeatureRenderer.Submit> WAITING = new ArrayList<>();

	private OverShaders() {
	}

	/** Only for when {@link ShaderPacks#inUse}. */
	public static void submit(PoseStack poseStack, RenderType type, SubmitNodeCollector.CustomGeometryRenderer renderer) {
		// The world is drawn once more for its shadows
		if (!ShaderPacks.inShadows()) {
			WAITING.add(new CustomFeatureRenderer.Submit(poseStack.last().copy(), type, renderer));
		}
	}

	public static void draw(CameraRenderState camera, GpuBufferSlice fog) {
		if (WAITING.isEmpty()) {
			return;
		}

		GameRenderer game = Minecraft.getInstance().gameRenderer;
		RenderTarget screen = game.mainRenderTarget();
		GpuBufferSlice fogBefore = RenderSystem.getShaderFog();
		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		modelView.pushMatrix();
		modelView.mul(camera.viewRotationMatrix);
		RenderSystem.setShaderFog(fog);

		// Within one order, the game sorts by render type
		for (int i = 0; i < WAITING.size(); i++) {
			NODES.order(i).afterTerrain.submit(WAITING.get(i));
		}

		WAITING.clear();

		try (FeatureRenderDispatcher.PreparedFrame frame = game.featureRenderDispatcher().prepareFrame(NODES);
				RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Rex over shaders", screen.getColorTextureView(),
						Optional.empty(), screen.getDepthTextureView(), OptionalDouble.empty())) {
			FeatureRenderDispatcher.renderAllFeatures(pass, frame);
		} finally {
			RenderSystem.setShaderFog(fogBefore);
			modelView.popMatrix();
		}
	}
}
