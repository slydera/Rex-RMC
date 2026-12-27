package io.github.slydera.rex.client.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Something in the black menus that scrolls where it doesn't fit, with a thin bar. */
public abstract class DarkScrollArea extends AbstractScrollArea {
	protected static final int BAR = 3;

	/** @param rate how far one step of the wheel goes */
	protected DarkScrollArea(int x, int y, int width, int height, Component message, int rate) {
		super(x, y, width, height, message, defaultSettings(rate));
	}

	@Override
	protected int scrollerHeight() {
		return Mth.clamp(this.height * this.height / Math.max(1, this.contentHeight()), 8, Math.max(8, this.height));
	}

	@Override
	protected void extractScrollbar(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (this.scrollable()) {
			int x = this.scrollBarX();
			graphics.fill(x, this.getY(), x + BAR, this.getBottom(), 0xFF1D1B1A);
			graphics.fill(x, this.scrollBarY(), x + BAR, this.scrollBarY() + this.scrollerHeight(), this.isOverScrollbar(mouseX, mouseY) ? DarkStyle.WHITE : 0xFF7A736C);
		}
	}

	@Override
	public int scrollbarWidth() {
		return BAR;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		this.updateScrolling(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isUp() || event.isDown()) {
			this.setScrollAmount(this.scrollAmount() + (event.isUp() ? -this.scrollRate() : this.scrollRate()));
			return true;
		}

		return false;
	}

	@Override
	public void playDownSound(SoundManager soundManager) {
		// It is not a button
	}
}
