package io.github.slydera.rex.test;

import java.util.Optional;

import io.github.slydera.rex.AbilityManager;
import io.github.slydera.rex.EquipPickaxe;
import io.github.slydera.rex.EquipPickaxe.Answer;
import io.github.slydera.rex.OwnedPickaxes;
import io.github.slydera.rex.RexItems;
import io.github.slydera.rex.settings.Pickaxe;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** What the server makes of the button of the pickaxes menu that gives a pickaxe. */
public class PickaxesGameTest {
	private static final Pickaxe PRISM = Pickaxe.PRISM_OF_CHAOS;

	/** The button is off then, but a changed game can ask anyway. */
	@GameTest
	public void equippingNeedsCheats(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		equip(helper, player, Answer.NEEDS_CHEATS, 0);
		op(player);

		try {
			EquipPickaxe.equip(player, "no_such_pickaxe");
			helper.assertTrue(player.getInventory().isEmpty(), "A pickaxe that doesn't exist gave something");
			equip(helper, player, Answer.YES, 1);
			helper.assertTrue(player.getMainHandItem().is(RexItems.PRISM_OF_CHAOS), "The pickaxe is not in the hand");
			helper.assertTrue(OwnedPickaxes.has(player, PRISM), "The pickaxe is not owned");
		} finally {
			leave(player);
		}

		helper.succeed();
	}

	@GameTest
	public void onlyOneCanBeEquipped(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		op(player);

		try {
			for (int slot : new int[] {0, 8, 35, Inventory.SLOT_OFFHAND}) {
				player.getInventory().clearContent();
				player.getInventory().setItem(slot, new ItemStack(RexItems.PRISM_OF_CHAOS));
				equip(helper, player, Answer.CARRIED, 1);
			}

			// Without it there is a new one
			player.getInventory().clearContent();
			equip(helper, player, Answer.YES, 1);
			equip(helper, player, Answer.CARRIED, 1);
		} finally {
			leave(player);
		}

		helper.succeed();
	}

	@GameTest
	public void equippingLosesNothing(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		Inventory inventory = player.getInventory();
		op(player);

		try {
			for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
				inventory.setItem(slot, new ItemStack(Items.DIRT, slot + 1));
			}

			equip(helper, player, Answer.NO_ROOM, 0);
			// A full hotbar: what was in the hand goes to the free slot
			inventory.setItem(20, ItemStack.EMPTY);
			inventory.setSelectedSlot(4);
			equip(helper, player, Answer.YES, 1);
			helper.assertTrue(player.getMainHandItem().is(RexItems.PRISM_OF_CHAOS), "The pickaxe is not in the hand");
			helper.assertValueEqual(inventory.getItem(20).getCount(), 5, "what was in the hand");

			// A free slot in the hotbar is taken, and nothing moves
			inventory.setItem(4, new ItemStack(Items.DIRT, 5));
			inventory.setItem(7, ItemStack.EMPTY);
			equip(helper, player, Answer.YES, 1);
			helper.assertValueEqual(inventory.getSelectedSlot(), 7, "selected slot");
			helper.assertTrue(player.getMainHandItem().is(RexItems.PRISM_OF_CHAOS), "The pickaxe is not in the hand");
			helper.assertValueEqual(inventory.getItem(4).getCount(), 5, "what was in the hand before");
		} finally {
			leave(player);
		}

