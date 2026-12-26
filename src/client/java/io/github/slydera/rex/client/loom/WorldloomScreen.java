package io.github.slydera.rex.client.loom;

import java.util.ArrayList;
import java.util.List;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.backpack.ClientBackpack;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.loom.Loom;
import io.github.slydera.rex.loom.Worldknot;
import io.github.slydera.rex.loom.WorldloomMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Looks like any other screen of the game, except that light runs from each finished thread to the heart of the knot. */
public final class WorldloomScreen extends AbstractContainerScreen<WorldloomMenu> {
	private static final Identifier BACKGROUND = RexMod.id("textures/gui/loom/worldloom.png");
	private static final int HEART_X = WorldloomMenu.PLACES[Worldknot.HEART][0] + 8;
	private static final int HEART_Y = WorldloomMenu.PLACES[Worldknot.HEART][1] + 8;
	private static final int GHOST = 0xA08B8B8B;
	private static final int LACKING = 0xFFFF6B6B;
	/** Of ticks, to fill a groove with light. */
	private static final float FLOW_TICKS = 8.0F;
	private static final float POP_TICKS = 6.0F;

	private final Worldknot knot;
	private final List<List<Item>> choices;
	/** How far the light of each thread has come, from 0 to 1, now and a tick ago. */
	private final float[] flow = new float[Worldknot.THREADS];
	private final float[] oldFlow = new float[Worldknot.THREADS];
	private boolean wasComplete;
	private int ticksComplete;

