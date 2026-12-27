package io.github.slydera.rex.test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import java.util.stream.Collectors;

import io.github.slydera.rex.Ability;
import io.github.slydera.rex.AbilityManager;
import io.github.slydera.rex.ActiveEffect;
import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.BlockMiner;
import io.github.slydera.rex.Chaotization;
import io.github.slydera.rex.EquipPickaxe;
import io.github.slydera.rex.EquipPickaxe.Answer;
import io.github.slydera.rex.OwnedPickaxes;
import io.github.slydera.rex.PickaxeBond;
import io.github.slydera.rex.PrismState;
import io.github.slydera.rex.RexItems;
import io.github.slydera.rex.StoneRavagerItem;
import io.github.slydera.rex.TunnelMining;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.OreDroughts;
import io.github.slydera.rex.ore.OreRolls;
import io.github.slydera.rex.ore.OreTable;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** What the server makes of the button of the pickaxes menu that gives a pickaxe. */
public class PickaxesGameTest {
	private static final Pickaxe PRISM = Pickaxe.PRISM_OF_CHAOS;
	private static final Pickaxe RAVAGER = Pickaxe.STONE_RAVAGER;
	private static final int PADDING = 40;
	/** What an operator could set for the Stone Ravager. */
	private static final double LESS_LUCK = 0.85;

	/** Only the creative inventory has it, whoever asks. The button isn't there, but a changed game can ask anyway. */
	@GameTest
	public void prismIsLockedUntilOneHasHadIt(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		op(player);

		try {
			helper.assertFalse(OwnedPickaxes.has(player, PRISM), "It is unlocked");
			helper.assertValueEqual(EquipPickaxe.ask(player, PRISM), Answer.LOCKED, "answer");
			EquipPickaxe.equip(player, PRISM.id);
			EquipPickaxe.equip(player, "no_such_pickaxe");
			helper.assertTrue(player.getInventory().isEmpty(), "It was given");

			player.setItemInHand(InteractionHand.MAIN_HAND, PRISM.stack());
			helper.assertTrue(AbilityManager.holdsPickaxe(player), "The one from the creative inventory doesn't work");
			// What the server does twice a second. The test in the running game takes it from the creative inventory
			OwnedPickaxes.add(player, PRISM);
			helper.assertValueEqual(EquipPickaxe.ask(player, PRISM), Answer.CARRIED, "answer with one");
			player.getInventory().clearContent();
			EquipPickaxe.equip(player, PRISM.id);
			helper.assertTrue(player.getMainHandItem().is(PRISM.item()), "It can't be equipped once it is unlocked");
		} finally {
			leave(player);
		}

		helper.succeed();
	}

