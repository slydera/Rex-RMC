package io.github.slydera.rex.loom;

import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.RexSounds;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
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

/** Six threads in a ring, a heart in the middle, and the knot that they become. Each slot only takes its own ingredient, and no more than it needs. */
public final class WorldloomMenu extends AbstractContainerMenu {
	/** Where the slots of the threads are on the screen, clockwise from the top, and the heart last. */
	public static final int[][] PLACES = {{54, 22}, {85, 40}, {85, 76}, {54, 94}, {23, 76}, {23, 40}, {54, 58}};
	public static final int RESULT = Worldknot.THREADS;
	public static final int RESULT_X = 134;
	public static final int RESULT_Y = 58;
	public static final int INVENTORY_Y = 130;
	/** The button that takes what is missing from the inventory and the backpack. */
	public static final int FILL = 0;
	private static final int INVENTORY = RESULT + 1;
	private static final int END = INVENTORY + 36;

	public final Worldknot knot = Worldknot.NATURA;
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

	/** Whether this thread has all that it needs. */
	public boolean isComplete(int thread) {
		Worldknot.Thread needed = this.knot.threads.get(thread);
		ItemStack stack = this.threads.getItem(thread);
		return needed.matches().test(stack) && stack.getCount() >= needed.count();
	}

	public boolean isComplete() {
		for (int i = 0; i < Worldknot.THREADS; i++) {
			if (!this.isComplete(i)) {
				return false;
			}
		}

		return true;
	}

	@Override
	public void slotsChanged(Container container) {
		if (container == this.threads) {
			this.result.setItem(0, this.isComplete() ? new ItemStack(Loom.item(this.knot)) : ItemStack.EMPTY);
			this.broadcastChanges();
		}
	}

	@Override
	public boolean clickMenuButton(Player player, int button) {
		if (button != FILL || !(player instanceof ServerPlayer serverPlayer)) {
			return false;
		}

		for (int i = 0; i < Worldknot.THREADS; i++) {
			this.fill(serverPlayer, i);
		}

		return true;
	}

	/** Takes what the thread still needs from the inventory first and then from the backpack, or as much of it as there is. */
	private void fill(ServerPlayer player, int index) {
		Worldknot.Thread thread = this.knot.threads.get(index);
		Inventory inventory = player.getInventory();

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
		private final Worldknot.Thread thread;

		private ThreadSlot(int index) {
			super(WorldloomMenu.this.threads, index, PLACES[index][0], PLACES[index][1]);
			this.thread = WorldloomMenu.this.knot.threads.get(index);
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return this.thread.matches().test(stack);
		}

		@Override
		public int getMaxStackSize() {
			return this.thread.count();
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
			return WorldloomMenu.this.isComplete();
		}

		@Override
		public void onTake(Player player, ItemStack knot) {
			knot.onCraftedBy(player, 1);

			for (int i = 0; i < Worldknot.THREADS; i++) {
				WorldloomMenu.this.threads.removeItem(i, WorldloomMenu.this.knot.threads.get(i).count());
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
			super.onTake(player, knot);
		}
	}
}
