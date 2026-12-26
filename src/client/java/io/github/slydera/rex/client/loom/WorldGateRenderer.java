package io.github.slydera.rex.client.loom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.PrismMeshRenderer;
import io.github.slydera.rex.loom.WorldGateBlockEntity;
import io.github.slydera.rex.loom.Worldknot;
import io.github.slydera.rex.mine.MineWorld;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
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
 * Draws a gate and how it opens. The knot rises and hovers, while the ring grows around it from the ground up. Each gem
 * that appears sends a ray of its colour to the knot. Then the knot flies to its place on top, and in a flash the way is
 * open. The times are in {@link WorldGateBlockEntity}, and the shapes come from art/worldloom/gate.py.
 */
final class WorldGateRenderer implements BlockEntityRenderer<WorldGateBlockEntity, WorldGateRenderer.State> {
	static final Identifier WHITE = RexMod.id("textures/misc/white.png");
	private static final Identifier GLOW = RexMod.id("textures/gui/loom/glow.png");

	private static final float MIDDLE_Y = (float) WorldGateBlockEntity.RING_Y;
	/** Where the knot sits in the end, and how large it is there. */
	private static final float TOP_Y = 3.96F;
	private static final float TOP_SIZE = 1.2F;
	/** The angles of the gems in the ring, in the order of the threads, and which pair each is in. */
	private static final float[] GEMS = {135.0F, 45.0F, 9.0F, -27.0F, 207.0F, 171.0F};
	private static final int[] PAIRS = {2, 2, 1, 0, 0, 1};
	private static final float GEM_RADIUS = 1.735F;
	private static final int MOTES = 18;
	private static final int WARM = 0xFFF0B8;

	static final class State extends BlockEntityRenderState {
		private Worldknot knot = Worldknot.NATURA;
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
		state.knot = gate.knot();
		state.yaw = gate.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot();
		state.age = gate.age(partialTicks);
		state.camera.set(camera.subtract(Vec3.atBottomCenterOf(gate.getBlockPos())).toVector3f()).rotateY(state.yaw * Mth.DEG_TO_RAD);
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		MineWorld world = state.knot.world;
		float seconds = Util.getMillis() % 86_400_000L / 1000.0F;
		float ring = part(state.age, WorldGateBlockEntity.RING_FROM, WorldGateBlockEntity.RING_TO);
		float tree = part(state.age, WorldGateBlockEntity.RING_FROM + 10, WorldGateBlockEntity.TREE_TO);
		float bloom = part(state.age, WorldGateBlockEntity.RING_FROM + 26, WorldGateBlockEntity.SEATED + 4);
		float opening = part(state.age, WorldGateBlockEntity.SEATED, WorldGateBlockEntity.OPEN_TICKS);
		float side = state.camera.z < 0.0F ? -1.0F : 1.0F;
		int accent = bright(world.rgb);
		poseStack.pushPose();
		poseStack.translate(0.5F, 0.0F, 0.5F);
		poseStack.rotateDegrees(Axis.YP, -state.yaw);

		PrismMeshRenderer.submit("world_gate", accent, ring, poseStack, collector, state.lightCoords);
		PrismMeshRenderer.submit("world_gate_" + world.id, 0xFFFFFF, tree, poseStack, collector, state.lightCoords);
		PrismMeshRenderer.submit("world_gate_" + world.id + "_bloom", 0xFFFFFF, bloom, poseStack, collector, state.lightCoords);

		if (opening > 0.0F) {
			float open = 1.0F - Mth.cube(1.0F - opening);
			poseStack.pushPose();
			poseStack.translate(0.0F, MIDDLE_Y, 0.0F);
			poseStack.scale(open, open, 1.0F);
			poseStack.translate(0.0F, -MIDDLE_Y, 0.0F);
			PrismMeshRenderer.submit("world_gate_halo", accent, 1.0F, poseStack, collector, LightCoordsUtil.FULL_BRIGHT);
			poseStack.popPose();
			new GateView(world, open, side, state.camera, seconds).submit(poseStack, collector);
			GateView.draw(poseStack, collector.order(7), RenderTypes.beaconBeam(WHITE, true), (pose, buffer) -> motes(pose, buffer, seconds, accent, open));
		}

		Vector3f knot = this.submitKnot(state, poseStack, collector);
		this.submitLight(state, knot, ring, accent, seconds, side, poseStack, collector);
		poseStack.popPose();
	}

	/** How far a stretch of time has passed, from 0 to 1. */
	private static float part(float age, float from, float to) {
		return Math.clamp((age - from) / (to - from), 0.0F, 1.0F);
	}

	/** The same colour, as light as it can be. */
	static int bright(int rgb) {
		float most = Math.max(ARGB.red(rgb), Math.max(ARGB.green(rgb), ARGB.blue(rgb))) / 255.0F;
		return ARGB.color((int) (ARGB.red(rgb) / most), (int) (ARGB.green(rgb) / most), (int) (ARGB.blue(rgb) / most)) & 0xFFFFFF;
	}

