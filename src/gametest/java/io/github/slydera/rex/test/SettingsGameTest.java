package io.github.slydera.rex.test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import com.mojang.brigadier.tree.CommandNode;
import io.github.slydera.rex.Ability;
import io.github.slydera.rex.PrismConfig;
import io.github.slydera.rex.PrismState;
import io.github.slydera.rex.RexSounds;
import io.github.slydera.rex.TunnelMining;
import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.CaveRolls;
import io.github.slydera.rex.cave.CaveShape;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.mine.IslandMovement;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.OreDroughts;
import io.github.slydera.rex.ore.OreTable;
import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.settings.AdminPanel;
import io.github.slydera.rex.settings.PanelPayloads;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.PlayerChoices;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Changes settings and looks whether the mod goes by them. What is for everyone is only tried with settings that no other test uses. */
public class SettingsGameTest {
	private static final MineWorld WORLD = MineWorld.NATURA;

	@GameTest
	public void normalValuesAreAllowed(GameTestHelper helper) {
		for (Setting setting : Settings.ALL) {
			helper.assertTrue(setting.clamp(setting.normal) == setting.normal, setting + " can't be " + setting.normal);
			helper.assertTrue(SettingValues.NORMAL.get(setting) == setting.normal, setting + " isn't normal");
			helper.assertTrue(setting.clamp(-1.0E9) == setting.min && setting.clamp(1.0E300) == setting.max, setting + " goes past its limits");
			helper.assertTrue(setting.clamp(Double.NaN) == setting.normal, setting + " can be no number at all");
		}

		// Seconds and blocks per second have to come back as the ticks that they were
		helper.assertValueEqual(SettingValues.NORMAL.ticks(Settings.SHOTGUN_TIME), PrismConfig.SHOTGUN_TICKS, "ticks of a shotgun");
		helper.assertValueEqual(SettingValues.NORMAL.ticks(Settings.CHAOS_MAX), PrismConfig.CHAOS_TICKS_MAX, "ticks of Chaotization");
		helper.assertValueEqual(SettingValues.NORMAL.perTick(Settings.ORB_SPEED), PrismConfig.ORB_SPEED, "speed of an orb");
		helper.succeed();
	}

	@GameTest
	public void pickaxesHaveTheirOwnSettings(GameTestHelper helper) {
		Set<String> sections = new HashSet<>();

		for (Pickaxe pickaxe : Pickaxe.values()) {
			for (String section : pickaxe.sections) {
				helper.assertTrue(sections.add(section), "Two pickaxes have a section " + section);
				helper.assertTrue(Settings.ALL.stream().anyMatch(setting -> Pickaxe.of(setting) == pickaxe && setting.section.equals(section)), "Nothing is in " + section);
			}

			helper.assertFalse(pickaxe.stack().isEmpty(), pickaxe + " has no item");
		}

		for (Setting setting : Settings.ALL) {
			boolean ofPickaxe = setting.page == Setting.Page.ABILITIES && !Set.of("tunnel", "in_mine", "limits").contains(setting.section);
			helper.assertValueEqual(Pickaxe.of(setting) != null, ofPickaxe, setting + " is of a pickaxe");
		}

		helper.succeed();
	}

	@GameTest
	public void ownValuesGoFirst(GameTestHelper helper) {
		ServerPlayer changed = PrismGameTest.player(helper);
		ServerPlayer other = PrismGameTest.player(helper);
		MinecraftServer server = changed.level().getServer();
		Setting spread = Settings.SHOTGUN_SPREAD;

		try {
			RexSettings.setForEveryone(server, spread, 40.0);
			RexSettings.setFor(changed, spread, 60.0);
			helper.assertValueEqual(RexSettings.of(changed).whole(spread), 60, "own value");
			helper.assertValueEqual(RexSettings.of(other).whole(spread), 40, "value for everyone");
			// The normal value can be somebody's own too
			RexSettings.setFor(changed, spread, spread.normal);
			helper.assertValueEqual(RexSettings.of(changed).get(spread), spread.normal, "own normal value");
			RexSettings.setFor(changed, spread, null);
			helper.assertValueEqual(RexSettings.of(changed).whole(spread), 40, "value without an own one");
			RexSettings.setFor(changed, Settings.CAPACITY, 5.0);
			helper.assertValueEqual(RexSettings.of(changed).get(Settings.CAPACITY), Settings.CAPACITY.normal, "own capacity of the mine");
		} finally {
			RexSettings.setForEveryone(server, spread, null);
		}

		helper.assertValueEqual(RexSettings.of(other).get(spread), spread.normal, "value after the reset");
		helper.assertFalse(RexSettings.everyone(server).containsKey(spread.id), "A normal value is saved");
		PrismGameTest.leave(changed);
		PrismGameTest.leave(other);
		helper.succeed();
	}

