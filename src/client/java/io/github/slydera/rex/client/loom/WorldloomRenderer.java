package io.github.slydera.rex.client.loom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.slydera.rex.client.PrismMeshRenderer;
import io.github.slydera.rex.loom.Worldknot;
import io.github.slydera.rex.loom.WorldloomBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The crystal that floats in the frame of the Worldloom, and its six threads. */
final class WorldloomRenderer implements BlockEntityRenderer<WorldloomBlockEntity, WorldloomRenderer.State> {
	private static final float CRYSTAL_Y = 15.2F / 16.0F;
	private static final float TURN_SECONDS = 8.0F;
	/** How often it turns more than usual while it weaves. */
	private static final int WEAVE_TURNS = 5;

	static final class State extends BlockEntityRenderState {
		private float yaw;
		private float weaving;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(WorldloomBlockEntity loom, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(loom, state, partialTicks, camera, breakProgress);
		state.yaw = loom.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot();
		state.weaving = loom.weaving(partialTicks);
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float seconds = Util.getMillis() % 86_400_000L / 1000.0F;
		// Fast at first, then slower until it is back to normal
		float left = 1.0F - state.weaving;
		float turns = seconds / TURN_SECONDS - left * left * WEAVE_TURNS;
		float pulse = Mth.sin(state.weaving * Mth.PI);

		poseStack.pushPose();
		poseStack.translate(0.5F, 0.0F, 0.5F);
		poseStack.rotateDegrees(Axis.YP, -state.yaw);
		PrismMeshRenderer.submit("worldloom_threads", Worldknot.NATURA.world.rgb, 1.0F, poseStack, collector, state.lightCoords);
		poseStack.translate(0.0F, CRYSTAL_Y + Mth.sin(seconds * 1.6F) * 0.02F, 0.0F);
		poseStack.rotateDegrees(Axis.YP, turns % 1.0F * 360.0F);
		float size = 1.0F + pulse * 0.35F;
		poseStack.scale(size, size, size);
		PrismMeshRenderer.submit("worldloom_core", 0xFFFFFF, 1.0F, poseStack, collector, state.lightCoords);
		poseStack.popPose();
	}
}
