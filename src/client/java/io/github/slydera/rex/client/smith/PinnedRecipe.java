package io.github.slydera.rex.client.smith;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.ChaotizeKey;
import io.github.slydera.rex.client.ChargeCircle;
import io.github.slydera.rex.client.mine.MineHud;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.client.ui.RoundBox;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.smith.Smith;
import io.github.slydera.rex.smith.Ware;
import io.github.slydera.rex.smith.WareRecipe;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffectInstance;
import org.jspecify.annotations.Nullable;

/** The list at the right of the screen of what a pinned recipe still needs, as REx has it, with a page for each layer of the mine. */
public final class PinnedRecipe {
	/** Both can also be changed in the settings, next to {@link Option#PINNED_RECIPE}. */
	public static final KeyMapping PREVIOUS = new KeyMapping("key.rex.recipe_previous", InputConstants.Type.KEYBOARD, InputConstants.KEY_LEFT, ChaotizeKey.CATEGORY);
	public static final KeyMapping NEXT = new KeyMapping("key.rex.recipe_next", InputConstants.Type.KEYBOARD, InputConstants.KEY_RIGHT, ChaotizeKey.CATEGORY);

	/** Everything below is in the pixels of the panel itself, which is drawn smaller where the grid of the screen is coarse. */
	private static final int MIN_WIDTH = 122;
	private static final int PAD = 4;
	private static final int TITLE_HEIGHT = 18;
	private static final int GAP = 3;
	private static final int LINE = 10;
	private static final int BUTTON_HEIGHT = 15;
	private static final int TEXT_X = 5;
	private static final int KEY_SIZE = 9;
	private static final int LAYER_HEIGHT = 12;

	/** From the edge of the screen. */
	private static final int MARGIN = 4;
	/** Pixels of the window for each of the panel, if there is room. */
	private static final float WANTED_PIXELS = 2.7F;
	private static final float MIN_SCALE = 0.5F;
	/** The hotbar with everything next to and above it. */
	private static final int HOTBAR_WIDTH = 240;
	private static final int HOTBAR_HEIGHT = 74;
	private static final int INVENTORY_WIDTH = 176;

	private static final int GREY = 0xFFB5B1BD;
	private static final int GREEN = 0xFF63D949;
	private static final int BACK_TOP = 0xE6131216;
	private static final int BACK_BOTTOM = 0xE61A1033;
	private static final long GAIN_MILLIS = 700;
	private static final long DONE_MILLIS = 2200;
	private static final long TURN_MILLIS = 350;

	/** @param layer see {@link LayerPages} */
	private record Page(WareRecipe recipe, int layer) {
	}

	/** What stands in the panel. */
	private record Row(Component text, boolean done, WareRecipe.Material material) {
		String key() {
			return this.material.id();
		}
	}

	/** @param scale of the panel, @param rows how many materials there is room for, or 0 for only the title */
	private record Place(int x, int y, int width, int height, float scale, int rows) {
	}

	private static List<WareRecipe> recipes = List.of();
	private static List<Page> pages = List.of();
	private static @Nullable Page page;
	/** Of the longest page. All are that high, so that the buttons stay where they are. */
	private static int mostRows;
	/** Where the player is, or -1 for the surface and other worlds. */
	private static int layer = -1;
	private static long turnedAt;
	private static boolean previousWasDown;
	private static boolean nextWasDown;
	/** Of the recipe that the page is from. */
	private static @Nullable RecipeProgress progress;
	private static List<Row> allRows = List.of();
	/** Those on the page. */
	private static List<Row> rows = List.of();
	/** When a line has last changed, and when it was completed. */
	private static final Map<String, Long> GAINED = new HashMap<>();
	private static final Map<String, Long> DONE = new HashMap<>();
	private static @Nullable Place place;
	/** Where it is on the way to its place. */
	private static float shownY;
	private static float shownScale;
	private static long lastFrame;
	private static long lastShown;

	private PinnedRecipe() {
	}

