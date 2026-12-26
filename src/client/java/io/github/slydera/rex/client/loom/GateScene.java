package io.github.slydera.rex.client.loom;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.slydera.rex.client.PrismMesh;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * The landscape behind a gate, drawn as through a window. Its shapes really are up to 50 blocks deep, but there is no such
 * room behind the gate. So each corner moves along the line to the camera until it is just in front of the gate's
 * surface, where it covers the same place on the screen. The order in depth is kept, only squeezed into a few pixels.
 *
 * <p>In its own space, x is to the right, y up and z towards the viewer, whichever side that is. The gate stands at z = 0.
 */
final class GateScene {
	/** Between these distances from the surface is everything from the horizon to the threshold. */
	private static final float BACK = 0.012F;
	private static final float FRONT = 0.085F;
	private static final float MIDDLE_Y = GateView.MIDDLE_Y;
	/** Up to here the ring hides what sticks out of the opening. */
	private static final float HIDDEN = 1.9F;
	private static final int SIDES = 24;
	private static final int PETALS = 34;
	private static final int[] PETAL_COLORS = {0xFFFFA8DC, 0xFFFFC6EA, 0xFFF486C8};
	private static final int FIREFLIES = 14;
	private static final int BIRDS = 7;
	private static final int BIRD = 0xFF4A3A78;

	/** x, y, z and the colour of each corner, before and after a cut. Everything is drawn by one thread. */
	private static final int NUMBERS = 6;
	private static float[] shape = new float[NUMBERS * (SIDES + 8)];
	private static float[] cut = new float[NUMBERS * (SIDES + 8)];

	private final PoseStack.Pose pose;
	private final VertexConsumer buffer;
	private final float side;
	private final float eyeX;
	private final float eyeY;
	private final float eyeZ;
	private final float open;
	private final float seconds;
	/** One over the new distance is this much, plus that much of one over the old distance. So flat things stay flat. */
	private final float base;
	private final float part;

	GateScene(PoseStack.Pose pose, VertexConsumer buffer, GateView view) {
		this.pose = pose;
		this.buffer = buffer;
		this.side = view.side();
		Vector3f camera = view.camera();
		this.eyeX = camera.x * this.side;
		this.eyeY = camera.y;
		this.eyeZ = Math.max(Math.abs(camera.z), GateView.CLOSEST);
		this.open = view.open();
		this.seconds = view.seconds();
		this.base = 1.0F / (this.eyeZ - BACK);
		this.part = this.eyeZ * (1.0F / (this.eyeZ - FRONT) - this.base);
	}

	void draw(PrismMesh mesh) {
		for (PrismMesh.Part land : mesh.parts(PrismMesh.Layer.GLOW)) {
			// Islands in the air float up and down
			Vector3f middle = land.pivot();
			this.draw(land, middle.z == 0.0F ? 0.0F : Mth.sin(this.seconds * 0.6F + middle.x) * 0.18F);
		}

		this.petals();
		this.fireflies();
		this.birds();
	}

	private void draw(PrismMesh.Part land, float lift) {
		float[] geometry = land.geometry();
		int[] colors = land.colors();
		int stride = PrismMesh.Part.STRIDE;

		for (int vertex = 0; vertex < colors.length; vertex += 4) {
			int i = vertex * stride;
			float away = (geometry[i] - this.eyeX) * geometry[i + 3] + (geometry[i + 1] + lift - this.eyeY) * geometry[i + 4] + (geometry[i + 2] - this.eyeZ) * geometry[i + 5];

			if (away >= 0.0F) {
				continue;
			}

			float light = land.pulse() ? this.flow(land.times()[vertex / 4]) : 0.0F;

			for (int k = 0; k < 4; k++, i += stride) {
				int color = colors[vertex + k];
				this.corner(k, geometry[i], geometry[i + 1] + lift, geometry[i + 2], light > 0.0F ? ARGB.srgbLerp(light, color, 0xFFFFFFFF) : color);
			}

			this.finish();
		}
	}

	/** Stripes of foam that fall with the water. */
	private float flow(float time) {
		float place = Mth.frac(time * 5.0F - this.seconds * 0.9F);
		return place < 0.35F ? 0.75F * (1.0F - place / 0.35F) : 0.0F;
	}

	/** Petals that sail down from the trees. */
	private void petals() {
		for (int i = 0; i < PETALS; i++) {
			float life = Mth.frac(this.seconds * (0.07F + 0.03F * (i % 4) / 3.0F) + i * 0.618F);
			float x = -4.5F + 9.0F * Mth.frac(i * 0.377F) + Mth.sin(this.seconds * 0.9F + i) * 0.35F + life * 1.2F;
			float z = -0.8F - 8.5F * Mth.frac(i * 0.731F);
			float y = 3.6F - life * 3.5F;
			float turn = this.seconds * (1.2F + i % 3) + i;
			float size = 0.055F * Math.min(1.0F, 8.0F * (1.0F - life));
			this.diamond(x, y, z, size, size * (0.35F + 0.65F * Math.abs(Mth.sin(turn * 0.8F))), turn, PETAL_COLORS[i % 3]);
		}
	}

