package io.github.slydera.rex.client.pickaxes;

import java.util.Arrays;
import java.util.List;

import io.github.slydera.rex.EquipPickaxe;
import io.github.slydera.rex.OwnedPickaxes;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.StyledButton;
import io.github.slydera.rex.settings.Pickaxe;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/** All pickaxes of the mod on the left, and next to them the chosen one in 3D with everything there is to know about it. Only unlocked ones can be chosen. */
public final class PickaxesScreen extends Screen {
	static final Identifier LOCK = RexMod.id("textures/gui/worlds/lock.png");
	private static final int LOCK_SIZE = 32;
	private static final int TITLE_HEIGHT = 22;
	private static final int PAD = 6;
	private static final int SCROLL_WIDTH = 8;
	private static final int EQUIP_HEIGHT = 20;
	private static final int EQUIP_GAP = 4;
	private static final int MIN_WIDTH = 304;
	private static final int MAX_WIDTH = 460;

	// Kept while the game runs, so that the screen opens the way it was left
	private static @Nullable Pickaxe chosen;

	private int left;
	private int top;
	private int windowWidth;
	private int windowHeight;
	/** Null while everything is locked. */
	private @Nullable Pickaxe selected;
	private List<Pickaxe> unlocked = List.of();
	private @Nullable PickaxeStage stage;
	private @Nullable StyledButton equip;
	/** Where the chosen pickaxe is, or why there is none. */
	private int pageX;
	private int pageY;
	private int pageHeight;
	/** What the button shows. */
	private EquipPickaxe.Answer answer;

	public PickaxesScreen() {
		super(Component.translatable("gui.rex.pickaxes.title"));
	}

	/** How many abilities the page of this pickaxe tells about. */
	public static int abilities(Pickaxe pickaxe) {
		return PickaxePage.of(pickaxe).powers().size();
	}

	private List<Pickaxe> findUnlocked() {
		return Arrays.stream(Pickaxe.values()).filter(pickaxe -> OwnedPickaxes.isUnlocked(this.minecraft.player, pickaxe)).toList();
	}

	/** What the player holds, or else what they looked at last, or have. */
	private @Nullable Pickaxe first() {
		Pickaxe held = Pickaxe.of(this.minecraft.player.getMainHandItem());

		if (this.isUnlocked(held)) {
			return held;
		}

		return this.isUnlocked(chosen) ? chosen : this.unlocked.isEmpty() ? null : this.unlocked.getFirst();
	}

	private boolean isUnlocked(@Nullable Pickaxe pickaxe) {
		return pickaxe != null && this.unlocked.contains(pickaxe);
	}

	@Override
	protected void init() {
		this.unlocked = this.findUnlocked();

		if (!this.isUnlocked(this.selected)) {
			this.selected = this.first();
		}

		this.windowWidth = Mth.clamp(this.width - 16, MIN_WIDTH, MAX_WIDTH);
		this.windowHeight = Mth.clamp(this.height - 16, 200, 300);
		this.left = (this.width - this.windowWidth) / 2;
		this.top = (this.height - this.windowHeight) / 2;
		int contentY = this.top + TITLE_HEIGHT + PAD;
		int contentHeight = this.windowHeight - TITLE_HEIGHT - PAD * 2;
		// What is left over goes to all three parts
		int spare = this.windowWidth - MIN_WIDTH;
		int listWidth = 78 + spare / 6;
		int stageWidth = 86 + spare / 3;
		int stageX = this.left + PAD + listWidth + PAD;
		int infoX = stageX + stageWidth + PAD;

		boolean scrolls = Pickaxe.values().length * (PickaxeRow.HEIGHT + 3) > contentHeight;
		LinearLayout rows = LinearLayout.vertical();

		for (Pickaxe pickaxe : Pickaxe.values()) {
			rows.addChild(new PickaxeRow(listWidth - (scrolls ? SCROLL_WIDTH : 0), PickaxePage.of(pickaxe), this.unlocked.contains(pickaxe), () -> this.selected == pickaxe, () -> this.select(pickaxe)));
		}

		rows.arrangeElements();
		ScrollableLayout list = new ScrollableLayout(this.minecraft, rows, contentHeight, ScrollableLayout.ReserveStrategy.RIGHT);
		list.setScrollbarSpacing(SCROLL_WIDTH - 6);
		list.arrangeElements();
		list.setMaxHeight(contentHeight);
		list.setPosition(this.left + PAD, contentY);
		list.visitWidgets(this::addRenderableWidget);

		this.pageX = stageX;
		this.pageY = contentY;
		this.pageHeight = contentHeight;

		if (this.selected == null) {
			return;
		}

		PickaxePage page = PickaxePage.of(this.selected);
		PickaxeStage before = this.stage;
		this.stage = this.addRenderableWidget(new PickaxeStage(this.font, stageX, contentY, stageWidth, contentHeight - EQUIP_HEIGHT - EQUIP_GAP, page));

		if (before != null && before.getMessage().equals(this.stage.getMessage())) {
			this.stage.continueFrom(before);
		}

		this.answer = EquipPickaxe.ask(this.minecraft.player, this.selected);
		this.equip = this.addRenderableWidget(new StyledButton(stageX, contentY + contentHeight - EQUIP_HEIGHT, stageWidth, EQUIP_HEIGHT, this::equipLabel, this::equip)
				.accent(ARGB.opaque(page.rgb())).prominent());
		this.showAnswer();

		this.addRenderableWidget(new PickaxeInfo(this.font, infoX, contentY, this.left + this.windowWidth - PAD - infoX, contentHeight, page));
	}

