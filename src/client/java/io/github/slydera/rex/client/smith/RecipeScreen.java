package io.github.slydera.rex.client.smith;

import java.util.Arrays;
import java.util.List;

import io.github.slydera.rex.OwnedWares;
import io.github.slydera.rex.client.pickaxes.PickaxesKey;
import io.github.slydera.rex.client.pickaxes.PickaxesScreen;
import io.github.slydera.rex.client.ui.DarkButton;
import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.RoundBox;
import io.github.slydera.rex.gear.Gear;
import io.github.slydera.rex.gear.WearGear;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.Smith;
import io.github.slydera.rex.smith.SmithPayloads;
import io.github.slydera.rex.smith.Ware;
import io.github.slydera.rex.smith.WareRecipe;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/** What a shop can make: the pickaxe or gear, what it needs and how much of that is there, and the button that has it made. */
public final class RecipeScreen extends Screen {
	private static final int MIN_WIDTH = 304;
	private static final int MAX_WIDTH = 480;
	private static final int MAX_HEIGHT = 300;
	private static final int TITLE_HEIGHT = 19;
	private static final int PAD = 6;
	private static final int BUTTON_HEIGHT = 24;
	private static final int NAME_HEIGHT = 14;
	private static final int MIN_STAGE = 58;
	private static final int SCROLL_WIDTH = 8;
	private static final int MIN_ROW = 16;
	private static final int MAX_ROW = 25;
	private static final int WIDE_LIST = 92;
	/** From this width on, the list of pickaxes has room for their names. */
	private static final int WIDE = 400;
	/** How long the button waits for the server. */
	private static final int WAIT_TICKS = 40;
	/** So that a double click doesn't put gear on and take it right off again. */
	private static final int WEAR_TICKS = 6;

	// Kept while the game runs, so that the screen opens the way it was left
	private static @Nullable Ware chosen;

	private final List<WareRecipe> recipes;
	private final ShopLook look;
	/** All shops whose recipes the player can look at, if there is more than this one. */
	private List<Shop> shops = List.of();
	private int selected;
	private int left;
	private int top;
	private int windowWidth;
	private int windowHeight;
	private int materialsX;
	private int materialsWidth;
	private int nameY;
	private int detailsX;
	private int detailsWidth;
	/** Once a tick. */
	private List<RecipeProgress> progress = List.of();
	private Smith.Answer answer = Smith.Answer.MISSING;
	private boolean near;
	private boolean wasOwned;
	private int waiting;
	private @Nullable ScrollableLayout list;
	private @Nullable SmithStage stage;
	private DarkButton pin;
	private DarkButton craft;

	/** @param recipes at least one, all from the same shop */
	public RecipeScreen(List<WareRecipe> recipes) {
		super(Component.translatable("gui.rex." + recipes.getFirst().ware().shop().id + ".recipes.title"));
		this.recipes = recipes;
		this.look = ShopLook.of(recipes.getFirst().ware().shop());
	}

	private WareRecipe recipe() {
		return this.recipes.get(this.selected);
	}

	private RecipeProgress current() {
		return this.progress.get(this.selected);
	}

	private boolean owns(WareRecipe recipe) {
		return OwnedWares.has(this.minecraft.player, recipe.ware());
	}

	/** What the player looked at last, or else the first one that they don't have yet. */
	private int first() {
		for (int i = 0; i < this.recipes.size(); i++) {
			if (this.recipes.get(i).ware() == chosen && !this.owns(this.recipes.get(i))) {
				return i;
			}
		}

		for (int i = 0; i < this.recipes.size(); i++) {
			if (!this.owns(this.recipes.get(i))) {
				return i;
			}
		}

		return 0;
	}

	@Override
	protected void init() {
		if (this.progress.isEmpty()) {
			this.selected = this.first();
		}

		this.update();
		this.wasOwned = this.owns(this.recipe());
		this.windowWidth = Mth.clamp(this.width - 16, MIN_WIDTH, MAX_WIDTH);
		this.windowHeight = Mth.clamp(this.height - 10, 200, MAX_HEIGHT);
		this.left = (this.width - this.windowWidth) / 2;
		this.top = (this.height - this.windowHeight) / 2;
		int x = this.left + PAD;
		int right = this.left + this.windowWidth - PAD;
		this.addTabs(x);
		int contentY = this.top + TITLE_HEIGHT + PAD;
		int buttonsY = this.top + this.windowHeight - PAD - BUTTON_HEIGHT;
		int contentHeight = buttonsY - PAD - contentY;

		if (this.recipes.size() > 1) {
			x += this.addList(x, contentY, contentHeight) + PAD;
		}

		this.addDetails(x, contentY, (right - x) * 2 / 5, contentHeight);
		this.addMaterials(this.detailsX + this.detailsWidth + PAD + 2, right, contentY, contentHeight);
		this.addButtons(right, buttonsY);
	}

