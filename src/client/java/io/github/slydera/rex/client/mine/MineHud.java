package io.github.slydera.rex.client.mine;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.mine.MinePayloads;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.mine.WorldBlueprint;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** The panel at the top of the screen in mine worlds: how full the mine is, and how deep the player is. */
final class MineHud {
	private static final int WIDTH = 168;
	private static final int HEIGHT = 34;
	private static final int TOP = 4;
	private static final int PADDING = 8;
	private static final int BAR_HEIGHT = 5;
	private static final int BAR_EMPTY = 0xFF0C0A12;
	/** From here on, the bar warns. */
	private static final float NEARLY_FULL = 0.9F;
	private static final int WARNING = 0xFFFF5A4A;

	/** How long the night vision label stays after the key was pressed. */
	private static final long LABEL_MILLIS = 1800;
	private static final float LABEL_FADE_MILLIS = 300.0F;

	private static MinePayloads.@Nullable Status status;
	private static float shown;
	private static long lastFrame;

	private MineHud() {
	}

	static void init() {
		ClientPlayNetworking.registerGlobalReceiver(MinePayloads.Status.TYPE, (payload, context) -> status = payload);
		HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, RexMod.id("mine"), MineHud::extract);
	}

	private static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft client = Minecraft.getInstance();

		if (client.level == null || client.player == null) {
			status = null;
			return;
		}

		MineWorld world = MineWorld.of(client.level);

		if (world == null || status == null || !status.world().equals(world.id)) {
			return;
		}

		float filled = status.permille() / 1000.0F;
		long now = Util.getMillis();
		float step = 1.0F - (float) Math.exp(-Math.min(now - lastFrame, 250L) / 150.0F);
		lastFrame = now;
		shown = Math.abs(filled - shown) < 0.001F ? filled : shown + (filled - shown) * step;

		boolean hasPanel = Option.MINE_PANEL.isOn();

		if (hasPanel) {
			panel(graphics, client.font, world, client.player.getBlockY(), filled, now);
		}

		if (!client.player.isSpectator()) {
			nightVision(graphics, client.font, hasPanel ? TOP + HEIGHT + 2 : TOP);
		}
	}

	private static void panel(GuiGraphicsExtractor graphics, Font font, MineWorld world, int y, float filled, long now) {
		int x = (graphics.guiWidth() - WIDTH) / 2;
		boolean warns = status.resetting() || filled >= NEARLY_FULL;
		float pulse = 0.5F + 0.5F * Mth.sin(now % 1000L / 1000.0F * Mth.TWO_PI);
		int accent = warns ? ARGB.srgbLerp(pulse * 0.35F, WARNING, RexStyle.WHITE) : RexStyle.VIOLET_BRIGHT;
		RexStyle.box(graphics, x, TOP, WIDTH, HEIGHT, warns ? WARNING : RexStyle.VIOLET, fade(RexStyle.PANEL_TOP), fade(RexStyle.PANEL_BOTTOM));

		int left = x + PADDING;
		int right = x + WIDTH - PADDING;
		Component capacity = status.resetting() ? RexStyle.translated("mine.resetting") : RexStyle.translated("mine.capacity");
		RexStyle.outlined(graphics, font, capacity, left, TOP + 5, RexStyle.WHITE);

		if (!status.resetting()) {
			Component percent = RexStyle.text(status.permille() / 10 + "%");
			RexStyle.outlined(graphics, font, percent, right - font.width(percent), TOP + 5, warns ? accent : RexStyle.WHITE);
		}

		int barY = TOP + 15;
		graphics.fill(left, barY, right, barY + BAR_HEIGHT, BAR_EMPTY);
		int end = left + Math.round((right - left) * shown);
		graphics.fill(left, barY, end, barY + BAR_HEIGHT, accent);
		graphics.fill(left, barY, end, barY + 1, ARGB.srgbLerp(0.4F, accent, RexStyle.WHITE));

		depth(graphics, font, world, y, left, right);
	}

	/** Whether it is on now, in a small box, usually below the panel. Only for a moment, so that it is not in the way. */
	private static void nightVision(GuiGraphicsExtractor graphics, Font font, int y) {
		float opacity = Mth.clamp((LABEL_MILLIS - NightVision.sinceSwitched()) / LABEL_FADE_MILLIS, 0.0F, 1.0F);

		if (opacity <= 0.02F) {
			return;
		}

		boolean on = NightVision.isOn();
		int accent = ARGB.color(opacity, on ? RexStyle.VIOLET_BRIGHT : RexStyle.VIOLET);
		Component key = RexStyle.styled(NightVision.KEY.getTranslatedKeyMessage());
		Component text = RexStyle.translated(on ? "mine.night_vision.on" : "mine.night_vision.off");
		float scale = 0.75F;
		int keyWidth = Math.round(font.width(key) * scale) + 6;
		int width = keyWidth + Math.round(font.width(text) * scale) + 9;
		int x = (graphics.guiWidth() - width) / 2;
		RexStyle.box(graphics, x, y, width, 13, accent, ARGB.color(opacity * 0.85F, RexStyle.PANEL_TOP), ARGB.color(opacity * 0.85F, RexStyle.PANEL_BOTTOM));
		graphics.fill(x + 2, y + 2, x + 2 + keyWidth, y + 11, accent);
		RexStyle.small(graphics, font, key, x + 5, y + 3.2F, scale, ARGB.color(opacity, RexStyle.WHITE));
		RexStyle.small(graphics, font, text, x + keyWidth + 5, y + 3.2F, scale, ARGB.color(opacity, on ? RexStyle.WHITE : RexStyle.MUTED));
	}

	private static void depth(GuiGraphicsExtractor graphics, Font font, MineWorld world, int y, int left, int right) {
		WorldBlueprint blueprint = world.blueprint();
		int depth = blueprint.layerTop() - y;
		boolean surface = depth <= 0;
		int layer = blueprint.layer(y);
		Component place = surface ? RexStyle.translated("mine.surface") : RexStyle.styled(world.layerName(layer));
		float textY = TOP + 23.5F;
		float scale = 0.85F;
		RexStyle.small(graphics, font, place, left, textY, scale, surface ? RexStyle.MUTED : ARGB.opaque(world.layerColor(layer)));

		if (!surface) {
			Component meters = RexStyle.translated("mine.depth", depth);
			RexStyle.small(graphics, font, meters, right - font.width(meters) * scale, textY, scale, RexStyle.MUTED);
		}
	}

	private static int fade(int color) {
		return ARGB.color(216, color);
	}
}
