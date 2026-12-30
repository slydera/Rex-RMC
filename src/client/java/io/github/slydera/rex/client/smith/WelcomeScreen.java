package io.github.slydera.rex.client.smith;

import java.util.Comparator;

import io.github.slydera.rex.OwnedPickaxes;
import io.github.slydera.rex.client.ui.DarkButton;
import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.ModelView;
import io.github.slydera.rex.client.ui.RoundBox;
import io.github.slydera.rex.smith.PickaxeRecipe;
import io.github.slydera.rex.smith.Smith;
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
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

/** What pops up when a player walks into the smithy. */
public final class WelcomeScreen extends Screen {
	private static final int WIDTH = 212;
	private static final int BUTTON_WIDTH = 164;
	private static final int BUTTON_HEIGHT = 24;
	private static final int BUTTON_GAP = 5;
	private static final int EMBLEM = 56;
	/** Of the emblem and the two titles. */
	private static final int HEAD = 102;
	private static final int HEIGHT = HEAD + BUTTON_HEIGHT * 3 + BUTTON_GAP * 2 + 14;
	private static final ItemStack ANVIL = new ItemStack(Items.ANVIL);

	private final ItemStackRenderState anvil = new ItemStackRenderState();
	private final long openedAt = Util.getMillis();
	private int left;
	private int top;
	private DarkButton talk;
	private DarkButton recipes;
	/** What the note of the recipes says, which is only worked out once a tick. */
	private @Nullable Component news;

	public WelcomeScreen() {
		super(Component.translatable("gui.rex.smith.title"));
	}

	@Override
	protected void init() {
		this.left = (this.width - WIDTH) / 2;
		this.top = (this.height - HEIGHT) / 2;
		int x = (this.width - BUTTON_WIDTH) / 2;
		int y = this.top + HEAD;
		this.talk = this.addRenderableWidget(new SmithButton(x, y, BUTTON_WIDTH, BUTTON_HEIGHT, () -> SmithStyle.text("talk"), () -> SmithMenus.talk(this.minecraft.player)));
		this.recipes = this.addRenderableWidget(new SmithButton(x, y + BUTTON_HEIGHT + BUTTON_GAP, BUTTON_WIDTH, BUTTON_HEIGHT, () -> SmithStyle.text("recipes"), SmithMenus::openRecipes)
				.note(() -> this.news));
		this.addRenderableWidget(new SmithButton(x, y + (BUTTON_HEIGHT + BUTTON_GAP) * 2, BUTTON_WIDTH, BUTTON_HEIGHT, () -> SmithStyle.text("leave"), this::onClose));
		this.update();
	}

	private void update() {
		boolean met = Smith.state(this.minecraft.player).met();
		this.talk.active = SmithMenus.nearest(this.minecraft.player) != null;
		this.recipes.active = met;
		this.news = met ? this.closest() : SmithStyle.text("recipes.locked");
	}

	/** How far the player is with the pickaxe that needs the least more, or null if they have them all. */
	private @Nullable Component closest() {
		return PickaxeRecipe.ALL.stream().filter(recipe -> !OwnedPickaxes.has(this.minecraft.player, recipe.pickaxe()))
				.map(recipe -> RecipeProgress.of(this.minecraft.player, recipe))
				.max(Comparator.comparingDouble(progress -> (double) progress.done() / progress.lines().size()))
				.map(progress -> SmithStyle.text(progress.isComplete() ? "recipes.ready" : "recipes.progress", progress.recipe().pickaxe().displayName(), progress.done(), progress.lines().size()))
				.orElse(null);
	}

	@Override
	protected void setInitialFocus() {
		// Nothing is lit up until the player uses the keyboard
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		SmithStyle.window(graphics, this.left, this.top, WIDTH, HEIGHT);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		int middle = this.width / 2;
		this.emblem(graphics, middle - EMBLEM / 2, this.top + 6);
		DarkStyle.centered(graphics, this.font, SmithStyle.text("header"), middle, this.top + 62, 2.0F, DarkStyle.WHITE);
		Component name = SmithStyle.text("name");
		float scale = 0.85F;
		float half = this.font.width(name) * scale / 2.0F;
		int nameY = this.top + 83;
		DarkStyle.centered(graphics, this.font, name, middle, nameY, scale, SmithStyle.EMBER);
		float line = BUTTON_WIDTH / 2.0F - half - 6.0F;
		int clear = ARGB.color(0, SmithStyle.EMBER);
		RoundBox.line(graphics, middle - BUTTON_WIDTH / 2.0F, nameY + 4, line, clear, 0xFFB56A2E);
		RoundBox.line(graphics, middle + half + 6.0F, nameY + 4, line, 0xFFB56A2E, clear);
		super.extractRenderState(graphics, mouseX, mouseY, a);
	}

	/** An anvil in the light of the forge. */
	private void emblem(GuiGraphicsExtractor graphics, int x, int y) {
		float arrived = Mth.clamp((Util.getMillis() - this.openedAt) / 450.0F, 0.0F, 1.0F);
		float missing = (float) Math.pow(1.0F - arrived, 3.0);
		int light = EMBLEM * 2;
		float breath = 0.5F + 0.07F * Mth.sin(Util.getMillis() % 3400L / 3400.0F * Mth.TWO_PI);
		graphics.enableScissor(this.left + 1, this.top + 1, this.left + WIDTH - 1, this.top + HEIGHT - 1);
		DarkStyle.light(graphics, x + (EMBLEM - light) / 2, y + (EMBLEM - light) / 2 + 4, light, light, 0xFF7A28, breath * arrived);
		graphics.disableScissor();
		this.minecraft.getItemModelResolver().updateForTopItem(this.anvil, ANVIL, ItemDisplayContext.NONE, this.minecraft.level, this.minecraft.player, 0);
		float turn = 38.0F + 5.0F * Mth.sin(Util.getMillis() % 9000L / 9000.0F * Mth.TWO_PI);
		ModelView.draw(graphics, x, y, EMBLEM, EMBLEM, 38.0F, (pose, collector) -> {
			pose.translate(0.0F, missing * 0.6F, 0.0F);
			pose.rotate(new Quaternionf().rotationX(24.0F * Mth.DEG_TO_RAD).rotateY(turn * Mth.DEG_TO_RAD));
			pose.translate(-this.anvil.getModelBoundingBox().getCenter().x, -this.anvil.getModelBoundingBox().getCenter().y, -this.anvil.getModelBoundingBox().getCenter().z);
			this.anvil.submit(pose, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		});
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.minecraft.options.keyInventory.matches(event)) {
			this.onClose();
			return true;
		} else if (SmithMenus.KEY.matches(event) && this.recipes.active) {
			SmithMenus.openRecipes();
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
