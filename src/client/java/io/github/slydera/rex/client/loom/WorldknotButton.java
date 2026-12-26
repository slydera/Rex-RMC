package io.github.slydera.rex.client.loom;

import java.util.ArrayList;
import java.util.List;

import io.github.slydera.rex.loom.Loom;
import io.github.slydera.rex.loom.Worldknot;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** A line of the loom's book: a world, and all that its knot needs when the mouse is on it. */
final class WorldknotButton extends AbstractButton {
	static final int HEIGHT = 27;
	private static final int WIDTH = 102;
	/** The slots of the game's recipe book, the second one for what can't be made yet. */
	private static final Identifier ENOUGH = Identifier.withDefaultNamespace("recipe_book/slot_craftable");
	private static final Identifier LACKING = Identifier.withDefaultNamespace("recipe_book/slot_uncraftable");
	private static final int SLOT = 25;

	private final WorldloomScreen screen;
	private final Worldknot knot;

	WorldknotButton(WorldloomScreen screen, Worldknot knot, int x, int y) {
		super(x, y, WIDTH, HEIGHT - 1, knot.world.displayName());
		this.screen = screen;
		this.knot = knot;
	}

	@Override
	public void onPress(InputWithModifiers input) {
		this.screen.pick(this.screen.picked() == this.knot ? null : this.knot);
	}

	private boolean has(int thread) {
		Worldknot.Thread needed = this.knot.threads.get(thread);
		return this.screen.owned(needed) + this.screen.inside(needed, thread) >= needed.count();
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		int x = this.getX();
		int y = this.getY();
		boolean picked = this.screen.picked() == this.knot;
		boolean enough = true;

		for (int i = 0; i < Worldknot.THREADS; i++) {
			enough &= this.has(i);
		}

		if (picked || this.isHoveredOrFocused()) {
			graphics.fill(x, y, x + this.width, y + this.height, picked ? 0xFFFFFFFF : 0x80FFFFFF);
			graphics.fill(x + 1, y + 1, x + this.width - 1, y + this.height - 1, picked ? 0xFF8B8B8B : 0xFFB4B4B4);
		}

		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, enough ? ENOUGH : LACKING, x, y, SLOT, SLOT);
		graphics.item(new ItemStack(Loom.item(this.knot)), x + 4, y + 4);
		Font font = Minecraft.getInstance().font;
		graphics.text(font, this.getMessage(), x + SLOT + 5, y + 4, picked ? 0xFFFFFFFF : 0xFF404040, picked);
		graphics.text(font, Component.translatable("gui.rex.worldloom.number", this.knot.world.number), x + SLOT + 5, y + 14, picked ? 0xFFE0E0E0 : 0xFF6A6A6A, false);

		if (this.isHovered()) {
			graphics.setComponentTooltipForNextFrame(font, this.ingredients(), mouseX, mouseY);
		}
	}

	private List<Component> ingredients() {
		List<Component> lines = new ArrayList<>();
		lines.add(new ItemStack(Loom.item(this.knot)).getHoverName());

		for (int i = 0; i < Worldknot.THREADS; i++) {
			Worldknot.Thread thread = this.knot.threads.get(i);
			lines.add(Component.translatable("gui.rex.worldloom.need", thread.count(), WorldloomScreen.shown(thread).getHoverName()).withStyle(this.has(i) ? ChatFormatting.GREEN : ChatFormatting.GRAY));
		}

		if (this.screen.picked() != this.knot) {
			lines.add(Component.translatable("gui.rex.worldloom.pick").withStyle(ChatFormatting.DARK_GRAY));
		}

		return lines;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
