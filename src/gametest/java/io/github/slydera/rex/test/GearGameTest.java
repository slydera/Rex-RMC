package io.github.slydera.rex.test;

import java.util.List;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.OwnedWares;
import io.github.slydera.rex.WareBond;
import io.github.slydera.rex.gear.Gear;
import io.github.slydera.rex.gear.GearSlot;
import io.github.slydera.rex.gear.WearGear;
import io.github.slydera.rex.gear.WornGear;
import io.github.slydera.rex.mine.MineTravel;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.ShopRoom;
import io.github.slydera.rex.smith.Smith;
import io.github.slydera.rex.smith.Smith.Answer;
import io.github.slydera.rex.smith.SmithPayloads;
import io.github.slydera.rex.smith.TinkerEntity;
import io.github.slydera.rex.smith.WareRecipe;
import io.github.slydera.rex.smith.WareRecipe.Material;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** The slot for gear, what the first gear does, and the shop that makes it. */
public class GearGameTest {
	private static final Gear GEAR = Gear.GALEDRIVE;
	private static final WareRecipe RECIPE = WareRecipe.of(GEAR);
	private static final int PADDING = 40;
	private static final int FIRST = InventoryMenu.INV_SLOT_START;

	@GameTest(maxTicks = 60)
	public void itMakesFasterWhileItIsWorn(GameTestHelper helper) {
		ServerPlayer player = owner(helper);
		GearSlot.wear(player, GEAR.stack());
		helper.startSequence()
				.thenIdle(3)
				.thenExecute(() -> {
					assertSpeed(helper, player, 1.4, "with it");
					// As much as the potion, and on top of it
					player.addEffect(new MobEffectInstance(MobEffects.SPEED, 200, 1));
					assertSpeed(helper, player, 1.4 * 1.4, "with it and the potion");
					player.removeEffect(MobEffects.SPEED);
					GearSlot.wear(player, ItemStack.EMPTY);
				})
				.thenIdle(2)
				.thenExecute(() -> {
					assertSpeed(helper, player, 1.0, "without it");
					// Not from the hand or the inventory
					player.getInventory().setItem(0, GEAR.stack());
				})
				.thenIdle(3)
				.thenExecute(() -> {
					assertSpeed(helper, player, 1.0, "with it in the hand");
					PrismGameTest.leave(player);
				})
				.thenSucceed();
	}