	@GameTest
	public void onlyOneCanBeEquipped(GameTestHelper helper) {
		ServerPlayer player = owner(helper);

		try {
			for (int slot : new int[] {0, 8, 35, Inventory.SLOT_OFFHAND}) {
				player.getInventory().clearContent();
				player.getInventory().setItem(slot, new ItemStack(RexItems.STONE_RAVAGER));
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
		ServerPlayer player = owner(helper);
		Inventory inventory = player.getInventory();

		try {
			for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
				inventory.setItem(slot, new ItemStack(Items.DIRT, slot + 1));
			}

			equip(helper, player, Answer.NO_ROOM, 0);
			// A full hotbar: what was in the hand goes to the free slot
			inventory.setItem(20, ItemStack.EMPTY);
			inventory.setSelectedSlot(4);
			equip(helper, player, Answer.YES, 1);
			helper.assertTrue(player.getMainHandItem().is(RexItems.STONE_RAVAGER), "The pickaxe is not in the hand");
			helper.assertValueEqual(inventory.getItem(20).getCount(), 5, "what was in the hand");

			// A free slot in the hotbar is taken, and nothing moves
			inventory.setItem(4, new ItemStack(Items.DIRT, 5));
			inventory.setItem(7, ItemStack.EMPTY);
			equip(helper, player, Answer.YES, 1);
			helper.assertValueEqual(inventory.getSelectedSlot(), 7, "selected slot");
			helper.assertTrue(player.getMainHandItem().is(RexItems.STONE_RAVAGER), "The pickaxe is not in the hand");
			helper.assertValueEqual(inventory.getItem(4).getCount(), 5, "what was in the hand before");
		} finally {
			leave(player);
		}

		helper.succeed();
	}

	/** Dropped, given away, hung on a wall or put in a chest: whoever equips again only has the new one. */
	@GameTest
	public void theOneFromBeforeIsGone(GameTestHelper helper) {
		ServerPlayer player = owner(helper);
		ServerPlayer friend = player(helper);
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

		try {
			ItemStack stack = bound(player);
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
			friend.getInventory().setItem(1, bound(friend));
			friend.getInventory().setSelectedSlot(1);
			helper.assertTrue(OwnedPickaxes.carries(friend, PRISM) && AbilityManager.holdsPickaxe(friend), "The friend's own pickaxe doesn't work");
			friend.getInventory().setSelectedSlot(0);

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

	/** Not even with cheats, as this one can be earned. */
	@GameTest
	public void ravagerHasToBeEarned(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		op(player);

		try {
			helper.assertValueEqual(EquipPickaxe.ask(player, RAVAGER), Answer.LOCKED, "answer without it");
			EquipPickaxe.equip(player, RAVAGER.id);
			helper.assertTrue(player.getInventory().isEmpty(), "It was given to somebody who doesn't own it");
			list(player).deop(player.nameAndId());
			OwnedPickaxes.add(player, RAVAGER);
			helper.assertValueEqual(EquipPickaxe.ask(player, RAVAGER), Answer.YES, "answer to its owner");
			EquipPickaxe.equip(player, RAVAGER.id);
			helper.assertTrue(player.getMainHandItem().is(RexItems.STONE_RAVAGER) && AbilityManager.holdsPickaxe(player), "It is not in the hand");
			helper.assertFalse(player.getMainHandItem().isDamageableItem(), "It can break");
		} finally {
			leave(player);
		}

		helper.succeed();
	}

	/** Fast, but nothing solid goes at a touch, also under a beacon. */
	@GameTest
	public void ravagerMinesFastButNotAtATouch(GameTestHelper helper) {
		ServerPlayer player = ravager(helper);
		Map<Block, Integer> ticks = Map.of(
				Blocks.STONE, 2, Blocks.DEEPSLATE, 4, Blocks.SMOOTH_BASALT, 2, Blocks.COPPER_ORE, 4, Blocks.DEEPSLATE_COPPER_ORE, 5,
				Blocks.DIRT, 2, Blocks.SAND, 2, Blocks.OAK_LEAVES, 2, Blocks.SHORT_GRASS, 1);
		Map<Block, Integer> hasty = Map.of(
				Blocks.STONE, 2, Blocks.DEEPSLATE, 3, Blocks.SMOOTH_BASALT, 2, Blocks.COPPER_ORE, 3, Blocks.DEEPSLATE_COPPER_ORE, 4,
				Blocks.DIRT, 2, Blocks.SAND, 2, Blocks.OAK_LEAVES, 2, Blocks.SHORT_GRASS, 1);
		ticks.forEach((block, expected) -> helper.assertValueEqual(ticks(helper, player, block), expected, "ticks for " + block));

		// Every ore and rock of the mines as well
		for (Ore ore : Ores.ALL) {
			helper.assertTrue(ticks(helper, player, ore.block()) >= 2, ore.id() + " goes at a touch");
		}

		player.addEffect(new MobEffectInstance(MobEffects.HASTE, 200, 1));
		hasty.forEach((block, expected) -> helper.assertValueEqual(ticks(helper, player, block), expected, "ticks with Haste II for " + block));
		Ores.ALL.forEach(ore -> helper.assertTrue(ticks(helper, player, ore.block()) >= 2, ore.id() + " goes at a touch with Haste II"));
		player.removeEffect(MobEffects.HASTE);
		helper.assertValueEqual(ticks(helper, player, Blocks.BEDROCK), Integer.MAX_VALUE, "ticks for bedrock");

		// The admin panel can make it faster, and only the Stone Ravager
		RexSettings.setFor(player, Settings.RAVAGER_SPEED, 2.0);
		helper.runAfterDelay(2, () -> {
			helper.assertValueEqual(ticks(helper, player, Blocks.DEEPSLATE), 2, "ticks for deepslate at twice the speed");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		});
		helper.runAfterDelay(4, () -> {
			helper.assertValueEqual(player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED), 1.0, "speed of another pickaxe");
			leave(player);
			helper.succeed();
		});
	}

	/** As a game does it: starting to mine isn't enough, and after two ticks it is. */
	@GameTest(padding = PADDING)
	public void ravagerNeedsTwoTicksForStone(GameTestHelper helper) {
		ServerPlayer player = ravager(helper);
		TunnelMining.setEnabled(player, false);
		ServerLevel level = helper.getLevel();
		BlockPos stone = player.blockPosition().offset(0, 1, 2);
		level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
		player.gameMode.handleBlockBreakAction(stone, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.NORTH, level.getMaxY(), 1);
		helper.assertTrue(level.getBlockState(stone).is(Blocks.STONE), "Stone goes at a touch");
		helper.runAfterDelay(2, () -> {
			player.gameMode.handleBlockBreakAction(stone, ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, Direction.NORTH, level.getMaxY(), 2);
			helper.assertTrue(level.getBlockState(stone).isAir(), "Stone is still there after two ticks");
			leave(player);
			helper.succeed();
		});
	}

	/** The block and the one behind it, those below the two, and the two before the player: all with the luck of the Stone Ravager, and nothing of what the Prism of Chaos does. */
	@GameTest(padding = PADDING)
	public void ravagerDigsATunnelWithItsLuck(GameTestHelper helper) {
		ServerPlayer player = ravager(helper);
		ServerLevel level = helper.getLevel();
		BlockPos feet = player.blockPosition();
		level.setBlockAndUpdate(feet.below(), Blocks.STONE.defaultBlockState());
		BlockPos.betweenClosed(feet.offset(-1, -1, 1), feet.offset(1, 3, 5)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
		player.setOnGround(true);
		PrismState.set(player, PrismState.INITIAL.withChaosTicks(1000));
		int charge = PrismState.get(player).charge();

		for (Ability ability : Ability.values()) {
			RexSettings.setFor(player, ability.chance, 1.0);
		}

		RexSettings.setFor(player, Settings.CHAOS_EXTRA, 1.0);
		RexSettings.setFor(player, Settings.CHAOS_RECHARGE, 1.0);
		Map<BlockPos, Double> mined = new HashMap<>();
		UUID id = player.getUUID();
		PlayerBlockBreakEvents.AFTER.register((world, miner, pos, state, blockEntity) -> {
			if (miner instanceof ServerPlayer one && one.getUUID().equals(id)) {
				mined.put(pos.immutable(), OreRolls.luck(one));
			}
		});
		BlockPos target = feet.offset(0, 1, 3);
		helper.assertTrue(player.gameMode.destroyBlock(target), "Block was not broken");
		double luck = StoneRavagerItem.LUCK;
		helper.assertValueEqual(luck, 1.25, "luck of the Stone Ravager");
		helper.assertValueEqual(mined, Map.of(target, luck, target.below(), luck, target.south(), luck, target.south().below(), luck, feet.south(), luck, feet.south().above(), luck), "blocks mined, and with which luck");
		helper.assertValueEqual(PrismState.get(player).charge(), charge, "charge");

		// Down is only one, and whoever wants to can turn the tunnel off
		player.setXRot(80.0F);
		player.gameMode.destroyBlock(feet.below());
		helper.assertValueEqual(mined.size(), 7, "blocks after one more straight down");
		player.setXRot(0.0F);

		// The key of the Prism of Chaos doesn't trap anybody who holds this
		PrismState.set(player, PrismState.INITIAL);
		int requirement = PrismState.get(player).requirement();
		Chaotization.use(player);
		helper.assertValueEqual(PrismState.get(player).requirement(), requirement, "charge that is needed after the key");
		helper.runAfterDelay(20, () -> {
			helper.assertValueEqual(mined.size(), 7, "blocks after a while");
			helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0.0, "The player is trapped");
			leave(player);
			helper.succeed();
		});
	}

	/** Behind is away from the side that the player looks at, not from the player. The Prism of Chaos only mines the one block. */
	@GameTest(padding = PADDING)
	public void ravagerMinesTheBlockBehind(GameTestHelper helper) {
		ServerPlayer player = ravager(helper);
		ServerLevel level = helper.getLevel();
		BlockPos feet = player.blockPosition();
		player.setOnGround(true);
		// Straight ahead, at a wall to the left of a tunnel, up at the ceiling, and at the floor in front of a step
		aim(helper, player, feet.offset(0, 1, 2), new Vec3(0.5, 0.5, 0.0), Set.of(feet.offset(0, 1, 2), feet.offset(0, 0, 2), feet.offset(0, 1, 3), feet.offset(0, 0, 3), feet.offset(0, 0, 1), feet.offset(0, 1, 1)));
		aim(helper, player, feet.offset(1, 1, 2), new Vec3(0.0, 0.5, 0.5), Set.of(feet.offset(1, 1, 2), feet.offset(1, 0, 2), feet.offset(2, 1, 2), feet.offset(2, 0, 2), feet.offset(0, 0, 1), feet.offset(0, 1, 1)));
		aim(helper, player, feet.offset(0, 3, 1), new Vec3(0.5, 0.0, 0.5), Set.of(feet.offset(0, 3, 1), feet.offset(0, 2, 1), feet.offset(0, 4, 1), feet.offset(0, 0, 1), feet.offset(0, 1, 1)));
		aim(helper, player, feet.offset(0, 0, 2), new Vec3(0.5, 1.0, 0.5), Set.of(feet.offset(0, 0, 2), feet.offset(0, 0, 3), feet.offset(0, 0, 1), feet.offset(0, 1, 1)));

		player.setItemInHand(InteractionHand.MAIN_HAND, PRISM.stack());
		Arrays.stream(Ability.values()).forEach(ability -> RexSettings.setFor(player, ability.chance, 0.0));
		aim(helper, player, feet.offset(0, 1, 2), new Vec3(0.5, 0.5, 0.0), Set.of(feet.offset(0, 1, 2), feet.offset(0, 0, 2), feet.offset(0, 0, 1), feet.offset(0, 1, 1)));
		leave(player);
		helper.succeed();
	}

	/** Fills everything around the player, lets them mine one block and checks which ones are gone. @param at the point of the block that they look at */
	private static void aim(GameTestHelper helper, ServerPlayer player, BlockPos target, Vec3 at, Set<BlockPos> expected) {
		ServerLevel level = helper.getLevel();
		BlockPos feet = player.blockPosition();
		List<BlockPos> all = BlockPos.betweenClosedStream(feet.offset(-3, -1, -3), feet.offset(3, 5, 5)).map(BlockPos::immutable)
				.filter(pos -> !pos.equals(feet) && !pos.equals(feet.above())).toList();
		all.forEach(pos -> level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS));
		player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atLowerCornerOf(target).add(at));
		helper.assertTrue(player.gameMode.destroyBlock(target), "Block was not broken");
		Set<BlockPos> gone = all.stream().filter(pos -> level.getBlockState(pos).isAir()).collect(Collectors.toSet());
		helper.assertValueEqual(gone, expected, "blocks gone after mining " + target.subtract(feet));
	}

