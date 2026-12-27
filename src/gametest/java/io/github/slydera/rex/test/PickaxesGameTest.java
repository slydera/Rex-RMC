package io.github.slydera.rex.test;

import java.util.Optional;

import io.github.slydera.rex.EquipPickaxe;
import io.github.slydera.rex.EquipPickaxe.Answer;
import io.github.slydera.rex.OwnedPickaxes;
import io.github.slydera.rex.RexItems;
import io.github.slydera.rex.settings.Pickaxe;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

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
