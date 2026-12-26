package io.github.slydera.rex.client.panel;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.Setting.Kind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The scrolling part of the admin panel: settings with their sliders and number fields, and rows of buttons. */
final class SettingList extends AbstractWidget {
	/** What the list shows and changes. */
	interface Model {
		double value(Setting setting);

		/** What it is without a change for whoever is being looked at. */
		double usual(Setting setting);

		boolean isChanged(Setting setting);

		/** Whether it can be changed for whoever is being looked at. */
		boolean canChange(Setting setting);

		/** @param value null to set it back */
		void change(Setting setting, @Nullable Double value);

		/** Somebody has clicked its picture. */
		void take(Setting setting);

		List<Component> about(Setting setting);
	}

	sealed interface Row {
		int height();
	}

	/** @param fold null if what is below it always shows */
	record Heading(Component text, int rgb, @Nullable Fold fold) implements Row {
		@Override
		public int height() {
			return 16;
		}
	}

	/** @param changed how many of the settings below the heading are changed */
	record Fold(boolean open, IntSupplier changed, Runnable toggle) {
	}

	/** Something large to choose. */
	record CardRow(ItemStack icon, Component name, Component about, IntSupplier changed, Runnable action) implements Row {
		@Override
		public int height() {
			return 42;
		}
	}

	/** @param icon empty if it has none */
	record SettingRow(Setting setting, Component name, ItemStack icon) implements Row {
		@Override
		public int height() {
			return 24;
		}
	}

	record Choice(Supplier<Component> label, Component about, Runnable action) {
	}

	record ButtonRow(List<Choice> choices) implements Row {
		@Override
		public int height() {
			return 21;
		}
	}

	private static final int BAR_WIDTH = 4;
	private static final int VALUE_WIDTH = 62;
	private static final int UNDO_WIDTH = 12;
	private static final int BOX_HEIGHT = 14;
	private static final int SWITCH_WIDTH = 24;
	private static final int CHANGED = 0xFFFFCB4D;
	private static final int DIM = 0xFF6A6278;
	private static final int TOOLTIP_WIDTH = 190;
	private static final int MAX_LENGTH = 12;
	private static final float SMALLEST_NAME = 0.7F;
	/** An arrow that turns back, one row of pixels after the other. */
	private static final int[] UNDO = {0b0010000, 0b0110000, 0b1111100, 0b0110010, 0b0010001, 0b0000001, 0b0011110};

	private enum Part {
		NOTHING, ICON, NAME, SLIDER, VALUE, UNDO
	}

	private final Font font;
	private final Model model;
	private List<Row> rows = List.of();
	private double scroll;
	private boolean draggingBar;
	/** The setting whose slider is held, and where. */
	private @Nullable Setting sliding;
	private double slidingValue;
	/** The setting whose number is typed. */
	private @Nullable Setting editing;
	private String typed = "";
	/** Whether the next key replaces the whole number. */
	private boolean allSelected;

	SettingList(Font font, int x, int y, int width, int height, Model model) {
		super(x, y, width, height, Component.translatable("gui.rex.panel.title"));
		this.font = font;
		this.model = model;
	}

	void setRows(List<Row> rows) {
		this.commit();
		this.sliding = null;
		this.rows = rows;
		this.setScroll(this.scroll);
	}

	boolean isEmpty() {
		return this.rows.isEmpty();
	}

	boolean isTyping() {
		return this.editing != null;
	}

	double scroll() {
		return this.scroll;
	}

	void setScroll(double value) {
		this.scroll = Mth.clamp(value, 0.0, this.maxScroll());
	}

	/** Scrolls until everything below this heading shows, or as much as there is room for. */
	void reveal(int index) {
		int top = this.rows.subList(0, index).stream().mapToInt(Row::height).sum();
		int bottom = top + this.rows.get(index).height();

		for (int i = index + 1; i < this.rows.size() && !(this.rows.get(i) instanceof Heading); i++) {
			bottom += this.rows.get(i).height();
		}

		this.setScroll(Math.min(top, Math.max(this.scroll, bottom - this.height)));
	}

	private int contentHeight() {
		return this.rows.stream().mapToInt(Row::height).sum();
	}

