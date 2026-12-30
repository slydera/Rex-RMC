package io.github.slydera.rex.client.index;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import io.github.slydera.rex.client.ui.DarkScrollArea;
import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.RoundBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** The ores as tiles in the colour of their tier, below headings. The one below the pointer turns. */
final class OreGrid extends DarkScrollArea {
	private static final int TILE_HEIGHT = 70;
	private static final int MIN_TILE = 74;
	private static final int GAP = 4;
	private static final int HEADING = 15;
	/** Below the last row of a section. */
	private static final int SECTION_GAP = 5;
	private static final float BLOCK = 23.0F;
	private static final float YAW = 30.0F;
	private static final float PITCH = 24.0F;
	private static final float TURN_PER_SECOND = 110.0F;

	/** @param chance in the place that the heading names, @param detail what the heading doesn't say */
	record Tile(OreGuide guide, Component chance, Component detail) {
	}

	record Section(Component title, int rgb, List<Tile> tiles) {
	}

	/** Seen from the top left corner of everything. */
	private record Spot(Tile tile, int x, int y) {
	}

	private record Heading(Section section, int y) {
	}

	private final Font font;
	private final Consumer<OreGuide> open;
	private final List<Spot> spots = new ArrayList<>();
	private final List<Heading> headings = new ArrayList<>();
	/** How far tiles are turned from how they normally are, by their number. */
	private final Map<Integer, Float> turned = new HashMap<>();
	private int columns = 1;
	private int tileWidth;
	private int fullHeight;
	/** Chosen with the keyboard, or -1. */
	private int focus = -1;
	private int hovered = -1;
	private long lastFrame = Util.getMillis();

	OreGrid(Font font, int x, int y, int width, int height, Consumer<OreGuide> open) {
		super(x, y, width, height, Component.translatable("gui.rex.index.title"), TILE_HEIGHT / 2);
		this.font = font;
		this.open = open;
	}

	void show(List<Section> sections) {
		this.spots.clear();
		this.headings.clear();
		this.turned.clear();
		this.focus = -1;
		int room = this.width - BAR - 3;
		this.columns = Math.max(1, (room + GAP) / (MIN_TILE + GAP));
		this.tileWidth = (room + GAP) / this.columns - GAP;
		int y = 0;

		for (Section section : sections) {
			this.headings.add(new Heading(section, y));
			y += HEADING;

			for (int i = 0; i < section.tiles().size(); i++) {
				this.spots.add(new Spot(section.tiles().get(i), i % this.columns * (this.tileWidth + GAP), y + i / this.columns * (TILE_HEIGHT + GAP)));
			}

			y += Mth.positiveCeilDiv(section.tiles().size(), this.columns) * (TILE_HEIGHT + GAP) + SECTION_GAP;
		}

		this.fullHeight = Math.max(0, y - GAP - SECTION_GAP);
		this.refreshScrollAmount();
	}

	/** The ores in the order in which they are shown, each only once. */
	List<OreGuide> order() {
		return this.spots.stream().map(spot -> spot.tile.guide()).distinct().toList();
	}

	/** Scrolls to the first tile of this ore, and says where its middle is on the screen. */
	int[] reveal(String ore) {
		Spot spot = this.spots.stream().filter(any -> any.tile.guide().ore().id().equals(ore)).findFirst().orElseThrow();
		this.scrollTo(spot);
		return new int[] {this.getX() + spot.x + this.tileWidth / 2, this.getY() + spot.y - (int) this.scrollAmount() + TILE_HEIGHT / 2};
	}

	private void scrollTo(Spot spot) {
		this.setScrollAmount(Mth.clamp(this.scrollAmount(), spot.y + TILE_HEIGHT - this.height, Math.max(0, spot.y - HEADING)));
	}

	@Override
	protected int contentHeight() {
		return this.fullHeight;
	}

	private int spotAt(double x, double y) {
		if (!this.isMouseOver(x, y)) {
			return -1;
		}

		for (int i = 0; i < this.spots.size(); i++) {
			Spot spot = this.spots.get(i);
			double inX = x - this.getX() - spot.x;
			double inY = y - this.getY() - spot.y + (int) this.scrollAmount();

			if (inX >= 0 && inX < this.tileWidth && inY >= 0 && inY < TILE_HEIGHT) {
				return i;
			}
		}

		return -1;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		this.hovered = this.isHovered() ? this.spotAt(mouseX, mouseY) : -1;
		int lit = this.hovered >= 0 ? this.hovered : DarkStyle.isLit(this) ? this.focus : -1;
		this.turn(lit);
		graphics.enableScissor(this.getX(), this.getY(), this.getRight(), this.getBottom());
		int top = this.getY() - (int) this.scrollAmount();

		for (Heading heading : this.headings) {
			int y = top + heading.y;

			if (y + HEADING > this.getY() && y < this.getBottom()) {
				this.heading(graphics, heading.section, y);
			}
		}

		for (int i = 0; i < this.spots.size(); i++) {
			Spot spot = this.spots.get(i);
			int y = top + spot.y;

			if (y + TILE_HEIGHT > this.getY() && y < this.getBottom()) {
				this.tile(graphics, spot.tile, this.getX() + spot.x, y, i == lit, this.turned.getOrDefault(i, 0.0F));
			}
		}

		graphics.disableScissor();
		this.extractScrollbar(graphics, mouseX, mouseY);
	}

