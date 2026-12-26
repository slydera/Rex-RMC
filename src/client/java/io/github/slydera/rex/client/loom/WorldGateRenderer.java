package io.github.slydera.rex.client.loom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.OverShaders;
import io.github.slydera.rex.client.PrismMeshRenderer;
import io.github.slydera.rex.client.ShaderPacks;
import io.github.slydera.rex.loom.WorldGateBlockEntity;
import io.github.slydera.rex.mine.MineWorld;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Draws a gate: roots that climb into an arch, and in it a view of the world behind. The view is no flat picture. What
 * is painted on the surface depends on where the camera is, so that the island floats far behind the gate, as if through a
 * window. Shader packs would burn it out, so with one it is drawn on top of their picture.
 */
final class WorldGateRenderer implements BlockEntityRenderer<WorldGateBlockEntity, WorldGateRenderer.State> {
	private static final Identifier WHITE = RexMod.id("textures/misc/white.png");
	/** The opening: straight up to this height, then half a circle. */
	private static final float LEG = 1.62F;
	private static final float RADIUS = 1.16F;
	private static final float MIDDLE_Y = 1.35F;
	private static final int RINGS = 10;
	private static final int LEG_STEPS = 6;
	private static final int ARC_STEPS = 24;
	private static final int FLOOR_STEPS = 8;
	private static final float[][] OUTLINE = outline();

	/** How far behind the gate the sky and the island are, and how large their pictures. */
	private static final float SKY_DISTANCE = 16.0F;
	private static final float SKY_SIZE = 34.0F;
	private static final float ISLAND_DISTANCE = 6.0F;
	private static final float ISLAND_SIZE = 8.5F;
	/** The height of the middle of the picture. The island's ground is above it, about at the height of the eyes. */
	private static final float ISLAND_Y = -0.4F;
	/** Closer than this, the view would run off its pictures. */
	private static final float CLOSEST = 0.7F;

	private static final int GREEN = 0x9BF06A;
	private static final int GOLD = 0xFFE9A0;

	static final class State extends BlockEntityRenderState {
		private MineWorld world = MineWorld.NATURA;
		private float yaw;
		private float age;
		/** From the middle of the threshold to the camera, turned like the gate. */
		private final Vector3f camera = new Vector3f();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(WorldGateBlockEntity gate, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(gate, state, partialTicks, camera, breakProgress);
		state.world = gate.knot().world;
		state.yaw = gate.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot();
		state.age = gate.age(partialTicks);
		state.camera.set(camera.subtract(Vec3.atBottomCenterOf(gate.getBlockPos())).toVector3f()).rotateY(state.yaw * Mth.DEG_TO_RAD);
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float grown = Math.clamp(state.age / WorldGateBlockEntity.GROW_TICKS, 0.0F, 1.0F);
		poseStack.pushPose();
		poseStack.translate(0.5F, 0.0F, 0.5F);
		poseStack.rotateDegrees(Axis.YP, -state.yaw);
		PrismMeshRenderer.submit("world_gate_" + state.world.id, 0xFFFFFF, grown * (2.0F - grown), poseStack, collector, state.lightCoords);

		float opening = (state.age - WorldGateBlockEntity.GROW_TICKS) / (WorldGateBlockEntity.OPEN_TICKS - WorldGateBlockEntity.GROW_TICKS);

		if (opening > 0.0F) {
			float open = opening >= 1.0F ? 1.0F : 1.0F - (1.0F - opening) * (1.0F - opening) * (1.0F - opening);
			this.submitView(state, open, poseStack, collector);
		}

		poseStack.popPose();
	}

	private void submitView(State state, float open, PoseStack poseStack, SubmitNodeCollector collector) {
		float seconds = Util.getMillis() % 86_400_000L / 1000.0F;
		float bob = Mth.sin(seconds * 0.7F) * 0.12F;
		float side = state.camera.z < 0.0F ? -1.0F : 1.0F;
		Surface surface = new Surface(open, side, state.camera);
		Identifier sky = RexMod.id("textures/gui/loom/sky_" + state.world.id + ".png");
		Identifier island = RexMod.id("textures/gui/worlds/" + state.world.id + ".png");

		draw(poseStack, collector, RenderTypes.beaconBeam(sky, false), (pose, buffer) ->
				surface.draw(pose, buffer, 0.0F, SKY_DISTANCE, SKY_SIZE, MIDDLE_Y + 2.0F, (ring, angle) -> 0xFFFFFFFF));
		draw(poseStack, collector, RenderTypes.beaconBeam(island, true), (pose, buffer) ->
				surface.draw(pose, buffer, 0.012F, ISLAND_DISTANCE, ISLAND_SIZE, ISLAND_Y + bob, (ring, angle) -> 0xFFFFFFFF));
		// A film of light that swirls slowly, brighter at the rim. All of it is white for a moment when the gate opens
		draw(poseStack, collector.order(1), RenderTypes.beaconBeam(WHITE, true), (pose, buffer) ->
				surface.draw(pose, buffer, 0.024F, 0.0F, 1.0F, 0.0F, (ring, angle) -> {
					float swirl = 0.5F + 0.5F * Mth.sin(angle * 3.0F + ring * 7.0F - seconds * 1.6F);
					float rim = ring * ring * ring * ring;
					float alpha = 0.03F + 0.1F * swirl * ring + rim * (0.45F + 0.35F * swirl);
					int color = ARGB.srgbLerp(swirl, GREEN, GOLD);
					return ARGB.color(Math.min(1.0F, alpha + (1.0F - open) * 0.9F), ARGB.srgbLerp(1.0F - open, color, 0xFFFFFF));
				}));
	}

