package io.github.slydera.rex.client.smith;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.slydera.rex.client.pickaxes.PickaxePage;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.RoundBox;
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
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** What a pickaxe of a recipe is and does. It only scrolls where it doesn't fit. */
final class RecipeInfo extends AbstractScrollArea {
	private static final float SMALL = 0.75F;
	private static final int LINE = 8;
	private static final int ROW = 10;
	private static final int BAR = 3;
	/** So fast that everything breaks at once. */
	private static final float INSTANT = 1000.0F;

	/** A value of the pickaxe. @param about says more, or is empty */
	private record Fact(Component name, Component value, int color, Component about) {
	}

	private final Font font;
	private final PickaxePage page;
	private final List<FormattedCharSequence> about;
	private final List<Fact> facts = new ArrayList<>();

	RecipeInfo(Font font, int width, PickaxePage page) {
		super(0, 0, width, 0, page.pickaxe().displayName(), defaultSettings(ROW));
		this.font = font;
		this.page = page;
		this.about = font.split(RexStyle.styled(Component.translatable("pickaxe.rex." + page.pickaxe().id + ".about")), (int) (width / SMALL));
		SettingValues values = RexSettings.shown();
		double luck = values.get(page.luck());
		this.facts.add(new Fact(SmithStyle.text("luck"), luck(luck), luck < 1.0 ? SmithStyle.RED : SmithStyle.GREEN, Component.translatable("gui.rex.smith.luck.about")));
		this.facts.add(new Fact(SmithStyle.text("speed"), this.speed(values), SmithStyle.WHITE, Component.translatable("gui.rex.smith.speed.about")));

		if (!page.pickaxe().stack().isDamageableItem()) {
			this.facts.add(new Fact(SmithStyle.text("durability"), SmithStyle.text("unbreakable"), SmithStyle.WHITE, Component.empty()));
		}

		for (PickaxePage.Power power : page.powers()) {
			this.facts.add(new Fact(RexStyle.styled(power.displayName()), RexStyle.styled(page.when(power.when(), values)), SmithStyle.EMBER, power.about(values)));
		}
	}

	/** "-15%" says more than "0.85x", but "900%" doesn't say more than "10x". */
	private static Component luck(double luck) {
		return RexStyle.text(luck < 2.0 ? String.format(Locale.ROOT, "%+d%%", Math.round((luck - 1.0) * 100.0)) : Setting.number(luck) + "x");
	}

	/** Compared to a pickaxe that everybody knows. */
	private Component speed(SettingValues values) {
		ItemStack stack = this.page.pickaxe().stack();
		Setting setting = PickaxePage.speed(this.page.pickaxe());
		double speed = stack.getDestroySpeed(Blocks.STONE.defaultBlockState()) * (setting == null ? 1.0 : values.get(setting));

		if (speed >= INSTANT) {
			return SmithStyle.text("speed.instant");
		}

		double diamond = new ItemStack(Items.DIAMOND_PICKAXE).getDestroySpeed(Blocks.STONE.defaultBlockState());
		return SmithStyle.text("speed.diamond", Setting.number(Math.round(speed / diamond * 10.0) / 10.0));
	}

	int fullHeight() {
		return this.about.size() * LINE + 4 + this.facts.size() * ROW;
	}

	@Override
	protected int contentHeight() {
		return this.fullHeight();
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		graphics.enableScissor(this.getX(), this.getY(), this.getRight(), this.getBottom());
		int x = this.getX();
		int y = this.getY() - (int) this.scrollAmount();
		int right = this.getRight() - (this.scrollable() ? BAR + 2 : 0);

		for (FormattedCharSequence line : this.about) {
			graphics.pose().pushMatrix();
			graphics.pose().translate(x, y);
			graphics.pose().scale(SMALL, SMALL);
			graphics.text(this.font, line, 0, 0, SmithStyle.TEXT, false);
			graphics.pose().popMatrix();
			y += LINE;
		}

		y += 3;

		for (Fact fact : this.facts) {
			RoundBox.line(graphics, x, y, right - x, 0xFF3D3A37, 0xFF3D3A37);
			SmithStyle.write(graphics, this.font, fact.name, x, y + 2.5F, SMALL, SmithStyle.MUTED);
			float scale = SmithStyle.fit(this.font, fact.value, right - x - this.font.width(fact.name) * SMALL - 4.0F, SMALL);
			SmithStyle.write(graphics, this.font, fact.value, right - this.font.width(fact.value) * scale, y + 2.5F, scale, fact.color);

			if (this.isHovered() && mouseY >= y && mouseY < y + ROW && !fact.about.getString().isEmpty()) {
				SmithStyle.tooltip(graphics, this.font, List.of(fact.about), mouseX, mouseY);
			}

			y += ROW;
		}

		graphics.disableScissor();
		this.extractScrollbar(graphics, mouseX, mouseY);
	}

	@Override
	protected int scrollerHeight() {
		return Mth.clamp(this.height * this.height / Math.max(1, this.contentHeight()), 8, Math.max(8, this.height));
	}

	@Override
	protected void extractScrollbar(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (this.scrollable()) {
			int x = this.scrollBarX();
			graphics.fill(x, this.getY(), x + BAR, this.getBottom(), 0xFF1D1B1A);
			graphics.fill(x, this.scrollBarY(), x + BAR, this.scrollBarY() + this.scrollerHeight(), this.isOverScrollbar(mouseX, mouseY) ? SmithStyle.WHITE : 0xFF7A736C);
		}
	}

	@Override
	public int scrollbarWidth() {
		return BAR;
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
		output.add(NarratedElementType.TITLE, this.getMessage(), Component.translatable("pickaxe.rex." + this.page.pickaxe().id + ".about"));

		for (Fact fact : this.facts) {
			output.add(NarratedElementType.USAGE, fact.name, fact.value);
		}
	}
}
