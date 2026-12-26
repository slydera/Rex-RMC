package io.github.slydera.rex.client.mine;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.StyledButton;
import io.github.slydera.rex.mine.MinePayloads;
import io.github.slydera.rex.mine.MinePayloads.WorldInfo;
import io.github.slydera.rex.mine.MineWorld;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/** The mine worlds as islands in a night sky, next to what there is to know about the chosen one. */
public final class WorldSelectScreen extends Screen {
	private static final Identifier ICON = RexMod.id("textures/gui/worlds/icon.png");
	private static final Identifier CLOUD = RexMod.id("textures/gui/worlds/cloud.png");
	private static final int TITLE_HEIGHT = 20;
	private static final int PAD = 6;
	private static final int PER_PAGE = 2;
	private static final int REFRESH_TICKS = 40;
	private static final int STARS = 90;

	/** What is behind the islands: x, y and width in parts of the panel, seconds to cross it, and alpha. */
	private static final float[][] CLOUDS = {{0.1F, 0.16F, 0.5F, 240, 0.16F}, {0.7F, 0.36F, 0.42F, 190, 0.13F}, {0.35F, 0.62F, 0.6F, 150, 0.2F}, {0.85F, 0.76F, 0.55F, 170, 0.18F}};

	private MinePayloads.Worlds worlds;
	private MineWorld selected;
	private int page;
	private int ticks;
	private int left;
	private int top;
	private int windowWidth;
	private int windowHeight;
	private int skyX;
	private int skyWidth;
	private int cardX;
	private int cardWidth;
	private int contentY;
	private int contentHeight;
	private int textBottom;

	public WorldSelectScreen(MinePayloads.Worlds worlds) {
		super(Component.translatable("gui.rex.worlds.title"));
		this.worlds = worlds;
		MineWorld current = this.current();
		this.selected = current != null ? current : MineWorld.values()[0];
		this.page = Math.max(0, known(worlds).indexOf(this.selected)) / PER_PAGE;
	}

	void update(MinePayloads.Worlds worlds) {
		boolean rebuild = !worlds.current().equals(this.worlds.current()) || !known(worlds).equals(known(this.worlds)) || !locked(worlds).equals(locked(this.worlds));
		this.worlds = worlds;

		if (rebuild) {
			this.rebuildWidgets();
		}
	}

	private static List<Boolean> locked(MinePayloads.Worlds worlds) {
		return worlds.worlds().stream().map(WorldInfo::locked).toList();
	}

	/** The worlds that both this game and the server have. */
	private static List<MineWorld> known(MinePayloads.Worlds worlds) {
		List<MineWorld> known = new ArrayList<>();

		for (WorldInfo info : worlds.worlds()) {
			MineWorld world = MineWorld.byId(info.world());

			if (world != null) {
				known.add(world);
			}
		}

		return known;
	}

	private @Nullable MineWorld current() {
		return MineWorld.byId(this.worlds.current());
	}

	private @Nullable WorldInfo info() {
		return this.worlds.worlds().stream().filter(info -> info.world().equals(this.selected.id)).findFirst().orElse(null);
	}

	/** Whether the player still has to go through a gate to it. Whoever is there already can stay. */
	private boolean isLocked(MineWorld world) {
		return world != this.current() && this.worlds.worlds().stream().anyMatch(info -> info.world().equals(world.id) && info.locked());
	}

	private boolean canJoin() {
		return this.info() != null && !this.isLocked(this.selected);
	}

