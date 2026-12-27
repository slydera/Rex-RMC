package io.github.slydera.rex.client.ui;

import java.util.List;

import io.github.slydera.rex.RexMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** The look of the black menus, such as those of the blacksmith and the ore index: thin grey lines, and coloured light from below. */
public final class DarkStyle {
	public static final int WHITE = 0xFFFFFFFF;
	public static final int TEXT = 0xFFD8D4CE;
	public static final int MUTED = 0xFF98928B;
	public static final int LINE = 0xFF4B4743;
	public static final int GREEN = 0xFF62D64F;
	public static final int RED = 0xFFFF7A5C;
	public static final Identifier GLOW = RexMod.id("textures/gui/worlds/glow.png");

	/** Of tooltips. */
	private static final Identifier TOOLTIP = RexMod.id("smith");

	private static final int BLACK = 0xFF050505;
	private static final int CHARCOAL = 0xFF1F1D1C;
	private static final int SPARKS = 34;

	/** A small picture, a letter for each pixel. */
	public static final String[] TICK = {
			"......##",
			".....##.",
			"#...##..",
			"##.##...",
			".###....",
			"..#....."};

	/**
	 * What shines at the bottom of a window.
	 *
	 * @param glow   the wide light
	 * @param bright what is right at the edge
	 * @param spark  a spark that has just come up
	 * @param ash    a spark that is almost out
	 */
	public record Light(int glow, int bright, int spark, int ash) {
		/** Everything in shades of one colour. */
		public static Light of(int rgb) {
			return new Light(rgb & 0xFFFFFF, ARGB.srgbLerp(0.35F, ARGB.opaque(rgb), WHITE) & 0xFFFFFF, ARGB.srgbLerp(0.5F, ARGB.opaque(rgb), WHITE) & 0xFFFFFF, rgb & 0xFFFFFF);
		}
	}

	private DarkStyle() {
	}

	/** The window of a menu. The light at its bottom breathes, and sparks rise from it. */
	public static void window(GuiGraphicsExtractor graphics, int x, int y, int width, int height, Light shine) {
		RoundBox.glow(graphics, x, y, width, height, 5.0F, 6.0F, 0x000000, 0.6F);
		RoundBox.draw(graphics, x, y, width, height, 5.0F, 0.5F, LINE, BLACK, CHARCOAL);
		graphics.enableScissor(x + 1, y + 1, x + width - 1, y + height - 1);
		long now = Util.getMillis();
		float breath = 0.34F + 0.05F * Mth.sin(now % 5200L / 5200.0F * Mth.TWO_PI);
		int lightWidth = width * 5 / 4;
		int lightHeight = Math.min(height, 200);
		light(graphics, x + (width - lightWidth) / 2, y + height - lightHeight * 2 / 5, lightWidth, lightHeight, shine.glow, breath);
		// Where it comes from, brighter and only at the very bottom
		light(graphics, x + width / 8, y + height - 24, width * 3 / 4, 48, shine.bright, breath * 0.9F);
		sparks(graphics, x, y, width, height, now, shine);
		graphics.disableScissor();
	}

	public static void light(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int rgb, float strength) {
		graphics.blit(RenderPipelines.GUI_TEXTURED, GLOW, x, y, 0.0F, 0.0F, width, height, width, height, ARGB.color(strength, rgb));
	}

	private static void sparks(GuiGraphicsExtractor graphics, int x, int y, int width, int height, long now, Light shine) {
		int guiScale = Minecraft.getInstance().getWindow().getGuiScale();
		int size = Math.max(1, guiScale / 2);

		graphics.pose().pushMatrix();
		graphics.pose().scale(1.0F / guiScale, 1.0F / guiScale);

		for (int i = 0; i < SPARKS; i++) {
			// Spread evenly, but not in an order that one could see
			float place = Mth.frac(i * 0.618034F);
			long period = 5200L + i * 977L % 4600L;
			float way = (now + i * 2371L) % period / (float) period;
			float sway = Mth.sin(way * 7.0F + i * 2.4F) * 5.0F;
			float left = (1.0F - way) * Math.min(1.0F, way * 9.0F);
			int sparkX = Math.round((x + place * width + sway) * guiScale);
			int sparkY = Math.round((y + height - way * height * (0.35F + 0.5F * Mth.frac(i * 0.37F))) * guiScale);
			int color = ARGB.srgbLerp(way, shine.spark, shine.ash);
			int large = i % 3 == 0 ? size * 2 : size + 1;
			graphics.fill(sparkX - large, sparkY - large, sparkX + large * 2, sparkY + large * 2, ARGB.color(left * 0.25F, color));
			graphics.fill(sparkX, sparkY, sparkX + large, sparkY + large, ARGB.color(left * 0.9F, color));
		}

		graphics.pose().popMatrix();
	}

	/** @param pixel how large each of its pixels is */
	public static void picture(GuiGraphicsExtractor graphics, String[] picture, float x, float y, float pixel, int color) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(pixel, pixel);

		for (int row = 0; row < picture.length; row++) {
			String line = picture[row];

			for (int from = line.indexOf('#'); from >= 0; ) {
				int to = line.indexOf('.', from);
				to = to < 0 ? line.length() : to;
				graphics.fill(from, row, to, row + 1, color);
				from = line.indexOf('#', to);
			}
		}

		graphics.pose().popMatrix();
	}

	/** Text of any size, without an edge, as everything behind it is dark. */
	public static void write(GuiGraphicsExtractor graphics, Font font, Component text, float x, float y, float scale, int color) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		graphics.text(font, text, 0, 0, color, false);
		graphics.pose().popMatrix();
	}

	public static void centered(GuiGraphicsExtractor graphics, Font font, Component text, float middle, float y, float scale, int color) {
		write(graphics, font, text, middle - font.width(text) * scale / 2.0F, y, scale, color);
	}

	/** The size at which text fits, which is this one if there is enough room. */
	public static float fit(Font font, Component text, float width, float scale) {
		return Math.min(scale, width / Math.max(1, font.width(text)));
	}

	/** The colour of a tier on black. The darkest ones get lighter, as nobody could read them. */
	public static int readable(int rgb) {
		float light = (ARGB.red(rgb) * 0.3F + ARGB.green(rgb) * 0.59F + ARGB.blue(rgb) * 0.11F) / 255.0F;
		return ARGB.srgbLerp(Mth.clamp((0.5F - light) * 1.1F, 0.0F, 0.6F), ARGB.opaque(rgb), WHITE);
	}

	public static void tooltip(GuiGraphicsExtractor graphics, Font font, List<Component> lines, int mouseX, int mouseY) {
		List<FormattedCharSequence> split = lines.stream().flatMap(line -> font.split(RexStyle.styled(line), 170).stream()).toList();
		graphics.setTooltipForNextFrame(font, split, mouseX, mouseY, TOOLTIP);
	}

	/** Below the pointer, or chosen with the keyboard. What was only clicked doesn't stay lit. */
	public static boolean isLit(AbstractWidget widget) {
		return widget.isHovered() || widget.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard();
	}
}
