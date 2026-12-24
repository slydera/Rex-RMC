package io.github.slydera.rex.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * The badge, the ring and the plate under the text of the {@link ChargeCircle}, drawn as thin ring segments whose edges fade out over one pixel
 * of the screen, so that they are smooth at every GUI scale.
 *
 * @param plateHalf half the width of the plate
 * @param plateY    from the middle of the circle to the middle of the plate
 * @param pixel    size of a screen pixel in GUI pixels
 * @param progress how much of the ring is filled, clockwise from the top
 * @param hue      turns by which the rainbow is moved along the ring
 * @param glow     strength of the light around the ring
 */
record ChargeCircleShape(
		Matrix3x2fc pose, int x, int y, float plateHalf, float plateY, float pixel, float progress, float hue, float glow, float opacity, ScreenRectangle bounds
) implements GuiElementRenderState {
	private static final int SEGMENTS = 72;
	private static final int CAP_SEGMENTS = 10;
	private static final float TURN = Mth.TWO_PI;

	private static final float RING_INNER = 21.5F;
	private static final float RING_OUTER = 25.0F;
	private static final float RING_MIDDLE = (RING_INNER + RING_OUTER) / 2.0F;
	private static final float RING_HALF = (RING_OUTER - RING_INNER) / 2.0F;
	private static final float RIM = 26.0F;
	private static final float REACH = 38.0F;
	/** Half of it. */
	private static final float PLATE_HEIGHT = 8.0F;

	private static final int[] RAINBOW = {0xFF4B5C, 0xFF9838, 0xFFE348, 0x55F07E, 0x3FD6FF, 0x5B7BFF, 0xA259FF, 0xFF58C6};

	ChargeCircleShape(Matrix3x2fc pose, int x, int y, float plateHalf, float plateY, float pixel, float progress, float hue, float glow, float opacity) {
		this(pose, x, y, plateHalf, plateY, pixel, progress, hue, glow, opacity, new ScreenRectangle(
				x - Math.max((int) REACH, Mth.ceil(plateHalf) + 1), y - (int) REACH,
				2 * Math.max((int) REACH, Mth.ceil(plateHalf) + 1), (int) REACH + Mth.ceil(plateY + PLATE_HEIGHT)
		).transformMaxBounds(pose));
	}

	@Override
	public void buildVertices(VertexConsumer buffer) {
		this.plate(buffer);
		// Shadow, dark glass and its rim
		ring(buffer, RIM - 1.0F, RIM + 5.0F, 0x70000000, 0x00000000);
		ring(buffer, 0.0F, 13.0F, 0xD9241440, 0xDC180D2E);
		ring(buffer, 13.0F, RING_INNER, 0xDC180D2E, 0xE80A0615);
		ring(buffer, RING_INNER, RIM, 0xF0080410, 0xF0080410);
		this.softRing(buffer, RING_INNER, RING_OUTER, 0xFF2A1C48);
		this.shine(buffer);

		if (this.glow > 0.01F) {
			this.arc(buffer, 1.0F, RING_OUTER, 30.0F, 0.5F * this.glow, 0.16F * this.glow);
			this.arc(buffer, 1.0F, 30.0F, REACH, 0.16F * this.glow, 0.0F);
			this.arc(buffer, 1.0F, 14.0F, RING_INNER, 0.0F, 0.35F * this.glow);
		}

		if (this.progress > 0.0005F) {
			this.progress(buffer);
		}
	}

	private void plate(VertexConsumer buffer) {
		float straight = this.plateHalf - PLATE_HEIGHT;
		int face = 0xC80C0719;
		int rim = 0xB0584088;
		int clear = rim & 0xFFFFFF;
		float inside = PLATE_HEIGHT - 0.6F;

		for (int side = -1; side <= 1; side += 2) {
			float start = side > 0 ? 0.0F : TURN / 2.0F;

			for (int i = 0; i < CAP_SEGMENTS; i++) {
				float from = start + TURN / 2.0F * i / CAP_SEGMENTS;
				float to = start + TURN / 2.0F * (i + 1) / CAP_SEGMENTS;
				this.band(buffer, side * straight, this.plateY, from, to, 0.0F, inside, face, face, face, face);
				this.band(buffer, side * straight, this.plateY, from, to, inside, PLATE_HEIGHT, rim, rim, rim, rim);
				this.band(buffer, side * straight, this.plateY, from, to, PLATE_HEIGHT, PLATE_HEIGHT + this.pixel, rim, rim, clear, clear);
			}

			this.strip(buffer, straight, side * PLATE_HEIGHT, side * inside, rim, rim);
			this.strip(buffer, straight, side * (PLATE_HEIGHT + this.pixel), side * PLATE_HEIGHT, clear, rim);
		}

		this.strip(buffer, straight, -inside, inside, face, face);
	}

	/** The straight part of the plate between two heights. */
	private void strip(VertexConsumer buffer, float half, float from, float to, int fromColor, int toColor) {
		float middle = this.y + this.plateY;
		float top = middle + Math.min(from, to);
		float bottom = middle + Math.max(from, to);
		int topColor = from < to ? fromColor : toColor;
		int bottomColor = from < to ? toColor : fromColor;
		this.vertex(buffer, this.x - half, top, topColor);
		this.vertex(buffer, this.x - half, bottom, bottomColor);
		this.vertex(buffer, this.x + half, bottom, bottomColor);
		this.vertex(buffer, this.x + half, top, topColor);
	}

	private void progress(VertexConsumer buffer) {
		float end = Math.min(this.progress, 1.0F);
		// Light that the ring casts on the glass
		this.arc(buffer, end, RING_INNER - 4.0F, RING_INNER, 0.0F, 0.28F);
		this.arc(buffer, end, RING_OUTER, RING_OUTER + 3.0F, 0.30F, 0.0F);

		this.arc(buffer, end, RING_INNER - this.pixel, RING_INNER, 0.0F, 1.0F);
		this.arc(buffer, end, RING_INNER, RING_OUTER, 1.0F, 1.0F);
		this.arc(buffer, end, RING_OUTER, RING_OUTER + this.pixel, 1.0F, 0.0F);

		if (end < 1.0F) {
			this.cap(buffer, 0.0F, TURN / 2.0F);
			this.cap(buffer, end, 0.0F);
		}

		// A bright line along the middle, as in a neon tube
		this.whiteArc(buffer, end, RING_MIDDLE - 1.1F, RING_MIDDLE, 0.0F, 0.5F);
		this.whiteArc(buffer, end, RING_MIDDLE, RING_MIDDLE + 1.1F, 0.5F, 0.0F);

		if (end < 1.0F) {
			float angle = end * TURN;
			float headX = Mth.sin(angle) * RING_MIDDLE;
			float headY = -Mth.cos(angle) * RING_MIDDLE;
			int light = ARGB.srgbLerp(0.55F, this.rainbow(end), 0xFFFFFF);

			for (int i = 0; i < CAP_SEGMENTS * 2; i++) {
				float from = TURN * i / (CAP_SEGMENTS * 2);
				float to = TURN * (i + 1) / (CAP_SEGMENTS * 2);
				this.band(buffer, headX, headY, from, to, 0.0F, 1.3F, 0xFFFFFFFF, 0xFFFFFFFF, 0xE6FFFFFF, 0xE6FFFFFF);
				this.band(buffer, headX, headY, from, to, 1.3F, 5.0F, light | 0xB0000000, light | 0xB0000000, light & 0xFFFFFF, light & 0xFFFFFF);
			}
		}
	}

	/** A half circle that rounds off an end of the ring. */
	private void cap(VertexConsumer buffer, float turns, float turned) {
		float angle = turns * TURN;
		float capX = Mth.sin(angle) * RING_MIDDLE;
		float capY = -Mth.cos(angle) * RING_MIDDLE;
		int solid = this.rainbow(turns) | 0xFF000000;
		int clear = solid & 0xFFFFFF;

		for (int i = 0; i < CAP_SEGMENTS; i++) {
			// From outside the ring over its end to the inside
			float from = angle + turned + TURN / 2.0F * i / CAP_SEGMENTS;
			float to = angle + turned + TURN / 2.0F * (i + 1) / CAP_SEGMENTS;
			this.band(buffer, capX, capY, from, to, 0.0F, RING_HALF, solid, solid, solid, solid);
			this.band(buffer, capX, capY, from, to, RING_HALF, RING_HALF + this.pixel, solid, solid, clear, clear);
		}
	}

	/** Light from above on the glass and its rim. */
	private void shine(VertexConsumer buffer) {
		for (int i = 0; i < SEGMENTS; i++) {
			float from = TURN * i / SEGMENTS;
			float to = TURN * (i + 1) / SEGMENTS;
			int rimFrom = rimColor(from);
			int rimTo = rimColor(to);
			this.band(buffer, 0.0F, 0.0F, from, to, RIM - 0.6F, RIM, rimFrom & 0xFFFFFF, rimTo & 0xFFFFFF, rimFrom, rimTo);
			this.band(buffer, 0.0F, 0.0F, from, to, RIM, RIM + this.pixel, rimFrom, rimTo, rimFrom & 0xFFFFFF, rimTo & 0xFFFFFF);

			int shineFrom = ARGB.color(0.17F * Math.max(0.0F, Mth.cos(from)), 0xD9C8FF);
			int shineTo = ARGB.color(0.17F * Math.max(0.0F, Mth.cos(to)), 0xD9C8FF);
			this.band(buffer, 0.0F, 0.0F, from, to, 9.0F, RING_INNER - 1.0F, 0x00D9C8FF, 0x00D9C8FF, shineFrom, shineTo);
		}
	}

	private static int rimColor(float angle) {
		float light = 0.5F + 0.5F * Mth.cos(angle);
		return ARGB.srgbLerp(light, 0xFF3A2766, 0xFFA98BEA);
	}

	private void ring(VertexConsumer buffer, float inner, float outer, int innerColor, int outerColor) {
		for (int i = 0; i < SEGMENTS; i++) {
			this.band(buffer, 0.0F, 0.0F, TURN * i / SEGMENTS, TURN * (i + 1) / SEGMENTS, inner, outer, innerColor, innerColor, outerColor, outerColor);
		}
	}

	private void softRing(VertexConsumer buffer, float inner, float outer, int color) {
		this.ring(buffer, inner - this.pixel, inner, color & 0xFFFFFF, color);
		this.ring(buffer, inner, outer, color, color);
		this.ring(buffer, outer, outer + this.pixel, color, color & 0xFFFFFF);
	}

	/** Part of a rainbow ring, from the top to {@code end} turns. */
	private void arc(VertexConsumer buffer, float end, float inner, float outer, float innerAlpha, float outerAlpha) {
		for (int i = 0; i < SEGMENTS && i < end * SEGMENTS; i++) {
			float from = (float) i / SEGMENTS;
			float to = Math.min((float) (i + 1) / SEGMENTS, end);
			int fromColor = this.rainbow(from);
			int toColor = this.rainbow(to);
			this.band(
					buffer, 0.0F, 0.0F, from * TURN, to * TURN, inner, outer,
					ARGB.color(innerAlpha, fromColor), ARGB.color(innerAlpha, toColor), ARGB.color(outerAlpha, fromColor), ARGB.color(outerAlpha, toColor)
			);
		}
	}

	private void whiteArc(VertexConsumer buffer, float end, float inner, float outer, float innerAlpha, float outerAlpha) {
		int innerColor = ARGB.white(innerAlpha);
		int outerColor = ARGB.white(outerAlpha);

		for (int i = 0; i < SEGMENTS && i < end * SEGMENTS; i++) {
			float to = Math.min((float) (i + 1) / SEGMENTS, end);
			this.band(buffer, 0.0F, 0.0F, TURN * i / SEGMENTS, to * TURN, inner, outer, innerColor, innerColor, outerColor, outerColor);
		}
	}

	private int rainbow(float turns) {
		float place = Mth.frac(turns - this.hue) * RAINBOW.length;
		int index = Math.min((int) place, RAINBOW.length - 1);
		return ARGB.srgbLerp(place - index, RAINBOW[index], RAINBOW[(index + 1) % RAINBOW.length]) & 0xFFFFFF;
	}

	/** A piece of a ring around a point relative to the middle. Angles run clockwise from the top. */
	private void band(
			VertexConsumer buffer, float centerX, float centerY, float from, float to, float inner, float outer,
			int innerFrom, int innerTo, int outerFrom, int outerTo
	) {
		float fromX = Mth.sin(from);
		float fromY = -Mth.cos(from);
		float toX = Mth.sin(to);
		float toY = -Mth.cos(to);
		float left = this.x + centerX;
		float top = this.y + centerY;
		this.vertex(buffer, left + fromX * outer, top + fromY * outer, outerFrom);
		this.vertex(buffer, left + fromX * inner, top + fromY * inner, innerFrom);
		this.vertex(buffer, left + toX * inner, top + toY * inner, innerTo);
		this.vertex(buffer, left + toX * outer, top + toY * outer, outerTo);
	}

	private void vertex(VertexConsumer buffer, float vertexX, float vertexY, int color) {
		buffer.addVertexWith2DPose(this.pose, vertexX, vertexY).setColor(ARGB.multiplyAlpha(color, this.opacity));
	}

	@Override
	public RenderPipeline pipeline() {
		return RenderPipelines.GUI;
	}

	@Override
	public TextureSetup textureSetup() {
		return TextureSetup.noTexture();
	}

	@Override
	public @Nullable ScreenRectangle scissorArea() {
		return null;
	}
}
