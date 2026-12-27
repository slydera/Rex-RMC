package io.github.slydera.rex.client.pickaxes;

import java.util.function.BooleanSupplier;

import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.settings.Pickaxe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;

/** A pickaxe in the list, with whether the player owns it. */
final class PickaxeRow extends AbstractButton {
	static final int HEIGHT = 30;
	private static final int GAP = 3;
	private static final int TEXT_X = 25;

	private final Pickaxe pickaxe;
	private final ItemStack icon;
	private final int rgb;
	private final boolean owned;
	private final BooleanSupplier selected;
	private final Runnable select;

	PickaxeRow(int width, PickaxePage page, boolean owned, BooleanSupplier selected, Runnable select) {
		super(0, 0, width, HEIGHT + GAP, page.pickaxe().displayName());
		this.pickaxe = page.pickaxe();
		this.icon = this.pickaxe.stack();
		this.rgb = page.rgb();
		this.owned = owned;
		this.selected = selected;
		this.select = select;
	}

	private static Component state(boolean owned) {
		return RexStyle.translated(owned ? "pickaxes.owned" : "pickaxes.not_owned");
	}

	@Override
	public void onPress(InputWithModifiers input) {
		this.select.run();
	}

	@Override
	public Component getMessage() {
		return this.pickaxe == null ? super.getMessage() : Component.translatable("gui.rex.options.narration", this.pickaxe.displayName(), state(this.owned));
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		Font font = Minecraft.getInstance().font;
		boolean on = this.selected.getAsBoolean();
		boolean lit = this.isHoveredOrFocused();
		int x = this.getX();
		int y = this.getY();
		RexStyle.box(graphics, x, y, this.width, HEIGHT, lit ? RexStyle.WHITE : on ? ARGB.opaque(this.rgb) : RexStyle.VIOLET, 0xFF241C36, 0xFF181224);

		if (on || lit) {
			RexStyle.ramp(graphics, x + 1, y + 1, this.width - 2, HEIGHT - 2, this.rgb, on ? 0.6F : 0.25F);
		}

		graphics.fakeItem(this.icon, x + 5, y + 7);
		int textWidth = this.width - TEXT_X - 3;
		Component name = RexStyle.styled(this.pickaxe.displayName());
		// A long name gets a little smaller before it loses its end
		float scale = Math.max(0.65F, Math.min(1.0F, (float) textWidth / font.width(name)));
		Component shown = RexStyle.fit(font, name, (int) Math.ceil(textWidth / scale));
		RexStyle.small(graphics, font, shown, x + TEXT_X, y + 6 + (1.0F - scale) * 4.0F, scale, this.owned || on || lit ? RexStyle.WHITE : 0xFFB9AFD0);
		RexStyle.small(graphics, font, state(this.owned), x + TEXT_X, y + 18, 0.7F, this.owned ? RexStyle.GREEN : RexStyle.MUTED);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
