package io.github.slydera.rex.test;

import java.util.List;

import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.OreTier;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;

public class BackpackGameTest {
	private static final int PADDING = 40;

	@GameTest(padding = PADDING, skyAccess = true)
	public void anyToolFillsTheBackpack(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		mine(helper, player, Blocks.STONE);
		mine(helper, player, Blocks.IRON_ORE);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		mine(helper, player, Blocks.DIRT);
		assertCount(helper, player, Items.COBBLESTONE, 1);
		assertCount(helper, player, Items.RAW_IRON, 1);
		assertCount(helper, player, Items.DIRT, 1);
		helper.assertValueEqual(droppedItems(helper, player), 0, "items on the ground");
		helper.assertValueEqual(player.getInventory().countItem(Items.DIRT), 0, "dirt in the inventory");
		finish(helper, player);
	}

	/** These roll their loot at another moment than most blocks. */
	@GameTest(padding = PADDING, skyAccess = true)
	public void tallPlantsGoInToo(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);

		for (ItemStack tool : List.of(new ItemStack(Items.STICK), player.getMainHandItem().copy())) {
			player.setItemInHand(InteractionHand.MAIN_HAND, tool);
			BlockPos pos = player.blockPosition().offset(1, 0, 0);
			helper.getLevel().setBlockAndUpdate(pos.below(), Blocks.DIRT.defaultBlockState());
			helper.getLevel().removeBlock(pos.above(), false);
			DoublePlantBlock.placeAt(helper.getLevel(), Blocks.PEONY.defaultBlockState(), pos, Block.UPDATE_ALL);
			helper.assertTrue(player.gameMode.destroyBlock(pos), "The peony did not break");
		}

