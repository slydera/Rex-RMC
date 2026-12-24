package io.github.slydera.rex.client.backpack;

import io.github.slydera.rex.client.ui.RexStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;

/** Opens the backpack from the survival inventory. */
final class BackpackButton extends AbstractButton {
	private static final int GAP = 4;

	private final AbstractWidget neighbour;

	BackpackButton(AbstractWidget neighbour) {
		super(neighbour.getRight() + GAP, neighbour.getY() - 1, 20, 20, Component.translatable("gui.rex.backpack.title"));
		this.neighbour = neighbour;
		this.setTooltip(Tooltip.create(Component.translatable("gui.rex.backpack.open", BackpackClient.KEY.getTranslatedKeyMessage())));
	}

	@Override
	public void onPress(InputWithModifiers input) {
		Minecraft client = Minecraft.getInstance();
		// The server hands back what is on the cursor and in the crafting grid
		client.player.connection.send(new ServerboundContainerClosePacket(client.player.containerMenu.containerId));
		client.gui.setScreen(new BackpackScreen(true));
	}

	@Override
	public int getX() {
		return this.neighbour.getRight() + GAP;
	}

	@Override
	public boolean isMouseOver(double mouseX, double mouseY) {
		return this.isActive() && mouseX >= this.getX() && mouseX < this.getX() + this.width && mouseY >= this.getY() && mouseY < this.getY() + this.height;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		boolean lit = this.isHoveredOrFocused();
		RexStyle.box(graphics, this.getX(), this.getY(), this.width, this.height,
				lit ? RexStyle.WHITE : RexStyle.VIOLET_BRIGHT, RexStyle.VIOLET, RexStyle.PANEL_BOTTOM);
		BackpackStyle.icon(graphics, this.getX() + 2, this.getY() + 2);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
