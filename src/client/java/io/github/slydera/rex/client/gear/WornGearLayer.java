package io.github.slydera.rex.client.gear;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.slydera.rex.client.PrismMeshRenderer;
import io.github.slydera.rex.gear.Gear;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Draws gear on players. First person has no such layers, so whoever wears it only sees it in the inventory and from outside. The
 * models are from {@code art/build_galedrive.py}, with the origin at the neck and +z behind the player.
 */
public final class WornGearLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	/** Null for everybody without gear. */
	public static final RenderStateDataKey<Look> LOOK = RenderStateDataKey.create(() -> "rex worn gear");

	/** The middle of the turbine at +x and where its exhaust points, as in the script. */
	private static final Vector3f MIDDLE = new Vector3f(0.285F, -0.17F, 0.385F);
	private static final Vector3f EXHAUST = new Vector3f(0.13F, -0.09F, 1.0F).normalize();
	private static final float NOZZLE = 0.205F;
	private static final float FAN = 0.125F;
	private static final float INTAKE = -0.155F;
	private static final int WHITE = 0xFFFFFF;

	/**
	 * @param angle  how far the fans have turned
	 * @param power  from 0 when standing to 1 at full speed
	 * @param age    of the player, for what flickers
	 * @param armor  whether there is a chestplate below it
	 * @param wings  whether there are elytra
	 */
	public record Look(Gear gear, float angle, float power, float age, boolean armor, boolean wings) {
	}

	WornGearLayer(RenderLayerParent<AvatarRenderState, PlayerModel> renderer) {
		super(renderer);
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, AvatarRenderState state, float yRot, float xRot) {
		Look look = state.getData(LOOK);

		if (look == null || state.isInvisible) {
			return;
		}

		poseStack.pushPose();
		this.getParentModel().root().translateAndRotate(poseStack);
		this.getParentModel().body.translateAndRotate(poseStack);
		// Models of players are upside down
		poseStack.rotateDegrees(Axis.ZP, 180.0F);

		switch (look.gear) {
			case GALEDRIVE -> galedrive(look, poseStack, collector, lightCoords, state.outlineColor);
		}

		poseStack.popPose();
	}

	private static void galedrive(Look look, PoseStack poseStack, SubmitNodeCollector collector, int light, int outline) {
		poseStack.pushPose();

		if (look.armor) {
			poseStack.scale(1.24F, 1.06F, 1.5F);
		}

		PrismMeshRenderer.submitWorn("galedrive_straps", WHITE, poseStack, collector, light, outline);
		poseStack.popPose();

		poseStack.translate(0.0F, 0.0F, look.wings ? 0.165F : look.armor ? 0.065F : 0.0F);
		float beat = 0.84F + 0.16F * Mth.sin(look.age * 0.09F);
		PrismMeshRenderer.submitWorn("galedrive", ARGB.srgbLerp(Math.max(beat, look.power), 0x6FA8A8, WHITE) & WHITE, poseStack, collector, light, outline);

		for (int side = -1; side <= 1; side += 2) {
			poseStack.pushPose();
			poseStack.translate(MIDDLE.x * side, MIDDLE.y, MIDDLE.z);
			poseStack.rotate(new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), new Vector3f(EXHAUST.x * side, EXHAUST.y, EXHAUST.z)));
			fan(FAN, look.angle * side, 1.0F, poseStack, collector, light, outline);
			fan(INTAKE, look.angle * side, -1.0F, poseStack, collector, light, outline);

			// Two waves that never meet at the same time
			float flicker = 1.0F + 0.09F * Mth.sin(look.age * 2.3F + side) + 0.05F * Mth.sin(look.age * 3.7F);
			float length = (0.1F + 0.66F * look.power) * flicker;
			float width = 0.55F + 0.45F * look.power;
			poseStack.translate(0.0F, NOZZLE - 0.06F * (1.0F - look.power), 0.0F);
			poseStack.scale(width, length, width);
			PrismMeshRenderer.submitWorn("galedrive_jet", WHITE, poseStack, collector, LightCoordsUtil.FULL_BRIGHT, 0);
			poseStack.popPose();
		}
	}

	/** @param way 1 for the one in the nozzle, -1 for the one at the front */
	private static void fan(float at, float angle, float way, PoseStack poseStack, SubmitNodeCollector collector, int light, int outline) {
		poseStack.pushPose();
		poseStack.translate(0.0F, at, 0.0F);

		if (way < 0.0F) {
			poseStack.rotateDegrees(Axis.XP, 180.0F);
		}

		poseStack.rotate(new Quaternionf().rotationY(angle));
		PrismMeshRenderer.submitWorn("galedrive_fan", WHITE, poseStack, collector, light, outline);
		poseStack.popPose();
	}
}
