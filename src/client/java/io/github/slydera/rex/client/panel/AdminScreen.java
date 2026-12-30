package io.github.slydera.rex.client.panel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.CaveShape;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.client.options.PlayerOptions;
import io.github.slydera.rex.client.panel.SettingList.ButtonRow;
import io.github.slydera.rex.client.panel.SettingList.CardRow;
import io.github.slydera.rex.client.panel.SettingList.Choice;
import io.github.slydera.rex.client.panel.SettingList.Fold;
import io.github.slydera.rex.client.panel.SettingList.Heading;
import io.github.slydera.rex.client.panel.SettingList.Row;
import io.github.slydera.rex.client.panel.SettingList.SettingRow;
import io.github.slydera.rex.client.pickaxes.PickaxesScreen;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.StyledButton;
import io.github.slydera.rex.gear.Gear;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.AdminPanel;
import io.github.slydera.rex.settings.PanelPayloads;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.Settings;
import io.github.slydera.rex.smith.WareRecipe;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The admin panel: every setting of the mod, for the operator alone, for another player or for everyone, and things to do right away. */
public final class AdminScreen extends Screen implements SettingList.Model {
	private enum Tab {
		ABILITIES, ORES, CAVES, MINE, TOOLS;

		private final String id = this.name().toLowerCase(Locale.ROOT);
	}

	private static final int TITLE_HEIGHT = 22;
	private static final int PAD = 6;
	private static final int SIDE_WIDTH = 64;
	/** The line that names the chosen pickaxe. */
	private static final int CHOSEN_HEIGHT = 22;
	private static final int RED = 0xFFFF5A5A;
	private static final int EVERYONE = 0xFFFFCB4D;
	private static final int PLAIN = 0x6A45C4;
	/** How long the question whether one is sure stays. */
	private static final long SURE_MILLIS = 3000;

	// Kept while the game runs, so that the panel opens the way it was left
	private static Tab tab = Tab.ABILITIES;
	/** The only section of a pickaxe that shows its settings, so that the names of all of them fit on the screen. */
	private static String open = "";
	private static int caveType;
	private static int caveSize;

	/** Whose abilities show. Null as long as none is chosen, which is so each time that the panel opens. */
	private @Nullable Pickaxe pickaxe;
	private StyledButton back;
	private Optional<UUID> target;
	private List<PanelPayloads.Person> players;
	private Map<String, Double> everyone;
	private Map<String, Double> personal;
	private final Map<Tab, Double> scrolls = new EnumMap<>(Tab.class);
	private int left;
	private int top;
	private int windowWidth;
	private int windowHeight;
	private SettingList list;
	private EditBox search;
	/** What was clicked once and waits for a second click. */
	private String unsure = "";
	private long unsureUntil;

	public AdminScreen(PanelPayloads.State state) {
		super(Component.translatable("gui.rex.panel.title"));
		this.take(state);
	}

	private void take(PanelPayloads.State state) {
		this.target = state.target();
		this.players = state.players();
		this.everyone = new HashMap<>(state.everyone());
		this.personal = new HashMap<>(state.personal());
	}

	void update(PanelPayloads.State state) {
		boolean rebuild = !state.players().equals(this.players) || !state.target().equals(this.target);
		this.take(state);

		if (rebuild) {
			this.rebuildWidgets();
		}
	}

	private UUID self() {
		return this.minecraft.player.getUUID();
	}

	/** Somebody other than the operator, if that is who the settings are for. */
	private PanelPayloads.@Nullable Person other() {
		return this.target.filter(id -> !id.equals(this.self())).flatMap(id -> this.players.stream().filter(person -> person.id().equals(id)).findFirst()).orElse(null);
	}

