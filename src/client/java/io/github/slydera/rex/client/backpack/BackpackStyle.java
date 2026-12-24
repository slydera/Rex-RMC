package io.github.slydera.rex.client.backpack;

import java.util.Locale;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.RexMod;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/** The look of the REx interface: near-black panels, violet borders, heavy white type and rows in the tier's colour. */
final class BackpackStyle {
	static final int WHITE = 0xFFFFFFFF;
	static final int MUTED = 0xFFA79BC4;
	static final int VIOLET = 0xFF51329B;
	static final int VIOLET_BRIGHT = 0xFF8A5CF0;
	static final int PANEL_TOP = 0xFF161616;
	static final int PANEL_BOTTOM = 0xFF1B1034;
	static final int CARD = 0xFF1C1826;
	static final int GREEN = 0xFF3FD46B;

	private static final Identifier ICON = RexMod.id("textures/gui/backpack/icon.png");
	private static final Identifier RAMP = RexMod.id("textures/gui/backpack/ramp.png");
	private static final Style FONT = Style.EMPTY.withFont(new FontDescription.Resource(RexMod.id("backpack")));

	private BackpackStyle() {
	}

	static MutableComponent text(String text) {
		return Component.literal(text).withStyle(FONT);
	}

	static MutableComponent translated(String key, Object... args) {
		return Component.translatable("gui.rex.backpack." + key, args).withStyle(FONT);
	}

	static MutableComponent styled(Component text) {
		return Component.empty().withStyle(FONT).append(text);
	}

	static Component tierName(OreTier tier) {
		return translated("tier." + tier.id);
	}

	/** The tier's colour, light enough to read on a dark row. */
	static int textColor(OreTier tier) {
		int color = ARGB.opaque(tier.rgb);
		return tier == OreTier.MASTER || tier == OreTier.TRANSCENDENT || tier == OreTier.UNCOMMON ? ARGB.srgbLerp(0.45F, color, WHITE) : color;
	}

	/** 274,445 in full, and 12.3M where there is less room. */
	static String count(long count, boolean brief) {
		if (!brief || count < 100_000) {
			return String.format(Locale.ROOT, "%,d", count);
		}

		String units = "KMBTQ";
		double value = count;
		int unit = -1;

		// 999,950 would round up to 1000.0K
		while (value >= 999.95 && unit < units.length() - 1) {
			value /= 1000.0;
			unit++;
		}

		return String.format(Locale.ROOT, "%.1f%c", value, units.charAt(unit));
	}

	/** Cuts text that is too long and ends it with dots. */
	static Component fit(Font font, Component text, int width) {
		if (font.width(text) <= width) {
			return text;
		}

		String string = text.getString();

		while (!string.isEmpty() && font.width(text(string + "...")) > width) {
			string = string.substring(0, string.offsetByCodePoints(string.length(), -1)).stripTrailing();
		}

		return text(string + "...");
	}

	/** A box with its corner pixels cut off. */
	static void box(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int border, int top, int bottom) {
		graphics.fill(x + 1, y, x + width - 1, y + 1, border);
		graphics.fill(x + 1, y + height - 1, x + width - 1, y + height, border);
		graphics.fill(x, y + 1, x + 1, y + height - 1, border);
		graphics.fill(x + width - 1, y + 1, x + width, y + height - 1, border);
		graphics.fillGradient(x + 1, y + 1, x + width - 1, y + height - 1, top, bottom);
	}

	/** The tier's colour, fading to dark on the right. */
	static void ramp(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int rgb, float alpha) {
		graphics.blit(RenderPipelines.GUI_TEXTURED, RAMP, x, y, 0.0F, 0.0F, width, height, 256, 1, 256, 1, ARGB.color(alpha, rgb));
	}

	static void icon(GuiGraphicsExtractor graphics, int x, int y) {
		graphics.blit(RenderPipelines.GUI_TEXTURED, ICON, x, y, 0.0F, 0.0F, 16, 16, 16, 16);
	}

	/** Text with a dark edge all around, as REx writes the names of ores. */
	static void outlined(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int color) {
		int edge = ARGB.color(ARGB.alpha(color) * 3 / 4, 0x000000);
		graphics.pose().pushMatrix();
		graphics.pose().translate(-0.5F, 0.0F);
		graphics.text(font, text, x, y, edge, false);
		graphics.pose().translate(1.0F, 0.0F);
		graphics.text(font, text, x, y, edge, false);
		graphics.pose().translate(-0.5F, -0.5F);
		graphics.text(font, text, x, y, edge, false);
		graphics.pose().translate(0.0F, 1.0F);
		graphics.text(font, text, x, y, edge, false);
		graphics.pose().popMatrix();
		graphics.text(font, text, x, y, color, false);
	}

	static void small(GuiGraphicsExtractor graphics, Font font, Component text, float x, float y, float scale, int color) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		outlined(graphics, font, text, 0, 0, color);
		graphics.pose().popMatrix();
	}
}