	public WorldloomScreen(WorldloomMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, 176, 212);
		this.knot = menu.knot;
		this.choices = this.knot.threads.stream().map(Worldknot.Thread::choices).toList();
	}

	@Override
	protected void init() {
		super.init();
		this.addRenderableWidget(Button.builder(Component.translatable("gui.rex.worldloom.fill"),
						button -> this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, WorldloomMenu.FILL))
				.bounds(this.leftPos + 117, this.topPos + 88, 50, 16)
				.tooltip(Tooltip.create(Component.translatable("gui.rex.worldloom.fill.about")))
				.build());
	}

	@Override
	protected void containerTick() {
		int complete = 0;

		for (int i = 0; i < Worldknot.THREADS; i++) {
			boolean done = this.menu.isComplete(i);
			complete += done ? 1 : 0;
			this.oldFlow[i] = this.flow[i];
			this.flow[i] = done ? Math.min(1.0F, this.flow[i] + 1.0F / FLOW_TICKS) : 0.0F;
		}

		for (int i = 0; i < Worldknot.THREADS; i++) {
			if (this.oldFlow[i] == 0.0F && this.flow[i] > 0.0F) {
				// One chime for all that were filled at once
				this.play(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.7F + 0.1F * complete);
				break;
			}
		}

		boolean isComplete = complete == Worldknot.THREADS;
		this.ticksComplete = isComplete ? this.ticksComplete + 1 : 0;

		if (isComplete && !this.wasComplete) {
			this.play(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2F);
		}

		this.wasComplete = isComplete;
	}

	private void play(SoundEvent sound, float pitch) {
		if (Option.SOUND_GATES.isOn()) {
			this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch));
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		int left = this.leftPos;
		int top = this.topPos;
		int accent = ARGB.opaque(this.knot.world.rgb);
		graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, left, top, 0.0F, 0.0F, this.imageWidth, this.imageHeight, 256, 256);

		for (int i = 0; i < Worldknot.HEART; i++) {
			this.groove(graphics, i, Mth.lerp(a, this.oldFlow[i], this.flow[i]));
		}

		// The grooves run on below the frame of the heart
		int heartX = left + WorldloomMenu.PLACES[Worldknot.HEART][0];
		int heartY = top + WorldloomMenu.PLACES[Worldknot.HEART][1];
		graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, heartX - 5, heartY - 5, 49.0F, 53.0F, 26, 26, 256, 256);

		if (this.menu.isComplete()) {
			float pulse = 0.7F + 0.3F * Mth.sin(Util.getMillis() % 1500L / 1500.0F * Mth.TWO_PI);
			outline(graphics, heartX - 4, heartY - 4, 24, ARGB.color(pulse, this.knot.world.rgb));
			outline(graphics, left + WorldloomMenu.RESULT_X - 4, top + WorldloomMenu.RESULT_Y - 4, 24, ARGB.color(pulse, this.knot.world.rgb));
			int width = (int) Math.min(22.0F, (this.ticksComplete + a) * 3.0F);
			graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, left + 104, top + 58, 176.0F, 0.0F, width, 16, 256, 256, accent);
		}

		for (int i = 0; i < Worldknot.THREADS; i++) {
			if (!this.menu.getSlot(i).hasItem()) {
				Worldknot.Thread thread = this.knot.threads.get(i);
				int x = left + WorldloomMenu.PLACES[i][0];
				int y = top + WorldloomMenu.PLACES[i][1];
				this.ghost(graphics, this.shown(i), x, y);
				String count = Integer.toString(thread.count());
				graphics.text(this.font, count, x + 17 - this.font.width(count), y + 9, this.owned(thread) >= thread.count() ? 0xFFFFFFFF : LACKING);
			}
		}

		if (!this.menu.getSlot(WorldloomMenu.RESULT).hasItem()) {
			this.ghost(graphics, new ItemStack(Loom.item(this.knot)), left + WorldloomMenu.RESULT_X, top + WorldloomMenu.RESULT_Y);
		}

		Component name = this.knot.world.displayName();
		graphics.text(this.font, name, left + 142 - this.font.width(name) / 2, top + 29, accent, false);
	}

	private void ghost(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y) {
		graphics.fakeItem(stack, x, y);
		graphics.fill(x, y, x + 16, y + 16, GHOST);
	}

	private static void outline(GuiGraphicsExtractor graphics, int x, int y, int size, int color) {
		graphics.fill(x, y, x + size, y + 1, color);
		graphics.fill(x, y + size - 1, x + size, y + size, color);
		graphics.fill(x, y + 1, x + 1, y + size - 1, color);
		graphics.fill(x + size - 1, y + 1, x + size, y + size - 1, color);
	}

	/** Fills the engraved line from a slot to the heart, which art/worldloom/gui.py draws along the same pixels. */
	private void groove(GuiGraphicsExtractor graphics, int thread, float flow) {
		int x = WorldloomMenu.PLACES[thread][0] + 8;
		int y = WorldloomMenu.PLACES[thread][1] + 8;
		int color = this.knot.threads.get(thread).rgb();
		int steps = Math.max(Math.abs(HEART_X - x), Math.abs(HEART_Y - y));
		// Every two seconds a glint runs along it
		float glint = (Util.getMillis() + thread * 150L) % 2000L / 2000.0F * 2.0F * steps;

		for (int i = 9; i <= steps * flow; i++) {
			int px = this.leftPos + Mth.floor(x + (float) (HEART_X - x) * i / steps + 0.5F) - 1;
			int py = this.topPos + Mth.floor(y + (float) (HEART_Y - y) * i / steps + 0.5F) - 1;

			if (Math.abs(px + 1 - this.leftPos - x) > 9 || Math.abs(py + 1 - this.topPos - y) > 9) {
				graphics.fill(px, py, px + 2, py + 2, ARGB.opaque(Math.abs(i - glint) < 2.0F ? 0xFFFFFF : color));
			}
		}
	}

	@Override
	protected void extractSlot(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY) {
		if (slot.index == WorldloomMenu.RESULT && slot.hasItem() && this.ticksComplete < POP_TICKS) {
			float size = 1.35F - 0.35F * this.ticksComplete / POP_TICKS;
			graphics.pose().pushMatrix();
			graphics.pose().translate(slot.x + 8, slot.y + 8);
			graphics.pose().scale(size, size);
			graphics.pose().translate(-slot.x - 8, -slot.y - 8);
			super.extractSlot(graphics, slot, mouseX, mouseY);
			graphics.pose().popMatrix();
		} else if (slot.index < Worldknot.THREADS && slot.hasItem() && !this.menu.isComplete(slot.index) && !this.isQuickCrafting) {
			graphics.item(slot.getItem(), slot.x, slot.y);
			graphics.itemDecorations(this.font, slot.getItem(), slot.x, slot.y, ChatFormatting.RED.toString() + slot.getItem().getCount());
		} else {
			super.extractSlot(graphics, slot, mouseX, mouseY);
		}
	}

	@Override
	protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		super.extractTooltip(graphics, mouseX, mouseY);

		if (this.hoveredSlot == null || !this.menu.getCarried().isEmpty()) {
			return;
		}

		int index = this.hoveredSlot.index;

		if (index < Worldknot.THREADS && !this.menu.isComplete(index)) {
			Worldknot.Thread thread = this.knot.threads.get(index);
			String key = "gui.rex.worldloom.thread." + thread.id();
			List<Component> lines = new ArrayList<>();
			lines.add(Component.translatable(key).withColor(thread.rgb()));
			lines.add(Component.translatable("gui.rex.worldloom.need", thread.count(), this.shown(index).getHoverName()));
			lines.add(Component.translatable(key + ".hint").withStyle(ChatFormatting.GRAY));
			lines.add(Component.translatable("gui.rex.worldloom.have", this.owned(thread) + this.hoveredSlot.getItem().getCount()).withStyle(ChatFormatting.DARK_GRAY));
			graphics.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
		} else if (index == WorldloomMenu.RESULT && !this.hoveredSlot.hasItem()) {
			graphics.setComponentTooltipForNextFrame(this.font, this.getTooltipFromContainerItem(new ItemStack(Loom.item(this.knot))), mouseX, mouseY);
		}
	}

	/** One of the items that will do, a different one each second. */
	private ItemStack shown(int thread) {
		List<Item> items = this.choices.get(thread);
		return new ItemStack(items.get((int) (Util.getMillis() / 1000L % items.size())));
	}

	/** In the inventory and in the backpack. */
	private long owned(Worldknot.Thread thread) {
		long owned = 0;

		for (ItemStack stack : this.minecraft.player.getInventory().getNonEquipmentItems()) {
			owned += thread.matches().test(stack) ? stack.getCount() : 0;
		}

		for (Item item : this.choices.get(this.knot.threads.indexOf(thread))) {
			owned += ClientBackpack.count(item);
		}

		return owned;
	}
}
