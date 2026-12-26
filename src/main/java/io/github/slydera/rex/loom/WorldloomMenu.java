package io.github.slydera.rex.loom;

import java.util.Arrays;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.stream.IntStream;

import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.RexSounds;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Six threads in a ring, a heart in the middle, and the knot that they become. The loom weaves the knots of all worlds,
 * and tells from what is in it which one it will be. Each slot only takes what a knot needs there, and no more than that.
 */
public final class WorldloomMenu extends AbstractContainerMenu {
	/** Where the slots of the threads are on the screen, clockwise from the top, and the heart last. */
	public static final int[][] PLACES = {{54, 22}, {85, 40}, {85, 76}, {54, 94}, {23, 76}, {23, 40}, {54, 58}};
	public static final int RESULT = Worldknot.THREADS;
	public static final int RESULT_X = 134;
	public static final int RESULT_Y = 58;
	public static final int INVENTORY_Y = 130;
	private static final int INVENTORY = RESULT + 1;
	private static final int END = INVENTORY + 36;

	private final ContainerLevelAccess access;
	private final Container threads = new SimpleContainer(Worldknot.THREADS) {
		@Override
		public void setChanged() {
			super.setChanged();
			WorldloomMenu.this.slotsChanged(this);
		}
	};
	private final ResultContainer result = new ResultContainer();

	WorldloomMenu(int id, Inventory inventory) {
		this(id, inventory, ContainerLevelAccess.NULL);
	}

	public WorldloomMenu(int id, Inventory inventory, ContainerLevelAccess access) {
		super(Loom.MENU, id);
		this.access = access;

		for (int i = 0; i < Worldknot.THREADS; i++) {
			this.addSlot(new ThreadSlot(i));
		}

		this.addSlot(new KnotSlot());
		this.addStandardInventorySlots(inventory, 8, INVENTORY_Y);
	}

	/** Whether this thread has all that the knot needs. */
	public boolean isComplete(Worldknot knot, int thread) {
		Worldknot.Thread needed = knot.threads.get(thread);
		ItemStack stack = this.threads.getItem(thread);
		return needed.matches().test(stack) && stack.getCount() >= needed.count();
	}

	/** The knot that everything is there for. */
	public @Nullable Worldknot woven() {
		return find((knot, i) -> this.isComplete(knot, i));
	}

	/** The knot that this may become, if there is anything in the loom. */
	public @Nullable Worldknot begun() {
		return this.threads.isEmpty() ? null : find((knot, i) -> this.threads.getItem(i).isEmpty() || knot.threads.get(i).matches().test(this.threads.getItem(i)));
	}

	private static @Nullable Worldknot find(BiPredicate<Worldknot, Integer> fits) {
		return Arrays.stream(Worldknot.values()).filter(knot -> IntStream.range(0, Worldknot.THREADS).allMatch(i -> fits.test(knot, i))).findFirst().orElse(null);
	}

	@Override
	public void slotsChanged(Container container) {
		if (container == this.threads) {
			Worldknot knot = this.woven();
			this.result.setItem(0, knot == null ? ItemStack.EMPTY : new ItemStack(Loom.item(knot)));
			this.broadcastChanges();
		}
	}

	/** Takes what a knot is missing from the inventory and the backpack. The button is the number of the knot. */
	@Override
	public boolean clickMenuButton(Player player, int button) {
		if (button < 0 || button >= Worldknot.values().length || !(player instanceof ServerPlayer serverPlayer)) {
			return false;
		}

		for (int i = 0; i < Worldknot.THREADS; i++) {
			this.fill(serverPlayer, Worldknot.values()[button].threads.get(i), i);
		}

		return true;
	}

	/** Takes what the thread still needs from the inventory first and then from the backpack, or as much of it as there is. */
	private void fill(ServerPlayer player, Worldknot.Thread thread, int index) {
		Inventory inventory = player.getInventory();

		if (!thread.matches().test(this.threads.getItem(index))) {
			// It is for another knot
			inventory.placeItemBackInInventory(this.threads.removeItemNoUpdate(index), Prediction.SERVER_ONLY);
		}

		for (int i = 0; i < inventory.getNonEquipmentItems().size(); i++) {
			ItemStack stack = inventory.getItem(i);
			ItemStack inside = this.threads.getItem(index);
			int missing = thread.count() - inside.getCount();

			if (missing > 0 && thread.matches().test(stack) && (inside.isEmpty() || ItemStack.isSameItemSameComponents(inside, stack))) {
				this.add(index, inventory.removeItem(i, missing));
			}
		}

		ItemStack inside = this.threads.getItem(index);
		int missing = thread.count() - inside.getCount();

		if (missing > 0 && (inside.isEmpty() || Backpack.accepts(inside))) {
			Backpack backpack = Backpack.get(player);
			Item item = inside.isEmpty() ? backpack.find(thread.matches(), missing) : inside.getItem();

			if (item != null) {
				this.add(index, new ItemStack(item, backpack.remove(item, missing)));
			}
		}
	}

