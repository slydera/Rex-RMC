package io.github.slydera.rex.client.loom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.OverShaders;
import io.github.slydera.rex.client.PrismMesh;
import io.github.slydera.rex.client.PrismMeshes;
import io.github.slydera.rex.client.ShaderPacks;
import io.github.slydera.rex.loom.WorldGateBlockEntity;
import io.github.slydera.rex.mine.MineWorld;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * The view of the world behind a gate, seen from one side: a sky, a bank of clouds and a landscape, each at its own
 * distance, as if through a window. Threads of light swirl along the rim. Shader packs would burn it out, so with one it is
 * drawn on top of their picture.
 *
 * @param open how much of the opening it fills, from 0 to 1
 */
record GateView(MineWorld world, float open, float side, Vector3f camera, float seconds) {
	private static final Identifier THREADS = RexMod.id("textures/gui/loom/threads.png");
	private static final Identifier MIST = RexMod.id("textures/gui/loom/mist.png");
	static final float MIDDLE_Y = (float) WorldGateBlockEntity.RING_Y;
	/** A little more than the opening, so that its edge is hidden in the ring. */
	static final float RADIUS = 1.5F;
	private static final float FLOOR = 0.06F;
	private static final int RINGS = 12;
	private static final int STEPS = 48;
	/** Closer than this, the view would run off its pictures. */
	static final float CLOSEST = 0.7F;
	private static final int WARM = 0xFFF0B8;

	private interface Paint {
		/** @param ring from 0 in the middle to 1 at the edge */
		int color(float ring, float angle);
	}

	/** Where on its picture a point of the surface is. */
	private interface Place {
		float[] uv(float x, float y, float ring, float turn);
	}

	void submit(PoseStack poseStack, SubmitNodeCollector collector) {
		Identifier sky = RexMod.id("textures/gui/loom/sky_" + this.world.id + ".png");
		PrismMesh landscape = PrismMeshes.get("world_view_" + this.world.id);
		int accent = WorldGateRenderer.bright(this.world.rgb);
		// All of it is white for a moment when the gate opens
		float flash = 1.0F - this.open;

		this.layer(poseStack, collector, sky, false, 0.0F, (ring, angle) -> 0xFFFFFFFF, this.far(60.0F, 80.0F, 11.0F, this.seconds * 0.0006F));
		this.layer(poseStack, collector.order(1), MIST, true, 0.004F, (ring, angle) -> 0x90FFFFFF, this.far(45.0F, 60.0F, -8.0F, this.seconds * 0.003F));

		if (landscape != null) {
			draw(poseStack, collector.order(2), RenderTypes.beaconBeam(WorldGateRenderer.WHITE, false), (pose, buffer) -> new GateScene(pose, buffer, this).draw(landscape));
		}

		this.layer(poseStack, collector.order(3), THREADS, true, 0.09F, (ring, angle) -> glow(Mth.square(Mth.square(ring)) * ring * 0.75F, accent),
				(x, y, ring, turn) -> new float[] {turn * 2.0F + ring * 0.55F - this.seconds * 0.035F, ring * 0.9F + this.seconds * 0.09F});
		this.layer(poseStack, collector.order(4), THREADS, true, 0.095F, (ring, angle) -> glow(Mth.cube(Mth.square(ring)) * 0.8F, WARM),
				(x, y, ring, turn) -> new float[] {turn * 3.0F + ring * 0.8F - this.seconds * 0.06F, 0.5F + ring * 0.7F + this.seconds * 0.13F});
		this.layer(poseStack, collector.order(5), WorldGateRenderer.WHITE, true, 0.1F, (ring, angle) -> {
			float rim = Mth.square(Math.max(0.0F, (ring - 0.78F) / 0.22F));
			return ARGB.color(Math.clamp(rim * 0.4F + flash, 0.0F, 1.0F), ARGB.srgbLerp(flash, accent, 0xFFFFFF));
		}, (x, y, ring, turn) -> new float[] {0.5F, 0.5F});
	}

	private static int glow(float alpha, int color) {
		return ARGB.color(alpha, color);
	}

	/**
	 * A picture behind the gate, which repeats to the sides.
	 *
	 * @param distance how far behind it
	 * @param size     of the whole picture there
	 * @param height   of its middle there
	 * @param drift    how far it has moved to the side, in pictures
	 */
	private Place far(float distance, float size, float height, float drift) {
		float reach = distance / Math.max(Math.abs(this.camera.z), CLOSEST);
		return (x, y, ring, turn) -> {
			// Where the line from the camera through this point meets the picture
			float u = 0.5F + (x + (x - this.camera.x) * reach) * this.side / size + drift;
			float v = 0.5F - (y + (y - this.camera.y) * reach - height) / size;
			return new float[] {u, Math.clamp(v, 0.004F, 0.996F)};
		};
	}

	/** @param lift how far in front of the others this layer is */
	private void layer(PoseStack poseStack, OrderedSubmitNodeCollector collector, Identifier picture, boolean translucent, float lift, Paint paint, Place place) {
		draw(poseStack, collector, RenderTypes.beaconBeam(picture, translucent), (pose, buffer) -> {
			for (int ring = 0; ring < RINGS; ring++) {
				for (int i = 0; i < STEPS; i++) {
					// Counterclockwise for whoever looks at it
					int from = this.side > 0.0F ? i : i + 1;
					int to = this.side > 0.0F ? i + 1 : i;
					this.vertex(pose, buffer, ring, from, lift, paint, place);
					this.vertex(pose, buffer, ring + 1, from, lift, paint, place);
					this.vertex(pose, buffer, ring + 1, to, lift, paint, place);
					this.vertex(pose, buffer, ring, to, lift, paint, place);
				}
			}
		});
	}

	private void vertex(PoseStack.Pose pose, VertexConsumer buffer, int ring, int step, float lift, Paint paint, Place place) {
		float turn = (float) step / STEPS;
		float angle = turn * Mth.TWO_PI;
		float up = Mth.sin(angle);
		// The ring stands a bit deeper than the floor
		float edge = up < 0.0F ? Math.min(RADIUS, (MIDDLE_Y - FLOOR) / -up) : RADIUS;
		float part = (float) ring / RINGS;
		float x = Mth.cos(angle) * edge * part * this.open;
		float y = MIDDLE_Y + up * edge * part * this.open;
		float[] uv = place.uv(x, y, part, turn);
		buffer.addVertex(pose, x, y, lift * this.side)
				.setColor(paint.color(part, angle))
				.setUv(uv[0], uv[1])
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(LightCoordsUtil.FULL_BRIGHT)
				.setNormal(pose, 0.0F, 0.0F, this.side);
	}

	static void draw(PoseStack poseStack, OrderedSubmitNodeCollector collector, RenderType type, SubmitNodeCollector.CustomGeometryRenderer renderer) {
		if (ShaderPacks.inUse()) {
			OverShaders.submit(poseStack, type, renderer);
		} else {
			collector.submitCustomGeometry(poseStack, type, renderer);
		}
	}
}
