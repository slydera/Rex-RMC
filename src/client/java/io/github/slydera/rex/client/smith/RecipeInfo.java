package io.github.slydera.rex.client.smith;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.slydera.rex.client.pickaxes.PickaxePage;
import io.github.slydera.rex.client.ui.DarkScrollArea;
import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.RoundBox;
import io.github.slydera.rex.gear.Gear;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.smith.Ware;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** What the pickaxe or gear of a recipe is and does. It only scrolls where it doesn't fit. */
final class RecipeInfo extends DarkScrollArea {
	private static final float SMALL = 0.75F;
	private static final int LINE = 8;
	private static final int ROW = 10;
	/** So fast that everything breaks at once. */
	private static final float INSTANT = 1000.0F;

	/** One line of it. @param about says more, or is empty */
	private record Fact(Component name, Component value, int color, Component about) {
	}

	private final Font font;
	private final ShopLook look;
	private final Ware ware;
	private final List<FormattedCharSequence> about;
	private final List<Fact> facts = new ArrayList<>();

	RecipeInfo(Font font, int width, Ware ware) {
		super(0, 0, width, 0, ware.displayName(), ROW);
		this.font = font;
		this.look = ShopLook.of(ware.shop());
		this.ware = ware;
		this.about = font.split(RexStyle.styled(this.description()), (int) (width / SMALL));
		SettingValues values = RexSettings.shown();

		switch (ware) {
			case Pickaxe pickaxe -> this.describe(PickaxePage.of(pickaxe), values);
			case Gear gear -> this.describe(gear, values);
			default -> {
			}
		}
	}

	private Component description() {
		return Component.translatable((this.ware instanceof Gear ? "gear" : "pickaxe") + ".rex." + this.ware.id() + ".about");
	}

	private void describe(PickaxePage page, SettingValues values) {
		double luck = values.get(page.luck());
		this.facts.add(new Fact(this.look.text("luck"), luck(luck), luck < 1.0 ? DarkStyle.RED : DarkStyle.GREEN, Component.translatable("gui.rex.smith.luck.about")));
		this.facts.add(new Fact(this.look.text("speed"), this.speed(page.pickaxe(), values), DarkStyle.WHITE, Component.translatable("gui.rex.smith.speed.about")));

		if (!page.pickaxe().stack().isDamageableItem()) {
			this.facts.add(new Fact(this.look.text("durability"), this.look.text("unbreakable"), DarkStyle.WHITE, Component.empty()));
		}

		for (PickaxePage.Power power : page.powers()) {
			this.facts.add(new Fact(RexStyle.styled(power.displayName()), RexStyle.styled(page.when(power.when(), values)), this.look.accent, power.about(values)));
		}
	}

	private void describe(Gear gear, SettingValues values) {
		double speed = gear.speed(values);
		// Each level of the effect adds a fifth
		double level = Math.round((speed - 1.0) * 5.0 * 100.0) / 100.0;
		Component effect = level >= 1.0 && level <= 10.0 && level == Math.floor(level) ? RexStyle.styled(Component.translatable("effect.minecraft.speed"))
				.append(" ").append(RexStyle.styled(Component.translatable("enchantment.level." + (int) level))) : luck(speed);
		this.facts.add(new Fact(this.look.text("effect"), effect, DarkStyle.GREEN, Component.translatable("gui.rex.gear.effect.about", luck(speed))));
		this.facts.add(new Fact(this.look.text("worn"), this.look.text("worn.slot"), this.look.accent, Component.translatable("gui.rex.gear.worn.about")));
		this.facts.add(new Fact(this.look.text("durability"), this.look.text("unbreakable"), DarkStyle.WHITE, Component.empty()));
	}

	/** "-15%" says more than "0.85x", but "900%" doesn't say more than "10x". */
	private static Component luck(double luck) {
		return RexStyle.text(luck < 2.0 ? String.format(Locale.ROOT, "%+d%%", Math.round((luck - 1.0) * 100.0)) : Setting.number(luck) + "x");
	}

	/** Compared to a pickaxe that everybody knows. */
	private Component speed(Pickaxe pickaxe, SettingValues values) {
		ItemStack stack = pickaxe.stack();
		Setting setting = PickaxePage.speed(pickaxe);
		double speed = stack.getDestroySpeed(Blocks.STONE.defaultBlockState()) * (setting == null ? 1.0 : values.get(setting));

		if (speed >= INSTANT) {
			return this.look.text("speed.instant");
		}

		double diamond = new ItemStack(Items.DIAMOND_PICKAXE).getDestroySpeed(Blocks.STONE.defaultBlockState());
		return this.look.text("speed.diamond", Setting.number(Math.round(speed / diamond * 10.0) / 10.0));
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
			graphics.text(this.font, line, 0, 0, DarkStyle.TEXT, false);
			graphics.pose().popMatrix();
			y += LINE;
		}

		y += 3;

		for (Fact fact : this.facts) {
			RoundBox.line(graphics, x, y, right - x, 0xFF3D3A37, 0xFF3D3A37);
			DarkStyle.write(graphics, this.font, fact.name, x, y + 2.5F, SMALL, DarkStyle.MUTED);
			float scale = DarkStyle.fit(this.font, fact.value, right - x - this.font.width(fact.name) * SMALL - 4.0F, SMALL);
			DarkStyle.write(graphics, this.font, fact.value, right - this.font.width(fact.value) * scale, y + 2.5F, scale, fact.color);

			if (this.isHovered() && mouseY >= y && mouseY < y + ROW && !fact.about.getString().isEmpty()) {
				DarkStyle.tooltip(graphics, this.font, List.of(fact.about), mouseX, mouseY);
			}

			y += ROW;
		}

		graphics.disableScissor();
		this.extractScrollbar(graphics, mouseX, mouseY);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, this.getMessage(), this.description());

		for (Fact fact : this.facts) {
			output.add(NarratedElementType.USAGE, fact.name, fact.value);
		}
	}
}
