package io.github.slydera.rex.client.backpack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.BackpackPayloads;
import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.client.backpack.BackpackList.Row;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.ore.Whereabouts;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.StyledButton;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Shows the backpack as a list like the one in REx, next to the chosen item and the player's own inventory. */
public final class BackpackScreen extends Screen {
	private enum Filter {
		ALL, ORES, BLOCKS, ITEMS;

		private boolean matches(Item item, OreTier tier) {
			boolean ore = tier.compareTo(OreTier.COMMON) > 0 || tier == OreTier.COMMON && OreTier.isListed(item);
			return switch (this) {
				case ALL -> true;
				case ORES -> ore;
				case BLOCKS -> !ore && item instanceof BlockItem;
				case ITEMS -> !ore && !(item instanceof BlockItem);
			};
		}
	}

	private enum Sort {
		RARITY(Comparator.comparing(Row::tier).thenComparingDouble(Row::oneIn).reversed().thenComparing(Comparator.comparingLong(Row::count).reversed())),
		AMOUNT(Comparator.comparingLong(Row::count).reversed()),
		NAME((a, b) -> 0),
		/** The rows come in this order. */
		RECENT((a, b) -> 0);

		private final Comparator<Row> order;

		Sort(Comparator<Row> order) {
			this.order = order;
		}
	}

	private static final int TITLE_HEIGHT = 20;
	private static final int PAD = 6;
	private static final int SIDE_WIDTH = 174;
	private static final int SLOT = 18;
	private static final String[] HINTS = {"hint.stack", "hint.one", "hint.store"};

	// Kept while the game runs, so that the screen opens the way it was left
	private static Filter filter = Filter.ALL;
	private static Sort sort = Sort.RARITY;

	private final boolean fromInventory;
	private int left;
	private int top;
	private int windowWidth;
	private int windowHeight;
	private int sideX;
	private int cardY;
	private int cardHeight;
	private int slotsX;
	private int slotsY;
	private BackpackList list;
	private EditBox search;
	private StyledButton takeOne;
	private StyledButton takeStack;
	private StyledButton takeFill;
	private int shownVersion;
	private SettingValues shownSettings;
	private long total;

	/** @param fromInventory whether closing it goes back to the inventory */
	public BackpackScreen(boolean fromInventory) {
		super(Component.translatable("gui.rex.backpack.title"));
		this.fromInventory = fromInventory;
	}