	@Override
	protected void init() {
		String query = this.search == null ? "" : this.search.getValue();
		double scroll = this.list == null ? this.scrolls.getOrDefault(tab, 0.0) : this.list.scroll();

		this.windowWidth = Mth.clamp(this.width - 16, 304, 450);
		this.windowHeight = Mth.clamp(this.height - 16, 224, 300);
		this.left = (this.width - this.windowWidth) / 2;
		this.top = (this.height - this.windowHeight) / 2;
		int right = this.left + this.windowWidth;
		int bottom = this.top + this.windowHeight - PAD;
		int contentY = this.top + TITLE_HEIGHT + PAD;
		this.scopeButtons(right - PAD);

		int sideX = this.left + PAD;

		for (Tab value : Tab.values()) {
			this.addRenderableWidget(new StyledButton(sideX, contentY + value.ordinal() * 19, SIDE_WIDTH, 17, () -> RexStyle.translated("panel.tab." + value.id), () -> this.show(value, null))
					.selectedWhen(() -> tab == value && this.search.getValue().isBlank()));
		}

		StyledButton resetPage = this.addRenderableWidget(new StyledButton(sideX, bottom - 31, SIDE_WIDTH, 14,
				() -> this.sureLabel("reset_page"), () -> this.ask("reset_page", () -> this.reset(this.pickaxe == null ? tab.id : this.pickaxe.place()))));
		resetPage.setTooltip(Tooltip.create(Component.translatable("gui.rex.panel.reset_page.tooltip")));
		resetPage.active = tab != Tab.TOOLS;
		this.addRenderableWidget(new StyledButton(sideX, bottom - 14, SIDE_WIDTH, 14,
				() -> this.sureLabel("reset_all"), () -> this.ask("reset_all", () -> this.reset("")))).setTooltip(Tooltip.create(Component.translatable("gui.rex.panel.reset_all.tooltip")));

		int listX = sideX + SIDE_WIDTH + PAD;
		int listWidth = right - PAD - listX;
		this.search = this.addRenderableWidget(new EditBox(this.font, listX + 5, contentY + 3, this.searchWidth(listWidth) - 9, 10, Component.translatable("gui.rex.panel.search")));
		this.search.setBordered(false);
		this.search.setMaxLength(40);
		this.search.setHint(RexStyle.translated("panel.search").withColor(RexStyle.MUTED));
		this.search.addFormatter((text, offset) -> RexStyle.text(text).getVisualOrderText());
		this.search.setValue(query);
		this.search.setResponder(text -> {
			this.arrange();
			this.list.setScroll(0.0);
		});
		this.back = this.addRenderableWidget(new StyledButton(listX, contentY + 19, 74, 17, () -> RexStyle.translated("panel.back"), () -> this.show(Tab.ABILITIES, null)));
		this.list = this.addRenderableWidget(new SettingList(this.font, listX, contentY + 18, listWidth, bottom - contentY - 18, this));
		this.arrange();
		this.list.setScroll(scroll);
	}

	/** The settings of a pickaxe have a line above them with its name and the way back. */
	private boolean showsPickaxe() {
		return this.pickaxe != null && this.search.getValue().isBlank();
	}

	private void arrange() {
		int top = this.top + TITLE_HEIGHT + PAD + 18 + (this.showsPickaxe() ? CHOSEN_HEIGHT : 0);
		this.back.visible = this.showsPickaxe();
		this.list.setY(top);
		this.list.setHeight(this.top + this.windowHeight - PAD - top);
		this.list.setRows(this.rows());
	}

	private int searchWidth(int listWidth) {
		return Math.min(130, listWidth / 2);
	}

	/** In the title bar, from the right: another player if there is one, everyone, only me. */
	private void scopeButtons(int right) {
		int y = this.top + 4;
		List<PanelPayloads.Person> others = this.players.stream().filter(person -> !person.id().equals(this.self())).toList();
		int x = right;

		if (!others.isEmpty()) {
			PanelPayloads.Person shown = this.other() == null ? others.getFirst() : this.other();
			x -= 76;
			this.addRenderableWidget(new StyledButton(x, y, 76, 14, () -> RexStyle.text(shown.name()), () -> {
				// Once more goes on to the next one
				int next = this.other() == null ? 0 : (others.indexOf(this.other()) + 1) % others.size();
				this.view(Optional.of(others.get(next).id()));
			}).selectedWhen(() -> this.other() != null)).setTooltip(Tooltip.create(Component.translatable("gui.rex.panel.scope.player.tooltip")));
			x -= 2;
		}

		x -= 54;
		this.addRenderableWidget(new StyledButton(x, y, 54, 14, () -> RexStyle.translated("panel.scope.everyone"), () -> this.view(Optional.empty()))
				.selectedWhen(this.target::isEmpty)).setTooltip(Tooltip.create(Component.translatable("gui.rex.panel.scope.everyone.tooltip")));
		x -= 48;
		this.addRenderableWidget(new StyledButton(x, y, 46, 14, () -> RexStyle.translated("panel.scope.me"), () -> this.view(Optional.of(this.self())))
				.selectedWhen(this::isForMe)).setTooltip(Tooltip.create(Component.translatable("gui.rex.panel.scope.me.tooltip")));
	}

