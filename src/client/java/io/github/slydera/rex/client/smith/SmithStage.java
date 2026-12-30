package io.github.slydera.rex.client.smith;

import io.github.slydera.rex.client.pickaxes.PickaxePage;
import io.github.slydera.rex.client.pickaxes.PickaxeStage;
import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.RoundBox;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** The pickaxe of a recipe in 3D, in the light of the forge. */
final class SmithStage extends PickaxeStage {
	private final int rgb;

	SmithStage(Font font, int x, int y, int width, int height, PickaxePage page) {
		super(font, x, y, width, height, page);
		this.rgb = page.rgb();
	}

	@Override
	protected void stage(GuiGraphicsExtractor graphics) {
		int x = this.getX();
		int y = this.getY();
		RoundBox.draw(graphics, x, y, this.width, this.height, 3.0F, 0.5F, 0xFF3D3A37, 0xFF0A0A0A, 0xFF171514);
		graphics.enableScissor(x + 1, y + 1, x + this.width - 1, y + this.height - 1);
		float breath = 0.05F * Mth.sin(Util.getMillis() % 5000L / 5000.0F * Mth.TWO_PI);
		int light = Math.max(this.width, this.height) * 5 / 4;
		DarkStyle.light(graphics, x + (this.width - light) / 2, y + (this.height - light) / 2, light, light, this.rgb, 0.42F + breath);
		DarkStyle.light(graphics, x - this.width / 4, y + this.height * 3 / 5, this.width * 3 / 2, this.height, 0xFF6A1E, 0.42F + breath);
		this.pickaxe(graphics, x + 1, y + 1, this.width - 2, this.height - 2);
		graphics.disableScissor();
	}
}
