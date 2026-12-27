package io.github.slydera.rex.client.pickaxes;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.ui.ModelView;
import io.github.slydera.rex.client.ui.RexStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;

/** The chosen pickaxe in 3D. It turns by itself, or with the mouse, and the wheel brings it closer. */
public class PickaxeStage extends AbstractWidget {
	private static final Identifier GLOW = RexMod.id("textures/gui/worlds/glow.png");
	private static final int PLATE_HEIGHT = 31;
	private static final float TURN_PER_SECOND = 32.0F;
	private static final float USUAL_PITCH = 14.0F;
	private static final float START_YAW = 25.0F;
	private static final float MAX_ZOOM = 3.0F;
	/** How long it stays as the player has left it. */
	private static final long REST_MILLIS = 2500;
	/** How long a pickaxe takes to spin in after it was chosen. */
	private static final float ARRIVAL_MILLIS = 700.0F;

	private final Font font;
	private final PickaxePage page;
	private final ItemStackRenderState item = new ItemStackRenderState();
	private float yaw = START_YAW;
	private float pitch = USUAL_PITCH;
	private float zoom = 1.0F;
	private boolean held;
	private long heldUntil;
	private long arrivedAt = Util.getMillis();
	private long lastFrame = Util.getMillis();

	protected PickaxeStage(Font font, int x, int y, int width, int height, PickaxePage page) {
		super(x, y, width, height, page.pickaxe().displayName());
		this.font = font;
		this.page = page;
	}

	/** Shows it off once more. */
	public void arrive() {
		this.arrivedAt = Util.getMillis();
		this.yaw = START_YAW;
		this.pitch = USUAL_PITCH;
		this.zoom = 1.0F;
		this.heldUntil = 0L;
	}

	/** Takes over how the pickaxe is turned when the window has changed its size. */
	public void continueFrom(PickaxeStage other) {
		this.yaw = other.yaw;
		this.pitch = other.pitch;
		this.zoom = other.zoom;
		this.heldUntil = other.heldUntil;
		this.arrivedAt = other.arrivedAt;
	}

	float yaw() {
		return this.yaw;
	}

	float zoom() {
		return this.zoom;
	}

	private void turn() {
		long now = Util.getMillis();
		float seconds = Math.min(now - this.lastFrame, 200L) / 1000.0F;
		this.lastFrame = now;

		if (!this.held && now >= this.heldUntil) {
			this.yaw += TURN_PER_SECOND * seconds;
			this.pitch = Mth.lerp(1.0F - (float) Math.exp(-3.0F * seconds), this.pitch, USUAL_PITCH);
		}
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

	/** The pickaxe alone, as large as fits. */
	protected final void pickaxe(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		Minecraft client = Minecraft.getInstance();
		client.getItemModelResolver().updateForTopItem(this.item, this.page.pickaxe().stack(), ItemDisplayContext.NONE, client.level, client.player, 0);
		AABB box = this.item.getModelBoundingBox();
		// It has to fit from every side, as it turns
		double across = Math.max(0.1, Math.hypot(box.getXsize(), box.getZsize()));
		double size = Math.min(height * 0.88 / Math.max(0.1, box.getYsize()), width * 1.12 / across);

		float arrived = Mth.clamp((Util.getMillis() - this.arrivedAt) / ARRIVAL_MILLIS, 0.0F, 1.0F);
		float missing = (float) Math.pow(1.0F - arrived, 3.0);
		float shownYaw = this.yaw - missing * 270.0F;
		float shownPitch = this.pitch;
		float bob = 0.015F * Mth.sin(Util.getMillis() % 4000L / 4000.0F * Mth.TWO_PI);
		float scale = (float) size * this.zoom * (1.0F - 0.45F * missing);

		ModelView.draw(graphics, x, y, width, height, scale, this.item.usesBlockLight(), (pose, collector) -> {
			pose.translate(0.0F, bob, 0.0F);
			pose.rotate(new Quaternionf().rotationX(shownPitch * Mth.DEG_TO_RAD).rotateY(shownYaw * Mth.DEG_TO_RAD));
			pose.translate(-box.getCenter().x, -box.getCenter().y, -box.getCenter().z);
			this.item.submit(pose, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		});
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		this.held = true;
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dx, double dy) {
		this.yaw += (float) dx * 1.6F;
		this.pitch = Mth.clamp(this.pitch + (float) dy * 1.2F, -80.0F, 80.0F);
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		this.held = false;
		this.heldUntil = Util.getMillis() + REST_MILLIS;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		this.zoom = Mth.clamp(this.zoom * (float) Math.pow(1.15, scrollY), 0.7F, MAX_ZOOM);
		return true;
	}

	@Override
	public void playDownSound(SoundManager soundManager) {
		// It is not a button
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, this.getMessage());
	}
}