	private static void draw(PoseStack poseStack, OrderedSubmitNodeCollector collector, RenderType type, SubmitNodeCollector.CustomGeometryRenderer renderer) {
		if (ShaderPacks.inUse()) {
			OverShaders.submit(poseStack, type, renderer);
		} else {
			collector.submitCustomGeometry(poseStack, type, renderer);
		}
	}

	/** The opening of the gate, seen from one side. */
	private record Surface(float open, float side, Vector3f camera) {
		private interface Paint {
			/** @param ring from 0 in the middle to 1 at the edge */
			int color(float ring, float angle);
		}

		/**
		 * @param lift     how far in front of the others this layer is
		 * @param distance how far behind the gate the picture seems to be
		 * @param size     of the whole picture there
		 * @param height   of its middle there
		 */
		private void draw(PoseStack.Pose pose, VertexConsumer buffer, float lift, float distance, float size, float height, Paint paint) {
			for (int ring = 0; ring < RINGS; ring++) {
				for (int i = 0; i < OUTLINE.length; i++) {
					// Counterclockwise for whoever looks at it
					int from = this.side > 0.0F ? i : (i + 1) % OUTLINE.length;
					int to = this.side > 0.0F ? (i + 1) % OUTLINE.length : i;
					this.vertex(pose, buffer, ring, from, lift, distance, size, height, paint);
					this.vertex(pose, buffer, ring + 1, from, lift, distance, size, height, paint);
					this.vertex(pose, buffer, ring + 1, to, lift, distance, size, height, paint);
					this.vertex(pose, buffer, ring, to, lift, distance, size, height, paint);
				}
			}
		}

		private void vertex(PoseStack.Pose pose, VertexConsumer buffer, int ring, int index, float lift, float distance, float size, float height, Paint paint) {
			float part = (float) ring / RINGS;
			float x = OUTLINE[index][0] * part * this.open;
			float y = MIDDLE_Y + (OUTLINE[index][1] - MIDDLE_Y) * part * this.open;
			// Where the line from the camera through this point meets the picture
			float reach = distance / Math.max(Math.abs(this.camera.z), CLOSEST);
			float seenX = x + (x - this.camera.x) * reach;
			float seenY = y + (y - this.camera.y) * reach;
			float u = Math.clamp(0.5F + seenX * this.side / size, 0.0F, 1.0F);
			float v = Math.clamp(0.5F - (seenY - height) / size, 0.0F, 1.0F);
			buffer.addVertex(pose, x, y, lift * this.side)
					.setColor(paint.color(part, OUTLINE[index][2]))
					.setUv(u, v)
					.setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(LightCoordsUtil.FULL_BRIGHT)
					.setNormal(pose, 0.0F, 0.0F, this.side);
		}
	}

	/** x, y and the angle around the middle, counterclockwise as seen from the front. */
	private static float[][] outline() {
		int steps = FLOOR_STEPS + LEG_STEPS * 2 + ARC_STEPS;
		float[][] points = new float[steps][];

		for (int i = 0; i < steps; i++) {
			float x;
			float y;

			if (i < FLOOR_STEPS) {
				x = Mth.lerp((float) i / FLOOR_STEPS, -RADIUS, RADIUS);
				y = 0.01F;
			} else if (i < FLOOR_STEPS + LEG_STEPS) {
				x = RADIUS;
				y = LEG * (i - FLOOR_STEPS) / LEG_STEPS;
			} else if (i < FLOOR_STEPS + LEG_STEPS + ARC_STEPS) {
				float angle = Mth.PI * (i - FLOOR_STEPS - LEG_STEPS) / ARC_STEPS;
				x = Mth.cos(angle) * RADIUS;
				y = LEG + Mth.sin(angle) * RADIUS;
			} else {
				x = -RADIUS;
				y = LEG * (steps - i) / LEG_STEPS;
			}

			points[i] = new float[] {x, y, (float) Mth.atan2(y - MIDDLE_Y, x)};
		}

		return points;
	}

	/** The gate is larger than its block, which may be out of sight while the crown isn't. */
	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}

	@Override
	public int getViewDistance() {
		return 96;
	}
}
