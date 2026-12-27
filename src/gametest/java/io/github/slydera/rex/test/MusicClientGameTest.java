package io.github.slydera.rex.test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.options.OptionsScreen;
import io.github.slydera.rex.client.options.PlayerOptions;
import io.github.slydera.rex.mine.MineWorld;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.MusicToastDisplayState;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.locale.Language;

/** Listens to the first visit to Natura and to its songs: each comes once before any comes again, and the switch stops them. */
public class MusicClientGameTest implements FabricClientGameTest {
	private static final String FANFARE = "ui.toast.challenge_complete";
	private static final String CHIME = "block.amethyst_block.chime";
	private static final int SONGS = 5;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		List<String> heard = new CopyOnWriteArrayList<>();
		SoundEventListener listener = (sound, event, range) -> heard.add(sound.getIdentifier().getPath());
		context.runOnClient(c -> {
			c.getSoundManager().addListener(listener);
			c.options.musicToast().set(MusicToastDisplayState.PAUSE_AND_TOAST);
			c.gui.toastManager().setMusicToastDisplayState(MusicToastDisplayState.PAUSE_AND_TOAST);
		});

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("mine unlock @a");
			context.waitTicks(20);
			context.runOnClient(c -> c.gui.toastManager().clear());

			// The first visit
			join(context, server);
			context.waitFor(c -> heard.contains(FANFARE), 100);
			context.waitTicks(25);
			context.takeScreenshot("music_first_visit");
			check(context, count(heard, FANFARE) == 1 && !heard.contains(CHIME), "The first visit sounds like " + heard);
			check(context, songs(heard).isEmpty(), "The music does not wait for the end of the sound");

			// All songs, by stopping each one early
			context.waitFor(c -> !songs(heard).isEmpty(), 200);
			context.waitTicks(25);
			context.takeScreenshot("music_now_playing");
			check(context, plays(context), "The song can't be heard");

			for (int i = 1; i < SONGS + 2; i++) {
				int before = songs(heard).size();
				context.runOnClient(c -> c.getSoundManager().stop());
				context.waitTicks(100);
				check(context, songs(heard).size() == before, "There is no break between two songs");
				context.waitFor(c -> songs(heard).size() > before, 700);
			}

			List<String> played = songs(heard);
			RexMod.LOGGER.info("[music] Played {}", played);
			Set<String> first = new HashSet<>(played.subList(0, SONGS));
			check(context, first.size() == SONGS, "A song came again before all others: " + played);
			check(context, !played.get(SONGS - 1).equals(played.get(SONGS)), "The same song came twice in a row: " + played);

			for (String song : first) {
				String name = "rex.music.natura." + song.substring(song.lastIndexOf('.') + 1);
				check(context, Language.getInstance().has(name), "There is no text for " + name);
			}

			// Off with a click in the settings, on the first line of the sounds
			context.runOnClient(c -> c.player.connection.sendCommand("rex settings"));
			context.waitFor(c -> c.gui.screen() instanceof OptionsScreen);
			click(context, 38, 28 + Option.Page.SOUNDS.ordinal() * 19 + 8);
			click(context, 120, 46 + 12);
			context.takeScreenshot("music_off");
			check(context, context.computeOnClient(c -> !Option.MUSIC.isOn()) && !plays(context), "The switch does not stop the song");
			int before = songs(heard).size();
			context.waitTicks(800);
			check(context, songs(heard).size() == before, "There is music although it is off");

			// And on again
			click(context, 120, 46 + 12);
			context.waitTicks(5);
			check(context, songs(heard).size() == before + 1 && plays(context), "The switch does not start a song");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);

			// Not in other worlds
			context.runOnClient(c -> c.player.connection.sendCommand("mine leave"));
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == null && c.gui.screen() == null, 600);
			check(context, !plays(context), "The song goes on outside of Natura");
			context.waitTicks(700);
			check(context, songs(heard).size() == before + 1, "There is music of Natura in other worlds");

			// The second visit is quieter
			heard.clear();
			join(context, server);
			context.waitFor(c -> !songs(heard).isEmpty(), 300);
			check(context, heard.contains(CHIME) && !heard.contains(FANFARE), "The second visit sounds like " + heard);

			// As if it was the first one again, but without the sound of the arrival
			context.runOnClient(c -> {
				PlayerOptions.choose(List.of(Option.SOUND_WELCOME), false);
				c.gui.toastManager().clear();
			});
			context.waitTicks(5);
			heard.clear();
			server.runCommand("advancement revoke @a only rex:worlds/natura");
			context.waitTicks(40);
			context.takeScreenshot("music_quiet_visit");
			check(context, !heard.contains(FANFARE), "The first visit can be heard although the arrival is off");
		}

		context.runOnClient(c -> {
			PlayerOptions.reset();
			c.getSoundManager().removeListener(listener);
		});
	}

	private static void join(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("execute as @a run mine join natura");
		context.waitFor(c -> c.level != null && MineWorld.of(c.level) == MineWorld.NATURA && c.gui.screen() == null, 1200);
	}

	private static List<String> songs(List<String> heard) {
		return heard.stream().filter(sound -> sound.startsWith("music.natura.")).toList();
	}

	private static long count(List<String> heard, String sound) {
		return heard.stream().filter(sound::equals).count();
	}

	private static boolean plays(ClientGameTestContext context) {
		return context.computeOnClient(c -> {
			String key = c.getMusicManager().getCurrentMusicTranslationKey();
			return key != null && key.replace('/', '.').startsWith("rex.music.natura.");
		});
	}

	/** @param x in the window of the settings */
	private static void click(ClientGameTestContext context, int x, int y) {
		double[] target = context.computeOnClient(c -> {
			int width = c.getWindow().getGuiScaledWidth();
			int height = c.getWindow().getGuiScaledHeight();
			double scale = c.getWindow().getGuiScale();
			return new double[] {((width - Math.clamp(width - 16, 304, 400)) / 2 + x + 0.5) * scale, ((height - Math.clamp(height - 16, 200, 240)) / 2 + y + 0.5) * scale};
		});
		context.getInput().setCursorPos(target[0], target[1]);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("music_failed");
			throw new AssertionError(problem);
		}
	}
}
