package io.github.slydera.rex.client.mine;

import java.util.function.BooleanSupplier;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.mine.MineWorld;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** A world to choose: its island, bobbing in the sky, with a name plate below. */
final class FloatingIsland extends AbstractWidget {
	private static final Identifier GLOW = RexMod.id("textures/gui/worlds/glow.png");
	private static final Identifier LOCK = RexMod.id("textures/gui/worlds/lock.png");
	private static final int PLATE_HEIGHT = 28;
	private static final int PICTURE_SIZE = 512;

	private final Font font;
	private final MineWorld world;
	private final Identifier picture;
	private final BooleanSupplier selected;
	private final BooleanSupplier locked;
	private final Runnable select;
	private final Runnable join;
	private float light;

	FloatingIsland(Font font, int x, int y, int width, int height, MineWorld world, BooleanSupplier selected, BooleanSupplier locked, Runnable select, Runnable join) {
		super(x, y, width, height, world.displayName());
		this.font = font;
		this.world = world;
		this.picture = RexMod.id("textures/gui/worlds/" + world.id + ".png");
		this.selected = selected;
		this.locked = locked;
		this.select = select;
		this.join = join;
		this.light = selected.getAsBoolean() ? 1.0F : 0.0F;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		boolean on = this.selected.getAsBoolean();
		boolean lit = this.isHoveredOrFocused();
		this.light = Mth.approach(this.light, lit ? 1.0F : on ? 0.6F : 0.0F, 0.08F);

		int size = Math.min(this.width - 6, this.height - PLATE_HEIGHT - 8);
		float bob = Mth.sin(Util.getMillis() % 6000L / 6000.0F * Mth.TWO_PI + this.world.number) * 2.5F;
		float grow = 0.96F + this.light * 0.04F;
		int middle = this.getX() + this.width / 2;
		int plateY = this.getBottom() - PLATE_HEIGHT;

		graphics.pose().pushMatrix();
		graphics.pose().translate(middle, (this.getY() + plateY) / 2.0F + bob);
		graphics.pose().scale(grow * size / PICTURE_SIZE, grow * size / PICTURE_SIZE);
		int glow = PICTURE_SIZE * 5 / 4;
		graphics.blit(RenderPipelines.GUI_TEXTURED, GLOW, -glow / 2, -glow / 2, 0.0F, 0.0F, glow, glow, glow, glow, ARGB.color(0.2F + this.light * 0.3F, this.world.rgb));
		graphics.blit(RenderPipelines.GUI_TEXTURED, this.picture, -PICTURE_SIZE / 2, -PICTURE_SIZE / 2, 0.0F, 0.0F, PICTURE_SIZE, PICTURE_SIZE, PICTURE_SIZE, PICTURE_SIZE,
				this.locked.getAsBoolean() ? 0xFF3B3557 : 0xFFFFFFFF);
		graphics.pose().popMatrix();

		if (this.locked.getAsBoolean()) {
			graphics.blit(RenderPipelines.GUI_TEXTURED, LOCK, middle - 16, (this.getY() + plateY) / 2 - 16, 0.0F, 0.0F, 32, 32, 32, 32);
		}

		Component number = RexStyle.translated("worlds.number", this.world.number);
		Component name = RexStyle.styled(this.world.displayName());
		int plateWidth = Math.min(this.width - 8, Math.max(this.font.width(number), this.font.width(name)) + 28);
		int plateX = middle - plateWidth / 2;
		int accent = ARGB.opaque(this.world.rgb);
		RexStyle.box(graphics, plateX, plateY, plateWidth, PLATE_HEIGHT - 2, lit ? RexStyle.WHITE : on ? accent : RexStyle.VIOLET, 0xF0201733, 0xF0120D1D);
		graphics.text(this.font, number, middle - this.font.width(number) / 2, plateY + 4, accent, false);
		RexStyle.outlined(graphics, this.font, name, middle - this.font.width(name) / 2, plateY + 15, RexStyle.WHITE);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		this.select.run();

		if (doubleClick) {
			this.join.run();
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isSelection()) {
			this.select.run();
			return true;
		}

		return false;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, Component.translatable("title.rex.mine.world", this.world.number), this.world.displayName());
	}
}