	@Override
	protected void setInitialFocus() {
		// Nothing, so that the inventory key closes the panel instead of typing into the search
	}

	private void view(Optional<UUID> whose) {
		this.list.commit();
		ClientPlayNetworking.send(new PanelPayloads.View(whose));
	}

	private void show(Tab value, @Nullable Pickaxe chosen) {
		this.list.commit();
		this.scrolls.put(tab, this.pickaxe == null ? this.list.scroll() : 0.0);
		tab = value;
		this.pickaxe = chosen;
		this.list = null;
		this.search.setResponder(text -> {
		});
		this.search.setValue("");
		this.rebuildWidgets();
	}

	private Component sureLabel(String what) {
		return this.unsure.equals(what) && Util.getMillis() < this.unsureUntil ? RexStyle.translated("panel.sure").withColor(RED) : RexStyle.translated("panel." + what);
	}

	/** Does it only when it is clicked twice. */
	private void ask(String what, Runnable action) {
		if (this.unsure.equals(what) && Util.getMillis() < this.unsureUntil) {
			this.unsure = "";
			action.run();
		} else {
			this.unsure = what;
			this.unsureUntil = Util.getMillis() + SURE_MILLIS;
		}
	}

	private boolean isForMe() {
		return this.target.filter(this.self()::equals).isPresent();
	}

	private void reset(String page) {
		if (this.isForMe()) {
			// The place of a pickaxe begins with the page that it is on
			PlayerOptions.forget(setting -> page.isEmpty() || page.startsWith(setting.page.id));
		}

		ClientPlayNetworking.send(new PanelPayloads.Reset(this.target, page));
	}

	private void act(String action, String detail, boolean close) {
		ClientPlayNetworking.send(new PanelPayloads.Act(this.target, action, detail));

		if (close) {
			this.onClose();
		}
	}

	/** What to list: the open page, or whatever matches the search on all of them. */
	private List<Row> rows() {
		String query = this.search.getValue().strip().toLowerCase(Locale.ROOT);

		if (query.isEmpty() && tab == Tab.TOOLS) {
			return this.tools();
		}

		List<Row> rows = new ArrayList<>();
		String section = "";

		if (query.isEmpty() && this.pickaxe != null) {
			this.pickaxe.sections.forEach(id -> this.addFolded(rows, id));
			return rows;
		}

		if (query.isEmpty() && tab == Tab.ABILITIES) {
			rows.add(heading("choose_pickaxe"));

			for (Pickaxe choice : Pickaxe.values()) {
				rows.add(new CardRow(choice.stack(), RexStyle.styled(choice.displayName()), abilityCount(PickaxesScreen.abilities(choice)),
						() -> this.countChanged(setting -> Pickaxe.of(setting) == choice), () -> this.show(Tab.ABILITIES, choice)));
			}
		}

		for (Setting setting : Settings.ALL) {
			Component heading = sectionName(setting);

			if (query.isEmpty() ? !setting.page.id.equals(tab.id) || Pickaxe.of(setting) != null : !matches(setting, heading, query)) {
				continue;
			}

			if (!section.equals(setting.page.id + setting.section)) {
				section = setting.page.id + setting.section;
				Pickaxe owner = Pickaxe.of(setting);
				Component text = owner == null ? heading : RexStyle.translated("panel.section.of_pickaxe", heading, upperCase(owner.displayName()));
				rows.add(new Heading(text, tier(setting) == null ? PLAIN : tier(setting).rgb, null));
			}

			rows.add(new SettingRow(setting, RexStyle.styled(setting.name()), icon(setting)));

			if (setting == Settings.DESTRUCTION) {
				// Whoever breaks the island may want it back
				rows.add(new ButtonRow(List.of(this.sureButton(AdminPanel.RESTORE_ISLAND))));
			}
		}

		return rows;
	}