	@Override
	protected void init() {
		this.windowWidth = Mth.clamp(this.width - 16, 304, 400);
		this.windowHeight = Mth.clamp(this.height - 16, 224, 268);
		this.left = (this.width - this.windowWidth) / 2;
		this.top = (this.height - this.windowHeight) / 2;
		this.contentY = this.top + TITLE_HEIGHT + PAD;
		this.contentHeight = this.windowHeight - TITLE_HEIGHT - PAD * 2;
		this.skyX = this.left + PAD;
		this.skyWidth = (this.windowWidth - PAD * 3) * 58 / 100;
		this.cardX = this.skyX + this.skyWidth + PAD;
		this.cardWidth = this.windowWidth - PAD * 3 - this.skyWidth;

		List<MineWorld> known = known(this.worlds);
		int pages = Math.max(1, Mth.positiveCeilDiv(known.size(), PER_PAGE));
		this.page = Math.min(this.page, pages - 1);
		int side = pages > 1 ? 16 : 2;
		List<MineWorld> shown = known.subList(this.page * PER_PAGE, Math.min(known.size(), (this.page + 1) * PER_PAGE));

		for (int i = 0; i < shown.size(); i++) {
			MineWorld world = shown.get(i);
			int width = (this.skyWidth - side * 2) / shown.size();
			this.addRenderableWidget(new FloatingIsland(this.font, this.skyX + side + i * width, this.contentY + 2, width, this.contentHeight - 8,
					world, () -> this.selected == world, () -> this.isLocked(world), () -> this.select(world), this::join));
		}

		if (pages > 1) {
			int arrowY = this.contentY + this.contentHeight / 2 - 12;
			this.addRenderableWidget(new StyledButton(this.skyX + 3, arrowY, 14, 24, () -> RexStyle.text("<"), () -> this.turnPage(-1))).active = this.page > 0;
			this.addRenderableWidget(new StyledButton(this.skyX + this.skyWidth - 17, arrowY, 14, 24, () -> RexStyle.text(">"), () -> this.turnPage(1))).active = this.page < pages - 1;
		}

		int buttonY = this.contentY + this.contentHeight - 4;

		if (this.current() != null) {
			buttonY -= 14;
			this.addRenderableWidget(new StyledButton(this.cardX + 4, buttonY, this.cardWidth - 8, 14, () -> RexStyle.translated("worlds.leave"),
					() -> this.travel(new MinePayloads.Leave()))).setTooltip(Tooltip.create(Component.translatable("gui.rex.worlds.leave.tooltip")));
			buttonY -= 3;
		}

		buttonY -= 22;
		this.addRenderableWidget(new StyledButton(this.cardX + 4, buttonY, this.cardWidth - 8, 22,
				() -> RexStyle.translated(this.current() == this.selected ? "worlds.respawn" : this.isLocked(this.selected) ? "worlds.locked" : "worlds.join"), this::join)
				.accent(ARGB.opaque(this.selected.rgb)).prominent()).active = this.canJoin();
		this.textBottom = buttonY - 3;
	}

	@Override
	protected void setInitialFocus() {
		// Nothing, so that no island looks as if the mouse was on it
	}

	private void select(MineWorld world) {
		if (this.selected != world) {
			this.selected = world;
			this.rebuildWidgets();
		}
	}

	private void turnPage(int by) {
		this.page += by;
		this.selected = known(this.worlds).get(this.page * PER_PAGE);
		this.rebuildWidgets();
	}

	private void join() {
		if (!this.canJoin()) {
			return;
		}

		this.travel(new MinePayloads.Join(this.selected.id));
	}

	private void travel(CustomPacketPayload request) {
		ClientPlayNetworking.send(request);
		this.onClose();
	}