	/** Also for the rarer ones, which make up for long droughts. */
	@GameTest
	public void oresComeAsOftenAsTheLuckSays(GameTestHelper helper) {
		ores(helper, StoneRavagerItem.LUCK);
		ores(helper, LESS_LUCK);
		helper.succeed();
	}

	private static void ores(GameTestHelper helper, double luck) {
		OreTable stone = SettingValues.NORMAL.tables(MineWorld.NATURA).getFirst();
		RandomGenerator random = RandomGeneratorFactory.of("Xoshiro256PlusPlus").create(7);
		OreDroughts droughts = new OreDroughts();
		Map<Ore, Integer> found = new HashMap<>();
		int blocks = 4_000_000;

		for (int i = 0; i < blocks; i++) {
			OreTable.Entry entry = stone.roll(luck, droughts, random.nextDouble());

			if (entry != null) {
				found.merge(entry.ore(), 1, Integer::sum);
			}
		}

		for (OreTable.Entry entry : stone.entries) {
			double expected = blocks * luck / entry.oneIn();
			double difference = Math.abs(found.getOrDefault(entry.ore(), 0) - expected);
			helper.assertTrue(difference < 5.0 * Math.sqrt(expected) + 1.0, entry.ore().id() + " came " + found.get(entry.ore()) + " times instead of " + expected + " with a luck of " + luck);
		}
	}

