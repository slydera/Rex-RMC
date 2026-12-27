package io.github.slydera.rex.client;

import java.util.Locale;

import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

import io.github.slydera.rex.ChaosStatusPayload;
import io.github.slydera.rex.PickaxeBond;
import io.github.slydera.rex.client.options.Option;

/** The circle at the right of the screen that shows how far Chaotization is charged, or how long it still lasts. */
public final class ChargeCircle {
	private static final Identifier SYMBOL = RexClient.id("textures/gui/prism_symbol.png");
	/** Half as large, because shrinking the other one this far would make it grainy. */
	private static final Identifier SMALL_SYMBOL = RexClient.id("textures/gui/prism_symbol_small.png");
	private static final int SYMBOL_TEXTURE_SIZE = 128;
	private static final Component READY = Component.translatable("hud.rex.ready");

	/** Everything below is in GUI pixels. */
	private static final int RADIUS = 26;
	private static final int SYMBOL_SIZE = 43;
	private static final int MARGIN = 5;
	private static final int LINE_HEIGHT = 9;
	/** From the middle of the circle to the top of the text. */
	private static final int TEXT_OFFSET = RADIUS + 9;
	/** Between the text and the end of the plate behind it. */
	private static final int TEXT_PADDING = 6;
	private static final int HEIGHT = RADIUS + TEXT_OFFSET + LINE_HEIGHT + 3;
	private static final int KEY_PADDING = 4;
	private static final int KEY_GAP = 4;
	/** Room for the hotbar and the bars above it. */
	private static final int BOTTOM_SPACE = 10;

	private static final int WHITE = 0xFFFFFF;
	private static final int PALE = 0xC3B2E6;
	private static final int KEY_BORDER = 0xB79BFF;
	private static final int KEY_EDGE = 0x5B3FA0;
	private static final int KEY_FACE = 0x1D1233;

	private static @Nullable ChaosStatusPayload status;
	private static int chaosTicks;

	// What is on the screen, which follows the status smoothly
	private static long lastFrame;
	private static float opacity;
	private static float ring;
	private static float count;
	private static float glow;
	private static float hue;
	private static float symbolAngle;
	private static float seconds;
	/** Where it is on the screen, or null while there is none. */
	private static @Nullable ScreenRectangle bounds;

	// Text is only laid out again when it changes
	private static int shownCount = -1;
	private static int shownRequirement = -1;
	private static int shownSeconds = -1;
	private static String countText = "";
	private static String requirementText = "";
	private static String secondsText = "";

	private ChargeCircle() {
	}

