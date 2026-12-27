package io.github.slydera.rex.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.RexActions;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.options.OptionsScreen;
import io.github.slydera.rex.client.options.PlayerOptions;
import io.github.slydera.rex.client.panel.AdminScreen;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.settings.PanelPayloads;
import io.github.slydera.rex.settings.PlayerChoices;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.locale.Language;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Uses {@code /rex settings} with mouse and keyboard, checks that the game goes by it and takes screenshots to look at by eye. */
public class OptionsClientGameTest implements FabricClientGameTest {
	private static final int FLOOR = 100;

	/** The settings on the screen. */
	private record Window(int left, int top, int right, int bottom) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		checkTexts();
		List<String> heard = new CopyOnWriteArrayList<>();
		SoundEventListener listener = (sound, event, range) -> heard.add(sound.getIdentifier().getPath());
		context.runOnClient(c -> c.getSoundManager().addListener(listener));
		TestWorldSave save;

		// Without cheats, as this is for everybody
		try (TestSingleplayerContext singleplayer = context.worldBuilder().adjustSettings(creator -> creator.setAllowCommands(false)).create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamemode survival @a");
			server.runCommand("time set 6000");
			server.runCommand("fill -8 %1$d -8 8 %1$d 24 minecraft:bedrock".formatted(FLOOR));
			server.runCommand("fill -8 %1$d -8 8 %1$d 0 minecraft:amethyst_block".formatted(FLOOR));
			server.runCommand("fill -8 %d 4 8 %d 24 minecraft:stone".formatted(FLOOR + 1, FLOOR + 6));
			server.runCommand("tp @a 0.5 %d 1.5 0 0".formatted(FLOOR + 1));
			server.runCommand("item replace entity @a hotbar.0 with rex:prism_of_chaos");
			// Abilities have particles of their own, and would go off by chance
			server.runOnServer(minecraft -> RexSettings.setForEveryone(minecraft, Settings.ABILITY_RATE, 0.0));
			context.waitTicks(20);
			singleplayer.getConnection().waitForChunksRender();

			open(context);

			for (Option.Page page : Option.Page.values()) {
				page(context, page);
				context.getInput().setCursorPos(0, 0);
				context.waitTicks(2);
				context.takeScreenshot("options_" + page.id);
			}

			// A click on a line reaches the server
			page(context, Option.Page.MINING);
			clickRow(context, 2);
			context.takeScreenshot("options_tunnel_off");
			check(context, !context.computeOnClient(c -> Option.TUNNEL.isOn()), "The switch did not move");
			check(context, own(server).equals(Map.of(Settings.TUNNEL.id, 0.0)), "The server has " + own(server));
			clickRow(context, 2);
			check(context, own(server).isEmpty(), "Turning it back on left " + own(server));

			// With the keyboard: past the five pages, reset, all off and all on to the first line
			page(context, Option.Page.CHAT);

			for (int i = 0; i < 9 && context.computeOnClient(c -> Option.CHAT_CAVES.isOn()); i++) {
				context.getInput().pressKey(InputConstants.KEY_TAB);
				boolean onRow = context.computeOnClient(c -> c.gui.screen().getFocused() instanceof AbstractContainerWidget);

				if (onRow) {
					context.getInput().pressKey(InputConstants.KEY_RETURN);
				}
			}

			context.waitTicks(4);
			context.takeScreenshot("options_keyboard");
			check(context, own(server).equals(Map.of(Settings.CAVE_MESSAGES.id, 0.0)), "The keyboard led to " + own(server));

			// Blocks can be heard and seen breaking
			close(context);
			heard.clear();
			int particles = breakBlock(context);
			check(context, particles > 20 && heard.contains("block.stone.break"), "Normally there are " + particles + " particles and " + heard);
			context.waitTicks(80);

			// So can players and mobs walking
			heard.clear();
			walk(context, server);
			check(context, heard.containsAll(List.of("block.amethyst_block.step", "block.amethyst_block.chime", "block.gravel.step", "entity.zombie.step")), "Normally walking is " + heard);

			// Only the footsteps of players off
			context.runOnClient(c -> PlayerOptions.choose(List.of(Option.SOUND_STEPS), false));
			heard.clear();
			walk(context, server);
			RexMod.LOGGER.info("[options] Without footsteps: heard {}", heard);
			check(context, heard.contains("entity.zombie.step") && heard.stream().noneMatch(sound -> sound.startsWith("block.")), "Without footsteps walking is " + heard);

			// Everything off on the pages with sounds and visuals, then nothing can
			open(context);
			page(context, Option.Page.VISUALS);
			allOff(context);
			page(context, Option.Page.SOUNDS);
			allOff(context);
			context.getInput().setCursorPos(0, 0);
			context.waitTicks(2);
			context.takeScreenshot("options_sounds_off");
			scrollToEnd(context);
			context.takeScreenshot("options_sounds_end");
			close(context);
			context.waitTicks(5);
			heard.clear();
			particles = breakBlock(context);
			server.runCommand("execute as @a at @s run summon experience_orb ~ ~ ~ {Value:3}");
			// What the pickaxe itself would do now
			server.runOnServer(minecraft -> RexActions.ability(minecraft.getPlayerList().getPlayers().getFirst(), "burst"));
			context.waitTicks(60);
			context.takeScreenshot("options_all_off");
			RexMod.LOGGER.info("[options] With all off: {} particles, heard {}", particles, heard);
			check(context, particles == 0, "There are " + particles + " particles of a block");
			check(context, heard.stream().noneMatch(sound -> sound.contains("break") || sound.contains("hit") || sound.contains("amethyst") || sound.contains("experience")), "Heard " + heard);

			// They hold in the mine too, where most of them matter
			server.runCommand("mine unlock @a");
			server.runCommand("execute as @a run mine join natura");
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == MineWorld.NATURA && c.gui.screen() == null, 1200);
			context.waitTicks(100);
			context.takeScreenshot("options_mine_without");
			check(context, heard.stream().noneMatch(sound -> sound.contains("amethyst") || sound.contains("challenge") || sound.contains("music.natura")), "The arrival can be heard: " + heard);
			choose(context, Option.Page.VISUALS, true);
			context.waitTicks(20);
			context.takeScreenshot("options_mine_with");
			choose(context, Option.Page.VISUALS, false);
			check(context, own(server).size() == 10, "The server has " + own(server));

