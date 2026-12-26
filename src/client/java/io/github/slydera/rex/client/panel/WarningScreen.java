package io.github.slydera.rex.client.panel;

import java.util.List;

import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.StyledButton;
import io.github.slydera.rex.settings.PanelPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Asks before the admin panel opens, as it is a cheat that everybody gets to know about. */
public final class WarningScreen extends Screen {
	private static final int WIDTH = 260;
	private static final int TITLE_HEIGHT = 22;
	private static final int PAD = 10;
	private static final int LINE_HEIGHT = 12;
	private static final int BUTTON_HEIGHT = 18;
	private static final int AMBER = 0xFFFFB02E;

	private final Component question;
	private List<FormattedCharSequence> lines = List.of();
	private int left;
	private int top;
	private int boxHeight;

	/** @param enables whether going on turns cheats on */
	WarningScreen(boolean enables) {
		super(Component.translatable("gui.rex.panel.warning.title"));
		this.question = RexStyle.translated(enables ? "panel.warning.enables" : "panel.warning.uses");
	}

	@Override
	protected void init() {
		this.lines = this.font.split(this.question, WIDTH - 2 * PAD);
		this.boxHeight = TITLE_HEIGHT + PAD + this.lines.size() * LINE_HEIGHT + PAD + BUTTON_HEIGHT + PAD;
		this.left = (this.width - WIDTH) / 2;
		this.top = (this.height - this.boxHeight) / 2;
		int buttonWidth = (WIDTH - 2 * PAD - 6) / 2;
		int buttonY = this.top + this.boxHeight - PAD - BUTTON_HEIGHT;
		this.addRenderableWidget(new StyledButton(this.left + PAD, buttonY, buttonWidth, BUTTON_HEIGHT, () -> RexStyle.translated("panel.warning.no"), this::onClose));
		this.addRenderableWidget(new StyledButton(this.left + PAD + buttonWidth + 6, buttonY, buttonWidth, BUTTON_HEIGHT, () -> RexStyle.translated("panel.warning.yes"), () -> {
			this.onClose();
			ClientPlayNetworking.send(new PanelPayloads.Accept());
		}).accent(AMBER).prominent());
	}

	@Override
	protected void setInitialFocus() {
		// Nothing, so that a stray key doesn't say yes
	}

	@Override
	public Component getNarrationMessage() {
		return Component.empty().append(this.title).append(". ").append(this.question);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		RexStyle.box(graphics, this.left - 1, this.top - 1, WIDTH + 2, this.boxHeight + 2, 0xFF0B0714, 0xFF0B0714, 0xFF0B0714);
		RexStyle.box(graphics, this.left, this.top, WIDTH, this.boxHeight, AMBER, RexStyle.PANEL_TOP, RexStyle.PANEL_BOTTOM);
		graphics.fillGradient(this.left + 1, this.top + 1, this.left + WIDTH - 1, this.top + TITLE_HEIGHT, 0xFFB8740E, 0xFF7A4608);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		this.sign(graphics, this.left + PAD, this.top + 6);
		RexStyle.outlined(graphics, this.font, RexStyle.translated("panel.warning.header"), this.left + PAD + 17, this.top + 7, RexStyle.WHITE);

		for (int i = 0; i < this.lines.size(); i++) {
			graphics.text(this.font, this.lines.get(i), this.left + PAD, this.top + TITLE_HEIGHT + PAD + i * LINE_HEIGHT, RexStyle.WHITE, false);
		}
	}

	/** A triangle with an exclamation mark. */
	private void sign(GuiGraphicsExtractor graphics, int x, int y) {
		for (int row = 0; row < 11; row++) {
			int half = row / 2 + 1;
			graphics.fill(x + 6 - half, y + row, x + 6 + half, y + row + 1, 0xFFFFE08A);
		}

		graphics.fill(x + 5, y + 3, x + 7, y + 7, 0xFF3A2205);
		graphics.fill(x + 5, y + 8, x + 7, y + 10, 0xFF3A2205);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
