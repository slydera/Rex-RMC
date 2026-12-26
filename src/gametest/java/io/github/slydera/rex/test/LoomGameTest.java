package io.github.slydera.rex.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.BlockMiner;
import io.github.slydera.rex.loom.Loom;
import io.github.slydera.rex.loom.WorldGateBlockEntity;
import io.github.slydera.rex.loom.Worldknot;
import io.github.slydera.rex.loom.WorldloomMenu;
import io.github.slydera.rex.mine.MineAccess;
import io.github.slydera.rex.mine.MineTravel;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The way into World 1: the loom, the knot, the gate and the lock. */
public class LoomGameTest {
	private static final MineWorld WORLD = MineWorld.NATURA;
	private static final BlockPos FLOOR = new BlockPos(4, 1, 4);

	@GameTest
	public void lockedWorldsStayClosed(GameTestHelper helper) {
		ServerPlayer player = locked(helper);
		helper.assertFalse(MineTravel.join(player, WORLD), "Joined a locked world");

		try {
			helper.getLevel().getServer().getCommands().getDispatcher().execute("mine join natura", player.createCommandSourceStack());
			helper.fail("The command joined a locked world");
		} catch (CommandSyntaxException e) {
			helper.assertTrue(e.getMessage().contains("locked"), "It said " + e.getMessage());
		}

		helper.assertTrue(player.level() == helper.getLevel(), "The player was moved");
		RexSettings.setFor(player, Settings.NEEDS_GATE, 0.0);
		helper.assertTrue(MineTravel.join(player, WORLD), "The setting did not open it");
		player.hasChangedDimension();
		RexSettings.setFor(player, Settings.NEEDS_GATE, null);
		helper.assertTrue(MineTravel.join(player, WORLD), "Whoever is there must get back to the spawn");
		helper.assertTrue(MineTravel.leave(player), "Whoever is there must be able to leave");
		player.hasChangedDimension();
		helper.assertFalse(MineTravel.join(player, WORLD), "Being there once has opened it");
		finish(helper, player);
	}