	@GameTest
	public void onlyOperatorsChangeSettings(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		MinecraftServer server = player.level().getServer();
		PanelPayloads.Change change = new PanelPayloads.Change(Optional.of(player.getUUID()), Settings.PYRAMID_HEIGHT.id, Optional.of(1.0E9));
		AdminPanel.change(player, change);
		AdminPanel.change(player, new PanelPayloads.Change(Optional.empty(), Settings.SHOTGUN_SPREAD.id, Optional.of(1.0)));
		helper.assertTrue(RexSettings.personal(player).isEmpty() && !RexSettings.everyone(server).containsKey(Settings.SHOTGUN_SPREAD.id), "Somebody who isn't an operator changed a setting");

		server.getPlayerList().op(player.nameAndId(), Optional.of(LevelBasedPermissionSet.GAMEMASTER), Optional.empty());

		try {
			AdminPanel.change(player, change);
			helper.assertValueEqual(RexSettings.personal(player), Map.of(Settings.PYRAMID_HEIGHT.id, Settings.PYRAMID_HEIGHT.max), "settings of an operator");
			AdminPanel.change(player, new PanelPayloads.Change(Optional.of(player.getUUID()), "no.such.setting", Optional.of(1.0)));
			AdminPanel.reset(player, new PanelPayloads.Reset(Optional.of(player.getUUID()), Settings.CAVE_SIZE.page.id));
			helper.assertValueEqual(RexSettings.personal(player).size(), 1, "settings after the reset of another page");
			RexSettings.setFor(player, Settings.MAX_BLOCKS, 50.0);
			AdminPanel.reset(player, new PanelPayloads.Reset(Optional.of(player.getUUID()), Pickaxe.PRISM_OF_CHAOS.place()));
			helper.assertValueEqual(RexSettings.personal(player).keySet(), Set.of(Settings.MAX_BLOCKS.id), "settings after the reset of a pickaxe");
			AdminPanel.reset(player, new PanelPayloads.Reset(Optional.of(player.getUUID()), ""));
			helper.assertTrue(RexSettings.personal(player).isEmpty(), "Something is left after a reset");
		} finally {
			server.getPlayerList().deop(player.nameAndId());
		}

		PrismGameTest.leave(player);
		helper.succeed();
	}