	private void select(Pickaxe pickaxe) {
		chosen = pickaxe;

		if (this.selected == pickaxe) {
			this.stage.arrive();
		} else {
			this.selected = pickaxe;
			this.rebuildWidgets();
		}
	}

	private Component equipLabel() {
		return RexStyle.translated("pickaxes.equip." + this.answer.id);
	}

	/** Only asks for it. The server decides, and the button changes once the pickaxe is there. */
	private void equip() {
		if (ClientPlayNetworking.canSend(EquipPickaxe.TYPE)) {
			ClientPlayNetworking.send(new EquipPickaxe(this.selected.id));
		}
	}

	private void showAnswer() {
		this.equip.active = this.answer == EquipPickaxe.Answer.YES;
		this.equip.setTooltip(Tooltip.create(Component.translatable("gui.rex.pickaxes.equip." + this.answer.id + ".about")));
	}

	private void updateAnswer() {
		if (this.selected == null) {
			return;
		}

		EquipPickaxe.Answer now = EquipPickaxe.ask(this.minecraft.player, this.selected);

		if (now != this.answer) {
			if (this.answer == EquipPickaxe.Answer.YES && now == EquipPickaxe.Answer.CARRIED) {
				this.stage.arrive();
			}

			this.answer = now;
			this.showAnswer();
		}
	}

	@Override
	protected void setInitialFocus() {
		// Nothing is lit up until the player uses the keyboard
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		RexStyle.box(graphics, this.left - 1, this.top - 1, this.windowWidth + 2, this.windowHeight + 2, 0xFF0B0714, 0xFF0B0714, 0xFF0B0714);
		RexStyle.box(graphics, this.left, this.top, this.windowWidth, this.windowHeight, RexStyle.VIOLET, RexStyle.PANEL_TOP, RexStyle.PANEL_BOTTOM);
		graphics.fillGradient(this.left + 1, this.top + 1, this.left + this.windowWidth - 1, this.top + TITLE_HEIGHT, 0xFF6A45C4, 0xFF43288A);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		RexStyle.outlined(graphics, this.font, RexStyle.translated("pickaxes.header"), this.left + 8, this.top + 7, RexStyle.WHITE);
		Component count = RexStyle.translated("pickaxes.count", this.unlocked.size(), Pickaxe.values().length);
		graphics.text(this.font, count, this.left + this.windowWidth - 8 - this.font.width(count), this.top + 7, 0xFFE4D8FF, false);

		if (this.selected == null) {
			this.nothing(graphics);
		}
	}

	/** Instead of a pickaxe, as long as all of them are locked. */
	private void nothing(GuiGraphicsExtractor graphics) {
		int width = this.left + this.windowWidth - PAD - this.pageX;
		int middle = this.pageX + width / 2;
		RexStyle.box(graphics, this.pageX, this.pageY, width, this.pageHeight, RexStyle.VIOLET, 0xFF0D0A16, 0xFF15101F);
		List<FormattedCharSequence> about = this.font.split(RexStyle.translated("pickaxes.none.about"), Math.min(width - 24, 190));
		int y = this.pageY + (this.pageHeight - LOCK_SIZE - 22 - about.size() * 11) / 2;
		graphics.blit(RenderPipelines.GUI_TEXTURED, LOCK, middle - LOCK_SIZE / 2, y, 0.0F, 0.0F, LOCK_SIZE, LOCK_SIZE, LOCK_SIZE, LOCK_SIZE);
		y += LOCK_SIZE + 8;
		Component title = RexStyle.translated("pickaxes.none");
		graphics.text(this.font, title, middle - this.font.width(title) / 2, y, RexStyle.WHITE, false);
		y += 14;

		for (FormattedCharSequence line : about) {
			graphics.text(this.font, line, middle - this.font.width(line) / 2, y, RexStyle.MUTED, false);
			y += 11;
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (PickaxesKey.KEY.matches(event) || this.minecraft.options.keyInventory.matches(event)) {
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

		this.updateAnswer();

		if (!this.findUnlocked().equals(this.unlocked)) {
			this.rebuildWidgets();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