	@Override
	protected void init() {
		String query = this.search == null ? "" : this.search.getValue();
		Item selected = this.list == null || this.list.selectedRow() == null ? null : this.list.selectedRow().item();
		double scroll = this.list == null ? 0.0 : this.list.scroll();

		this.windowWidth = Mth.clamp(this.width - 16, 304, 400);
		this.windowHeight = Mth.clamp(this.height - 16, 224, 268);
		this.left = (this.width - this.windowWidth) / 2;
		this.top = (this.height - this.windowHeight) / 2;
		int bottom = this.top + this.windowHeight - PAD;
		int contentY = this.top + TITLE_HEIGHT + PAD;

		// Left: filters, search and sorting above the list
		int listX = this.left + PAD;
		int listWidth = this.windowWidth - SIDE_WIDTH - PAD * 3;
		int chipX = listX;
		int spare = listWidth - 3 * 2;

		for (Filter value : Filter.values()) {
			spare -= this.font.width(filterName(value));
		}

		for (Filter value : Filter.values()) {
			// Longer words get wider buttons, so that all of them can be read in a small window
			int width = value == Filter.ITEMS ? listX + listWidth - chipX : this.font.width(filterName(value)) + spare / 4;
			this.addRenderableWidget(new StyledButton(chipX, contentY, width, 14, () -> filterName(value), () -> {
				filter = value;
				this.list.setScroll(0.0);
				this.refresh(true);
			}).selectedWhen(() -> filter == value));
			chipX += width + 2;
		}

		int sortWidth = listWidth < 150 ? 46 : 62;
		this.search = this.addRenderableWidget(new EditBox(this.font, listX + 5, contentY + 20, listWidth - sortWidth - 11, 10, Component.translatable("gui.rex.backpack.search")));
		this.search.setBordered(false);
		this.search.setMaxLength(40);
		this.search.setHint(BackpackStyle.translated("search").withColor(RexStyle.MUTED));
		this.search.setValue(query);
		this.search.setResponder(text -> {
			this.list.setScroll(0.0);
			this.refresh(true);
		});
		StyledButton sorting = this.addRenderableWidget(new StyledButton(listX + listWidth - sortWidth, contentY + 17, sortWidth, 14,
				() -> BackpackStyle.translated("sort." + sort.name().toLowerCase(Locale.ROOT)), () -> {
					sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
					this.list.setScroll(0.0);
					this.refresh(true);
				}));
		sorting.setTooltip(Tooltip.create(Component.translatable("gui.rex.backpack.sort")));

		int listY = contentY + 34;
		this.list = this.addRenderableWidget(new BackpackList(this.font, listX, listY, listWidth, bottom - listY, this::take));
		this.list.select(selected);

		// Right, from the bottom up: the switch, the inventory and the chosen item
		this.sideX = listX + listWidth + PAD;
		int switchY = bottom - 14;
		this.addRenderableWidget(new StyledButton(this.sideX, switchY, SIDE_WIDTH, 14,
				() -> BackpackStyle.translated(ClientBackpack.autoCollects() ? "auto.on" : "auto.off"),
				() -> ClientPlayNetworking.send(new BackpackPayloads.AutoCollect(!ClientBackpack.autoCollects())))
				.selectedWhen(ClientBackpack::autoCollects).accent(RexStyle.GREEN))
				.setTooltip(Tooltip.create(Component.translatable("gui.rex.backpack.auto.tooltip")));

		this.slotsX = this.sideX + (SIDE_WIDTH - 9 * SLOT) / 2;
		this.slotsY = switchY - 4 - (4 * SLOT + 3);
		int inventoryY = this.slotsY - 16;
		StyledButton storeAll = this.addRenderableWidget(new StyledButton(this.sideX + SIDE_WIDTH - 62, inventoryY, 62, 14,
				() -> BackpackStyle.translated("store_all"), () -> {
					ClientPlayNetworking.send(new BackpackPayloads.StoreAll());
					this.play(SoundEvents.BUNDLE_INSERT);
				}));
		storeAll.setTooltip(Tooltip.create(Component.translatable("gui.rex.backpack.store_all.tooltip")));

		this.cardY = contentY;
		this.cardHeight = inventoryY - 4 - contentY;
		int buttonY = this.cardY + this.cardHeight - 18;
		int buttonWidth = (SIDE_WIDTH - 8 - 4) / 3;
		this.takeOne = this.addRenderableWidget(new StyledButton(this.sideX + 4, buttonY, buttonWidth, 14,
				() -> BackpackStyle.translated("take", 1), () -> this.takeSelected(1)));
		this.takeStack = this.addRenderableWidget(new StyledButton(this.sideX + 6 + buttonWidth, buttonY, buttonWidth, 14,
				() -> BackpackStyle.translated("take", this.stackSize()), () -> this.takeSelected(this.stackSize())));
		this.takeFill = this.addRenderableWidget(new StyledButton(this.sideX + 8 + buttonWidth * 2, buttonY, SIDE_WIDTH - 12 - buttonWidth * 2, 14,
				() -> BackpackStyle.translated("fill"), () -> this.takeSelected(this.stackSize() * Inventory.INVENTORY_SIZE)));
		this.takeFill.setTooltip(Tooltip.create(Component.translatable("gui.rex.backpack.fill.tooltip")));

		this.refresh(true);
		this.list.setScroll(scroll);
	}

	private static Component filterName(Filter value) {
		return BackpackStyle.translated("filter." + value.name().toLowerCase(Locale.ROOT));
	}

	@Override
	protected void setInitialFocus() {
		// Nothing, so that the backpack key closes the screen instead of typing into the search
	}