	/** Below a heading that opens it, unless the pickaxe has nothing else to show. */
	private void addFolded(List<Row> rows, String section) {
		List<Setting> settings = Settings.ALL.stream().filter(setting -> Pickaxe.of(setting) == this.pickaxe && setting.section.equals(section)).toList();
		boolean isOnly = this.pickaxe.sections.size() == 1;
		boolean isOpen = isOnly || open.equals(section);
		rows.add(new Heading(RexStyle.translated("panel.section." + section), PLAIN, isOnly ? null : new Fold(isOpen, () -> this.countChanged(settings::contains), () -> {
			open = isOpen ? "" : section;
			this.arrange();
			this.list.reveal(this.pickaxe.sections.indexOf(section));
		})));

		if (isOpen) {
			settings.forEach(setting -> rows.add(new SettingRow(setting, RexStyle.styled(setting.name()), ItemStack.EMPTY)));
		}
	}

	/** Every word has to be in the name of the page, the section or the setting. */
	private static boolean matches(Setting setting, Component heading, String query) {
		Pickaxe pickaxe = Pickaxe.of(setting);
		String text = String.join(" ", pickaxe == null ? "" : pickaxe.displayName().getString(), Component.translatable("gui.rex.panel.tab." + setting.page.id).getString(), heading.getString(), setting.name().getString()).toLowerCase(Locale.ROOT);
		return Arrays.stream(query.split("\\s+")).allMatch(text::contains);
	}

	private static String upperCase(Component text) {
		return text.getString().toUpperCase(Locale.ROOT);
	}

	private int countChanged(Predicate<Setting> which) {
		return (int) Settings.ALL.stream().filter(which).filter(this::isChanged).count();
	}

	private static Component sectionName(Setting setting) {
		OreTier tier = tier(setting);
		return tier == null ? RexStyle.translated("panel.section." + setting.section) : RexStyle.translated("panel.section.tier", upperCase(tier.displayName()));
	}

	/** Of an ore, or of all ores of a tier. */
	private static @Nullable OreTier tier(Setting setting) {
		for (OreTier tier : OreTier.values()) {
			if (setting.section.equals("tier." + tier.id)) {
				return tier;
			}
		}

		return null;
	}

	private static @Nullable Ore ore(Setting setting) {
		return setting.id.startsWith("ore.") ? Ores.byId(setting.id.substring(4)) : null;
	}

	private static Component abilityCount(int count) {
		return count == 1 ? RexStyle.translated("panel.ability") : RexStyle.translated("panel.abilities", count);
	}

	private static ItemStack icon(Setting setting) {
		Ore ore = ore(setting);
		return ore == null ? ItemStack.EMPTY : new ItemStack(ore.block());
	}

	private List<Row> tools() {
		List<Row> rows = new ArrayList<>();

		for (Pickaxe owner : Pickaxe.values()) {
			rows.add(new Heading(RexStyle.text(upperCase(owner.displayName())), PLAIN, null));
			List<Choice> abilities = owner.abilities.stream().map(this::abilityButton).toList();

			for (int i = 0; i < abilities.size(); i += 3) {
				rows.add(new ButtonRow(abilities.subList(i, Math.min(i + 3, abilities.size()))));
			}

			if (owner.charges) {
				rows.add(new ButtonRow(List.of(
						button("charge", () -> this.act(AdminPanel.CHARGE, "", false)),
						button("chaotize", () -> this.act(AdminPanel.CHAOTIZE, "", true)))));
			}

			// One that nobody can earn yet is only in the creative inventory
			if (owner.earnable) {
				rows.add(new ButtonRow(List.of(button("pickaxe", () -> this.act(AdminPanel.PICKAXE, owner.id, false)))));
			}

			if (WareRecipe.of(owner) != null) {
				rows.add(new ButtonRow(List.of(button("materials", () -> this.act(AdminPanel.MATERIALS, owner.id, false)))));
			}
		}

		for (Gear gear : Gear.values()) {
			rows.add(new Heading(RexStyle.text(upperCase(gear.displayName())), PLAIN, null));
			rows.add(new ButtonRow(List.of(
					button("gear", () -> this.act(AdminPanel.PICKAXE, gear.id, false)),
					button("gear_materials", () -> this.act(AdminPanel.MATERIALS, gear.id, false)))));
		}

		rows.add(heading("tools_cave"));
		rows.add(new ButtonRow(List.of(
				new Choice(() -> Component.translatable("gui.rex.panel.tool.cave_type", cave() == null ? Component.translatable("gui.rex.panel.tool.cave_type.normal") : cave().displayName()),
						Component.translatable("gui.rex.panel.tool.cave_type.about"), () -> caveType = (caveType + 1) % (Caves.ALL.size() + 1)),
				new Choice(() -> Component.translatable("gui.rex.panel.tool.cave_size", Component.translatable("gui.rex.panel.size." + size())),
						Component.translatable("gui.rex.panel.tool.cave_size.about"), () -> caveSize = (caveSize + 1) % (CaveShape.Size.values().length + 1)))));
		rows.add(new ButtonRow(List.of(button("cave", () -> this.act(AdminPanel.CAVE, (cave() == null ? "" : cave().id()) + "/" + size(), true)))));

		for (MineWorld world : MineWorld.values()) {
			rows.add(new Heading(RexStyle.translated("panel.section.tools_world", world.number), PLAIN, null));
			rows.add(new ButtonRow(List.of(
					button("knot", () -> this.act(AdminPanel.KNOT, world.id, false)),
					button("unlock", () -> this.act(AdminPanel.UNLOCK, world.id, false)),
					button("lock", () -> this.act(AdminPanel.LOCK, world.id, false)))));
		}

		rows.add(heading("tools_mine"));
		rows.add(new ButtonRow(List.of(this.sureButton(AdminPanel.RESET_MINE), this.sureButton(AdminPanel.RESTORE_ISLAND))));
		return rows;
	}

