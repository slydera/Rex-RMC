package io.github.slydera.rex.client.smith;

import java.util.Comparator;

import io.github.slydera.rex.OwnedWares;
import io.github.slydera.rex.client.ui.DarkButton;
import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.ModelView;
import io.github.slydera.rex.client.ui.RoundBox;
import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.Smith;
import io.github.slydera.rex.smith.WareRecipe;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

/** What pops up when a player walks into a shop. */
public final class WelcomeScreen extends Screen {
	private static final int WIDTH = 212;
	private static final int BUTTON_WIDTH = 164;
	private static final int BUTTON_HEIGHT = 24;
	private static final int BUTTON_GAP = 5;
	private static final int EMBLEM = 56;
	/** Of the emblem and the two titles. */
	private static final int HEAD = 102;
	private static final int HEIGHT = HEAD + BUTTON_HEIGHT * 3 + BUTTON_GAP * 2 + 14;
	/** For the anvil of the blacksmith, and a bit smaller and tilted for gear. */
	private static final float EMBLEM_SIZE = 38.0F;

	private final ShopLook look;
	/** What the shop is about. */
	private final ItemStack sign;
	private final ItemStackRenderState emblem = new ItemStackRenderState();
	private final long openedAt = Util.getMillis();
	private int left;
	private int top;
	private DarkButton talk;
	private DarkButton recipes;
	/** What the note of the recipes says, which is only worked out once a tick. */
	private @Nullable Component news;

	public WelcomeScreen(Shop shop) {
		super(Component.translatable("gui.rex." + shop.id + ".title"));
		this.look = ShopLook.of(shop);
		this.sign = shop == Shop.SMITH ? new ItemStack(Items.ANVIL) : WareRecipe.of(shop).getFirst().ware().stack();
	}

	@Override
	protected void init() {
		this.left = (this.width - WIDTH) / 2;
		this.top = (this.height - HEIGHT) / 2;
		int x = (this.width - BUTTON_WIDTH) / 2;
		int y = this.top + HEAD;
		this.talk = this.addRenderableWidget(this.look.button(x, y, BUTTON_WIDTH, BUTTON_HEIGHT, () -> this.look.text("talk"), () -> SmithMenus.talk(this.minecraft.player, this.look.shop)));
		this.recipes = this.addRenderableWidget(this.look.button(x, y + BUTTON_HEIGHT + BUTTON_GAP, BUTTON_WIDTH, BUTTON_HEIGHT, () -> this.look.text("recipes"), () -> SmithMenus.openRecipes(this.look.shop))
				.note(() -> this.news));
		this.addRenderableWidget(this.look.button(x, y + (BUTTON_HEIGHT + BUTTON_GAP) * 2, BUTTON_WIDTH, BUTTON_HEIGHT, () -> this.look.text("leave"), this::onClose));
		this.update();
	}

	private void update() {
		boolean met = Smith.state(this.minecraft.player).hasMet(this.look.shop);
		this.talk.active = this.look.shop.nearest(this.minecraft.player) != null;
		this.recipes.active = met;
		this.news = met ? this.closest() : this.look.text("recipes.locked");
	}

	/** How far the player is with the recipe that needs the least more, or null if they have them all. */
	private @Nullable Component closest() {
		return WareRecipe.of(this.look.shop).stream().filter(recipe -> !OwnedWares.has(this.minecraft.player, recipe.ware()))
				.map(recipe -> RecipeProgress.of(this.minecraft.player, recipe))
				.max(Comparator.comparingDouble(progress -> (double) progress.done() / progress.lines().size()))
				.map(progress -> this.look.text(progress.isComplete() ? "recipes.ready" : "recipes.progress", progress.recipe().ware().displayName(), progress.done(), progress.lines().size()))
				.orElse(null);
	}

	@Override
	protected void setInitialFocus() {
		// Nothing is lit up until the player uses the keyboard
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		this.look.window(graphics, this.left, this.top, WIDTH, HEIGHT);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		int middle = this.width / 2;
		this.emblem(graphics, middle - EMBLEM / 2, this.top + 6);
		DarkStyle.centered(graphics, this.font, this.look.text("header"), middle, this.top + 62, 2.0F, DarkStyle.WHITE);
		Component name = this.look.text("name");
		float scale = 0.85F;
		float half = this.font.width(name) * scale / 2.0F;
		int nameY = this.top + 83;
		DarkStyle.centered(graphics, this.font, name, middle, nameY, scale, this.look.accent);
		float line = BUTTON_WIDTH / 2.0F - half - 6.0F;
		int clear = ARGB.color(0, this.look.accent);
		RoundBox.line(graphics, middle - BUTTON_WIDTH / 2.0F, nameY + 4, line, clear, this.look.tone(0xFFB56A2E));
		RoundBox.line(graphics, middle + half + 6.0F, nameY + 4, line, this.look.tone(0xFFB56A2E), clear);
		super.extractRenderState(graphics, mouseX, mouseY, a);
	}

	/** What the shop is about, in its light. */
	private void emblem(GuiGraphicsExtractor graphics, int x, int y) {
		float arrived = Mth.clamp((Util.getMillis() - this.openedAt) / 450.0F, 0.0F, 1.0F);
		float missing = (float) Math.pow(1.0F - arrived, 3.0);
		int light = EMBLEM * 2;
		float breath = 0.5F + 0.07F * Mth.sin(Util.getMillis() % 3400L / 3400.0F * Mth.TWO_PI);
		graphics.enableScissor(this.left + 1, this.top + 1, this.left + WIDTH - 1, this.top + HEIGHT - 1);
		DarkStyle.light(graphics, x + (EMBLEM - light) / 2, y + (EMBLEM - light) / 2 + 4, light, light, this.look.glow(), breath * arrived);
		graphics.disableScissor();
		this.minecraft.getItemModelResolver().updateForTopItem(this.emblem, this.sign, ItemDisplayContext.NONE, this.minecraft.level, this.minecraft.player, 0);
		float turn = 38.0F + 5.0F * Mth.sin(Util.getMillis() % 9000L / 9000.0F * Mth.TWO_PI);
		AABB box = this.emblem.getModelBoundingBox();
		// An anvil is one block large
		float size = EMBLEM_SIZE / (float) Math.max(1.0, Math.max(box.getYsize(), Math.max(box.getXsize(), box.getZsize())));
		ModelView.draw(graphics, x, y, EMBLEM, EMBLEM, size, (pose, collector) -> {
			pose.translate(0.0F, missing * 0.6F, 0.0F);
			pose.rotate(new Quaternionf().rotationX(24.0F * Mth.DEG_TO_RAD).rotateY(turn * Mth.DEG_TO_RAD));
			pose.translate(-box.getCenter().x, -box.getCenter().y, -box.getCenter().z);
			this.emblem.submit(pose, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		});
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.minecraft.options.keyInventory.matches(event)) {
			this.onClose();
			return true;
		} else if (SmithMenus.KEY.matches(event) && this.recipes.active) {
			SmithMenus.openRecipes(this.look.shop);
			return true;
		}

		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (!this.minecraft.player.isAlive() || this.minecraft.player.isRemoved()) {
			this.minecraft.gui.setScreen(null);
			return;
		}

		this.update();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