	/** Less luck means fewer items from an ore, but never none. */
	@GameTest(padding = PADDING)
	public void ravagerNeverLosesADrop(GameTestHelper helper) {
		ServerPlayer player = ravager(helper);
		ServerLevel level = helper.getLevel();
		BlockPos ore = player.blockPosition().offset(1, 1, 0);
		RexSettings.setFor(player, Settings.RAVAGER_LUCK, LESS_LUCK);
		int mined = 200;

		for (int i = 0; i < mined; i++) {
			// The one below goes with the tunnel, which is another way through the code
			level.setBlockAndUpdate(ore, Blocks.IRON_ORE.defaultBlockState());
			level.setBlockAndUpdate(ore.below(), Blocks.DIAMOND_ORE.defaultBlockState());
			helper.assertTrue(player.gameMode.destroyBlock(ore), "The ore did not break");
		}

		RandomSource random = RandomSource.create(42L);
		int redstone = 0;

		for (int i = 0; i < 20_000; i++) {
			redstone += BlockMiner.applyLuck(Blocks.REDSTONE_ORE.defaultBlockState(), new ItemStack(Items.REDSTONE, 4), LESS_LUCK, random).getCount();
		}

		helper.assertTrue(Math.abs(redstone / 20_000.0 - 3.4) < 0.02, "4 redstone become " + redstone / 20_000.0);
		helper.assertTrue(BlockMiner.applyLuck(Blocks.IRON_ORE.defaultBlockState(), new ItemStack(Items.RAW_IRON), 0.0, random).isEmpty(), "No luck at all gives something");
		helper.runAfterDelay(2, () -> {
			helper.assertValueEqual(Backpack.get(player).count(Items.RAW_IRON), (long) mined, "raw iron");
			helper.assertValueEqual(Backpack.get(player).count(Items.DIAMOND), (long) mined, "diamonds");
			leave(player);
			helper.succeed();
		});
	}

