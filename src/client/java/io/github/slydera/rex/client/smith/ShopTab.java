package io.github.slydera.rex.client.smith;

import io.github.slydera.rex.client.ui.DarkStyle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;

/** The name of a shop at the top of the recipes, which opens those of that shop. */
final class ShopTab extends AbstractButton {
	private static final int PAD = 5;

	private final Font font;
	private final ShopLook look;
	private final Component name;
	private final boolean open;
	private final Runnable action;

	ShopTab(Font font, int x, int y, int height, ShopLook look, boolean open, Runnable action) {
		super(x, y, font.width(look.text("header")) + PAD * 2, height, look.text("header"));
		this.font = font;
		this.look = look;
		this.name = look.text("header");
		this.open = open;
		this.action = action;
	}

	@Override
	public void onPress(InputWithModifiers input) {
		if (!this.open) {
			this.action.run();
		}
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		boolean lit = !this.open && DarkStyle.isLit(this);

		if (this.open) {
			graphics.fillGradient(this.getX(), this.getY(), this.getRight(), this.getBottom(), 0, ARGB.color(0.28F, this.look.accent));
			graphics.fill(this.getX(), this.getBottom() - 1, this.getRight(), this.getBottom(), this.look.accent);
		}

		graphics.text(this.font, this.name, this.getX() + PAD, this.getY() + 5, this.open ? DarkStyle.WHITE : lit ? DarkStyle.TEXT : DarkStyle.MUTED, false);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