	static void init() {
		KeyMappingHelper.registerKeyMapping(PREVIOUS);
		KeyMappingHelper.registerKeyMapping(NEXT);
		ClientTickEvents.END_CLIENT_TICK.register(PinnedRecipe::tick);
		HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, RexMod.id("pinned_recipe"), PinnedRecipe::extract);
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof ChatScreen || screen instanceof InventoryScreen) {
				ScreenMouseEvents.allowMouseClick(screen).register((clicked, event) -> !click(client, event));
			}

			if (screen instanceof InventoryScreen) {
				// Over the shade that is behind the inventory, as one can click it
				ScreenEvents.afterBackground(screen).register((shown, graphics, mouseX, mouseY, a) -> draw(client, graphics));
			}
		});
	}

	/** For tests: where it is on the screen, or null while it is not. */
	public static @Nullable ScreenRectangle bounds() {
		return place == null ? null : new ScreenRectangle(place.x, place.y, place.width, place.height);
	}

	/** For tests: the materials on the page. */
	public static List<String> shown() {
		return rows.stream().map(Row::key).toList();
	}

	private static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		int by = (clicks(NEXT) && !nextWasDown ? 1 : 0) - (clicks(PREVIOUS) && !previousWasDown ? 1 : 0);
		nextWasDown = NEXT.isDown();
		previousWasDown = PREVIOUS.isDown();

		if (player == null) {
			recipes = List.of();
			pages = List.of();
			page = null;
			layer = -1;
			progress = null;
			place = null;
			return;
		}

		Smith.State state = Smith.state(player);
		findPages(state);
		follow(player);

		if (by != 0 && place != null && pages.size() > 1) {
			turn(by);
			look().play(SoundEvents.BOOK_PAGE_TURN, 1.2F, 0.6F);
		}

		update(player, state);
	}

	/** A held key keeps clicking, so one has to ask as well whether it was down before. */
	private static boolean clicks(KeyMapping key) {
		boolean clicks = false;

		while (key.consumeClick()) {
			clicks = true;
		}

		return clicks;
	}

	private static void update(LocalPlayer player, Smith.State state) {
		if (page == null) {
			progress = null;
			allRows = List.of();
			rows = List.of();
			return;
		}

		RecipeProgress before = progress;
		progress = RecipeProgress.of(player, page.recipe);

		if (before != null && before.recipe() == progress.recipe() && !before.lines().equals(progress.lines())) {
			compare(before, progress, state);
		}

		allRows = write(progress, state);
		rows = allRows.stream().filter(row -> LayerPages.isOn(page.layer, row.material)).toList();
	}

	private static void findPages(Smith.State state) {
		List<WareRecipe> now = state.pinned().stream().map(Ware::byId).filter(Objects::nonNull).map(WareRecipe::of).filter(Objects::nonNull).toList();
		List<Page> found = new ArrayList<>();
		mostRows = 0;

		for (WareRecipe recipe : now) {
			List<WareRecipe.Material> materials = recipe.materials().stream().filter(material -> state.shows(recipe, material)).toList();

			for (int one : LayerPages.of(materials)) {
				found.add(new Page(recipe, one));
				mostRows = Math.max(mostRows, (int) materials.stream().filter(material -> LayerPages.isOn(one, material)).count());
			}
		}

		WareRecipe added = now.stream().filter(recipe -> !recipes.contains(recipe)).reduce((first, last) -> last).orElse(null);
		recipes = now;
		pages = found;

		if (added != null) {
			page = first(added);
		} else if (!pages.contains(page)) {
			page = page == null || first(page.recipe) == null ? pages.stream().findFirst().orElse(null) : first(page.recipe);
		}
	}

	/** The page of the layer where the player is, or else the first one of this recipe. Null if it has none. */
	private static @Nullable Page first(WareRecipe recipe) {
		Page here = new Page(recipe, layer);
		return pages.contains(here) ? here : pages.stream().filter(one -> one.recipe == recipe).findFirst().orElse(null);
	}

	/** Turns to the page of a layer when the player gets there. */
	private static void follow(LocalPlayer player) {
		MineWorld world = MineWorld.of(player.level());
		int y = player.getBlockY();
		int now = world == null || y >= world.blueprint().layerTop() ? -1 : world.blueprint().layer(y);

		if (now != layer) {
			layer = now;

			if (page != null && now >= 0 && pages.contains(new Page(page.recipe, now)) && page.layer != now) {
				page = new Page(page.recipe, now);
				turnedAt = Util.getMillis();
			}
		}
	}

	/** @param by how many pages */
	private static void turn(int by) {
		if (pages.size() > 1) {
			page = pages.get(Math.floorMod(pages.indexOf(page) + by, pages.size()));
			turnedAt = Util.getMillis();
		}
	}

	/** Remembers which lines have to light up. */
	private static void compare(RecipeProgress before, RecipeProgress now, Smith.State state) {
		long time = Util.getMillis();
		boolean completed = false;

		for (int i = 0; i < now.lines().size(); i++) {
			RecipeProgress.Line line = now.lines().get(i);

			if (line.owned() > before.lines().get(i).owned() && state.shows(now.recipe(), line.material())) {
				GAINED.put(line.material().id(), time);

				if (line.isComplete() && !before.lines().get(i).isComplete()) {
					DONE.put(line.material().id(), time);
					completed = true;
				}
			}
		}

		if (completed && Option.PINNED_RECIPE.isOn() && !SmithTalk.isRunning()) {
			if (now.isComplete()) {
				look().play(SoundEvents.PLAYER_LEVELUP, 0.9F, 0.35F);
			} else {
				look().play(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4F, 0.5F);
			}
		}
	}

	private static List<Row> write(RecipeProgress progress, Smith.State state) {
		List<Row> list = new ArrayList<>();

		for (RecipeProgress.Line line : progress.lines()) {
			if (state.shows(progress.recipe(), line.material())) {
				String count = RexStyle.count(line.owned(), true) + "/" + RexStyle.count(line.needed(), false) + " ";
				list.add(new Row(RexStyle.text(count).append(line.material().displayName()), line.isComplete(), line.material()));
			}
		}

		return list;
	}

	/** Of the shop that the pinned recipe is from. */
	private static ShopLook look() {
		return page == null ? ShopLook.SMITH : ShopLook.of(page.recipe.ware().shop());
	}

	private static boolean isComplete() {
		return progress != null && progress.isComplete();
	}

	private static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft client = Minecraft.getInstance();
		Screen screen = client.gui.screen();

		if (!(screen instanceof InventoryScreen)) {
			if (screen == null || screen instanceof ChatScreen) {
				draw(client, graphics);
			} else {
				place = null;
			}
		}
	}

	private static void draw(Minecraft client, GuiGraphicsExtractor graphics) {
		place = null;

		if (client.player == null || client.player.isSpectator() || progress == null || rows.isEmpty() || !Option.PINNED_RECIPE.isOn() || SmithTalk.isRunning()
				|| client.gui.hud.isHidden() || client.debugEntries.isOverlayVisible()) {
			return;
		}

		Place target = find(client, graphics.guiWidth(), graphics.guiHeight());

		if (target == null) {
			return;
		}

		long now = Util.getMillis();
		float step = now - lastShown > 300L ? 1.0F : 1.0F - (float) Math.exp(-Math.min(now - lastFrame, 250L) / 70.0F);
		lastFrame = now;
		lastShown = now;
		shownY += (target.y - shownY) * step;
		shownScale += (target.scale - shownScale) * step;
		place = target;

		graphics.nextStratum();
		graphics.pose().pushMatrix();
		graphics.pose().translate(graphics.guiWidth() - MARGIN - target.width * shownScale / target.scale, shownY);
		graphics.pose().scale(shownScale, shownScale);
		panel(graphics, client, Math.round(target.width / target.scale), target.rows, now);
		graphics.pose().popMatrix();
	}

	/** Of the panel itself. */
	private static int width(Font font) {
		int widest = Math.max(MIN_WIDTH - PAD * 2, font.width(RexStyle.styled(progress.recipe().ware().displayName())) + 12 + (pages.size() > 1 ? 24 : 0));

		for (Row row : allRows) {
			widest = Math.max(widest, Math.round(font.width(row.text) * 0.9F) + TEXT_X * 2 + 10);
		}

		return isComplete() ? Math.max(widest, Math.round(font.width(look().text("pinned.return")) * 0.85F) + TEXT_X * 2 + 2) + PAD * 2 : widest + PAD * 2;
	}

	private static int bodyHeight(int lines) {
		return LINE + 5 + LAYER_HEIGHT + 2 + lines * LINE + (lines < mostRows ? LINE : 0) + 3 + (isComplete() ? LINE + 3 : 0);
	}

	private static int height(int lines) {
		if (lines == 0) {
			return PAD * 2 + TITLE_HEIGHT;
		}

		return PAD * 2 + TITLE_HEIGHT + GAP + bodyHeight(lines) + (pages.size() > 1 ? GAP + BUTTON_HEIGHT : 0);
	}

	/** The highest place at the right edge where nothing else is. If all are too small, the panel gets smaller, then shorter, and at last only the title is left. */
	private static @Nullable Place find(Minecraft client, int guiWidth, int guiHeight) {
		int width = width(client.font);
		float wanted = Mth.clamp(WANTED_PIXELS / client.getWindow().getGuiScale(), MIN_SCALE, 1.0F);

		for (float scale = wanted; scale > MIN_SCALE - 0.01F; scale -= 0.04F) {
			Place found = find(client, guiWidth, guiHeight, width, scale, mostRows);

			if (found != null) {
				return found;
			}
		}

		for (int lines = mostRows - 1; lines >= 0; lines--) {
			Place found = find(client, guiWidth, guiHeight, width, Math.max(MIN_SCALE, wanted * 0.8F), lines);

			if (found != null) {
				return found;
			}
		}

		return null;
	}

	private static @Nullable Place find(Minecraft client, int guiWidth, int guiHeight, int ownWidth, float scale, int lines) {
		int width = Mth.ceil(ownWidth * scale);
		int height = Mth.ceil(height(lines) * scale);
		int x = guiWidth - MARGIN - width;

		// Not over the crosshair, and not over the inventory
		if (x < guiWidth / 2 + (client.gui.screen() instanceof InventoryScreen ? INVENTORY_WIDTH / 2 + 2 : 12)) {
			return null;
		}

		List<ScreenRectangle> taken = taken(client, guiWidth, guiHeight).stream().filter(other -> other.right() > x - 2).toList();
		int y = MARGIN;

		while (y + height <= guiHeight - MARGIN) {
			int from = y;
			int next = taken.stream().filter(other -> other.top() < from + height + 2 && other.bottom() > from - 2).mapToInt(ScreenRectangle::bottom).max().orElse(-1);

			if (next < 0) {
				return new Place(x, y, width, height, scale, lines);
			}

			y = next + 3;
		}

		return null;
	}

	/** Everything else that can be at the right. */
	private static List<ScreenRectangle> taken(Minecraft client, int guiWidth, int guiHeight) {
		List<ScreenRectangle> list = new ArrayList<>();
		int good = 0;
		int bad = 0;

		for (MobEffectInstance effect : client.player.getActiveEffects()) {
			if (effect.showIcon()) {
				if (effect.getEffect().value().isBeneficial()) {
					good++;
				} else {
					bad++;
				}
			}
		}

		if (client.gui.screen() instanceof InventoryScreen screen && screen.showsActiveEffects()) {
			// There they are next to the inventory, with their names
			if (good + bad > 0) {
				list.add(new ScreenRectangle(0, 0, guiWidth, guiHeight));
			}
		} else {
			if (good > 0) {
				list.add(new ScreenRectangle(guiWidth - 25 * good, 1, 25 * good, 24));
			}

			if (bad > 0) {
				list.add(new ScreenRectangle(guiWidth - 25 * bad, 27, 25 * bad, 24));
			}
		}

		int middle = guiWidth / 2;
		// The mine's panel or boss bars
		list.add(new ScreenRectangle(middle - 92, 0, 184, MineHud.bottom(client)));
		list.add(new ScreenRectangle(middle - HOTBAR_WIDTH / 2, guiHeight - HOTBAR_HEIGHT, HOTBAR_WIDTH, HOTBAR_HEIGHT));

		if (ChargeCircle.bounds() != null) {
			list.add(ChargeCircle.bounds());
		}

		ScreenRectangle sidebar = ChargeCircle.sidebar(client, guiWidth, guiHeight);

		if (sidebar != null) {
			list.add(sidebar);
		}

		return list;
	}

	private static void panel(GuiGraphicsExtractor graphics, Minecraft client, int width, int lines, long now) {
		Font font = client.font;
		boolean complete = isComplete();
		float pulse = 0.5F + 0.5F * Mth.sin(now % 1800L / 1800.0F * Mth.TWO_PI);
		int border = complete ? ARGB.srgbLerp(0.45F + 0.35F * pulse, RexStyle.VIOLET, GREEN) : RexStyle.VIOLET;

		if (complete) {
			RoundBox.glow(graphics, 0, 0, width, height(lines), 5.0F, 4.0F, GREEN, 0.25F + 0.25F * pulse);
		}

		RoundBox.draw(graphics, 0, 0, width, height(lines), 5.0F, 0.8F, border, BACK_TOP, BACK_BOTTOM);
		int x = PAD;
		int y = PAD;
		int inner = width - PAD * 2;
		RoundBox.draw(graphics, x, y, inner, TITLE_HEIGHT, 3.5F, 0.8F, border, 0xFF171619, 0xFF1C1236);
		Component name = RexStyle.styled(progress.recipe().ware().displayName());

		if (complete) {
			// Light behind the letters
			RexStyle.ramp(graphics, x + 1, y + 1, inner - 2, TITLE_HEIGHT - 2, GREEN & 0xFFFFFF, 0.2F + 0.3F * pulse);
		}

		RexStyle.outlined(graphics, font, name, x + 6, y + 5, complete ? ARGB.srgbLerp(pulse * 0.6F, 0xFFD9FFD0, GREEN) : RexStyle.WHITE);

		if (pages.size() > 1 || lines == 0) {
			Component number = RexStyle.text(lines == 0 ? progress.done() + "/" + progress.lines().size() : pages.indexOf(page) + 1 + "/" + pages.size());
			RexStyle.small(graphics, font, number, x + inner - 6 - font.width(number) * 0.9F, y + 5.5F, 0.9F, RexStyle.WHITE);
		}

		if (lines == 0) {
			return;
		}

		y += TITLE_HEIGHT + GAP;
		RoundBox.draw(graphics, x, y, inner, bodyHeight(lines), 3.5F, 0.8F, border, 0xFF131216, 0xFF1B1036);
		body(graphics, client, x, y + 4, inner, lines, now, pulse);

		if (pages.size() > 1) {
			int buttonY = y + bodyHeight(lines) + GAP;
			int half = (inner - GAP) / 2;
			button(graphics, font, "pinned.previous", x, buttonY, half, PREVIOUS, true);
			button(graphics, font, "pinned.next", x + inner - half, buttonY, half, NEXT, false);
		}
	}

	private static void body(GuiGraphicsExtractor graphics, Minecraft client, int x, int y, int width, int lines, long now, float pulse) {
		Font font = client.font;
		RexStyle.small(graphics, font, look().text("pinned.materials"), x + TEXT_X, y + 1, 0.85F, 0xFFD5CFE2);

		if (!SmithMenus.KEY.isUnbound()) {
			key(graphics, font, SmithMenus.KEY, x + width - TEXT_X + 1, y);
		}

		y += LINE + 2;
		layer(graphics, font, x, y, width, left(turnedAt, now, TURN_MILLIS));
		y += LAYER_HEIGHT + 1;

		for (Row row : shown(lines)) {
			row(graphics, font, row, x, y, width, now);
			y += LINE;
		}

		if (lines < rows.size()) {
			RexStyle.small(graphics, font, look().text("pinned.more", rows.size() - lines), x + TEXT_X + 8, y + 1, 0.85F, RexStyle.MUTED);
			y += LINE;
		}

		if (isComplete()) {
			graphics.fill(x + TEXT_X, y + 2, x + width - TEXT_X, y + 3, ARGB.color(0.5F, GREEN));
			Component text = look().text("pinned.return");
			RexStyle.small(graphics, font, text, x + TEXT_X, y + 5, DarkStyle.fit(font, text, width - TEXT_X * 2, 0.85F), ARGB.srgbLerp(pulse, look().tone(0xFFFFC27A), RexStyle.WHITE));
		}
	}

	/** The name of the page, in the colour of the layer. */
	private static void layer(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, float light) {
		int rgb = LayerPages.rgb(page.layer);
		int color = ARGB.opaque(rgb);
		graphics.fill(x + 2, y, x + width - 2, y + LAYER_HEIGHT - 1, ARGB.color(0.12F + 0.25F * light, rgb));
		RexStyle.ramp(graphics, x + 2, y, width - 4, LAYER_HEIGHT - 1, rgb, 0.45F + 0.4F * light);
		graphics.fill(x + 2, y, x + 4, y + LAYER_HEIGHT - 1, color);
		RexStyle.small(graphics, font, LayerPages.name(page.layer), x + TEXT_X + 2, y + 1.8F, 0.95F, ARGB.srgbLerp(0.55F + 0.45F * light, color, RexStyle.WHITE));

		if (rows.stream().allMatch(Row::done)) {
			DarkStyle.picture(graphics, DarkStyle.TICK, x + width - TEXT_X - 8, y + 2.6F, 0.95F, GREEN);
		}
	}

	/** Those that are still missing first, if there isn't room for all. */
	private static List<Row> shown(int lines) {
		if (lines >= rows.size()) {
			return rows;
		}

		List<Row> kept = new ArrayList<>(rows);

		for (int i = kept.size() - 1; i >= 0 && kept.size() > lines; i--) {
			if (kept.get(i).done) {
				kept.remove(i);
			}
		}

		return kept.subList(0, Math.min(lines, kept.size()));
	}

	private static void row(GuiGraphicsExtractor graphics, Font font, Row row, int x, int y, int width, long now) {
		float gained = left(GAINED.get(row.key()), now, GAIN_MILLIS);
		float done = left(DONE.get(row.key()), now, DONE_MILLIS);
		float light = Math.max(gained * 0.6F, done);

		if (row.done) {
			RexStyle.ramp(graphics, x + 2, y, width - 4, LINE - 1, GREEN & 0xFFFFFF, 0.32F);
		}

		if (light > 0.01F) {
			RexStyle.ramp(graphics, x + 2, y, width - 4, LINE - 1, 0xA8FF90, 0.75F * light);
			RoundBox.draw(graphics, x + 2, y - 0.5F, width - 4, LINE, 2.0F, 0.6F, ARGB.color(light, 0xB6FFA2), 0, 0);
		}

		if (row.done) {
			DarkStyle.picture(graphics, DarkStyle.TICK, x + TEXT_X, y + 1.8F, 0.85F, ARGB.srgbLerp(Math.min(1.0F, light), GREEN, RexStyle.WHITE));
		} else {
			graphics.fill(x + TEXT_X + 2, y + 4, x + TEXT_X + 4, y + 6, GREY);
		}

		int color = ARGB.srgbLerp(Math.min(1.0F, light), row.done ? GREEN : GREY, 0xFFE6FFDC);
		RexStyle.small(graphics, font, row.text, x + TEXT_X + 9, y + 1, 0.9F, color);
	}

	/** How much is left of a light that goes out, from 1 to 0. */
	private static float left(@Nullable Long since, long now, long millis) {
		return since == null ? 0.0F : Mth.clamp(1.0F - (float) (now - since) / millis, 0.0F, 1.0F);
	}

	private static float keyWidth(Font font, KeyMapping key) {
		return Math.max(KEY_SIZE, font.width(RexStyle.key(key)) * 0.75F + 5.0F);
	}

	/** What to press for it. */
	private static void key(GuiGraphicsExtractor graphics, Font font, KeyMapping key, float right, float y) {
		Component name = RexStyle.key(key);
		float nameWidth = font.width(name) * 0.75F;
		float width = keyWidth(font, key);
		RoundBox.draw(graphics, right - width, y, width, KEY_SIZE, 2.0F, 0.6F, RexStyle.VIOLET_BRIGHT, 0xFF33254F, 0xFF241C36);
		RexStyle.small(graphics, font, name, right - width + (width - nameWidth) / 2.0F, y + 1.7F, 0.75F, RexStyle.WHITE);
	}

	/** @param before whether the key is on the left of the text */
	private static void button(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int width, KeyMapping key, boolean before) {
		RoundBox.draw(graphics, x, y, width, BUTTON_HEIGHT, 3.5F, 0.8F, RexStyle.VIOLET, 0xFF171619, 0xFF1C1236);
		Component label = look().text(text);
		float keyWidth = key.isUnbound() ? 0.0F : keyWidth(font, key) + 4.0F;
		float scale = DarkStyle.fit(font, label, width - 6 - keyWidth, 0.9F);
		float from = x + (width - font.width(label) * scale - keyWidth) / 2.0F;
		RexStyle.small(graphics, font, label, before ? from + keyWidth : from, y + 4, scale, RexStyle.WHITE);

		if (keyWidth > 0.0F) {
			key(graphics, font, key, before ? from + keyWidth - 4.0F : from + font.width(label) * scale + keyWidth, y + (BUTTON_HEIGHT - KEY_SIZE) / 2.0F);
		}
	}

	/** The buttons below the panel, while there is a mouse pointer. */
	private static boolean click(Minecraft client, MouseButtonEvent event) {
		if (place == null || place.rows == 0 || pages.size() < 2 || client.player == null || event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return false;
		}

		float x = (float) (event.x() - place.x) / place.scale;
		float y = (float) (event.y() - place.y) / place.scale;
		float width = place.width / place.scale;
		float bottom = height(place.rows) - PAD;

		if (x < PAD || x > width - PAD || y < bottom - BUTTON_HEIGHT || y > bottom) {
			return false;
		}

		turn(x < width / 2.0F ? -1 : 1);
		update(client.player, Smith.state(client.player));
		client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
		return true;
	}
}
