package io.github.slydera.rex.client.index;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.client.index.OreGrid.Section;
import io.github.slydera.rex.client.index.OreGrid.Tile;
import io.github.slydera.rex.client.ui.DarkButton;
import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.RoundBox;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/** Every ore of the mines with its rarity, chance and layer. A click on one opens its page, with the ore in 3D and all about it. */
public final class OreIndexScreen extends Screen {
	private static final int MIN_WIDTH = 304;
	private static final int MAX_WIDTH = 520;
	private static final int MAX_HEIGHT = 320;
	private static final int TITLE_HEIGHT = 21;
	private static final int PAD = 6;
	private static final int BUTTON_HEIGHT = 18;
	private static final int NAME_HEIGHT = 17;
	/** Of the light at the bottom while no ore is open. */
	private static final int SILVER = 0x9AA3B5;

	// Kept while the game runs, so that the screen opens the way it was left
	private static boolean byPlace;

	private SettingValues settings;
	private List<OreGuide> guides = List.of();
	/** What the arrows go through. */
	private List<OreGuide> order = List.of();
	private @Nullable OreGuide shown;
	private String query = "";
	private double scrolled;
	private int left;
	private int top;
	private int windowWidth;
	private int windowHeight;
	private @Nullable OreGrid grid;
	private @Nullable EditBox search;
	private @Nullable OreStage stage;
	private @Nullable OreInfo info;

	public OreIndexScreen() {
		super(Component.translatable("gui.rex.index.title"));
	}

	/** The id of the ore whose page is open, or null. */
	public @Nullable String shown() {
		return this.shown == null ? null : this.shown.ore().id();
	}

	/** The ids of the ores in the list, in its order. */
	public List<String> listed() {
		return this.order.stream().map(guide -> guide.ore().id()).toList();
	}

	/** Scrolls the list to this ore, and says where its middle is on the screen. For tests. */
	public int[] reveal(String ore) {
		return this.grid.reveal(ore);
	}

	@Override
	protected void init() {
		this.load();
		this.windowWidth = Mth.clamp(this.width - 16, MIN_WIDTH, MAX_WIDTH);
		this.windowHeight = Mth.clamp(this.height - 10, 200, MAX_HEIGHT);
		this.left = (this.width - this.windowWidth) / 2;
		this.top = (this.height - this.windowHeight) / 2;
		OreStage before = this.stage;
		this.grid = null;
		this.search = null;
		this.stage = null;
		this.info = null;

		if (this.shown == null) {
			this.addGrid();
		} else {
			this.addPage(this.shown, before);
		}
	}

	private void load() {
		if (this.settings != RexSettings.shown()) {
			this.settings = RexSettings.shown();
			this.guides = OreGuide.all(this.settings);
			this.order = this.order.stream().map(this::newer).toList();
			this.shown = this.shown == null ? null : this.newer(this.shown);
		}
	}

	private OreGuide newer(OreGuide guide) {
		return this.guides.stream().filter(any -> any.ore() == guide.ore()).findFirst().orElseThrow();
	}

	private void addGrid() {
		int right = this.left + this.windowWidth - PAD;
		int contentY = this.top + TITLE_HEIGHT + PAD;
		int groupWidth = 74;
		int searchWidth = Math.min(130, this.windowWidth / 3);
		this.grid = this.addRenderableWidget(new OreGrid(this.font, this.left + PAD, contentY, this.windowWidth - PAD * 2 + 2, this.top + this.windowHeight - PAD - contentY, this::open));
		this.search = this.addRenderableWidget(new EditBox(this.font, right - groupWidth - 5 - searchWidth + 5, this.top + 7, searchWidth - 9, 10, Component.translatable("gui.rex.index.search")));
		this.search.setBordered(false);
		this.search.setMaxLength(40);
		this.search.setHint(RexStyle.translated("index.search").withColor(DarkStyle.MUTED));
		this.search.setValue(this.query);
		this.search.setResponder(text -> {
			this.query = text;
			this.grid.setScrollAmount(0.0);
			this.refresh();
		});
		this.addRenderableWidget(new DarkButton(right - groupWidth, this.top + 4, groupWidth, 14, () -> RexStyle.translated(byPlace ? "index.by_layer" : "index.by_rarity"), () -> {
			byPlace = !byPlace;
			this.grid.setScrollAmount(0.0);
			this.refresh();
		}));
		this.refresh();
		this.grid.setScrollAmount(this.scrolled);
	}