	@GameTest
	public void craftingTableMakesTheLoom(GameTestHelper helper) {
		List<ItemStack> grid = Stream.of(Items.COPPER_INGOT, Items.IRON_INGOT, Items.COPPER_INGOT, Items.BIRCH_LOG, Items.CRAFTING_TABLE, Items.CRIMSON_STEM,
				Items.STONE_BRICKS, Items.STONE_BRICKS, Items.STONE_BRICKS).map(ItemStack::new).toList();
		ItemStack made = helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(3, 3, grid), helper.getLevel())
				.map(recipe -> recipe.value().assemble(CraftingInput.of(3, 3, grid))).orElse(ItemStack.EMPTY);
		helper.assertTrue(made.is(Loom.WORLDLOOM.asItem()), "The crafting table made " + made);
		helper.succeed();
	}

	@GameTest
	public void loomWeavesFromInventoryAndBackpack(GameTestHelper helper) {
		ServerPlayer player = locked(helper);
		Inventory inventory = player.getInventory();
		// Half of it in the inventory, the rest in the backpack
		inventory.add(new ItemStack(Items.COMPASS));
		inventory.add(new ItemStack(Items.REDSTONE, 3));
		inventory.add(new ItemStack(Items.TORCH, 20));
		inventory.add(new ItemStack(Items.DIAMOND, 1));
		pack(player, Map.of(Items.REDSTONE, 10, Items.COPPER_INGOT, 4, Items.CHERRY_SAPLING, 2, Items.COBBLED_DEEPSLATE, 7));

		WorldloomMenu menu = open(helper, player);
		menu.clickMenuButton(player, Worldknot.NATURA.ordinal());
		helper.assertTrue(menu.woven() == null, "It was enough deepslate");
		helper.assertTrue(menu.getSlot(WorldloomMenu.RESULT).getItem().isEmpty(), "There is a knot too early");
		helper.assertValueEqual(inventory.countItem(Items.TORCH), 12, "torches left");
		helper.assertValueEqual(Backpack.get(player).count(Items.REDSTONE), 9L, "redstone left in the backpack");
		helper.assertValueEqual(Backpack.get(player).count(Items.CHERRY_SAPLING), 1L, "saplings left in the backpack");

		inventory.add(new ItemStack(Items.COBBLED_DEEPSLATE, 5));
		menu.clickMenuButton(player, Worldknot.NATURA.ordinal());
		helper.assertTrue(menu.woven() == Worldknot.NATURA, "Not complete");
		helper.assertValueEqual(inventory.countItem(Items.COBBLED_DEEPSLATE), 4, "deepslate left");
		// Again must change nothing
		menu.clickMenuButton(player, Worldknot.NATURA.ordinal());
		helper.assertValueEqual(inventory.countItem(Items.COBBLED_DEEPSLATE), 4, "deepslate left after another click");

		menu.clicked(WorldloomMenu.RESULT, 0, ContainerInput.QUICK_MOVE, player);
		helper.assertValueEqual(inventory.countItem(knot()), 1, "knots");

		for (int i = 0; i <= WorldloomMenu.RESULT; i++) {
			helper.assertTrue(menu.getSlot(i).getItem().isEmpty(), "Slot " + i + " still has " + menu.getSlot(i).getItem());
		}

		menu.clicked(WorldloomMenu.RESULT, 0, ContainerInput.QUICK_MOVE, player);
		helper.assertValueEqual(inventory.countItem(knot()), 1, "knots after another click");
		finish(helper, player);
	}

	@GameTest
	public void loomGivesNothingToFullInventories(GameTestHelper helper) {
		ServerPlayer player = locked(helper);
		WorldloomMenu menu = open(helper, player);
		fillThreads(menu);
		helper.assertTrue(menu.woven() == Worldknot.NATURA, "Not complete");

		for (int i = 0; i < player.getInventory().getNonEquipmentItems().size(); i++) {
			player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
		}

		menu.clicked(WorldloomMenu.RESULT, 0, ContainerInput.QUICK_MOVE, player);
		helper.assertTrue(menu.woven() == Worldknot.NATURA, "The threads are gone although there was no room for the knot");
		// By hand it works, and doesn't leave a second one
		menu.clicked(WorldloomMenu.RESULT, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(menu.getCarried().is(knot()), "The hand has " + menu.getCarried());
		helper.assertTrue(menu.getSlot(WorldloomMenu.RESULT).getItem().isEmpty(), "There is a second knot");
		finish(helper, player);
	}

	@GameTest
	public void closingTheLoomGivesEverythingBack(GameTestHelper helper) {
		ServerPlayer player = locked(helper);
		WorldloomMenu menu = open(helper, player);
		fillThreads(menu);
		player.closeContainer();

		for (Worldknot.Thread thread : Worldknot.NATURA.threads) {
			helper.assertValueEqual(player.getInventory().countItem(thread.item()), thread.count(), thread.id());
		}

		helper.assertValueEqual(player.getInventory().countItem(knot()), 0, "knots");
		finish(helper, player);
	}

	@GameTest
	public void threadsOnlyTakeTheirOwn(GameTestHelper helper) {
		ServerPlayer player = locked(helper);
		player.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 64));
		player.getInventory().setItem(10, new ItemStack(Items.EMERALD, 64));
		WorldloomMenu menu = open(helper, player);
		int first = WorldloomMenu.RESULT + 1;
		menu.clicked(first, 0, ContainerInput.QUICK_MOVE, player);
		menu.clicked(first + 1, 0, ContainerInput.QUICK_MOVE, player);

		for (int i = 0; i < Worldknot.THREADS; i++) {
			ItemStack stack = menu.getSlot(i).getItem();
			boolean diamonds = Worldknot.NATURA.threads.get(i).item() == Items.DIAMOND;
			helper.assertTrue(diamonds ? stack.is(Items.DIAMOND) && stack.getCount() == 1 : stack.isEmpty(), "Slot " + i + " has " + stack);
		}

		helper.assertValueEqual(player.getInventory().countItem(Items.DIAMOND), 63, "diamonds left");
		helper.assertValueEqual(player.getInventory().countItem(Items.EMERALD), 64, "emeralds left");
		finish(helper, player);
	}

	@GameTest(maxTicks = 200)
	public void gateOpensTheWorldForGood(GameTestHelper helper) {
		ServerPlayer player = locked(helper);
		clear(helper);
		BlockPos gate = helper.absolutePos(FLOOR.above());
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(knot()));
		player.snapTo(Vec3.atBottomCenterOf(gate.offset(0, 0, -2)), 0.0F, 0.0F);
		helper.assertTrue(place(player, gate.below()).consumesAction(), "Could not place the gate");
		helper.assertTrue(player.getMainHandItem().isEmpty(), "The knot is still there");
		helper.assertTrue(helper.getLevel().getBlockEntity(gate) instanceof WorldGateBlockEntity, "There is no gate");
		helper.assertFalse(BlockMiner.canMine(player, gate), "Abilities could break the gate");
		player.snapTo(Vec3.atBottomCenterOf(gate).add(0.4, 0.0, -0.3), 0.0F, 0.0F);

		helper.runAfterDelay(WorldGateBlockEntity.OPEN_TICKS - 10, () -> helper.assertTrue(player.level() == helper.getLevel(), "It let the player through before it was open"));
		helper.runAfterDelay(WorldGateBlockEntity.OPEN_TICKS + 5, () -> {
			helper.assertTrue(player.level().dimension().equals(WORLD.level), "The gate did not work");
			player.hasChangedDimension();
			helper.assertTrue(MineAccess.mayEnter(player, WORLD), "The world is still locked");
			helper.assertTrue(MineTravel.leave(player), "Could not leave");
			player.hasChangedDimension();
			Vec3 back = player.position();
			helper.assertTrue(back.distanceTo(Vec3.atBottomCenterOf(gate)) < 2.0 && back.z < gate.getZ() - 0.5, "Came back to " + back);
		});
		helper.runAfterDelay(WorldGateBlockEntity.OPEN_TICKS + 40, () -> {
			helper.assertTrue(player.level() == helper.getLevel(), "The gate took the player again");
			helper.assertTrue(MineTravel.join(player, WORLD), "Can't join without the gate");
			player.hasChangedDimension();
			MineTravel.leave(player);
			player.hasChangedDimension();
			helper.getLevel().destroyBlock(gate, true, player);
			helper.assertValueEqual(helper.getLevel().getEntities(EntityTypes.ITEM, player.getBoundingBox().inflate(5.0), item -> item.getItem().is(knot())).size(), 1, "knots from the broken gate");
			finish(helper, player);
		});
	}

	@GameTest(maxTicks = 200)
	public void gatesOfOthersFollowTheSetting(GameTestHelper helper) {
		ServerPlayer owner = locked(helper);
		ServerPlayer guest = locked(helper);
		clear(helper);
		RexSettings.setFor(guest, Settings.SHARED_GATES, 0.0);
		BlockPos gate = helper.absolutePos(FLOOR.above());
		owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(knot()));
		owner.snapTo(Vec3.atBottomCenterOf(gate.offset(0, 0, -3)), 0.0F, 0.0F);
		helper.assertTrue(place(owner, gate.below()).consumesAction(), "Could not place the gate");
		guest.snapTo(Vec3.atBottomCenterOf(gate), 0.0F, 0.0F);

		helper.runAfterDelay(WorldGateBlockEntity.OPEN_TICKS + 10, () -> {
			helper.assertTrue(guest.level() == helper.getLevel(), "The gate of somebody else worked");
			helper.assertFalse(MineAccess.mayEnter(guest, WORLD), "The world is open");
			RexSettings.setFor(guest, Settings.SHARED_GATES, null);
		});
		helper.runAfterDelay(WorldGateBlockEntity.OPEN_TICKS + 15, () -> {
			helper.assertTrue(guest.level().dimension().equals(WORLD.level), "The shared gate did not work");
			helper.assertFalse(MineAccess.mayEnter(owner, WORLD), "It opened the world for somebody who wasn't there");
			PrismGameTest.leave(owner);
			finish(helper, guest);
		});
	}

	@GameTest
	public void gatesNeedRoom(GameTestHelper helper) {
		ServerPlayer player = locked(helper);
		clear(helper);
		BlockPos gate = helper.absolutePos(FLOOR.above());
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(knot()));
		player.snapTo(Vec3.atBottomCenterOf(gate.offset(0, 0, -2)), 0.0F, 0.0F);
		helper.getLevel().setBlockAndUpdate(gate.offset(1, 2, 0), Blocks.STONE.defaultBlockState());
		helper.assertFalse(place(player, gate.below()).consumesAction(), "There was no room");
		helper.assertTrue(player.getMainHandItem().is(knot()), "The knot is gone");
		helper.getLevel().removeBlock(gate.offset(1, 2, 0), false);
		helper.assertTrue(place(player, gate.below()).consumesAction(), "There was room");
		finish(helper, player);
	}

	@GameTest
	public void openedWorldsSurviveDeath(GameTestHelper helper) {
		ServerPlayer player = locked(helper);
		helper.assertTrue(MineAccess.unlock(player, WORLD), "It was open");
		helper.assertFalse(MineAccess.unlock(player, WORLD), "It wasn't open");
		player.setHealth(0.0F);
		ServerPlayer next = helper.getLevel().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
		helper.assertTrue(MineAccess.mayEnter(next, WORLD), "Death has locked it");
		finish(helper, next);
	}

	@GameTest
	public void backpackLeavesLoomsAndKnotsAlone(GameTestHelper helper) {
		helper.assertFalse(Backpack.accepts(new ItemStack(Loom.WORLDLOOM)), "The backpack takes looms");
		helper.assertFalse(Backpack.accepts(new ItemStack(knot())), "The backpack takes knots");
		helper.succeed();
	}

	private static Item knot() {
		return Loom.item(Worldknot.NATURA);
	}

	private static ServerPlayer locked(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper, new ArrayList<>());
		MineAccess.lock(player, WORLD);
		player.getInventory().clearContent();
		return player;
	}

	private static WorldloomMenu open(GameTestHelper helper, ServerPlayer player) {
		BlockPos pos = player.blockPosition().relative(Direction.SOUTH);
		helper.getLevel().setBlockAndUpdate(pos, Loom.WORLDLOOM.defaultBlockState());
		helper.assertFalse(BlockMiner.canMine(player, pos), "Abilities could break the loom");
		WorldloomMenu menu = new WorldloomMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), pos));
		player.containerMenu = menu;
		helper.assertTrue(menu.stillValid(player), "The loom is out of reach");
		return menu;
	}

	private static void fillThreads(WorldloomMenu menu) {
		for (int i = 0; i < Worldknot.THREADS; i++) {
			Worldknot.Thread thread = Worldknot.NATURA.threads.get(i);
			menu.getSlot(i).set(new ItemStack(thread.item(), thread.count()));
		}
	}

	private static void pack(ServerPlayer player, Map<Item, Integer> items) {
		Inventory inventory = player.getInventory();
		int free = 20;

		for (Map.Entry<Item, Integer> entry : items.entrySet()) {
			inventory.setItem(free, new ItemStack(entry.getKey(), entry.getValue()));
			Backpack.get(player).store(player, free, false);
		}
	}

	/** A stone floor with nothing above it. */
	private static void clear(GameTestHelper helper) {
		for (BlockPos pos : BlockPos.betweenClosed(FLOOR.offset(-3, 0, -3), FLOOR.offset(3, 4, 3))) {
			helper.setBlock(pos, pos.getY() == FLOOR.getY() ? Blocks.STONE : Blocks.AIR);
		}
	}

	private static InteractionResult place(ServerPlayer player, BlockPos floor) {
		return player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(floor).add(0.0, 0.5, 0.0), Direction.UP, floor, false)));
	}

	private static void finish(GameTestHelper helper, ServerPlayer player) {
		PrismGameTest.leave(player);
		helper.succeed();
	}
}