	/** Has to be clicked twice, and closes the panel. */
	private Choice sureButton(String action) {
		String label = "tool." + action;
		return new Choice(() -> this.sureLabel(label), Component.translatable("gui.rex.panel." + label + ".about"), () -> this.ask(label, () -> this.act(action, "", true)));
	}

	private static Heading heading(String section) {
		return new Heading(RexStyle.translated("panel.section." + section), PLAIN, null);
	}

	private static Choice button(String id, Runnable action) {
		return new Choice(() -> Component.translatable("gui.rex.panel.tool." + id), Component.translatable("gui.rex.panel.tool." + id + ".about"), action);
	}

	private Choice abilityButton(String id) {
		Component name = Component.translatable("ability.rex." + id);
		return new Choice(() -> name, Component.translatable("gui.rex.panel.tool.ability.about", name), () -> this.act(AdminPanel.ABILITY, id, true));
	}

	/** Null for a normal one. */
	private static @Nullable Cave cave() {
		return caveType == 0 ? null : Caves.ALL.get(caveType - 1);
	}

	private static String size() {
		return caveSize == 0 ? AdminPanel.RANDOM_SIZE : CaveShape.Size.values()[caveSize - 1].id;
	}

	@Override
	public double value(Setting setting) {
		Double own = this.changes(setting).get(setting.id);
		return own == null ? this.usual(setting) : own;
	}

	@Override
	public double usual(Setting setting) {
		return this.isForEveryone(setting) ? setting.normal : this.everyone.getOrDefault(setting.id, setting.normal);
	}

	@Override
	public boolean isChanged(Setting setting) {
		return this.changes(setting).containsKey(setting.id);
	}

	/** What exists only once is for everyone, whoever is being looked at. */
	private boolean isForEveryone(Setting setting) {
		return !setting.personal || this.target.isEmpty();
	}

	private Map<String, Double> changes(Setting setting) {
		return this.isForEveryone(setting) ? this.everyone : this.personal;
	}

	@Override
	public void change(Setting setting, @Nullable Double value) {
		// Right away, so that nothing jumps back until the server answers
		if (value == null) {
			this.changes(setting).remove(setting.id);
		} else {
			this.changes(setting).put(setting.id, value);
		}

		if (this.isForMe()) {
			PlayerOptions.forget(setting::equals);
		}

		ClientPlayNetworking.send(new PanelPayloads.Change(this.target, setting.id, Optional.ofNullable(value)));
	}

	@Override
	public void take(Setting setting) {
		Ore ore = ore(setting);

		if (ore != null) {
			this.act(AdminPanel.ORE, ore.id(), false);
		}
	}