	@GameTest
	public void theSlotTakesGearAndNothingElse(GameTestHelper helper) {
		ServerPlayer player = owner(helper);
		InventoryMenu menu = player.inventoryMenu;
		GearSlot slot = GearSlot.of(menu);
		helper.assertValueEqual(slot.index, InventoryMenu.SHIELD_SLOT + 1, "place of the slot, as other mods and the game count on the others");

		for (ItemStack stack : List.of(new ItemStack(Items.DIAMOND_CHESTPLATE), new ItemStack(Items.ELYTRA), new ItemStack(Items.SHIELD), Pickaxe.STONE_RAVAGER.stack())) {
			helper.assertFalse(slot.mayPlace(stack), stack + " goes into the slot");
			menu.setCarried(stack.copy());
			menu.clicked(slot.index, 0, ContainerInput.PICKUP, player);
			helper.assertTrue(GearSlot.worn(player).isEmpty() && ItemStack.matches(menu.getCarried(), stack), stack + " could be put on");
		}

		for (int i = 0; i < menu.slots.size(); i++) {
			boolean armor = i >= InventoryMenu.ARMOR_SLOT_START && i < InventoryMenu.ARMOR_SLOT_END;
			helper.assertFalse(armor && menu.slots.get(i).mayPlace(GEAR.stack()), "It goes into armor slot " + i);
		}

		// Put in and taken out by hand
		menu.setCarried(GEAR.stack());
		menu.clicked(slot.index, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(menu.getCarried().isEmpty() && WornGear.of(player) == GEAR, "It is not put on");
		menu.clicked(slot.index, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(menu.getCarried().is(GEAR.item()) && GearSlot.worn(player).isEmpty(), "It is not taken off");
		menu.setCarried(ItemStack.EMPTY);

		// With shift, from everywhere, and back
		for (int place : List.of(0, 8, 9, 35)) {
			player.getInventory().clearContent();
			player.getInventory().setItem(place, GEAR.stack());
			int index = place < 9 ? InventoryMenu.USE_ROW_SLOT_START + place : place;
			menu.clicked(index, 0, ContainerInput.QUICK_MOVE, player);
			helper.assertTrue(WornGear.of(player) == GEAR && count(player) == 0, "Shift does nothing in slot " + index);
			menu.clicked(slot.index, 0, ContainerInput.QUICK_MOVE, player);
			helper.assertTrue(GearSlot.worn(player).isEmpty() && count(player) == 1, "Shift doesn't take it off");
		}

		// Never more or less than there were
		menu.clicked(findSlot(menu), 0, ContainerInput.QUICK_MOVE, player);
		player.getInventory().setItem(12, GEAR.stack());
		menu.clicked(12, 0, ContainerInput.QUICK_MOVE, player);
		helper.assertTrue(WornGear.of(player) == GEAR && count(player) == 1, "Two became " + count(player));

		for (int i = 0; i < 36; i++) {
			player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
		}

		menu.clicked(slot.index, 0, ContainerInput.QUICK_MOVE, player);
		helper.assertTrue(WornGear.of(player) == GEAR && count(player) == 0, "It is lost when the inventory is full");
		PrismGameTest.leave(player);
		helper.succeed();
	}

	@GameTest(maxTicks = 60)
	public void deathAndLeavingChangeNothing(GameTestHelper helper) {
		ServerPlayer player = owner(helper);
		GearSlot.wear(player, GEAR.stack());
		TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, player.registryAccess());
		player.saveWithoutId(saved);
		GearSlot.wear(player, ItemStack.EMPTY);
		player.load(TagValueInput.create(ProblemReporter.DISCARDING, player.registryAccess(), saved.buildResult()));
		helper.assertTrue(WornGear.of(player) == GEAR, "It is gone after leaving");

		player.setHealth(0.0F);
		player.die(player.damageSources().generic());
		ServerPlayer next = helper.getLevel().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
		helper.assertTrue(WornGear.of(next) == GEAR, "It is gone after death");
		helper.runAfterDelay(4, () -> {
			assertSpeed(helper, next, 1.4, "after death");
			PrismGameTest.leave(next);
			helper.succeed();
		});
	}

	@GameTest
	public void creativePlayersCanUseTheSlot(GameTestHelper helper) {
		ServerPlayer player = owner(helper);
		int slot = GearSlot.of(player.inventoryMenu).index;
		player.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket(slot, GEAR.stack()));
		helper.assertTrue(GearSlot.worn(player).isEmpty(), "Survival players can make it from nothing");
		player.setGameMode(GameType.CREATIVE);
		player.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket(slot, new ItemStack(Items.DIRT)));
		helper.assertTrue(GearSlot.worn(player).isEmpty(), "Dirt is worn");
		player.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket(slot, GEAR.stack()));
		helper.assertTrue(WornGear.of(player) == GEAR, "It is not put on");
		player.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket(slot, ItemStack.EMPTY));
		helper.assertTrue(GearSlot.worn(player).isEmpty(), "It is not taken off");
		PrismGameTest.leave(player);
		helper.succeed();
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void theShopMakesItForTheMaterials(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		player.getInventory().clearContent();
		TinkerEntity tinker = TinkerEntity.TYPE.create(helper.getLevel(), EntitySpawnReason.STRUCTURE);
		tinker.snapTo(player.position().add(0.0, 0.0, 2.0), 0.0F, 0.0F);
		helper.getLevel().addFreshEntity(tinker);
		Smith.giveMaterials(player, GEAR);
		helper.assertFalse(Smith.isNear(player, Shop.SMITH), "The tinkerer counts as the blacksmith");
		helper.assertTrue(Smith.isNear(player, Shop.GEAR), "Nobody is near");
		Smith.forge(player, GEAR.id);
		helper.assertFalse(OwnedWares.has(player, GEAR), "A stranger could buy it");
		Smith.meet(player, Shop.GEAR);
		helper.assertTrue(Smith.state(player).hasMet(Shop.GEAR) && !Smith.state(player).hasMet(Shop.SMITH), "They have met the wrong one");
		Smith.pin(player, new SmithPayloads.Pin(GEAR.id, "", true));
		helper.assertTrue(Smith.state(player).isPinned(RECIPE), "It can't be pinned");
		// Each does their own work only
		Smith.forge(player, Pickaxe.STONE_RAVAGER.id);
		helper.assertFalse(OwnedWares.has(player, Pickaxe.STONE_RAVAGER), "The tinkerer makes pickaxes");

		Backpack backpack = Backpack.get(player);
		helper.assertValueEqual(Smith.forge(player, GEAR.id), Answer.YES, "answer with everything");
		helper.assertTrue(OwnedWares.has(player, GEAR), "It is not theirs");

		for (Material material : RECIPE.materials()) {
			helper.assertValueEqual(material.owned(player.getInventory(), backpack::count), 0L, material.id() + " left");
		}

		// The menu's buttons
		WearGear.takeOff(player, GEAR);
		player.getInventory().clearContent();
		WearGear.wear(player, GEAR);
		helper.assertTrue(WornGear.of(player) == GEAR, "The button doesn't put it on");
		WearGear.wear(player, GEAR);
		helper.assertValueEqual(count(player), 0, "more of it");
		WearGear.takeOff(player, GEAR);
		helper.assertTrue(GearSlot.worn(player).isEmpty() && count(player) == 1, "The button doesn't take it off");
		WearGear.wear(player, GEAR);
		helper.assertTrue(WornGear.of(player) == GEAR && count(player) == 0, "There are two now");

		// It works for nobody else
		ServerPlayer thief = PrismGameTest.player(helper);
		helper.assertFalse(GearSlot.fits(thief, GearSlot.worn(player)), "Somebody else can wear it");
		WearGear.wear(thief, GEAR);
		helper.assertTrue(GearSlot.worn(thief).isEmpty(), "Somebody without it can put it on");
		PrismGameTest.leave(thief);
		tinker.discard();
		PrismGameTest.leave(player);
		helper.succeed();
	}

	/** In the real place, as for the blacksmith. */
	@GameTest(maxTicks = 20_000)
	public void theTinkererIsAlwaysThere(GameTestHelper helper) {
		ShopRoom room = ShopRoom.ALL.stream().filter(other -> other.shop() == Shop.GEAR).findFirst().orElseThrow();
		ServerPlayer player = PrismGameTest.player(helper);
		helper.assertTrue(MineTravel.join(player, room.world()), "Could not join");
		player.hasChangedDimension();
		ServerLevel level = player.level();
		// Only the chunk that a player is in ticks here
		player.snapTo(room.keeper().add(0.0, 0.0, 3.0));
		level.getChunkSource().move(player);
		helper.assertTrue(ShopRoom.at(level, player.position()) == room && room.inside().contains(room.keeper()), "The room is somewhere else");
		helper.startSequence()
				.thenWaitUntil(() -> assertOne(helper, level, room))
				.thenExecute(() -> tinkers(level, room).getFirst().discard())
				.thenIdle(2)
				.thenWaitUntil(() -> assertOne(helper, level, room))
				.thenExecute(() -> PrismGameTest.leave(player))
				.thenSucceed();
	}

	private static void assertOne(GameTestHelper helper, ServerLevel level, ShopRoom room) {
		List<TinkerEntity> tinkers = tinkers(level, room);
		helper.assertValueEqual(tinkers.size(), 1, "tinkerers");
		helper.assertTrue(tinkers.getFirst().position().distanceTo(room.keeper()) < 0.01, "They stand at " + tinkers.getFirst().position());
	}

	private static List<TinkerEntity> tinkers(ServerLevel level, ShopRoom room) {
		return level.getEntitiesOfClass(TinkerEntity.class, room.inside().inflate(8.0));
	}

	/** Somebody who has made it. */
	private static ServerPlayer owner(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		player.getInventory().clearContent();
		OwnedWares.add(player, GEAR);
		return player;
	}

	private static int count(ServerPlayer player) {
		return player.getInventory().countItem(GEAR.item());
	}

	private static int findSlot(InventoryMenu menu) {
		for (int i = FIRST; i < InventoryMenu.USE_ROW_SLOT_END; i++) {
			if (menu.slots.get(i).getItem().is(GEAR.item())) {
				return i;
			}
		}

		throw new AssertionError("It is not in the inventory");
	}

	private static void assertSpeed(GameTestHelper helper, ServerPlayer player, double times, String when) {
		double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED) / player.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
		helper.assertTrue(Math.abs(speed - times) < 0.001, "%s they are %.3f times as fast, not %.3f".formatted(when, speed, times));
	}
}
