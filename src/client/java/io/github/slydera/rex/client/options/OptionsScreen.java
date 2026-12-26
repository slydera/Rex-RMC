package io.github.slydera.rex.client.options;

import java.util.Arrays;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.StyledButton;
import io.github.slydera.rex.mine.MinePayloads;
import io.github.slydera.rex.mine.MineWorld;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** {@code /rex settings}: what every player can turn on and off for themselves. It looks like the admin panel, but has only switches. */
public final class OptionsScreen extends Screen {
	private static final int TITLE_HEIGHT = 22;
	private static final int PAD = 6;
	private static final int SIDE_WIDTH = 64;
	private static final int BUTTON_WIDTH = 46;
	/** For two lines of text. */
	private static final int SURFACE_HEIGHT = 25;
	/** The scroll bar and the room next to it. */
	private static final int SCROLL_WIDTH = 8;
	private static final int RED = 0xFFFF5A5A;
	/** How long the question whether one is sure stays. */
	private static final long SURE_MILLIS = 3000;

	// Kept while the game runs, so that the screen opens the way it was left
	private static Option.Page page = Option.Page.GAMEPLAY;

	private int left;
	private int top;
	private int windowWidth;
	private int windowHeight;
	private long unsureUntil;
	/** Gets the next key that is pressed. */
	private @Nullable KeyMapping choosing;

	public OptionsScreen() {
		super(Component.translatable("gui.rex.options.title"));
	}

	private static List<Option> shown() {
		return Arrays.stream(Option.values()).filter(option -> option.page == page).toList();
	}

	@Override
	protected void init() {
		this.windowWidth = Mth.clamp(this.width - 16, 304, 400);
		this.windowHeight = Mth.clamp(this.height - 16, 200, 240);
		this.left = (this.width - this.windowWidth) / 2;
		this.top = (this.height - this.windowHeight) / 2;
		int bottom = this.top + this.windowHeight - PAD;
		int sideX = this.left + PAD;
		int contentY = this.top + TITLE_HEIGHT + PAD;

		for (Option.Page value : Option.Page.values()) {
			this.addRenderableWidget(new StyledButton(sideX, contentY + value.ordinal() * 19, SIDE_WIDTH, 17, () -> RexStyle.translated("options.page." + value.id), () -> {
				page = value;
				this.rebuildWidgets();
			}).selectedWhen(() -> page == value));
		}

		this.addRenderableWidget(new StyledButton(sideX, bottom - 14, SIDE_WIDTH, 14, () -> this.isUnsure() ? RexStyle.translated("panel.sure").withColor(RED) : RexStyle.translated("options.reset"), this::reset))
				.setTooltip(Tooltip.create(Component.translatable("gui.rex.options.reset.tooltip")));

		if (MineWorld.of(this.minecraft.level) != null && ClientPlayNetworking.canSend(MinePayloads.Surface.TYPE)) {
			this.addRenderableWidget(new StyledButton(sideX, bottom - 14 - 4 - SURFACE_HEIGHT, SIDE_WIDTH, SURFACE_HEIGHT, () -> RexStyle.translated("options.surface"), () -> {
				ClientPlayNetworking.send(new MinePayloads.Surface());
				this.onClose();
			}).wraps());
		}

		int listX = this.listX();
		int listRight = this.left + this.windowWidth - PAD;
		this.addRenderableWidget(new StyledButton(listRight - BUTTON_WIDTH, contentY, BUTTON_WIDTH, 14, () -> RexStyle.translated("options.all_off"), () -> PlayerOptions.choose(shown(), false)));
		this.addRenderableWidget(new StyledButton(listRight - BUTTON_WIDTH * 2 - 2, contentY, BUTTON_WIDTH, 14, () -> RexStyle.translated("options.all_on"), () -> PlayerOptions.choose(shown(), true)));

		int listY = contentY + 18;
		int listHeight = bottom - listY;
		// The bar only takes room where there is one
		boolean scrolls = shown().size() * OptionRow.HEIGHT > listHeight;
		LinearLayout rows = LinearLayout.vertical();
		shown().forEach(option -> rows.addChild(new OptionRow(this, option, listRight - listX - (scrolls ? SCROLL_WIDTH : 0))));
		rows.arrangeElements();
		ScrollableLayout list = new ScrollableLayout(this.minecraft, rows, listHeight, ScrollableLayout.ReserveStrategy.RIGHT);
		list.setScrollbarSpacing(SCROLL_WIDTH - 6);
		list.arrangeElements();
		list.setMaxHeight(listHeight);
		list.setPosition(listX, listY);
		list.visitWidgets(this::addRenderableWidget);
	}

