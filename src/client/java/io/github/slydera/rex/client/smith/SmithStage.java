package io.github.slydera.rex.client.smith;

import io.github.slydera.rex.client.pickaxes.PickaxePage;
import io.github.slydera.rex.client.pickaxes.PickaxeStage;
import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.RoundBox;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.smith.Ware;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** What a recipe is for in 3D, in the light of the shop. */
final class SmithStage extends PickaxeStage {
	private static final int GEAR_LIGHT = 0x3FA8C8;

	private final ShopLook look;
	private final int rgb;

	SmithStage(Font font, int x, int y, int width, int height, Ware ware) {
		super(font, x, y, width, height, ware);
		this.look = ShopLook.of(ware.shop());
		this.rgb = ware instanceof Pickaxe pickaxe ? PickaxePage.of(pickaxe).rgb() : GEAR_LIGHT;
	}

	/** What is worn on the back is made to be seen from behind. */
	@Override
	protected float front() {
		return this.look == ShopLook.GEAR ? 180.0F : 0.0F;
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
		DarkStyle.light(graphics, x - this.width / 4, y + this.height * 3 / 5, this.width * 3 / 2, this.height, this.look.glow(), 0.42F + breath);
		this.pickaxe(graphics, x + 1, y + 1, this.width - 2, this.height - 2);
		graphics.disableScissor();
	}
}
