package io.github.slydera.rex.client.pickaxes;

import java.util.ArrayList;
import java.util.List;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.ui.ModelView;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.SettingValues;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** The scrolling part of the pickaxes menu: what the pickaxe is, its luck and its abilities. */
final class PickaxeInfo extends AbstractScrollArea {
	private static final int BAR_WIDTH = 4;
	private static final int GAP = 4;
	private static final int PAD = 6;
	private static final int PICTURE = 34;
	private static final int CLOVER = 32;
	private static final int CHIP_HEIGHT = 11;
	/** Of the longer texts. */
	private static final float SMALL = 0.8F;
	private static final int SMALL_LINE = 9;
	private static final int TEXT = 0xFFD9CFF2;
	private static final int GOLD = 0xFFFFCB4D;
	private static final int LUCKY = 0xFF9DFFB0;
	private static final Identifier CLOVER_PICTURE = RexMod.id("textures/gui/pickaxes/luck.png");
	private static final Identifier GLOW = RexMod.id("textures/gui/worlds/glow.png");
	/** Where the sparks around the clover are, in the box of its picture. */
	private static final int[][] SPARKS = {{5, 8}, {33, 6}, {36, 27}, {3, 29}, {20, 3}};

	/** One of the boxes below each other. */
	private interface Block {
		int height();

		void draw(GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY);
	}

	private final Font font;
	private final PickaxePage page;
	private final boolean owned;
	private List<Block> blocks = List.of();
	/** What the texts were made with. */
	private SettingValues values;

	PickaxeInfo(Font font, int x, int y, int width, int height, PickaxePage page, boolean owned) {
		super(x, y, width, height, page.pickaxe().displayName(), defaultSettings(16));
		this.font = font;
		this.page = page;
		this.owned = owned;
		this.build(RexSettings.shown());
	}

	private int contentWidth() {
		return this.width - BAR_WIDTH - 3;
	}

	/** Again when an operator has changed something. */
	private void build(SettingValues values) {
		this.values = values;
		List<Block> list = new ArrayList<>();
		String id = "pickaxe.rex." + this.page.pickaxe().id;
		list.add(new Paragraph(Component.translatable(id + ".about"), TEXT, 0));

		if (!this.owned) {
			list.add(new Paragraph(Component.translatable(id + ".get"), GOLD, 0xFF5E4A1C));
		}

		list.add(new Luck(this.page.luck().format(values.get(this.page.luck()))));
		list.add(new Heading(RexStyle.translated("pickaxes.abilities")));
		this.page.powers().forEach(power -> list.add(new Card(power)));
		this.blocks = list;
		this.refreshScrollAmount();
	}

	private static Component rarity(double chance) {
		if (chance <= 0.0) {
			return Component.translatable("gui.rex.panel.value.never");
		}

		double blocks = 1.0 / chance;
		return Component.translatable("gui.rex.panel.value.rarity", Setting.number(Math.round(blocks * 10.0) / 10.0));
	}

	private Component when(PickaxePage.When when) {
		return switch (when) {
			case PickaxePage.Mining mining -> {
				double chance = this.page.chance(mining, this.values);
				yield chance > 0.0 ? Component.translatable("gui.rex.pickaxes.proc", rarity(chance)) : rarity(chance);
			}
			case PickaxePage.Every every -> this.values.on(every.times())
					? Component.translatable("gui.rex.pickaxes.every." + every.key(), every.times().format(this.values.get(every.times())))
					: Component.translatable("gui.rex.panel.value.never");
			case PickaxePage.Always always -> Component.translatable("gui.rex.pickaxes.always");
			case PickaxePage.Key key -> Component.translatable("gui.rex.pickaxes.press", Component.keybind(key.key()));
		};
	}

	/** Text in smaller letters than usual, in as many lines as it needs. */
	private List<FormattedCharSequence> split(Component text, int width) {
		return this.font.split(RexStyle.styled(text), (int) (width / SMALL));
	}

	private void lines(GuiGraphicsExtractor graphics, List<FormattedCharSequence> lines, int x, int y, int color) {
		for (FormattedCharSequence line : lines) {
			this.scaled(graphics, line, x, y, SMALL, color);
			y += SMALL_LINE;
		}
	}