	/** In place of the title: from the recipes of one shop to those of the others that they know. */
	private void addTabs(int x) {
		Smith.State state = Smith.state(this.minecraft.player);
		List<Shop> met = Arrays.stream(Shop.values()).filter(shop -> shop == this.look.shop || state.hasMet(shop)).toList();
		this.shops = met.size() > 1 ? met : List.of();

		for (Shop shop : this.shops) {
			ShopTab tab = this.addRenderableWidget(new ShopTab(this.font, x, this.top + 2, TITLE_HEIGHT - 2, ShopLook.of(shop), shop == this.look.shop, () -> SmithMenus.openRecipes(shop)));
			x += tab.getWidth() + 2;
		}
	}

	/** Returns how wide it is. */
	private int addList(int x, int y, int height) {
		boolean scrolls = this.recipes.size() * (RecipeRow.HEIGHT + RecipeRow.GAP) > height;
		int width = this.windowWidth >= WIDE ? WIDE_LIST - (scrolls ? SCROLL_WIDTH : 0) : RecipeRow.NARROW;
		double scrolled = this.list == null ? 0.0 : this.list.getScrollAmount();
		LinearLayout rows = LinearLayout.vertical();

		for (int i = 0; i < this.recipes.size(); i++) {
			int index = i;
			WareRecipe recipe = this.recipes.get(i);
			boolean owned = this.owns(recipe);
			rows.addChild(new RecipeRow(this.look, width, recipe.ware(), owned,
					() -> owned ? this.look.text("yours") : this.look.text("done", this.progress.get(index).done(), this.progress.get(index).lines().size()),
					() -> this.selected == index, () -> this.select(index)));
		}

		this.list = this.scrolling(rows, x, y, height);
		this.list.visitWidgets(widget -> {
			if (widget instanceof AbstractScrollArea area) {
				// As it was before another pickaxe was chosen
				area.setScrollAmount(scrolled);
			}
		});
		return width + (scrolls ? SCROLL_WIDTH : 0);
	}

	private ScrollableLayout scrolling(LinearLayout rows, int x, int y, int height) {
		rows.arrangeElements();
		ScrollableLayout layout = new ScrollableLayout(this.minecraft, rows, height, ScrollableLayout.ReserveStrategy.RIGHT);
		layout.setScrollbarSpacing(SCROLL_WIDTH - 6);
		layout.arrangeElements();
		layout.setMaxHeight(height);
		layout.setPosition(x, y);
		layout.visitWidgets(this::addRenderableWidget);
		return layout;
	}

	private void addDetails(int x, int y, int width, int height) {
		this.detailsX = x;
		this.detailsWidth = width;
		RecipeInfo info = new RecipeInfo(this.font, width, this.recipe().ware());
		int infoHeight = Math.min(info.fullHeight(), height - MIN_STAGE - NAME_HEIGHT - 3);
		info.setPosition(x, y + height - infoHeight);
		info.setHeight(infoHeight);
		this.nameY = info.getY() - NAME_HEIGHT;
		SmithStage before = this.stage;
		this.stage = this.addRenderableWidget(new SmithStage(this.font, x, y, width, this.nameY - 3 - y, this.recipe().ware()));

		if (before != null && before.getMessage().equals(this.stage.getMessage())) {
			this.stage.continueFrom(before);
		}

		this.addRenderableWidget(info);
	}

	private void addMaterials(int x, int right, int y, int height) {
		int rowsY = y + 13;
		int rowsHeight = height - 13;
		int count = this.current().lines().size();
		int each = Mth.clamp((rowsHeight + MaterialRow.GAP) / count, MIN_ROW, MAX_ROW) - MaterialRow.GAP;
		boolean scrolls = count * (each + MaterialRow.GAP) - MaterialRow.GAP > rowsHeight;
		this.materialsX = x;
		this.materialsWidth = right - x;
		LinearLayout rows = LinearLayout.vertical();

		for (int i = 0; i < count; i++) {
			int index = i;
			rows.addChild(new MaterialRow(this.look, this.materialsWidth - (scrolls ? SCROLL_WIDTH : 0), each, () -> this.current().lines().get(index),
					() -> !this.owns(this.recipe()), () -> this.shows(this.current().lines().get(index).material()), () -> this.toggle(this.current().lines().get(index).material())));
		}

		// The last one has a gap below it that nobody needs
		this.scrolling(rows, x, rowsY, scrolls ? rowsHeight : rowsHeight + MaterialRow.GAP);
	}

