package io.github.slydera.rex.client.backpack;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** A flat button of the backpack screen. */
final class StyledButton extends AbstractButton {
	private final Supplier<Component> label;
	private final Runnable action;
	private BooleanSupplier selected = () -> false;
	private int accent = BackpackStyle.VIOLET_BRIGHT;

	StyledButton(int x, int y, int width, int height, Supplier<Component> label, Runnable action) {
		super(x, y, width, height, label.get());
		this.label = label;
		this.action = action;
	}

	/** Lights the button up while the condition holds. */
	StyledButton selectedWhen(BooleanSupplier condition) {
		this.selected = condition;
		return this;
	}

	StyledButton accent(int color) {
		this.accent = color;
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
		int border = !this.active ? 0xFF2C2638 : lit ? BackpackStyle.WHITE : on ? this.accent : BackpackStyle.VIOLET;
		int top = on ? BackpackStyle.VIOLET : lit ? 0xFF33254F : 0xFF241C36;
		BackpackStyle.box(graphics, this.getX(), this.getY(), this.width, this.height, border, top, on ? 0xFF38206F : 0xFF181224);

		Font font = Minecraft.getInstance().font;
		Component text = BackpackStyle.fit(font, this.getMessage(), this.width - 2);
		int color = !this.active ? 0xFF6A6278 : on || lit ? BackpackStyle.WHITE : 0xFFD9CFF2;
		graphics.text(font, text, this.getX() + (this.width - font.width(text) + 1) / 2, this.getY() + (this.height - 8) / 2, color, false);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