	@Override
	public void tick() {
		if (!this.minecraft.player.isAlive() || this.minecraft.player.isRemoved()) {
			this.minecraft.gui.setScreen(null);
		} else if (++this.ticks % REFRESH_TICKS == 0) {
			ClientPlayNetworking.send(new MinePayloads.Refresh());
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		int right = this.left + this.windowWidth;
		RexStyle.box(graphics, this.left - 1, this.top - 1, this.windowWidth + 2, this.windowHeight + 2, 0xFF0B0714, 0xFF0B0714, 0xFF0B0714);
		RexStyle.box(graphics, this.left, this.top, this.windowWidth, this.windowHeight, RexStyle.VIOLET, RexStyle.PANEL_TOP, RexStyle.PANEL_BOTTOM);
		graphics.fillGradient(this.left + 1, this.top + 1, right - 1, this.top + TITLE_HEIGHT, 0xFF6A45C4, 0xFF43288A);
		this.sky(graphics);
		this.card(graphics);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		graphics.blit(RenderPipelines.GUI_TEXTURED, ICON, this.left + 5, this.top + 2, 0.0F, 0.0F, 16, 16, 16, 16);
		RexStyle.outlined(graphics, this.font, RexStyle.translated("worlds.header"), this.left + 25, this.top + 6, RexStyle.WHITE);
		Component players = RexStyle.translated("worlds.players", this.worlds.worlds().stream().mapToInt(WorldInfo::players).sum());
		graphics.text(this.font, players, this.left + this.windowWidth - 8 - this.font.width(players), this.top + 6, 0xFFE4D8FF, false);
	}

	/** A night sky from deep blue to violet, with twinkling stars and drifting clouds. */
	private void sky(GuiGraphicsExtractor graphics) {
		int bottom = this.contentY + this.contentHeight;
		int horizon = this.contentY + this.contentHeight * 3 / 5;
		RexStyle.box(graphics, this.skyX, this.contentY, this.skyWidth, this.contentHeight, RexStyle.VIOLET, 0xFF0A0E2C, 0xFF0A0E2C);
		graphics.fillGradient(this.skyX + 1, this.contentY + 1, this.skyX + this.skyWidth - 1, horizon, 0xFF0A0E2C, 0xFF2B1A5E);
		graphics.fillGradient(this.skyX + 1, horizon, this.skyX + this.skyWidth - 1, bottom - 1, 0xFF2B1A5E, 0xFF5A3192);
		graphics.enableScissor(this.skyX + 1, this.contentY + 1, this.skyX + this.skyWidth - 1, bottom - 1);

		// Always the same stars
		Random random = new Random(7);
		float seconds = Util.getMillis() % 86_400_000L / 1000.0F;

		for (int i = 0; i < STARS; i++) {
			float x = this.skyX + 2 + random.nextFloat() * (this.skyWidth - 4);
			float depth = random.nextFloat();
			float y = this.contentY + 2 + depth * depth * (this.contentHeight - 4);
			float twinkle = 0.65F + 0.35F * Mth.sin(seconds * (0.5F + random.nextFloat()) + i);
			float alpha = (1.0F - depth * 0.7F) * twinkle * (0.4F + 0.6F * random.nextFloat());
			float size = random.nextInt(6) == 0 ? 1.0F : 0.5F;
			graphics.pose().pushMatrix();
			graphics.pose().translate(x, y);
			graphics.pose().scale(size, size);
			graphics.fill(0, 0, 1, 1, ARGB.color(alpha, random.nextInt(4) == 0 ? 0xC9B6FF : 0xFFFFFF));
			graphics.pose().popMatrix();
		}

		for (float[] cloud : CLOUDS) {
			int width = (int) (cloud[2] * this.skyWidth);
			float way = this.skyWidth + width;
			float x = (cloud[0] * way + seconds / cloud[3] * way) % way - width;
			graphics.pose().pushMatrix();
			graphics.pose().translate(this.skyX + x, this.contentY + cloud[1] * this.contentHeight);
			graphics.blit(RenderPipelines.GUI_TEXTURED, CLOUD, 0, 0, 0.0F, 0.0F, width, width / 3, width, width / 3, ARGB.color(cloud[4], 0xD8C8FF));
			graphics.pose().popMatrix();
		}

		graphics.disableScissor();
	}

	/** What there is to know about the selected world. */
	private void card(GuiGraphicsExtractor graphics) {
		int accent = ARGB.opaque(this.selected.rgb);
		int x = this.cardX + 7;
		int width = this.cardWidth - 14;
		RexStyle.box(graphics, this.cardX, this.contentY, this.cardWidth, this.contentHeight, accent, RexStyle.CARD, 0xFF130F1D);
		RexStyle.ramp(graphics, this.cardX + 1, this.contentY + 1, this.cardWidth - 2, 30, this.selected.rgb, 0.75F);
		RexStyle.outlined(graphics, this.font, RexStyle.translated("worlds.number", this.selected.number), x, this.contentY + 6, RexStyle.WHITE);
		RexStyle.outlined(graphics, this.font, RexStyle.fit(this.font, RexStyle.styled(this.selected.displayName()), width), x, this.contentY + 18, RexStyle.WHITE);

		// From the bottom up, so that the description gets what is left
		WorldInfo info = this.info();
		List<FormattedCharSequence> names = info == null ? List.of() : this.font.split(this.names(info), width);
		int nameLines = Math.min(names.size(), this.contentHeight > 210 ? 2 : 1);
		int y = this.textBottom - 4 - nameLines * 10;
		int factsY = y - 26;

		for (int i = 0; i < nameLines; i++) {
			graphics.text(this.font, names.get(i), x, y + i * 10, RexStyle.MUTED, false);
		}

		graphics.fill(x, factsY - 4, x + width, factsY - 3, RexStyle.VIOLET);
		this.fact(graphics, "layers", this.selected.layers(), x, factsY + 1, width);
		this.fact(graphics, "here", info == null ? 0 : info.players(), x, factsY + 13, width);

		y = this.contentY + 37;

		for (FormattedCharSequence line : this.font.split(RexStyle.styled(Component.translatable(this.isLocked(this.selected) ? "gui.rex.worlds.locked.about" : "world.rex." + this.selected.id + ".description", this.selected.displayName())), width)) {
			if (y + 10 > factsY - 4) {
				break;
			}

			graphics.text(this.font, line, x, y, 0xFFD9CFF2, false);
			y += 10;
		}
	}

	private void fact(GuiGraphicsExtractor graphics, String key, int value, int x, int y, int width) {
		Component number = RexStyle.text(Integer.toString(value));
		graphics.text(this.font, RexStyle.translated("worlds." + key), x, y, RexStyle.MUTED, false);
		graphics.text(this.font, number, x + width - this.font.width(number), y, RexStyle.WHITE, false);
	}

	private Component names(WorldInfo info) {
		if (info.players() == 0 || info.names().isEmpty()) {
			return RexStyle.translated("worlds.nobody");
		}

		int most = this.contentHeight > 210 ? 3 : 1;
		List<String> names = info.names().subList(0, Math.min(info.names().size(), most));
		int more = info.players() - names.size();
		String listed = String.join(", ", names);
		return more > 0 ? RexStyle.translated("worlds.more", listed, more) : RexStyle.text(listed);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (super.keyPressed(event)) {
			return true;
		}

		if (this.minecraft.options.keyInventory.matches(event)) {
			this.onClose();
			return true;
		}

		if (event.isConfirmation() && this.canJoin()) {
			this.join();
			return true;
		}

		return false;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