	private static float smooth(float t) {
		return t * t * (3.0F - 2.0F * t);
	}

	/** Draws the knot, and returns where it is. */
	private Vector3f submitKnot(State state, PoseStack poseStack, SubmitNodeCollector collector) {
		float rise = smooth(part(state.age, 0.0F, WorldGateBlockEntity.RING_FROM));
		float fly = smooth(part(state.age, WorldGateBlockEntity.TREE_TO - 10, WorldGateBlockEntity.SEATED));
		float hover = Mth.sin(state.age * 0.2F) * 0.05F * rise * (1.0F - fly);
		// In an arc around the front of the ring, which it would run into otherwise
		Vector3f at = new Vector3f(0.0F, Mth.lerp(fly, Mth.lerp(rise, 0.3F, MIDDLE_Y), TOP_Y) + hover, Mth.sin(fly * Mth.PI) * 0.9F);
		float size = Mth.lerp(fly, Mth.lerp(rise, 0.4F, 1.0F), TOP_SIZE);
		// It turns faster and faster, and ends up straight
		float left = 1.0F - Math.min(1.0F, state.age / WorldGateBlockEntity.SEATED);
		poseStack.pushPose();
		poseStack.translate(at.x, at.y, at.z);
		poseStack.rotateDegrees(Axis.YP, 360.0F * 5.0F * left * (2.0F - left));
		poseStack.scale(size, size, size);
		PrismMeshRenderer.submit("worldknot_" + state.knot.world.id, 0xFFFFFF, 1.0F, poseStack, collector, LightCoordsUtil.FULL_BRIGHT);
		poseStack.popPose();
		return at;
	}

	/** The glow behind the ring, rays from the gems to the knot, and the flash when the way opens. */
	private void submitLight(State state, Vector3f knot, float ring, int accent, float seconds, float side, PoseStack poseStack, SubmitNodeCollector collector) {
		float since = state.age - WorldGateBlockEntity.SEATED;
		float burst = since < 0.0F ? 0.0F : Math.max(0.0F, 1.0F - since / 16.0F);
		float flash = Mth.square(burst);
		float glow = ring * (0.6F + 0.06F * Mth.sin(seconds * 1.7F)) + flash * 0.4F;
		GateView.draw(poseStack, collector, RenderTypes.beaconBeam(GLOW, true), (pose, buffer) -> {
			float size = 3.7F + flash * 3.0F;
			// Behind the gate, for whoever looks at it
			sprite(pose, buffer, 0.0F, MIDDLE_Y + 0.4F, -0.35F * side, size, side, ARGB.color(Math.min(glow, 1.0F), ARGB.srgbLerp(flash, accent, 0xFFFFFF)));
			sprite(pose, buffer, knot.x, knot.y, knot.z - 0.2F * side, 1.0F + flash, side, ARGB.color(0.5F, WARM));
		});

		if (state.age > WorldGateBlockEntity.RING_FROM && since < 6.0F) {
			GateView.draw(poseStack, collector.order(1), RenderTypes.beaconBeam(WHITE, true), (pose, buffer) -> {
				for (int i = 0; i < GEMS.length; i++) {
					float lit = Mth.lerp(WorldGateBlockEntity.GEMS_AT[PAIRS[i]], WorldGateBlockEntity.RING_FROM, WorldGateBlockEntity.RING_TO);
					float reach = part(state.age, lit, lit + 5.0F);
					Vector3f gem = new Vector3f(Mth.cos(GEMS[i] * Mth.DEG_TO_RAD) * GEM_RADIUS, MIDDLE_Y + Mth.sin(GEMS[i] * Mth.DEG_TO_RAD) * GEM_RADIUS, 0.0F);
					float fade = 1.0F - part(since, 0.0F, 6.0F);

					if (reach > 0.0F && fade > 0.0F) {
						int color = state.knot.threads.get(i).rgb();
						Vector3f end = gem.lerp(knot, reach, new Vector3f());
						float width = 0.05F + 0.012F * Mth.sin(state.age * 0.9F + i);
						ray(pose, buffer, gem, end, width * 2.4F, ARGB.color(0.35F * fade, color));
						ray(pose, buffer, gem, end, width, ARGB.color(0.9F * fade, ARGB.srgbLerp(0.5F, color, 0xFFFFFF)));
					}
				}
			});
		}

		if (burst > 0.0F) {
			GateView.draw(poseStack, collector.order(8), RenderTypes.beaconBeam(WHITE, true), (pose, buffer) -> {
				float out = 1.0F - Mth.square(burst);
				wave(pose, buffer, 1.6F + out * 3.6F, 0.75F * burst, flash, accent, false);
				wave(pose, buffer, 1.2F + out * 6.0F, 1.1F * burst, flash, accent, true);
				// A pillar of light into the sky
				float width = 0.15F + 0.75F * burst;

				for (int i = 0; i < 4; i++) {
					float turn = Mth.PI * i / 4.0F;
					float x = Mth.cos(turn) * width;
					float z = Mth.sin(turn) * width;
					int core = ARGB.color(0.6F * flash, 0xFFFFFF);
					int edge = ARGB.color(0.0F, accent);

					for (int half = -1; half <= 1; half += 2) {
						both(pose, buffer, new float[][] {{0, MIDDLE_Y, 0}, {x * half, MIDDLE_Y, z * half}, {x * half, 40, z * half}, {0, 40, 0}}, core, edge, edge, core & 0xFFFFFF);
					}
				}
			});
		}
	}