	/** Builds the rows again from the backpack, the filter, the search and the sorting. */
	private void refresh(boolean pickFirst) {
		this.shownVersion = ClientBackpack.version();
		this.shownSettings = RexSettings.shown();
		this.total = 0;
		String query = this.search.getValue().strip().toLowerCase(Locale.ROOT);
		List<Row> rows = new ArrayList<>();

		for (Map.Entry<Item, Long> entry : ClientBackpack.counts().reversed().entrySet()) {
			Item item = entry.getKey();
			ItemStack icon = new ItemStack(item);
			OreTier tier = OreTier.of(item);
			Component name = RexStyle.styled(icon.getHoverName());
			this.total += entry.getValue();

			if (filter.matches(item, tier) && (name.getString().toLowerCase(Locale.ROOT).contains(query)
					|| BackpackStyle.tierName(tier).getString().toLowerCase(Locale.ROOT).startsWith(query))) {
				Ore ore = Ores.of(item);
				double oneIn = ore == null ? 0.0 : this.shownSettings.rarity(ore, ore.rarity());
				Component rarity = ore == null ? null : oneIn <= 0.0 ? BackpackStyle.translated("never") : RexStyle.styled(Ores.chance(ore, this.shownSettings));
				Whereabouts where = Whereabouts.of(item);
				rows.add(new Row(item, icon, tier, name, entry.getValue(), oneIn, rarity, where == null ? null : RexStyle.styled(where.place())));
			}
		}

		if (sort != Sort.RECENT) {
			// Names settle ties, so that rows keep their places
			Collections.sort(rows, sort.order.thenComparing(row -> row.name().getString(), String.CASE_INSENSITIVE_ORDER));
		}

		this.list.setRows(rows, pickFirst);
	}

	private int stackSize() {
		Row row = this.list == null ? null : this.list.selectedRow();
		return row == null ? 64 : row.icon().getMaxStackSize();
	}

	private void takeSelected(int amount) {
		Row row = this.list.selectedRow();

		if (row != null) {
			this.take(row.item(), amount);
		}
	}

	private void take(Item item, int amount) {
		ClientPlayNetworking.send(new BackpackPayloads.Take(item, amount));
		this.play(this.hasRoom(item) ? SoundEvents.BUNDLE_REMOVE_ONE : SoundEvents.BUNDLE_INSERT_FAIL);
	}

	private boolean hasRoom(Item item) {
		return this.minecraft.player.getInventory().getNonEquipmentItems().stream().anyMatch(stack -> stack.isEmpty()
				|| stack.is(item) && stack.getComponentsPatch().isEmpty() && stack.getCount() < stack.getMaxStackSize());
	}