	/** What the Prism of Chaos has started goes on as it began, whatever its owner holds next. */
	@GameTest(maxTicks = 200, padding = PADDING)
	public void switchingPickaxesKeepsTheLuckOfAbilities(GameTestHelper helper) {
		ServerPlayer player = owner(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, PRISM.stack());
		ServerLevel level = helper.getLevel();
		BlockPos middle = player.blockPosition().offset(0, 4, 6);
		BlockPos.betweenClosed(middle.offset(-4, -4, -4), middle.offset(4, 9, 4)).forEach(pos -> level.setBlock(pos, Blocks.IRON_ORE.defaultBlockState(), Block.UPDATE_CLIENTS));
		ActiveEffect pyramid = Ability.PYRAMIDICAL_RUPTURE.start(player, middle);
		take(player);
		EquipPickaxe.equip(player, RAVAGER.id);
		helper.assertTrue(player.getMainHandItem().is(RexItems.STONE_RAVAGER), "The Stone Ravager is not in the hand");
		helper.assertValueEqual(OreRolls.luck(player), StoneRavagerItem.LUCK, "luck by hand");
		helper.succeedWhen(() -> {
			helper.assertFalse(AbilityManager.isActive(pyramid), "The ability is still running");
			helper.assertTrue(pyramid.minedBlocks() > 50, "The pyramid mined only " + pyramid.minedBlocks());
			helper.assertValueEqual(Backpack.get(player).count(Items.RAW_IRON), pyramid.minedBlocks() * 4L, "raw iron");
			helper.assertValueEqual(PrismState.get(player).charge(), pyramid.minedBlocks(), "charge");
			leave(player);
		});
	}

