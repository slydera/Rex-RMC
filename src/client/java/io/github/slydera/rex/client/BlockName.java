package io.github.slydera.rex.client;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.client.mine.BoardButtons;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.mixin.client.HudAccessor;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** The box above the hotbar with the name of the block under the crosshair, in the colour of its tier, as in REx. Only in the mine worlds. */
final class BlockName {
	private static final int HEIGHT = 18;
	private static final int MIN_WIDTH = 78;
	private static final int PADDING = 10;
	private static final int BACKGROUND = 0x141218;
	/** Mining leaves nothing under the crosshair for a moment, which shouldn't make the box flicker. */
	private static final long LINGER_MILLIS = 150;
	private static final float FADE_MILLIS = 120.0F;

	private static Component name = Component.empty();
	private static int rgb;
	private static long lastSeen;
	private static long lastFrame;
	private static float opacity;
	/** From the bottom of the screen to the bottom of the box. */
	private static float bottom;

	private BlockName() {
	}

	static void init() {
		HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, RexClient.id("block_name"), BlockName::extract);
	}

	private static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft client = Minecraft.getInstance();

		if (client.level == null || client.player == null || client.player.isSpectator() || !Option.BLOCK_NAMES.isOn() || MineWorld.of(client.level) == null) {
			opacity = 0.0F;
			return;
		}

		long now = Util.getMillis();

		if (client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && !BoardButtons.isTargeted()) {
			BlockState state = client.level.getBlockState(hit.getBlockPos());

			if (!state.isAir()) {
				name = RexStyle.styled(state.getBlock().getName());
				rgb = OreTier.of(state.getBlock().asItem()).rgb;
				lastSeen = now;
			}
		}

		float passed = Math.min(now - lastFrame, 250L);
		lastFrame = now;
		float target = space(client, client.player);
		bottom = opacity <= 0.0F ? target : Mth.lerp(1.0F - (float) Math.exp(-passed / 50.0F), bottom, target);
		opacity = Mth.clamp(opacity + (now - lastSeen <= LINGER_MILLIS ? passed : -passed) / FADE_MILLIS, 0.0F, 1.0F);

		if (opacity <= 0.02F) {
			return;
		}

		Font font = client.font;
		int width = Math.max(MIN_WIDTH, font.width(name) + PADDING * 2);
		int x = (graphics.guiWidth() - width) / 2;
		int y = graphics.guiHeight() - Math.round(bottom) - HEIGHT;
		int background = ARGB.color(opacity * 0.85F, BACKGROUND);
		graphics.nextStratum();
		RexStyle.box(graphics, x, y, width, HEIGHT, ARGB.color(opacity, rgb), background, background);
		RexStyle.outlined(graphics, font, name, x + (width - font.width(name)) / 2, y + (HEIGHT - 8) / 2, ARGB.color(opacity, rgb));
	}

	/** The room that the hotbar, the bars above it and the game's own texts need. */
	private static int space(Minecraft client, LocalPlayer player) {
		int space = 32;

		if (client.gameMode.canHurtPlayer()) {
			int rows = Mth.ceil((player.getMaxHealth() + player.getAbsorptionAmount()) / 20.0F);
			int health = 39 + (rows - 1) * Math.max(10 - (rows - 2), 3) + (player.getArmorValue() > 0 ? 10 : 0);
			int food = 39 + (player.getAirSupply() < player.getMaxAirSupply() ? 10 : 0);
			space = Math.max(health, food) + 3;
		}

		HudAccessor hud = (HudAccessor) client.gui.hud;

		if (hud.rex$toolHighlightTimer() > 0) {
			space = Math.max(space, 62);
		}

		return hud.rex$overlayMessageTime() > 0 ? Math.max(space, 75) : space;
	}
}