	private void scaled(GuiGraphicsExtractor graphics, FormattedCharSequence text, float x, float y, float scale, int color) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		graphics.text(this.font, text, 0, 0, color, false);
		graphics.pose().popMatrix();
	}

	/** Text on its own, in a box if it has a border. */
	private final class Paragraph implements Block {
		private final List<FormattedCharSequence> lines;
		private final int color;
		private final int border;

		Paragraph(Component text, int color, int border) {
			this.lines = PickaxeInfo.this.split(text, PickaxeInfo.this.contentWidth() - (border == 0 ? 4 : PAD * 2));
			this.color = color;
			this.border = border;
		}

		@Override
		public int height() {
			return this.lines.size() * SMALL_LINE + (this.border == 0 ? 2 : PAD * 2 - 2);
		}

		@Override
		public void draw(GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			if (this.border == 0) {
				PickaxeInfo.this.lines(graphics, this.lines, x + 2, y + 2, this.color);
			} else {
				RexStyle.box(graphics, x, y, PickaxeInfo.this.contentWidth(), this.height(), this.border, 0xFF251C0C, 0xFF1A130A);
				PickaxeInfo.this.lines(graphics, this.lines, x + PAD, y + PAD - 1, this.color);
			}
		}
	}

	private final class Heading implements Block {
		private final Component text;

		Heading(Component text) {
			this.text = text;
		}

		@Override
		public int height() {
			return 11;
		}

		@Override
		public void draw(GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			graphics.text(PickaxeInfo.this.font, this.text, x + 2, y + 2, RexStyle.WHITE, false);
			int from = x + 8 + PickaxeInfo.this.font.width(this.text);
			graphics.fill(from, y + 6, x + PickaxeInfo.this.contentWidth(), y + 7, RexStyle.VIOLET);
		}
	}

	/** The luck of the pickaxe itself, in large letters next to a clover. */
	private final class Luck implements Block {
		private static final int PICTURE_WIDTH = CLOVER + 10;
		private static final float VALUE_SCALE = 2.0F;

		private final Component value;
		private final List<FormattedCharSequence> lines;

		Luck(Component value) {
			this.value = RexStyle.styled(value);
			String about = PickaxeInfo.this.values.get(PickaxeInfo.this.page.luck()) < 1.0 ? "gui.rex.pickaxes.stat.luck.less" : "gui.rex.pickaxes.stat.luck.about";
			this.lines = PickaxeInfo.this.split(Component.translatable(about), PickaxeInfo.this.contentWidth() - PAD * 2);
		}

		private int headHeight() {
			return CLOVER + 8;
		}

		@Override
		public int height() {
			return this.headHeight() + this.lines.size() * SMALL_LINE + 5;
		}

		@Override
		public void draw(GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			Font font = PickaxeInfo.this.font;
			int width = PickaxeInfo.this.contentWidth();
			RexStyle.box(graphics, x, y, width, this.height(), ARGB.srgbLerp(0.3F, RexStyle.GREEN, 0xFF120D1D), 0xFF16241F, 0xFF101A18);
			RexStyle.ramp(graphics, x + 1, y + 1, width - 2, this.headHeight(), RexStyle.GREEN & 0xFFFFFF, 0.4F);

			long now = Util.getMillis();
			int glow = CLOVER * 2;
			int middleX = x + 4 + PICTURE_WIDTH / 2;
			int middleY = y + 1 + this.headHeight() / 2;
			float breath = 0.55F + 0.12F * Mth.sin(now % 3000L / 3000.0F * Mth.TWO_PI);
			int bottom = y + this.headHeight() + 1;
			graphics.enableScissor(x + 1, y + 1, x + width - 1, bottom);
			graphics.blit(RenderPipelines.GUI_TEXTURED, GLOW, middleX - glow / 2, middleY - glow / 2, 0.0F, 0.0F, glow, glow, glow, glow, ARGB.color(breath, 0x8CFFA8));
			graphics.pose().pushMatrix();
			graphics.pose().translate(middleX, middleY);
			graphics.pose().rotate(0.09F * Mth.sin(now % 4000L / 4000.0F * Mth.TWO_PI));
			graphics.blit(RenderPipelines.GUI_TEXTURED, CLOVER_PICTURE, -CLOVER / 2, -CLOVER / 2, 0.0F, 0.0F, CLOVER, CLOVER, CLOVER, CLOVER);
			graphics.pose().popMatrix();

			for (int i = 0; i < SPARKS.length; i++) {
				spark(graphics, x + 4 + SPARKS[i][0], y + SPARKS[i][1] + 1, Mth.sin((now % 2400L / 2400.0F + (float) i * 2 / SPARKS.length) * Mth.TWO_PI));
			}

			graphics.disableScissor();
			int textX = x + 4 + PICTURE_WIDTH + 6;
			int textWidth = x + width - PAD - textX;
			PickaxeInfo.this.scaled(graphics, RexStyle.translated("pickaxes.stat.luck").getVisualOrderText(), textX, y + 7, 0.8F, LUCKY);
			float scale = Math.min(VALUE_SCALE, (float) textWidth / Math.max(1, font.width(this.value)));
			RexStyle.small(graphics, font, this.value, textX, y + 17 + (VALUE_SCALE - scale) * 4.0F, scale, RexStyle.WHITE);
			PickaxeInfo.this.lines(graphics, this.lines, x + PAD, bottom + 1, TEXT);
		}

		/** @param strength below 0 there is nothing */
		private static void spark(GuiGraphicsExtractor graphics, int x, int y, float strength) {
			if (strength > 0.0F) {
				int faint = ARGB.color(strength * 0.6F, 0xD8FFE0);
				graphics.fill(x - 1, y, x + 2, y + 1, faint);
				graphics.fill(x, y - 1, x + 1, y + 2, faint);
				graphics.fill(x, y, x + 1, y + 1, ARGB.color(strength, 0xFFFFFF));
			}
		}
	}

	/** An ability with its moving picture, how often it goes off, its luck and what it does. */
	private final class Card implements Block {
		private final PickaxePage.Power power;
		private final Component name;
		private final List<Chip> chips = new ArrayList<>();
		private final List<FormattedCharSequence> lines;
		private final int chipsHeight;

		Card(PickaxePage.Power power) {
			this.power = power;
			this.name = RexStyle.styled(power.displayName());
			this.chips.add(new Chip(RexStyle.styled(PickaxeInfo.this.when(power.when())), power.rgb()));
			PickaxePage.Luck luck = power.luck();

			if (luck.setting() != null) {
				Component value = luck.setting().format(PickaxeInfo.this.values.get(luck.setting()));
				MutableComponent text = RexStyle.translated(luck.best() ? "pickaxes.luck_up_to" : "pickaxes.luck", value);
				this.chips.add(new Chip(text, RexStyle.GREEN & 0xFFFFFF));
			}

			this.chipsHeight = this.placeChips();
			this.lines = PickaxeInfo.this.split(power.about(PickaxeInfo.this.values), PickaxeInfo.this.contentWidth() - PAD * 2);
		}

		private int textX() {
			return PAD + PICTURE + 5;
		}

		/** Next to each other, or below if there is no room. Returns how high they are together. */
		private int placeChips() {
			int right = PickaxeInfo.this.contentWidth() - 3;
			int x = this.textX();
			int y = 0;

			for (Chip chip : this.chips) {
				if (x > this.textX() && x + chip.width() > right) {
					x = this.textX();
					y += CHIP_HEIGHT + 2;
				}

				chip.x = x;
				chip.y = y;
				x += chip.width() + 3;
			}

			return y + CHIP_HEIGHT;
		}

		/** Of the picture and what is next to it. */
		private int headHeight() {
			return Math.max(PICTURE, 13 + this.chipsHeight);
		}

		@Override
		public int height() {
			return 4 + this.headHeight() + 4 + this.lines.size() * SMALL_LINE + 4;
		}

		@Override
		public void draw(GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			int width = PickaxeInfo.this.contentWidth();
			int accent = ARGB.opaque(this.power.rgb());
			RexStyle.box(graphics, x, y, width, this.height(), ARGB.srgbLerp(0.55F, accent, 0xFF120D1D), RexStyle.CARD, 0xFF130F1D);
			RexStyle.ramp(graphics, x + 1, y + 1, width - 2, 4 + this.headHeight() + 1, this.power.rgb(), 0.28F);

			int pictureX = x + PAD - 1;
			int pictureY = y + 4;
			RexStyle.box(graphics, pictureX, pictureY, PICTURE, PICTURE, accent, 0xFF0B0714, ARGB.srgbLerp(0.18F, 0xFF0B0714, accent));
			ModelView.draw(graphics, pictureX + 1, pictureY + 1, PICTURE - 2, PICTURE - 2, PICTURE - 2, false, AbilityModels.now(this.power.model()));

			int middle = (this.headHeight() - 13 - this.chipsHeight) / 2;
			int textWidth = width - this.textX() - 4;
			float scale = Math.min(1.0F, (float) textWidth / PickaxeInfo.this.font.width(this.name));
			RexStyle.small(graphics, PickaxeInfo.this.font, this.name, x + this.textX(), pictureY + middle + 1 + (1.0F - scale) * 4.0F, scale, RexStyle.WHITE);
			this.chips.forEach(chip -> chip.draw(graphics, x + chip.x, pictureY + middle + 13 + chip.y));
			PickaxeInfo.this.lines(graphics, this.lines, x + PAD, pictureY + this.headHeight() + 4, TEXT);
		}
	}

	/** A number in a small box of its own. */
	private final class Chip {
		private static final float SCALE = 0.75F;

		private final Component text;
		private final int rgb;
		private int x;
		private int y;

		Chip(Component text, int rgb) {
			this.text = text;
			this.rgb = rgb;
		}

		int width() {
			return (int) Math.ceil(PickaxeInfo.this.font.width(this.text) * SCALE) + 8;
		}

		void draw(GuiGraphicsExtractor graphics, int x, int y) {
			int color = ARGB.opaque(this.rgb);
			int dark = ARGB.srgbLerp(0.8F, color, 0xFF0B0714);
			RexStyle.box(graphics, x, y, this.width(), CHIP_HEIGHT, ARGB.srgbLerp(0.35F, color, 0xFF0B0714), dark, dark);
			PickaxeInfo.this.scaled(graphics, this.text.getVisualOrderText(), x + 4, y + 2.5F, SCALE, ARGB.srgbLerp(0.6F, color, 0xFFFFFFFF));
		}
	}

	@Override
	protected int contentHeight() {
		return this.blocks.stream().mapToInt(block -> block.height() + GAP).sum() - GAP;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		if (RexSettings.shown() != this.values) {
			this.build(RexSettings.shown());
		}

		graphics.enableScissor(this.getX(), this.getY(), this.getRight(), this.getBottom());
		int y = this.getY() - (int) this.scrollAmount();

		for (Block block : this.blocks) {
			if (y < this.getBottom() && y + block.height() > this.getY()) {
				block.draw(graphics, this.getX(), y, mouseX, mouseY);
			}

			y += block.height() + GAP;
		}

		graphics.disableScissor();
		this.extractScrollbar(graphics, mouseX, mouseY);
	}

	@Override
	protected void extractScrollbar(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (this.scrollable()) {
			int x = this.scrollBarX();
			graphics.fill(x, this.getY(), x + BAR_WIDTH, this.getBottom(), 0xFF1D1530);
			graphics.fill(x, this.scrollBarY(), x + BAR_WIDTH, this.scrollBarY() + this.scrollerHeight(), this.isOverScrollbar(mouseX, mouseY) ? RexStyle.WHITE : RexStyle.VIOLET_BRIGHT);
		}
	}

	@Override
	public int scrollbarWidth() {
		return BAR_WIDTH;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		this.updateScrolling(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isUp() || event.isDown()) {
			this.setScrollAmount(this.scrollAmount() + (event.isUp() ? -this.scrollRate() : this.scrollRate()));
			return true;
		}

		return false;
	}

	@Override
	public void playDownSound(SoundManager soundManager) {
		// It is not a button
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, this.getMessage(), Component.translatable("pickaxe.rex." + this.page.pickaxe().id + ".about"),
				Component.translatable("gui.rex.pickaxes.luck", this.page.luck().format(this.values.get(this.page.luck()))));

		for (PickaxePage.Power power : this.page.powers()) {
			output.add(NarratedElementType.USAGE, power.displayName(), this.when(power.when()), power.about(this.values));
		}
	}
}