	static void init() {
		ClientPlayNetworking.registerGlobalReceiver(ChaosStatusPayload.TYPE, (payload, context) -> {
			status = payload;
			chaosTicks = payload.chaosTicks();
		});
		ClientTickEvents.END_CLIENT_TICK.register(ChargeCircle::tick);
		// Hidden with the rest of the HUD, and below the debug screen, the scoreboard and the chat
		HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, RexClient.id("charge_circle"), ChargeCircle::extract);
	}

	/** So that nothing else is put there. */
	public static @Nullable ScreenRectangle bounds() {
		return bounds;
	}

	private static void tick(Minecraft client) {
		if (client.level == null) {
			bounds = null;
			status = null;
			opacity = 0.0F;
		} else if (chaosTicks > 1 && !client.isPaused()) {
			// The server says when it is over
			chaosTicks--;
		}
	}

	private static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft client = Minecraft.getInstance();

		bounds = null;

		if (status == null || client.player == null || client.player.isSpectator() || !Option.CHARGE_CIRCLE.isOn()) {
			opacity = 0.0F;
			return;
		}

		boolean chaotized = chaosTicks > 0;
		boolean ready = !chaotized && status.charge() >= status.requirement();
		boolean visible = chaotized || PickaxeBond.works(client.player, client.player.getMainHandItem());
		animate(client.isPaused(), visible, chaotized, ready);

		if (opacity <= 0.0F) {
			return;
		}

		int halfWidth = Math.max(RADIUS, layOutText(client.font, ready) / 2 + TEXT_PADDING);
		int x = graphics.guiWidth() - MARGIN - halfWidth;
		int y = (graphics.guiHeight() - HEIGHT) / 2 + RADIUS;
		Objective objective = sidebar(client);

		if (objective != null) {
			ScreenRectangle sidebar = sidebar(client.font, objective, graphics.guiWidth(), graphics.guiHeight());
			int bottom = sidebar.bottom();
			int top = sidebar.top();

			if (bottom + MARGIN + HEIGHT <= graphics.guiHeight() - BOTTOM_SPACE) {
				y = bottom + MARGIN + RADIUS;
			} else if (top - MARGIN - HEIGHT >= MARGIN) {
				y = top - MARGIN - HEIGHT + RADIUS;
			} else {
				x -= sidebar.width();

				if (x - halfWidth < graphics.guiWidth() / 2 + 10) {
					// Not over the crosshair
					y = graphics.guiHeight() / 2 - 10 - HEIGHT + RADIUS;
				}
			}
		}

		bounds = new ScreenRectangle(x - halfWidth, y - RADIUS, halfWidth * 2, HEIGHT);
		graphics.nextStratum();
		float pixel = 1.0F / client.getWindow().getGuiScale();
		float pulse = 0.5F + 0.5F * Mth.sin(seconds * 3.6F);
		graphics.guiRenderState.addGuiElement(new ChargeCircleShape(
				new Matrix3x2f(graphics.pose()), x, y, textWidth(client.font, chaotized, ready) / 2.0F + TEXT_PADDING, TEXT_OFFSET + 3.5F, pixel, ring, hue, glow * (0.6F + 0.4F * pulse), opacity
		));

		float scale = 1.0F + (chaotized ? 0.05F : 0.03F) * glow * (2.0F * pulse - 1.0F);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y).rotate(symbolAngle * Mth.DEG_TO_RAD).scale(scale * SYMBOL_SIZE / SYMBOL_TEXTURE_SIZE);
		graphics.blit(
				RenderPipelines.GUI_TEXTURED, client.getWindow().getGuiScale() == 1 ? SMALL_SYMBOL : SYMBOL, -SYMBOL_TEXTURE_SIZE / 2, -SYMBOL_TEXTURE_SIZE / 2, 0.0F, 0.0F,
				SYMBOL_TEXTURE_SIZE, SYMBOL_TEXTURE_SIZE, SYMBOL_TEXTURE_SIZE, SYMBOL_TEXTURE_SIZE, ARGB.white(opacity)
		);
		graphics.pose().popMatrix();
		extractText(graphics, client.font, x, y + TEXT_OFFSET, chaotized, ready, pulse);
	}

	private static void animate(boolean paused, boolean visible, boolean chaotized, boolean ready) {
		long now = Util.getNanos();
		float passed = paused ? 0.0F : Math.min((now - lastFrame) / 1.0E9F, 0.25F);
		lastFrame = now;

		float ringTarget = chaotized
				? Mth.clamp((float) chaosTicks / Math.max(1, status.chaosLength()), 0.0F, 1.0F)
				: Mth.clamp((float) status.charge() / Math.max(1, status.requirement()), 0.0F, 1.0F);

		if (opacity <= 0.0F) {
			// Nothing to move from
			ring = ringTarget;
			count = status.charge();
			glow = 0.0F;
			symbolAngle = 0.0F;
		}

		opacity = Mth.clamp(opacity + (visible ? passed : -passed) * 6.0F, 0.0F, 1.0F);
		float step = 1.0F - (float) Math.exp(-passed * 9.0F);
		ring = Math.abs(ringTarget - ring) < 0.002F ? ringTarget : ring + (ringTarget - ring) * step;
		count = Math.abs(status.charge() - count) < 1.0F ? status.charge() : count + (status.charge() - count) * step;
		glow += ((chaotized || ready ? 1.0F : 0.0F) - glow) * step;
		hue = Mth.frac(hue + passed * (chaotized ? 0.22F : ready ? 0.12F : 0.0F));
		seconds = (seconds + passed) % 3600.0F;

		if (chaotized) {
			symbolAngle = (symbolAngle + passed * 24.0F) % 360.0F;
		} else {
			symbolAngle = settle(symbolAngle, 360.0F, step);
			hue = ready ? hue : settle(hue, 1.0F, step);
		}
	}

	/** Moves back to the start of the circle, the short way round. */
	private static float settle(float value, float fullCircle, float step) {
		return value + ((value > fullCircle / 2.0F ? fullCircle : 0.0F) - value) * step;
	}

	/** Prepares the text and returns the width of the widest line it can have in this state. */
	private static int layOutText(Font font, boolean ready) {
		int left = Mth.positiveCeilDiv(chaosTicks, 20);

		if (left != shownSeconds) {
			shownSeconds = left;
			secondsText = left + "s";
		}

		if (status.requirement() != shownRequirement) {
			shownRequirement = status.requirement();
			requirementText = String.format(Locale.ROOT, " / %,d", shownRequirement);
		}

		int rounded = Math.round(count);

		if (rounded != shownCount) {
			shownCount = rounded;
			countText = String.format(Locale.ROOT, "%,d", rounded);
		}

		int widest = font.width(requirementText) * 2 - font.width(" / ");
		return ready ? Math.max(widest, readyWidth(font)) : widest;
	}

	private static int textWidth(Font font, boolean chaotized, boolean ready) {
		return chaotized ? font.width(secondsText) : ready ? readyWidth(font) : font.width(countText) + font.width(requirementText);
	}

	private static int readyWidth(Font font) {
		return font.width(ChaotizeKey.MAPPING.getTranslatedKeyMessage()) - 1 + KEY_PADDING * 2 + KEY_GAP + font.width(READY);
	}

	private static void extractText(GuiGraphicsExtractor graphics, Font font, int x, int y, boolean chaotized, boolean ready, float pulse) {
		if (chaotized) {
			graphics.text(font, secondsText, x - font.width(secondsText) / 2, y, ARGB.color(opacity, WHITE));
		} else if (ready) {
			Component key = ChaotizeKey.MAPPING.getTranslatedKeyMessage();
			int left = x - readyWidth(font) / 2;
			int right = left + font.width(key) - 1 + KEY_PADDING * 2;
			int border = ARGB.color(opacity, KEY_BORDER);
			graphics.fill(left + 1, y - 3, right - 1, y - 2, border);
			graphics.fill(left, y - 2, left + 1, y + 8, border);
			graphics.fill(right - 1, y - 2, right, y + 8, border);
			graphics.fill(left + 1, y - 2, right - 1, y + 8, ARGB.color(opacity, KEY_FACE));
			graphics.fill(left + 1, y + 8, right - 1, y + 10, ARGB.color(opacity, KEY_EDGE));
			graphics.text(font, key, left + KEY_PADDING, y, ARGB.color(opacity, WHITE), false);
			graphics.text(font, READY, right + KEY_GAP, y, ARGB.color(opacity, ARGB.srgbLerp(pulse, PALE, WHITE)));
		} else {
			int countWidth = font.width(countText);
			int left = x - (countWidth + font.width(requirementText)) / 2;
			graphics.text(font, countText, left, y, ARGB.color(opacity, WHITE));
			graphics.text(font, requirementText, left + countWidth, y, ARGB.color(opacity, PALE));
		}
	}

	/** Where {@code Hud} shows the scoreboard, or null while there is none. */
	public static @Nullable ScreenRectangle sidebar(Minecraft client, int guiWidth, int guiHeight) {
		Objective objective = sidebar(client);
		return objective == null ? null : sidebar(client.font, objective, guiWidth, guiHeight);
	}

	private static ScreenRectangle sidebar(Font font, Objective objective, int guiWidth, int guiHeight) {
		int entries = Math.min(15, (int) objective.getScoreboard().listPlayerScores(objective).stream().filter(entry -> !entry.isHidden()).count());
		int width = sidebarWidth(font, objective) + 2;
		int height = (entries + 1) * LINE_HEIGHT + 1;
		return new ScreenRectangle(guiWidth - width, guiHeight / 2 + entries * LINE_HEIGHT / 3 - height, width, height);
	}

	/** What {@code Hud} shows in the sidebar. */
	private static @Nullable Objective sidebar(Minecraft client) {
		Scoreboard scoreboard = client.level.getScoreboard();
		PlayerTeam team = scoreboard.getPlayersTeam(client.player.getScoreboardName());
		Objective ofTeam = team == null || team.getColor().isEmpty() ? null : scoreboard.getDisplayObjective(team.getColor().get().displaySlot());
		return ofTeam != null ? ofTeam : scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
	}

	/** At least as wide as {@code Hud} draws it. */
	private static int sidebarWidth(Font font, Objective objective) {
		Scoreboard scoreboard = objective.getScoreboard();
		NumberFormat format = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
		int width = font.width(objective.getDisplayName());

		for (PlayerScoreEntry entry : scoreboard.listPlayerScores(objective)) {
			if (!entry.isHidden()) {
				Component name = PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(entry.owner()), entry.ownerName());
				width = Math.max(width, font.width(name) + font.width(": ") + font.width(entry.formatValue(format)));
			}
		}

		return width;
	}
}