	private void add(int index, ItemStack more) {
		if (!more.isEmpty()) {
			this.threads.setItem(index, more.copyWithCount(this.threads.getItem(index).getCount() + more.getCount()));
		}
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = this.slots.get(index);

		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}

		ItemStack stack = slot.getItem();
		ItemStack before = stack.copy();

		if (index == RESULT) {
			if (!slot.mayPickup(player) || !this.moveItemStackTo(stack, INVENTORY, END, true)) {
				return ItemStack.EMPTY;
			}
		} else if (index < RESULT) {
			if (!this.moveItemStackTo(stack, INVENTORY, END, false)) {
				return ItemStack.EMPTY;
			}
		} else if (!this.moveItemStackTo(stack, 0, RESULT, false)) {
			// Not for the loom, so between the hotbar and the rest like everywhere else
			int hotbar = END - 9;

			if (!(index < hotbar ? this.moveItemStackTo(stack, hotbar, END, false) : this.moveItemStackTo(stack, INVENTORY, hotbar, false))) {
				return ItemStack.EMPTY;
			}
		}

		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}

		if (stack.getCount() == before.getCount()) {
			return ItemStack.EMPTY;
		}

		slot.onTake(player, before);
		return before;
	}

	@Override
	public boolean canTakeItemForPickAll(ItemStack carried, Slot target) {
		return target.container != this.result && super.canTakeItemForPickAll(carried, target);
	}

	@Override
	public boolean stillValid(Player player) {
		return stillValid(this.access, player, Loom.WORLDLOOM);
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		this.result.removeItemNoUpdate(0);
		this.access.execute((level, pos) -> this.clearContainer(player, this.threads));
	}

	private final class ThreadSlot extends Slot {
		private final List<Worldknot.Thread> threads;

		private ThreadSlot(int index) {
			super(WorldloomMenu.this.threads, index, PLACES[index][0], PLACES[index][1]);
			this.threads = Arrays.stream(Worldknot.values()).map(knot -> knot.threads.get(index)).toList();
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return this.threads.stream().anyMatch(thread -> thread.matches().test(stack));
		}

		@Override
		public int getMaxStackSize(ItemStack stack) {
			int most = this.threads.stream().filter(thread -> thread.matches().test(stack)).mapToInt(Worldknot.Thread::count).max().orElse(0);
			return Math.min(most, super.getMaxStackSize(stack));
		}
	}

	private final class KnotSlot extends Slot {
		private KnotSlot() {
			super(WorldloomMenu.this.result, 0, RESULT_X, RESULT_Y);
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return false;
		}

		@Override
		public boolean mayPickup(Player player) {
			return WorldloomMenu.this.woven() != null;
		}

		@Override
		public void onTake(Player player, ItemStack stack) {
			stack.onCraftedBy(player, 1);
			Worldknot knot = WorldloomMenu.this.woven();

			for (int i = 0; knot != null && i < Worldknot.THREADS; i++) {
				WorldloomMenu.this.threads.removeItem(i, knot.threads.get(i).count());
			}

			WorldloomMenu.this.access.execute((level, pos) -> {
				if (level instanceof ServerLevel serverLevel) {
					Vec3 crystal = Vec3.atBottomCenterOf(pos).add(0.0, 0.95, 0.0);
					serverLevel.blockEvent(pos, Loom.WORLDLOOM, WorldloomBlockEntity.WEAVE_EVENT, 0);
					serverLevel.sendParticles(ParticleTypes.END_ROD, crystal.x, crystal.y, crystal.z, 24, 0.1, 0.1, 0.1, 0.08);
					RexSounds.playAt(serverLevel, crystal, Settings.SOUND_GATES, SoundEvents.BEACON_ACTIVATE, 0.7F, 1.5F);
					RexSounds.playAt(serverLevel, crystal, Settings.SOUND_GATES, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 1.2F);
				}
			});
			super.onTake(player, stack);
		}
	}
}
