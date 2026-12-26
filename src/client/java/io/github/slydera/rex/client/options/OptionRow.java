package io.github.slydera.rex.client.options;

import java.util.List;

import io.github.slydera.rex.client.ui.RexStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** A line with a switch. A click anywhere on it turns it on or off. */
final class OptionRow extends AbstractButton {
	static final int HEIGHT = 25;
	private static final int SWITCH_WIDTH = 24;
	private static final int SWITCH_HEIGHT = 12;
	/** For the word next to the switch. */
	private static final int WORD_WIDTH = 24;
	private static final float SMALL = 0.7F;

	private final Option option;

	OptionRow(Option option, int width) {
		super(0, 0, width, HEIGHT, option.displayName());
		this.option = option;
	}

	@Override
	public void onPress(InputWithModifiers input) {
		PlayerOptions.choose(List.of(this.option), !this.option.isOn());
	}

	@Override
	public Component getMessage() {
		return this.option == null ? super.getMessage() : Component.translatable("gui.rex.options.narration", this.option.displayName(), state(this.option.isOn()));
	}

	private static Component state(boolean on) {
		return Component.translatable(on ? "gui.rex.panel.value.on" : "gui.rex.panel.value.off");
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		Font font = Minecraft.getInstance().font;
		boolean on = this.option.isOn();
		boolean lit = this.isHoveredOrFocused();
		int x = this.getX();
		int y = this.getY();
		int bottom = y + HEIGHT - 1;
		graphics.fill(x, y, this.getRight(), bottom, lit ? 0xFF2A2042 : 0xFF17121F);
		graphics.fill(x, y, x + 2, bottom, on ? RexStyle.GREEN : 0xFF3A3148);

		int switchX = this.getRight() - SWITCH_WIDTH - 6;
		int switchY = y + (HEIGHT - 1 - SWITCH_HEIGHT) / 2;
		int color = on ? 0xFF2C8F4C : 0xFF3A3148;
		RexStyle.box(graphics, switchX, switchY, SWITCH_WIDTH, SWITCH_HEIGHT, lit ? RexStyle.WHITE : on ? RexStyle.GREEN : RexStyle.VIOLET, color, color);
		int knob = on ? switchX + SWITCH_WIDTH - 11 : switchX + 2;
		graphics.fill(knob, switchY + 2, knob + 9, switchY + SWITCH_HEIGHT - 2, RexStyle.WHITE);
		Component word = RexStyle.styled(state(on));
		graphics.text(font, word, switchX - 5 - font.width(word), switchY + 2, on ? RexStyle.GREEN : RexStyle.MUTED, false);

		int textX = x + 8;
		int textWidth = switchX - 5 - WORD_WIDTH - textX;
		graphics.text(font, RexStyle.fit(font, RexStyle.styled(this.option.displayName()), textWidth), textX, y + 4, on || lit ? RexStyle.WHITE : 0xFFB9AFD0, false);
		Component about = RexStyle.styled(this.option.about());
		// In a small window the line shrinks a little before it loses its end
		float scale = Mth.clamp((float) textWidth / font.width(about), 0.55F, SMALL);
		RexStyle.small(graphics, font, RexStyle.fit(font, about, (int) (textWidth / scale) + 1), textX, y + 15, scale, RexStyle.MUTED);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
