package io.github.slydera.rex.test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Queue;
import java.util.WeakHashMap;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import io.github.slydera.rex.Ability;
import io.github.slydera.rex.AbilityManager;
import io.github.slydera.rex.ActiveEffect;
import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.BlockMiner;
import io.github.slydera.rex.Chaotization;
import io.github.slydera.rex.PrismConfig;
import io.github.slydera.rex.PrismState;
import io.github.slydera.rex.PrismVisuals;
import io.github.slydera.rex.PyramidicalRupture;
import io.github.slydera.rex.RexItems;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.TunnelMining;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.cave.CaveRolls;
import io.github.slydera.rex.mine.MineAccess;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.settings.PlayerChoices;
import io.github.slydera.rex.settings.Settings;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Every test works in its own cube of blocks around {@link #MIDDLE}, far enough from the next test for all abilities. */
public class PrismGameTest {
	private static final BlockPos MIDDLE = new BlockPos(4, 24, 4);
	private static final int REACH = 12;
	private static final int PADDING = 56;
	private static final int PYRAMID_REACH = PrismConfig.PYRAMID_BASE / 2;

	@GameTest(maxTicks = 200, padding = PADDING, skyAccess = true)
	public void refractionMinesAtMostEight(GameTestHelper helper) {
		fill(helper, Blocks.STONE);
		ServerPlayer player = player(helper);
		List<ActiveEffect> rays = new ArrayList<>();

		for (int i = 0; i < 20; i++) {
			BlockPos origin = helper.absolutePos(MIDDLE.offset(i % 5 * 4 - 8, i / 5 * 4 - 6, 6));
			helper.getLevel().removeBlock(origin, false);
			player.setYRot(i * 37.0F);
			player.setXRot(i * 17.0F % 120.0F - 60.0F);
			rays.add(Ability.LIGHT_REFRACTION.start(player, origin));
		}

		helper.succeedWhen(() -> {
			assertEnded(helper, player, rays);

			for (ActiveEffect ray : rays) {
				helper.assertTrue(ray.minedBlocks() >= 1 && ray.minedBlocks() <= 8, "A ray mined " + ray.minedBlocks() + " blocks");
			}

			log("20 refractions mined " + rays.stream().map(ActiveEffect::minedBlocks).toList());
			leave(player);
		});
	}

	@GameTest(maxTicks = 200, padding = PADDING, skyAccess = true)
	public void refractionSparesBlocksBelowPlayer(GameTestHelper helper) {
		fill(helper, Blocks.STONE);
		ServerPlayer player = player(helper);
		player.setXRot(90.0F);
		BlockPos feet = player.blockPosition();
		ActiveEffect ray = Ability.LIGHT_REFRACTION.start(player, feet);
		helper.succeedWhen(() -> {
			assertEnded(helper, player, List.of(ray));
			helper.assertTrue(helper.getLevel().getBlockState(feet.below()).is(Blocks.STONE), "The block below the player is gone");
			leave(player);
		});
	}

	@GameTest(maxTicks = 200, padding = PADDING, skyAccess = true)
	public void shotgunMinesAndCleansUp(GameTestHelper helper) {
		runInStone(helper, Ability.COLOR_SHOTGUN, 30, 0);
	}

	@GameTest(maxTicks = 200, padding = PADDING, skyAccess = true)
	public void everyFourteenthShotgunIsABeam(GameTestHelper helper) {
		// The area holds 9 blocks of the beam's length; about 12.6 blocks per step
		runInStone(helper, Ability.COLOR_SHOTGUN, 80, PrismConfig.PRISM_BEAM_EVERY - 1);
	}

	/** It used to mine everything on the crosshair, and without a block to mine the way in front of the player stayed blocked. */
	@GameTest(maxTicks = 300)
	public void shotgunLeavesTheCrosshairAlone(GameTestHelper helper) {
		float[] pitches = {0.0F, -4.0F, -10.0F, 4.0F, 8.0F, 8.0F, 14.0F, 14.0F, 0.0F, -4.0F, -10.0F, 8.0F};
		int beams = 8;
		List<ServerPlayer> players = new ArrayList<>();
		List<ActiveEffect> effects = new ArrayList<>();
		int[] tick = {0};
		int[] stuck = new int[pitches.length];

		for (int i = 0; i < pitches.length; i++) {
			ServerPlayer player = player(helper);

			for (Ability ability : Ability.values()) {
				RexSettings.setFor(player, ability.chance, 0.0);
			}

			player.setNoGravity(true);
			player.snapTo(3000.5 + i * 32, 160.0, 3000.5, 0.0F, pitches[i]);
			player.setYHeadRot(0.0F);
			// What the pickaxe does in the hand of a real player, which this one's hands know nothing of
			player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE).setBaseValue(9.0);
			players.add(player);
		}

		helper.onEachTick(() -> {
			// Chunks need some time to load
			int time = ++tick[0] - 100;

			for (int i = 0; i < players.size() && time >= 0 && time <= 120; i++) {
				ServerPlayer player = players.get(i);
				ServerLevel level = player.level();

				if (time == 0) {
					BlockPos feet = player.blockPosition();
					BlockPos.betweenClosed(feet.offset(-9, -9, -2), feet.offset(9, 14, 44)).forEach(pos -> level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS));
					level.removeBlock(feet, false);
					level.removeBlock(feet.above(), false);
					continue;
				}

				// Somebody who keeps the mouse button and W pressed
				double before = player.getZ();
				boolean canMine = player.pick(player.blockInteractionRange(), 1.0F, false) instanceof BlockHitResult hit
						&& hit.getType() == HitResult.Type.BLOCK && player.gameMode.destroyBlock(hit.getBlockPos());

				if (time == 5 || time == 55) {
					PrismState.set(player, PrismState.get(player).withShotguns(i >= beams ? PrismConfig.PRISM_BEAM_EVERY - 1 : 0));
					effects.add(Ability.COLOR_SHOTGUN.start(player, player.blockPosition()));
				}

				player.move(MoverType.SELF, new Vec3(0.0, -0.4, 0.216));

				if (!canMine && player.getZ() - before < 0.05) {
					stuck[i]++;
				}
			}
		});
		helper.runAfterDelay(290, () -> {
			log("shotguns and beams around the crosshair mined " + effects.stream().map(ActiveEffect::minedBlocks).toList() + ", stuck " + Arrays.toString(stuck));
			players.forEach(PrismGameTest::leave);
			helper.assertTrue(effects.stream().allMatch(effect -> effect.minedBlocks() > 50), "The shotgun mines too little");
			// A moment at a corner is normal; it was 50 to 100 ticks
			helper.assertTrue(Arrays.stream(stuck).allMatch(ticks -> ticks <= 20), "A player got stuck: " + Arrays.toString(stuck));
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 400, padding = PADDING, skyAccess = true)
	public void burstMinesAndCleansUp(GameTestHelper helper) {
		runInStone(helper, Ability.PRISM_BURST, 100, 0);
	}

	@GameTest(maxTicks = 200, padding = PADDING, skyAccess = true)
	public void burstOrbsFlyStraight(GameTestHelper helper) {
		fill(helper, Blocks.STONE);
		ServerPlayer player = player(helper);
		Vec3 center = Vec3.atCenterOf(helper.absolutePos(MIDDLE));
		Map<Integer, List<Vec3>> paths = new HashMap<>();
		ActiveEffect burst = Ability.PRISM_BURST.start(player, helper.absolutePos(MIDDLE));
		helper.onEachTick(() -> {
			for (Display.ItemDisplay display : displays(helper, player)) {
				if (display.position().distanceTo(center) > 0.01) {
					paths.computeIfAbsent(display.getId(), id -> new ArrayList<>()).add(display.position());
				}
			}
		});
		helper.succeedWhen(() -> {
			assertEnded(helper, player, List.of(burst));
			helper.assertValueEqual(paths.size(), PrismConfig.BURST_ORBS, "orbs");
			double farthest = 0.0;

			for (List<Vec3> path : paths.values()) {
				Vec3 direction = path.getFirst().subtract(center).normalize();
				helper.assertTrue(path.size() <= PrismConfig.BURST_ORB_TICKS, "An orb flew for " + path.size() + " ticks");

				for (Vec3 pos : path) {
					double distance = pos.distanceTo(center);
					farthest = Math.max(farthest, distance);
					helper.assertTrue(pos.distanceTo(center.add(direction.scale(distance))) < 0.01, "An orb left its line");
				}
			}

			log("burst mined " + burst.minedBlocks() + ", orbs flew " + paths.values().stream().map(List::size).toList() + " ticks, farthest " + farthest);
			leave(player);
		});
	}

	@GameTest(maxTicks = 200, padding = PADDING, skyAccess = true)
	public void pyramidSparesChestAndBedrock(GameTestHelper helper) {
		fill(helper, Blocks.STONE);
		ServerPlayer player = player(helper);
		BlockPos chest = MIDDLE.offset(2, 0, 1);
		BlockPos bedrock = MIDDLE.offset(-2, -2, 1);
		helper.setBlock(chest, Blocks.CHEST);
		helper.setBlock(bedrock, Blocks.BEDROCK);
		helper.setBlock(MIDDLE, Blocks.AIR);
		helper.getLevel().setBlockAndUpdate(player.blockPosition().below(), Blocks.BEDROCK.defaultBlockState());
		ActiveEffect pyramid = Ability.PYRAMIDICAL_RUPTURE.start(player, helper.absolutePos(MIDDLE));
		helper.succeedWhen(() -> {
			assertEnded(helper, player, List.of(pyramid));
			helper.assertBlockPresent(Blocks.CHEST, chest);
			helper.assertBlockPresent(Blocks.BEDROCK, bedrock);
			int bottom = -PrismConfig.PYRAMID_DEPTH;
			int top = bottom + PrismConfig.PYRAMID_HEIGHT - 1;
			helper.assertBlockPresent(Blocks.AIR, MIDDLE.offset(PYRAMID_REACH, bottom, PYRAMID_REACH));
			helper.assertBlockPresent(Blocks.STONE, MIDDLE.offset(PYRAMID_REACH + 1, bottom, PYRAMID_REACH));
			helper.assertBlockPresent(Blocks.AIR, MIDDLE.offset(0, top, 0));
			helper.assertBlockPresent(Blocks.STONE, MIDDLE.offset(1, top, 0));
			helper.assertBlockPresent(Blocks.STONE, MIDDLE.offset(0, top + 1, 0));
			int volume = pyramidVolume();
			log("pyramid mined " + pyramid.minedBlocks() + " of " + volume);
			// Less the origin, chest, bedrock, and the room and floor of the player
			helper.assertValueInBetween(volume - 10, pyramid.minedBlocks(), volume - 3, "blocks mined");
			helper.assertValueEqual(PrismState.get(player).charge(), pyramid.minedBlocks(), "charge");
			leave(player);
		});
	}

	@GameTest(maxTicks = 200, padding = PADDING, skyAccess = true)
	public void pyramidMultipliesOres(GameTestHelper helper) {
		fill(helper, Blocks.IRON_ORE);
		ServerPlayer player = player(helper);
		ActiveEffect pyramid = Ability.PYRAMIDICAL_RUPTURE.start(player, helper.absolutePos(MIDDLE));
		helper.succeedWhen(() -> {
			assertEnded(helper, player, List.of(pyramid));
			int raw = count(helper, player, Items.RAW_IRON);
			log("pyramid turned " + pyramid.minedBlocks() + " iron ore into " + raw + " raw iron");
			helper.assertValueEqual(raw, pyramid.minedBlocks() * 4, "raw iron");
			leave(player);
		});
	}

	@GameTest
	public void fractionalLuckIsFairOnAverage(GameTestHelper helper) {
		RandomSource random = RandomSource.create(42L);
		int rolls = 20000;
		long total = 0;

		for (int i = 0; i < rolls; i++) {
			int count = BlockMiner.applyLuck(Blocks.DIAMOND_ORE.defaultBlockState(), new ItemStack(Items.DIAMOND), PrismConfig.PICKAXE_LUCK * PrismConfig.REFRACTION_LUCK, random).getCount();
			helper.assertTrue(count == 4 || count == 5, "Got " + count + " diamonds");
			total += count;
		}

		double mean = (double) total / rolls;
		log("mean drop at luck x4.5: " + mean);
		// The standard error is 0.0035
		helper.assertTrue(Math.abs(mean - 4.5) < 0.02, "The mean is " + mean);
		ItemStack stone = BlockMiner.applyLuck(Blocks.STONE.defaultBlockState(), new ItemStack(Items.COBBLESTONE), 6.75, random);
		helper.assertValueEqual(stone.getCount(), 1, "cobblestone");
		helper.succeed();
	}

	@GameTest(maxTicks = 200, padding = PADDING, skyAccess = true)
	public void handMiningIsInstantLuckyAndDelivered(GameTestHelper helper) {
		fill(helper, Blocks.AIR);
		ServerPlayer player = player(helper);
		ServerLevel level = helper.getLevel();
		BlockPos ore = player.blockPosition().offset(1, 1, 0);

		for (Block block : List.of(Blocks.OBSIDIAN, Blocks.REINFORCED_DEEPSLATE, Blocks.STONE)) {
			level.setBlockAndUpdate(ore, block.defaultBlockState());
			player.setOnGround(true);
			helper.assertTrue(block.defaultBlockState().getDestroyProgress(player, level, ore) >= 1.0F, block + " is not mined at once");
		}

		level.setBlockAndUpdate(ore, Blocks.BEDROCK.defaultBlockState());
		helper.assertTrue(level.getBlockState(ore).getDestroyProgress(player, level, ore) <= 0.0F, "Bedrock can be mined");

		for (int i = 0; i < 10; i++) {
			level.setBlockAndUpdate(ore, Blocks.IRON_ORE.defaultBlockState());
			helper.assertTrue(player.gameMode.destroyBlock(ore), "The ore did not break");
		}

		// Counted at once, before any ability has run
		helper.assertValueEqual(PrismState.get(player).charge(), 10, "charge");

		helper.runAfterDelay(2, () -> {
			helper.assertValueEqual(Backpack.get(player).count(Items.RAW_IRON), 20L, "raw iron in the backpack");
			helper.assertValueEqual(player.getInventory().countItem(Items.RAW_IRON), 0, "raw iron in the inventory");
			leave(player);
			helper.succeed();
		});
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void tunnelMiningTakesTheBlockBelow(GameTestHelper helper) {
		fill(helper, Blocks.STONE);
		ServerPlayer player = player(helper);
		ServerLevel level = helper.getLevel();
		BlockPos feet = player.blockPosition();
		player.setOnGround(true);

		// Eye level: the block at the feet goes too, the floor stays
		BlockPos front = feet.offset(0, 1, 1);
		helper.assertTrue(player.gameMode.destroyBlock(front), "Block was not broken");
		helper.assertTrue(level.getBlockState(front).isAir() && level.getBlockState(front.below()).isAir(), "There is no way through");
		helper.assertTrue(level.getBlockState(front.below(2)).is(Blocks.STONE), "The floor is gone");
		helper.assertValueEqual(PrismState.get(player).charge(), 2, "charge");

		// Feet level: no hole in the floor, also in a jump
		BlockPos side = feet.offset(1, 0, 0);
		player.gameMode.destroyBlock(side);
		helper.assertTrue(level.getBlockState(side.below()).is(Blocks.STONE), "The floor beside the player is gone");
		player.setOnGround(false);
		player.setPos(player.position().add(0.0, 1.2, 0.0));
		BlockPos jumped = feet.offset(-1, 1, 0);
		player.gameMode.destroyBlock(jumped);
		helper.assertTrue(level.getBlockState(jumped.below()).isAir(), "Jumping stops the block below from being mined");
		helper.assertTrue(level.getBlockState(jumped.below(2)).is(Blocks.STONE), "Jumping digs into the floor");

		// Blocks with contents are spared
		BlockPos overChest = feet.offset(0, 1, -1);
		level.setBlockAndUpdate(overChest.below(), Blocks.CHEST.defaultBlockState());
		player.gameMode.destroyBlock(overChest);
		helper.assertTrue(level.getBlockState(overChest.below()).is(Blocks.CHEST), "The chest is gone");

		// Off, as every player may choose
		PlayerChoices.choose(player, Map.of(Settings.TUNNEL.id, false));
		helper.assertFalse(TunnelMining.isEnabled(player), "It is still on");
		BlockPos single = feet.offset(1, 1, 1);
		player.gameMode.destroyBlock(single);
		helper.assertTrue(level.getBlockState(single.below()).is(Blocks.STONE), "The block below goes when turned off");
		PlayerChoices.choose(player, Map.of(Settings.TUNNEL.id, true));
		helper.assertTrue(TunnelMining.isEnabled(player), "It is still off");
		level.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), "rex charge");
		helper.assertFalse(PrismState.get(player).ready(), "A player without permission can charge");
		leave(player);
		helper.succeed();
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void tunnelMiningClearsTheWayInFront(GameTestHelper helper) {
		fill(helper, Blocks.STONE);
		ServerPlayer player = player(helper);
		ServerLevel level = helper.getLevel();
		BlockPos feet = player.blockPosition();
		player.setOnGround(true);
		BlockPos far = feet.offset(0, 3, 8);

		// Straight on and slightly to the side, in all four directions
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			for (float turn : new float[] {0.0F, 30.0F, -30.0F}) {
				BlockPos front = feet.relative(direction);
				level.setBlockAndUpdate(far, Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(front, Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(front.above(), Blocks.STONE.defaultBlockState());
				player.setYRot(direction.toYRot() + turn);
				player.gameMode.destroyBlock(far);
				helper.assertTrue(level.getBlockState(front).isAir() && level.getBlockState(front.above()).isAir(), "The way " + direction + " is blocked");
				helper.assertTrue(level.getBlockState(front.below()).is(Blocks.STONE) && level.getBlockState(front.above(2)).is(Blocks.STONE), "Too much is gone");
				helper.assertTrue(level.getBlockState(front.relative(direction)).is(Blocks.STONE), "The way is more than one block long");
			}
		}

		// With nothing in front, only the mined block and the one below it go
		level.setBlockAndUpdate(far, Blocks.STONE.defaultBlockState());
		level.setBlockAndUpdate(far.below(), Blocks.STONE.defaultBlockState());
		int before = stoneLeft(helper);
		player.gameMode.destroyBlock(far);
		helper.assertValueEqual(before - stoneLeft(helper), 2, "blocks gone");
		leave(player);
		helper.succeed();
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void miningDownTakesOneBlock(GameTestHelper helper) {
		fill(helper, Blocks.STONE);
		ServerPlayer player = player(helper);
		ServerLevel level = helper.getLevel();
		BlockPos feet = player.blockPosition();
		BlockPos front = feet.south();
		player.setYRot(Direction.SOUTH.toYRot());

		// Straight down and at the floor ahead, standing and falling, also when the view is not that steep
		for (boolean onGround : new boolean[] {true, false}) {
			for (BlockPos floor : List.of(feet.below(), feet.offset(0, -1, 2))) {
				player.setOnGround(onGround);
				int before = stoneLeft(helper);
				player.gameMode.destroyBlock(floor);
				helper.assertValueEqual(before - stoneLeft(helper), 1, "blocks gone at " + floor.subtract(feet) + (onGround ? "" : " in the air"));
				level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
			}
		}

		// Falling down the shaft, the edge of it can be at the level of the feet
		player.setXRot(85.0F);
		int before = stoneLeft(helper);
		player.gameMode.destroyBlock(feet.east());
		helper.assertValueEqual(before - stoneLeft(helper), 1, "blocks gone at the edge");
		helper.assertTrue(level.getBlockState(front).is(Blocks.STONE), "The block in front is gone");

		// Straight on again
		player.setXRot(0.0F);
		player.setOnGround(true);
		player.gameMode.destroyBlock(front.above());
		helper.assertTrue(level.getBlockState(front).isAir(), "There is no way through any more");
		leave(player);
		helper.succeed();
	}

	/** The same rate as without the extra blocks: 100 for 8,500 blocks, not 400. */
	@GameTest(maxTicks = 400, padding = PADDING, skyAccess = true)
	public void tunnelMiningDoesNotTriggerMoreAbilities(GameTestHelper helper) {
		fill(helper, Blocks.AIR);
		ServerPlayer player = player(helper);
		ServerLevel level = helper.getLevel();
		BlockPos pos = player.blockPosition().offset(1, 1, 0);
		BlockPos front = player.blockPosition().offset(0, 0, 1);
		int mined = 8500;

		for (int i = 0; i < mined; i++) {
			level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_NONE);
			level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_NONE);
			level.setBlock(front, Blocks.STONE.defaultBlockState(), Block.UPDATE_NONE);
			level.setBlock(front.above(), Blocks.STONE.defaultBlockState(), Block.UPDATE_NONE);
			player.gameMode.destroyBlock(pos);
			helper.assertTrue(level.getBlockState(pos.below()).isAir() && level.getBlockState(front.above()).isAir(), "The extra blocks were not mined");
			AbilityManager.endAll(player);
		}

		int shotguns = PrismState.get(player).shotguns();
		log(mined + " blocks with three extra each triggered " + shotguns + " shotguns, 100 expected");
		// Five standard deviations
		helper.assertValueInBetween(50, shotguns, 150, "shotguns");
		leave(player);
		helper.succeed();
	}

	@GameTest(maxTicks = 400, padding = PADDING, skyAccess = true)
	public void handMiningTriggersAbilitiesAtTheirRates(GameTestHelper helper) {
		fill(helper, Blocks.AIR);
		ServerPlayer player = player(helper);
		ServerLevel level = helper.getLevel();
		BlockPos pos = player.blockPosition().offset(1, 1, 0);
		int before = PrismState.get(player).shotguns();
		int mined = 8500;

		for (int i = 0; i < mined; i++) {
			level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_NONE);
			player.gameMode.destroyBlock(pos);
			AbilityManager.endAll(player);
		}

		int shotguns = PrismState.get(player).shotguns() - before;
		log(mined + " blocks triggered " + shotguns + " shotguns, 100 expected");
		// Five standard deviations
		helper.assertValueInBetween(50, shotguns, 150, "shotguns");
		assertNoDisplays(helper, player);
		leave(player);
		helper.succeed();
	}

	@GameTest(maxTicks = 200, padding = PADDING, skyAccess = true)
	public void protectionEventsAreRespected(GameTestHelper helper) {
		fill(helper, Blocks.STONE);
		ServerPlayer player = player(helper);
		UUID id = player.getUUID();
		PlayerBlockBreakEvents.BEFORE.register((level, breaker, pos, state, blockEntity) -> !breaker.getUUID().equals(id));
		ActiveEffect pyramid = Ability.PYRAMIDICAL_RUPTURE.start(player, helper.absolutePos(MIDDLE));
		helper.succeedWhen(() -> {
			assertEnded(helper, player, List.of(pyramid));
			helper.assertValueEqual(pyramid.minedBlocks(), 0, "blocks mined");
			helper.assertBlockPresent(Blocks.STONE, MIDDLE);
			leave(player);
		});
	}

	@GameTest(maxTicks = 200, padding = PADDING, skyAccess = true)
	public void earlyUseTrapsThenFrees(GameTestHelper helper) {
		fill(helper, Blocks.STONE);
		ServerPlayer player = player(helper);
		Vec3 start = player.position();
		double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
		int target = PrismState.get(player).requirement();
		Chaotization.use(player);
		int requirement = PrismState.get(player).requirement();
		log("early use raised the requirement to " + requirement);
		helper.assertValueInBetween(
				target + PrismConfig.CHAOS_PENALTY_MIN, requirement, target + PrismConfig.CHAOS_PENALTY_MAX, "requirement"
		);
		helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0.0, "The trapped player can walk");
		helper.runAfterDelay(20, () -> {
			helper.assertFalse(displays(helper, player).isEmpty(), "There is no prism around the player");
			// Using it again while trapped changes nothing
			Chaotization.use(player);
			helper.assertValueEqual(PrismState.get(player).requirement(), requirement, "requirement");
			player.setPos(start.add(0.0, 0.0, 1.0));
		});
		helper.runAfterDelay(23, () -> helper.assertTrue(player.position().distanceTo(start) < 0.1, "The trapped player got away"));
		helper.runAfterDelay(PrismConfig.TRAP_TICKS + 20, () -> {
			helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) == speed, "The player is still slowed");
			helper.assertTrue(player.getAttributeValue(Attributes.JUMP_STRENGTH) > 0.0, "The player can't jump");
			helper.assertTrue(player.getAttributeValue(Attributes.GRAVITY) > 0.0, "The player floats");
			assertNoDisplays(helper, player);
			leave(player);
			helper.succeed();
		});
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void everyChargeNeedsItsOwnNumberOfBlocks(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		Set<Integer> requirements = new HashSet<>();
		int lowest = Integer.MAX_VALUE;
		int highest = 0;

		for (int i = 0; i < 200; i++) {
			int requirement = PrismState.get(player).requirement();
			helper.assertValueInBetween(PrismConfig.CHAOS_REQUIREMENT_MIN, requirement, PrismConfig.CHAOS_REQUIREMENT_MAX, "requirement");
			helper.assertValueEqual(PrismState.get(player).requirement(), requirement, "requirement of the same charge");
			requirements.add(requirement);
			lowest = Math.min(lowest, requirement);
			highest = Math.max(highest, requirement);

			// One block short is not enough
			PrismState.set(player, PrismState.get(player).withCharge(requirement - 1));
			helper.assertFalse(PrismState.get(player).ready(), "Ready too early");
			PrismState.set(player, PrismState.get(player).withCharge(requirement));
			Chaotization.use(player);
			helper.assertTrue(PrismState.get(player).chaotized(), "Not chaotized with a full charge");
			PrismState.set(player, PrismState.get(player).withChaosTicks(0));
		}

		log("200 charges needed " + lowest + " to " + highest + " blocks, " + requirements.size() + " different numbers");
		helper.assertTrue(requirements.size() > 150 && lowest < 12_000 && highest > 28_000, "The requirements are not spread out");
		leave(player);
		helper.succeed();
	}

	@GameTest(maxTicks = 200, padding = PADDING, skyAccess = true)
	public void chargedUseChaotizes(GameTestHelper helper) {
		fill(helper, Blocks.STONE);
		ServerPlayer player = player(helper);
		double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
		PrismState.set(player, PrismState.INITIAL.withCharge(PrismConfig.CHAOS_REQUIREMENT_MAX));
		Chaotization.use(player);
		PrismState state = PrismState.get(player);
		helper.assertValueEqual(state.charge(), 0, "charge");
		helper.assertValueInBetween(PrismConfig.CHAOS_TICKS_MIN, state.chaosTicks(), PrismConfig.CHAOS_TICKS_MAX, "ticks left");
		helper.assertValueEqual(state.chaosLength(), state.chaosTicks(), "length");
		helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) > speed * 2.0, "The player is not faster");
		int before = stoneLeft(helper);
		ActiveEffect ray = Ability.LIGHT_REFRACTION.start(player, helper.absolutePos(MIDDLE));

		// Ends Chaotization early instead of waiting for it
		helper.runAfterDelay(60, () -> {
			log("chaotized refraction mined " + ray.minedBlocks() + ", in all " + (before - stoneLeft(helper)) + " blocks went");
			PrismState.set(player, PrismState.get(player).withChaosTicks(1));
		});
		helper.runAfterDelay(65, () -> {
			helper.assertFalse(PrismState.get(player).chaotized(), "Still chaotized");
			helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) == speed, "The player is still fast");
			leave(player);
			assertNoDisplays(helper, player);
			helper.succeed();
		});
	}

	/** Abilities used to set off more abilities while chaotized, so they went on long after the player stopped mining. */
	@GameTest(maxTicks = 200, padding = PADDING, skyAccess = true)
	public void abilitiesDontSetOffAbilitiesWhileChaotized(GameTestHelper helper) {
		fill(helper, Blocks.STONE);
		ServerPlayer player = player(helper);
		PrismState.set(player, PrismState.INITIAL.withChaosTicks(1000));
		int before = stoneLeft(helper);
		ActiveEffect pyramid = Ability.PYRAMIDICAL_RUPTURE.start(player, helper.absolutePos(MIDDLE));
		helper.runAfterDelay(100, () -> {
			int gone = before - stoneLeft(helper);
			log("chaotized pyramid mined " + pyramid.minedBlocks() + ", in all " + gone + " blocks went");
			helper.assertValueEqual(gone, pyramid.minedBlocks(), "blocks gone");
			assertEnded(helper, player, List.of(pyramid));
			leave(player);
			helper.succeed();
		});
	}

	@GameTest(padding = PADDING, skyAccess = true)
	public void miningByHandWhileChaotizedTakesExtraBlocks(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		PrismState.set(player, PrismState.INITIAL.withChaosTicks(1000));
		TunnelMining.setEnabled(player, false);
		int extra = 0;
		int mined = 0;

		// With the blocks of a single round, bad luck alone fails this once in a few thousand times
		for (int round = 0; round < 3; round++) {
			fill(helper, Blocks.STONE);
			int before = stoneLeft(helper);
			int minedBefore = mined;

			for (int x = -9; x <= 9; x += 3) {
				for (int y = -9; y <= 9; y += 3) {
					BlockPos pos = helper.absolutePos(MIDDLE.offset(x, y, 3));
					player.snapTo(Vec3.atCenterOf(pos.north(2)), 0.0F, 0.0F);
					helper.assertTrue(player.gameMode.destroyBlock(pos), "Block was not broken");
					mined++;
				}
			}

			// Counted at once, before any ability has run
			extra += before - stoneLeft(helper) - (mined - minedBefore);
		}

		log("mining " + mined + " blocks by hand while chaotized took " + extra + " more");
		helper.assertValueInBetween(mined / 4, extra, mined * 3 / 4, "extra blocks");
		leave(player);
		helper.succeed();
	}

	@GameTest(maxTicks = 200, padding = PADDING, skyAccess = true)
	public void leavingRemovesDisplays(GameTestHelper helper) {
		fill(helper, Blocks.STONE);
		ServerPlayer player = player(helper);

		for (Ability ability : Ability.values()) {
			ability.start(player, helper.absolutePos(MIDDLE));
		}

		helper.runAfterDelay(12, () -> {
			List<Display.ItemDisplay> displays = displays(helper, player);
			helper.assertFalse(displays.isEmpty(), "There are no displays to begin with");
			helper.assertTrue(displays.stream().noneMatch(Display::shouldBeSaved), "A display would be saved to disk");
			leave(player);
		});
		helper.runAfterDelay(16, () -> {
			assertNoDisplays(helper, player);
			helper.succeed();
		});
	}

	@GameTest
	public void recipeExists(GameTestHelper helper) {
		helper.assertTrue(helper.getLevel().getServer().getRecipeManager()
				.byKey(ResourceKey.create(Registries.RECIPE, RexMod.id("prism_of_chaos"))).isPresent(), "The recipe did not load");
		helper.succeed();
	}

	private static void runInStone(GameTestHelper helper, Ability ability, int minimum, int earlierShotguns) {
		fill(helper, Blocks.STONE);
		ServerPlayer player = player(helper);
		PrismState.set(player, PrismState.INITIAL.withShotguns(earlierShotguns));
		ActiveEffect effect = ability.start(player, helper.absolutePos(MIDDLE));
		helper.runAfterDelay(10, () -> helper.assertFalse(displays(helper, player).isEmpty(), "Nothing is shown"));
		helper.succeedWhen(() -> {
			assertEnded(helper, player, List.of(effect));
			log(effect.getClass().getSimpleName() + " mined " + effect.minedBlocks());
			helper.assertTrue(effect.minedBlocks() >= minimum, "Only " + effect.minedBlocks() + " blocks were mined");
			leave(player);
		});
	}

	private static int pyramidVolume() {
		int volume = 0;

		for (int layer = 0; layer < PrismConfig.PYRAMID_HEIGHT; layer++) {
			int reach = PyramidicalRupture.reach(PYRAMID_REACH, PrismConfig.PYRAMID_HEIGHT, layer);
			volume += (2 * reach + 1) * (2 * reach + 1);
		}

		return volume;
	}

	private static void assertEnded(GameTestHelper helper, ServerPlayer player, List<ActiveEffect> effects) {
		helper.assertTrue(effects.stream().noneMatch(AbilityManager::isActive), "The ability is still running");
		assertNoDisplays(helper, player);
	}

	private static void assertNoDisplays(GameTestHelper helper, ServerPlayer player) {
		int left = displays(helper, player).size();
		helper.assertTrue(left == 0, left + " displays are left");
	}

	private static List<Display.ItemDisplay> displays(GameTestHelper helper, ServerPlayer player) {
		return helper.getLevel().getEntities(EntityTypes.ITEM_DISPLAY, area(helper).inflate(24.0), display -> display.entityTags().contains(PrismVisuals.TAG));
	}

	private static AABB area(GameTestHelper helper) {
		return new AABB(helper.absolutePos(MIDDLE)).inflate(REACH);
	}

	private static void fill(GameTestHelper helper, Block block) {
		BlockPos middle = helper.absolutePos(MIDDLE);

		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-REACH, -REACH, -REACH), middle.offset(REACH, REACH, REACH))) {
			helper.getLevel().setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	private static int stoneLeft(GameTestHelper helper) {
		BlockPos middle = helper.absolutePos(MIDDLE);
		int count = 0;

		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-REACH, -REACH, -REACH), middle.offset(REACH, REACH, REACH))) {
			if (helper.getLevel().getBlockState(pos).is(Blocks.STONE)) {
				count++;
			}
		}

		return count;
	}

	/** A connected survival player in a two block high gap, holding the pickaxe and looking along +Z at the middle. */
	private static final Map<ServerPlayer, Queue<Object>> SENT = new WeakHashMap<>();

	static ServerPlayer player(GameTestHelper helper) {
		return player(helper, new ArrayList<>());
	}

	/** @param chat gets everything that the player is told */
	static ServerPlayer player(GameTestHelper helper, List<Component> chat) {
		// Nearly all tests want to know what is where
		CaveRolls.enabled = false;
		ServerLevel level = helper.getLevel();
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "prism-tester"), false);
		ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation()) {
			@Override
			public void sendSystemMessage(Component message) {
				chat.add(message);
				super.sendSystemMessage(message);
			}
		};
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		EmbeddedChannel channel = new EmbeddedChannel(connection);
		level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
		SENT.put(player, channel.outboundMessages());
		player.setGameMode(GameType.SURVIVAL);
		MineAccess.unlock(player, MineWorld.NATURA);
		BlockPos feet = helper.absolutePos(MIDDLE.offset(0, -1, -3));
		level.removeBlock(feet, false);
		level.removeBlock(feet.above(), false);
		player.snapTo(Vec3.atBottomCenterOf(feet), 0.0F, 0.0F);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RexItems.PRISM_OF_CHAOS));
		return player;
	}

	/** Everything that the game of this player was sent. */
	static Queue<Object> sent(ServerPlayer player) {
		return SENT.get(player);
	}

	static void leave(ServerPlayer player) {
		if (!player.isRemoved()) {
			player.level().getServer().getPlayerList().remove(player);
		}
	}

	private static int count(GameTestHelper helper, ServerPlayer player, Item item) {
		int dropped = helper.getLevel().getEntities(EntityTypes.ITEM, area(helper).inflate(24.0), entity -> entity.getItem().is(item)).stream()
				.map(ItemEntity::getItem).mapToInt(ItemStack::getCount).sum();
		return dropped + player.getInventory().countItem(item) + (int) Backpack.get(player).count(item);
	}

	private static void log(String message) {
		RexMod.LOGGER.info("[test] {}", message);
	}
}
