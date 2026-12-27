package io.github.slydera.rex.client.ore;

import java.util.List;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.ore.Ore;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * An ore on a screen, as it looks in the mine: the block in 3D with its live effects. As the effects are made for a camera
 * in the world, there is one here too, which flies around the ore.
 */
public final class OrePicture {
	/** From the camera to the ore, in blocks. */
	private static final float DISTANCE = 6.0F;
	private static final int ALL_SIDES = (1 << 6) - 1;

	private final Ore ore;
	private final ItemStack stack;
	private final ItemStackRenderState item = new ItemStackRenderState();
	private final OreView view = new OreView(BlockPos.ZERO);

	/**
	 * @param turn    from the world to what the camera sees
	 * @param seconds the time of the effects
	 * @param sparks  how many of the small ones there are, 0 to 1
	 * @param lift    how far the ore is above the middle, in pixels of the screen's grid
	 */
	private record State(OrePicture picture, Quaternionf turn, double seconds, float sparks, float lift, int x0, int y0, int x1, int y1, float scale,
			@Nullable ScreenRectangle scissorArea, @Nullable ScreenRectangle bounds) implements PictureInPictureRenderState {
	}

	private static final class Renderer extends PictureInPictureRenderer<State> {
		private final ProjectionMatrixBuffer camera = new ProjectionMatrixBuffer("rex ore");

		@Override
		public Class<State> getRenderStateClass() {
			return State.class;
		}

		/** Not with the pose of the picture, as that one has no camera. */
		@Override
		protected void renderToTexture(State state, PoseStack unused, SubmitNodeCollector collector) {
			float width = state.x1 - state.x0;
			float height = state.y1 - state.y0;
			boolean zeroToOne = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
			// Near and far are swapped, as everywhere in the game
			Matrix4f projection = new Matrix4f().translation(0.0F, state.lift * 2.0F / height, 0.0F)
					.perspective(2.0F * (float) Math.atan(height / state.scale / 2.0F / DISTANCE), width / height, DISTANCE * 4.0F, 0.05F, zeroToOne);
			RenderSystem.setProjectionMatrix(this.camera.getBuffer(projection), ProjectionType.PERSPECTIVE);
			RenderSystem.getModelViewStack().rotate(state.turn);
			Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.LEVEL);
			state.picture.submit(state, collector);
		}

		@Override
		protected String getTextureLabel() {
			return "rex ore";
		}

		@Override
		public void close() {
			super.close();
			this.camera.close();
		}
	}

	public OrePicture(Ore ore) {
		this.ore = ore;
		this.stack = new ItemStack(ore.block());
		this.view.open = ALL_SIDES;
	}

	static void init() {
		PictureInPictureRendererRegistry.register(context -> new Renderer());
	}

	/**
	 * @param lift  how far the ore is above the middle
	 * @param scale how large a block is, both in pixels of the screen's grid
	 * @param yaw   how far it is turned
	 * @param pitch from how far above one looks at it, both in degrees
	 */
	public void draw(GuiGraphicsExtractor graphics, int x, int y, int width, int height, float lift, float scale, float yaw, float pitch) {
		Minecraft client = Minecraft.getInstance();
		ScreenRectangle scissor = graphics.scissorStack.peek();
		ScreenRectangle bounds = PictureInPictureRenderState.getBounds(x, y, x + width, y + height, scissor);

		if (bounds == null || client.level == null) {
			return;
		}

		client.getItemModelResolver().updateForTopItem(this.item, this.stack, ItemDisplayContext.NONE, client.level, client.player, 0);
		this.view.effects = Option.ORE_EFFECTS.isOn() ? OreEffects.of(this.ore) : List.of();
		Quaternionf turn = new Quaternionf().rotationX(pitch * Mth.DEG_TO_RAD).rotateY(yaw * Mth.DEG_TO_RAD);
		double seconds = OreEffects.seconds(client.level, client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		graphics.guiRenderState.addPicturesInPictureState(new State(this, turn, seconds, OreEffects.sparks(client), lift, x, y, x + width, y + height, scale, scissor, bounds));
	}

	private void submit(State state, SubmitNodeCollector collector) {
		Quaternionf camera = state.turn.conjugate(new Quaternionf());
		Vector3f middle = new Vector3f(0.0F, 0.0F, -DISTANCE).rotate(camera);
		PoseStack pose = new PoseStack();
		pose.translate(middle.x, middle.y, middle.z);
		this.item.submit(pose, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);

		if (this.view.effects.isEmpty()) {
			return;
		}

		Vector3f right = new Vector3f(1.0F, 0.0F, 0.0F).rotate(camera);
		Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F).rotate(camera);
		SubmitNodeCollector.CustomGeometryRenderer effects = (last, buffer) -> new OreEffectQuads(buffer, right, up, state.seconds).add(this.view, middle, 1.0F, state.sparks);

		// After what is see-through, as in the mine
		if (collector.order(0) instanceof SubmitNodeCollection nodes) {
			nodes.afterTerrain.submit(new CustomFeatureRenderer.Submit(pose.last().copy(), OreEffectType.TYPE, effects));
		} else {
			collector.submitCustomGeometry(pose, OreEffectType.TYPE, effects);
		}
	}
}
