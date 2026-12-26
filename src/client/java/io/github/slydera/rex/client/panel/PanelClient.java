package io.github.slydera.rex.client.panel;

import io.github.slydera.rex.ore.OreItem;
import io.github.slydera.rex.settings.PanelPayloads;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Opens the admin panel when the server says so, and writes the rarities that hold right now on the ores. */
public final class PanelClient {
	private PanelClient() {
	}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(PanelPayloads.State.TYPE, (state, context) -> {
			if (context.client().gui.screen() instanceof AdminScreen screen) {
				screen.update(state);
			} else if (state.open()) {
				context.client().gui.setScreen(new AdminScreen(state));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(PanelPayloads.Values.TYPE, (values, context) -> OreItem.shown = RexSettings.received(values));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> OreItem.shown = SettingValues.NORMAL);
	}
}