	/** Small lights that drift out of the gate to both sides. */
	private static void motes(PoseStack.Pose pose, VertexConsumer buffer, float seconds, int accent, float open) {
		for (int i = 0; i < MOTES; i++) {
			float life = (seconds * (0.13F + 0.05F * (i % 3)) + i * 0.618F) % 1.0F;
			float angle = i * 2.4F + life * 1.5F;
			float radius = 0.35F + 0.95F * (i * 0.37F % 1.0F) + life * 0.3F;
			float x = Mth.cos(angle) * radius;
			float y = MIDDLE_Y + Mth.sin(angle) * radius * 0.85F + life * 0.4F;
			float z = (i % 2 == 0 ? 1.0F : -1.0F) * (0.1F + life * 1.5F);
			float size = 0.035F * Mth.sin(life * Mth.PI) * open;
			int color = ARGB.color(0.9F, i % 3 == 0 ? WARM : accent);

			if (y > 0.1F) {
				both(pose, buffer, new float[][] {{x - size, y, z}, {x, y - size * 1.5F, z}, {x + size, y, z}, {x, y + size * 1.5F, z}}, color, color, color, color);
				both(pose, buffer, new float[][] {{x, y, z - size}, {x, y - size * 1.5F, z}, {x, y, z + size}, {x, y + size * 1.5F, z}}, color, color, color, color);
			}
		}
	}

	/** A ring of light that runs outwards, upright or over the ground. */
	private static void wave(PoseStack.Pose pose, VertexConsumer buffer, float radius, float width, float alpha, int accent, boolean flat) {
		int steps = 48;
		int bright = ARGB.color(alpha, 0xFFFFFF);
		int dark = ARGB.color(0.0F, accent);

		for (int i = 0; i < steps; i++) {
			float[][] points = new float[4][];

			for (int k = 0; k < 4; k++) {
				float angle = Mth.TWO_PI * (i + (k == 1 || k == 2 ? 1 : 0)) / steps;
				float r = k < 2 ? radius : Math.max(0.0F, radius - width);
				float a = Mth.cos(angle) * r;
				float b = Mth.sin(angle) * r;
				points[k] = flat ? new float[] {a, 0.12F, b} : new float[] {a, MIDDLE_Y + b, 0.0F};
			}

			both(pose, buffer, points, bright, bright, dark, dark);
		}
	}

	/** A flat ray in the plane of the gate. */
	private static void ray(PoseStack.Pose pose, VertexConsumer buffer, Vector3f from, Vector3f to, float width, int color) {
		Vector3f across = new Vector3f(from.y - to.y, to.x - from.x, 0.0F);

		if (across.lengthSquared() > 1.0E-6F) {
			across.normalize(width / 2.0F);
			both(pose, buffer, new float[][] {{from.x - across.x, from.y - across.y, from.z}, {from.x + across.x, from.y + across.y, from.z},
					{to.x + across.x, to.y + across.y, to.z}, {to.x - across.x, to.y - across.y, to.z}}, color, color, color, color);
		}
	}

	/** A square with the whole picture on it, for whoever looks from that side. */
	private static void sprite(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float size, float side, int color) {
		float right = size * side;
		vertex(pose, buffer, x - right, y - size, z, 0.0F, 1.0F, color);
		vertex(pose, buffer, x + right, y - size, z, 1.0F, 1.0F, color);
		vertex(pose, buffer, x + right, y + size, z, 1.0F, 0.0F, color);
		vertex(pose, buffer, x - right, y + size, z, 0.0F, 0.0F, color);
	}

	/** Four corners, each with its colour, to be seen from the front and from behind. */
	private static void both(PoseStack.Pose pose, VertexConsumer buffer, float[][] points, int... colors) {
		for (int i = 0; i < 8; i++) {
			int k = i < 4 ? i : 7 - i;
			vertex(pose, buffer, points[k][0], points[k][1], points[k][2], 0.5F, 0.5F, colors[k]);
		}
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v, int color) {
		buffer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0.0F, 1.0F, 0.0F);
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
