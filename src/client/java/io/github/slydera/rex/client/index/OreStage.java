package io.github.slydera.rex.client.index;

import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.RoundBox;
import io.github.slydera.rex.client.ui.TurningView;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** One ore in 3D with all of its effects, in the colour of its tier. */
final class OreStage extends TurningView {
	private static final float USUAL_PITCH = 22.0F;
	private static final int HINT_HEIGHT = 12;

	private final Font font;
	private final OreGuide guide;

	OreStage(Font font, int x, int y, int width, int height, OreGuide guide) {
		super(x, y, width, height, guide.name(), USUAL_PITCH);
		this.font = font;
		this.guide = guide;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		this.turn();
		int x = this.getX();
		int y = this.getY();
		int rgb = this.guide.tier().rgb;
		int color = ARGB.opaque(rgb);
		RoundBox.draw(graphics, x, y, this.width, this.height, 3.0F, 0.5F, ARGB.srgbLerp(0.15F, color, 0xFF000000), ARGB.srgbLerp(0.5F, color, 0xFF000000), ARGB.srgbLerp(0.93F, color, 0xFF000000));
		graphics.enableScissor(x + 1, y + 1, x + this.width - 1, y + this.height - 1);
		int light = Math.max(this.width, this.height) * 5 / 4;
		float breath = 0.05F * Mth.sin(Util.getMillis() % 5000L / 5000.0F * Mth.TWO_PI);
		DarkStyle.light(graphics, x + (this.width - light) / 2, y + (this.height - HINT_HEIGHT - light) / 2, light, light, rgb, 0.4F + breath);
		graphics.disableScissor();
		// There has to be some room for the effects around the block
		float block = Math.min(this.width / 2.1F, (this.height - HINT_HEIGHT) / 2.1F);
		this.guide.picture().draw(graphics, x + 1, y + 1, this.width - 2, this.height - 2, HINT_HEIGHT / 2.0F, block * this.shownSize(), this.shownYaw(), this.shownPitch());
		Component hint = RexStyle.translated("pickaxes.turn");
		float scale = DarkStyle.fit(this.font, hint, this.width - 8.0F, 0.65F);
		RexStyle.small(graphics, this.font, hint, x + (this.width - this.font.width(hint) * scale) / 2.0F, y + this.height - 9.0F, scale, 0xFFB9B3AB);
	}
}
