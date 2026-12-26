package io.github.slydera.rex.client.ui;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.mine.MineHud;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** Says what a key has just turned on or off, in a small box at the top. Only for a moment, so that it is not in the way. */
public final class Popup {
	private static final long MILLIS = 1800;
	private static final float FADE_MILLIS = 300.0F;
	private static final float SCALE = 0.75F;
	private static final int HEIGHT = 13;

	private static @Nullable KeyMapping key;
	private static Component text = Component.empty();
	private static boolean on;
	private static long shownAt;

	private Popup() {
	}

	public static void init() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, RexMod.id("popup"), Popup::extract);
	}

	/** @param name of the text, without {@code gui.rex.} */
	public static void show(KeyMapping key, String name, boolean on) {
		Popup.key = key;
		Popup.text = RexStyle.translated(name);
		Popup.on = on;
		shownAt = Util.getMillis();
	}

	private static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft client = Minecraft.getInstance();

		if (key == null || client.player == null || client.player.isSpectator()) {
			key = null;
			return;
		}

		float opacity = Mth.clamp((MILLIS - (Util.getMillis() - shownAt)) / FADE_MILLIS, 0.0F, 1.0F);

		if (opacity <= 0.02F) {
			key = null;
			return;
		}

		Font font = client.font;
		int accent = ARGB.color(opacity, on ? RexStyle.VIOLET_BRIGHT : RexStyle.VIOLET);
		Component keyName = RexStyle.styled(key.getTranslatedKeyMessage());
		int keyWidth = Math.round(font.width(keyName) * SCALE) + 6;
		int width = keyWidth + Math.round(font.width(text) * SCALE) + 9;
		int x = (graphics.guiWidth() - width) / 2;
		int y = MineHud.bottom(client);
		RexStyle.box(graphics, x, y, width, HEIGHT, accent, ARGB.color(opacity * 0.85F, RexStyle.PANEL_TOP), ARGB.color(opacity * 0.85F, RexStyle.PANEL_BOTTOM));
		graphics.fill(x + 2, y + 2, x + 2 + keyWidth, y + 11, accent);
		RexStyle.small(graphics, font, keyName, x + 5, y + 3.2F, SCALE, ARGB.color(opacity, RexStyle.WHITE));
		RexStyle.small(graphics, font, text, x + keyWidth + 5, y + 3.2F, SCALE, ARGB.color(opacity, on ? RexStyle.WHITE : RexStyle.MUTED));
	}
}