		helper.succeed();
	}

	/** Dropped, given away, hung on a wall or put in a chest: whoever equips again only has the new one. */
	@GameTest
	public void theOneFromBeforeIsGone(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		ServerPlayer friend = player(helper);
		op(player);
		BlockPos chest = new BlockPos(1, 1, 1);
		helper.setBlock(chest, Blocks.CHEST);
		equip(helper, player, Answer.YES, 1);
		ItemEntity dropped = new ItemEntity(helper.getLevel(), player.getX(), player.getY(), player.getZ(), take(player));
		helper.getLevel().addFreshEntity(dropped);
		equip(helper, player, Answer.YES, 1);
		helper.assertTrue(dropped.isRemoved(), "The dropped pickaxe is still there");

		ItemFrame frame = helper.spawn(EntityTypes.ITEM_FRAME, new BlockPos(1, 3, 1));
		frame.setItem(take(player));
		equip(helper, player, Answer.YES, 1);
		helper.assertTrue(frame.getItem().isEmpty(), "The pickaxe is still in the frame");

		friend.getInventory().setItem(5, take(player));
		friend.getInventory().tick();
		helper.assertFalse(friend.getInventory().getItem(5).isEmpty(), "The friend lost the pickaxe too early");
		equip(helper, player, Answer.YES, 1);
		friend.getInventory().tick();
		helper.assertTrue(friend.getInventory().isEmpty(), "The friend still has the old pickaxe");

		ChestBlockEntity container = helper.getBlockEntity(chest, ChestBlockEntity.class);
		ItemStack old = take(player);
		container.setItem(7, old.copy());
		equip(helper, player, Answer.YES, 1);
		// Back in the hand of its owner, it does nothing
		ItemStack current = player.getMainHandItem();
		player.setItemInHand(InteractionHand.MAIN_HAND, old);
		helper.assertFalse(AbilityManager.holdsPickaxe(player), "The old pickaxe still works");
		player.setItemInHand(InteractionHand.MAIN_HAND, current);
		friend.openMenu(container);
		helper.runAfterDelay(2, () -> {
			helper.assertTrue(container.isEmpty(), "The pickaxe is still in the chest");
			player.getInventory().tick();
			helper.assertTrue(AbilityManager.holdsPickaxe(player), "The last pickaxe doesn't work");
			PrismGameTest.leave(friend);
			leave(player);
			helper.succeed();
		});
	}

	@GameTest
	public void onlyTheOwnerCanUseIt(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		ServerPlayer friend = player(helper);
		op(player);
		op(friend);

		try {
			equip(helper, player, Answer.YES, 1);
			ItemStack stack = take(player);
			player.getInventory().setSelectedSlot(0);
			friend.getInventory().setSelectedSlot(0);
			friend.getInventory().setItem(0, stack);
			helper.assertFalse(AbilityManager.holdsPickaxe(friend), "Abilities go off for somebody else");
			friend.getInventory().tick();
			BlockState stone = Blocks.STONE.defaultBlockState();
			helper.assertValueEqual(stack.getDestroySpeed(stone), 1.0F, "speed for somebody else");
			helper.assertFalse(stack.isCorrectToolForDrops(stone), "Somebody else gets drops");
			helper.assertValueEqual(reach(stack), 0, "reach for somebody else");
			helper.assertFalse(OwnedPickaxes.carries(friend, PRISM), "Somebody else's pickaxe counts as their own");
			helper.assertTrue(stack.getHoverName().getContents() instanceof TranslatableContents name && name.getKey().equals("item.rex.bond.name"), "The name doesn't say whose it is");

			// They can still have one of their own, next to it
			EquipPickaxe.equip(friend, PRISM.id);
			helper.assertValueEqual(friend.getInventory().countItem(RexItems.PRISM_OF_CHAOS), 2, "pickaxes of the friend");
			helper.assertTrue(AbilityManager.holdsPickaxe(friend), "The friend's own pickaxe doesn't work");

			// Given back, it is as good as new
			friend.getInventory().setItem(0, ItemStack.EMPTY);
			player.getInventory().setItem(0, stack);
			player.getInventory().tick();
			helper.assertTrue(AbilityManager.holdsPickaxe(player), "It doesn't work for its owner any more");
			helper.assertTrue(stack.getDestroySpeed(stone) > 1.0F && stack.isCorrectToolForDrops(stone) && reach(stack) == 1, "It is not as good as before");

			// Crafted ones are for everybody
			friend.getInventory().clearContent();
			friend.getInventory().setItem(friend.getInventory().getSelectedSlot(), PRISM.stack());
			friend.getInventory().tick();
			helper.assertTrue(AbilityManager.holdsPickaxe(friend), "A pickaxe that belongs to nobody doesn't work");
		} finally {
			leave(friend);
			leave(player);
		}

		helper.succeed();
	}

	private static int reach(ItemStack stack) {
		return stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers().size();
	}

	/** Out of the player's hand. */
	private static ItemStack take(ServerPlayer player) {
		ItemStack stack = player.getMainHandItem();
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		return stack;
	}

	/** Checks what the button would show, presses it, and counts the pickaxes. */
	private static void equip(GameTestHelper helper, ServerPlayer player, Answer answer, int pickaxes) {
		helper.assertValueEqual(EquipPickaxe.ask(player, PRISM), answer, "answer");
		EquipPickaxe.equip(player, PRISM.id);
		helper.assertValueEqual(player.getInventory().countItem(RexItems.PRISM_OF_CHAOS), pickaxes, "pickaxes in the inventory");
	}

	/** Has nothing at all. */
	private static ServerPlayer player(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		player.getInventory().clearContent();
		return player;
	}

	private static void op(ServerPlayer player) {
		list(player).op(player.nameAndId(), Optional.of(LevelBasedPermissionSet.GAMEMASTER), Optional.empty());
	}

	private static void leave(ServerPlayer player) {
		list(player).deop(player.nameAndId());
		PrismGameTest.leave(player);
	}

	private static PlayerList list(ServerPlayer player) {
		return player.level().getServer().getPlayerList();
	}
}
