package io.github.slydera.rex.client.smith;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import io.github.slydera.rex.client.ore.Whereabouts;
import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.RoundBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** A material of a recipe: how much of it there is, where to find it, and whether it is on the screen, which a click changes. */
final class MaterialRow extends AbstractButton {
	static final int GAP = 2;
	/** From this height on, there is room for where to find it. */
	static final int TALL = 23;
	private static final int TEXT_X = 22;
	private static final int PIN_WIDTH = 15;
	private static final float SMALL = 0.62F;

	private final ShopLook look;
	private final Supplier<RecipeProgress.Line> line;
	private final BooleanSupplier pinned;
	/** Not any more once the pickaxe is made. */
	private final BooleanSupplier needed;
	private final Runnable action;
	private final ItemStack icon;
	private final Component name;
	private final @Nullable Whereabouts where;
	private final int color;
	private final int rowHeight;
	/** Follows the real part smoothly. */
	private float shown;
	private long lastFrame = Util.getMillis();

	MaterialRow(ShopLook look, int width, int height, Supplier<RecipeProgress.Line> line, BooleanSupplier needed, BooleanSupplier pinned, Runnable action) {
		super(0, 0, width, height + GAP, line.get().material().displayName());
		this.look = look;
		this.rowHeight = height;
		this.line = line;
		this.needed = needed;
		this.pinned = pinned;
		this.action = action;
		this.icon = line.get().material().icon();
		this.name = RexStyle.styled(line.get().material().displayName());
		this.where = Whereabouts.of(line.get().material().items().getFirst());
		this.color = DarkStyle.readable(line.get().material().tier().rgb);
	}

	@Override
	public void onPress(InputWithModifiers input) {
		if (this.needed.getAsBoolean()) {
			this.action.run();
		}
	}

	@Override
	public Component getMessage() {
		if (this.line == null) {
			return super.getMessage();
		}

		RecipeProgress.Line line = this.line.get();
		return Component.translatable("gui.rex.smith.material.narration", line.material().displayName(), RexStyle.count(line.owned(), false), RexStyle.count(line.needed(), false));
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		RecipeProgress.Line line = this.line.get();
		Font font = Minecraft.getInstance().font;
		boolean lit = DarkStyle.isLit(this);
		boolean used = !this.needed.getAsBoolean();
		boolean done = used || line.isComplete();
		boolean tall = this.rowHeight >= TALL;
		int x = this.getX();
		int y = this.getY();
		int right = x + this.width;
		RoundBox.draw(graphics, x, y, this.width, this.rowHeight, 2.5F, 0.5F, done ? lit ? 0xFF8AF577 : 0xFF3E8A33 : lit ? 0xFF8A837B : 0xFF35322F,
				done ? 0xFF16270F : lit ? 0xFF292624 : 0xFF1B1918, done ? 0xFF0E1A0A : lit ? 0xFF1C1A18 : 0xFF131211);
		graphics.fakeItem(this.icon, x + 3, y + (this.rowHeight - 16) / 2);

		int end = right - (used ? 5 : PIN_WIDTH);
		float textScale = 0.8F;
		float textY = y + (tall ? 3.5F : 3.0F);
		Component count = RexStyle.text((used ? "" : RexStyle.count(line.owned(), true) + " / ") + RexStyle.count(line.needed(), false));
		float countWidth = font.width(count) * textScale;
		DarkStyle.write(graphics, font, count, end - countWidth, textY, textScale, done ? DarkStyle.GREEN : DarkStyle.TEXT);
		float nameRoom = end - countWidth - 4.0F - x - TEXT_X;

		if (done) {
			DarkStyle.picture(graphics, DarkStyle.TICK, end - countWidth - 9.0F, textY + 0.8F, 0.8F, DarkStyle.GREEN);
			nameRoom -= 9.0F;
		}

		float nameScale = DarkStyle.fit(font, this.name, nameRoom, textScale);
		DarkStyle.write(graphics, font, this.name, x + TEXT_X, textY + (textScale - nameScale) * 4.0F, nameScale, this.color);

		if (tall && this.where != null) {
			Component place = RexStyle.styled(this.where.line());
			DarkStyle.write(graphics, font, place, x + TEXT_X, y + 11.6F, DarkStyle.fit(font, place, end - x - TEXT_X, SMALL), DarkStyle.MUTED);
		}

		this.bar(graphics, x + TEXT_X, y + this.rowHeight - (tall ? 5.0F : 4.5F), end - x - TEXT_X, used ? 1.0F : line.part(), done);

		if (!used) {
			boolean on = this.pinned.getAsBoolean();
			int pin = on ? lit ? this.look.tone(0xFFFFB56B) : this.look.accent : lit ? 0xFFB5AEA6 : 0xFF57524D;
			DarkStyle.picture(graphics, ShopLook.PIN, right - 10.5F, y + (this.rowHeight - 8.1F) / 2.0F, 0.9F, pin);
		}

		if (this.isHovered() && (!tall || mouseX >= end)) {
			this.tooltip(graphics, font, tall, mouseX, mouseY);
		}
	}

	private void bar(GuiGraphicsExtractor graphics, float x, float y, float width, float part, boolean done) {
		long now = Util.getMillis();
		this.shown += (part - this.shown) * (1.0F - (float) Math.exp(-Math.min(now - this.lastFrame, 250L) / 120.0F));
		this.lastFrame = now;
		int guiScale = Minecraft.getInstance().getWindow().getGuiScale();
		graphics.pose().pushMatrix();
		graphics.pose().scale(1.0F / guiScale, 1.0F / guiScale);
		int x0 = Math.round(x * guiScale);
		int y0 = Math.round(y * guiScale);
		int x1 = Math.round((x + width) * guiScale);
		int thick = Math.max(2, guiScale * 3 / 2);
		int full = x0 + Math.round((x1 - x0) * Mth.clamp(this.shown, 0.0F, 1.0F));
		graphics.fill(x0, y0, x1, y0 + thick, 0xFF332F2C);
		// Anything at all can be seen
		graphics.fill(x0, y0, part > 0.0F ? Math.max(full, x0 + guiScale) : x0, y0 + thick, done ? DarkStyle.GREEN : this.look.accent);
		graphics.pose().popMatrix();
	}

	/** Only what the row doesn't say already. A tall one is only explained at its pin, as the box would cover other rows. */
	private void tooltip(GuiGraphicsExtractor graphics, Font font, boolean tall, int mouseX, int mouseY) {
		List<Component> lines = new ArrayList<>();

		if (!tall && this.where != null) {
			lines.add(this.where.place().copy().withColor(DarkStyle.TEXT));

			if (this.where.chance() != null) {
				lines.add(this.where.chance().copy().withColor(DarkStyle.MUTED));
			}
		}

		if (this.needed.getAsBoolean()) {
			lines.add(Component.translatable(this.pinned.getAsBoolean() ? "gui.rex.smith.material.unpin" : "gui.rex.smith.material.pin").withColor(this.look.accent));
		}

		if (!lines.isEmpty()) {
			DarkStyle.tooltip(graphics, font, lines, mouseX, mouseY);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
