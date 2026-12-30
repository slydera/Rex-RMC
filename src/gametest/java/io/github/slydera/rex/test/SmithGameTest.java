package io.github.slydera.rex.test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.slydera.rex.AbilityManager;
import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.EquipPickaxe;
import io.github.slydera.rex.OwnedWares;
import io.github.slydera.rex.RexItems;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.mine.MineTravel;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import io.github.slydera.rex.smith.BlacksmithEntity;
import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.ShopRoom;
import io.github.slydera.rex.smith.Smith;
import io.github.slydera.rex.smith.Smith.Answer;
import io.github.slydera.rex.smith.SmithPayloads;
import io.github.slydera.rex.smith.WareRecipe;
import io.github.slydera.rex.smith.WareRecipe.Material;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

/** The blacksmith, what they take for a pickaxe, and what a changed game could try to get one for less. */
public class SmithGameTest {
	private static final Pickaxe PICKAXE = Pickaxe.STONE_RAVAGER;
	private static final WareRecipe RECIPE = WareRecipe.of(PICKAXE);
	/** Farther than any blacksmith can be heard from, so that each test has its own. */
	private static final int PADDING = 40;

	@GameTest
	public void recipeIsTheOneOfTheWiki(GameTestHelper helper) {
		Map<String, Integer> amounts = new HashMap<>();
		RECIPE.materials().forEach(material -> amounts.put(material.id(), material.amount()));
		helper.assertValueEqual(amounts, Map.of("petrified_wood", 1, "chalcedony", 2, "chrysoberyl", 5, "yvonite", 5, "druzurite", 65,
				"quartz", 950, "copper", 650, "basalt", 10_000, "stone", 15_000), "amounts");
		Material copper = material("copper");
		helper.assertTrue(copper.items().containsAll(List.of(Items.COPPER_ORE, Items.DEEPSLATE_COPPER_ORE, Items.RAW_COPPER)), "Copper is only " + copper.items());
		helper.assertTrue(copper.icon().is(Items.COPPER_ORE), "The picture of copper is " + copper.icon());

		for (WareRecipe recipe : WareRecipe.ALL) {
			helper.assertTrue(!(recipe.ware() instanceof Pickaxe pickaxe) || pickaxe.earnable, recipe.ware() + " can be forged, but the panel says that nobody can earn it");
			Set<Item> seen = new HashSet<>();

			for (Material material : recipe.materials()) {
				for (Item item : material.items()) {
					helper.assertTrue(seen.add(item), item + " counts for two materials");
					helper.assertTrue(Backpack.accepts(new ItemStack(item)), item + " doesn't go into the backpack");
				}
			}
		}

		helper.assertTrue(WareRecipe.of(Pickaxe.PRISM_OF_CHAOS) == null, "The Prism of Chaos has a recipe");
		helper.assertTrue(helper.getLevel().getServer().getRecipeManager()
				.byKey(ResourceKey.create(Registries.RECIPE, RexMod.id("prism_of_chaos"))).isEmpty(), "The Prism of Chaos can still be crafted");
		helper.succeed();
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void forgingTakesWhatItNeedsAndNoMore(GameTestHelper helper) {
		ServerPlayer player = customer(helper);
		Backpack backpack = Backpack.get(player);
		// Bit by bit out of every item that counts, from the backpack and the inventory
		backpack.add(Items.SMOOTH_BASALT, 6_000);
		backpack.add(Items.BASALT, 4_100);
		backpack.add(Items.STONE, 1);
		backpack.add(Items.COBBLESTONE, 14_999);
		backpack.add(Items.RAW_COPPER, 600);
		backpack.add(Items.COPPER_ORE, 20);
		player.getInventory().setItem(3, new ItemStack(Items.DEEPSLATE_COPPER_ORE, 40));
		backpack.add(Items.QUARTZ_BLOCK, 950);
		backpack.add(ore("druzurite"), 1);
		player.getInventory().setItem(30, new ItemStack(ore("druzurite"), 64));
		backpack.add(ore("yvonite"), 5);
		backpack.add(ore("chrysoberyl"), 5);
		player.getInventory().setItem(8, new ItemStack(ore("chalcedony"), 2));
		ItemStack keepsake = new ItemStack(ore("petrified_wood"));
		keepsake.set(DataComponents.CUSTOM_NAME, Component.literal("My first one"));
		player.getInventory().setItem(9, keepsake);
		player.getInventory().setItem(10, new ItemStack(Items.DIAMOND, 3));
		helper.assertValueEqual(Smith.forge(player, PICKAXE.id), Answer.MISSING, "answer with nothing but a renamed Petrified Wood");
		helper.assertValueEqual(backpack.count(Items.SMOOTH_BASALT), 6_000L, "basalt after a refusal");

		backpack.add(ore("petrified_wood"), 2);
		helper.assertValueEqual(Smith.forge(player, PICKAXE.id), Answer.YES, "answer with everything");
		helper.assertTrue(OwnedWares.has(player, PICKAXE), "The pickaxe is not theirs");
		helper.assertFalse(OwnedWares.carries(player, PICKAXE), "It went into the inventory instead of the pickaxes menu");
		helper.assertValueEqual(backpack.count(Items.SMOOTH_BASALT) + backpack.count(Items.BASALT), 100L, "basalt left");
		helper.assertValueEqual(backpack.count(Items.STONE) + backpack.count(Items.COBBLESTONE), 0L, "stone left");
		helper.assertValueEqual(owned(player, "copper"), 10L, "copper left");
		helper.assertValueEqual(owned(player, "petrified_wood"), 1L, "Petrified Wood left");

		for (String id : List.of("quartz", "druzurite", "yvonite", "chrysoberyl", "chalcedony")) {
			helper.assertValueEqual(owned(player, id), 0L, id + " left");
		}

		helper.assertTrue(player.getInventory().getItem(9).has(DataComponents.CUSTOM_NAME), "The renamed Petrified Wood is gone");
		helper.assertValueEqual(player.getInventory().countItem(Items.DIAMOND), 3, "diamonds");

		// Twice doesn't cost twice
		give(player);
		helper.assertValueEqual(Smith.forge(player, PICKAXE.id), Answer.OWNED, "answer to a second one");
		assertUntouched(helper, player);

		// It is in the pickaxes menu now, for people without cheats too, and works
		helper.assertValueEqual(EquipPickaxe.ask(player, PICKAXE), EquipPickaxe.Answer.YES, "answer of the pickaxes menu");
		EquipPickaxe.equip(player, PICKAXE.id);
		helper.assertTrue(player.getMainHandItem().is(RexItems.STONE_RAVAGER) && AbilityManager.holdsPickaxe(player), "The pickaxe is not in the hand");
		finish(helper, player);
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void everySingleMaterialIsNeeded(GameTestHelper helper) {
		ServerPlayer player = customer(helper);

		for (Material material : RECIPE.materials()) {
			give(player);
			Item item = material.items().getFirst();
			helper.assertValueEqual(Backpack.get(player).remove(item, 1), 1, material.id() + " in the backpack");
			Map<Item, Long> before = counts(player);
			helper.assertValueEqual(Smith.forge(player, PICKAXE.id), Answer.MISSING, "answer with one " + material.id() + " less");
			helper.assertValueEqual(counts(player), before, "materials after a refusal");
		}

		helper.assertFalse(OwnedWares.has(player, PICKAXE), "The pickaxe is theirs");
		finish(helper, player);
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void changedGamesGetNothing(GameTestHelper helper) {
		ServerPlayer player = customer(helper);
		Vec3 near = player.position();
		give(player);

		for (String id : List.of("", "no_such_pickaxe", "STONE_RAVAGER", Pickaxe.PRISM_OF_CHAOS.id)) {
			helper.assertValueEqual(Smith.forge(player, id), Answer.MISSING, "answer to " + id);
		}

		player.snapTo(near.add(0.0, Smith.REACH + 3.0, 0.0));
		helper.assertValueEqual(Smith.forge(player, PICKAXE.id), Answer.TOO_FAR, "answer from afar");
		player.snapTo(near);
		player.setGameMode(GameType.SPECTATOR);
		helper.assertValueEqual(Smith.forge(player, PICKAXE.id), Answer.MISSING, "answer to a spectator");
		player.setGameMode(GameType.SURVIVAL);
		player.setHealth(0.0F);
		helper.assertValueEqual(Smith.forge(player, PICKAXE.id), Answer.MISSING, "answer to a dead player");
		player.setHealth(20.0F);

		assertUntouched(helper, player);
		helper.assertFalse(OwnedWares.has(player, PICKAXE), "The pickaxe is theirs");
		// The same player with an honest game
		helper.assertValueEqual(Smith.forge(player, PICKAXE.id), Answer.YES, "answer in the end");
		finish(helper, player);
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void strangersHaveToTalkFirst(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		give(player);
		Smith.meet(player, Shop.SMITH);
		helper.assertFalse(Smith.state(player).hasMet(Shop.SMITH), "They met somebody who isn't there");
		BlacksmithEntity smith = smith(helper, player);
		helper.assertValueEqual(Smith.forge(player, PICKAXE.id), Answer.NOT_MET, "answer to a stranger");
		Smith.meet(player, Shop.SMITH);
		helper.assertTrue(Smith.state(player).hasMet(Shop.SMITH), "They have not met");
		smith.discard();
		helper.assertValueEqual(Smith.forge(player, PICKAXE.id), Answer.TOO_FAR, "answer without a blacksmith");
		assertUntouched(helper, player);
		finish(helper, player);
	}

	/** One after the other in the same tick, as a server handles them. */
	@GameTest(padding = PADDING, skyAccess = true)
	public void everybodyPaysForTheirOwn(GameTestHelper helper) {
		ServerPlayer first = customer(helper);
		ServerPlayer second = PrismGameTest.player(helper);
		Smith.meet(second, Shop.SMITH);
		give(first);
		helper.assertValueEqual(Smith.forge(second, PICKAXE.id), Answer.MISSING, "answer to the one without materials");
		helper.assertValueEqual(Smith.forge(first, PICKAXE.id), Answer.YES, "answer to the one with materials");
		helper.assertFalse(OwnedWares.has(second, PICKAXE), "Both have the pickaxe");
		give(second);
		helper.assertValueEqual(Smith.forge(second, PICKAXE.id), Answer.YES, "answer to the second one");
		helper.assertValueEqual(owned(first, "stone") + owned(second, "stone"), 0L, "stone left");
		PrismGameTest.leave(second);
		finish(helper, first);
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void amountsFollowTheirSetting(GameTestHelper helper) {
		ServerPlayer player = customer(helper);
		RexSettings.setFor(player, Settings.RECIPE_AMOUNTS, 1.1);
		SettingValues more = RexSettings.of(player);
		helper.assertValueEqual(material("basalt").needed(more), 11_000L, "basalt at 1.1");
		helper.assertValueEqual(material("copper").needed(more), 715L, "copper at 1.1");
		helper.assertValueEqual(material("petrified_wood").needed(more), 2L, "Petrified Wood at 1.1");
		RexSettings.setFor(player, Settings.RECIPE_AMOUNTS, 0.01);
		SettingValues less = RexSettings.of(player);
		helper.assertValueEqual(material("petrified_wood").needed(less), 1L, "Petrified Wood at 0.01");
		helper.assertValueEqual(material("stone").needed(less), 150L, "stone at 0.01");
		give(player);
		helper.assertValueEqual(owned(player, "stone"), 150L, "stone from the admin panel");
		helper.assertValueEqual(Smith.forge(player, PICKAXE.id), Answer.YES, "answer at 0.01");
		helper.assertValueEqual(owned(player, "stone"), 0L, "stone left");
		RexSettings.setFor(player, Settings.RECIPE_AMOUNTS, null);
		finish(helper, player);
	}

	@GameTest
	public void adminPanelOnlyGivesWhatIsMissing(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		player.getInventory().setItem(5, new ItemStack(Items.COBBLESTONE, 64));
		Backpack.get(player).add(ore("yvonite"), 7);
		give(player);
		helper.assertValueEqual(Backpack.get(player).count(Items.STONE), 15_000L - 64L, "stone");
		helper.assertValueEqual(owned(player, "yvonite"), 7L, "Yvonite");
		Map<Item, Long> before = counts(player);
		give(player);
		helper.assertValueEqual(counts(player), before, "materials after giving them again");
		Smith.giveMaterials(player, Pickaxe.PRISM_OF_CHAOS);
		helper.assertValueEqual(counts(player), before, "materials for a pickaxe without a recipe");
		finish(helper, player);
	}

	@GameTest(maxTicks = 100, padding = PADDING, skyAccess = true)
	public void recipesCanBePinned(GameTestHelper helper) {
		ServerPlayer player = customer(helper);
		Material stone = material("stone");
		helper.assertTrue(!Smith.state(player).isPinned(RECIPE) && Smith.state(player).shows(RECIPE, stone), "Something is pinned or hidden from the start");
		Smith.pin(player, new SmithPayloads.Pin("", "", true));
		Smith.pin(player, new SmithPayloads.Pin("no_such_pickaxe", "", true));
		Smith.pin(player, new SmithPayloads.Pin(Pickaxe.PRISM_OF_CHAOS.id, "", true));
		Smith.pin(player, new SmithPayloads.Pin(PICKAXE.id, "no_such_material", false));
		helper.assertTrue(Smith.state(player).pinned().isEmpty() && Smith.state(player).hidden().isEmpty(), "Nonsense was pinned: " + Smith.state(player));

		Smith.pin(player, new SmithPayloads.Pin(PICKAXE.id, "", true));
		Smith.pin(player, new SmithPayloads.Pin(PICKAXE.id, "", true));
		Smith.pin(player, new SmithPayloads.Pin(PICKAXE.id, stone.id(), false));
		Smith.pin(player, new SmithPayloads.Pin(PICKAXE.id, stone.id(), false));
		Smith.pin(player, new SmithPayloads.Pin(PICKAXE.id, "copper", false));
		Smith.pin(player, new SmithPayloads.Pin(PICKAXE.id, "copper", true));
		helper.assertValueEqual(Smith.state(player), new Smith.State(List.of(Shop.SMITH.id), List.of(PICKAXE.id), List.of(PICKAXE.id + "/stone")), "pins");
		helper.assertTrue(Smith.state(player).isPinned(RECIPE) && !Smith.state(player).shows(RECIPE, stone) && Smith.state(player).shows(RECIPE, material("copper")), "The wrong things are shown");

		// Death and other worlds change nothing
		player.setHealth(0.0F);
		ServerPlayer next = helper.getLevel().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
		helper.assertValueEqual(Smith.state(next), new Smith.State(List.of(Shop.SMITH.id), List.of(PICKAXE.id), List.of(PICKAXE.id + "/stone")), "pins after death");

		// Pinned again, it is whole again
		Smith.pin(next, new SmithPayloads.Pin(PICKAXE.id, "", false));
		helper.assertValueEqual(Smith.state(next), new Smith.State(List.of(Shop.SMITH.id), List.of(), List.of()), "pins at the end");
		Smith.pin(next, new SmithPayloads.Pin(PICKAXE.id, "", true));
		Smith.pin(next, new SmithPayloads.Pin(PICKAXE.id, stone.id(), false));

		// Whoever has the pickaxe needs no recipe, wherever it is from
		next.getInventory().setItem(4, PICKAXE.stack());
		helper.runAfterDelay(25, () -> {
			helper.assertTrue(OwnedWares.has(next, PICKAXE), "The pickaxe is not theirs");
			helper.assertValueEqual(Smith.state(next), new Smith.State(List.of(Shop.SMITH.id), List.of(), List.of()), "pins of an owner");
			Smith.pin(next, new SmithPayloads.Pin(PICKAXE.id, "", true));
			helper.assertFalse(Smith.state(next).isPinned(RECIPE), "An owner pinned the recipe");
			finish(helper, next);
		});
	}

	@GameTest(maxTicks = 100, padding = PADDING, skyAccess = true)
	public void nothingHarmsOrMovesTheBlacksmith(GameTestHelper helper) {
		ServerPlayer player = customer(helper);
		ServerLevel level = helper.getLevel();
		BlacksmithEntity smith = level.getEntitiesOfClass(BlacksmithEntity.class, player.getBoundingBox().inflate(8.0)).getFirst();
		Vec3 place = smith.position();
		float yaw = smith.getYRot();
		helper.assertFalse(smith.hurtServer(level, level.damageSources().playerAttack(player), 1000.0F), "A player could hurt them");
		helper.assertFalse(smith.hurtServer(level, level.damageSources().wither(), 1000.0F), "The Wither could hurt them");
		helper.assertFalse(smith.hurtServer(level, level.damageSources().inWall(), 1000.0F), "They can suffocate");
		helper.assertFalse(smith.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 200)) || smith.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200)), "Potions work on them");
		helper.assertFalse(smith.isPushable() || smith.canBeLeashed() || smith.canUsePortal(false), "They can be moved");
		helper.assertFalse(smith.saveAsPassenger(TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess())), "They are saved");

		// Whatever somebody holds, they get a talk and keep the item
		ItemStack tag = new ItemStack(Items.NAME_TAG);
		tag.set(DataComponents.CUSTOM_NAME, Component.literal("Dinnerbone"));

		for (ItemStack stack : List.of(tag, new ItemStack(Items.LEAD), new ItemStack(Items.SHEARS), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.SADDLE), ItemStack.EMPTY)) {
			player.setItemInHand(InteractionHand.MAIN_HAND, stack.copy());
			helper.assertTrue(player.interactOn(smith, InteractionHand.MAIN_HAND, Vec3.ZERO).consumesAction(), "Nothing happens with " + stack);
			helper.assertTrue(ItemStack.matches(player.getMainHandItem(), stack), stack + " was used up");
		}