	private void refresh() {
		String asked = this.query.strip().toLowerCase(Locale.ROOT);
		List<OreGuide> found = this.guides.stream().filter(guide -> guide.matches(asked)).sorted(Comparator.comparing(OreGuide::tier).thenComparingInt(guide -> guide.ore().rarity())).toList();
		List<Section> sections = byPlace ? this.places(found) : tiers(found);
		this.grid.show(sections.stream().filter(section -> !section.tiles().isEmpty()).toList());
		this.order = this.grid.order();
	}

	private static List<Section> tiers(List<OreGuide> guides) {
		List<Section> sections = new ArrayList<>();

		for (OreTier tier : OreTier.values()) {
			sections.add(new Section(RexStyle.styled(tier.displayName()), tier.rgb, guides.stream().filter(guide -> guide.tier() == tier).map(guide -> new Tile(guide, guide.chance(), guide.where())).toList()));
		}

		return sections;
	}

	/** Ores of several layers are in each of them. */
	private List<Section> places(List<OreGuide> guides) {
		List<Section> sections = new ArrayList<>();

		for (int i = 0; i < OreGuide.WORLD.layers(); i++) {
			int layer = i;
			sections.add(new Section(OreGuide.layerName(layer), OreGuide.WORLD.layerColor(layer),
					guides.stream().filter(guide -> guide.ore().layers().contains(layer)).map(guide -> new Tile(guide, guide.chance(), guide.tierName())).toList()));
		}

		for (Cave cave : Caves.ALL) {
			// Not what a cave only has because all layers have it, which would be everything once more
			sections.add(new Section(RexStyle.styled(cave.displayName()), cave.rgb(), guides.stream().filter(guide -> cave.ores().containsKey(guide.ore().id()))
					.sorted(Comparator.comparingInt(guide -> cave.ores().get(guide.ore().id())))
					.map(guide -> new Tile(guide, RexStyle.styled(Ores.chance(guide.ore(), cave.rarity(guide.ore(), OreGuide.WORLD), this.settings)), guide.tierName())).toList()));
		}

		return sections;
	}

	private void addPage(OreGuide guide, @Nullable OreStage before) {
		int x = this.left + PAD;
		int right = this.left + this.windowWidth - PAD;
		int contentY = this.top + TITLE_HEIGHT + PAD;
		int buttonsY = this.top + this.windowHeight - PAD - BUTTON_HEIGHT;
		int height = buttonsY - PAD - contentY;
		int stageWidth = (right - x) * 9 / 20;
		int infoX = x + stageWidth + PAD + 3;
		int accent = DarkStyle.readable(guide.tier().rgb);
		this.stage = this.addRenderableWidget(new OreStage(this.font, x, contentY, stageWidth, height, guide));

		if (before != null && before.getMessage().equals(this.stage.getMessage())) {
			this.stage.continueFrom(before);
		}

		this.info = this.addRenderableWidget(new OreInfo(this.font, this.minecraft.player, infoX, contentY + NAME_HEIGHT, right - infoX, height - NAME_HEIGHT, guide));
		this.addRenderableWidget(new DarkButton(x, buttonsY, stageWidth, BUTTON_HEIGHT, () -> RexStyle.translated("index.back"), () -> this.open(null)).accent(accent));
		int half = (right - infoX - 5) / 2;
		this.addRenderableWidget(new DarkButton(infoX, buttonsY, half, BUTTON_HEIGHT, () -> RexStyle.translated("index.previous"), () -> this.step(-1)).accent(accent));
		this.addRenderableWidget(new DarkButton(right - half, buttonsY, half, BUTTON_HEIGHT, () -> RexStyle.translated("index.next"), () -> this.step(1)).accent(accent));
	}