	private int maxScroll() {
		return Math.max(0, this.contentHeight() - this.height);
	}

	private int barHeight() {
		return Math.max(12, this.height * this.height / Math.max(1, this.contentHeight()));
	}

	private int rowRight() {
		return this.getRight() - BAR_WIDTH - 2;
	}

	private int undoX() {
		return this.rowRight() - UNDO_WIDTH - 1;
	}

	private int valueX() {
		return this.undoX() - VALUE_WIDTH - 2;
	}

	private int sliderWidth() {
		return Mth.clamp((this.rowRight() - this.getX()) / 2 - 64, 40, 100);
	}

	private int sliderX() {
		return this.valueX() - this.sliderWidth() - 6;
	}

	private double shown(Setting setting) {
		return setting == this.sliding ? this.slidingValue : this.model.value(setting);
	}

	private record Spot(Row row, int y) {
	}

	private @Nullable Spot spotAt(double x, double y) {
		if (!this.isMouseOver(x, y) || x >= this.rowRight()) {
			return null;
		}

		int rowY = this.getY() - (int) this.scroll;

		for (Row row : this.rows) {
			if (y >= rowY && y < rowY + row.height()) {
				return new Spot(row, rowY);
			}

			rowY += row.height();
		}

		return null;
	}

	private Part partAt(SettingRow row, double x) {
		if (!row.icon.isEmpty() && x < this.getX() + 21) {
			return Part.ICON;
		}

		if (x >= this.undoX()) {
			return this.model.isChanged(row.setting) ? Part.UNDO : Part.NOTHING;
		}

		return x >= this.valueX() - 1 ? Part.VALUE : x >= this.sliderX() - 3 && row.setting.kind != Kind.SWITCH ? Part.SLIDER : Part.NAME;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		Spot hovered = this.sliding != null || this.draggingBar ? null : this.spotAt(mouseX, mouseY);
		graphics.enableScissor(this.getX(), this.getY(), this.getRight(), this.getBottom());
		int y = this.getY() - (int) this.scroll;

		for (Row row : this.rows) {
			if (y + row.height() > this.getY() && y < this.getBottom()) {
				boolean isHovered = hovered != null && hovered.row == row;

				switch (row) {
					case Heading heading -> this.heading(graphics, heading, y, isHovered);
					case CardRow card -> this.card(graphics, card, y, isHovered);
					case SettingRow setting -> this.setting(graphics, setting, y, isHovered ? this.partAt(setting, mouseX) : null);
					case ButtonRow buttons -> this.buttons(graphics, buttons, y, isHovered ? mouseX : -1, mouseY);
				}
			}

			y += row.height();
		}

		graphics.disableScissor();

		if (this.maxScroll() > 0) {
			int x = this.getRight() - BAR_WIDTH;
			int bar = this.barHeight();
			int barY = this.getY() + (int) (this.scroll / this.maxScroll() * (this.height - bar));
			graphics.fill(x, this.getY(), this.getRight(), this.getBottom(), 0xFF120D1D);
			graphics.fill(x, barY, this.getRight(), barY + bar, this.draggingBar ? RexStyle.WHITE : RexStyle.VIOLET_BRIGHT);
		}

		if (hovered != null) {
			this.tooltip(graphics, hovered, mouseX, mouseY);
		}
	}

	private void heading(GuiGraphicsExtractor graphics, Heading heading, int y, boolean hovered) {
		int width = this.rowRight() - this.getX();
		RexStyle.ramp(graphics, this.getX(), y + 1, width, heading.height() - 2, heading.rgb, 1.0F);
		int textX = this.getX() + 5;
		int textWidth = width - 10;

		if (heading.fold != null) {
			if (hovered) {
				graphics.fill(this.getX(), y + 1, this.rowRight(), y + heading.height() - 1, 0x30FFFFFF);
			}

			triangle(graphics, textX, y + 5, heading.fold.open);
			textX += 11;
			textWidth -= 11 + this.changes(graphics, heading.fold.changed.getAsInt(), y + 4);
		}

		RexStyle.outlined(graphics, this.font, RexStyle.fit(this.font, heading.text, textWidth), textX, y + 4, RexStyle.WHITE);
	}

