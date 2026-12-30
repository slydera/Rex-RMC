package io.github.slydera.rex.client.ui;

import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** A button of the black menus. It can say something more in small letters below, such as why it doesn't work. */
public class DarkButton extends AbstractButton {
	private static final float NOTE = 0.7F;

	private final Supplier<Component> label;
	private final Runnable action;
	private Supplier<@Nullable Component> note = () -> null;
	private @Nullable IntUnaryOperator hot;
	private int accent = DarkStyle.WHITE;

	public DarkButton(int x, int y, int width, int height, Supplier<Component> label, Runnable action) {
		super(x, y, width, height, label.get());
		this.label = label;
		this.action = action;
	}

	/** @param note null for nothing */
	public final DarkButton note(Supplier<@Nullable Component> note) {
		this.note = note;
		return this;
	}

	/** Glows while it works, for the one thing that everything here is about. @param tone from the colours of iron in the fire to those that it has */
	public final DarkButton hot(IntUnaryOperator tone) {
		this.hot = tone;
		return this;
	}

	/** The colour of its edge while it is lit. */
	public final DarkButton accent(int color) {
		this.accent = color;
		return this;
	}

	@Override
	public Component getMessage() {
		if (this.label == null) {
			return super.getMessage();
		}

		Component more = this.note.get();
		return more == null ? this.label.get() : CommonComponents.joinForNarration(this.label.get(), more);
	}

	@Override
	public void onPress(InputWithModifiers input) {
		this.action.run();
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		boolean lit = this.active && DarkStyle.isLit(this);
		boolean glows = this.hot != null && this.active;
		int x = this.getX();
		int y = this.getY();
		int color = !this.active ? 0xFF85807A : lit ? DarkStyle.WHITE : DarkStyle.TEXT;

		if (glows) {
			float pulse = 0.5F + 0.5F * Mth.sin(Util.getMillis() % 1600L / 1600.0F * Mth.TWO_PI);
			RoundBox.glow(graphics, x, y, this.width, this.height, 3.0F, 5.0F, this.hot.applyAsInt(0xFFFF7A1C) & 0xFFFFFF, lit ? 0.75F : 0.3F + 0.3F * pulse);
			RoundBox.draw(graphics, x, y, this.width, this.height, 3.0F, 0.5F, lit ? DarkStyle.WHITE : this.hot.applyAsInt(0xFFFFC27A), this.hot.applyAsInt(lit ? 0xFFFFA63F : 0xFFF28A22), this.hot.applyAsInt(lit ? 0xFFE25A12 : 0xFFB53C08));
		} else if (this.active) {
			RoundBox.draw(graphics, x, y, this.width, this.height, 3.0F, 0.5F, lit ? this.accent : 0xFF5C5752, lit ? 0xFF3B352F : 0xFF2B2826, lit ? 0xFF231F1C : 0xFF161413);
		} else {
			RoundBox.draw(graphics, x, y, this.width, this.height, 3.0F, 0.5F, 0xFF35322F, 0xFF161514, 0xFF100F0E);
		}

		Font font = Minecraft.getInstance().font;
		Component text = this.label.get();
		Component more = this.note.get();
		float middle = x + this.width / 2.0F;
		float room = this.width - 8.0F;
		float scale = DarkStyle.fit(font, text, room, 1.0F);
		float textY = y + (this.height - 8) / 2.0F - (more == null ? 0.0F : 4.0F);

		if (glows) {
			// A dark edge, as the button is as bright as the letters
			RexStyle.small(graphics, font, text, middle - font.width(text) * scale / 2.0F, textY, scale, DarkStyle.WHITE);
		} else {
			DarkStyle.centered(graphics, font, text, middle, textY + (1.0F - scale) * 4.0F, scale, color);
		}

		if (more != null) {
			float small = DarkStyle.fit(font, more, room, NOTE);
			DarkStyle.centered(graphics, font, more, middle, textY + 10.0F, small, glows ? this.hot.applyAsInt(0xFFFFE9CF) : this.active ? DarkStyle.MUTED : ARGB.srgbLerp(0.35F, this.accent, 0xFF000000));
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
