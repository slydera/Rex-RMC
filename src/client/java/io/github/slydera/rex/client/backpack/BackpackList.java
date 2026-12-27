package io.github.slydera.rex.client.backpack;

import java.util.List;
import java.util.function.BiConsumer;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.client.ui.RexStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The scrolling list of ores and blocks, one row in the tier's colour for each. */
final class BackpackList extends AbstractWidget {
	static final int ROW_HEIGHT = 20;
	private static final int BAR_WIDTH = 4;
	private static final float SMALL = 0.65F;

	/**
	 * @param oneIn  the ore is 1 in this many blocks. 0 if this isn't an ore of the mines, or never comes
	 * @param rarity the same as text, or null if this isn't an ore of the mines
	 * @param place  the layers or the cave that it is from, or null if the mines don't have it
	 */
	record Row(Item item, ItemStack icon, OreTier tier, Component name, long count, double oneIn, @Nullable Component rarity, @Nullable Component place) {
	}

	private final Font font;
	/** Takes items out: how many is up to the click. */
	private final BiConsumer<Item, Integer> take;
	private List<Row> rows = List.of();
	private @Nullable Item selected;
	private double scroll;
	private boolean draggingBar;

	BackpackList(Font font, int x, int y, int width, int height, BiConsumer<Item, Integer> take) {
		super(x, y, width, height, Component.translatable("gui.rex.backpack.title"));
		this.font = font;
		this.take = take;
	}

	/** @param pickFirst whether to select the first row if the selected item is gone, instead of nothing */
	void setRows(List<Row> rows, boolean pickFirst) {
		this.rows = rows;

		if (this.selectedRow() == null) {
			this.selected = pickFirst && !rows.isEmpty() ? rows.getFirst().item() : null;
		}

		this.setScroll(this.scroll);
	}

	boolean isEmpty() {
		return this.rows.isEmpty();
	}

	@Nullable Row selectedRow() {
		int index = this.selectedIndex();
		return index < 0 ? null : this.rows.get(index);
	}

	void select(@Nullable Item item) {
		this.selected = item;
	}

	double scroll() {
		return this.scroll;
	}

	void setScroll(double value) {
		this.scroll = Mth.clamp(value, 0.0, this.maxScroll());
	}

	private int selectedIndex() {
		for (int i = 0; i < this.rows.size(); i++) {
			if (this.rows.get(i).item() == this.selected) {
				return i;
			}
		}

		return -1;
	}

	private int maxScroll() {
		return Math.max(0, this.rows.size() * ROW_HEIGHT - this.height);
	}

	private int barHeight() {
		return Math.max(12, this.height * this.height / Math.max(1, this.rows.size() * ROW_HEIGHT));
	}

	private int rowWidth() {
		return this.maxScroll() > 0 ? this.width - BAR_WIDTH - 1 : this.width;
	}

	private int rowAt(double x, double y) {
		if (!this.isMouseOver(x, y) || x >= this.getX() + this.rowWidth()) {
			return -1;
		}

		int index = (int) ((y - this.getY() + this.scroll) / ROW_HEIGHT);
		return index < this.rows.size() ? index : -1;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		int hovered = this.draggingBar ? -1 : this.rowAt(mouseX, mouseY);
		int rowWidth = this.rowWidth();
		int first = (int) (this.scroll / ROW_HEIGHT);
		int last = Math.min(this.rows.size(), (int) ((this.scroll + this.height) / ROW_HEIGHT) + 1);
		graphics.enableScissor(this.getX(), this.getY(), this.getRight(), this.getBottom());

		for (int i = first; i < last; i++) {
			this.row(graphics, this.rows.get(i), this.getY() + i * ROW_HEIGHT - (int) this.scroll, rowWidth, i == hovered);
		}

		graphics.disableScissor();

		if (this.maxScroll() > 0) {
			int x = this.getRight() - BAR_WIDTH;
			int bar = this.barHeight();
			int y = this.getY() + (int) (this.scroll / this.maxScroll() * (this.height - bar));
			graphics.fill(x, this.getY(), this.getRight(), this.getBottom(), 0xFF120D1D);
			graphics.fill(x, y, this.getRight(), y + bar, this.draggingBar ? RexStyle.WHITE : RexStyle.VIOLET_BRIGHT);
		}
	}