	@GameTest
	public void playersChooseTheirSwitches(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		ServerPlayer other = PrismGameTest.player(helper);
		MinecraftServer server = player.level().getServer();

		for (Setting setting : PlayerChoices.ALL) {
			helper.assertTrue(setting.kind == Setting.Kind.SWITCH && setting.personal, setting + " is nothing that players can switch");
			PlayerChoices.choose(player, Map.of(setting.id, false));
			helper.assertFalse(RexSettings.of(player).on(setting), setting + " is still on");
			helper.assertTrue(RexSettings.of(other).on(setting), setting + " is off for others too");
			PlayerChoices.choose(player, Map.of(setting.id, true));
		}

		helper.assertTrue(RexSettings.personal(player).isEmpty(), "Something is left: " + RexSettings.personal(player));
		// Several at once, among them what only operators may change
		PlayerChoices.choose(player, Map.of(Settings.TUNNEL.id, false, Settings.CAVE_MESSAGES.id, false, Settings.PYRAMID_CHANCE.id, true, Settings.DROUGHTS.id, false, "no.such.setting", true));
		helper.assertValueEqual(RexSettings.personal(player), Map.of(Settings.TUNNEL.id, 0.0, Settings.CAVE_MESSAGES.id, 0.0), "own settings");

		// What an operator has set for a player is still there after they turned it off and on
		RexSettings.setFor(player, Settings.DOUBLE_JUMP, 3.0);
		PlayerChoices.choose(player, Map.of(Settings.ISLAND_JUMPS.id, false));
		helper.assertValueEqual(IslandMovement.doubleJump(RexSettings.of(player)), 0.0, "second jump when it is off");
		PlayerChoices.choose(player, Map.of(Settings.ISLAND_JUMPS.id, true));
		helper.assertValueEqual(IslandMovement.doubleJump(RexSettings.of(player)), 3.0, "second jump when it is on");

		// The old commands are gone, and the new one is for everybody
		CommandNode<CommandSourceStack> rex = server.getCommands().getDispatcher().getRoot().getChild("rex");
		helper.assertTrue(rex.getChild("tunnel") == null && rex.getChild("cavemessages") == null, "The old commands are still there");
		helper.assertTrue(rex.getChild("settings").canUse(player.createCommandSourceStack()), "Not everybody can open the settings");
		PrismGameTest.leave(player);
		PrismGameTest.leave(other);
		helper.succeed();
	}

	@GameTest
	public void soundsReachOnlyThoseWhoWantThem(GameTestHelper helper) {
		ServerPlayer listener = PrismGameTest.player(helper);
		ServerPlayer silent = PrismGameTest.player(helper);
		ServerPlayer far = PrismGameTest.player(helper);
		SoundEvent sound = SoundEvents.GOAT_HORN_SOUND_VARIANTS.getFirst().value();
		far.setPos(listener.position().add(0.0, sound.getRange(0.5F) + 1.0, 0.0));
		PlayerChoices.choose(silent, Map.of(Settings.SOUND_ABILITIES.id, false));

		for (ServerPlayer player : List.of(listener, silent, far)) {
			PrismGameTest.sent(player).clear();
		}

		RexSounds.playAt(helper.getLevel(), listener.position(), Settings.SOUND_ABILITIES, sound, 0.5F, 1.0F);
		helper.assertValueEqual(heard(listener, sound), 1L, "sounds for the listener");
		helper.assertValueEqual(heard(silent, sound), 0L, "sounds for whoever has them off");
		helper.assertValueEqual(heard(far, sound), 0L, "sounds far away");
		// Other kinds are still on
		RexSounds.play(silent, Settings.SOUND_CAVES, sound, 1.0F, 1.0F);
		helper.assertValueEqual(heard(silent, sound), 1L, "sounds of another kind");
		List.of(listener, silent, far).forEach(PrismGameTest::leave);
		helper.succeed();
	}

	private static long heard(ServerPlayer player, SoundEvent sound) {
		return PrismGameTest.sent(player).stream().filter(packet -> packet instanceof ClientboundSoundPacket one && one.getSound().value() == sound).count();
	}

	@GameTest
	public void everybodyKnowsWhoUsesThePanel(GameTestHelper helper) {
		ServerPlayer admin = PrismGameTest.player(helper);
		ServerPlayer other = PrismGameTest.player(helper);
		MinecraftServer server = admin.level().getServer();
		boolean cheats = server.getWorldData().isAllowCommands();
		AdminPanel.accept(admin);
		helper.assertFalse(AdminPanel.mayOpen(admin) || AdminPanel.mayUse(admin), "Somebody without rights can open the panel");
		helper.assertValueEqual(server.getWorldData().isAllowCommands(), cheats, "cheats after somebody without rights said yes");
		helper.assertTrue(notices(other) == 0, "The panel of somebody without rights was announced");
		server.getPlayerList().op(admin.nameAndId(), Optional.of(LevelBasedPermissionSet.GAMEMASTER), Optional.empty());

		try {
			AdminPanel.accept(admin);
			AdminPanel.accept(admin);
			helper.assertValueEqual(notices(other), 1L, "notices in the chat of somebody else");
		} finally {
			server.getPlayerList().deop(admin.nameAndId());
		}

		PrismGameTest.leave(admin);
		PrismGameTest.leave(other);
		helper.succeed();
	}

