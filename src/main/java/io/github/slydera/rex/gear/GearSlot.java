package io.github.slydera.rex.gear;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.WareBond;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The slot for gear, next to the armor in the inventory. It is one of its own: what is in it isn't part of the inventory, but saved with
 * the player, kept when they die, and known to everybody who sees them. {@code InventoryMenuMixin} adds it to every player's inventory.
 */
public final class GearSlot extends Slot {
	/** Right above the slot for the shield. */
	public static final int X = 77;
	public static final int Y = 44;
	/** Shown while it is empty. */
	public static final Identifier ICON = RexMod.id("container/slot/gear");
	private static final AttachmentType<ItemStack> WORN = AttachmentRegistry.create(RexMod.id("worn_gear"), builder -> builder
			.persistent(ItemStack.OPTIONAL_CODEC)
			.copyOnDeath()
			.syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all()));

	private final Player player;

	public GearSlot(Player player) {
		super(new Worn(player), 0, X, Y);
		this.player = player;
	}

	/** Makes sure that the type is there before any player is loaded. */
	static void init() {
	}

	/** What they wear, or nothing. Also works in a player's own game, for all players there. */
	public static ItemStack worn(Player player) {
		return player.getAttachedOrElse(WORN, ItemStack.EMPTY);
	}

	/** Whatever was worn is gone. */
	public static void wear(Player player, ItemStack stack) {
		if (stack.isEmpty()) {
			player.removeAttached(WORN);
		} else {
			player.setAttached(WORN, stack);
		}
	}

	/** Whether it is gear, and works for this player. */
	public static boolean fits(Player player, ItemStack stack) {
		return Gear.of(stack) != null && WareBond.works(player, stack);
	}

	/** The one in this inventory. */
	public static GearSlot of(InventoryMenu menu) {
		return (GearSlot) menu.slots.stream().filter(slot -> slot instanceof GearSlot).findFirst().orElseThrow();
	}

	@Override
	public boolean mayPlace(ItemStack stack) {
		return fits(this.player, stack);
	}

	@Override
	public void setByPlayer(ItemStack stack, ItemStack previous) {
		super.setByPlayer(stack, previous);

		if (Gear.of(stack) != null && !ItemStack.isSameItemSameComponents(stack, previous) && this.player.level() instanceof ServerLevel level) {
			WornGear.playEquip(level, this.player);
		}
	}

	@Override
	public int getMaxStackSize() {
		return 1;
	}

	@Override
	public Identifier getNoItemIcon() {
		return ICON;
	}

	/** What the player wears, as a box with one place. */
	private record Worn(Player player) implements Container {
		@Override
		public int getContainerSize() {
			return 1;
		}

		@Override
		public boolean isEmpty() {
			return this.getItem(0).isEmpty();
		}

		@Override
		public ItemStack getItem(int slot) {
			return worn(this.player);
		}

		@Override
		public ItemStack removeItem(int slot, int count) {
			return count <= 0 ? ItemStack.EMPTY : this.removeItemNoUpdate(slot);
		}

		@Override
		public ItemStack removeItemNoUpdate(int slot) {
			ItemStack stack = this.getItem(slot);
			wear(this.player, ItemStack.EMPTY);
			return stack;
		}

		@Override
		public void setItem(int slot, ItemStack stack) {
			wear(this.player, stack);
		}

		@Override
		public void setChanged() {
		}

		@Override
		public boolean stillValid(Player player) {
			return player == this.player;
		}

		@Override
		public void clearContent() {
			wear(this.player, ItemStack.EMPTY);
		}
	}
}
