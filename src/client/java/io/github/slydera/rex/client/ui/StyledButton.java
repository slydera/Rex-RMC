package io.github.slydera.rex.client.ui;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;

/** A flat button in the style of REx. */
public final class StyledButton extends AbstractButton {
	private static final int LINE_HEIGHT = 10;

	private final Supplier<Component> label;
	private final Runnable action;
	private BooleanSupplier selected = () -> false;
	private int accent = RexStyle.VIOLET_BRIGHT;
	private boolean prominent;
	private boolean wraps;

	public StyledButton(int x, int y, int width, int height, Supplier<Component> label, Runnable action) {
		super(x, y, width, height, label.get());
		this.label = label;
		this.action = action;
	}

	/** Lights the button up while the condition holds. */
	public StyledButton selectedWhen(BooleanSupplier condition) {
		this.selected = condition;
		return this;
	}

	public StyledButton accent(int color) {
		this.accent = color;
		return this;
	}

	/** Fills the button with its accent colour, for the main thing to do on a screen. */
	public StyledButton prominent() {
		this.prominent = true;
		return this;
	}

	/** For text that needs several lines. */
	public StyledButton wraps() {
		this.wraps = true;
		return this;
	}

	@Override
	public Component getMessage() {
		return this.label == null ? super.getMessage() : this.label.get();
	}

	@Override
	public void onPress(InputWithModifiers input) {
		this.action.run();
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		boolean on = this.selected.getAsBoolean();
		boolean lit = this.active && this.isHoveredOrFocused();
		int border = !this.active ? 0xFF2C2638 : lit ? RexStyle.WHITE : on ? this.accent : RexStyle.VIOLET;
		int top = on ? RexStyle.VIOLET : lit ? 0xFF33254F : 0xFF241C36;
		int bottom = on ? 0xFF38206F : 0xFF181224;

		if (this.prominent && this.active) {
			top = ARGB.srgbLerp(lit ? 0.25F : 0.4F, this.accent, 0xFF000000);
			bottom = ARGB.srgbLerp(lit ? 0.5F : 0.65F, this.accent, 0xFF000000);
			border = lit ? RexStyle.WHITE : this.accent;
		}

		RexStyle.box(graphics, this.getX(), this.getY(), this.width, this.height, border, top, bottom);

		Font font = Minecraft.getInstance().font;
		int color = !this.active ? 0xFF6A6278 : on || lit ? RexStyle.WHITE : 0xFFD9CFF2;

		if (this.wraps) {
			List<FormattedCharSequence> lines = font.split(this.getMessage(), this.width - 4);
			int lineY = this.getY() + (this.height - lines.size() * LINE_HEIGHT) / 2 + 1;

			for (FormattedCharSequence line : lines) {
				graphics.text(font, line, this.getX() + (this.width - font.width(line) + 1) / 2, lineY, color, false);
				lineY += LINE_HEIGHT;
			}

			return;
		}

		Component text = RexStyle.fit(font, this.getMessage(), this.width - 2);
		int x = this.getX() + (this.width - font.width(text) + 1) / 2;
		int y = this.getY() + (this.height - 8) / 2;

		if (this.prominent && this.active) {
			RexStyle.outlined(graphics, font, text, x, y, RexStyle.WHITE);
		} else {
			graphics.text(font, text, x, y, color, false);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
