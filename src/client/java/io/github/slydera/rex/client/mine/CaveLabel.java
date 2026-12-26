package io.github.slydera.rex.client.mine;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.CavePayloads;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ores;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** Names a special cave when it opens, in a small box below the panel of the mine. Gone after a few seconds. */
final class CaveLabel {
	private static final long MILLIS = 3200;
	private static final float FADE_IN_MILLIS = 220.0F;
	private static final float FADE_OUT_MILLIS = 450.0F;
	/** Below the panel and the label of {@link NightVision}. */
	private static final int TOP = 55;
	private static final int HEIGHT = 16;
	private static final int SLIDE = 6;
	private static final int PADDING = 7;
	private static final int GAP = 6;
	private static final float SMALL = 0.75F;
	/** Darker names than this are hard to read on the dark box. */
	private static final float MIN_BRIGHTNESS = 0.45F;

	private static @Nullable Cave cave;
	private static boolean mine;
	private static long openedAt;

	private CaveLabel() {
	}

	static void init() {
		ClientPlayNetworking.registerGlobalReceiver(CavePayloads.Opened.TYPE, (payload, context) -> {
			Cave opened = Caves.byId(payload.cave());

			if (opened != null) {
				cave = opened;
				mine = payload.mine();
				openedAt = Util.getMillis();
			}
		});
		HudElementRegistry.attachElementAfter(RexMod.id("mine"), RexMod.id("cave"), CaveLabel::extract);
	}

	private static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		if (cave == null) {
			return;
		}

		Minecraft client = Minecraft.getInstance();
		long passed = Util.getMillis() - openedAt;

		if (passed >= MILLIS || client.level == null || MineWorld.of(client.level) == null) {
			cave = null;
			return;
		}

		float in = Mth.clamp(passed / FADE_IN_MILLIS, 0.0F, 1.0F);
		float opacity = Math.min(in, Mth.clamp((MILLIS - passed) / FADE_OUT_MILLIS, 0.0F, 1.0F));

		if (opacity <= 0.02F) {
			return;
		}

		Font font = client.font;
		String name = cave.displayName().getString();
		Component chance = RexStyle.styled(Ores.chance(cave.rarity()));

		if (!mine) {
			chance = RexStyle.translated("cave.nearby", chance);
		}

		boolean rainbow = cave.id().equals("prismatic");
		int color = readable(cave.rgb());
		int nameWidth = rainbow ? rainbowWidth(font, name) : font.width(RexStyle.text(name));
		int width = PADDING * 2 + nameWidth + GAP + Math.round(font.width(chance) * SMALL);
		int x = (graphics.guiWidth() - width) / 2;
		int border = rainbow ? rainbow(0.0F) : color;

		graphics.pose().pushMatrix();
		// Slows down on its way
		graphics.pose().translate(0.0F, -SLIDE * (1.0F - in) * (1.0F - in));
		RexStyle.box(graphics, x, TOP, width, HEIGHT, ARGB.color(opacity, border), ARGB.color(opacity * 0.85F, RexStyle.PANEL_TOP), ARGB.color(opacity * 0.85F, RexStyle.PANEL_BOTTOM));

		if (rainbow) {
			int at = x + PADDING;

			for (int i = 0; i < name.length(); i++) {
				Component letter = RexStyle.text(name.substring(i, i + 1));
				RexStyle.outlined(graphics, font, letter, at, TOP + 4, ARGB.color(opacity, rainbow(i / (float) name.length())));
				at += font.width(letter);
			}
		} else {
			RexStyle.outlined(graphics, font, RexStyle.text(name), x + PADDING, TOP + 4, ARGB.color(opacity, color));
		}

		RexStyle.small(graphics, font, chance, x + PADDING + nameWidth + GAP, TOP + 5.2F, SMALL, ARGB.color(opacity, RexStyle.MUTED));
		graphics.pose().popMatrix();
	}

	private static int rainbowWidth(Font font, String name) {
		return name.chars().map(letter -> font.width(RexStyle.text(String.valueOf((char) letter)))).sum();
	}

	/** Moves through the whole rainbow every two seconds. */
	private static int rainbow(float offset) {
		return Mth.hsvToRgb(Mth.positiveModulo(offset - Util.getMillis() % 2000L / 2000.0F, 1.0F), 0.55F, 1.0F);
	}

	/** Dark colours get lighter until they stand out. */
	private static int readable(int rgb) {
		float brightness = (0.3F * ARGB.red(rgb) + 0.59F * ARGB.green(rgb) + 0.11F * ARGB.blue(rgb)) / 255.0F;
		return brightness >= MIN_BRIGHTNESS ? rgb : ARGB.srgbLerp((MIN_BRIGHTNESS - brightness) / (1.0F - brightness), ARGB.opaque(rgb), RexStyle.WHITE);
	}
}