	@GameTest
	public void ravagerOfSomebodyElseIsUseless(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		ServerPlayer friend = player(helper);
		OwnedPickaxes.add(player, RAVAGER);
		EquipPickaxe.equip(player, RAVAGER.id);
		ItemStack stack = take(player);
		friend.setItemInHand(InteractionHand.MAIN_HAND, stack);
		friend.getInventory().tick();
		friend.setOnGround(true);
		helper.assertFalse(AbilityManager.holdsPickaxe(friend), "It digs tunnels for somebody else");
		helper.assertValueEqual(OreRolls.luck(friend), 1.0, "luck of somebody else");
		helper.assertValueEqual(ticks(helper, friend, Blocks.STONE), 150, "ticks for stone, as with an empty hand");
		friend.getInventory().tick();
		helper.runAfterDelay(12, () -> {
			helper.assertFalse(OwnedPickaxes.has(friend, RAVAGER), "Holding it makes it theirs");
			leave(friend);
			leave(player);
			helper.succeed();
		});
	}

	/** Like a game that keeps the button pressed. */
	private static int ticks(GameTestHelper helper, ServerPlayer player, Block block) {
		BlockPos pos = player.blockPosition().offset(1, 1, 0);
		float progress = block.defaultBlockState().getDestroyProgress(player, helper.getLevel(), pos);
		return progress <= 0.0F ? Integer.MAX_VALUE : Math.max(1, (int) Math.ceil(1.0F / progress));
	}

	private static ServerPlayer ravager(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		player.setItemInHand(InteractionHand.MAIN_HAND, RAVAGER.stack());
		player.setOnGround(true);
		return player;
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
		helper.assertValueEqual(EquipPickaxe.ask(player, RAVAGER), answer, "answer");
		EquipPickaxe.equip(player, RAVAGER.id);
		helper.assertValueEqual(player.getInventory().countItem(RexItems.STONE_RAVAGER), pickaxes, "pickaxes in the inventory");
	}

	/** Has nothing at all. */
	private static ServerPlayer player(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		player.getInventory().clearContent();
		return player;
	}

	/** Has nothing but the right to the Stone Ravager. */
	private static ServerPlayer owner(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		OwnedPickaxes.add(player, RAVAGER);
		return player;
	}

	/** A Prism of Chaos as the pickaxes menu once gave them out. */
	private static ItemStack bound(ServerPlayer player) {
		ItemStack stack = PRISM.stack();
		stack.set(PickaxeBond.TYPE, new PickaxeBond(player.getUUID(), player.getScoreboardName(), 0, false));
		return stack;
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
