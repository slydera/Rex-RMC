package io.github.slydera.rex.client.loom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.OverShaders;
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
 * The view of the world behind a gate, seen from one side. It is no flat picture. What is painted on the surface depends
 * on where the camera is, so that sky, island and mist float at their own distances behind the gate, as if through a
 * window. Threads of light swirl in from the rim. Shader packs would burn it out, so with one it is drawn on top of their
 * picture.
 *
 * @param open how much of the opening it fills, from 0 to 1
 */
record GateView(MineWorld world, float open, float side, Vector3f camera, float seconds) {
	private static final Identifier THREADS = RexMod.id("textures/gui/loom/threads.png");
	private static final Identifier MIST = RexMod.id("textures/gui/loom/mist.png");
	private static final float MIDDLE_Y = (float) WorldGateBlockEntity.RING_Y;
	/** A little more than the opening, so that its edge is hidden in the ring. */
	private static final float RADIUS = 1.5F;
	private static final float FLOOR = 0.06F;
	private static final int RINGS = 12;
	private static final int STEPS = 48;
	/** Closer than this, the view would run off its pictures. */
	private static final float CLOSEST = 0.7F;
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
		Identifier island = RexMod.id("textures/gui/worlds/" + this.world.id + ".png");
		float bob = Mth.sin(this.seconds * 0.7F) * 0.12F;
		int accent = WorldGateRenderer.bright(this.world.rgb);
		// All of it is white for a moment when the gate opens
		float flash = 1.0F - this.open;

		this.layer(poseStack, collector, sky, false, 0.0F, (ring, angle) -> 0xFFFFFFFF, this.far(11.0F, 21.0F, 1.6F, this.seconds * 0.0015F, false));
		this.layer(poseStack, collector.order(1), island, true, 0.01F, (ring, angle) -> 0xFFFFFFFF, this.far(4.6F, 6.5F, 0.35F + bob, 0.0F, true));
		this.layer(poseStack, collector.order(2), MIST, true, 0.02F, (ring, angle) -> 0x90FFFFFF, this.far(3.4F, 7.0F, -2.7F, this.seconds * 0.012F, false));
		this.layer(poseStack, collector.order(3), MIST, true, 0.03F, (ring, angle) -> 0x50FFFFFF, this.far(1.6F, 4.4F, -1.9F, 0.4F - this.seconds * 0.02F, false));
		this.layer(poseStack, collector.order(4), THREADS, true, 0.04F, (ring, angle) -> glow(ring * ring * ring * 0.95F, accent),
				(x, y, ring, turn) -> new float[] {turn * 2.0F + ring * 0.55F - this.seconds * 0.035F, ring * 0.9F + this.seconds * 0.09F});
		this.layer(poseStack, collector.order(5), THREADS, true, 0.05F, (ring, angle) -> glow(Mth.square(Mth.square(ring)) * 0.9F, WARM),
				(x, y, ring, turn) -> new float[] {turn * 3.0F + ring * 0.8F - this.seconds * 0.06F, 0.5F + ring * 0.7F + this.seconds * 0.13F});
		this.layer(poseStack, collector.order(6), WorldGateRenderer.WHITE, true, 0.06F, (ring, angle) -> {
			float rim = Mth.square(Math.max(0.0F, (ring - 0.72F) / 0.28F));
			return ARGB.color(Math.clamp(rim * 0.55F + flash, 0.0F, 1.0F), ARGB.srgbLerp(flash, accent, 0xFFFFFF));
		}, (x, y, ring, turn) -> new float[] {0.5F, 0.5F});
	}

	private static int glow(float alpha, int color) {
		return ARGB.color(alpha, color);
	}

	/**
	 * A picture behind the gate.
	 *
	 * @param distance how far behind it
	 * @param size     of the whole picture there
	 * @param height   of its middle there
	 * @param drift    how far it has moved to the side, in pictures. It repeats, unless it is a single thing
	 */
	private Place far(float distance, float size, float height, float drift, boolean single) {
		float reach = distance / Math.max(Math.abs(this.camera.z), CLOSEST);
		// A single thing follows the camera a bit, so that it can also be seen from the side
		float eye = single ? this.camera.x * 0.45F : this.camera.x;
		return (x, y, ring, turn) -> {
			// Where the line from the camera through this point meets the picture
			float u = 0.5F + (x + (x - eye) * reach) * this.side / size + drift;
			float v = 0.5F - (y + (y - this.camera.y) * reach - height) / size;
			return new float[] {single ? Math.clamp(u, 0.0F, 1.0F) : u, Math.clamp(v, 0.004F, 0.996F)};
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
