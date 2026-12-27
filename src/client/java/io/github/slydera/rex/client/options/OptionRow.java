package io.github.slydera.rex.client.options;

import java.util.List;

import io.github.slydera.rex.client.ui.RexStyle;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/** A line with a switch. A click anywhere on it turns it on or off, except on the keys that some have. A few have only a key. */
final class OptionRow extends AbstractButton {
	static final int HEIGHT = 25;
	private static final int SWITCH_WIDTH = 24;
	private static final int SWITCH_HEIGHT = 12;
	/** For the word next to the switch. */
	private static final int WORD_WIDTH = 24;
	private static final float SMALL = 0.7F;

	private static final int KEY_HEIGHT = 13;
	private static final int WIDEST_KEY = 48;
	private static final int KEY_GAP = 2;

	private final OptionsScreen screen;
	private final Option option;

	OptionRow(OptionsScreen screen, Option option, int width) {
		super(0, 0, width, HEIGHT, option.displayName());
		this.screen = screen;
		this.option = option;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		KeyMapping key = this.keyAt(event.x(), event.y());

		if (key != null) {
			this.screen.chooseKey(key);
		} else {
			super.onClick(event, doubleClick);
		}
	}

	@Override
	public void onPress(InputWithModifiers input) {
		if (this.option.hasSwitch()) {
			PlayerOptions.choose(List.of(this.option), !this.option.isOn());
		} else {
			this.screen.chooseKey(this.option.keys().getFirst());
		}
	}

	@Override
	public Component getMessage() {
		if (this.option == null) {
			return super.getMessage();
		}

		Component value = this.option.hasSwitch() ? state(this.option.isOn()) : this.option.keys().getFirst().getTranslatedKeyMessage();
		return Component.translatable("gui.rex.options.narration", this.option.displayName(), value);
	}

	private Component keyName(KeyMapping key) {
		return this.screen.isChoosing(key) ? RexStyle.text("...") : RexStyle.key(key);
	}

	private int keyWidth(KeyMapping key) {
		return Mth.clamp(Minecraft.getInstance().font.width(this.keyName(key)) + 8, 16, WIDEST_KEY);
	}

	/** They are left of the word next to the switch, or in its place. */
	private int keysLeft() {
		int left = this.getRight() - 6 - (this.option.hasSwitch() ? SWITCH_WIDTH + 5 + WORD_WIDTH : 0);

		for (KeyMapping key : this.option.keys()) {
			left -= this.keyWidth(key) + KEY_GAP;
		}

		return this.option.keys().isEmpty() ? left : left + KEY_GAP;
	}

	private @Nullable KeyMapping keyAt(double x, double y) {
		int top = this.getY() + (HEIGHT - 1 - KEY_HEIGHT) / 2;
		int left = this.keysLeft();

		if (y < top || y >= top + KEY_HEIGHT) {
			return null;
		}

		for (KeyMapping key : this.option.keys()) {
			int width = this.keyWidth(key);

			if (x >= left && x < left + width) {
				return key;
			}

			left += width + KEY_GAP;
		}

		return null;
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
		graphics.fill(x, y, x + 2, bottom, !this.option.hasSwitch() ? RexStyle.VIOLET_BRIGHT : on ? RexStyle.GREEN : 0xFF3A3148);

		if (this.option.hasSwitch()) {
			this.extractSwitch(graphics, font, on, lit);
		}

		int textX = x + 8;
		int textWidth = this.keysLeft() - (this.option.keys().isEmpty() ? 0 : 4) - textX;
		graphics.text(font, RexStyle.fit(font, RexStyle.styled(this.option.displayName()), textWidth), textX, y + 4, on || lit ? RexStyle.WHITE : 0xFFB9AFD0, false);
		Component about = RexStyle.styled(this.option.about());
		// In a small window the line shrinks a little before it loses its end
		float scale = Mth.clamp((float) textWidth / font.width(about), 0.55F, SMALL);
		RexStyle.small(graphics, font, RexStyle.fit(font, about, (int) (textWidth / scale) + 1), textX, y + 15, scale, RexStyle.MUTED);

		KeyMapping pointed = this.isHovered() ? this.keyAt(mouseX, mouseY) : null;
		int keyX = this.keysLeft();

		for (KeyMapping key : this.option.keys()) {
			this.extractKey(graphics, font, key, keyX, key == pointed, mouseX, mouseY);
			keyX += this.keyWidth(key) + KEY_GAP;
		}
	}

	private void extractSwitch(GuiGraphicsExtractor graphics, Font font, boolean on, boolean lit) {
		int switchX = this.getRight() - SWITCH_WIDTH - 6;
		int switchY = this.getY() + (HEIGHT - 1 - SWITCH_HEIGHT) / 2;
		int color = on ? 0xFF2C8F4C : 0xFF3A3148;
		RexStyle.box(graphics, switchX, switchY, SWITCH_WIDTH, SWITCH_HEIGHT, lit ? RexStyle.WHITE : on ? RexStyle.GREEN : RexStyle.VIOLET, color, color);
		int knob = on ? switchX + SWITCH_WIDTH - 11 : switchX + 2;
		graphics.fill(knob, switchY + 2, knob + 9, switchY + SWITCH_HEIGHT - 2, RexStyle.WHITE);
		Component word = RexStyle.styled(state(on));
		graphics.text(font, word, switchX - 5 - font.width(word), switchY + 2, on ? RexStyle.GREEN : RexStyle.MUTED, false);
	}

	private void extractKey(GuiGraphicsExtractor graphics, Font font, KeyMapping key, int left, boolean lit, int mouseX, int mouseY) {
		boolean choosing = this.screen.isChoosing(key);
		int width = this.keyWidth(key);
		int top = this.getY() + (HEIGHT - 1 - KEY_HEIGHT) / 2;
		RexStyle.box(graphics, left, top, width, KEY_HEIGHT, choosing || lit ? RexStyle.WHITE : RexStyle.VIOLET_BRIGHT, choosing ? RexStyle.VIOLET : 0xFF33254F, choosing ? 0xFF38206F : 0xFF241C36);
		Component name = RexStyle.fit(font, this.keyName(key), width - 4);
		graphics.text(font, name, left + (width - font.width(name) + 1) / 2, top + 3, RexStyle.WHITE, false);

		if (lit && !choosing) {
			graphics.setTooltipForNextFrame(font, Component.translatable("gui.rex.options.key.tooltip", Component.translatable(key.getName())), mouseX, mouseY);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
