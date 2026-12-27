package io.github.slydera.rex.client.mine;

import io.github.slydera.rex.mine.MinePayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Opens the world selector when the server says so, and keeps it up to date. Also sets up the HUD of the mines and the Teleportation Board. */
public final class MineClient {
	private MineClient() {
	}

	public static void init() {
		MineHud.init();
		NightVision.init();
		DoubleJump.init();
		CaveColors.init();
		MineMusic.init();
		BoardButtons.init();
		BoardRenderer.init();
		ClientPlayNetworking.registerGlobalReceiver(MinePayloads.Worlds.TYPE, (worlds, context) -> {
			if (context.client().gui.screen() instanceof WorldSelectScreen screen) {
				screen.update(worlds);
			} else if (worlds.open()) {
				context.client().gui.setScreen(new WorldSelectScreen(worlds));
			}
		});
	}
}
