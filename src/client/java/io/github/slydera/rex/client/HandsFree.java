package io.github.slydera.rex.client;

import io.github.slydera.rex.client.smith.SmithTalk;
import io.github.slydera.rex.client.smith.WelcomeScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What the player does without holding a key: {@link ToggleMining} and {@link AutoWalk}. Both go on while a screen is open and
 * while the player is in another window. Until they end, a single player world doesn't pause either, just like a world that is
 * open to LAN never does. They end when somebody walks into the smithy, or they would run on into its wall.
 */
public final class HandsFree {
	/** Further than anyone moves in a tick, so the player was sent somewhere, for example back to the island by a mine reset. */
	private static final double SENT_AWAY = 8.0;

	private static @Nullable LocalPlayer player;
	private static Vec3 position = Vec3.ZERO;

	private HandsFree() {
	}

	static void init() {
		AutoWalk.init();
		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			boolean undisturbed = client.player != null && client.player == player && client.player.isAlive() && !client.player.isSpectator()
					&& client.player.position().distanceToSqr(position) < SENT_AWAY * SENT_AWAY
					&& !SmithTalk.isRunning() && !(client.gui.screen() instanceof WelcomeScreen);
			player = client.player;
			position = player == null ? Vec3.ZERO : player.position();
			ToggleMining.startTick(client, undisturbed);
			AutoWalk.startTick(undisturbed);
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			ToggleMining.endTick(client);
			AutoWalk.endTick(client);
		});
	}

	/** Whether the game must not pause. */
	public static boolean isActive() {
		return ToggleMining.isMining() || AutoWalk.isWalking();
	}
}