	/** Points down if what is below shows, and to the side if it doesn't. */
	private static void triangle(GuiGraphicsExtractor graphics, int x, int y, boolean open) {
		for (int i = 0; i < 4; i++) {
			if (open) {
				graphics.fill(x + i, y + 1 + i, x + 7 - i, y + 2 + i, RexStyle.WHITE);
			} else {
				graphics.fill(x + 1 + i, y + i, x + 2 + i, y + 7 - i, RexStyle.WHITE);
			}
		}
	}

	/** Tells at the right edge how much is changed. Returns how much room it takes. */
	private int changes(GuiGraphicsExtractor graphics, int count, int y) {
		if (count == 0) {
			return 0;
		}

		Component text = RexStyle.translated("panel.changed", count);
		int width = this.font.width(text);
		RexStyle.outlined(graphics, this.font, text, this.rowRight() - 6 - width, y, CHANGED);
		return width + 6;
	}

	private void card(GuiGraphicsExtractor graphics, CardRow card, int y, boolean hovered) {
		int x = this.getX();
		int width = this.rowRight() - x;
		RexStyle.box(graphics, x, y + 1, width, card.height() - 3, hovered ? RexStyle.WHITE : RexStyle.VIOLET, hovered ? 0xFF33254F : 0xFF241C36, 0xFF181224);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x + 5, y + 4);
		graphics.pose().scale(2.0F, 2.0F);
		graphics.item(card.icon, 0, 0);
		graphics.pose().popMatrix();
		int textX = x + 44;
		int textWidth = width - 44 - 18;
		RexStyle.outlined(graphics, this.font, RexStyle.fit(this.font, card.name, textWidth), textX, y + 8, RexStyle.WHITE);
		int count = card.changed.getAsInt();
		Component about = count == 0 ? card.about : RexStyle.translated("panel.changed", count);
		RexStyle.small(graphics, this.font, RexStyle.fit(this.font, about, (int) (textWidth / 0.8F)), textX, y + 22, 0.8F, count == 0 ? RexStyle.MUTED : CHANGED);
		triangle(graphics, this.rowRight() - 14, y + 16, false);
	}

	/** @param part what the mouse is on, or null if it isn't on this row */
	private void setting(GuiGraphicsExtractor graphics, SettingRow row, int y, @Nullable Part part) {
		Setting setting = row.setting;
		boolean active = this.model.canChange(setting);
		boolean changed = this.model.isChanged(setting);
		double value = this.shown(setting);
		int x = this.getX();
		graphics.fill(x, y, this.rowRight(), y + row.height() - 1, part != null || setting == this.sliding ? 0xFF231A38 : 0xFF17121F);

		if (changed) {
			graphics.fill(x, y, x + 2, y + row.height() - 1, CHANGED);
		}

		int textX = x + 6;

		if (!row.icon.isEmpty()) {
			if (part == Part.ICON) {
				graphics.fill(x + 3, y + 2, x + 21, y + 21, 0x40FFFFFF);
			}

			graphics.item(row.icon, x + 4, y + 3);
			textX = x + 25;
		}

		int textWidth = (setting.kind == Kind.SWITCH ? this.valueX() : this.sliderX()) - 6 - textX;
		// In a small window the name shrinks before it loses its end
		float nameScale = Mth.clamp((float) textWidth / this.font.width(row.name), SMALLEST_NAME, 1.0F);
		this.scaled(graphics, RexStyle.fit(this.font, row.name, (int) (textWidth / nameScale) + 1), textX, y + 3, nameScale, active ? RexStyle.WHITE : DIM);
		double usual = this.model.usual(setting);
		// Whoever has a value of their own should see what the others have
		Component below = usual != setting.normal ? RexStyle.translated("panel.for_everyone", setting.format(usual)) : RexStyle.translated("panel.normally", setting.format(setting.normal));
		RexStyle.small(graphics, this.font, RexStyle.fit(this.font, below, (int) (textWidth / 0.7F)), textX, y + 14, 0.7F, RexStyle.MUTED);

		int boxY = y + (row.height() - 1 - BOX_HEIGHT) / 2;

		if (setting.kind == Kind.SWITCH) {
			this.toggle(graphics, value > 0.0, active, part == Part.VALUE, boxY);
		} else {
			this.slider(graphics, setting, value, active, part == Part.SLIDER || setting == this.sliding, y + (row.height() - 1) / 2);
			this.value(graphics, setting, value, active, changed, part == Part.VALUE, boxY);
		}

		if (changed) {
			int color = part == Part.UNDO ? RexStyle.WHITE : RexStyle.MUTED;

			for (int line = 0; line < UNDO.length; line++) {
				for (int column = 0; column < 7; column++) {
					if ((UNDO[line] >> 6 - column & 1) != 0) {
						graphics.fill(this.undoX() + 3 + column, y + 8 + line, this.undoX() + 4 + column, y + 9 + line, color);
					}
				}
			}
		}
	}

	private void toggle(GuiGraphicsExtractor graphics, boolean on, boolean active, boolean hovered, int y) {
		int x = this.valueX() + VALUE_WIDTH - SWITCH_WIDTH;
		int color = !active ? 0xFF2C2638 : on ? 0xFF2C8F4C : 0xFF3A3148;
		RexStyle.box(graphics, x, y + 1, SWITCH_WIDTH, BOX_HEIGHT - 2, hovered && active ? RexStyle.WHITE : on && active ? RexStyle.GREEN : RexStyle.VIOLET, color, color);
		int knob = on ? x + SWITCH_WIDTH - 11 : x + 2;
		graphics.fill(knob, y + 3, knob + 9, y + BOX_HEIGHT - 3, active ? RexStyle.WHITE : DIM);
		Component text = RexStyle.translated(on ? "panel.value.on" : "panel.value.off");
		graphics.text(this.font, text, x - 5 - this.font.width(text), y + 3, !active ? DIM : on ? RexStyle.GREEN : RexStyle.MUTED, false);
	}

	private void slider(GuiGraphicsExtractor graphics, Setting setting, double value, boolean active, boolean lit, int middle) {
		int x = this.sliderX();
		int width = this.sliderWidth();
		int knob = x + (int) Math.round(Slider.place(setting, value) * width);
		graphics.fill(x, middle - 1, x + width, middle + 1, 0xFF3A2A66);

		if (active) {
			graphics.fill(x, middle - 1, knob, middle + 1, RexStyle.VIOLET_BRIGHT);
		}

		// What is normal
		graphics.fill(x + width / 2, middle - 3, x + width / 2 + 1, middle + 3, active ? 0xFF8F7FB8 : DIM);
		int color = !active ? DIM : lit ? RexStyle.WHITE : 0xFFD9CFF2;
		graphics.fill(knob - 2, middle - 5, knob + 2, middle + 5, 0xFF0B0714);
		graphics.fill(knob - 1, middle - 4, knob + 1, middle + 4, color);
	}

	private void value(GuiGraphicsExtractor graphics, Setting setting, double value, boolean active, boolean changed, boolean hovered, int y) {
		int x = this.valueX();
		boolean typing = setting == this.editing;
		RexStyle.box(graphics, x, y, VALUE_WIDTH, BOX_HEIGHT, !active ? 0xFF2C2638 : typing ? RexStyle.VIOLET_BRIGHT : hovered ? RexStyle.WHITE : RexStyle.VIOLET, 0xFF100C18, 0xFF100C18);

		if (!typing) {
			Component text = active ? RexStyle.styled(setting.format(value)) : RexStyle.translated("panel.everyone_only");
			this.fitted(graphics, text, x + 2, y + 3, VALUE_WIDTH - 4, !active ? DIM : changed ? CHANGED : RexStyle.WHITE);
			return;
		}

		Component text = RexStyle.text(this.typed);
		int width = this.font.width(text);
		int textX = Math.min(x + 4, x + VALUE_WIDTH - 4 - width);

		if (this.allSelected && width > 0) {
			graphics.fill(textX - 1, y + 2, textX + width + 1, y + BOX_HEIGHT - 2, RexStyle.VIOLET);
		}

		graphics.text(this.font, text, textX, y + 3, RexStyle.WHITE, false);

		if (Util.getMillis() / 400 % 2 == 0) {
			graphics.fill(textX + width, y + 3, textX + width + 1, y + BOX_HEIGHT - 3, RexStyle.WHITE);
		}
	}

	/** In the middle, and smaller if it is too long: a number with an end missing would be a wrong number. */
	private void fitted(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int color) {
		float scale = Math.min(1.0F, (float) width / this.font.width(text));
		this.scaled(graphics, text, x + (width - this.font.width(text) * scale) / 2.0F, y, scale, color);
	}

	/** On the same middle line whatever the scale is. */
	private void scaled(GuiGraphicsExtractor graphics, Component text, float x, float y, float scale, int color) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y + 4.0F * (1.0F - scale));
		graphics.pose().scale(scale, scale);
		graphics.text(this.font, text, 0, 0, color, false);
		graphics.pose().popMatrix();
	}

	private int choiceAt(ButtonRow row, double x) {
		int width = (this.rowRight() - this.getX() + 2) / row.choices.size();
		int index = (int) (x - this.getX()) / width;
		return index < row.choices.size() && (x - this.getX()) % width < width - 2 ? index : -1;
	}

	private void buttons(GuiGraphicsExtractor graphics, ButtonRow row, int y, int mouseX, int mouseY) {
		int width = (this.rowRight() - this.getX() + 2) / row.choices.size();
		int hovered = mouseX < 0 ? -1 : this.choiceAt(row, mouseX);

		for (int i = 0; i < row.choices.size(); i++) {
			int x = this.getX() + i * width;
			boolean lit = i == hovered;
			RexStyle.box(graphics, x, y + 1, width - 2, row.height() - 3, lit ? RexStyle.WHITE : RexStyle.VIOLET, lit ? 0xFF33254F : 0xFF241C36, 0xFF181224);
			this.fitted(graphics, RexStyle.styled(row.choices.get(i).label.get()), x + 3, y + 6, width - 8, lit ? RexStyle.WHITE : 0xFFD9CFF2);
		}
	}

	private void tooltip(GuiGraphicsExtractor graphics, Spot spot, int mouseX, int mouseY) {
		List<Component> about = switch (spot.row) {
			case Heading heading -> List.of();
			case CardRow card -> List.of();
			case SettingRow row -> switch (this.partAt(row, mouseX)) {
				case ICON -> List.of(Component.translatable("gui.rex.panel.take"));
				case UNDO -> List.of(Component.translatable("gui.rex.panel.undo", row.setting.format(this.model.usual(row.setting))));
				case NAME -> this.model.about(row.setting);
				default -> List.of();
			};
			case ButtonRow row -> this.choiceAt(row, mouseX) < 0 ? List.of() : List.of(row.choices.get(this.choiceAt(row, mouseX)).about);
		};
		List<FormattedCharSequence> lines = new ArrayList<>();
		about.forEach(line -> lines.addAll(this.font.split(line, TOOLTIP_WIDTH)));

		if (!lines.isEmpty()) {
			graphics.setTooltipForNextFrame(this.font, lines, mouseX, mouseY);
		}
	}

	@Override
	public void playDownSound(SoundManager sounds) {
		// Only what does something makes a sound
	}

	private static void click() {
		playButtonClickSound(Minecraft.getInstance().getSoundManager());
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		this.commit();

		if (this.maxScroll() > 0 && event.x() >= this.getRight() - BAR_WIDTH - 1) {
			this.draggingBar = true;
			this.dragBar(event.y());
			return;
		}

		Spot spot = this.spotAt(event.x(), event.y());

		if (spot != null && spot.row instanceof ButtonRow row && this.choiceAt(row, event.x()) >= 0) {
			click();
			row.choices.get(this.choiceAt(row, event.x())).action.run();
		} else if (spot != null && spot.row instanceof CardRow card) {
			click();
			card.action.run();
		} else if (spot != null && spot.row instanceof Heading heading && heading.fold != null) {
			click();
			heading.fold.toggle.run();
		} else if (spot != null && spot.row instanceof SettingRow row) {
			Part part = this.partAt(row, event.x());

			if (part == Part.ICON) {
				click();
				this.model.take(row.setting);
			} else if (this.model.canChange(row.setting)) {
				this.use(row.setting, part, event.x());
			}
		}
	}

	private void use(Setting setting, Part part, double x) {
		switch (part) {
			case UNDO -> {
				click();
				this.model.change(setting, null);
			}
			case SLIDER -> {
				this.sliding = setting;
				this.slide(x);
			}
			case VALUE -> {
				if (setting.kind == Kind.SWITCH) {
					click();
					this.model.change(setting, this.model.value(setting) > 0.0 ? 0.0 : 1.0);
				} else {
					this.editing = setting;
					this.typed = plain(setting, this.model.value(setting));
					this.allSelected = true;
				}
			}
			default -> {
			}
		}
	}

	private void slide(double x) {
		this.slidingValue = Slider.value(this.sliding, Mth.clamp((x - this.sliderX()) / this.sliderWidth(), 0.0, 1.0));
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dx, double dy) {
		if (this.draggingBar) {
			this.dragBar(event.y());
		} else if (this.sliding != null) {
			this.slide(event.x());
		}
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		this.draggingBar = false;

		if (this.sliding != null) {
			Setting setting = this.sliding;
			this.sliding = null;
			click();

			if (this.slidingValue != this.model.value(setting)) {
				this.model.change(setting, this.slidingValue);
			}
		}
	}

	private void dragBar(double y) {
		int bar = this.barHeight();
		this.setScroll((y - this.getY() - bar / 2.0) / Math.max(1, this.height - bar) * this.maxScroll());
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		this.setScroll(this.scroll - scrollY * 24.0);
		return true;
	}

	/** Takes over the number that is being typed. What isn't a number is dropped. */
	void commit() {
		Setting setting = this.editing;
		this.editing = null;

		if (setting != null && !this.allSelected) {
			Double value = parse(setting, this.typed);

			if (value != null && value != this.model.value(setting)) {
				this.model.change(setting, value);
			}
		}
	}

	private static String plain(Setting setting, double value) {
		return Setting.number(setting.kind == Kind.PERCENT ? value * 100.0 : value).replace(",", "");
	}

	/** Knows "10k" and "2.5m" too. */
	static @Nullable Double parse(Setting setting, String text) {
		String number = text.toLowerCase(Locale.ROOT).replace(",", "");
		double times = number.endsWith("k") ? 1_000.0 : number.endsWith("m") ? 1_000_000.0 : 1.0;

		try {
			double value = Double.parseDouble(times == 1.0 ? number : number.substring(0, number.length() - 1)) * times;
			return setting.clamp(setting.kind == Kind.PERCENT ? value / 100.0 : value);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	@Override
	public void setFocused(boolean focused) {
		super.setFocused(focused);

		if (!focused) {
			this.commit();
		}
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (this.editing == null) {
			return false;
		}

		if ("0123456789.,kKmM".indexOf(event.codepoint()) >= 0 && (this.allSelected || this.typed.length() < MAX_LENGTH)) {
			this.typed = (this.allSelected ? "" : this.typed) + event.codepointAsString();
			this.allSelected = false;
		}

		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.editing == null) {
			if (event.isUp() || event.isDown()) {
				this.setScroll(this.scroll + (event.isUp() ? -24.0 : 24.0));
				return true;
			}

			return false;
		}

		if (event.isEscape()) {
			this.editing = null;
		} else if (event.isConfirmation() || event.key() == InputConstants.KEY_TAB) {
			this.commit();
		} else if (event.key() == InputConstants.KEY_BACKSPACE || event.key() == InputConstants.KEY_DELETE) {
			this.typed = this.allSelected || this.typed.isEmpty() ? "" : this.typed.substring(0, this.typed.length() - 1);
			this.allSelected = false;
		}

		// Whatever else a key does, it doesn't do it now
		return true;
	}

	@Override
	protected void handleCursor(GuiGraphicsExtractor graphics) {
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, this.editing == null ? this.getMessage()
				: Component.translatable("gui.rex.panel.narration", this.editing.name(), this.editing.format(this.model.value(this.editing))));
	}
}
