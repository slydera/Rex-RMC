package io.github.slydera.rex.client.pickaxes;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.ui.ModelView;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.TurningView;
import io.github.slydera.rex.smith.Ware;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

/** The chosen pickaxe in 3D. It turns by itself, or with the mouse, and the wheel brings it closer. */
public class PickaxeStage extends TurningView {
	private static final Identifier GLOW = RexMod.id("textures/gui/worlds/glow.png");
	private static final int PLATE_HEIGHT = 31;
	private static final float USUAL_PITCH = 14.0F;

	private final Font font;
	private final @Nullable PickaxePage page;
	private final ItemStack stack;
	private final ItemStackRenderState item = new ItemStackRenderState();

	protected PickaxeStage(Font font, int x, int y, int width, int height, PickaxePage page) {
		super(x, y, width, height, page.pickaxe().displayName(), USUAL_PITCH);
		this.font = font;
		this.page = page;
		this.stack = page.pickaxe().stack();
	}

	/** Of something else, in a menu that draws its own {@link #stage}. */
	protected PickaxeStage(Font font, int x, int y, int width, int height, Ware ware) {
		super(x, y, width, height, ware.displayName(), USUAL_PITCH);
		this.font = font;
		this.page = null;
		this.stack = ware.stack();
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		this.turn();
		this.stage(graphics);
	}

	/** Everything around the pickaxe, and then itself. Other menus have a look of their own. */
	protected void stage(GuiGraphicsExtractor graphics) {
		int x = this.getX();
		int y = this.getY();
		int viewHeight = this.height - PLATE_HEIGHT;
		RexStyle.box(graphics, x, y, this.width, this.height, RexStyle.VIOLET, 0xFF0D0A16, ARGB.srgbLerp(0.22F, 0xFF0D0A16, ARGB.opaque(this.page.rgb())));

		graphics.enableScissor(x + 1, y + 1, x + this.width - 1, y + this.height - 1);
		int glow = Math.max(this.width, viewHeight) * 5 / 4;
		float breath = 0.5F + 0.06F * Mth.sin(Util.getMillis() % 5000L / 5000.0F * Mth.TWO_PI);
		graphics.blit(RenderPipelines.GUI_TEXTURED, GLOW, x + (this.width - glow) / 2, y + (viewHeight - glow) / 2, 0.0F, 0.0F, glow, glow, glow, glow, ARGB.color(breath, this.page.rgb()));
		this.pickaxe(graphics, x + 1, y + 1, this.width - 2, viewHeight - 1);
		graphics.disableScissor();

		int plateY = y + viewHeight;
		graphics.fill(x + 1, plateY, x + this.width - 1, y + this.height - 1, 0xB80B0714);
		graphics.fill(x + 1, plateY, x + this.width - 1, plateY + 1, ARGB.color(0.6F, this.page.rgb()));
		Component name = RexStyle.styled(this.page.pickaxe().displayName());
		float scale = Math.min(1.0F, (this.width - 8.0F) / this.font.width(name));
		RexStyle.small(graphics, this.font, name, x + (this.width - this.font.width(name) * scale) / 2.0F, plateY + 7 + (1.0F - scale) * 4.0F, scale, RexStyle.WHITE);
		Component hint = RexStyle.translated("pickaxes.turn");
		float hintScale = Math.min(0.7F, (this.width - 8.0F) / this.font.width(hint));
		RexStyle.small(graphics, this.font, hint, x + (this.width - this.font.width(hint) * hintScale) / 2.0F, plateY + 20, hintScale, RexStyle.MUTED);
	}

	/** By how many degrees it has to be turned to be seen from its best side at first. */
	protected float front() {
		return 0.0F;
	}

	/** The pickaxe alone, as large as fits. */
	protected final void pickaxe(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		Minecraft client = Minecraft.getInstance();
		client.getItemModelResolver().updateForTopItem(this.item, this.stack, ItemDisplayContext.NONE, client.level, client.player, 0);
		AABB box = this.item.getModelBoundingBox();
		// It has to fit from every side, as it turns
		double across = Math.max(0.1, Math.hypot(box.getXsize(), box.getZsize()));
		double size = Math.min(height * 0.88 / Math.max(0.1, box.getYsize()), width * 1.12 / across);

		float shownYaw = this.shownYaw();
		float shownPitch = this.shownPitch();
		float bob = 0.015F * Mth.sin(Util.getMillis() % 4000L / 4000.0F * Mth.TWO_PI);
		float scale = (float) size * this.shownSize();

		ModelView.draw(graphics, x, y, width, height, scale, this.item.usesBlockLight(), (pose, collector) -> {
			pose.translate(0.0F, bob, 0.0F);
			pose.rotate(new Quaternionf().rotationX(shownPitch * Mth.DEG_TO_RAD).rotateY((shownYaw + this.front()) * Mth.DEG_TO_RAD));
			pose.translate(-box.getCenter().x, -box.getCenter().y, -box.getCenter().z);
			this.item.submit(pose, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		});
	}
}
