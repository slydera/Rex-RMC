package io.github.slydera.rex.client.backpack;

import java.util.ArrayList;
import java.util.List;

import io.github.slydera.rex.BackpackPayloads;
import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.ui.RexStyle;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Shows at the left edge what mining just put into the backpack, the way REx keeps its inventory there. */
final class BackpackFeed implements HudElement {
	private static final int MAX_ROWS = 6;
	private static final int ROW_HEIGHT = 16;
	private static final int WIDTH = 124;
	private static final long SHOW_MILLIS = 3500;
	private static final long SLIDE_MILLIS = 200;
	private static final long FADE_MILLIS = 400;

	private static final class Row {
		private final Item item;
		private final ItemStack icon;
		private final OreTier tier;
		private final long since;
		private long gained;
		private long lastGain;

		private Row(Item item, long now) {
			this.item = item;
			this.icon = new ItemStack(item);
			this.tier = OreTier.of(item);
			this.since = now;
		}
	}

	private static final List<Row> ROWS = new ArrayList<>();

	static void add(BackpackPayloads.Update update) {
		long now = Util.getMillis();

		for (BackpackPayloads.Change change : update.changes()) {
			if (change.mined() <= 0) {
				continue;
			}

			Row row = ROWS.stream().filter(r -> r.item == change.item()).findFirst().orElse(null);

			if (row == null) {
				row = new Row(change.item(), now);
				ROWS.add(row);
			}

			row.gained += change.mined();
			row.lastGain = now;
		}

		// When there are too many, the least rare go, then the oldest
		while (ROWS.size() > MAX_ROWS) {
			Row least = ROWS.getFirst();

			for (Row row : ROWS) {
				if (row.tier.compareTo(least.tier) < 0) {
					least = row;
				}
			}

			ROWS.remove(least);
		}
	}

	static void clear() {
		ROWS.clear();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		long now = Util.getMillis();
		ROWS.removeIf(row -> now - row.lastGain > SHOW_MILLIS + FADE_MILLIS);
		Minecraft client = Minecraft.getInstance();

		if (ROWS.isEmpty() || !Option.PICKUPS.isOn() || client.gui.screen() instanceof BackpackScreen) {
			return;
		}

		Font font = client.font;
		int y = (graphics.guiHeight() - ROWS.size() * ROW_HEIGHT) / 2;

		for (Row row : ROWS) {
			float shown = Mth.clamp((now - row.since) / (float) SLIDE_MILLIS, 0.0F, 1.0F);
			float left = Mth.clamp((SHOW_MILLIS + FADE_MILLIS - (now - row.lastGain)) / (float) FADE_MILLIS, 0.0F, 1.0F);
			float eased = 1.0F - (1.0F - shown) * (1.0F - shown);
			// Items can't be drawn half transparent, so the row slides out as it fades
			float offset = (Math.min(eased, left) - 1.0F) * WIDTH;
			int alpha = Math.max(8, (int) (left * 255.0F));

			graphics.pose().pushMatrix();
			graphics.pose().translate(offset, 0.0F);
			RexStyle.ramp(graphics, 0, y, WIDTH, ROW_HEIGHT, row.tier.rgb, 0.8F * left);
			graphics.fill(0, y, 2, y + ROW_HEIGHT, ARGB.color(alpha, row.tier.rgb));
			graphics.item(row.icon, 3, y);
			Component gained = RexStyle.text("+" + RexStyle.count(row.gained, true));
			int gainedX = WIDTH - 4 - font.width(gained);
			Component name = RexStyle.fit(font, RexStyle.styled(row.icon.getHoverName()), gainedX - 25);
			RexStyle.outlined(graphics, font, name, 21, y + 4, ARGB.color(alpha, RexStyle.WHITE));
			RexStyle.outlined(graphics, font, gained, gainedX, y + 4, ARGB.color(alpha, RexStyle.WHITE));
			graphics.pose().popMatrix();
			y += ROW_HEIGHT;
		}
	}
}
