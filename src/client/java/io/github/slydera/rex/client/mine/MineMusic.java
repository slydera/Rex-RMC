package io.github.slydera.rex.client.mine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.mine.MineWorld;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.core.Holder;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundEvent;
import org.jspecify.annotations.Nullable;

/**
 * The songs of the mine worlds. Minecraft plays them like its own music, so its volume and its <i>now playing</i> message work
 * for them too. This says which one is next: all of them in a random order, then all of them again. They are made by
 * {@code art/music}. A new song needs a line here, one in {@code sounds.json} and its name in the texts.
 */
public final class MineMusic {
	private static final Map<MineWorld, List<Music>> SONGS = Map.of(
			MineWorld.NATURA, songs("natura", "world_tree", "mossy_path", "town_lanterns", "soft_rain", "deep_roots"));
	/** The shortest and the longest silence between two songs, in ticks. */
	private static final int SHORTEST_BREAK = 200;
	private static final int LONGEST_BREAK = 600;
	/** From the arrival to the first song. The sound of the first visit takes almost 7 seconds. */
	private static final int START = 150;

	/** Songs that are still to come before all of them are mixed again. */
	private static final List<Music> COMING = new ArrayList<>();
	private static @Nullable MineWorld world;
	/** The one that plays, or the next one during a break. */
	private static @Nullable Music song;
	private static boolean started;
	private static int ticksUntilStart;

	private MineMusic() {
	}

	private static List<Music> songs(String world, String... names) {
		return List.of(names).stream()
				.map(name -> new Music(Holder.direct(SoundEvent.createVariableRangeEvent(RexMod.id("music." + world + "." + name))), SHORTEST_BREAK, LONGEST_BREAK, true))
				.toList();
	}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(MineMusic::tick);
	}

	/** @return what Minecraft should play where the player is, or null for nothing */
	public static @Nullable Music choose(Minecraft client, @Nullable Music usual) {
		MineWorld here = client.player == null ? null : MineWorld.of(client.player.level());

		if (here == null || !SONGS.containsKey(here)) {
			return usual;
		}

		if (!Option.MUSIC.isOn()) {
			return null;
		}

		if (here != world) {
			world = here;
			COMING.clear();
			next();
		} else if (client.getMusicManager().isPlayingMusic(song)) {
			started = true;
		} else if (started) {
			next();
		}

		return song;
	}

	private static void next() {
		if (COMING.isEmpty()) {
			COMING.addAll(SONGS.get(world));
			Collections.shuffle(COMING);

			// Not the same one twice in a row
			if (COMING.getLast() == song) {
				Collections.swap(COMING, 0, COMING.size() - 1);
			}
		}

		song = COMING.removeLast();
		started = false;
	}

	/** Minecraft only starts music after a while, and lets a song end that shouldn't play any more. */
	private static void tick(Minecraft client) {
		MineWorld here = client.player == null ? null : MineWorld.of(client.player.level());

		if (here == null || !SONGS.containsKey(here) || client.gui.screen() instanceof LevelLoadingScreen) {
			ticksUntilStart = START;
			return;
		}

		MusicManager music = client.getMusicManager();

		if (!Option.MUSIC.isOn()) {
			// Right away when it is turned on again
			ticksUntilStart = 1;

			if (song != null && music.isPlayingMusic(song)) {
				music.stopPlaying();
			}
		} else if (ticksUntilStart > 0 && --ticksUntilStart == 0) {
			Music first = choose(client, null);

			if (!music.isPlayingMusic(first)) {
				music.stopPlaying();
				music.startPlaying(first);
			}
		}
	}
}