		helper.runAfterDelay(2, () -> {
			assertCount(helper, player, Items.PEONY, 2);
			helper.assertValueEqual(droppedItems(helper, player), 0, "items on the ground");
			finish(helper, player);
		});
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void bigItemsStillDropAtTheBlock(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		mine(helper, player, Blocks.SHULKER_BOX);
		assertCount(helper, player, Items.SHULKER_BOX, 0);
		helper.assertValueEqual(droppedItems(helper, player), 1, "items on the ground");
		finish(helper, player);
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void switchedOffItGoesToTheInventory(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		Backpack.get(player).setAutoCollect(false);
		mine(helper, player, Blocks.STONE);
		helper.runAfterDelay(2, () -> {
			assertCount(helper, player, Items.COBBLESTONE, 0);
			helper.assertValueEqual(player.getInventory().countItem(Items.COBBLESTONE), 1, "cobblestone in the inventory");
			finish(helper, player);
		});
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void takingNeverLosesOrCopiesItems(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		Backpack backpack = Backpack.get(player);
		Inventory inventory = player.getInventory();
		inventory.clearContent();
		inventory.setItem(0, new ItemStack(Items.STONE, 64));
		inventory.setItem(20, new ItemStack(Items.STONE, 36));
		backpack.store(player, 20, true);
		assertCount(helper, player, Items.STONE, 100);
		helper.assertTrue(inventory.isEmpty(), "Something was left in the inventory");

		helper.assertValueEqual(backpack.take(player, Items.STONE, -5), 0, "taken with a negative amount");
		helper.assertValueEqual(backpack.take(player, Items.DIAMOND, 5), 0, "diamonds taken from nothing");
		helper.assertValueEqual(backpack.take(player, Items.STONE, 30), 30, "taken");
		helper.assertValueEqual(backpack.take(player, Items.STONE, Integer.MAX_VALUE), 70, "taken of the rest");
		helper.assertValueEqual(inventory.countItem(Items.STONE), 100, "stone in the inventory");
		assertCount(helper, player, Items.STONE, 0);

		// Room for 10 more only, also in creative mode, where vanilla destroys what does not fit
		for (GameType mode : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
			player.setGameMode(mode);

			for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
				inventory.setItem(slot, new ItemStack(Items.STONE, 64));
			}

			backpack.store(player, 5, false);
			inventory.setItem(5, new ItemStack(Items.DIRT));
			inventory.setItem(6, new ItemStack(Items.STONE, 54));
			long before = backpack.count(Items.STONE);
			helper.assertValueEqual(backpack.take(player, Items.STONE, 64), 10, "taken with little room in " + mode);
			assertCount(helper, player, Items.STONE, before - 10);
			helper.assertValueEqual(backpack.take(player, Items.STONE, 64), 0, "taken with no room in " + mode);
		}

		finish(helper, player);
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void namedItemsStayOut(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		ItemStack named = new ItemStack(Items.STONE, 3);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Pet rock"));
		player.getInventory().setItem(9, named);
		player.getInventory().setItem(10, new ItemStack(Items.IRON_SWORD));
		player.getInventory().setItem(11, new ItemStack(Items.CARROT, 5));
		player.getInventory().setItem(12, new ItemStack(Items.RAW_GOLD, 5));
		player.getInventory().setItem(1, new ItemStack(Items.TORCH, 5));

		for (int slot = -1; slot < 50; slot++) {
			if (slot != 1 && slot != 11 && slot != 12) {
				Backpack.get(player).store(player, slot, false);
			}
		}

		Backpack.get(player).storeAll(player);
		assertCount(helper, player, Items.STONE, 0);
		assertCount(helper, player, Items.RAW_GOLD, 5);
		assertCount(helper, player, Items.CARROT, 0);
		assertCount(helper, player, Items.TORCH, 0);
		helper.assertValueEqual(player.getInventory().getItem(9).getCount(), 3, "named stones left");
		finish(helper, player);
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void savedAndLoaded(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		player.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 12));
		player.getInventory().setItem(10, new ItemStack(Items.GRAVEL, 7));
		Backpack.get(player).storeAll(player);
		Backpack.get(player).setAutoCollect(false);
		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, player.registryAccess());
		player.saveWithoutId(output);
		ServerPlayer other = PrismGameTest.player(helper);
		other.load(TagValueInput.create(ProblemReporter.DISCARDING, player.registryAccess(), output.buildResult()));
		assertCount(helper, other, Items.DIAMOND, 12);
		assertCount(helper, other, Items.GRAVEL, 7);
		helper.assertFalse(Backpack.get(other).autoCollects(), "The setting was lost");
		PrismGameTest.leave(other);
		finish(helper, player);
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void keptOnDeath(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		player.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 12));
		Backpack.get(player).storeAll(player);
		player.kill(helper.getLevel());
		ServerPlayer reborn = helper.getLevel().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
		assertCount(helper, reborn, Items.DIAMOND, 12);
		finish(helper, reborn);
	}

	@GameTest
	public void tiersLoad(GameTestHelper helper) {
		helper.assertValueEqual(OreTier.of(Items.STONE), OreTier.LAYER, "tier of stone");
		helper.assertValueEqual(OreTier.of(Items.OAK_LOG), OreTier.COMMON, "tier of oak logs");
		helper.assertFalse(OreTier.isListed(Items.OAK_LOG), "Oak logs count as an ore");
		helper.assertTrue(OreTier.isListed(Items.RAW_IRON), "Iron does not count as an ore");
		helper.assertValueEqual(OreTier.of(Items.DIAMOND), OreTier.MYTHIC, "tier of diamonds");
		helper.assertValueEqual(OreTier.of(Items.ANCIENT_DEBRIS), OreTier.MYTHIC, "tier of ancient debris");

		for (OreTier tier : OreTier.values()) {
			List<Item> items = BuiltInRegistries.ITEM.stream().filter(item -> OreTier.of(item) == tier).toList();

			// The higher tiers are for later
			if (tier.compareTo(OreTier.MYTHIC) > 0) {
				helper.assertTrue(items.isEmpty(), items + " are " + tier);
			} else {
				helper.assertFalse(items.isEmpty(), "No item is " + tier);
			}
		}

		helper.succeed();
	}

	private static void mine(GameTestHelper helper, ServerPlayer player, Block block) {
		BlockPos pos = player.blockPosition().offset(1, 1, 0);
		helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
		helper.assertTrue(player.gameMode.destroyBlock(pos), block + " did not break");
	}

	private static int droppedItems(GameTestHelper helper, ServerPlayer player) {
		return helper.getLevel().getEntities(EntityTypes.ITEM, new AABB(player.blockPosition()).inflate(5.0), item -> true).size();
	}

	private static void assertCount(GameTestHelper helper, ServerPlayer player, Item item, long expected) {
		helper.assertValueEqual(Backpack.get(player).count(item), expected, item + " in the backpack");
	}

	private static void finish(GameTestHelper helper, ServerPlayer player) {
		PrismGameTest.leave(player);
		helper.succeed();
	}
}