	private void addButtons(int right, int y) {
		int x = this.left + PAD;
		int width = right - x;
		int gap = 5;
		int craftWidth = width * 2 / 5;

		if (this.near) {
			int talkWidth = width / 4;
			this.addRenderableWidget(this.look.button(x, y, talkWidth, BUTTON_HEIGHT, () -> this.look.text("talk"), () -> SmithMenus.talk(this.minecraft.player, this.look.shop)));
			x += talkWidth + gap;
		}

		this.pin = this.addRenderableWidget(this.look.button(x, y, right - craftWidth - gap - x, BUTTON_HEIGHT, () -> this.look.text(this.isPinned() ? "unpin" : "pin"), () -> pin(this.recipe(), null, !this.isPinned())));
		this.craft = this.addRenderableWidget(this.look.button(right - craftWidth, y, craftWidth, BUTTON_HEIGHT,
				() -> this.look.text(this.answer != Smith.Answer.OWNED ? "craft" : !(this.recipe().ware() instanceof Gear gear) ? "yours" : this.isWorn(gear) ? "take_off" : "wear"), this::craft)
				.note(this::reason).hot(this.look::tone));
		this.showAnswer();
	}

	/** Below the button: why it doesn't work, or what it costs. */
	private Component reason() {
		return switch (this.answer) {
			case YES -> this.look.text("craft.yes");
			case OWNED -> !(this.recipe().ware() instanceof Gear gear) ? this.look.text("craft.owned", PickaxesKey.KEY.getTranslatedKeyMessage())
					: this.look.text(this.isWorn(gear) ? "take_off.about" : WearGear.canWear(this.minecraft.player, gear) ? "wear.about" : "wear.no_room");
			case NOT_MET -> this.look.text("craft.not_met");
			case TOO_FAR -> this.look.text(this.current().isComplete() ? "craft.too_far" : "craft.missing", this.missing());
			case MISSING -> this.look.text("craft.missing", this.missing());
		};
	}

	private int missing() {
		return this.current().lines().size() - this.current().done();
	}

	private void showAnswer() {
		this.craft.active = this.waiting == 0 && (this.answer == Smith.Answer.YES
				|| this.answer == Smith.Answer.OWNED && this.recipe().ware() instanceof Gear gear && WearGear.canWear(this.minecraft.player, gear));
		this.pin.active = this.answer != Smith.Answer.OWNED;
	}

	private boolean isWorn(Gear gear) {
		return WearGear.isWorn(this.minecraft.player, gear);
	}

	private boolean isPinned() {
		return Smith.state(this.minecraft.player).isPinned(this.recipe());
	}

	private boolean shows(WareRecipe.Material material) {
		Smith.State state = Smith.state(this.minecraft.player);
		return state.isPinned(this.recipe()) && state.shows(this.recipe(), material);
	}

	/** The server keeps it, and tells this game once it is changed. @param material null for all */
	private static void pin(WareRecipe recipe, WareRecipe.@Nullable Material material, boolean on) {
		if (ClientPlayNetworking.canSend(SmithPayloads.Pin.TYPE)) {
			ClientPlayNetworking.send(new SmithPayloads.Pin(recipe.ware().id(), material == null ? "" : material.id(), on));
		}
	}

	/** One material on or off the screen. The first one brings the recipe along, and the last one takes it away. */
	private void toggle(WareRecipe.Material material) {
		List<WareRecipe.Material> others = this.recipe().materials().stream().filter(other -> !other.id().equals(material.id())).toList();

		if (!this.isPinned()) {
			pin(this.recipe(), null, true);
			others.forEach(other -> pin(this.recipe(), other, false));
		} else if (this.shows(material) && others.stream().noneMatch(this::shows)) {
			pin(this.recipe(), null, false);
		} else {
			pin(this.recipe(), material, !this.shows(material));
		}
	}

	private void craft() {
		if (this.answer == Smith.Answer.OWNED && this.recipe().ware() instanceof Gear gear && ClientPlayNetworking.canSend(WearGear.TYPE)) {
			ClientPlayNetworking.send(new WearGear(gear.id, !this.isWorn(gear)));
			this.waiting = WEAR_TICKS;
			this.showAnswer();
		} else if (this.answer == Smith.Answer.YES && ClientPlayNetworking.canSend(SmithPayloads.Forge.TYPE)) {
			ClientPlayNetworking.send(new SmithPayloads.Forge(this.recipe().ware().id()));
			this.waiting = WAIT_TICKS;
			this.showAnswer();
			this.look.play(this.look.begin, 0.8F, 0.5F);
		}
	}

