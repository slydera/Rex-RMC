package io.github.slydera.rex.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2fStack;

/**
 * Boxes with round corners and thin lines. They are as fine as the pixels of the screen and not only as those of its grid, so
 * their edges stay sharp wherever and however large they are drawn. They can't be turned.
 */
public final class RoundBox {
	private RoundBox() {
	}

	/**
	 * @param line   how thick the border is
	 * @param top    of the inside, which changes to {@code bottom} on the way down. Nothing is drawn there if both are 0
	 */
	public static void draw(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float radius, float line, int border, int top, int bottom) {
		int guiScale = Minecraft.getInstance().getWindow().getGuiScale();
		Matrix3x2fStack pose = graphics.pose();
		float scale = pose.m00 * guiScale;
		int x0 = Math.round(pose.m20 * guiScale + x * scale);
		int y0 = Math.round(pose.m21 * guiScale + y * scale);
		int x1 = Math.round(pose.m20 * guiScale + (x + width) * scale);
		int y1 = Math.round(pose.m21 * guiScale + (y + height) * scale);
		int thick = Math.max(1, Math.round(line * scale));
		int round = Mth.clamp(Math.round(radius * scale), 0, Math.min(x1 - x0, y1 - y0) / 2);

		if (x1 - x0 < thick * 2 || y1 - y0 < thick * 2) {
			return;
		}

		pose.pushMatrix();
		pose.identity();
		pose.scale(1.0F / guiScale, 1.0F / guiScale);
		draw(graphics, x0, y0, x1, y1, Math.max(round, thick), thick, border, top, bottom);
		pose.popMatrix();
	}

	private static void draw(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int radius, int line, int border, int top, int bottom) {
		boolean filled = (top | bottom) != 0;
		int height = y1 - y0;
		int inner = radius - line;

		for (int row = 0; row < radius; row++) {
			float up = radius - row - 0.5F;
			float start = radius - Mth.sqrt(radius * radius - up * up);
			float inside = up < inner ? radius - Mth.sqrt(inner * inner - up * up) : -1.0F;
			corners(graphics, x0, x1, y0 + row, start, inside, border, filled ? ARGB.srgbLerp((row + 0.5F) / height, top, bottom) : 0);
			corners(graphics, x0, x1, y1 - 1 - row, start, inside, border, filled ? ARGB.srgbLerp(1.0F - (row + 0.5F) / height, top, bottom) : 0);
		}

		int from = y0 + radius;
		int to = y1 - radius;

		if (from < to) {
			graphics.fill(x0, from, x0 + line, to, border);
			graphics.fill(x1 - line, from, x1, to, border);

			if (filled) {
				graphics.fillGradient(x0 + line, from, x1 - line, to, ARGB.srgbLerp((float) radius / height, top, bottom), ARGB.srgbLerp(1.0F - (float) radius / height, top, bottom));
			}
		}
	}

	/**
	 * A row of pixels where the corners are. Pixels that are only partly in the box are a little transparent.
	 *
	 * @param start  how far from the side the border starts
	 * @param inside how far from the side the inside starts, or -1 if there is only border
	 */
	private static void corners(GuiGraphicsExtractor graphics, int x0, int x1, int y, float start, float inside, int border, int fill) {
		int first = Mth.ceil(start);
		int faint = ARGB.multiplyAlpha(border, first - start);
		pair(graphics, x0, x1, y, first - 1, first, faint);

		if (inside < 0.0F) {
			graphics.fill(x0 + first, y, x1 - first, y + 1, border);
			return;
		}

		int last = Math.max(first, Mth.floor(inside));
		pair(graphics, x0, x1, y, first, last, border);
		int next = Mth.ceil(inside);

		if (next > last) {
			pair(graphics, x0, x1, y, last, next, ARGB.srgbLerp(next - inside, border, fill == 0 ? ARGB.color(0, border) : fill));
		}

		if (fill != 0) {
			graphics.fill(x0 + next, y, x1 - next, y + 1, fill);
		}
	}

	private static void pair(GuiGraphicsExtractor graphics, int x0, int x1, int y, int from, int to, int color) {
		if (from < to && ARGB.alpha(color) > 0) {
			graphics.fill(x0 + from, y, x0 + to, y + 1, color);
			graphics.fill(x1 - to, y, x1 - from, y + 1, color);
		}
	}

	/** Light around a box of this size. @param reach how far it goes, @param strength from 0 to 1 */
	public static void glow(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float radius, float reach, int rgb, float strength) {
		if (strength <= 0.01F) {
			return;
		}

		float pixel = 1.0F / (graphics.pose().m00 * Minecraft.getInstance().getWindow().getGuiScale());
		// Whole pixels, so that there are neither gaps nor overlaps between the rings
		float step = Math.max(1, Math.round(reach / 6.0F / pixel)) * pixel;
		int rings = Math.max(1, Math.round(reach / step));

		for (int i = 1; i <= rings; i++) {
			float out = step * i;
			float left = 1.0F - (i - 0.5F) / rings;
			draw(graphics, x - out, y - out, width + out * 2.0F, height + out * 2.0F, radius + out, step, ARGB.color(strength * left * left * 0.8F, rgb), 0, 0);
		}
	}

	/** A line from left to right that is only half as thick as those of the screen's grid. */
	public static void line(GuiGraphicsExtractor graphics, float x, float y, float width, int from, int to) {
		// A gradient only goes down, so this one is turned
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().rotate(-Mth.HALF_PI);
		int guiScale = Minecraft.getInstance().getWindow().getGuiScale();
		graphics.pose().scale(Math.max(1.0F, guiScale / 2) / guiScale, width);
		graphics.fillGradient(-1, 0, 0, 1, from, to);
		graphics.pose().popMatrix();
	}
}