	/** @param guide null for the list of all ores */
	private void open(@Nullable OreGuide guide) {
		if (this.grid != null) {
			this.scrolled = this.grid.scrollAmount();
		}

		this.shown = guide;
		this.rebuildWidgets();
	}

	/** To another ore, in the order of the list. After the last one comes the first. */
	private void step(int by) {
		this.open(this.order.get(Math.floorMod(this.order.indexOf(this.shown) + by, this.order.size())));
	}

	@Override
	protected void setInitialFocus() {
		// Nothing, so that the key closes the screen instead of typing into the search
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		DarkStyle.window(graphics, this.left, this.top, this.windowWidth, this.windowHeight, DarkStyle.Light.of(this.shown == null ? SILVER : this.shown.tier().rgb));

		if (this.search != null) {
			RoundBox.draw(graphics, this.search.getX() - 5, this.top + 4, this.search.getWidth() + 9, 14, 3.0F, 0.5F, this.search.isFocused() ? DarkStyle.WHITE : 0xFF5C5752, 0xFF0C0C0C, 0xFF161514);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int right = this.left + this.windowWidth - PAD;
		Component header = RexStyle.translated("index.header");
		graphics.text(this.font, header, this.left + PAD + 1, this.top + 7, DarkStyle.WHITE, false);
		RoundBox.line(graphics, this.left + PAD, this.top + TITLE_HEIGHT, this.windowWidth - PAD * 2, DarkStyle.LINE, DarkStyle.LINE);

		if (this.shown == null) {
			if (this.order.isEmpty()) {
				DarkStyle.centered(graphics, this.font, RexStyle.translated("index.nothing"), this.left + this.windowWidth / 2.0F, this.top + this.windowHeight / 2.0F, 1.0F, DarkStyle.MUTED);
			}

			return;
		}

		Component place = RexStyle.translated("index.position", this.order.indexOf(this.shown) + 1, this.order.size());
		DarkStyle.write(graphics, this.font, place, right - 1 - this.font.width(place) * 0.8F, this.top + 7.8F, 0.8F, DarkStyle.MUTED);
		this.name(graphics, this.shown, this.info.getX(), right, this.stage.getY());
	}

	private void name(GuiGraphicsExtractor graphics, OreGuide guide, int x, int right, int y) {
		Component tier = guide.tierName();
		float tierWidth = this.font.width(tier) * 0.75F + 8.0F;
		float scale = DarkStyle.fit(this.font, guide.name(), right - x - tierWidth - 6.0F, 1.35F);
		DarkStyle.write(graphics, this.font, guide.name(), x, y + 1 + (1.35F - scale) * 4.0F, scale, DarkStyle.WHITE);
		int color = ARGB.opaque(guide.tier().rgb);
		RoundBox.draw(graphics, right - tierWidth, y + 1.0F, tierWidth, 11.0F, 2.5F, 0.5F, color, ARGB.srgbLerp(0.5F, color, 0xFF000000), ARGB.srgbLerp(0.75F, color, 0xFF000000));
		DarkStyle.write(graphics, this.font, tier, right - tierWidth + 4.0F, y + 3.5F, 0.75F, DarkStyle.WHITE);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		boolean typing = this.search != null && this.search.isFocused();

		if (this.shown != null && event.isEscape()) {
			this.open(null);
			return true;
		} else if (this.shown != null && (event.isLeft() || event.isRight())) {
			this.step(event.isLeft() ? -1 : 1);
			return true;
		} else if (!typing && (OreIndexKey.KEY.matches(event) || this.minecraft.options.keyInventory.matches(event))) {
			this.onClose();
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

		if (this.settings != RexSettings.shown()) {
			this.scrolled = this.grid == null ? this.scrolled : this.grid.scrollAmount();
			this.rebuildWidgets();
		}

		if (this.info != null) {
			this.info.update();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
