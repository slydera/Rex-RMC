package io.github.slydera.rex.client.ui;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.jspecify.annotations.Nullable;

/** Draws 3D models on a screen, as sharp as the screen itself and from any side. Items on their own are only small pictures. */
public final class ModelView {
	/** Submits the models around the origin, which is the middle of the view. One block is as large as the view's scale, and y points up. */
	@FunctionalInterface
	public interface Scene {
		void submit(PoseStack pose, SubmitNodeCollector collector);
	}

	private record State(Scene scene, Lighting.Entry light, int x0, int y0, int x1, int y1, float scale, @Nullable ScreenRectangle scissorArea, @Nullable ScreenRectangle bounds)
			implements PictureInPictureRenderState {
	}

	private static final class Renderer extends PictureInPictureRenderer<State> {
		@Override
		public Class<State> getRenderStateClass() {
			return State.class;
		}

		@Override
		protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector collector) {
			Minecraft.getInstance().gameRenderer.lighting().setupFor(state.light);
			pose.scale(1.0F, -1.0F, -1.0F);
			state.scene.submit(pose, collector);
		}

		@Override
		protected float getTranslateY(int height, int guiScale) {
			return height / 2.0F;
		}

		@Override
		protected String getTextureLabel() {
			return "rex model";
		}
	}

	private ModelView() {
	}

	public static void init() {
		PictureInPictureRendererRegistry.register(context -> new Renderer());
	}

	/** @param scale how many pixels of the screen's grid a block is large */
	public static void draw(GuiGraphicsExtractor graphics, int x, int y, int width, int height, float scale, Scene scene) {
		draw(graphics, x, y, width, height, scale, true, scene);
	}

	/** @param side whether the light comes from the side, as on blocks in the inventory, or from the front, which leaves less in the dark */
	public static void draw(GuiGraphicsExtractor graphics, int x, int y, int width, int height, float scale, boolean side, Scene scene) {
		ScreenRectangle scissor = graphics.scissorStack.peek();
		ScreenRectangle bounds = PictureInPictureRenderState.getBounds(x, y, x + width, y + height, scissor);

		if (bounds != null) {
			graphics.guiRenderState.addPicturesInPictureState(new State(scene, side ? Lighting.Entry.ITEMS_3D : Lighting.Entry.ITEMS_FLAT, x, y, x + width, y + height, scale, scissor, bounds));
		}
	}
}