	private void select(int index) {
		chosen = this.recipes.get(index).ware();

		if (this.selected == index) {
			this.stage.arrive();
		} else {
			this.selected = index;
			this.rebuildWidgets();
		}
	}

	private void update() {
		this.progress = this.recipes.stream().map(recipe -> RecipeProgress.of(this.minecraft.player, recipe)).toList();
		this.answer = Smith.ask(this.minecraft.player, this.recipe(), this.current().isComplete());
		this.near = this.look.shop.nearest(this.minecraft.player) != null;
	}

	@Override
	protected void setInitialFocus() {
		// Nothing is lit up until the player uses the keyboard
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		this.look.window(graphics, this.left, this.top, this.windowWidth, this.windowHeight);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int right = this.left + this.windowWidth - PAD;
		if (this.shops.isEmpty()) {
			graphics.text(this.font, this.look.text("header"), this.left + PAD + 1, this.top + 7, DarkStyle.WHITE, false);
		}

		Component name = this.look.text("name");
		DarkStyle.write(graphics, this.font, name, right - 1 - this.font.width(name) * 0.8F, this.top + 7.8F, 0.8F, this.look.accent);
		RoundBox.line(graphics, this.left + PAD, this.top + TITLE_HEIGHT, this.windowWidth - PAD * 2, DarkStyle.LINE, DarkStyle.LINE);

		Component tier = this.tier();
		float tierWidth = this.font.width(tier) * 0.7F;
		Component pickaxe = RexStyle.styled(this.recipe().ware().displayName());
		float scale = DarkStyle.fit(this.font, pickaxe, this.detailsWidth - tierWidth - 13.0F, 1.2F);
		DarkStyle.write(graphics, this.font, pickaxe, this.detailsX, this.nameY + 1 + (1.2F - scale) * 4.0F, scale, DarkStyle.WHITE);

		if (tierWidth > 0.0F) {
			float tierX = this.detailsX + this.detailsWidth - tierWidth - 7.0F;
			RoundBox.draw(graphics, tierX, this.nameY + 1.0F, tierWidth + 7.0F, 9.5F, 2.5F, 0.5F, this.look.tone(0xFF9A5423), this.look.tone(0xFF3A2414), this.look.tone(0xFF2A1A10));
			DarkStyle.write(graphics, this.font, tier, tierX + 3.5F, this.nameY + 2.9F, 0.7F, this.look.tone(0xFFFFC08A));
		}

		int headY = this.top + TITLE_HEIGHT + PAD;
		graphics.text(this.font, this.look.text("materials"), this.materialsX, headY + 1, DarkStyle.WHITE, false);
		boolean owned = this.answer == Smith.Answer.OWNED;
		Component done = owned ? this.look.text("yours") : this.look.text("done", this.current().done(), this.current().lines().size());
		int color = owned || this.current().isComplete() ? DarkStyle.GREEN : DarkStyle.MUTED;
		DarkStyle.write(graphics, this.font, done, this.materialsX + this.materialsWidth - this.font.width(done) * 0.8F, headY + 1.8F, 0.8F, color);
	}

	/** "Tier 2", or nothing for what has none. */
	private Component tier() {
		String key = (this.recipe().ware() instanceof Gear ? "gear" : "pickaxe") + ".rex." + this.recipe().ware().id() + ".tier";
		return Language.getInstance().has(key) ? RexStyle.styled(Component.translatable(key)) : Component.empty();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (SmithMenus.KEY.matches(event) || this.minecraft.options.keyInventory.matches(event)) {
			this.onClose();
			return true;
		} else if (PickaxesKey.KEY.matches(event) && this.answer == Smith.Answer.OWNED && this.recipe().ware() instanceof Pickaxe) {
			this.minecraft.gui.setScreen(new PickaxesScreen());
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

		boolean wasNear = this.near;
		this.update();
		this.waiting = Math.max(0, this.waiting - 1);

		if (this.owns(this.recipe()) != this.wasOwned) {
			this.waiting = 0;
			this.rebuildWidgets();
			this.stage.arrive();
		} else if (this.near != wasNear) {
			this.rebuildWidgets();
		} else {
			this.showAnswer();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