	private void fireflies() {
		for (int i = 0; i < FIREFLIES; i++) {
			float x = -3.2F + 6.4F * Mth.frac(i * 0.457F) + Mth.sin(this.seconds * 0.5F + i * 2.0F) * 0.5F;
			float y = 0.55F + 0.9F * Mth.frac(i * 0.283F) + Mth.sin(this.seconds * 0.8F + i) * 0.2F;
			float z = -1.0F - 8.0F * Mth.frac(i * 0.619F) + Mth.cos(this.seconds * 0.4F + i) * 0.4F;
			float size = 0.045F * Math.max(0.0F, Mth.sin(this.seconds * 1.3F + i * 1.9F));
			this.diamond(x, y, z, size, size, 0.0F, 0xFFFFF2A0);
		}
	}

	/** Birds that circle around the great tree. */
	private void birds() {
		for (int i = 0; i < BIRDS; i++) {
			float turn = this.seconds * 0.22F + i * 0.24F + (i % 2) * 0.1F;
			float x = 0.8F + Mth.cos(turn) * (6.5F + i % 3);
			float y = 4.8F + (i * 0.7F) % 2.0F + Mth.sin(this.seconds * 0.5F + i) * 0.4F;
			float z = -24.0F + Mth.sin(turn) * 5.0F;
			float wing = Mth.sin(this.seconds * 7.0F + i * 1.3F) * 0.3F;

			for (int half = -1; half <= 1; half += 2) {
				float tip = x + 0.4F * half;
				// Counterclockwise for the viewer on both sides
				float from = half > 0 ? x : tip;
				float to = half > 0 ? tip : x;
				float fromY = half > 0 ? y : y + wing;
				float toY = half > 0 ? y + wing : y;
				this.corner(0, from, fromY - 0.07F, z, BIRD);
				this.corner(1, to, toY - 0.07F, z, BIRD);
				this.corner(2, to, toY + 0.07F, z, BIRD);
				this.corner(3, from, fromY + 0.07F, z, BIRD);
				this.finish();
			}
		}
	}

	private void diamond(float x, float y, float z, float width, float height, float turn, int color) {
		float sin = Mth.sin(turn);
		float cos = Mth.cos(turn);
		this.corner(0, x + cos * width, y + sin * width, z, color);
		this.corner(1, x - sin * height, y + cos * height, z, color);
		this.corner(2, x - cos * width, y - sin * width, z, color);
		this.corner(3, x + sin * height, y - cos * height, z, color);
		this.finish();
	}

	/** Notes a corner of a four-sided face, where it is seen from the camera. */
	private void corner(int index, float x, float y, float z, int color) {
		float before = this.eyeZ - z;
		float after = 1.0F / (this.base + this.part / before);
		float scale = after / before;
		int i = index * NUMBERS;
		shape[i] = this.eyeX + (x - this.eyeX) * scale;
		shape[i + 1] = this.eyeY + (y - this.eyeY) * scale;
		shape[i + 2] = this.eyeZ - after;
		shape[i + 3] = ARGB.red(color);
		shape[i + 4] = ARGB.green(color);
		shape[i + 5] = ARGB.blue(color);
	}

	/** Draws the face, without what is outside of the opening. */
	private void finish() {
		float most = 0.0F;

		for (int k = 0; k < 4; k++) {
			most = Math.max(most, Mth.square(shape[k * NUMBERS]) + Mth.square(shape[k * NUMBERS + 1] - MIDDLE_Y));
		}

		int count = 4;

		if (this.open < 1.0F || most > HIDDEN * HIDDEN) {
			float radius = this.open < 1.0F ? GateView.RADIUS * this.open : GateView.RADIUS + 0.08F;

			if (most > radius * radius) {
				count = clip(radius);
			}
		}

		for (int k = 1; k + 1 < count; k += 2) {
			this.emit(0);
			this.emit(k);
			this.emit(k + 1);
			this.emit(Math.min(k + 2, count - 1));
		}
	}

	private void emit(int index) {
		int i = index * NUMBERS;
		this.buffer.addVertex(this.pose, shape[i] * this.side, shape[i + 1], shape[i + 2] * this.side)
				.setColor((int) shape[i + 3], (int) shape[i + 4], (int) shape[i + 5], 255)
				.setUv(0.5F, 0.5F)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(LightCoordsUtil.FULL_BRIGHT)
				.setNormal(this.pose, 0.0F, 0.0F, this.side);
	}

	/** Cuts the noted face along the sides of a polygon around the middle, and returns how many corners are left. */
	private static int clip(float radius) {
		int count = 4;

		for (int edge = 0; edge < SIDES && count > 0; edge++) {
			float angle = Mth.TWO_PI * edge / SIDES;
			float outX = Mth.cos(angle);
			float outY = Mth.sin(angle);
			int left = 0;

			for (int k = 0; k < count; k++) {
				int a = k * NUMBERS;
				int b = (k + 1) % count * NUMBERS;
				float here = radius - shape[a] * outX - (shape[a + 1] - MIDDLE_Y) * outY;
				float next = radius - shape[b] * outX - (shape[b + 1] - MIDDLE_Y) * outY;

				if (here >= 0.0F) {
					System.arraycopy(shape, a, cut, left++ * NUMBERS, NUMBERS);
				}

				if (here >= 0.0F != next >= 0.0F) {
					float t = here / (here - next);
					int to = left++ * NUMBERS;

					for (int n = 0; n < NUMBERS; n++) {
						cut[to + n] = shape[a + n] + (shape[b + n] - shape[a + n]) * t;
					}
				}
			}

			float[] swap = shape;
			shape = cut;
			cut = swap;
			count = left;
		}

		return count;
	}
}