			// Back to where players arrive, from 40 blocks away
			Vec3 spawn = MineWorld.NATURA.spawn;
			server.runCommand("execute in rex:natura run tp @a %.1f %.1f %.1f".formatted(spawn.x + 40, spawn.y + 10, spawn.z));
			context.waitTicks(5);
			open(context);
			context.takeScreenshot("options_surface");
			Window window = window(context);
			click(context, window.left + 38, window.bottom - 6 - 14 - 4 - 12);
			context.waitTicks(20);
			check(context, context.computeOnClient(c -> c.gui.screen() == null && c.player.position().distanceTo(spawn) < 1), "The button led to " + context.computeOnClient(c -> c.player.position()));
			save = singleplayer.getWorldSave();
		}

		try (TestSingleplayerContext singleplayer = save.open()) {
			context.waitTicks(20);
			check(context, own(singleplayer.getServer()).size() == 10, "The world forgot some: " + own(singleplayer.getServer()));
		}

		// A new world hears of the choices too. As an operator, so that the admin panel opens
		try (TestSingleplayerContext singleplayer = context.worldBuilder().adjustSettings(creator -> creator.setAllowCommands(true)).create()) {
			TestServerContext server = singleplayer.getServer();
			context.waitTicks(20);
			check(context, own(server).size() == 10 && !own(server).containsKey(Settings.TUNNEL.id), "The new world has " + own(server));

			// What operators change for themselves in the admin panel goes before what they chose here
			context.runOnClient(c -> {
				AdminScreen panel = new AdminScreen(new PanelPayloads.State(true, Optional.of(c.player.getUUID()), Map.of(), Map.of(Settings.CAVE_MESSAGES.id, 0.0), List.of()));
				c.gui.setScreen(panel);
				panel.change(Settings.CAVE_MESSAGES, 1.0);
				c.gui.setScreen(null);
			});
			context.waitTicks(4);
			check(context, own(server).get(Settings.CAVE_MESSAGES.id) == 1.0, "The admin panel left " + own(server));
			check(context, !saved().contains(Option.CHAT_CAVES.id) && saved().contains(Option.SOUND_CAVES.id), "The file has " + saved());

			// In every size of the window
			open(context);
			page(context, Option.Page.SOUNDS);
			context.getInput().resizeWindow(640, 480);
			context.runOnClient(c -> c.options.guiScale().set(2));

			for (Option.Page page : Option.Page.values()) {
				page(context, page);
				context.takeScreenshot("options_smallest_" + page.id);
			}

			context.getInput().resizeWindow(1440, 900);

			context.runOnClient(c -> c.options.guiScale().set(0));
			context.waitTicks(3);

			// All back to normal takes two clicks
			Window window = window(context);
			click(context, window.left + 38, window.bottom - 13);
			check(context, own(server).size() == 10, "One click reset everything");
			click(context, window.left + 38, window.bottom - 13);
			context.waitTicks(4);
			check(context, own(server).isEmpty(), "Reset left " + own(server));
			check(context, context.computeOnClient(c -> List.of(Option.values()).stream().allMatch(option -> option.isOn() == option.normal)), "Not everything is as at first");

			// With some on and some off, for the picture in the README
			page(context, Option.Page.SOUNDS);
			context.runOnClient(c -> PlayerOptions.choose(List.of(Option.SOUND_BLOCKS, Option.SOUND_EXPERIENCE), false));
			context.getInput().setCursorPos(0, 0);

			for (int guiScale = 1; guiScale <= 4; guiScale++) {
				int next = guiScale;
				context.runOnClient(c -> c.options.guiScale().set(next));
				context.waitTicks(3);
				context.takeScreenshot("options_scale_" + guiScale);
			}

			context.runOnClient(c -> {
				c.options.guiScale().set(0);
				PlayerOptions.reset();
			});
			context.waitTicks(3);
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(3);
			check(context, context.computeOnClient(c -> c.gui.screen() == null), "The inventory key did not close the settings");
		}

		context.runOnClient(c -> c.getSoundManager().removeListener(listener));
	}

	private static void checkTexts() {
		List<String> missing = new ArrayList<>();

		for (Option option : Option.values()) {
			for (String key : List.of("option.rex." + option.id, "option.rex." + option.id + ".about", "gui.rex.options.page." + option.page.id)) {
				if (!Language.getInstance().has(key)) {
					missing.add(key);
				}
			}
		}

		if (!missing.isEmpty()) {
			throw new AssertionError("There are no texts for " + missing);
		}

		List<Setting> shown = List.of(Option.values()).stream().filter(option -> option.setting != null).map(option -> option.setting).toList();

		if (shown.size() != PlayerChoices.ALL.size() || !shown.containsAll(PlayerChoices.ALL)) {
			throw new AssertionError("The screen has " + shown + ", but players may change " + PlayerChoices.ALL);
		}
	}

	/** Over amethyst and back, while another player and a zombie also take a step. */
	private static void walk(ClientGameTestContext context, TestServerContext server) {
		context.getInput().holdKeyFor(options -> options.keyDown, 25);
		server.runCommand("execute as @a at @s run playsound minecraft:block.gravel.step player @s");
		server.runCommand("execute as @a at @s run playsound minecraft:entity.zombie.step hostile @s");
		context.getInput().holdKeyFor(options -> options.keyUp, 25);
		server.runCommand("tp @a 0.5 %d 1.5 0 0".formatted(FLOOR + 1));
		context.waitTicks(10);
	}

	/** @return how many particles there are right after it */
	private static int breakBlock(ClientGameTestContext context) {
		int before = particles(context);
		context.runOnClient(c -> c.level.levelEvent(2001, new BlockPos(0, FLOOR + 3, 4), Block.getId(Blocks.STONE.defaultBlockState())));
		context.getInput().pressKey(options -> options.keyAttack);
		context.waitTicks(2);
		return particles(context) - before;
	}

	private static int particles(ClientGameTestContext context) {
		return context.computeOnClient(c -> Integer.parseInt(c.particleEngine.countParticles().replaceFirst(".*T ", "")));
	}

	private static Map<String, Double> own(TestServerContext server) {
		return server.computeOnServer(minecraft -> RexSettings.personal(minecraft.getPlayerList().getPlayers().getFirst()));
	}

	private static String saved() {
		try {
			return Files.readString(FabricLoader.getInstance().getConfigDir().resolve("rex.json"));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void choose(ClientGameTestContext context, Option.Page page, boolean on) {
		context.runOnClient(c -> PlayerOptions.choose(List.of(Option.values()).stream().filter(option -> option.page == page).toList(), on));
	}

	private static void open(ClientGameTestContext context) {
		context.runOnClient(c -> c.player.connection.sendCommand("rex settings"));
		context.waitFor(c -> c.gui.screen() instanceof OptionsScreen);
		context.runOnClient(c -> c.gui.toastManager().clear());
		context.waitTicks(3);
	}

	private static void close(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
	}

	private static void page(ClientGameTestContext context, Option.Page page) {
		Window window = window(context);
		click(context, window.left + 38, window.top + 28 + page.ordinal() * 19 + 8);
	}

	private static void clickRow(ClientGameTestContext context, int row) {
		Window window = window(context);
		click(context, window.left + 120, window.top + 46 + row * 25 + 12);
		context.waitTicks(4);
	}

	private static void allOff(ClientGameTestContext context) {
		Window window = window(context);
		click(context, window.right - 6 - 23, window.top + 28 + 7);
		context.waitTicks(4);
	}

	private static void scrollToEnd(ClientGameTestContext context) {
		Window window = window(context);
		double scale = context.computeOnClient(c -> (double) c.getWindow().getGuiScale());
		context.getInput().setCursorPos((window.left + 200) * scale, (window.top + 100) * scale);
		context.waitTick();
		context.getInput().scroll(-50);
		context.waitTicks(2);
	}

	private static Window window(ClientGameTestContext context) {
		return context.computeOnClient(c -> {
			int width = c.getWindow().getGuiScaledWidth();
			int height = c.getWindow().getGuiScaledHeight();
			int w = Math.clamp(width - 16, 304, 400);
			int h = Math.clamp(height - 16, 200, 240);
			return new Window((width - w) / 2, (height - h) / 2, (width - w) / 2 + w, (height - h) / 2 + h);
		});
	}

	private static void click(ClientGameTestContext context, int x, int y) {
		double scale = context.computeOnClient(c -> (double) c.getWindow().getGuiScale());
		context.getInput().setCursorPos((x + 0.5) * scale, (y + 0.5) * scale);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("options_failed");
			throw new AssertionError(problem);
		}
	}
}