	/** How often the game of this player was told in the chat that somebody uses the panel. */
	private static long notices(ServerPlayer player) {
		return PrismGameTest.sent(player).stream().filter(packet -> packet instanceof ClientboundSystemChatPacket chat && !chat.overlay()
				&& chat.content().getContents() instanceof TranslatableContents text && text.getKey().startsWith("chat.rex.panel.")).count();
	}

	@GameTest(maxTicks = 200)
	public void abilitiesFollowTheirSettings(GameTestHelper helper) {
		BlockPos middle = helper.absolutePos(new BlockPos(4, 4, 4));
		BlockPos.betweenClosed(middle.offset(-4, -3, -4), middle.offset(4, 4, 4)).forEach(pos -> helper.getLevel().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
		ServerPlayer player = PrismGameTest.player(helper);

		for (Ability ability : Ability.values()) {
			RexSettings.setFor(player, ability.chance, 0.0);
		}

		TunnelMining.setEnabled(player, false);
		player.setNoGravity(true);
		player.snapTo(Vec3.atBottomCenterOf(middle.offset(0, 1, -4)));
		RexSettings.setFor(player, Settings.PYRAMID_CHANCE, 1.0);
		RexSettings.setFor(player, Settings.PYRAMID_HEIGHT, 2.0);
		RexSettings.setFor(player, Settings.PYRAMID_BASE, 3.0);
		RexSettings.setFor(player, Settings.PICKAXE_REACH, 6.0);
		helper.assertTrue(player.gameMode.destroyBlock(middle), "Could not mine");
		helper.runAfterDelay(30, () -> {
			// Two layers: one block below and around the mined one, and one above
			int air = 0;

			for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-3, -3, -2), middle.offset(3, 4, 3))) {
				air += helper.getLevel().getBlockState(pos).isAir() ? 1 : 0;
			}

			helper.assertValueEqual(air, 10, "blocks that a pyramid 2 high and 3 wide mines");
			// The pickaxe itself, which this player's hands know nothing of, has the normal reach
			double normally = 1.0 + PrismConfig.REACH_BONUS;
			double block = player.getAttributeBaseValue(Attributes.BLOCK_INTERACTION_RANGE);
			helper.assertValueEqual(player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE), block * (1.0 + 6.0 - normally), "reach");
			RexSettings.setFor(player, Settings.PICKAXE_REACH, null);
			// Every ability is off now
			RexSettings.setFor(player, Settings.ABILITY_RATE, 0.0);
			helper.runAfterDelay(2, () -> {
				helper.assertTrue(player.gameMode.destroyBlock(middle.offset(0, 0, 3)), "Could not mine");
				helper.assertValueEqual(player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE), block, "normal reach");
			});
			helper.runAfterDelay(20, () -> {
				helper.assertTrue(helper.getLevel().getBlockState(middle.offset(0, 0, 4)).is(Blocks.STONE), "An ability went off with a rate of 0");
				PrismGameTest.leave(player);
				helper.succeed();
			});
		});
	}

	@GameTest
	public void chargeFollowsItsSettings(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		helper.assertTrue(PrismState.get(player).requirement() >= PrismConfig.CHAOS_REQUIREMENT_MIN, "The charge starts too low");
		// The wrong way round, which must not matter
		RexSettings.setFor(player, Settings.CHARGE_MIN, 50.0);
		RexSettings.setFor(player, Settings.CHARGE_MAX, 40.0);
		helper.assertValueInBetween(40, PrismState.get(player).requirement(), 50, "charge that is needed right away");
		PrismGameTest.leave(player);
		helper.succeed();
	}

	@GameTest
	public void oresFollowTheirSettings(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		Ore amber = OreGameTest.ore("amber");
		Cave geode = Caves.byId("geode");
		double inLayer = entry(SettingValues.NORMAL.tables(WORLD).getFirst(), amber).oneIn();
		double inCave = entry(SettingValues.NORMAL.table(WORLD, geode), amber).oneIn();
		RexSettings.setFor(player, Settings.of(amber), 100.0);
		RexSettings.setFor(player, Settings.of(OreTier.UNCOMMON), 2.0);
		RexSettings.setFor(player, Settings.of(OreTier.COMMON), 0.0);
		RexSettings.setFor(player, Settings.DROUGHTS, 0.0);
		SettingValues values = RexSettings.of(player);
		OreTable stone = values.tables(WORLD).getFirst();
		// Ten times as often because of itself, and twice because of its tier
		helper.assertValueEqual(entry(stone, amber).oneIn(), inLayer / 20.0, "rarity of amber");
		helper.assertValueEqual(entry(values.table(WORLD, geode), amber).oneIn(), inCave / 20.0, "rarity of amber in a cave");
		helper.assertTrue(stone.entries.stream().noneMatch(entry -> entry.ore().tier() == OreTier.COMMON), "There are still Common ores");

		RandomGenerator random = RandomGeneratorFactory.of("Xoshiro256PlusPlus").create(7);
		OreDroughts droughts = new OreDroughts();
		int found = 0;

		for (int i = 0; i < 200_000; i++) {
			OreTable.Entry entry = stone.roll(1.0, droughts, random.nextDouble());
			found += entry != null && entry.ore() == amber ? 1 : 0;
		}

		helper.assertValueInBetween(3_700, found, 4_300, "amber in 200,000 blocks at 1 in 50");
		PrismGameTest.leave(player);
		helper.succeed();
	}

	private static OreTable.Entry entry(OreTable table, Ore ore) {
		return table.entries.stream().filter(entry -> entry.ore() == ore).findFirst().orElseThrow();
	}

	@GameTest
	public void cavesFollowTheirSettings(GameTestHelper helper) {
		ServerPlayer player = PrismGameTest.player(helper);
		RandomGenerator random = RandomGeneratorFactory.of("Xoshiro256PlusPlus").create(7);
		OreDroughts droughts = new OreDroughts();
		RexSettings.setFor(player, Settings.CAVE_BY_HAND, 1.0);
		RexSettings.setFor(player, Settings.CAVE_BY_ABILITY, 0.0);
		Caves.ALL.forEach(cave -> RexSettings.setFor(player, Settings.of(cave), cave.id().equals("void") ? 1.0 : 0.0));

		for (CaveShape.Size size : CaveShape.Size.values()) {
			RexSettings.setFor(player, Settings.share(size), size == CaveShape.Size.LARGE ? 5.0 : 0.0);
		}

		RexSettings.setFor(player, Settings.CAVE_SIZE, 3.0);
		SettingValues values = RexSettings.of(player);

		for (int i = 0; i < 500; i++) {
			helper.assertFalse(CaveRolls.isFound(values, false, droughts, random.nextDouble()), "An ability opened a cave");
			helper.assertValueEqual(CaveRolls.rollType(values, droughts, random.nextDouble()), Caves.byId("void"), "type of a cave");
			CaveShape.Size size = CaveShape.Size.random(values, random);
			helper.assertValueEqual(size, CaveShape.Size.LARGE, "size of a cave");
			CaveShape shape = new CaveShape(size, values, BlockPos.ZERO, new Vec3(1.0, 0.0, 0.0), random);
			helper.assertValueInBetween(size.min * 3, shape.volume, size.max * 3, "volume");
		}

		// Overdue at once, whatever share the drought protection takes at first
		int found = 0;

		for (int i = 0; i < 100; i++) {
			found += CaveRolls.isFound(values, true, droughts, random.nextDouble()) ? 1 : 0;
		}

		helper.assertTrue(found > 70, "Only " + found + " caves in 100 blocks at 1 in 1");
		PrismGameTest.leave(player);
		helper.succeed();
	}
}
