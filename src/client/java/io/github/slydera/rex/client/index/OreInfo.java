package io.github.slydera.rex.client.index;

import java.util.List;

import io.github.slydera.rex.client.index.OreGuide.Place;
import io.github.slydera.rex.client.index.OreGuide.Use;
import io.github.slydera.rex.client.ui.DarkScrollArea;
import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.RoundBox;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** How rare an ore is, where it is, and what it is for. */
final class OreInfo extends DarkScrollArea {
	private static final float SIZE = 0.8F;
	private static final int ROW = 11;
	private static final int HEADING = 15;
	private static final int CARD = 30;
	private static final int CARD_GAP = 3;

	/** A line with a name on the left and a value on the right. */
	private record Fact(Component name, Component value, int color) {
	}

	private final Font font;
	private final Player player;
	private final OreGuide guide;
	private List<Fact> facts;
	private List<Use> uses;

	OreInfo(Font font, Player player, int x, int y, int width, int height, OreGuide guide) {
		super(x, y, width, height, guide.name(), ROW);
		this.font = font;
		this.player = player;
		this.guide = guide;
		this.update();
	}

	/** Once a tick, as mining can go on behind the screen. */
	void update() {
		this.facts = List.of(
				new Fact(RexStyle.translated("index.rarity"), this.guide.tierName(), DarkStyle.readable(this.guide.tier().rgb)),
				new Fact(RexStyle.translated("index.chance"), this.guide.chance(), DarkStyle.WHITE),
				new Fact(RexStyle.translated("index.world"), RexStyle.translated("index.world.value", OreGuide.WORLD.number, OreGuide.WORLD.displayName()), DarkStyle.readable(OreGuide.WORLD.rgb)),
				new Fact(RexStyle.translated("index.owned"), RexStyle.text(RexStyle.count(this.guide.owned(this.player), false)), DarkStyle.WHITE));
		this.uses = this.guide.uses(this.player);
	}

	@Override
	protected int contentHeight() {
		int uses = this.uses.isEmpty() ? ROW : this.uses.size() * (CARD + CARD_GAP) - CARD_GAP;
		return this.facts.size() * ROW + HEADING + this.guide.places().size() * ROW + HEADING + uses;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		graphics.enableScissor(this.getX(), this.getY(), this.getRight(), this.getBottom());
		int x = this.getX();
		int y = this.getY() - (int) this.scrollAmount();
		int right = this.getRight() - (this.scrollable() ? BAR + 3 : 0);

		for (Fact fact : this.facts) {
			this.row(graphics, fact.name, fact.value, DarkStyle.MUTED, fact.color, x, right, y);
			y += ROW;
		}

		y = this.heading(graphics, RexStyle.translated("index.places"), x, y);

		for (Place place : this.guide.places()) {
			RoundBox.draw(graphics, x + 0.5F, y + 3.0F, 5.0F, 5.0F, 2.5F, 0.5F, ARGB.opaque(place.rgb()), ARGB.opaque(place.rgb()), ARGB.opaque(place.rgb()));
			this.row(graphics, place.name(), place.chance(), DarkStyle.TEXT, DarkStyle.WHITE, x + 9, right, y);
			y += ROW;
		}

		y = this.heading(graphics, RexStyle.translated("index.uses"), x, y);

		if (this.uses.isEmpty()) {
			Component none = RexStyle.translated("index.uses.none");
			DarkStyle.write(graphics, this.font, none, x, y + 2.5F, DarkStyle.fit(this.font, none, right - x, SIZE), DarkStyle.MUTED);
		}

		for (Use use : this.uses) {
			this.use(graphics, use, x, y, right - x);
			y += CARD + CARD_GAP;
		}

		graphics.disableScissor();
		this.extractScrollbar(graphics, mouseX, mouseY);
	}

	/** Returns where what belongs to it starts. */
	private int heading(GuiGraphicsExtractor graphics, Component text, int x, int y) {
		DarkStyle.write(graphics, this.font, text, x, y + 5.0F, 0.9F, DarkStyle.WHITE);
		return y + HEADING;
	}

	private void row(GuiGraphicsExtractor graphics, Component name, Component value, int nameColor, int valueColor, int x, int right, int y) {
		float valueScale = DarkStyle.fit(this.font, value, (right - x) * 0.62F, SIZE);
		float valueWidth = this.font.width(value) * valueScale;
		float nameScale = DarkStyle.fit(this.font, name, right - x - valueWidth - 5.0F, SIZE);
		DarkStyle.write(graphics, this.font, name, x, y + 2.5F + (SIZE - nameScale) * 4.0F, nameScale, nameColor);
		DarkStyle.write(graphics, this.font, value, right - valueWidth, y + 2.5F + (SIZE - valueScale) * 4.0F, valueScale, valueColor);
		RoundBox.line(graphics, x, y + ROW - 0.5F, right - x, 0xFF35322F, 0xFF35322F);
	}

	private void use(GuiGraphicsExtractor graphics, Use use, int x, int y, int width) {
		boolean done = use.made() || use.line().isComplete();
		ItemStack pickaxe = use.recipe().pickaxe().stack();
		RoundBox.draw(graphics, x, y, width, CARD, 2.5F, 0.5F, done ? 0xFF3E8A33 : 0xFF45413D, done ? 0xFF16270F : 0xFF211F1D, done ? 0xFF0E1A0A : 0xFF131211);
		graphics.fakeItem(pickaxe, x + 5, y + (CARD - 16) / 2);
		int textX = x + 26;
		float room = width - 30.0F;
		Component name = RexStyle.styled(use.recipe().pickaxe().displayName());
		Component needs = RexStyle.translated("index.uses.needs", RexStyle.count(use.line().needed(), false), use.line().material().displayName());
		Component has = use.made() ? RexStyle.translated("smith.yours") : RexStyle.translated("index.uses.has", RexStyle.count(use.line().owned(), false), RexStyle.count(use.line().needed(), false));
		DarkStyle.write(graphics, this.font, name, textX, y + 3.5F, DarkStyle.fit(this.font, name, room, 0.9F), DarkStyle.WHITE);
		DarkStyle.write(graphics, this.font, needs, textX, y + 13.0F, DarkStyle.fit(this.font, needs, room, 0.75F), DarkStyle.TEXT);
		int hasX = done ? textX + 8 : textX;

		if (done) {
			DarkStyle.picture(graphics, DarkStyle.TICK, textX, y + 21.8F, 0.7F, DarkStyle.GREEN);
		}

		DarkStyle.write(graphics, this.font, has, hasX, y + 21.0F, DarkStyle.fit(this.font, has, room - 8.0F, 0.7F), done ? DarkStyle.GREEN : DarkStyle.MUTED);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, this.getMessage());

		for (Fact fact : this.facts) {
			output.add(NarratedElementType.USAGE, CommonComponents.joinForNarration(fact.name, fact.value));
		}

		for (Use use : this.uses) {
			output.add(NarratedElementType.HINT, CommonComponents.joinForNarration(use.recipe().pickaxe().displayName(), RexStyle.translated("index.uses.needs", RexStyle.count(use.line().needed(), false), use.line().material().displayName())));
		}
	}
}