	private int listX() {
		return this.left + PAD + SIDE_WIDTH + PAD;
	}

	private boolean isUnsure() {
		return Util.getMillis() < this.unsureUntil;
	}

	/** Only when it is clicked twice. */
	private void reset() {
		if (this.isUnsure()) {
			this.unsureUntil = 0L;
			PlayerOptions.reset();
		} else {
			this.unsureUntil = Util.getMillis() + SURE_MILLIS;
		}
	}

	void chooseKey(KeyMapping key) {
		this.choosing = key;
	}

	boolean isChoosing(KeyMapping key) {
		return this.choosing == key;
	}

	private void setKey(InputConstants.Key key) {
		this.choosing.setKey(key);
		this.choosing = null;
		KeyMapping.resetMapping();
		this.minecraft.options.save();
	}

	@Override
	protected void setInitialFocus() {
		// Nothing is lit up until the player uses the keyboard
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		int right = this.left + this.windowWidth;
		int listY = this.top + TITLE_HEIGHT + PAD + 18;
		RexStyle.box(graphics, this.left - 1, this.top - 1, this.windowWidth + 2, this.windowHeight + 2, 0xFF0B0714, 0xFF0B0714, 0xFF0B0714);
		RexStyle.box(graphics, this.left, this.top, this.windowWidth, this.windowHeight, RexStyle.VIOLET, RexStyle.PANEL_TOP, RexStyle.PANEL_BOTTOM);
		graphics.fillGradient(this.left + 1, this.top + 1, right - 1, this.top + TITLE_HEIGHT, 0xFF6A45C4, 0xFF43288A);
		graphics.fill(this.listX(), listY, right - PAD, this.top + this.windowHeight - PAD, 0xFF100C18);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int right = this.left + this.windowWidth - PAD;
		Component title = RexStyle.translated("options.header");
		RexStyle.outlined(graphics, this.font, title, this.left + 8, this.top + 7, RexStyle.WHITE);
		Component whose = RexStyle.fit(this.font, RexStyle.translated("options.only_you"), right - this.left - 24 - this.font.width(title));
		graphics.text(this.font, whose, right - this.font.width(whose), this.top + 7, 0xFFD9CFF2, false);
		graphics.text(this.font, RexStyle.translated("options.page." + page.id), this.listX() + 2, this.top + TITLE_HEIGHT + PAD + 3, RexStyle.WHITE, false);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (this.choosing == null) {
			return super.mouseClicked(event, doubleClick);
		}

		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			// Most likely they changed their mind, and this button is needed for mining
			this.choosing = null;
		} else {
			this.setKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));
		}

		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.choosing != null) {
			if (event.isEscape()) {
				this.choosing = null;
			} else {
				this.setKey(InputConstants.getKey(event));
			}

			return true;
		}

		if (OptionsKey.closes(event) || this.minecraft.options.keyInventory.matches(event)) {
			this.onClose();
			return true;
		}

		return super.keyPressed(event);
	}

	@Override
	public void tick() {
		if (!this.minecraft.player.isAlive() || this.minecraft.player.isRemoved()) {
			this.minecraft.gui.setScreen(null);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
