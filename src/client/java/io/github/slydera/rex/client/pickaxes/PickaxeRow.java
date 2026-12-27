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
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;

/** A pickaxe in the list. While it is locked it is grey, and nothing happens when it is clicked. */
final class PickaxeRow extends AbstractButton {
	static final int HEIGHT = 30;
	private static final int GAP = 3;
	private static final int TEXT_X = 25;
	private static final int LOCK = 14;
	private static final int GREY = 0xFF7D7886;
	private static final int BACK_TOP = 0xFF1C1B21;
	private static final int BACK_BOTTOM = 0xFF151419;

	private final Pickaxe pickaxe;
	private final ItemStack icon;
	private final int rgb;
	private final BooleanSupplier selected;
	private final Runnable select;

	PickaxeRow(int width, PickaxePage page, boolean unlocked, BooleanSupplier selected, Runnable select) {
		super(0, 0, width, HEIGHT + GAP, page.pickaxe().displayName());
		this.pickaxe = page.pickaxe();
		this.icon = this.pickaxe.stack();
		this.rgb = page.rgb();
		this.selected = selected;
		this.select = select;
		this.active = unlocked;
	}

	private Component state() {
		return RexStyle.translated(this.active ? "pickaxes.unlocked" : "pickaxes.locked");
	}

	@Override
	public void onPress(InputWithModifiers input) {
		this.select.run();
	}

	@Override
	public Component getMessage() {
		return this.pickaxe == null ? super.getMessage() : Component.translatable("gui.rex.options.narration", this.pickaxe.displayName(), this.state());
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		Font font = Minecraft.getInstance().font;
		boolean on = this.selected.getAsBoolean();
		boolean lit = this.active && this.isHoveredOrFocused();
		int x = this.getX();
		int y = this.getY();

		if (this.active) {
			RexStyle.box(graphics, x, y, this.width, HEIGHT, lit ? RexStyle.WHITE : on ? ARGB.opaque(this.rgb) : RexStyle.VIOLET, 0xFF241C36, 0xFF181224);

			if (on || lit) {
				RexStyle.ramp(graphics, x + 1, y + 1, this.width - 2, HEIGHT - 2, this.rgb, on ? 0.6F : 0.25F);
			}

			graphics.fakeItem(this.icon, x + 5, y + 7);
		} else {
			RexStyle.box(graphics, x, y, this.width, HEIGHT, 0xFF34313B, BACK_TOP, BACK_BOTTOM);
			graphics.fakeItem(this.icon, x + 5, y + 7);
			// Items can't be drawn in grey, so most of the row's own colour goes over it
			graphics.fill(x + 4, y + 6, x + 22, y + 24, ARGB.color(200, ARGB.srgbLerp(0.5F, BACK_TOP, BACK_BOTTOM)));
			graphics.blit(RenderPipelines.GUI_TEXTURED, PickaxesScreen.LOCK, x + 5 + (16 - LOCK) / 2, y + 7 + (16 - LOCK) / 2, 0.0F, 0.0F, LOCK, LOCK, LOCK, LOCK);
		}

		int textWidth = this.width - TEXT_X - 3;
		Component name = RexStyle.styled(this.pickaxe.displayName());
		// A long name gets a little smaller before it loses its end
		float scale = Math.max(0.65F, Math.min(1.0F, (float) textWidth / font.width(name)));
		Component shown = RexStyle.fit(font, name, (int) Math.ceil(textWidth / scale));
		RexStyle.small(graphics, font, shown, x + TEXT_X, y + 6 + (1.0F - scale) * 4.0F, scale, this.active ? RexStyle.WHITE : GREY);
		RexStyle.small(graphics, font, this.state(), x + TEXT_X, y + 18, 0.7F, this.active ? RexStyle.GREEN : GREY);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
