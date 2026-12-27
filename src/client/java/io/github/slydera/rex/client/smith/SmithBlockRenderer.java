package io.github.slydera.rex.client.smith;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.slydera.rex.client.PrismMeshRenderer;
import io.github.slydera.rex.smith.SmithBlock;
import io.github.slydera.rex.smith.SmithBlockEntity;
import io.github.slydera.rex.smith.SmithBlocks;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Draws the signs of the blacksmith's house and what stands and hangs in it. */
final class SmithBlockRenderer implements BlockEntityRenderer<SmithBlockEntity, SmithBlockRenderer.State> {
	/** The signs show the way, so they have to be there from afar. */
	private static final int VIEW_DISTANCE = 192;

	static final class State extends BlockEntityRenderState {
		private String mesh = "";
		private float yaw;
	}

	static void init() {
		BlockEntityRenderers.register(SmithBlocks.ENTITY, context -> new SmithBlockRenderer());
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(SmithBlockEntity block, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(block, state, partialTicks, camera, breakProgress);
		state.mesh = ((SmithBlock) block.getBlockState().getBlock()).mesh;
		state.yaw = SmithBlock.yaw(block.getBlockState());
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		poseStack.translate(0.5F, 0.0F, 0.5F);
		poseStack.rotateDegrees(Axis.YP, -state.yaw);
		PrismMeshRenderer.submit(state.mesh, 0xFFFFFF, 1.0F, poseStack, collector, state.lightCoords);
		poseStack.popPose();
	}

	/** Most of them are much larger than their block, and would vanish as soon as the block itself is out of view. */
	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}

	@Override
	public int getViewDistance() {
		return VIEW_DISTANCE;
	}
}