	@Override
	public List<Component> about(Setting setting) {
		List<Component> lines = new ArrayList<>();
		lines.add(setting.name());
		String key = ore(setting) != null ? "setting.rex.ore.about" : setting.id.startsWith("tier.") ? "setting.rex.tier.about"
				: setting.id.startsWith("cave.") ? "setting.rex.cave.about" : "setting.rex." + setting.id + ".about";
		lines.add(Component.translatable(key).withColor(RexStyle.MUTED));

		if (!setting.personal) {
			lines.add(Component.translatable("gui.rex.panel.everyone_only.about").withColor(EVERYONE));
		}

		if (setting.kind != Setting.Kind.SWITCH) {
			lines.add(Component.translatable("gui.rex.panel.range", setting.format(setting.min), setting.format(setting.max)).withColor(RexStyle.MUTED));
		}

		return lines;
	}

	@Override
	public void tick() {
		if (!this.minecraft.player.isAlive() || this.minecraft.player.isRemoved()) {
			this.minecraft.gui.setScreen(null);
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		int right = this.left + this.windowWidth;
		RexStyle.box(graphics, this.left - 1, this.top - 1, this.windowWidth + 2, this.windowHeight + 2, 0xFF0B0714, 0xFF0B0714, 0xFF0B0714);
		RexStyle.box(graphics, this.left, this.top, this.windowWidth, this.windowHeight, RexStyle.VIOLET, RexStyle.PANEL_TOP, RexStyle.PANEL_BOTTOM);
		graphics.fillGradient(this.left + 1, this.top + 1, right - 1, this.top + TITLE_HEIGHT, 0xFF6A45C4, 0xFF43288A);
		RexStyle.box(graphics, this.list.getX(), this.search.getY() - 3, this.searchWidth(this.list.getWidth()), 14,
				this.search.isFocused() ? RexStyle.VIOLET_BRIGHT : RexStyle.VIOLET, 0xFF100C18, 0xFF100C18);
		graphics.fill(this.list.getX(), this.list.getY(), this.list.getRight(), this.list.getBottom(), 0xFF100C18);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		this.icon(graphics, this.left + 7, this.top + 6);
		RexStyle.outlined(graphics, this.font, RexStyle.translated("panel.header"), this.left + 24, this.top + 7, RexStyle.WHITE);

		int x = this.list.getX() + this.searchWidth(this.list.getWidth()) + 6;
		int width = this.list.getRight() - x;
		Component whose = this.target.isEmpty() ? RexStyle.translated("panel.for.everyone") : this.other() == null ? RexStyle.translated("panel.for.me") : RexStyle.translated("panel.for.player", this.other().name());
		Component text = RexStyle.fit(this.font, whose, width);
		graphics.text(this.font, text, this.list.getRight() - this.font.width(text), this.search.getY(), this.target.isEmpty() ? EVERYONE : RexStyle.MUTED, false);

		if (this.showsPickaxe()) {
			int nameX = this.back.getRight() + 6;
			graphics.item(this.pickaxe.stack(), nameX, this.back.getY());
			Component name = RexStyle.fit(this.font, RexStyle.styled(this.pickaxe.displayName()), this.list.getRight() - nameX - 20);
			RexStyle.outlined(graphics, this.font, name, nameX + 20, this.back.getY() + 5, RexStyle.WHITE);
		}

		if (this.list.isEmpty()) {
			Component nothing = RexStyle.translated("panel.no_match");
			graphics.text(this.font, nothing, this.list.getX() + (this.list.getWidth() - this.font.width(nothing)) / 2, this.list.getY() + 30, RexStyle.MUTED, false);
		}
	}

	/** Three sliders. */
	private void icon(GuiGraphicsExtractor graphics, int x, int y) {
		int[] knobs = {7, 2, 5};

		for (int i = 0; i < knobs.length; i++) {
			graphics.fill(x, y + 1 + i * 4, x + 12, y + 2 + i * 4, 0xFFE4D8FF);
			graphics.fill(x + knobs[i], y + i * 4, x + knobs[i] + 3, y + 3 + i * 4, RexStyle.WHITE);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			// After a click on a button the keys work as before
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

		if (!this.list.isTyping() && this.minecraft.options.keyInventory.matches(event)) {
			this.onClose();
			return true;
		}

		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		this.list.commit();
		super.onClose();
	}

	@Override
	public void removed() {
		if (ClientPlayNetworking.canSend(PanelPayloads.Close.TYPE)) {
			ClientPlayNetworking.send(new PanelPayloads.Close());
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