	private void play(SoundEvent sound) {
		if (Option.SOUND_BACKPACK.isOn()) {
			this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, 1.0F));
		}
	}

	@Override
	public void tick() {
		if (!this.minecraft.player.isAlive() || this.minecraft.player.isRemoved()) {
			this.minecraft.gui.setScreen(null);
			return;
		}

		if (this.shownVersion != ClientBackpack.version() || this.shownSettings != RexSettings.shown()) {
			// Picking another item here would make the next click on "Take" move the wrong thing
			this.refresh(false);
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		int right = this.left + this.windowWidth;
		RexStyle.box(graphics, this.left - 1, this.top - 1, this.windowWidth + 2, this.windowHeight + 2, 0xFF0B0714, 0xFF0B0714, 0xFF0B0714);
		RexStyle.box(graphics, this.left, this.top, this.windowWidth, this.windowHeight, RexStyle.VIOLET, RexStyle.PANEL_TOP, RexStyle.PANEL_BOTTOM);
		graphics.fillGradient(this.left + 1, this.top + 1, right - 1, this.top + TITLE_HEIGHT, 0xFF6A45C4, 0xFF43288A);

		// The search field
		int listX = this.list.getX();
		RexStyle.box(graphics, listX, this.search.getY() - 3, this.search.getWidth() + 9, 14,
				this.search.isFocused() ? RexStyle.VIOLET_BRIGHT : RexStyle.VIOLET, 0xFF100C18, 0xFF100C18);
		graphics.fill(listX, this.list.getY(), this.list.getRight(), this.list.getBottom(), 0xFF100C18);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		Row row = this.list.selectedRow();
		this.takeOne.active = row != null;
		this.takeStack.active = row != null;
		this.takeFill.active = row != null;
		this.card(graphics, row);
		super.extractRenderState(graphics, mouseX, mouseY, a);

		BackpackStyle.icon(graphics, this.left + 5, this.top + 2);
		RexStyle.outlined(graphics, this.font, BackpackStyle.translated("header"), this.left + 25, this.top + 6, RexStyle.WHITE);
		Component summary = BackpackStyle.translated("summary", RexStyle.count(this.total, true), ClientBackpack.counts().size());
		graphics.text(this.font, summary, this.left + this.windowWidth - 8 - this.font.width(summary), this.top + 6, 0xFFE4D8FF, false);

		if (this.list.isEmpty()) {
			this.empty(graphics);
		}

		graphics.text(this.font, BackpackStyle.translated("inventory"), this.sideX + 1, this.slotsY - 13, RexStyle.WHITE, false);
		this.slots(graphics, mouseX, mouseY);
	}

	private void empty(GuiGraphicsExtractor graphics) {
		boolean nothing = ClientBackpack.counts().isEmpty();
		int middle = this.list.getX() + this.list.getWidth() / 2;
		int y = this.list.getY() + this.list.getHeight() / 2 - 20;

		if (nothing) {
			BackpackStyle.icon(graphics, middle - 8, y - 20);
		}

		Component text = BackpackStyle.translated(nothing ? "empty" : "no_match");

		for (var line : this.font.split(text, this.list.getWidth() - 12)) {
			graphics.text(this.font, line, middle - this.font.width(line) / 2, y, RexStyle.MUTED, false);
			y += 11;
		}
	}

	/** The chosen item, large, with its tier, rarity and count. */
	private void card(GuiGraphicsExtractor graphics, @Nullable Row row) {
		int border = row == null ? RexStyle.VIOLET : ARGB.opaque(row.tier().rgb);
		RexStyle.box(graphics, this.sideX, this.cardY, SIDE_WIDTH, this.cardHeight, border, RexStyle.CARD, 0xFF130F1D);

		if (row == null) {
			Component hint = BackpackStyle.translated("pick");
			graphics.text(this.font, hint, this.sideX + (SIDE_WIDTH - this.font.width(hint)) / 2, this.cardY + this.cardHeight / 2 - 12, 0xFF6A6278, false);
			return;
		}

		int space = this.cardHeight - 20;
		int size = Mth.clamp(space - 8, 32, 48);
		boolean hints = space - size >= HINTS.length * 9 + 10;
		int x = this.sideX + 5;
		int y = hints ? this.cardY + 5 : this.cardY + (space - size) / 2 + 1;
		graphics.fillGradient(x, y, x + size, y + size, ARGB.color(190, row.tier().rgb), ARGB.color(40, row.tier().rgb));
		graphics.outline(x, y, size, size, ARGB.color(220, row.tier().rgb));
		float scale = (size - 6) / 16.0F;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x + 3, y + 3);
		graphics.pose().scale(scale, scale);
		graphics.item(row.icon(), 0, 0);
		graphics.pose().popMatrix();

		int textX = x + size + 6;
		int textWidth = this.sideX + SIDE_WIDTH - 5 - textX;
		boolean placed = row.place() != null && size >= 44;
		int textY = y + (size - (row.rarity() == null ? 32 : 42) - (placed ? 8 : 0)) / 2;
		RexStyle.outlined(graphics, this.font, RexStyle.fit(this.font, row.name(), textWidth), textX, textY, RexStyle.WHITE);
		graphics.text(this.font, BackpackStyle.tierName(row.tier()), textX, textY + 11, BackpackStyle.textColor(row.tier()), false);
		int countY = textY + 23;

		if (row.rarity() != null) {
			graphics.text(this.font, RexStyle.fit(this.font, row.rarity(), textWidth), textX, textY + 21, BackpackStyle.textColor(row.tier()), false);
			countY += 10;
		}

		if (placed) {
			float placeScale = Math.min(0.75F, (float) textWidth / this.font.width(row.place()));
			RexStyle.small(graphics, this.font, row.place(), textX, countY - 1, placeScale, 0xFFD9CFF2);
			countY += 8;
		}

		Component count = RexStyle.text("x" + RexStyle.count(row.count(), row.count() >= 1_000_000_000_000L));
		graphics.text(this.font, RexStyle.fit(this.font, count, textWidth), textX, countY, RexStyle.WHITE, false);

		if (hints) {
			int hintY = this.cardY + space - HINTS.length * 9 - 2;

			for (String key : HINTS) {
				graphics.pose().pushMatrix();
				graphics.pose().translate(x, hintY);
				graphics.pose().scale(0.75F, 0.75F);
				graphics.text(this.font, BackpackStyle.translated(key), 0, 0, RexStyle.MUTED, false);
				graphics.pose().popMatrix();
				hintY += 9;
			}
		}
	}

	private void slots(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		Inventory inventory = this.minecraft.player.getInventory();
		int hovered = this.slotAt(mouseX, mouseY);

		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			ItemStack stack = inventory.getItem(slot);
			int x = this.slotsX + slot % 9 * SLOT;
			int y = this.slotY(slot);
			boolean fits = Backpack.accepts(stack);
			RexStyle.box(graphics, x, y, SLOT, SLOT, slot == hovered && fits ? RexStyle.WHITE : 0xFF3A2A66, 0xFF1A1426, 0xFF120D1D);
			graphics.item(stack, x + 1, y + 1);
			graphics.itemDecorations(this.font, stack, x + 1, y + 1);
		}

		if (hovered >= 0 && !inventory.getItem(hovered).isEmpty()) {
			ItemStack stack = inventory.getItem(hovered);
			List<Component> lines = new ArrayList<>(getTooltipFromItem(this.minecraft, stack));
			lines.add(Component.translatable(Backpack.accepts(stack) ? "gui.rex.backpack.slot.store" : "gui.rex.backpack.slot.refuse").withColor(RexStyle.MUTED));
			graphics.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
		}
	}

	/** The hotbar is the last row, as in the game's own inventory. */
	private int slotY(int slot) {
		return slot < 9 ? this.slotsY + 3 * SLOT + 3 : this.slotsY + (slot / 9 - 1) * SLOT;
	}

	private int slotAt(double x, double y) {
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			int slotX = this.slotsX + slot % 9 * SLOT;
			int slotY = this.slotY(slot);

			if (x >= slotX && x < slotX + SLOT && y >= slotY && y < slotY + SLOT) {
				return slot;
			}
		}

		return -1;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int slot = this.slotAt(event.x(), event.y());

		if (slot >= 0) {
			this.setFocused(null);

			if (event.button() == 1 && Backpack.accepts(this.minecraft.player.getInventory().getItem(slot))) {
				ClientPlayNetworking.send(new BackpackPayloads.Store(slot, event.hasShiftDown()));
				this.play(SoundEvents.BUNDLE_INSERT);
			}

			return true;
		}

		if (BackpackClient.KEY.matchesMouse(event)) {
			this.onClose();
			return true;
		}

		if (super.mouseClicked(event, doubleClick)) {
			// Only the search keeps the focus after a click, so that the backpack key works
			if (this.getFocused() instanceof StyledButton) {
				this.setFocused(null);
			}

			return true;
		}

		this.setFocused(null);
		return false;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.search.isFocused()) {
			if (event.isConfirmation()) {
				this.setFocused(null);
				return true;
			}

			// Letters are typed, whatever key they are bound to
			return super.keyPressed(event) || !event.isEscape();
		}

		if (BackpackClient.KEY.matches(event) || this.minecraft.options.keyInventory.matches(event)) {
			this.onClose();
			return true;
		}

		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(this.fromInventory ? new InventoryScreen(this.minecraft.player) : null);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