	private void row(GuiGraphicsExtractor graphics, Row row, int y, int width, boolean hovered) {
		int x = this.getX();
		RexStyle.ramp(graphics, x, y, width, ROW_HEIGHT, row.tier().rgb, 1.0F);
		// Rows of one tier touch and form a band, with only a hairline between them
		graphics.fill(x, y + ROW_HEIGHT - 1, x + width, y + ROW_HEIGHT, 0x40000000);

		if (hovered) {
			graphics.fill(x, y, x + width, y + ROW_HEIGHT, 0x30FFFFFF);
		}

		if (row.item() == this.selected) {
			graphics.outline(x, y, width, ROW_HEIGHT, RexStyle.WHITE);
		}

		graphics.fill(x + 2, y + 1, x + 20, y + ROW_HEIGHT - 1, 0x50000000);
		graphics.item(row.icon(), x + 3, y + 2);

		boolean narrow = width < 180;
		Component count = RexStyle.text(RexStyle.count(row.count(), narrow));
		int countX = x + width - 5 - this.font.width(count);
		RexStyle.outlined(graphics, this.font, count, countX, y + 6, RexStyle.WHITE);
		int textX = x + 23;
		int space = countX - 5 - textX;
		Component name = RexStyle.fit(this.font, row.name(), space);
		RexStyle.outlined(graphics, this.font, name, textX, y + 2, RexStyle.WHITE);
		Component tier = BackpackStyle.tierName(row.tier());
		Component rarity = row.rarity();

		if (rarity != null) {
			int rarityX = textX + this.font.width(name) + 4;

			if (!narrow && rarityX + this.smallWidth(rarity) <= textX + space) {
				// On the same line as the name, which is larger
				RexStyle.small(graphics, this.font, rarity, rarityX, y + 4.5F, SMALL, 0xE0FFFFFF);
				rarity = null;
			}
		}

		// Under the name. Where there is no room for all of it, the colour alone has to tell the tier
		List<Component> choices = row.tier() == OreTier.LAYER && row.place() != null ? List.of(row.place())
				: List.of(BackpackStyle.list(tier, rarity, row.place()), BackpackStyle.list(rarity, row.place()), BackpackStyle.list(tier, rarity), rarity == null ? tier : rarity);
		Component below = choices.stream().filter(text -> this.smallWidth(text) <= space).findFirst().orElse(choices.getLast());
		RexStyle.small(graphics, this.font, below, textX, y + 12, SMALL, 0xE0FFFFFF);
	}

	private float smallWidth(Component text) {
		return this.font.width(text) * SMALL;
	}

	@Override
	protected boolean isValidClickButton(MouseButtonInfo info) {
		return info.button() == 1 || info.button() == 3;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (this.maxScroll() > 0 && event.x() >= this.getRight() - BAR_WIDTH - 1) {
			this.draggingBar = event.button() == 1;
			this.dragBar(event.y());
			return;
		}

		int index = this.rowAt(event.x(), event.y());

		if (index < 0) {
			return;
		}

		Row row = this.rows.get(index);
		boolean again = row.item() == this.selected;
		this.selected = row.item();

		if (event.button() == 3) {
			this.take.accept(row.item(), 1);
		} else if (event.hasShiftDown() || doubleClick && again) {
			this.take.accept(row.item(), row.icon().getMaxStackSize());
		}
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dx, double dy) {
		if (this.draggingBar) {
			this.dragBar(event.y());
		}
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		this.draggingBar = false;
	}

	private void dragBar(double y) {
		int bar = this.barHeight();
		this.setScroll((y - this.getY() - bar / 2.0) / Math.max(1, this.height - bar) * this.maxScroll());
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		this.setScroll(this.scroll - scrollY * ROW_HEIGHT);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!event.isUp() && !event.isDown() || this.rows.isEmpty()) {
			return false;
		}

		int index = Mth.clamp(this.selectedIndex() + (event.isUp() ? -1 : 1), 0, this.rows.size() - 1);
		this.selected = this.rows.get(index).item();
		this.setScroll(Mth.clamp(this.scroll, (index + 1) * ROW_HEIGHT - this.height, index * ROW_HEIGHT));
		return true;
	}

	@Override
	protected void handleCursor(GuiGraphicsExtractor graphics) {
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		Row row = this.selectedRow();
		output.add(NarratedElementType.TITLE, row == null ? this.getMessage()
				: Component.translatable("gui.rex.backpack.narration", row.name(), row.count(), BackpackStyle.list(BackpackStyle.tierName(row.tier()), row.rarity(), row.place())));
	}
}