		helper.assertTrue(!smith.hasCustomName() && !smith.isLeashed(), "They have a new name or a lead");

		// Wind, explosions, a fishing rod, water and a boat
		level.explode(null, place.x + 1.0, place.y + 1.0, place.z, 3.0F, Level.ExplosionInteraction.NONE);
		smith.push(1.0, 1.0, 1.0);
		smith.setDeltaMovement(new Vec3(1.0, 0.5, 1.0));
		BlockPos feet = BlockPos.containing(place);
		level.setBlockAndUpdate(feet, Blocks.WATER.defaultBlockState());
		Boat boat = EntityTypes.OAK_BOAT.create(level, EntitySpawnReason.COMMAND);
		boat.snapTo(place.add(0.2, 0.0, 0.0));
		boat.setNoGravity(true);
		level.addFreshEntity(boat);
		helper.assertFalse(smith.startRiding(boat), "They got into a boat");
		// Behind them
		player.snapTo(place.add(0.0, 0.0, -2.0));

		helper.onEachTick(() -> {
			helper.assertValueEqual(smith.position(), place, "where they stand");
			helper.assertTrue(smith.getYRot() == yaw && smith.yBodyRot == yaw, "They turned away from the anvil");
			helper.assertFalse(smith.isPassenger(), "They sit in the boat");
		});
		helper.runAfterDelay(80, () -> {
			helper.assertTrue(smith.isAlive() && smith.getHealth() == smith.getMaxHealth(), "They are hurt");
			level.setBlockAndUpdate(feet, Blocks.AIR.defaultBlockState());
			boat.discard();
			finish(helper, player);
		});
	}

	/** In the real place: always one, whatever happens to them. Ticks fly by here, and the chunks need their time. */
	@GameTest(maxTicks = 20_000)
	public void thereIsAlwaysExactlyOne(GameTestHelper helper) {
		ShopRoom smithy = ShopRoom.ALL.getFirst();
		ServerPlayer player = PrismGameTest.player(helper);
		helper.assertTrue(MineTravel.join(player, smithy.world()), "Could not join");
		player.hasChangedDimension();
		ServerLevel level = player.level();
		// Only the chunk that a player is in ticks here
		player.snapTo(smithy.keeper().add(-3.0, 0.0, 0.0));
		level.getChunkSource().move(player);
		helper.assertTrue(smithy.inside().contains(smithy.keeper()) && smithy.inside().contains(player.position()), "The room is somewhere else");
		helper.assertTrue(ShopRoom.at(level, player.position()) == smithy, "The player is not in the house");
		helper.assertTrue(ShopRoom.at(helper.getLevel(), player.position()) == null, "There is a house in the overworld");
		helper.assertTrue(ShopRoom.at(level, player.position().add(100.0, 0.0, 0.0)) == null, "The house is everywhere");

		helper.startSequence()
				.thenWaitUntil(() -> assertOne(helper, level, smithy))
				.thenExecute(() -> {
					helper.assertTrue(Smith.isNear(player, Shop.SMITH), "They are not near each other");
					// What the command does, but only here
					smiths(level, smithy).getFirst().kill(level);
				})
				.thenIdle(30)
				.thenWaitUntil(() -> assertOne(helper, level, smithy))
				.thenExecute(() -> {
					for (int i = 0; i < 3; i++) {
						add(level, smithy.keeper().add(-i, 0.0, 0.0));
					}
				})
				.thenIdle(2)
				.thenWaitUntil(() -> assertOne(helper, level, smithy))
				.thenExecute(() -> smiths(level, smithy).getFirst().snapTo(smithy.keeper().add(-2.0, 1.0, 1.0), 40.0F, 0.0F))
				.thenIdle(2)
				.thenWaitUntil(() -> assertOne(helper, level, smithy))
				.thenExecute(() -> smiths(level, smithy).getFirst().discard())
				.thenIdle(2)
				.thenWaitUntil(() -> assertOne(helper, level, smithy))
				.thenExecute(() -> PrismGameTest.leave(player))
				.thenSucceed();
	}

	private static void assertOne(GameTestHelper helper, ServerLevel level, ShopRoom smithy) {
		List<BlacksmithEntity> smiths = smiths(level, smithy);
		helper.assertValueEqual(smiths.size(), 1, "blacksmiths");
		BlacksmithEntity smith = smiths.getFirst();
		helper.assertTrue(smith.isAlive() && smith.position().distanceTo(smithy.keeper()) < 0.01, "They stand at " + smith.position());
		helper.assertTrue(smith.getYRot() == smithy.yaw() && smith.yBodyRot == smithy.yaw(), "They look to " + smith.getYRot());
	}

	private static List<BlacksmithEntity> smiths(ServerLevel level, ShopRoom smithy) {
		return List.copyOf(level.getEntitiesOfClass(BlacksmithEntity.class, smithy.inside().inflate(32.0)));
	}

	/** Somebody who knows the blacksmith, and stands in front of them. */
	private static ServerPlayer customer(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		player.getInventory().clearContent();
		smith(helper, player);
		Smith.meet(player, Shop.SMITH);
		helper.assertTrue(Smith.state(player).hasMet(Shop.SMITH), "They have not met");
		return player;
	}

	private static BlacksmithEntity smith(GameTestHelper helper, ServerPlayer player) {
		return add(helper.getLevel(), player.position().add(0.0, 0.0, 2.0));
	}

	private static BlacksmithEntity add(ServerLevel level, Vec3 pos) {
		BlacksmithEntity smith = BlacksmithEntity.TYPE.create(level, EntitySpawnReason.STRUCTURE);
		smith.snapTo(pos, 0.0F, 0.0F);
		level.addFreshEntity(smith);
		return smith;
	}

	private static Material material(String id) {
		return RECIPE.materials().stream().filter(material -> material.id().equals(id)).findFirst().orElseThrow();
	}

	private static Item ore(String id) {
		return Ores.byId(id).block().asItem();
	}

	private static void give(ServerPlayer player) {
		Smith.giveMaterials(player, PICKAXE);
	}

	private static long owned(ServerPlayer player, String material) {
		return material(material).owned(player.getInventory(), Backpack.get(player)::count);
	}

	private static Map<Item, Long> counts(ServerPlayer player) {
		Map<Item, Long> counts = new HashMap<>();
		RECIPE.materials().forEach(material -> material.items().forEach(item -> counts.put(item, Backpack.get(player).count(item) + player.getInventory().countItem(item))));
		return counts;
	}

	/** Exactly what one pickaxe needs is still there. */
	private static void assertUntouched(GameTestHelper helper, ServerPlayer player) {
		for (Material material : RECIPE.materials()) {
			helper.assertTrue(owned(player, material.id()) >= material.amount(), "There is not enough " + material.id() + " any more: " + owned(player, material.id()));
		}
	}

	private static void finish(GameTestHelper helper, ServerPlayer player) {
		helper.getLevel().getEntitiesOfClass(BlacksmithEntity.class, player.getBoundingBox().inflate(PADDING - 8)).forEach(Entity::discard);
		PrismGameTest.leave(player);
		helper.succeed();
	}
}
