package io.github.slydera.rex.client.smith;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.RoundBox;
import io.github.slydera.rex.smith.Ware;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** One of the recipes in the list. Where there is little room, only its picture. */
final class RecipeRow extends AbstractButton {
	static final int HEIGHT = 24;
	static final int GAP = 2;
	/** With only the picture. */
	static final int NARROW = 24;

	private final ShopLook look;
	private final Ware ware;
	private final ItemStack icon;
	private final boolean owned;
	private final Supplier<Component> state;
	private final BooleanSupplier selected;
	private final Runnable select;

	RecipeRow(ShopLook look, int width, Ware ware, boolean owned, Supplier<Component> state, BooleanSupplier selected, Runnable select) {
		super(0, 0, width, HEIGHT + GAP, ware.displayName());
		this.look = look;
		this.ware = ware;
		this.icon = ware.stack();
		this.owned = owned;
		this.state = state;
		this.selected = selected;
		this.select = select;
	}

	@Override
	public void onPress(InputWithModifiers input) {
		this.select.run();
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		Font font = Minecraft.getInstance().font;
		boolean on = this.selected.getAsBoolean();
		boolean lit = DarkStyle.isLit(this);
		int x = this.getX();
		int y = this.getY();
		RoundBox.draw(graphics, x, y, this.width, HEIGHT, 2.5F, 0.5F, on ? this.look.accent : lit ? 0xFF8A837B : 0xFF35322F, on ? this.look.tone(0xFF3A2414) : lit ? 0xFF292624 : 0xFF1B1918, on ? this.look.tone(0xFF1E1410) : 0xFF131211);
		graphics.fakeItem(this.icon, x + 4, y + 4);

		if (this.width > NARROW) {
			Component name = RexStyle.styled(this.ware.displayName());
			float room = this.width - 27.0F;
			DarkStyle.write(graphics, font, name, x + 23, y + 5, DarkStyle.fit(font, name, room, 0.8F), on || lit ? DarkStyle.WHITE : DarkStyle.TEXT);
			Component text = this.state.get();
			DarkStyle.write(graphics, font, text, x + 23, y + 14, DarkStyle.fit(font, text, room, 0.65F), this.owned ? DarkStyle.GREEN : DarkStyle.MUTED);
		} else if (this.isHovered()) {
			DarkStyle.tooltip(graphics, font, List.of(this.ware.displayName()), mouseX, mouseY);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