	/** Those that are no longer lit turn back. */
	private void turn(int lit) {
		long now = Util.getMillis();
		float seconds = Math.min(now - this.lastFrame, 200L) / 1000.0F;
		this.lastFrame = now;

		if (lit >= 0) {
			this.turned.merge(lit, TURN_PER_SECOND * seconds, (before, more) -> Mth.wrapDegrees(before + more));
		}

		this.turned.replaceAll((index, angle) -> index == lit ? angle : angle * (float) Math.exp(-7.0F * seconds));
		this.turned.entrySet().removeIf(entry -> entry.getKey() != lit && Math.abs(entry.getValue()) < 0.3F);
	}

	private void heading(GuiGraphicsExtractor graphics, Section section, int y) {
		int color = DarkStyle.readable(section.rgb());
		int right = this.getRight() - BAR - 3;
		Component count = RexStyle.translated(section.tiles().size() == 1 ? "index.ore" : "index.ores", section.tiles().size());
		float countX = right - this.font.width(count) * 0.7F;
		DarkStyle.write(graphics, this.font, section.title(), this.getX() + 1, y + 2, 1.0F, color);
		DarkStyle.write(graphics, this.font, count, countX, y + 3.6F, 0.7F, DarkStyle.MUTED);
		float lineX = this.getX() + this.font.width(section.title()) + 7.0F;
		RoundBox.line(graphics, lineX, y + 6.5F, countX - 6.0F - lineX, ARGB.color(0.7F, color), ARGB.color(0.1F, color));
	}

	private void tile(GuiGraphicsExtractor graphics, Tile tile, int x, int y, boolean lit, float turned) {
		int rgb = tile.guide().tier().rgb;
		int color = ARGB.opaque(rgb);

		if (lit) {
			RoundBox.glow(graphics, x, y, this.tileWidth, TILE_HEIGHT, 3.0F, 3.0F, rgb, 0.8F);
		}

		RoundBox.draw(graphics, x, y, this.tileWidth, TILE_HEIGHT, 3.0F, 0.5F, lit ? DarkStyle.WHITE : ARGB.srgbLerp(0.15F, color, 0xFF000000),
				ARGB.srgbLerp(lit ? 0.25F : 0.4F, color, 0xFF000000), ARGB.srgbLerp(lit ? 0.8F : 0.88F, color, 0xFF000000));
		tile.guide().picture().draw(graphics, x + 1, y + 1, this.tileWidth - 2, TILE_HEIGHT - 2, 12.0F, BLOCK, YAW + turned, PITCH);

		float middle = x + this.tileWidth / 2.0F;
		float room = this.tileWidth - 6.0F;
		this.line(graphics, tile.guide().name(), middle, y + 45.0F, room, 0.85F, DarkStyle.WHITE);
		this.line(graphics, tile.chance(), middle, y + 54.0F, room, 0.7F, 0xFFE9E5DF);
		this.line(graphics, tile.detail(), middle, y + 61.5F, room, 0.58F, 0xFFB9B3AB);
	}

	/** With a dark edge, as effects can shine behind it. */
	private void line(GuiGraphicsExtractor graphics, Component text, float middle, float y, float room, float size, int color) {
		float scale = DarkStyle.fit(this.font, text, room, size);
		RexStyle.small(graphics, this.font, text, middle - this.font.width(text) * scale / 2.0F, y + (size - scale) * 4.0F, scale, color);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		int index = this.updateScrolling(event) ? -1 : this.spotAt(event.x(), event.y());

		if (index >= 0) {
			this.choose(index);
		}
	}

	private void choose(int index) {
		playButtonClickSound(Minecraft.getInstance().getSoundManager());
		this.open.accept(this.spots.get(index).tile.guide());
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.spots.isEmpty()) {
			return false;
		}

		if (event.isSelection() && this.focus >= 0) {
			this.choose(this.focus);
			return true;
		}

		int step = event.isLeft() ? -1 : event.isRight() ? 1 : event.isUp() ? -this.columns : event.isDown() ? this.columns : 0;

		if (step == 0) {
			return false;
		}

		this.focus = this.focus < 0 ? 0 : Mth.clamp(this.focus + step, 0, this.spots.size() - 1);
		this.scrollTo(this.spots.get(this.focus));
		return true;
	}

	private @Nullable Tile current() {
		int index = this.hovered >= 0 ? this.hovered : this.focus;
		return index < 0 || index >= this.spots.size() ? null : this.spots.get(index).tile;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		Tile tile = this.current();
		output.add(NarratedElementType.TITLE, tile == null ? this.getMessage()
				: Component.translatable("gui.rex.index.narration", tile.guide().name(), tile.guide().tierName(), tile.chance(), tile.guide().where()));
	}
}
